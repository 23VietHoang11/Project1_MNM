package com.example.vigil.network

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.camera.core.ImageProxy
import com.example.vigil.BuildConfig
import com.example.vigil.model.PvpVideoState
import com.example.vigil.model.PvpVideoStatus
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.JavaI420Buffer
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.RendererCommon
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.roundToInt

/**
 * Tầng truyền tải video thời gian thực WebRTC cho mỗi trận Đấu Trường Solo PvP 1v1 (1 thực thể / trận).
 *
 * Giải thích nhanh cho sinh viên:
 * - **WebRTC là gì?** Công nghệ gọi video tương tự Messenger/Zalo: nén luồng hình ảnh trực tiếp bằng codec phần cứng
 *   (VP8/H.264) thay vì chụp từng ảnh JPEG rời rạc, truyền thẳng ngang hàng (P2P) giữa 2 máy để đạt 24–30 FPS mượt mà,
 *   và tự động hạ bitrate khi sóng Wi-Fi/4G yếu.
 * - **WebSocket dùng làm gì?** Máy chủ WebSocket (`/ws/pvp`) KHÔNG gánh luồng video nữa mà chỉ làm nhiệm vụ "bắt tay"
 *   (signaling: trao đổi mô tả kết nối SDP và địa chỉ mạng ICE giữa 2 máy) và truyền điểm số/rep nhẹ tức thì.
 * - **STUN & TURN:** Máy chủ STUN giúp 2 máy tìm địa chỉ công cộng để nối thẳng P2P (cùng Wi-Fi hoặc đa số mạng 4G).
 *   Một số mạng 4G/NAT khắt khe cần máy chủ trung chuyển TURN; nếu chưa cấu hình TURN hoặc kết nối thất bại,
 *   hệ thống tự động quay về chế độ dự phòng JPEG mà không gián đoạn trận đấu.
 */
