package com.example.vigil.network

import android.os.SystemClock
import com.example.vigil.model.PvpLiveState
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Client WebSocket thời gian thực cho Đấu Trường Solo PvP 1v1.
 * WebSocket giữ một kết nối mở, gửi điểm ngay khi đổi, gửi khung hình nhị phân, bỏ khung cũ nếu mạng chậm.
 * Ngoài ra tự động đo độ trễ RTT mỗi 2 giây, gửi lại trạng thái giữ nhịp mỗi 1 giây và tự kết nối lại khi rớt mạng.
 */
class PvpSocket(
    private val onPeerMessage: (() -> Unit)? = null,
    private val onReconnectExhausted: (() -> Unit)? = null
) : PvpTransport {

    private data class StateSnapshot(
        val reps: Int,
        val score: Int,
        val angle: Int,
        val hint: String
    )

    private val lock = Any()
    private val _state = MutableStateFlow(PvpLiveState())

    /** Luồng trạng thái thời gian thực (điểm, rep, góc khớp, khung hình JPEG, RTT, kết nối) an toàn đa luồng. */
    override val state: StateFlow<PvpLiveState> = _state.asStateFlow()

    /** Bộ lắng nghe gói tin báo hiệu WebRTC (`rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing`) từ đối thủ. */
    @Volatile
    override var onSignal: ((JsonObject) -> Unit)? = null

    private val stateSeq = AtomicInteger(0)

    private var activeRoomId: String = ""
    private var activeUsername: String = ""
    private var activeWs: WebSocket? = null
    private var closed: Boolean = true
    private var reconnectAttempt: Int = 0
    private var reconnectExhaustedNotified: Boolean = false

    private var lastState: StateSnapshot? = null
    private var lastStateSentAtMs: Long = 0L
    private var stateKeepAliveIntervalMs: Long = KEEP_ALIVE_MS

    private var scheduler: ScheduledExecutorService? = null
    private var keepAliveFuture: ScheduledFuture<*>? = null
    private var pingFuture: ScheduledFuture<*>? = null
    private var reconnectFuture: ScheduledFuture<*>? = null

    /**
     * Mở kết nối WebSocket tới server (`/ws/pvp`) cho phòng đấu [roomId] của người chơi [username].
     * Tự động khởi chạy bộ gửi lại trạng thái giữ nhịp (1 giây) và đo độ trễ RTT (2 giây).
     */
    override fun connect(roomId: String, username: String) {
        if (roomId.isBlank()) return
        close()

        synchronized(lock) {
            activeRoomId = roomId
            activeUsername = username
            closed = false
            reconnectAttempt = 0
            reconnectExhaustedNotified = false
            lastState = null
            lastStateSentAtMs = 0L
            stateKeepAliveIntervalMs = KEEP_ALIVE_MS
            stateSeq.set(0)
            _state.value = PvpLiveState()

            val exec = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "Vigil-PvpSocket").apply { isDaemon = true }
            }
            scheduler = exec

            // Giữ nhịp gửi lại trạng thái cuối mỗi 1 giây để tự hồi phục nếu mất gói
            keepAliveFuture = exec.scheduleWithFixedDelay({
                resendLastStateIfIdle()
            }, KEEP_ALIVE_MS, KEEP_ALIVE_MS, TimeUnit.MILLISECONDS)

            // Gửi ping đo độ trễ RTT mỗi 2 giây
            pingFuture = exec.scheduleWithFixedDelay({
                sendPingNow()
            }, PING_INTERVAL_MS, PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
        }

        openSocket()
    }

    /**
     * Đóng kết nối WebSocket, gửi tín hiệu rời phòng (`bye`) và dừng mọi tác vụ chạy nền.
     */
    override fun close() {
        val wsToClose: WebSocket?
        val execToStop: ScheduledExecutorService?

        synchronized(lock) {
            if (closed && activeWs == null && scheduler == null) return
            closed = true
            reconnectFuture?.cancel(false)
            keepAliveFuture?.cancel(false)
            pingFuture?.cancel(false)
            reconnectFuture = null
            keepAliveFuture = null
            pingFuture = null

            wsToClose = activeWs
            activeWs = null
            execToStop = scheduler
            scheduler = null
        }

        runCatching { wsToClose?.send("{\"t\":\"bye\"}") }
        runCatching { wsToClose?.close(1000, "closed") }
        runCatching { execToStop?.shutdownNow() }
        _state.update { it.copy(connected = false, rttMs = -1) }
    }

    /**
     * Gửi ngay trạng thái điểm số, số rep, góc khớp và gợi ý tư thế dưới dạng JSON text nhẹ.
     * Bỏ qua nếu trạng thái trùng hệt lần gửi trước; trạng thái mới nhất vẫn được gửi lặp lại mỗi 1 giây.
     */
    override fun sendState(reps: Int, score: Int, angle: Int, hint: String) {
        val snapshot = StateSnapshot(reps, score, angle, hint)
        val ws: WebSocket?
        synchronized(lock) {
            if (closed) return
            if (snapshot == lastState) return
            lastState = snapshot
            lastStateSentAtMs = SystemClock.elapsedRealtime()
            ws = activeWs
        }
        if (ws != null) {
            ws.send(buildStateJson(snapshot))
        }
    }

    /**
     * Gửi một khung hình JPEG nhị phân trực tiếp qua WebSocket (không mã hóa Base64).
     * Nếu hàng đợi gửi đang vượt quá 20 KB (mạng chậm), khung hình sẽ bị bỏ qua ngay để tránh trễ video và không chặn điểm số.
     */
    override fun sendFrame(jpeg: ByteArray) {
        if (jpeg.isEmpty()) return
        val ws = synchronized(lock) {
            if (closed) null else activeWs
        } ?: return

        if (ws.queueSize() > MAX_FRAME_QUEUE_BYTES) {
            return
        }
        ws.send(jpeg.toByteString())
    }

    /**
     * Gửi thông báo hủy/rời trận sớm (`forfeit`) để đối thủ dừng trận ngay lập tức.
     */
    override fun sendForfeit(username: String) {
        val ws = synchronized(lock) {
            if (closed) null else activeWs
        } ?: return

        val obj = JsonObject().apply {
            addProperty("t", "forfeit")
            addProperty("by", username)
        }
        ws.send(obj.toString())
    }

    /**
     * Gửi thông báo kết thúc trận bình thường (`end`) khi hết giờ trước khi đóng kết nối.
     */
    override fun sendEnd() {
        val ws = synchronized(lock) {
            if (closed) null else activeWs
        } ?: return

        ws.send("{\"t\":\"end\"}")
    }

    /**
     * Gửi gói tin báo hiệu WebRTC (`rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing`) dạng JSON text thô.
     * Giữ nguyên SDP thuần (không nén) trên kênh WebSocket server trực tiếp.
     */
    override fun sendSignal(json: String): Boolean {
        if (json.isBlank()) return false
        val ws = synchronized(lock) {
            if (closed) null else activeWs
        } ?: return false
        return ws.send(json)
    }

    override fun setStateKeepAliveIntervalMs(intervalMs: Long) {
        synchronized(lock) {
            stateKeepAliveIntervalMs = if (intervalMs > 0L) intervalMs else KEEP_ALIVE_MS
        }
    }

    private fun openSocket() {
        val url: String
        synchronized(lock) {
            if (closed) return
            url = buildWsUrl(activeRoomId, activeUsername)
        }

        val request = Request.Builder().url(url).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val pendingState: StateSnapshot?
                synchronized(lock) {
                    if (closed || webSocket !== activeWs) {
                        webSocket.close(1000, "stale")
                        return
                    }
                    reconnectAttempt = 0
                    reconnectExhaustedNotified = false
                    pendingState = lastState
                    if (pendingState != null) {
                        lastStateSentAtMs = SystemClock.elapsedRealtime()
                    }
                }
                _state.update { it.copy(connected = true) }

                if (pendingState != null) {
                    webSocket.send(buildStateJson(pendingState))
                }
                sendPingOn(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val isActive = synchronized(lock) { !closed && webSocket === activeWs }
                if (!isActive) return

                val obj = runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull() ?: return
                val type = obj.get("t")?.takeIf { !it.isJsonNull }?.asString ?: return

                if (type.startsWith("rtc_")) {
                    onSignal?.invoke(obj)
                    onPeerMessage?.invoke()
                    return
                }

                when (type) {
                    "pong" -> {
                        val ts = obj.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: return
                        val rtt = (SystemClock.elapsedRealtime() - ts).toInt().coerceAtLeast(0)
                        _state.update { it.copy(rttMs = rtt) }
                    }

                    "state" -> {
                        val reps = obj.get("reps")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                        val score = obj.get("score")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                        val angle = obj.get("angle")?.takeIf { !it.isJsonNull }?.asInt
                        val hint = obj.get("hint")?.takeIf { !it.isJsonNull }?.asString
                        _state.update { cur ->
                            cur.copy(
                                oppReps = maxOf(cur.oppReps, reps),
                                oppScore = maxOf(cur.oppScore, score),
                                oppAngle = angle ?: cur.oppAngle,
                                oppHint = if (!hint.isNullOrBlank()) hint else cur.oppHint,
                                peerLeft = false
                            )
                        }
                        onPeerMessage?.invoke()
                    }

                    "forfeit" -> {
                        val by = obj.get("by")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                        if (by.isNotBlank()) {
                            _state.update { cur ->
                                cur.copy(forfeitedBy = cur.forfeitedBy.ifBlank { by })
                            }
                        }
                    }

                    "end" -> {
                        _state.update { it.copy(peerFinished = true) }
                    }

                    "peer_left", "bye" -> {
                        _state.update { it.copy(peerLeft = true) }
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val isActive = synchronized(lock) { !closed && webSocket === activeWs }
                if (!isActive) return

                val jpeg = bytes.toByteArray()
                if (jpeg.isEmpty()) return
                _state.update { cur ->
                    cur.copy(
                        oppFrame = jpeg,
                        oppFrameSeq = cur.oppFrameSeq + 1,
                        peerLeft = false
                    )
                }
                onPeerMessage?.invoke()
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val shouldRetry = synchronized(lock) {
                    if (webSocket !== activeWs) return
                    activeWs = null
                    !closed && code != CLOSE_CODE_ROOM_FULL
                }
                _state.update { it.copy(connected = false, rttMs = -1) }
                if (shouldRetry) {
                    scheduleReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val shouldRetry = synchronized(lock) {
                    if (webSocket !== activeWs) return
                    activeWs = null
                    !closed
                }
                _state.update { it.copy(connected = false, rttMs = -1) }
                if (shouldRetry) {
                    scheduleReconnect()
                }
            }
        }

        synchronized(lock) {
            if (closed) return
            activeWs = wsClient.newWebSocket(request, listener)
        }
    }

    private fun scheduleReconnect() {
        var exhausted = false
        synchronized(lock) {
            if (closed) return
            if (reconnectAttempt >= BACKOFF_DELAYS_MS.size) {
                if (!reconnectExhaustedNotified) {
                    reconnectExhaustedNotified = true
                    exhausted = true
                }
            } else {
                val existing = reconnectFuture
                if (existing != null && !existing.isDone) return
                val delayMs = BACKOFF_DELAYS_MS[reconnectAttempt++]
                reconnectFuture = scheduler?.schedule({
                    openSocket()
                }, delayMs, TimeUnit.MILLISECONDS)
            }
        }
        if (exhausted) {
            onReconnectExhausted?.invoke()
        }
    }

    private fun resendLastStateIfIdle() {
        val snapshot: StateSnapshot?
        val ws: WebSocket?
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (closed) return
            val current = lastState ?: return
            if (now - lastStateSentAtMs < stateKeepAliveIntervalMs - 50L) return
            lastStateSentAtMs = now
            snapshot = current
            ws = activeWs
        }
        if (ws != null && snapshot != null && _state.value.connected) {
            ws.send(buildStateJson(snapshot))
        }
    }

    private fun sendPingNow() {
        val ws = synchronized(lock) {
            if (closed) null else activeWs
        } ?: return
        if (_state.value.connected) {
            sendPingOn(ws)
        }
    }

    private fun sendPingOn(ws: WebSocket) {
        val ping = JsonObject().apply {
            addProperty("t", "ping")
            addProperty("ts", SystemClock.elapsedRealtime())
        }
        ws.send(ping.toString())
    }

    private fun buildStateJson(snapshot: StateSnapshot): String {
        val obj = JsonObject().apply {
            addProperty("t", "state")
            addProperty("reps", snapshot.reps)
            addProperty("score", snapshot.score)
            addProperty("angle", snapshot.angle)
            addProperty("hint", snapshot.hint)
            addProperty("seq", stateSeq.incrementAndGet())
        }
        return obj.toString()
    }

    private fun buildWsUrl(roomId: String, username: String): String {
        val rawBase = ApiClient.baseUrl.trim().trimEnd('/')
        val wsBase = when {
            rawBase.startsWith("https://", ignoreCase = true) -> "wss://" + rawBase.substring(8)
            rawBase.startsWith("http://", ignoreCase = true) -> "ws://" + rawBase.substring(7)
            rawBase.startsWith("ws://", ignoreCase = true) || rawBase.startsWith("wss://", ignoreCase = true) -> rawBase
            else -> "ws://$rawBase"
        }
        val encRoom = URLEncoder.encode(roomId, "UTF-8")
        val encDev = URLEncoder.encode(ApiClient.DEVICE_ID, "UTF-8")
        val encUser = URLEncoder.encode(username, "UTF-8")
        return "$wsBase/ws/pvp?roomId=$encRoom&deviceId=$encDev&username=$encUser"
    }

    companion object {
        private const val MAX_FRAME_QUEUE_BYTES = 20L * 1024L
        private const val KEEP_ALIVE_MS = 1000L
        private const val PING_INTERVAL_MS = 2000L
        private const val CLOSE_CODE_ROOM_FULL = 4001
        private val BACKOFF_DELAYS_MS = longArrayOf(500L, 1000L, 2000L, 2000L, 2000L)

        private val gson = Gson()
        private val wsClient: OkHttpClient = buildWsClient()

        private fun buildWsClient(): OkHttpClient {
            val builder = OkHttpClient.Builder()
                .pingInterval(10, TimeUnit.SECONDS)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)

            return try {
                val trustAll = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
                }
                builder
                    .sslSocketFactory(sslContext.socketFactory, trustAll)
                    .hostnameVerifier { _, _ -> true }
                    .build()
            } catch (_: Exception) {
                builder.build()
            }
        }
    }
}
