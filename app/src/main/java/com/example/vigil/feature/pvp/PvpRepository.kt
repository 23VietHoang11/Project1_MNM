package com.example.vigil.feature.pvp

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.PvpLiveState
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.model.PvpRoomSyncState
import com.example.vigil.model.PvpVideoState
import com.example.vigil.model.PvpVideoStatus
import com.example.vigil.network.ApiClient
import com.example.vigil.network.PvpCloudRelay
import com.example.vigil.network.PvpSocket
import com.example.vigil.network.PvpTransport
import com.example.vigil.network.PvpVideoCall
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Repository quản lý Đấu Trường Solo PvP 1v1: danh sách đối thủ, lịch sử đấu, lưu kết quả,
 * ghép trận HTTP, luồng video WebRTC (PvpVideoCall) và kênh truyền tải thời gian thực (PvpSocket + dự phòng PvpCloudRelay).
 * Tầng: Repository (feature/pvp).
 * Bảng SQLite: pvp_matches, users, user_inventory, items.
 * API Server: /api/pvp/finish, /api/pvp/queue/join, /api/pvp/queue/cancel, /api/pvp/room/forfeit và WebSocket /ws/pvp.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient/PvpSocket/PvpVideoCall) chỉ đồng bộ nền, không chặn giao diện.
 */
