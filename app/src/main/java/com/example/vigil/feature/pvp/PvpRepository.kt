package com.example.vigil.feature.pvp

import android.content.Context
import androidx.camera.core.ImageProxy
import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.PvpLiveState
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.model.PvpRoomSyncState
import com.example.vigil.model.PvpVideoState
import com.example.vigil.network.ApiClient
import com.example.vigil.network.PvpCloudRelay
import com.example.vigil.network.PvpSocket
import com.example.vigil.network.PvpTransport
import com.example.vigil.network.PvpVideoCall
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

    @Volatile private var realtimeSessionGen: Long = 0L
    @Volatile private var peerMessageReceivedOnSocket: Boolean = false
    private val oppFrameCounter = AtomicInteger(0)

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
     * - Phòng `vigil_room_`: dùng trực tiếp PvpCloudRelay (ntfy.sh WebSocket), giữ chế độ JPEG.
     * - Phòng server: ưu tiên PvpSocket (`/ws/pvp`) + WebRTC `PvpVideoCall` (24-30 FPS, mã hóa phần cứng),
     *   đồng thời tự bổ sung PvpCloudRelay chạy song song nếu WebSocket không thông hoặc đối thủ không phản hồi.
     */
    fun connectRealtime(roomId: String, username: String, opponentUsername: String = "") {
        if (roomId.isBlank()) return
        closeRealtime()

        synchronized(transportLock) {
            val sessionGen = ++realtimeSessionGen
            peerMessageReceivedOnSocket = false
            oppFrameCounter.set(0)
            hasLocalState = false
            lastReps = 0
            lastScore = 0
            lastAngle = 165
            lastHint = "Đang vào tư thế"
            _liveState.value = PvpLiveState()
            _videoState.value = PvpVideoState()

            if (roomId.startsWith("vigil_room_")) {
                attachRelayLocked(sessionGen, roomId, username)
            } else {
                var socketRef: PvpSocket? = null
                val socket = PvpSocket(
                    onPeerMessage = { socketRef?.let { markPeerMessageOnSocket(sessionGen, it) } },
                    onReconnectExhausted = { socketRef?.let { addCloudRelayFallback(sessionGen, it, roomId, username) } }
                )
                socketRef = socket

                val call = PvpVideoCall(
                    appContext = appContext,
                    localUsername = username,
                    remoteUsername = opponentUsername,
                    localDeviceId = ApiClient.DEVICE_ID,
                    sendSignal = { json -> socket.sendSignal(json) }
                )
                socket.onSignal = { signal -> call.onSignal(signal) }
                videoCall = call
                videoStateCollectorJob?.cancel()
                videoStateCollectorJob = realtimeScope.launch {
                    call.videoState.collect { vs ->
                        if (realtimeSessionGen == sessionGen) {
                            _videoState.value = vs
                        }
                    }
                }
                call.start()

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

    /** Gửi ngay trạng thái rep, điểm số, góc khớp và gợi ý tư thế qua tất cả kênh thời gian thực đang mở. */
    fun sendState(reps: Int, score: Int, angle: Int, hint: String) {
        hasLocalState = true
        lastReps = reps
        lastScore = score
        lastAngle = angle
        lastHint = hint
        val (sock, relay) = synchronized(transportLock) { socketTransport to relayTransport }
        sock?.sendState(reps, score, angle, hint)
        relay?.sendState(reps, score, angle, hint)
    }

    /**
     * Gửi khung hình JPEG nhị phân dự phòng khi luồng video WebRTC chưa chảy đủ hai chiều.
     * Chỉ dừng gửi khi cả máy cục bộ (`mediaFlowing`) và đối thủ (`peerMediaFlowing`) đều đã xác nhận nhận khung hình WebRTC.
     */
    fun sendFrame(jpeg: ByteArray) {
        if (_videoState.value.canStopJpegFallback) return
        val (sock, relay) = synchronized(transportLock) { socketTransport to relayTransport }
        if (sock != null && sock.state.value.connected) {
            sock.sendFrame(jpeg)
        } else {
            relay?.sendFrame(jpeg)
        }
    }

    /** Gửi tín hiệu hủy/rời trận sớm ngay lập tức qua tất cả kênh thời gian thực đang mở. */
    fun sendForfeit(username: String) {
        val (sock, relay) = synchronized(transportLock) { socketTransport to relayTransport }
        sock?.sendForfeit(username)
        relay?.sendForfeit(username)
    }

    /** Gửi tín hiệu kết thúc trận đấu bình thường (hết giờ 00:00) qua tất cả kênh thời gian thực đang mở. */
    fun sendEnd() {
        val (sock, relay) = synchronized(transportLock) { socketTransport to relayTransport }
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
            hasLocalState = false
            oppFrameCounter.set(0)
        }
        sockToClose?.onSignal = null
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

    private fun attachSocketLocked(sessionGen: Long, socket: PvpSocket, roomId: String, username: String) {
        socketTransport = socket
        socketCollectorJob?.cancel()
        socketCollectorJob = startTransportCollector(
            sessionGen = sessionGen,
            transport = socket,
            fromSocket = true,
            onSocketConnected = {
                scheduleNoPeerFallbackIfNeeded(sessionGen, socket, roomId, username)
                videoCall?.onTransportConnected()
            }
        )
        socket.connect(roomId, username)
        if (hasLocalState) {
            socket.sendState(lastReps, lastScore, lastAngle, lastHint)
        }
    }

    private fun attachRelayLocked(sessionGen: Long, roomId: String, username: String) {
        val relay = PvpCloudRelay()
        relayTransport = relay
        relayCollectorJob?.cancel()
        relayCollectorJob = startTransportCollector(
            sessionGen = sessionGen,
            transport = relay,
            fromSocket = false,
            onSocketConnected = null
        )
        relay.connect(roomId, username)
        if (hasLocalState) {
            relay.sendState(lastReps, lastScore, lastAngle, lastHint)
        }
    }

    private fun startTransportCollector(
        sessionGen: Long,
        transport: PvpTransport,
        fromSocket: Boolean,
        onSocketConnected: (() -> Unit)?
    ): Job = realtimeScope.launch {
        var prev: PvpLiveState? = null
        var lastSeenFrameSeq = 0
        transport.state.collect { incoming ->
            if (realtimeSessionGen != sessionGen) return@collect

            val p = prev
            prev = incoming

            if (fromSocket && incoming.connected && (p == null || !p.connected)) {
                onSocketConnected?.invoke()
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
                fromSocket = fromSocket,
                incoming = incoming,
                stateChanged = stateChanged,
                hasNewFrame = hasNewFrame,
                newFrameSeq = newFrameSeq,
                peerLeftTriggered = peerLeftTriggered,
                peerReturned = peerReturned
            )
        }
    }

    private fun mergeIncomingState(
        sessionGen: Long,
        fromSocket: Boolean,
        incoming: PvpLiveState,
        stateChanged: Boolean,
        hasNewFrame: Boolean,
        newFrameSeq: Int,
        peerLeftTriggered: Boolean,
        peerReturned: Boolean
    ) {
        val (sockState, relayState) = synchronized(transportLock) {
            if (realtimeSessionGen != sessionGen) return
            val s = if (fromSocket) incoming else socketTransport?.state?.value
            val r = if (!fromSocket) incoming else relayTransport?.state?.value
            s to r
        }

        val mergedConnected = (sockState?.connected == true) || (relayState?.connected == true)
        val mergedRtt = when {
            sockState?.connected == true && sockState.rttMs >= 0 -> sockState.rttMs
            relayState?.connected == true && relayState.rttMs >= 0 -> relayState.rttMs
            else -> -1
        }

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
        private const val DEFAULT_OPP_ANGLE = 165
        private const val DEFAULT_OPP_HINT = "Đang vào tư thế"
    }
}
