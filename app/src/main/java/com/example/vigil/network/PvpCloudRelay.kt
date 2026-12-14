package com.example.vigil.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import com.example.vigil.model.PvpLiveState
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Kênh dự phòng Cloud Relay cho PvP 1v1 (phòng `vigil_room_` hoặc khi không kết nối được WebSocket server).
 * Dùng 1 kết nối WebSocket duy nhất tới `wss://ntfy.sh/<roomId>_s,<roomId>_v/ws` thay cho polling `since=15s`,
 * chỉ gửi điểm khi có thay đổi (+ giữ nhịp 2 giây) và gửi tối đa 4 khung hình/giây (bỏ qua nếu khung trước chưa gửi xong).
 */
class PvpCloudRelay : PvpTransport {

    private data class StateSnapshot(
        val reps: Int,
        val score: Int,
        val angle: Int,
        val hint: String
    )

    private val lock = Any()
    private val _state = MutableStateFlow(PvpLiveState())

    /** Luồng trạng thái thời gian thực nhận từ kênh Cloud Relay (ntfy.sh WebSocket). */
    override val state: StateFlow<PvpLiveState> = _state.asStateFlow()

    private var activeRoomId: String = ""
    private var activeUsername: String = ""
    private var activeWs: WebSocket? = null
    private var closed: Boolean = true
    private var reconnectAttempt: Int = 0

    private var lastState: StateSnapshot? = null
    private var lastStatePublishAtMs: Long = 0L
    private var lastFramePublishAtMs: Long = 0L

    private val statePublishInFlight = AtomicBoolean(false)
    private val stateDirty = AtomicBoolean(false)
    private val framePublishInFlight = AtomicBoolean(false)

    private var scheduler: ScheduledExecutorService? = null
    private var keepAliveFuture: ScheduledFuture<*>? = null
    private var reconnectFuture: ScheduledFuture<*>? = null

    /**
     * Mở kết nối WebSocket lắng nghe đồng thời hai kênh điểm số (`_s`) và video (`_v`) trên ntfy.sh.
     */
    override fun connect(roomId: String, username: String) {
        if (roomId.isBlank()) return
        close()

        synchronized(lock) {
            activeRoomId = roomId
            activeUsername = username
            closed = false
            reconnectAttempt = 0
            lastState = null
            lastStatePublishAtMs = 0L
            lastFramePublishAtMs = 0L
            statePublishInFlight.set(false)
            stateDirty.set(false)
            framePublishInFlight.set(false)
            _state.value = PvpLiveState()

            val exec = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "Vigil-PvpCloudRelay").apply { isDaemon = true }
            }
            scheduler = exec