class PvpRepository(
    private val db: VigilSqlDb,
    private val appContext: Context
) {

    private enum class LiveSource {
        SOCKET,
        RELAY,
        DATA_CHANNEL
    }

    private val realtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val transportLock = Any()

    private val _liveState = MutableStateFlow(PvpLiveState())

    /** Luồng trạng thái PvP thời gian thực (điểm đối thủ, khung hình JPEG, RTT, kết nối). */
    val liveState: StateFlow<PvpLiveState> = _liveState.asStateFlow()

    private val _videoState = MutableStateFlow(PvpVideoState())

    /** Luồng trạng thái video WebRTC thời gian thực (P2P/TURN, FPS, Kbps, kích thước khung hình). */
    val videoState: StateFlow<PvpVideoState> = _videoState.asStateFlow()

    @Volatile
    private var socketTransport: PvpSocket? = null
    @Volatile
    private var relayTransport: PvpCloudRelay? = null
    @Volatile
    private var videoCall: PvpVideoCall? = null
    private var socketCollectorJob: Job? = null
    private var relayCollectorJob: Job? = null
    private var videoStateCollectorJob: Job? = null
    private var connectFallbackJob: Job? = null
    private var noPeerFallbackJob: Job? = null
    private var dcPingJob: Job? = null
    private var dcTransportKeepAliveJob: Job? = null

    @Volatile private var realtimeSessionGen: Long = 0L
    @Volatile private var peerMessageReceivedOnSocket: Boolean = false
    @Volatile private var activeIsCloudRoom: Boolean = false
    @Volatile private var callStartedAtMs: Long = 0L
    @Volatile private var dataChannelRttMs: Int = -1
    private var lastTransportStateSentAtMs: Long = 0L
    private val oppFrameCounter = AtomicInteger(0)
    private val channelStateSeq = AtomicInteger(0)

    @Volatile private var hasLocalState: Boolean = false
    @Volatile private var lastReps: Int = 0
    @Volatile private var lastScore: Int = 0
    @Volatile private var lastAngle: Int = 165
    @Volatile private var lastHint: String = "Đang vào tư thế"

    /** Lấy danh sách đối thủ PvP từ SQLite cục bộ. */
    fun getOpponents(userId: Int): List<PvpOpponent> = db.getPvpOpponents(userId)

    /** Lấy lịch sử các trận đấu Solo PvP 1v1 của người chơi từ SQLite cục bộ. */
    fun getHistory(userId: Int): List<PvpMatchRecord> = db.getPvpHistory(userId)

    /** Ghi nhận kết quả trận đấu PvP và cộng thưởng vàng/XP vào SQLite cục bộ. */
    fun recordMatchLocal(
        userId: Int,
        p1Name: String,
        p2Name: String,
        exercise: String,
        durationSec: Int,
        p1Reps: Int,
        p1Score: Int,
        p2Reps: Int,
        p2Score: Int,
        forfeitedBy: String
    ): PvpMatchRecord = db.recordPvpMatch(
        userId,
        p1Name,
        p2Name,
        exercise,
        durationSec,
        p1Reps,
        p1Score,
        p2Reps,
        p2Score,
        forfeitedBy
    )

    /** Đồng bộ kết quả trận đấu Solo PvP lên máy chủ ở luồng nền. */
    fun syncSaveMatchRemote(
        p1Name: String,
        p2Name: String,
        exercise: String,
        durationSec: Int,
        p1Reps: Int,
        p1Score: Int,
        p2Reps: Int,
        p2Score: Int,
        winnerName: String
    ): Boolean = ApiClient.savePvpMatch(
        p1Name,
        p2Name,
        exercise,
        durationSec,
        p1Reps,
        p1Score,
        p2Reps,
        p2Score,
        winnerName
    )

    /** Gửi tín hiệu tham gia hàng đợi ghép trận trực tuyến PvP 1v1. */
    fun joinQueueRemote(
        username: String,
        avatar: String,
        level: Int,
        attackDamage: Int,
        exercise: String,
        durationSec: Int,
        resetQueue: Boolean
    ): PvpRoomSyncState = ApiClient.joinPvpQueue(
        username,
        avatar,
        level,
        attackDamage,
        exercise,
        durationSec,
        resetQueue
    )

    /** Hủy trạng thái chờ ghép trận trực tuyến của người chơi. */
    fun cancelQueueRemote(username: String) {
        ApiClient.cancelPvpQueue(username)
    }

    /**
     * Khởi tạo và kết nối kênh truyền tải thời gian thực cho phòng PvP sau khi ghép trận.
     * - Cả phòng cloud `vigil_room_` lẫn phòng server đều khởi tạo WebRTC `PvpVideoCall` (24-30 FPS, mã hóa phần cứng).
     * - Phòng `vigil_room_`: dùng PvpCloudRelay (ntfy.sh WebSocket `_s/_v/_r`) cho điểm số, signaling WebRTC và JPEG dự phòng.
     * - Phòng server: ưu tiên PvpSocket (`/ws/pvp`), đồng thời tự bổ sung PvpCloudRelay chạy song song nếu WebSocket không thông hoặc đối thủ không phản hồi.
     */
    fun connectRealtime(roomId: String, username: String, opponentUsername: String = "") {
        if (roomId.isBlank()) return
        closeRealtime()

        synchronized(transportLock) {
            val sessionGen = ++realtimeSessionGen
            val cleanRoomId = roomId.trim()
            val isCloudRoom = cleanRoomId.startsWith("vigil_room_")
            peerMessageReceivedOnSocket = false
            activeIsCloudRoom = isCloudRoom
            callStartedAtMs = SystemClock.elapsedRealtime()
            dataChannelRttMs = -1
            lastTransportStateSentAtMs = 0L
            oppFrameCounter.set(0)
            channelStateSeq.set(0)
            hasLocalState = false
            lastReps = 0
            lastScore = 0
            lastAngle = 165
            lastHint = "Đang vào tư thế"
            _liveState.value = PvpLiveState()
            _videoState.value = PvpVideoState()

            val call = PvpVideoCall(
                appContext = appContext,
                localUsername = username,
                remoteUsername = opponentUsername,
                localDeviceId = ApiClient.DEVICE_ID,
                sendSignal = { json -> sendSignalToActiveTransports(sessionGen, json) },
                remoteDeviceId = extractCloudRemoteDeviceId(cleanRoomId, ApiClient.DEVICE_ID)
            )
            call.onGameMessage = { message -> handleIncomingGameMessage(sessionGen, message) }
            videoCall = call
            videoStateCollectorJob?.cancel()
            videoStateCollectorJob = realtimeScope.launch {
                var prevDcOpen = false
                call.videoState.collect { vs ->
                    if (realtimeSessionGen != sessionGen) return@collect
                    _videoState.value = vs
                    val dcOpen = vs.dataChannelOpen
                    if (dcOpen != prevDcOpen) {
                        prevDcOpen = dcOpen
                        onDataChannelOpenChanged(sessionGen, call, dcOpen)
                    }
                }
            }
            call.start()

            if (isCloudRoom) {
                attachRelayLocked(sessionGen, cleanRoomId, username)
            } else {
                var socketRef: PvpSocket? = null
                val socket = PvpSocket(
                    onPeerMessage = { socketRef?.let { markPeerMessageOnSocket(sessionGen, it) } },
                    onReconnectExhausted = { socketRef?.let { addCloudRelayFallback(sessionGen, it, roomId, username) } }
                )
                socketRef = socket
                socket.onSignal = { signal -> call.onSignal(signal) }

                attachSocketLocked(sessionGen, socket, roomId, username)

                connectFallbackJob = realtimeScope.launch {
                    delay(WS_FALLBACK_TIMEOUT_MS)
                    val shouldAddRelay = synchronized(transportLock) {
                        realtimeSessionGen == sessionGen &&
                            socketTransport === socket &&
                            relayTransport == null &&
                            !socket.state.value.connected
                    }
                    if (shouldAddRelay) {
                        addCloudRelayFallback(sessionGen, socket, roomId, username)
                    }
                }
            }
        }
    }

    /** Đẩy khung hình YUV từ CameraX vào kênh video WebRTC hiện tại. */
    fun pushCameraFrame(image: ImageProxy) {
        videoCall?.pushCameraFrame(image)
    }

    /** Gắn SurfaceViewRenderer hiển thị luồng video WebRTC của đối thủ. */
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        videoCall?.attachRemoteRenderer(renderer)
    }

    /** Gỡ SurfaceViewRenderer khỏi luồng video WebRTC của đối thủ. */
    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        videoCall?.detachRemoteRenderer(renderer)
    }

    /**
     * Gửi trạng thái rep, điểm số, góc khớp và gợi ý tư thế sang đối thủ.
     * Khi WebRTC DataChannel đang mở, gửi P2P qua DataChannel trước và hạ tần suất gửi qua transport
     * xuống mức giữ nhịp 10 giây/lần để tiết kiệm ngân sách ntfy.sh; khi kênh đóng thì gửi thẳng qua transport như cũ.
     */
    fun sendState(reps: Int, score: Int, angle: Int, hint: String) {
        val call: PvpVideoCall?
        val sock: PvpSocket?
        val relay: PvpCloudRelay?
        synchronized(transportLock) {
            hasLocalState = true
            lastReps = reps
            lastScore = score
            lastAngle = angle
            lastHint = hint
            call = videoCall
            sock = socketTransport
            relay = relayTransport
        }

        val dcOpen = call?.videoState?.value?.dataChannelOpen == true
        val sentOverChannel = if (dcOpen) {
            call?.sendGameMessage(buildCanonicalStateJson(reps, score, angle, hint)) == true
        } else {
            false
        }

        val now = SystemClock.elapsedRealtime()
        val shouldSendToTransports = if (sentOverChannel) {
            synchronized(transportLock) {
                if (now - lastTransportStateSentAtMs >= TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS) {
                    lastTransportStateSentAtMs = now
                    true
                } else {
                    false
                }
            }
        } else {
            synchronized(transportLock) {
                lastTransportStateSentAtMs = now
            }
            true
        }

        if (shouldSendToTransports) {
            sock?.sendState(reps, score, angle, hint)
            relay?.sendState(reps, score, angle, hint)
        }
    }

    /**
     * Gửi khung hình JPEG nhị phân dự phòng khi luồng video WebRTC chưa chảy đủ hai chiều.
     * - Dừng gửi khi cả hai chiều WebRTC đều đang chảy (`canStopJpegFallback`).
     * - Với phòng cloud (`vigil_room_`), tạm không publish JPEG lên `_v` trong 8 giây đầu khi WebRTC đang CONNECTING
     *   (chưa FAILED) để nhường ngân sách publish ntfy.sh cho signaling; quá 8 giây mà chưa thông hoặc khi FAILED thì gửi lại JPEG.
     */
    fun sendFrame(jpeg: ByteArray) {
        val vs = videoCall?.videoState?.value ?: _videoState.value
        if (vs.canStopJpegFallback) return
        var sock: PvpSocket? = null
        var relay: PvpCloudRelay? = null
        var isCloud = false
        var startedMs = 0L
        synchronized(transportLock) {
            sock = socketTransport
            relay = relayTransport
            isCloud = activeIsCloudRoom
            startedMs = callStartedAtMs
        }
        val activeSock = sock
        if (activeSock != null && activeSock.state.value.connected) {
            activeSock.sendFrame(jpeg)
        } else {
            if (isCloud &&
                vs.status != PvpVideoStatus.FAILED &&
                startedMs > 0L &&
                (SystemClock.elapsedRealtime() - startedMs) < CLOUD_CONNECTING_JPEG_HOLD_MS
            ) {
                return
            }
            relay?.sendFrame(jpeg)
        }
    }

    /** Gửi tín hiệu hủy/rời trận sớm qua DataChannel trước (nếu mở) và vẫn gửi qua tất cả transport đang mở. */
    fun sendForfeit(username: String) {
        val (call, sock, relay) = synchronized(transportLock) {
            Triple(videoCall, socketTransport, relayTransport)
        }
        if (call?.videoState?.value?.dataChannelOpen == true) {
            val payload = JsonObject().apply {
                addProperty("t", "forfeit")
                addProperty("by", username)
            }
            call.sendGameMessage(payload.toString())
        }
        sock?.sendForfeit(username)
        relay?.sendForfeit(username)
    }

    /** Gửi tín hiệu kết thúc trận đấu bình thường (hết giờ 00:00) qua DataChannel trước (nếu mở) và vẫn gửi qua tất cả transport. */
    fun sendEnd() {
        val (call, sock, relay) = synchronized(transportLock) {
            Triple(videoCall, socketTransport, relayTransport)
        }
        if (call?.videoState?.value?.dataChannelOpen == true) {
            call.sendGameMessage("{\"t\":\"end\"}")
        }
        sock?.sendEnd()
        relay?.sendEnd()
    }

    /** Đóng mọi kết nối truyền tải thời gian thực, phiên WebRTC, hủy tác vụ fallback và đặt lại trạng thái phòng đấu sạch. */
    fun closeRealtime() {
        val sockToClose: PvpSocket?
        val relayToClose: PvpCloudRelay?
        val callToClose: PvpVideoCall?
        synchronized(transportLock) {
            realtimeSessionGen++
            connectFallbackJob?.cancel()
            connectFallbackJob = null
            noPeerFallbackJob?.cancel()
            noPeerFallbackJob = null
            dcPingJob?.cancel()
            dcPingJob = null
            dcTransportKeepAliveJob?.cancel()
            dcTransportKeepAliveJob = null
            socketCollectorJob?.cancel()
            socketCollectorJob = null
            relayCollectorJob?.cancel()
            relayCollectorJob = null
            videoStateCollectorJob?.cancel()
            videoStateCollectorJob = null
            sockToClose = socketTransport
            socketTransport = null
            relayToClose = relayTransport
            relayTransport = null
            callToClose = videoCall
            videoCall = null
            peerMessageReceivedOnSocket = false
            activeIsCloudRoom = false
            callStartedAtMs = 0L
            dataChannelRttMs = -1
            lastTransportStateSentAtMs = 0L
            hasLocalState = false
            oppFrameCounter.set(0)
            channelStateSeq.set(0)
        }
        sockToClose?.onSignal = null
        relayToClose?.onSignal = null
        callToClose?.onGameMessage = null
        callToClose?.close()
        sockToClose?.close()
        relayToClose?.close()
        _liveState.value = PvpLiveState()
        _videoState.value = PvpVideoState()
    }

    /** Gửi tín hiệu rời/hủy trận sớm tới endpoint HTTP dự phòng của phòng đấu PvP. */
    fun forfeitRoomRemote(roomId: String, username: String, reps: Int, score: Int) {
        ApiClient.forfeitPvpRoom(roomId, username, reps, score)
    }

    private fun sendSignalToActiveTransports(sessionGen: Long, json: String): Boolean {
        val (call, sock, relay) = synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen) return false
            Triple(videoCall, socketTransport, relayTransport)
        }
        if (isRtcFlowingSignal(json) && call != null && call.videoState.value.dataChannelOpen) {
            if (call.sendGameMessage(json)) return true
        }
        var sent = false
        if (sock != null && sock.state.value.connected) {
            if (sock.sendSignal(json)) sent = true
        }
        if (relay != null) {
            if (relay.sendSignal(json)) sent = true
        }
        return sent
    }

    private fun isRtcFlowingSignal(json: String): Boolean {
        if (!json.contains("rtc_flowing")) return false
        val obj = runCatching { gson.fromJson(json, JsonObject::class.java) }.getOrNull() ?: return false
        return obj.get("t")?.takeIf { !it.isJsonNull }?.asString == "rtc_flowing"
    }

    private fun buildCanonicalStateJson(reps: Int, score: Int, angle: Int, hint: String): String {
        return JsonObject().apply {
            addProperty("t", "state")
            addProperty("reps", reps)
            addProperty("score", score)
            addProperty("angle", angle)
            addProperty("hint", hint)
            addProperty("seq", channelStateSeq.incrementAndGet())
        }.toString()
    }

    private fun onDataChannelOpenChanged(sessionGen: Long, call: PvpVideoCall, dcOpen: Boolean) {
        val sock: PvpSocket?
        val relay: PvpCloudRelay?
        val sendNow: Boolean
        val reps: Int
        val score: Int
        val angle: Int
        val hint: String

        synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen || videoCall !== call) return
            sock = socketTransport
            relay = relayTransport
            sendNow = hasLocalState
            reps = lastReps
            score = lastScore
            angle = lastAngle
            hint = lastHint

            dcPingJob?.cancel()
            dcPingJob = null
            dcTransportKeepAliveJob?.cancel()
            dcTransportKeepAliveJob = null

            if (dcOpen) {
                dcPingJob = realtimeScope.launch {
                    while (realtimeSessionGen == sessionGen) {
                        val activeCall = synchronized(transportLock) {
                            if (realtimeSessionGen == sessionGen) videoCall else null
                        } ?: break
                        if (!activeCall.videoState.value.dataChannelOpen) break
                        val ping = JsonObject().apply {
                            addProperty("t", "ping")
                            addProperty("ts", SystemClock.elapsedRealtime())
                        }
                        activeCall.sendGameMessage(ping.toString())
                        delay(DC_PING_INTERVAL_MS)
                    }
                }
                dcTransportKeepAliveJob = realtimeScope.launch {
                    while (realtimeSessionGen == sessionGen) {
                        delay(TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS)
                        if (realtimeSessionGen != sessionGen) break
                        var activeCall: PvpVideoCall? = null
                        var activeSock: PvpSocket? = null
                        var activeRelay: PvpCloudRelay? = null
                        var due = false
                        var snapReps = 0
                        var snapScore = 0
                        var snapAngle = DEFAULT_OPP_ANGLE
                        var snapHint = DEFAULT_OPP_HINT
                        synchronized(transportLock) {
                            if (realtimeSessionGen == sessionGen) {
                                activeCall = videoCall
                                activeSock = socketTransport
                                activeRelay = relayTransport
                                val now = SystemClock.elapsedRealtime()
                                val stillOpen = activeCall?.videoState?.value?.dataChannelOpen == true
                                if (stillOpen && hasLocalState &&
                                    (now - lastTransportStateSentAtMs) >= TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS - 100L
                                ) {
                                    lastTransportStateSentAtMs = now
                                    snapReps = lastReps
                                    snapScore = lastScore
                                    snapAngle = lastAngle
                                    snapHint = lastHint
                                    due = true
                                }
                            }
                        }
                        if (activeCall == null) break
                        if (due) {
                            activeSock?.sendState(snapReps, snapScore, snapAngle, snapHint)
                            activeRelay?.sendState(snapReps, snapScore, snapAngle, snapHint)
                        }
                    }
                }
            } else {
                dataChannelRttMs = -1
                if (sendNow) {
                    lastTransportStateSentAtMs = SystemClock.elapsedRealtime()
                }
            }
        }

        val transportIntervalMs = if (dcOpen) TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS else 0L
        sock?.setStateKeepAliveIntervalMs(transportIntervalMs)
        relay?.setStateKeepAliveIntervalMs(transportIntervalMs)

        if (dcOpen) {
            if (sendNow) {
                call.sendGameMessage(buildCanonicalStateJson(reps, score, angle, hint))
            }
        } else if (sendNow) {
            sock?.sendState(reps, score, angle, hint)
            relay?.sendState(reps, score, angle, hint)
        }

        refreshConnectionAndRtt(sessionGen)
    }

    private fun handleIncomingGameMessage(sessionGen: Long, message: JsonObject) {
        val activeCall = synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen) return
            videoCall
        }
        val type = message.get("t")?.takeIf { !it.isJsonNull }?.asString ?: return
        when (type) {
            "state" -> {
                val reps = message.get("reps")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                val score = message.get("score")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                val angle = message.get("angle")?.takeIf { !it.isJsonNull }?.asInt
                val hint = message.get("hint")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val cur = _liveState.value
                val incoming = PvpLiveState(
                    connected = true,
                    oppReps = reps,
                    oppScore = score,
                    oppAngle = angle ?: cur.oppAngle,
                    oppHint = if (hint.isNotBlank()) hint else cur.oppHint,
                    peerLeft = false
                )
                mergeIncomingState(
                    sessionGen = sessionGen,
                    source = LiveSource.DATA_CHANNEL,
                    incoming = incoming,
                    stateChanged = true,
                    hasNewFrame = false,
                    newFrameSeq = 0,
                    peerLeftTriggered = false,
                    peerReturned = cur.peerLeft
                )
            }

            "forfeit" -> {
                val by = message.get("by")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                if (by.isNotBlank()) {
                    mergeIncomingState(
                        sessionGen = sessionGen,
                        source = LiveSource.DATA_CHANNEL,
                        incoming = PvpLiveState(connected = true, forfeitedBy = by),
                        stateChanged = false,
                        hasNewFrame = false,
                        newFrameSeq = 0,
                        peerLeftTriggered = false,
                        peerReturned = false
                    )
                }
            }

            "end" -> {
                mergeIncomingState(
                    sessionGen = sessionGen,
                    source = LiveSource.DATA_CHANNEL,
                    incoming = PvpLiveState(connected = true, peerFinished = true),
                    stateChanged = false,
                    hasNewFrame = false,
                    newFrameSeq = 0,
                    peerLeftTriggered = false,
                    peerReturned = false
                )
            }

            "rtc_flowing" -> {
                activeCall?.onSignal(message)
            }

            "ping" -> {
                val ts = message.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: return
                val pong = JsonObject().apply {
                    addProperty("t", "pong")
                    addProperty("ts", ts)
                }
                activeCall?.sendGameMessage(pong.toString())
            }

            "pong" -> {
                val ts = message.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: return
                val now = SystemClock.elapsedRealtime()
                if (ts <= 0L || ts > now) return
                val rtt = (now - ts).toInt().coerceAtLeast(0)
                synchronized(transportLock) {
                    if (realtimeSessionGen != sessionGen) return
                    dataChannelRttMs = rtt
                }
                refreshConnectionAndRtt(sessionGen)
            }
        }
    }

    private fun extractCloudRemoteDeviceId(roomId: String, localDeviceId: String): String {
        val cleanRoom = roomId.trim()
        val cleanLocal = localDeviceId.trim()
        if (!cleanRoom.startsWith("vigil_room_") || cleanLocal.isEmpty()) return ""
        val parts = cleanRoom.removePrefix("vigil_room_").split("_")
        if (parts.size < 2) return ""
        val d1 = parts[0].trim()
        val d2 = parts[1].trim()
        return when {
            d1 == cleanLocal && d2.isNotEmpty() && d2 != cleanLocal -> d2
            d2 == cleanLocal && d1.isNotEmpty() && d1 != cleanLocal -> d1
            else -> ""
        }
    }

    private fun attachSocketLocked(sessionGen: Long, socket: PvpSocket, roomId: String, username: String) {
        socketTransport = socket
        val dcOpen = videoCall?.videoState?.value?.dataChannelOpen == true
        socketCollectorJob?.cancel()
        socketCollectorJob = startTransportCollector(
            sessionGen = sessionGen,
            transport = socket,
            source = LiveSource.SOCKET,
            onConnected = {
                scheduleNoPeerFallbackIfNeeded(sessionGen, socket, roomId, username)
                videoCall?.onTransportConnected()
            }
        )
        socket.connect(roomId, username)
        if (dcOpen) {
            socket.setStateKeepAliveIntervalMs(TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS)
        } else if (hasLocalState) {
            lastTransportStateSentAtMs = SystemClock.elapsedRealtime()
            socket.sendState(lastReps, lastScore, lastAngle, lastHint)
        }
    }

    private fun attachRelayLocked(sessionGen: Long, roomId: String, username: String) {
        val relay = PvpCloudRelay()
        relay.onSignal = { signal ->
            val activeCall = synchronized(transportLock) {
                if (realtimeSessionGen == sessionGen) videoCall else null
            }
            activeCall?.onSignal(signal)
        }
        relayTransport = relay
        val dcOpen = videoCall?.videoState?.value?.dataChannelOpen == true
        relayCollectorJob?.cancel()
        relayCollectorJob = startTransportCollector(
            sessionGen = sessionGen,
            transport = relay,
            source = LiveSource.RELAY,
            onConnected = {
                videoCall?.onTransportConnected()
            }
        )
        relay.connect(roomId, username)
        if (dcOpen) {
            relay.setStateKeepAliveIntervalMs(TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS)
        } else if (hasLocalState) {
            lastTransportStateSentAtMs = SystemClock.elapsedRealtime()
            relay.sendState(lastReps, lastScore, lastAngle, lastHint)
        }
    }

    private fun startTransportCollector(
        sessionGen: Long,
        transport: PvpTransport,
        source: LiveSource,
        onConnected: (() -> Unit)?
    ): Job = realtimeScope.launch {
        var prev: PvpLiveState? = null
        var lastSeenFrameSeq = 0
        transport.state.collect { incoming ->
            if (realtimeSessionGen != sessionGen) return@collect

            val p = prev
            prev = incoming

            if (incoming.connected && (p == null || !p.connected)) {
                onConnected?.invoke()
            }

            val hasNewFrame = incoming.oppFrame != null && incoming.oppFrameSeq > lastSeenFrameSeq
            val newFrameSeq = if (hasNewFrame) {
                lastSeenFrameSeq = incoming.oppFrameSeq
                oppFrameCounter.incrementAndGet()
            } else {
                0
            }

            val stateChanged = if (p == null) {
                incoming.oppReps > 0 ||
                    incoming.oppScore > 0 ||
                    incoming.oppAngle != DEFAULT_OPP_ANGLE ||
                    incoming.oppHint != DEFAULT_OPP_HINT
            } else {
                incoming.oppReps != p.oppReps ||
                    incoming.oppScore != p.oppScore ||
                    incoming.oppAngle != p.oppAngle ||
                    incoming.oppHint != p.oppHint
            }
            val peerLeftTriggered = incoming.peerLeft && (p == null || !p.peerLeft)
            val peerReturned = p != null && p.peerLeft && !incoming.peerLeft

            mergeIncomingState(
                sessionGen = sessionGen,
                source = source,
                incoming = incoming,
                stateChanged = stateChanged,
                hasNewFrame = hasNewFrame,
                newFrameSeq = newFrameSeq,
                peerLeftTriggered = peerLeftTriggered,
                peerReturned = peerReturned
            )
        }
    }

    private fun computeConnectionAndRtt(
        sockState: PvpLiveState?,
        relayState: PvpLiveState?,
        dcOpen: Boolean,
        dcRttMs: Int
    ): Pair<Boolean, Int> {
        val mergedConnected = dcOpen || (sockState?.connected == true) || (relayState?.connected == true)
        val mergedRtt = when {
            dcOpen && dcRttMs >= 0 -> dcRttMs
            sockState?.connected == true && sockState.rttMs >= 0 -> sockState.rttMs
            relayState?.connected == true && relayState.rttMs >= 0 -> relayState.rttMs
            else -> -1
        }
        return mergedConnected to mergedRtt
    }

    private fun refreshConnectionAndRtt(sessionGen: Long) {
        val sockState: PvpLiveState?
        val relayState: PvpLiveState?
        val dcOpen: Boolean
        val dcRtt: Int
        synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen) return
            sockState = socketTransport?.state?.value
            relayState = relayTransport?.state?.value
            dcOpen = videoCall?.videoState?.value?.dataChannelOpen == true
            dcRtt = dataChannelRttMs
        }
        val (mergedConnected, mergedRtt) = computeConnectionAndRtt(sockState, relayState, dcOpen, dcRtt)
        _liveState.update { cur ->
            if (realtimeSessionGen != sessionGen) return@update cur
            if (cur.connected == mergedConnected && cur.rttMs == mergedRtt) {
                cur
            } else {
                cur.copy(connected = mergedConnected, rttMs = mergedRtt)
            }
        }
    }

    private fun mergeIncomingState(
        sessionGen: Long,
        source: LiveSource,
        incoming: PvpLiveState,
        stateChanged: Boolean,
        hasNewFrame: Boolean,
        newFrameSeq: Int,
        peerLeftTriggered: Boolean,
        peerReturned: Boolean
    ) {
        val sockState: PvpLiveState?
        val relayState: PvpLiveState?
        val dcOpen: Boolean
        val dcRtt: Int
        synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen) return
            sockState = if (source == LiveSource.SOCKET) incoming else socketTransport?.state?.value
            relayState = if (source == LiveSource.RELAY) incoming else relayTransport?.state?.value
            dcOpen = (source == LiveSource.DATA_CHANNEL) ||
                (videoCall?.videoState?.value?.dataChannelOpen == true)
            dcRtt = dataChannelRttMs
        }

        val (mergedConnected, mergedRtt) = computeConnectionAndRtt(sockState, relayState, dcOpen, dcRtt)

        _liveState.update { cur ->
            if (realtimeSessionGen != sessionGen) return@update cur
            val mergedPeerFinished = cur.peerFinished || incoming.peerFinished
            val mergedPeerLeft = when {
                hasNewFrame || stateChanged || peerReturned -> false
                peerLeftTriggered -> true
                else -> cur.peerLeft
            }
            cur.copy(
                connected = mergedConnected,
                oppReps = maxOf(cur.oppReps, incoming.oppReps),
                oppScore = maxOf(cur.oppScore, incoming.oppScore),
                oppAngle = if (stateChanged) incoming.oppAngle else cur.oppAngle,
                oppHint = if (stateChanged && incoming.oppHint.isNotBlank()) incoming.oppHint else cur.oppHint,
                oppFrame = if (hasNewFrame) incoming.oppFrame else cur.oppFrame,
                oppFrameSeq = if (hasNewFrame) maxOf(cur.oppFrameSeq + 1, newFrameSeq) else cur.oppFrameSeq,
                forfeitedBy = cur.forfeitedBy.ifBlank { incoming.forfeitedBy },
                peerLeft = mergedPeerLeft,
                peerFinished = mergedPeerFinished,
                rttMs = mergedRtt
            )
        }
    }

    private fun markPeerMessageOnSocket(sessionGen: Long, socket: PvpSocket) {
        synchronized(transportLock) {
            if (realtimeSessionGen == sessionGen && socketTransport === socket) {
                peerMessageReceivedOnSocket = true
                noPeerFallbackJob?.cancel()
                noPeerFallbackJob = null
            }
        }
    }

    private fun scheduleNoPeerFallbackIfNeeded(
        sessionGen: Long,
        socket: PvpSocket,
        roomId: String,
        username: String
    ) {
        synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen ||
                socketTransport !== socket ||
                relayTransport != null ||
                peerMessageReceivedOnSocket ||
                noPeerFallbackJob != null
            ) {
                return
            }
            noPeerFallbackJob = realtimeScope.launch {
                delay(NO_PEER_FALLBACK_TIMEOUT_MS)
                val shouldAddRelay = synchronized(transportLock) {
                    realtimeSessionGen == sessionGen &&
                        socketTransport === socket &&
                        relayTransport == null &&
                        !peerMessageReceivedOnSocket
                }
                if (shouldAddRelay) {
                    addCloudRelayFallback(sessionGen, socket, roomId, username)
                }
            }
        }
    }

    private fun addCloudRelayFallback(
        sessionGen: Long,
        expectedSocket: PvpSocket,
        roomId: String,
        username: String
    ) {
        synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen ||
                socketTransport !== expectedSocket ||
                relayTransport != null
            ) {
                return
            }
            connectFallbackJob?.cancel()
            connectFallbackJob = null
            noPeerFallbackJob?.cancel()
            noPeerFallbackJob = null
            // Bổ sung Cloud Relay chạy song song, giữ PvpSocket tiếp tục kết nối lại
            attachRelayLocked(sessionGen, roomId, username)
        }
    }

    companion object {
        private const val WS_FALLBACK_TIMEOUT_MS = 2500L
        private const val NO_PEER_FALLBACK_TIMEOUT_MS = 3500L
        private const val CLOUD_CONNECTING_JPEG_HOLD_MS = 8000L
        private const val TRANSPORT_KEEP_ALIVE_WHEN_DC_OPEN_MS = 10_000L
        private const val DC_PING_INTERVAL_MS = 2000L
        private const val DEFAULT_OPP_ANGLE = 165
        private const val DEFAULT_OPP_HINT = "Đang vào tư thế"

        private val gson = Gson()
    }
}