class PvpVideoCall(
    appContext: Context,
    localUsername: String,
    remoteUsername: String,
    private val localDeviceId: String,
    private val sendSignal: (String) -> Boolean,
    remoteDeviceId: String = ""
) {
    private val applicationContext: Context = appContext.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _videoState = MutableStateFlow(PvpVideoState())

    /** Luồng trạng thái video WebRTC (IDLE / CONNECTING / CONNECTED_P2P / CONNECTED_RELAY / FAILED, FPS, Kbps). */
    val videoState: StateFlow<PvpVideoState> = _videoState.asStateFlow()

    /** Bộ lắng nghe gói tin trò chơi JSON nhận qua WebRTC DataChannel (`state`, `forfeit`, `end`, `rtc_flowing`, `ping`, `pong`). */
    @Volatile
    var onGameMessage: ((JsonObject) -> Unit)? = null

    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

    // Luồng đơn tuần tự hóa toàn bộ thao tác signaling, PeerConnection và giải phóng tài nguyên native
    private val signalExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "Vigil-PvpWebRtc").apply { isDaemon = true }
    }

    private val captureLock = Any()
    private val copyLock = Any()
    private val rendererLock = Any()
    private val poolLock = Any()
    private val dataChannelLock = Any()

    // Khởi tạo vai trò OFFERER / ANSWERER:
    // - Khi biết remoteDeviceId (luôn có ở phòng cloud `vigil_room_`): so sánh deviceId trước (id nhỏ hơn = offerer).
    // - Khi không biết remoteDeviceId (phòng LAN server): mới lùi về so sánh tên người chơi (hòa tên → chờ peerDevId trong offer).
    private val localDev = localDeviceId.trim()
    private val remoteDev = remoteDeviceId.trim()
    private val hasKnownRemoteDeviceId = localDev.isNotEmpty() && remoteDev.isNotEmpty() && localDev != remoteDev
    private val localLower = localUsername.trim().lowercase()
    private val remoteLower = remoteUsername.trim().lowercase()
    private var roleAmbiguous: Boolean =
        !hasKnownRemoteDeviceId && (remoteLower.isEmpty() || localLower == remoteLower)
    private var isOfferer: Boolean = when {
        hasKnownRemoteDeviceId -> localDev < remoteDev
        remoteLower.isNotEmpty() && localLower != remoteLower -> localLower < remoteLower
        else -> true
    }

    // Tài nguyên WebRTC
    @Volatile
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var gameDataChannel: DataChannel? = null
    @Volatile
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoSender: RtpSender? = null

    // Hiển thị luồng video đối thủ
    private var remoteVideoTrack: VideoTrack? = null
    private var attachedRenderer: SurfaceViewRenderer? = null
    private val initializedRenderers = Collections.newSetFromMap(WeakHashMap<SurfaceViewRenderer, Boolean>())

    // Trạng thái bắt tay SDP & ICE
    private var transportConnected: Boolean = false
    private var initializedPeerConnection: Boolean = false
    private var offerStarted: Boolean = false
    private var answerReceived: Boolean = false
    private var remoteDescriptionSet: Boolean = false
    private var lastOfferSdp: String? = null
    private var lastAppliedOfferSdp: String? = null
    private var lastAppliedOfferUfrag: String? = null
    private var applyingOfferSdp: String? = null
    private var lastAnswerSdp: String? = null
    private var lastAppliedAnswerUfrag: String? = null
    private var applyingAnswerUfrag: String? = null
    private var offerGeneration: Int = 0
    private var iceRestartCount: Int = 0
    private var lastOffererIceRestartMs: Long = -1L
    private var lastIceState: PeerConnection.IceConnectionState = PeerConnection.IceConnectionState.NEW

    private val pendingRemoteIceCandidates = ArrayList<IceCandidate>()
    private val cachedLocalIceCandidates = ArrayList<IceCandidate>()
    private val seenRemoteIceKeys = HashSet<String>()

    // Các bộ hẹn giờ định kỳ
    private var offerResendFuture: ScheduledFuture<*>? = null
    private var disconnectedTimerFuture: ScheduledFuture<*>? = null
    private var statsFuture: ScheduledFuture<*>? = null
    private var mediaFlowingResendFuture: ScheduledFuture<*>? = null
    private var peerFlowingExpiryFuture: ScheduledFuture<*>? = null

    // Biến tính delta FPS, Kbps và trạng thái luồng khung hình thực tế (mediaFlowing) trong getStats mỗi 1 giây
    private var prevStatsTimeMs: Long = -1L
    private var prevFramesDecoded: Long = -1L
    private var prevBytesReceived: Long = -1L
    private var lastFrameIncreaseTimeMs: Long = -1L
    private var lastSentMediaFlowing: Boolean = false
    private var localMediaFlowingSeq: Long = 0L
    private var mediaFlowingTimerGen: Long = 0L
    private var peerMediaFlowing: Boolean = false
    private var lastPeerMediaFlowingSeq: Long = 0L
    private var peerFlowingRefreshToken: Long = 0L

    // Pool tái sử dụng bộ đệm I420 trực tiếp theo kích thước (w x h) để giảm rác bộ nhớ GC ở 30 FPS
    private class I420PoolEntry(
        val key: Long,
        val width: Int,
        val height: Int,
        val y: ByteBuffer,
        val u: ByteBuffer,
        val v: ByteBuffer
    )

    private val bufferPool = HashMap<Long, ArrayDeque<I420PoolEntry>>()
    private var chromaSrcScratch = ByteArray(0)
    private var chromaDstScratch = ByteArray(0)

    /**
     * Khởi tạo PeerConnectionFactory (1 lần/tiến trình), EglBase, VideoSource và PeerConnection trên luồng nền.
     */
    fun start() {
        if (closed.get() || !started.compareAndSet(false, true)) return
        _videoState.update { it.copy(status = PvpVideoStatus.CONNECTING) }
        runOnSignalThread {
            if (closed.get()) return@runOnSignalThread
            initWebRtcResources()
            if (transportConnected && isOfferer && !offerStarted) {
                startOfferFlow(iceRestart = false)
            }
        }
    }

    /**
     * Báo cho lớp WebRTC biết WebSocket báo hiệu đã kết nối (hoặc vừa kết nối lại).
     * Phía OFFERER sẽ bắt đầu gửi offer hoặc gửi lại offer ngay nếu chưa nhận được answer.
     */
    fun onTransportConnected() {
        if (closed.get()) return
        runOnSignalThread {
            if (closed.get()) return@runOnSignalThread
            transportConnected = true
            if (!initializedPeerConnection) return@runOnSignalThread
            if (lastSentMediaFlowing) {
                sendMediaFlowingSignal(true)
            }
            if (isOfferer) {
                if (!offerStarted) {
                    startOfferFlow(iceRestart = false)
                } else if (!answerReceived) {
                    sendCurrentOfferNow()
                }
            }
        }
    }

    /**
     * Nhận gói tin báo hiệu WebRTC (`rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing`)
     * từ [PvpSocket] hoặc [PvpCloudRelay]. Hỗ trợ cả trường `sdp` thuần lẫn `z` (Deflate raw + Base64).
     */
    fun onSignal(message: JsonObject) {
        if (closed.get()) return
        runOnSignalThread {
            if (closed.get() || !initializedPeerConnection) return@runOnSignalThread
            val type = message.get("t")?.takeIf { !it.isJsonNull }?.asString ?: return@runOnSignalThread
            when (type) {
                "rtc_offer" -> {
                    val sdp = extractSdp(message) ?: return@runOnSignalThread
                    val peerDevId = message.get("d")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    handleIncomingOffer(sdp, peerDevId)
                }

                "rtc_answer" -> {
                    val sdp = extractSdp(message) ?: return@runOnSignalThread
                    handleIncomingAnswer(sdp)
                }

                "rtc_ice" -> {
                    val candStr = message.get("c")?.takeIf { !it.isJsonNull }?.asString ?: return@runOnSignalThread
                    val sdpMid = message.get("m")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                    val sdpMLineIndex = message.get("i")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                    handleIncomingIce(IceCandidate(sdpMid, sdpMLineIndex, candStr))
                }

                "rtc_restart" -> {
                    val pc = peerConnection ?: return@runOnSignalThread
                    if (!isOfferer || iceRestartCount >= MAX_ICE_RESTARTS) return@runOnSignalThread
                    if (pc.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return@runOnSignalThread
                    val nowMs = SystemClock.elapsedRealtime()
                    if (lastOffererIceRestartMs >= 0L && nowMs - lastOffererIceRestartMs < ICE_RESTART_COOLDOWN_MS) {
                        return@runOnSignalThread
                    }
                    iceRestartCount += 1
                    updateVideoState { it.copy(status = PvpVideoStatus.CONNECTING, mediaFlowing = false) }
                    startOfferFlow(iceRestart = true)
                }

                "rtc_flowing" -> {
                    val flowing = runCatching {
                        message.get("v")?.takeIf { !it.isJsonNull }?.asBoolean
                    }.getOrNull() ?: return@runOnSignalThread
                    val seq = runCatching {
                        message.get("q")?.takeIf { !it.isJsonNull }?.asLong
                    }.getOrNull()
                    if (seq != null) {
                        if (seq <= lastPeerMediaFlowingSeq) return@runOnSignalThread
                        lastPeerMediaFlowingSeq = seq
                    }
                    peerFlowingExpiryFuture?.cancel(false)
                    peerFlowingExpiryFuture = null
                    peerMediaFlowing = flowing
                    if (flowing) {
                        val token = ++peerFlowingRefreshToken
                        if (!closed.get() && !signalExecutor.isShutdown) {
                            peerFlowingExpiryFuture = runCatching {
                                signalExecutor.schedule({
                                    if (!closed.get() && peerMediaFlowing && peerFlowingRefreshToken == token) {
                                        peerMediaFlowing = false
                                        peerFlowingExpiryFuture = null
                                        updateVideoState { it.copy(peerMediaFlowing = false) }
                                    }
                                }, PEER_FLOWING_EXPIRY_MS, TimeUnit.MILLISECONDS)
                            }.getOrNull()
                        }
                    } else {
                        ++peerFlowingRefreshToken
                    }
                    updateVideoState { it.copy(peerMediaFlowing = flowing) }
                }
            }
        }
    }

    /**
     * Đẩy một khung hình YUV_420_888 từ CameraX ImageAnalysis vào luồng WebRTC.
     * Sao chép nhanh đồng bộ vào `JavaI420Buffer` (hỗ trợ đúng cả `pixelStride == 1` và `pixelStride == 2` cho U/V),
     * không chiếm giữ [ImageProxy] sau khi hàm trả về.
     */
    fun pushCameraFrame(image: ImageProxy) {
        if (closed.get()) return
        val source = videoSource ?: return
        val planes = image.planes
        if (planes.size < 3) return

        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return

        val chromaW = (width + 1) / 2
        val chromaH = (height + 1) / 2
        val entry = borrowPoolEntry(width, height, chromaW, chromaH)
        var wrapped = false

        try {
            synchronized(copyLock) {
                entry.y.clear()
                entry.u.clear()
                entry.v.clear()

                copyYPlane(planes[0], width, height, entry.y)
                copyChromaPlane(planes[1], chromaW, chromaH, entry.u)
                copyChromaPlane(planes[2], chromaW, chromaH, entry.v)

                entry.y.position(0)
                entry.y.limit(width * height)
                entry.u.position(0)
                entry.u.limit(chromaW * chromaH)
                entry.v.position(0)
                entry.v.limit(chromaW * chromaH)
            }

            val i420Buffer = JavaI420Buffer.wrap(
                width,
                height,
                entry.y.slice(),
                width,
                entry.u.slice(),
                chromaW,
                entry.v.slice(),
                chromaW
            ) {
                returnPoolEntry(entry)
            }
            wrapped = true

            val rotation = image.imageInfo.rotationDegrees
            val timestampNs = image.imageInfo.timestamp.takeIf { it > 0L } ?: System.nanoTime()
            val frame = VideoFrame(i420Buffer, rotation, timestampNs)
            try {
                synchronized(captureLock) {
                    if (!closed.get() && videoSource === source) {
                        source.capturerObserver.onFrameCaptured(frame)
                    }
                }
            } finally {
                frame.release()
            }
        } catch (_: Throwable) {
            if (!wrapped) {
                returnPoolEntry(entry)
            }
        }
    }

    /**
     * Khởi tạo và gắn [SurfaceViewRenderer] làm nơi vẽ luồng video đối thủ nhận từ WebRTC.
     * Nên gọi trên Main thread (ví dụ trong `AndroidView(factory = ...)`).
     */
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (closed.get()) return
        synchronized(rendererLock) {
            if (closed.get()) return
            val prev = attachedRenderer
            if (prev != null && prev !== renderer) {
                runCatching { remoteVideoTrack?.removeSink(prev) }
            }
            attachedRenderer = renderer
            val egl = eglBase
            if (egl != null) {
                initRendererLocked(renderer, egl)
                runCatching { remoteVideoTrack?.addSink(renderer) }
            }
        }
    }

    /**
     * Gỡ [SurfaceViewRenderer] khỏi luồng video đối thủ trước khi gọi `release()`.
     */
    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        synchronized(rendererLock) {
            runCatching { remoteVideoTrack?.removeSink(renderer) }
            if (attachedRenderer === renderer) {
                attachedRenderer = null
            }
            initializedRenderers.remove(renderer)
        }
    }

    /**
     * Gửi một gói tin trò chơi JSON dạng UTF-8 text (`binary = false`) qua WebRTC DataChannel `"game"`.
     * Chỉ trả về `true` khi kênh đang `OPEN`, bộ đệm gửi nhỏ hơn 64 KB và `send()` thành công.
     */
    fun sendGameMessage(json: String): Boolean {
        if (closed.get() || json.isEmpty()) return false
        val bytes = json.toByteArray(Charsets.UTF_8)
        synchronized(dataChannelLock) {
            if (closed.get()) return false
            val dc = gameDataChannel ?: return false
            return runCatching {
                if (dc.state() != DataChannel.State.OPEN) return@runCatching false
                if (dc.bufferedAmount() >= MAX_DATA_CHANNEL_BUFFERED_BYTES) return@runCatching false
                val buffer = DataChannel.Buffer(ByteBuffer.wrap(bytes), false)
                dc.send(buffer)
            }.getOrDefault(false)
        }
    }

    /**
     * Đóng phiên WebRTC và giải phóng toàn bộ tài nguyên đúng thứ tự:
     * gỡ sink → đóng/dispose DataChannel → dừng capturer/track/source → close/dispose PeerConnection → dispose Factory → release EglBase.
     * An toàn gọi lặp lại (idempotent) và gọi từ bất kỳ luồng nào.
     */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        onGameMessage = null

        offerResendFuture?.cancel(false)
        disconnectedTimerFuture?.cancel(false)
        statsFuture?.cancel(false)
        mediaFlowingResendFuture?.cancel(false)
        peerFlowingExpiryFuture?.cancel(false)
        offerResendFuture = null
        disconnectedTimerFuture = null
        statsFuture = null
        mediaFlowingResendFuture = null
        peerFlowingExpiryFuture = null

        synchronized(rendererLock) {
            val r = attachedRenderer
            if (r != null) {
                runCatching { remoteVideoTrack?.removeSink(r) }
            }
            attachedRenderer = null
            remoteVideoTrack = null
            initializedRenderers.clear()
        }

        _videoState.value = PvpVideoState()

        val disposeTask = Runnable {
            disposeNativeResources()
            runCatching { signalExecutor.shutdown() }
        }
        if (signalExecutor.isShutdown) {
            disposeTask.run()
        } else {
            runCatching { signalExecutor.execute(disposeTask) }
                .onFailure { disposeTask.run() }
        }
    }

    private fun initWebRtcResources() {
        try {
            ensureFactoryInitialized(applicationContext)

            val egl = EglBase.create()
            eglBase = egl

            val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
            val pcf = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = pcf

            val src = pcf.createVideoSource(false)
            src.capturerObserver.onCapturerStarted(true)
            val track = pcf.createVideoTrack(LOCAL_VIDEO_TRACK_ID, src)
            track.setEnabled(true)

            synchronized(captureLock) {
                if (closed.get()) {
                    runCatching { src.capturerObserver.onCapturerStopped() }
                    runCatching { track.dispose() }
                    runCatching { src.dispose() }
                    runCatching { pcf.dispose() }
                    runCatching { egl.release() }
                    return
                }
                videoSource = src
                localVideoTrack = track
            }

            val iceServers = ArrayList<PeerConnection.IceServer>().apply {
                add(PeerConnection.IceServer.builder(STUN_SERVER_PRIMARY).createIceServer())
                add(PeerConnection.IceServer.builder(STUN_SERVER_SECONDARY).createIceServer())
                val turnUrls = BuildConfig.TURN_URLS
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (turnUrls.isNotEmpty()) {
                    val turnBuilder = PeerConnection.IceServer.builder(turnUrls)
                    if (BuildConfig.TURN_USER.isNotBlank()) turnBuilder.setUsername(BuildConfig.TURN_USER)
                    if (BuildConfig.TURN_PASS.isNotBlank()) turnBuilder.setPassword(BuildConfig.TURN_PASS)
                    add(turnBuilder.createIceServer())
                }
            }

            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = pcf.createPeerConnection(rtcConfig, createPeerConnectionObserver())
            if (pc == null) {
                updateVideoState { it.copy(status = PvpVideoStatus.FAILED, mediaFlowing = false) }
                return
            }
            peerConnection = pc
            videoSender = pc.addTrack(track, listOf(STREAM_ID))
            val dcInit = DataChannel.Init().apply {
                negotiated = true
                id = GAME_DATA_CHANNEL_ID
                ordered = true
            }
            val dc = runCatching { pc.createDataChannel(GAME_DATA_CHANNEL_LABEL, dcInit) }.getOrNull()
            if (dc != null) {
                synchronized(dataChannelLock) {
                    gameDataChannel = dc
                }
                registerDataChannelObserver(dc)
            }
            initializedPeerConnection = true

            // Nếu UI đã gắn sẵn renderer trước khi EglBase sẵn sàng, khởi tạo ngay trên Main thread
            mainHandler.post {
                synchronized(rendererLock) {
                    val pendingRenderer = attachedRenderer
                    val currentEgl = eglBase
                    if (!closed.get() && pendingRenderer != null && currentEgl != null) {
                        initRendererLocked(pendingRenderer, currentEgl)
                        runCatching { remoteVideoTrack?.addSink(pendingRenderer) }
                    }
                }
            }

            // Bắt đầu đọc thống kê WebRTC mỗi 1 giây
            statsFuture = signalExecutor.scheduleWithFixedDelay(
                { pollPeerStats() },
                STATS_INTERVAL_MS,
                STATS_INTERVAL_MS,
                TimeUnit.MILLISECONDS
            )
        } catch (_: Throwable) {
            updateVideoState { it.copy(status = PvpVideoStatus.FAILED, mediaFlowing = false) }
        }
    }

    private fun createPeerConnectionObserver(): PeerConnection.Observer = object : PeerConnection.Observer {
        override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

        override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
            val state = newState ?: return
            runOnSignalThread {
                if (closed.get()) return@runOnSignalThread
                lastIceState = state
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        disconnectedTimerFuture?.cancel(false)
                        disconnectedTimerFuture = null
                        offerResendFuture?.cancel(false)
                        offerResendFuture = null
                        updateVideoState { cur ->
                            val nextStatus = if (cur.status == PvpVideoStatus.CONNECTED_RELAY) {
                                PvpVideoStatus.CONNECTED_RELAY
                            } else {
                                PvpVideoStatus.CONNECTED_P2P
                            }
                            cur.copy(status = nextStatus)
                        }
                    }

                    PeerConnection.IceConnectionState.CHECKING -> {
                        disconnectedTimerFuture?.cancel(false)
                        disconnectedTimerFuture = null
                        updateVideoState { cur ->
                            if (cur.status.isConnected) cur else cur.copy(status = PvpVideoStatus.CONNECTING)
                        }
                    }

                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        disconnectedTimerFuture?.cancel(false)
                        disconnectedTimerFuture = signalExecutor.schedule({
                            if (!closed.get() && lastIceState == PeerConnection.IceConnectionState.DISCONNECTED) {
                                handleIceFailureOrTimeout()
                            }
                        }, ICE_DISCONNECTED_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    }

                    PeerConnection.IceConnectionState.FAILED -> {
                        disconnectedTimerFuture?.cancel(false)
                        disconnectedTimerFuture = null
                        handleIceFailureOrTimeout()
                    }

                    PeerConnection.IceConnectionState.CLOSED -> {
                        disconnectedTimerFuture?.cancel(false)
                        disconnectedTimerFuture = null
                        updateVideoState { it.copy(mediaFlowing = false, dataChannelOpen = false) }
                    }

                    else -> {}
                }
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {}

        override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

        override fun onIceCandidate(candidate: IceCandidate?) {
            val cand = candidate ?: return
            runOnSignalThread {
                if (closed.get()) return@runOnSignalThread
                if (cachedLocalIceCandidates.size < MAX_CACHED_CANDIDATES) {
                    cachedLocalIceCandidates.add(cand)
                }
                sendIceCandidate(cand)
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

        override fun onAddStream(stream: MediaStream?) {
            val track = stream?.videoTracks?.firstOrNull() ?: return
            attachRemoteTrack(track)
        }

        override fun onRemoveStream(stream: MediaStream?) {}

        override fun onDataChannel(dataChannel: DataChannel?) {}

        override fun onRenegotiationNeeded() {}

        override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            attachRemoteTrack(track)
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track() as? VideoTrack ?: return
            attachRemoteTrack(track)
        }
    }

    private fun registerDataChannelObserver(dc: DataChannel) {
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}

            override fun onStateChange() {
                if (closed.get()) return
                runOnSignalThread {
                    if (closed.get()) return@runOnSignalThread
                    val isOpen = synchronized(dataChannelLock) {
                        val current = gameDataChannel
                        !closed.get() && current === dc && runCatching {
                            current.state() == DataChannel.State.OPEN
                        }.getOrDefault(false)
                    }
                    val wasOpen = _videoState.value.dataChannelOpen
                    if (isOpen != wasOpen) {
                        updateVideoState { it.copy(dataChannelOpen = isOpen) }
                        if (isOpen && lastSentMediaFlowing) {
                            sendMediaFlowingSignal(true)
                        }
                    }
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer?) {
                if (closed.get()) return
                val buf = buffer ?: return
                if (buf.binary) return
                val data = buf.data ?: return
                val bytes = ByteArray(data.remaining())
                data.get(bytes)
                if (bytes.isEmpty()) return
                val text = String(bytes, Charsets.UTF_8)
                runOnSignalThread {
                    if (closed.get()) return@runOnSignalThread
                    val obj = runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull()
                        ?: return@runOnSignalThread
                    onGameMessage?.invoke(obj)
                }
            }
        })
    }

    private fun attachRemoteTrack(track: VideoTrack) {
        synchronized(rendererLock) {
            if (closed.get()) return
            if (remoteVideoTrack === track) return
            attachedRenderer?.let { prev ->
                runCatching { remoteVideoTrack?.removeSink(prev) }
            }
            remoteVideoTrack = track
            track.setEnabled(true)
            val r = attachedRenderer
            val egl = eglBase
            if (r != null && egl != null) {
                mainHandler.post {
                    synchronized(rendererLock) {
                        if (!closed.get() && attachedRenderer === r && remoteVideoTrack === track) {
                            initRendererLocked(r, egl)
                            runCatching { track.addSink(r) }
                        }
                    }
                }
            }
        }
    }

    private fun initRendererLocked(renderer: SurfaceViewRenderer, egl: EglBase) {
        if (!initializedRenderers.contains(renderer)) {
            runCatching {
                renderer.init(egl.eglBaseContext, null)
                renderer.setEnableHardwareScaler(true)
                renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                renderer.setMirror(false)
            }
            initializedRenderers.add(renderer)
        }
    }

    private fun startOfferFlow(iceRestart: Boolean) {
        val pc = peerConnection ?: return
        offerStarted = true
        answerReceived = false
        applyingAnswerUfrag = null
        offerResendFuture?.cancel(false)
        offerResendFuture = null
        if (iceRestart) {
            lastOffererIceRestartMs = SystemClock.elapsedRealtime()
            cachedLocalIceCandidates.clear()
            seenRemoteIceKeys.clear()
        }

        val gen = ++offerGeneration
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                val created = sdp ?: return
                runOnSignalThread {
                    if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                    val currentPc = peerConnection ?: return@runOnSignalThread
                    currentPc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            runOnSignalThread {
                                if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                                lastOfferSdp = created.description
                                sendCurrentOfferNow()
                                scheduleOfferResend()
                            }
                        }
                    }, created)
                }
            }
        }, buildVideoConstraints(iceRestart))
    }

    private fun scheduleOfferResend() {
        offerResendFuture?.cancel(false)
        offerResendFuture = signalExecutor.scheduleWithFixedDelay({
            if (closed.get() || !isOfferer || answerReceived) {
                offerResendFuture?.cancel(false)
                offerResendFuture = null
                return@scheduleWithFixedDelay
            }
            sendCurrentOfferNow()
        }, OFFER_RESEND_INTERVAL_MS, OFFER_RESEND_INTERVAL_MS, TimeUnit.MILLISECONDS)
    }

    private fun sendCurrentOfferNow() {
        val pc = peerConnection ?: return
        val sdpText = pc.localDescription?.description ?: lastOfferSdp ?: return
        val payload = JsonObject().apply {
            addProperty("t", "rtc_offer")
            addProperty("sdp", sdpText)
            addProperty("d", localDev)
        }
        sendSignal(payload.toString())
    }

    private fun handleIncomingOffer(sdp: String, peerDevId: String) {
        val pc = peerConnection ?: return

        // Xử lý hòa tên người chơi bằng so sánh deviceId
        val cleanPeerDev = peerDevId.trim()
        if (roleAmbiguous && cleanPeerDev.isNotEmpty() && cleanPeerDev != localDev) {
            roleAmbiguous = false
            isOfferer = localDev < cleanPeerDev
            if (isOfferer) {
                sendCurrentOfferNow()
                return
            } else {
                offerResendFuture?.cancel(false)
                offerResendFuture = null
            }
        }
        if (isOfferer) return

        val incomingUfrag = extractIceUfrag(sdp)
        // Nếu offer trùng hệt (hoặc ICE đã thông với cùng ufrag) thì gửi lại answer mới nhất mà không làm gián đoạn luồng
        if (lastAnswerSdp != null && pc.signalingState() == PeerConnection.SignalingState.STABLE) {
            val isSameExactOffer = sdp == lastAppliedOfferSdp
            val isAlreadyConnectedSameSession =
                (lastIceState == PeerConnection.IceConnectionState.CONNECTED ||
                    lastIceState == PeerConnection.IceConnectionState.COMPLETED) &&
                    incomingUfrag != null && incomingUfrag == lastAppliedOfferUfrag
            if (isSameExactOffer || isAlreadyConnectedSameSession) {
                sendCurrentAnswerNow()
                resendCachedLocalCandidates()
                return
            }
        }

        if (sdp == applyingOfferSdp) {
            return
        }

        if (incomingUfrag != lastAppliedOfferUfrag) {
            cachedLocalIceCandidates.clear()
            seenRemoteIceKeys.clear()
        }

        applyingOfferSdp = sdp
        val gen = ++offerGeneration
        val applyRemoteOffer = Runnable {
            val activePc = peerConnection ?: return@Runnable
            if (closed.get() || gen != offerGeneration) return@Runnable
            val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdp)
            activePc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnSignalThread {
                        if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                        remoteDescriptionSet = true
                        flushPendingRemoteCandidates()
                        val pcForAnswer = peerConnection ?: return@runOnSignalThread
                        pcForAnswer.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(answer: SessionDescription?) {
                                val createdAnswer = answer ?: return
                                runOnSignalThread {
                                    if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                                    val pcForLocal = peerConnection ?: return@runOnSignalThread
                                    pcForLocal.setLocalDescription(object : SimpleSdpObserver() {
                                        override fun onSetSuccess() {
                                            runOnSignalThread {
                                                if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                                                applyingOfferSdp = null
                                                lastAppliedOfferSdp = sdp
                                                lastAppliedOfferUfrag = incomingUfrag
                                                lastAnswerSdp = createdAnswer.description
                                                sendCurrentAnswerNow()
                                                tuneVideoSender()
                                            }
                                        }

                                        override fun onSetFailure(error: String?) {
                                            runOnSignalThread {
                                                if (applyingOfferSdp == sdp) applyingOfferSdp = null
                                            }
                                        }
                                    }, createdAnswer)
                                }
                            }

                            override fun onCreateFailure(error: String?) {
                                runOnSignalThread {
                                    if (applyingOfferSdp == sdp) applyingOfferSdp = null
                                }
                            }
                        }, buildVideoConstraints(iceRestart = false))
                    }
                }

                override fun onSetFailure(error: String?) {
                    runOnSignalThread {
                        if (applyingOfferSdp == sdp) applyingOfferSdp = null
                    }
                }
            }, remoteDesc)
        }

        if (pc.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
            val rollback = SessionDescription(SessionDescription.Type.ROLLBACK, "")
            pc.setLocalDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnSignalThread { applyRemoteOffer.run() }
                }

                override fun onSetFailure(error: String?) {
                    runOnSignalThread { applyRemoteOffer.run() }
                }
            }, rollback)
        } else {
            applyRemoteOffer.run()
        }
    }

    private fun handleIncomingAnswer(sdp: String) {
        if (!isOfferer) return
        val pc = peerConnection ?: return
        val incomingUfrag = extractIceUfrag(sdp)
        // Bỏ qua answer trùng lặp khi đã ở trạng thái STABLE với cùng remote ufrag
        if (pc.signalingState() == PeerConnection.SignalingState.STABLE &&
            incomingUfrag != null &&
            incomingUfrag == lastAppliedAnswerUfrag
        ) {
            return
        }
        if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
        if (incomingUfrag != null && incomingUfrag == applyingAnswerUfrag) return

        applyingAnswerUfrag = incomingUfrag
        val gen = offerGeneration
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                runOnSignalThread {
                    if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                    applyingAnswerUfrag = null
                    lastAppliedAnswerUfrag = incomingUfrag
                    answerReceived = true
                    offerResendFuture?.cancel(false)
                    offerResendFuture = null
                    remoteDescriptionSet = true
                    flushPendingRemoteCandidates()
                    resendCachedLocalCandidates()
                    tuneVideoSender()
                }
            }

            override fun onSetFailure(error: String?) {
                runOnSignalThread {
                    if (applyingAnswerUfrag == incomingUfrag) {
                        applyingAnswerUfrag = null
                    }
                    if (closed.get() || gen != offerGeneration) return@runOnSignalThread
                    answerReceived = false
                    scheduleOfferResend()
                }
            }
        }, remoteDesc)
    }

    private fun handleIncomingIce(candidate: IceCandidate) {
        val pc = peerConnection ?: return
        val key = "${candidate.sdpMid.orEmpty()}|${candidate.sdpMLineIndex}|${candidate.sdp}"
        if (!seenRemoteIceKeys.add(key)) return
        if (remoteDescriptionSet) {
            runCatching { pc.addIceCandidate(candidate) }
        } else if (pendingRemoteIceCandidates.size < MAX_CACHED_CANDIDATES) {
            pendingRemoteIceCandidates.add(candidate)
        }
    }

    private fun flushPendingRemoteCandidates() {
        val pc = peerConnection ?: return
        if (pendingRemoteIceCandidates.isEmpty()) return
        val copy = ArrayList(pendingRemoteIceCandidates)
        pendingRemoteIceCandidates.clear()
        for (cand in copy) {
            runCatching { pc.addIceCandidate(cand) }
        }
    }

    private fun sendCurrentAnswerNow() {
        val pc = peerConnection ?: return
        val sdpText = pc.localDescription?.description ?: lastAnswerSdp ?: return
        val payload = JsonObject().apply {
            addProperty("t", "rtc_answer")
            addProperty("sdp", sdpText)
        }
        sendSignal(payload.toString())
    }

    private fun sendIceCandidate(candidate: IceCandidate) {
        val payload = JsonObject().apply {
            addProperty("t", "rtc_ice")
            addProperty("c", candidate.sdp)
            addProperty("m", candidate.sdpMid ?: "")
            addProperty("i", candidate.sdpMLineIndex)
        }
        sendSignal(payload.toString())
    }

    private fun resendCachedLocalCandidates() {
        for (cand in cachedLocalIceCandidates) {
            sendIceCandidate(cand)
        }
    }

    private fun handleIceFailureOrTimeout() {
        if (closed.get()) return
        if (iceRestartCount >= MAX_ICE_RESTARTS) {
            updateVideoState { it.copy(status = PvpVideoStatus.FAILED, mediaFlowing = false) }
            return
        }
        iceRestartCount += 1
        updateVideoState { it.copy(status = PvpVideoStatus.CONNECTING, mediaFlowing = false) }
        if (isOfferer) {
            startOfferFlow(iceRestart = true)
        } else {
            val payload = JsonObject().apply {
                addProperty("t", "rtc_restart")
            }
            sendSignal(payload.toString())
        }
    }

    private fun tuneVideoSender() {
        val sender = videoSender ?: return
        runCatching {
            val params = sender.parameters ?: return
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
            val firstEncoding = params.encodings?.firstOrNull()
            if (firstEncoding != null) {
                firstEncoding.maxBitrateBps = MAX_VIDEO_BITRATE_BPS
                firstEncoding.minBitrateBps = MIN_VIDEO_BITRATE_BPS
                firstEncoding.maxFramerate = MAX_VIDEO_FRAMERATE
            }
            sender.setParameters(params)
        }
    }

    private fun pollPeerStats() {
        if (closed.get()) return
        val pc = peerConnection ?: return
        runCatching {
            pc.getStats { report ->
                runOnSignalThread {
                    if (!closed.get()) {
                        processStatsReport(report)
                    }
                }
            }
        }
    }

    private fun processStatsReport(report: RTCStatsReport) {
        val statsMap = report.statsMap ?: return
        val nowMs = SystemClock.elapsedRealtime()
        val dtSec = if (prevStatsTimeMs > 0L) (nowMs - prevStatsTimeMs) / 1000.0 else 0.0

        var inboundFps = _videoState.value.inboundFps
        var inboundKbps = _videoState.value.inboundKbps
        var frameWidth = _videoState.value.frameWidth
        var frameHeight = _videoState.value.frameHeight

        var selectedPairId: String? = null
        var nominatedPairMembers: Map<String, Any>? = null

        for (stat in statsMap.values) {
            val members = stat.members ?: continue
            when (stat.type) {
                "inbound-rtp" -> {
                    val kind = (members["kind"] ?: members["mediaType"])?.toString()
                    if (kind == "video") {
                        val reportedFps = (members["framesPerSecond"] as? Number)?.toDouble()
                        val framesDecoded = (members["framesDecoded"] as? Number)?.toLong()
                        val bytesReceived = (members["bytesReceived"] as? Number)?.toLong()
                        val w = (members["frameWidth"] as? Number)?.toInt() ?: 0
                        val h = (members["frameHeight"] as? Number)?.toInt() ?: 0
                        if (w > 0) frameWidth = w
                        if (h > 0) frameHeight = h

                        if (reportedFps != null && reportedFps > 0.0) {
                            inboundFps = reportedFps.roundToInt()
                        } else if (framesDecoded != null && prevFramesDecoded >= 0L && dtSec > 0.0) {
                            val deltaFrames = (framesDecoded - prevFramesDecoded).coerceAtLeast(0L)
                            inboundFps = (deltaFrames / dtSec).roundToInt()
                        } else if (reportedFps != null) {
                            inboundFps = 0
                        }

                        if (bytesReceived != null && prevBytesReceived >= 0L && dtSec > 0.0) {
                            val deltaBytes = (bytesReceived - prevBytesReceived).coerceAtLeast(0L)
                            inboundKbps = ((deltaBytes * 8.0) / (dtSec * 1000.0)).roundToInt()
                        }

                        if (framesDecoded != null) {
                            val increased = if (prevFramesDecoded < 0L) {
                                framesDecoded > 0L
                            } else {
                                framesDecoded > prevFramesDecoded
                            }
                            if (increased) {
                                lastFrameIncreaseTimeMs = nowMs
                            }
                            prevFramesDecoded = framesDecoded
                        }
                        if (bytesReceived != null) prevBytesReceived = bytesReceived
                        prevStatsTimeMs = nowMs
                    }
                }

                "transport" -> {
                    val pairId = members["selectedCandidatePairId"]?.toString()
                    if (!pairId.isNullOrBlank()) {
                        selectedPairId = pairId
                    }
                }

                "candidate-pair" -> {
                    val nominated = (members["nominated"] as? Boolean) == true
                    val state = members["state"]?.toString()
                    if (nominated && state == "succeeded") {
                        nominatedPairMembers = members
                    } else if (nominatedPairMembers == null && nominated) {
                        nominatedPairMembers = members
                    }
                }
            }
        }

        val activePair = selectedPairId?.let { statsMap[it]?.members } ?: nominatedPairMembers
        var isRelayCandidate: Boolean? = null
        if (activePair != null) {
            val localId = activePair["localCandidateId"]?.toString()
            val remoteId = activePair["remoteCandidateId"]?.toString()
            val localType = localId?.let { statsMap[it]?.members?.get("candidateType")?.toString() }
            val remoteType = remoteId?.let { statsMap[it]?.members?.get("candidateType")?.toString() }
            if (localType != null || remoteType != null) {
                isRelayCandidate = (localType == "relay" || remoteType == "relay")
            }
        }

        val hasRecentFrames = lastFrameIncreaseTimeMs > 0L &&
            (nowMs - lastFrameIncreaseTimeMs) <= MEDIA_FLOWING_WINDOW_MS

        updateVideoState { cur ->
            val updatedStatus = if (cur.status.isConnected && isRelayCandidate != null) {
                if (isRelayCandidate) PvpVideoStatus.CONNECTED_RELAY else PvpVideoStatus.CONNECTED_P2P
            } else {
                cur.status
            }
            cur.copy(
                status = updatedStatus,
                mediaFlowing = updatedStatus.isConnected && hasRecentFrames,
                peerMediaFlowing = peerMediaFlowing,
                inboundFps = inboundFps,
                inboundKbps = inboundKbps,
                frameWidth = frameWidth,
                frameHeight = frameHeight
            )
        }
    }

    private fun updateVideoState(transform: (PvpVideoState) -> PvpVideoState) {
        var newFlowing = false
        _videoState.update { cur ->
            val next = transform(cur)
            val enforcedFlowing = next.status.isConnected && next.mediaFlowing
            val normalized = if (enforcedFlowing != next.mediaFlowing) {
                next.copy(mediaFlowing = enforcedFlowing)
            } else {
                next
            }
            newFlowing = normalized.mediaFlowing
            normalized
        }
        if (newFlowing != lastSentMediaFlowing) {
            lastSentMediaFlowing = newFlowing
            sendMediaFlowingSignal(newFlowing)
            mediaFlowingResendFuture?.cancel(false)
            val timerGen = ++mediaFlowingTimerGen
            mediaFlowingResendFuture = if (!closed.get() && !signalExecutor.isShutdown) {
                if (newFlowing) {
                    runCatching {
                        signalExecutor.scheduleWithFixedDelay({
                            if (closed.get() || !lastSentMediaFlowing || mediaFlowingTimerGen != timerGen) {
                                return@scheduleWithFixedDelay
                            }
                            sendMediaFlowingSignal(true)
                        }, MEDIA_FLOWING_REFRESH_INTERVAL_MS, MEDIA_FLOWING_REFRESH_INTERVAL_MS, TimeUnit.MILLISECONDS)
                    }.getOrNull()
                } else {
                    runCatching {
                        signalExecutor.schedule({
                            if (!closed.get() && !lastSentMediaFlowing && mediaFlowingTimerGen == timerGen) {
                                sendMediaFlowingSignal(false)
                            }
                        }, MEDIA_FLOWING_RESEND_DELAY_MS, TimeUnit.MILLISECONDS)
                    }.getOrNull()
                }
            } else {
                null
            }
        }
    }

    private fun sendMediaFlowingSignal(flowing: Boolean) {
        if (closed.get()) return
        val seq = ++localMediaFlowingSeq
        val payload = JsonObject().apply {
            addProperty("t", "rtc_flowing")
            addProperty("v", flowing)
            addProperty("q", seq)
        }
        val json = payload.toString()
        if (sendGameMessage(json)) return
        sendSignal(json)
    }

    private fun disposeNativeResources() {
        offerResendFuture?.cancel(false)
        disconnectedTimerFuture?.cancel(false)
        statsFuture?.cancel(false)
        mediaFlowingResendFuture?.cancel(false)
        peerFlowingExpiryFuture?.cancel(false)
        offerResendFuture = null
        disconnectedTimerFuture = null
        statsFuture = null
        mediaFlowingResendFuture = null
        peerFlowingExpiryFuture = null

        val pcToDispose = peerConnection
        peerConnection = null
        videoSender = null

        synchronized(dataChannelLock) {
            val dcToDispose = gameDataChannel
            gameDataChannel = null
            if (dcToDispose != null) {
                runCatching { dcToDispose.unregisterObserver() }
                runCatching { dcToDispose.close() }
                runCatching { dcToDispose.dispose() }
            }
        }

        val trackToDispose: VideoTrack?
        val sourceToDispose: VideoSource?
        synchronized(captureLock) {
            trackToDispose = localVideoTrack
            localVideoTrack = null
            sourceToDispose = videoSource
            videoSource = null
        }

        runCatching { sourceToDispose?.capturerObserver?.onCapturerStopped() }
        runCatching { pcToDispose?.close() }
        runCatching { pcToDispose?.dispose() }
        runCatching { trackToDispose?.setEnabled(false) }
        runCatching { trackToDispose?.dispose() }
        runCatching { sourceToDispose?.dispose() }

        val factoryToDispose = factory
        factory = null
        runCatching { factoryToDispose?.dispose() }

        val eglToRelease = eglBase
        eglBase = null
        runCatching { eglToRelease?.release() }

        synchronized(poolLock) {
            bufferPool.clear()
        }
        pendingRemoteIceCandidates.clear()
        cachedLocalIceCandidates.clear()
        seenRemoteIceKeys.clear()
        applyingAnswerUfrag = null
        applyingOfferSdp = null
    }

    private fun borrowPoolEntry(width: Int, height: Int, chromaW: Int, chromaH: Int): I420PoolEntry {
        val key = (width.toLong() shl 32) or (height.toLong() and 0xFFFFFFFFL)
        synchronized(poolLock) {
            val deque = bufferPool[key]
            if (deque != null && deque.isNotEmpty()) {
                return deque.removeFirst()
            }
        }
        return I420PoolEntry(
            key = key,
            width = width,
            height = height,
            y = ByteBuffer.allocateDirect(width * height),
            u = ByteBuffer.allocateDirect(chromaW * chromaH),
            v = ByteBuffer.allocateDirect(chromaW * chromaH)
        )
    }

    private fun returnPoolEntry(entry: I420PoolEntry) {
        if (closed.get()) return
        synchronized(poolLock) {
            if (closed.get()) return
            val deque = bufferPool.getOrPut(entry.key) { ArrayDeque(MAX_POOL_PER_RESOLUTION) }
            if (deque.size < MAX_POOL_PER_RESOLUTION) {
                deque.addLast(entry)
            }
        }
    }

    private fun copyYPlane(plane: ImageProxy.PlaneProxy, width: Int, height: Int, dst: ByteBuffer) {
        val src = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val cap = src.capacity()
        val expected = width * height

        if (pixelStride == 1 && rowStride == width && cap >= expected) {
            src.position(0)
            src.limit(expected)
            dst.put(src)
            return
        }

        if (pixelStride == 1) {
            for (row in 0 until height) {
                val rowStart = row * rowStride
                if (rowStart >= cap) break
                val avail = minOf(width, cap - rowStart)
                src.limit(cap)
                src.position(rowStart)
                src.limit(rowStart + avail)
                dst.put(src)
                if (avail < width) {
                    repeat(width - avail) { dst.put(0) }
                }
            }
            return
        }

        for (row in 0 until height) {
            val rowStart = row * rowStride
            for (col in 0 until width) {
                val idx = rowStart + col * pixelStride
                dst.put(if (idx < cap) src.get(idx) else 0)
            }
        }
    }

    private fun copyChromaPlane(plane: ImageProxy.PlaneProxy, chromaW: Int, chromaH: Int, dst: ByteBuffer) {
        val src = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val cap = src.capacity()
        val expected = chromaW * chromaH

        if (pixelStride == 1 && rowStride == chromaW && cap >= expected) {
            src.position(0)
            src.limit(expected)
            dst.put(src)
            return
        }

        if (pixelStride == 1) {
            for (row in 0 until chromaH) {
                val rowStart = row * rowStride
                if (rowStart >= cap) break
                val avail = minOf(chromaW, cap - rowStart)
                src.limit(cap)
                src.position(rowStart)
                src.limit(rowStart + avail)
                dst.put(src)
                if (avail < chromaW) {
                    repeat(chromaW - avail) { dst.put(NEUTRAL_CHROMA) }
                }
            }
            return
        }

        // De-interleave cho định dạng semi-planar pixelStride == 2 (NV12/NV21) hoặc stride lớn hơn
        val neededPerRow = (chromaW - 1) * pixelStride + 1
        if (chromaSrcScratch.size < neededPerRow) {
            chromaSrcScratch = ByteArray(neededPerRow)
        }
        if (chromaDstScratch.size < chromaW) {
            chromaDstScratch = ByteArray(chromaW)
        }

        for (row in 0 until chromaH) {
            val rowStart = row * rowStride
            if (rowStart >= cap) {
                chromaDstScratch.fill(NEUTRAL_CHROMA, 0, chromaW)
                dst.put(chromaDstScratch, 0, chromaW)
                continue
            }
            val avail = minOf(neededPerRow, cap - rowStart)
            src.limit(cap)
            src.position(rowStart)
            src.limit(rowStart + avail)
            src.get(chromaSrcScratch, 0, avail)

            var srcIdx = 0
            for (col in 0 until chromaW) {
                chromaDstScratch[col] = if (srcIdx < avail) chromaSrcScratch[srcIdx] else NEUTRAL_CHROMA
                srcIdx += pixelStride
            }
            dst.put(chromaDstScratch, 0, chromaW)
        }
    }

    private fun buildVideoConstraints(iceRestart: Boolean): MediaConstraints = MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        if (iceRestart) {
            mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        }
    }

    private fun extractSdp(message: JsonObject): String? {
        val plain = message.get("sdp")?.takeIf { !it.isJsonNull }?.asString
        if (!plain.isNullOrBlank()) return plain
        val compressed = message.get("z")?.takeIf { !it.isJsonNull }?.asString
        if (!compressed.isNullOrBlank()) {
            val inflated = decompressSdp(compressed)
            if (inflated.isNullOrBlank()) {
                val type = message.get("t")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                Log.w(TAG, "Ignoring $type: failed to decompress SDP (len=${compressed.length})")
                return null
            }
            return inflated
        }
        return null
    }

    private fun extractIceUfrag(sdp: String): String? {
        for (line in sdp.lineSequence()) {
            if (line.startsWith("a=ice-ufrag:")) {
                return line.substringAfter("a=ice-ufrag:").trim()
            }
        }
        return null
    }

    private fun runOnSignalThread(block: () -> Unit) {
        if (closed.get() || signalExecutor.isShutdown) return
        runCatching { signalExecutor.execute(block) }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        private const val TAG = "PvpVideoCall"
        private const val STUN_SERVER_PRIMARY = "stun:stun.l.google.com:19302"
        private const val STUN_SERVER_SECONDARY = "stun:stun1.l.google.com:19302"

        private const val STREAM_ID = "vigil"
        private const val LOCAL_VIDEO_TRACK_ID = "vigil_video"
        private const val GAME_DATA_CHANNEL_LABEL = "game"
        private const val GAME_DATA_CHANNEL_ID = 0
        private const val MAX_DATA_CHANNEL_BUFFERED_BYTES = 64L * 1024L

        private const val MAX_VIDEO_BITRATE_BPS = 1_200_000
        private const val MIN_VIDEO_BITRATE_BPS = 150_000
        private const val MAX_VIDEO_FRAMERATE = 30

        private const val OFFER_RESEND_INTERVAL_MS = 2000L
        private const val MEDIA_FLOWING_RESEND_DELAY_MS = 2000L
        private const val MEDIA_FLOWING_REFRESH_INTERVAL_MS = 3000L
        private const val PEER_FLOWING_EXPIRY_MS = 7000L
        private const val ICE_DISCONNECTED_TIMEOUT_MS = 4000L
        private const val ICE_RESTART_COOLDOWN_MS = 4000L
        private const val STATS_INTERVAL_MS = 1000L
        private const val MEDIA_FLOWING_WINDOW_MS = 2500L
        private const val MAX_ICE_RESTARTS = 3
        private const val MAX_CACHED_CANDIDATES = 64
        private const val MAX_POOL_PER_RESOLUTION = 3
        private const val NEUTRAL_CHROMA: Byte = 128.toByte()

        private val factoryInitialized = AtomicBoolean(false)
        private val gson = Gson()

        /** Nén SDP bằng raw Deflate (`BEST_COMPRESSION`, `nowrap=true`) rồi mã hóa Base64 (`NO_WRAP`). */
        internal fun compressSdp(sdp: String): String? {
            if (sdp.isEmpty()) return null
            return runCatching {
                val input = sdp.toByteArray(Charsets.UTF_8)
                val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
                try {
                    deflater.setInput(input)
                    deflater.finish()
                    val out = ByteArrayOutputStream(input.size)
                    val buf = ByteArray(1024)
                    while (!deflater.finished()) {
                        val count = deflater.deflate(buf)
                        if (count <= 0) {
                            if (deflater.needsInput()) break
                        } else {
                            out.write(buf, 0, count)
                        }
                    }
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                } finally {
                    deflater.end()
                }
            }.getOrNull()
        }

        /** Giải mã Base64 và giải nén raw Inflate (`nowrap=true`) trả về chuỗi SDP gốc. */
        internal fun decompressSdp(zBase64: String): String? {
            if (zBase64.isBlank()) return null
            return runCatching {
                val compressed = Base64.decode(zBase64, Base64.DEFAULT)
                if (compressed.isEmpty()) return@runCatching null
                val inflater = Inflater(true)
                try {
                    inflater.setInput(compressed)
                    val out = ByteArrayOutputStream(compressed.size * 3)
                    val buf = ByteArray(1024)
                    while (!inflater.finished()) {
                        val count = inflater.inflate(buf)
                        if (count <= 0) {
                            if (inflater.needsInput() || inflater.needsDictionary()) break
                        } else {
                            out.write(buf, 0, count)
                        }
                    }
                    if (!inflater.finished()) return@runCatching null
                    String(out.toByteArray(), Charsets.UTF_8)
                } finally {
                    inflater.end()
                }
            }.getOrNull()
        }

        private fun ensureFactoryInitialized(appContext: Context) {
            if (factoryInitialized.compareAndSet(false, true)) {
                val options = PeerConnectionFactory.InitializationOptions
                    .builder(appContext)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(options)
            }
        }
    }
}