            // Gửi lại trạng thái giữ nhịp mỗi 2 giây nếu không có cập nhật mới
            keepAliveFuture = exec.scheduleWithFixedDelay({
                keepAliveStateIfNeeded()
            }, STATE_KEEP_ALIVE_MS, STATE_KEEP_ALIVE_MS, TimeUnit.MILLISECONDS)
        }

        openSubscribeSocket()
    }

    /**
     * Đóng kết nối WebSocket ntfy.sh, gửi tín hiệu rời phòng và giải phóng luồng nền.
     */
    override fun close() {
        val wsToClose: WebSocket?
        val execToStop: ScheduledExecutorService?
        val roomForBye: String

        synchronized(lock) {
            if (closed && activeWs == null && scheduler == null) return
            closed = true
            roomForBye = activeRoomId
            reconnectFuture?.cancel(false)
            keepAliveFuture?.cancel(false)
            reconnectFuture = null
            keepAliveFuture = null

            wsToClose = activeWs
            activeWs = null
            execToStop = scheduler
            scheduler = null
        }

        if (roomForBye.isNotBlank()) {
            val byeObj = JsonObject().apply {
                addProperty("d", ApiClient.DEVICE_ID)
                addProperty("t", "bye")
            }
            postAsync("https://ntfy.sh/${roomForBye}_s", byeObj.toString(), null)
        }

        runCatching { wsToClose?.close(1000, "closed") }
        runCatching { execToStop?.shutdownNow() }
        _state.update { it.copy(connected = false, rttMs = -1) }
    }

    /**
     * Đẩy điểm số/rep lên kênh `<roomId>_s` ngay khi có thay đổi (bỏ qua nếu trùng trạng thái trước).
     */
    override fun sendState(reps: Int, score: Int, angle: Int, hint: String) {
        val snapshot = StateSnapshot(reps, score, angle, hint)
        synchronized(lock) {
            if (closed) return
            if (snapshot == lastState) return
            lastState = snapshot
        }
        triggerStatePublish()
    }

    /**
     * Đẩy khung hình JPEG (mã hóa Base64) lên kênh `<roomId>_v` với tần suất tối đa 4 FPS.
     * Bỏ qua ngay nếu lần đẩy trước vẫn đang chạy để không xếp hàng khung hình cũ.
     */
    override fun sendFrame(jpeg: ByteArray) {
        if (jpeg.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val roomId: String
        val exec: ScheduledExecutorService?
        synchronized(lock) {
            if (closed || activeRoomId.isBlank()) return
            if (now - lastFramePublishAtMs < MIN_FRAME_INTERVAL_MS) return
            roomId = activeRoomId
            exec = scheduler
        }

        if (!framePublishInFlight.compareAndSet(false, true)) {
            return
        }

        synchronized(lock) {
            lastFramePublishAtMs = now
        }

        val task = Runnable {
            try {
                val base64 = encodeCompactBase64(jpeg)
                if (base64.isNullOrEmpty()) {
                    framePublishInFlight.set(false)
                    return@Runnable
                }
                val payload = JsonObject().apply {
                    addProperty("d", ApiClient.DEVICE_ID)
                    addProperty("f", base64)
                }
                postAsync("https://ntfy.sh/${roomId}_v", payload.toString()) {
                    framePublishInFlight.set(false)
                }
            } catch (_: Throwable) {
                framePublishInFlight.set(false)
            }
        }

        if (exec != null && !exec.isShutdown) {
            runCatching { exec.execute(task) }.onFailure { framePublishInFlight.set(false) }
        } else {
            framePublishInFlight.set(false)
        }
    }

    /**
     * Gửi tín hiệu hủy trận sớm lên kênh điểm số `<roomId>_s`.
     */
    override fun sendForfeit(username: String) {
        val roomId: String
        val snap: StateSnapshot?
        synchronized(lock) {
            roomId = activeRoomId
            snap = lastState
        }
        if (roomId.isBlank()) return

        val payload = JsonObject().apply {
            addProperty("d", ApiClient.DEVICE_ID)
            addProperty("u", username)
            addProperty("r", snap?.reps ?: 0)
            addProperty("s", snap?.score ?: 0)
            addProperty("q", username)
        }
        postAsync("https://ntfy.sh/${roomId}_s", payload.toString(), null)
    }

    /**
     * Gửi tín hiệu kết thúc trận bình thường (`end`) lên kênh điểm số `<roomId>_s` trước khi đóng kết nối.
     */
    override fun sendEnd() {
        val roomId = synchronized(lock) {
            if (closed) "" else activeRoomId
        }
        if (roomId.isBlank()) return

        val endObj = JsonObject().apply {
            addProperty("d", ApiClient.DEVICE_ID)
            addProperty("t", "end")
        }
        postAsync("https://ntfy.sh/${roomId}_s", endObj.toString(), null)
    }

    private fun openSubscribeSocket() {
        val roomId = synchronized(lock) {
            if (closed) return
            activeRoomId
        }
        if (roomId.isBlank()) return

        val url = "wss://ntfy.sh/${roomId}_s,${roomId}_v/ws"
        val req = Request.Builder().url(url).build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val hasState: Boolean
                synchronized(lock) {
                    if (closed || webSocket !== activeWs) {
                        webSocket.close(1000, "stale")
                        return
                    }
                    reconnectAttempt = 0
                    hasState = lastState != null
                }
                _state.update { it.copy(connected = true) }
                if (hasState) {
                    triggerStatePublish()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val isActive = synchronized(lock) { !closed && webSocket === activeWs }
                if (!isActive) return
                handleEnvelope(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val shouldRetry = synchronized(lock) {
                    if (webSocket !== activeWs) return
                    activeWs = null
                    !closed
                }
                _state.update { it.copy(connected = false, rttMs = -1) }
                if (shouldRetry) scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val shouldRetry = synchronized(lock) {
                    if (webSocket !== activeWs) return
                    activeWs = null
                    !closed
                }
                _state.update { it.copy(connected = false, rttMs = -1) }
                if (shouldRetry) scheduleReconnect()
            }
        }

        synchronized(lock) {
            if (closed) return
            activeWs = subscribeClient.newWebSocket(req, listener)
        }
    }

    private fun handleEnvelope(rawText: String) {
        val env = runCatching { gson.fromJson(rawText, JsonObject::class.java) }.getOrNull() ?: return
        val event = env.get("event")?.takeIf { !it.isJsonNull }?.asString ?: return
        if (event == "open") {
            _state.update { it.copy(connected = true) }
            return
        }
        if (event != "message") return

        val msgRaw = env.get("message")?.takeIf { !it.isJsonNull }?.asString ?: return
        val msg = runCatching { gson.fromJson(msgRaw, JsonObject::class.java) }.getOrNull() ?: return

        val senderDev = msg.get("d")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (senderDev.isEmpty()) return

        // Bỏ qua tin nhắn của chính thiết bị này (chỉ tận dụng ts để ước lượng RTT của kênh cloud)
        if (senderDev == ApiClient.DEVICE_ID) {
            val ts = msg.get("ts")?.takeIf { !it.isJsonNull }?.asLong
            if (ts != null) {
                val rtt = (SystemClock.elapsedRealtime() - ts).toInt().coerceAtLeast(0)
                _state.update { it.copy(rttMs = rtt) }
            }
            return
        }

        val type = msg.get("t")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (type == "end") {
            _state.update { it.copy(peerFinished = true) }
            return
        }
        if (type == "bye") {
            _state.update { it.copy(peerLeft = true) }
            return
        }

        val reps = msg.get("r")?.takeIf { !it.isJsonNull }?.asInt
        val score = msg.get("s")?.takeIf { !it.isJsonNull }?.asInt
        val angle = msg.get("a")?.takeIf { !it.isJsonNull }?.asInt
        val hint = msg.get("h")?.takeIf { !it.isJsonNull }?.asString
        val forfeit = msg.get("q")?.takeIf { !it.isJsonNull }?.asString
        val frameB64 = msg.get("f")?.takeIf { !it.isJsonNull }?.asString

        val decodedFrame = if (!frameB64.isNullOrBlank()) {
            runCatching { Base64.decode(frameB64, Base64.DEFAULT) }.getOrNull()
        } else {
            null
        }

        _state.update { cur ->
            cur.copy(
                oppReps = if (reps != null) maxOf(cur.oppReps, reps) else cur.oppReps,
                oppScore = if (score != null) maxOf(cur.oppScore, score) else cur.oppScore,
                oppAngle = angle ?: cur.oppAngle,
                oppHint = if (!hint.isNullOrBlank()) hint else cur.oppHint,
                forfeitedBy = if (!forfeit.isNullOrBlank() && cur.forfeitedBy.isBlank()) forfeit else cur.forfeitedBy,
                oppFrame = if (decodedFrame != null && decodedFrame.isNotEmpty()) decodedFrame else cur.oppFrame,
                oppFrameSeq = if (decodedFrame != null && decodedFrame.isNotEmpty()) cur.oppFrameSeq + 1 else cur.oppFrameSeq,
                peerLeft = false
            )
        }
    }

    private fun triggerStatePublish() {
        stateDirty.set(true)
        if (statePublishInFlight.compareAndSet(false, true)) {
            publishLatestStateNow()
        }
    }

    private fun publishLatestStateNow() {
        val roomId: String
        val username: String
        val snap: StateSnapshot?
        synchronized(lock) {
            if (closed || activeRoomId.isBlank()) {
                statePublishInFlight.set(false)
                stateDirty.set(false)
                return
            }
            stateDirty.set(false)
            roomId = activeRoomId
            username = activeUsername
            snap = lastState
            lastStatePublishAtMs = SystemClock.elapsedRealtime()
        }
        if (snap == null) {
            statePublishInFlight.set(false)
            if (stateDirty.get() && statePublishInFlight.compareAndSet(false, true)) {
                publishLatestStateNow()
            }
            return
        }

        val payload = JsonObject().apply {
            addProperty("d", ApiClient.DEVICE_ID)
            addProperty("u", username)
            addProperty("r", snap.reps)
            addProperty("s", snap.score)
            addProperty("a", snap.angle)
            addProperty("h", snap.hint)
            addProperty("ts", SystemClock.elapsedRealtime())
        }

        postAsync("https://ntfy.sh/${roomId}_s", payload.toString()) {
            if (stateDirty.compareAndSet(true, false)) {
                publishLatestStateNow()
            } else {
                statePublishInFlight.set(false)
                if (stateDirty.get() && statePublishInFlight.compareAndSet(false, true)) {
                    publishLatestStateNow()
                }
            }
        }
    }

    private fun keepAliveStateIfNeeded() {
        val shouldSend = synchronized(lock) {
            !closed && lastState != null &&
                (SystemClock.elapsedRealtime() - lastStatePublishAtMs) >= STATE_KEEP_ALIVE_MS - 50L
        }
        if (shouldSend) {
            triggerStatePublish()
        }
    }

    private fun scheduleReconnect() {
        synchronized(lock) {
            if (closed || reconnectAttempt >= BACKOFF_DELAYS_MS.size) return
            val existing = reconnectFuture
            if (existing != null && !existing.isDone) return
            val delayMs = BACKOFF_DELAYS_MS[reconnectAttempt++]
            reconnectFuture = scheduler?.schedule({
                openSubscribeSocket()
            }, delayMs, TimeUnit.MILLISECONDS)
        }
    }

    private fun postAsync(url: String, jsonBody: String, onDone: (() -> Unit)?) {
        val req = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        publishClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onDone?.invoke()
            }

            override fun onResponse(call: Call, response: Response) {
                response.close()
                onDone?.invoke()
            }
        })
    }

    private fun encodeCompactBase64(jpeg: ByteArray): String? {
        return try {
            if (jpeg.size <= MAX_NTFY_RAW_JPEG_BYTES) {
                return Base64.encodeToString(jpeg, Base64.NO_WRAP)
            }
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
            val scaled = Bitmap.createScaledBitmap(bmp, 180, 240, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 42, out)
            if (out.size() > MAX_NTFY_RAW_JPEG_BYTES) {
                out.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, 30, out)
            }
            if (scaled != bmp) scaled.recycle()
            bmp.recycle()
            if (out.size() > MAX_NTFY_RAW_JPEG_BYTES + 200) return null
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val STATE_KEEP_ALIVE_MS = 2000L
        private const val MIN_FRAME_INTERVAL_MS = 250L // tối đa 4 FPS trên kênh cloud
        private const val MAX_NTFY_RAW_JPEG_BYTES = 2700 // giữ Base64 < 3.7 KB nằm gọn trong tin nhắn text ntfy.sh
        private val BACKOFF_DELAYS_MS = longArrayOf(500L, 1000L, 2000L, 2000L, 2000L)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val gson = Gson()

        private val subscribeClient: OkHttpClient = buildClient(readTimeoutMs = 0L, pingSec = 10L)
        private val publishClient: OkHttpClient = buildClient(readTimeoutMs = 4000L, pingSec = 0L)

        private fun buildClient(readTimeoutMs: Long, pingSec: Long): OkHttpClient {
            val builder = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            if (pingSec > 0L) {
                builder.pingInterval(pingSec, TimeUnit.SECONDS)
            }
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
