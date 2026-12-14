package com.example.vigil.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import android.util.Log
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
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Kênh truyền tải Cloud Relay cho PvP 1v1 (phòng `vigil_room_` hoặc khi không kết nối được WebSocket server).
 * Dùng 1 kết nối WebSocket duy nhất tới `wss://ntfy.sh/<roomId>_s,<roomId>_v,<roomId>_r/ws` cho điểm số (`_s`),
 * khung hình JPEG dự phòng (`_v`, tối đa 4 FPS) và signaling WebRTC (`_r`, nén SDP + tách chunk khi vượt 3500 byte).
 */
class PvpCloudRelay : PvpTransport {

    private data class StateSnapshot(
        val reps: Int,
        val score: Int,
        val angle: Int,
        val hint: String
    )

    private class ChunkAssembly(
        val total: Int,
        val createdAtMs: Long,
        val parts: Array<String?> = arrayOfNulls(total),
        var receivedCount: Int = 0
    )

    private val lock = Any()
    private val _state = MutableStateFlow(PvpLiveState())

    /** Luồng trạng thái thời gian thực nhận từ kênh Cloud Relay (ntfy.sh WebSocket). */
    override val state: StateFlow<PvpLiveState> = _state.asStateFlow()

    /** Bộ lắng nghe gói tin báo hiệu WebRTC (`rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing`) từ đối thủ. */
    @Volatile
    override var onSignal: ((JsonObject) -> Unit)? = null

    private val chunkAssemblies = HashMap<String, ChunkAssembly>()

    private var activeRoomId: String = ""
    private var activeUsername: String = ""
    private var activeWs: WebSocket? = null
    private var closed: Boolean = true
    private var connectionGen: Long = 0L
    private var reconnectAttempt: Int = 0

    private var lastState: StateSnapshot? = null
    private var lastStatePublishAtMs: Long = 0L
    private var stateKeepAliveIntervalMs: Long = STATE_KEEP_ALIVE_MS
    private var lastFramePublishAtMs: Long = 0L
    private var framePausedUntilMs: Long = 0L

    private val statePublishInFlight = AtomicBoolean(false)
    private val stateDirty = AtomicBoolean(false)
    private val framePublishInFlight = AtomicBoolean(false)

    private var scheduler: ScheduledExecutorService? = null
    private var keepAliveFuture: ScheduledFuture<*>? = null
    private var reconnectFuture: ScheduledFuture<*>? = null
    private var stateRetryFuture: ScheduledFuture<*>? = null

    /**
     * Mở kết nối WebSocket lắng nghe đồng thời ba kênh điểm số (`_s`), video JPEG (`_v`) và signaling WebRTC (`_r`) trên ntfy.sh.
     */
    override fun connect(roomId: String, username: String) {
        if (roomId.isBlank()) return
        close()

        synchronized(lock) {
            connectionGen += 1
            activeRoomId = roomId
            activeUsername = username
            closed = false
            reconnectAttempt = 0
            lastState = null
            lastStatePublishAtMs = 0L
            stateKeepAliveIntervalMs = STATE_KEEP_ALIVE_MS
            lastFramePublishAtMs = 0L
            framePausedUntilMs = 0L
            stateRetryFuture?.cancel(false)
            stateRetryFuture = null
            chunkAssemblies.clear()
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
            connectionGen += 1
            roomForBye = activeRoomId
            reconnectFuture?.cancel(false)
            keepAliveFuture?.cancel(false)
            stateRetryFuture?.cancel(false)
            reconnectFuture = null
            keepAliveFuture = null
            stateRetryFuture = null
            framePausedUntilMs = 0L
            statePublishInFlight.set(false)
            stateDirty.set(false)
            framePublishInFlight.set(false)

            wsToClose = activeWs
            activeWs = null
            execToStop = scheduler
            scheduler = null
            chunkAssemblies.clear()
        }

        if (roomForBye.isNotBlank()) {
            val byeObj = JsonObject().apply {
                addProperty("d", ApiClient.DEVICE_ID)
                addProperty("t", "bye")
            }
            postAsync("https://ntfy.sh/${roomForBye}_s", TOPIC_SUFFIX_STATE, byeObj.toString(), null)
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
        val gen: Long
        val exec: ScheduledExecutorService?
        synchronized(lock) {
            if (closed || activeRoomId.isBlank()) return
            if (now < framePausedUntilMs) return
            if (now - lastFramePublishAtMs < MIN_FRAME_INTERVAL_MS) return
            roomId = activeRoomId
            gen = connectionGen
            exec = scheduler
        }

        if (!framePublishInFlight.compareAndSet(false, true)) {
            return
        }

        synchronized(lock) {
            if (connectionGen != gen) return
            if (closed) {
                framePublishInFlight.set(false)
                return
            }
            lastFramePublishAtMs = now
        }

        val task = Runnable {
            try {
                val base64 = encodeCompactBase64(jpeg)
                if (base64.isNullOrEmpty()) {
                    synchronized(lock) {
                        if (connectionGen == gen) framePublishInFlight.set(false)
                    }
                    return@Runnable
                }
                val payload = JsonObject().apply {
                    addProperty("d", ApiClient.DEVICE_ID)
                    addProperty("f", base64)
                }
                postAsync("https://ntfy.sh/${roomId}_v", TOPIC_SUFFIX_VIDEO, payload.toString()) { statusCode ->
                    synchronized(lock) {
                        if (connectionGen != gen) return@synchronized
                        if (statusCode == HTTP_TOO_MANY_REQUESTS && !closed) {
                            framePausedUntilMs = maxOf(
                                framePausedUntilMs,
                                SystemClock.elapsedRealtime() + FRAME_429_PAUSE_MS
                            )
                        }
                        framePublishInFlight.set(false)
                    }
                }
            } catch (_: Throwable) {
                synchronized(lock) {
                    if (connectionGen == gen) framePublishInFlight.set(false)
                }
            }
        }

        if (exec != null && !exec.isShutdown) {
            runCatching { exec.execute(task) }.onFailure {
                synchronized(lock) {
                    if (connectionGen == gen) framePublishInFlight.set(false)
                }
            }
        } else {
            synchronized(lock) {
                if (connectionGen == gen) framePublishInFlight.set(false)
            }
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
        postAsync("https://ntfy.sh/${roomId}_s", TOPIC_SUFFIX_STATE, payload.toString(), null)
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
        postAsync("https://ntfy.sh/${roomId}_s", TOPIC_SUFFIX_STATE, endObj.toString(), null)
    }

    /**
     * Gửi ngay gói tin báo hiệu WebRTC lên kênh `<roomId>_r` (không giới hạn tốc độ, không bị chặn bởi bộ đệm khung JPEG 250ms).
     * Tự động nén trường `sdp` sang `z` (Deflate raw + Base64) cho `rtc_offer`/`rtc_answer` và tách `rtc_chunk` nếu gói vượt 3500 byte.
     */
    override fun sendSignal(json: String): Boolean {
        if (json.isBlank()) return false
        val roomId: String
        val gen: Long
        synchronized(lock) {
            if (closed || activeRoomId.isBlank()) return false
            roomId = activeRoomId
            gen = connectionGen
        }

        val obj = runCatching { gson.fromJson(json, JsonObject::class.java) }.getOrNull() ?: return false
        obj.addProperty("d", ApiClient.DEVICE_ID)

        val type = obj.get("t")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (type == "rtc_offer" || type == "rtc_answer") {
            val plainSdp = obj.get("sdp")?.takeIf { !it.isJsonNull }?.asString
            if (!plainSdp.isNullOrEmpty()) {
                val compressed = PvpVideoCall.compressSdp(plainSdp)
                if (compressed != null) {
                    obj.addProperty("z", compressed)
                    obj.remove("sdp")
                }
            }
        }

        val serialized = obj.toString()
        val url = "https://ntfy.sh/${roomId}_r"
        if (serialized.toByteArray(Charsets.UTF_8).size <= MAX_NTFY_SIGNAL_BYTES) {
            postSignalWithRetry(url, serialized, gen, attempt = 0)
            return true
        }

        val chunks = buildSignalChunks(serialized)
        if (chunks.isEmpty()) return false
        for (chunkJson in chunks) {
            postSignalWithRetry(url, chunkJson, gen, attempt = 0)
        }
        return true
    }

    override fun setStateKeepAliveIntervalMs(intervalMs: Long) {
        synchronized(lock) {
            stateKeepAliveIntervalMs = if (intervalMs > 0L) intervalMs else STATE_KEEP_ALIVE_MS
        }
    }

    private fun openSubscribeSocket() {
        val roomId = synchronized(lock) {
            if (closed) return
            activeRoomId
        }
        if (roomId.isBlank()) return

        val url = "wss://ntfy.sh/${roomId}_s,${roomId}_v,${roomId}_r/ws"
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
        if (type == "rtc_chunk") {
            handleIncomingChunk(senderDev, msg)
            return
        }
        if (type.startsWith("rtc_")) {
            dispatchIncomingSignal(msg)
            return
        }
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

    private fun handleIncomingChunk(senderDev: String, msg: JsonObject) {
        val id = msg.get("id")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val index = msg.get("n")?.takeIf { !it.isJsonNull }?.asInt ?: return
        val total = msg.get("of")?.takeIf { !it.isJsonNull }?.asInt ?: return
        val piece = msg.get("p")?.takeIf { !it.isJsonNull }?.asString ?: return
        if (id.isBlank() || total !in 1..MAX_CHUNKS_PER_MESSAGE || index !in 0 until total) return

        val nowMs = SystemClock.elapsedRealtime()
        val key = "$senderDev:$id"
        val assembled: String? = synchronized(lock) {
            if (closed) return
            pruneExpiredChunksLocked(nowMs)
            val existing = chunkAssemblies[key]
            val assembly = if (existing != null && existing.total == total) {
                existing
            } else {
                if (chunkAssemblies.size >= MAX_PENDING_CHUNK_SETS) {
                    val oldestKey = chunkAssemblies.entries.minByOrNull { it.value.createdAtMs }?.key
                    if (oldestKey != null) chunkAssemblies.remove(oldestKey)
                }
                ChunkAssembly(total = total, createdAtMs = nowMs).also { chunkAssemblies[key] = it }
            }
            if (assembly.parts[index] == null) {
                assembly.parts[index] = piece
                assembly.receivedCount += 1
            }
            if (assembly.receivedCount == assembly.total) {
                chunkAssemblies.remove(key)
                if (assembly.parts.all { it != null }) {
                    assembly.parts.joinToString(separator = "") { it!! }
                } else {
                    null
                }
            } else {
                null
            }
        }

        if (assembled != null) {
            val rebuilt = runCatching { gson.fromJson(assembled, JsonObject::class.java) }.getOrNull() ?: return
            if (!rebuilt.has("d") || rebuilt.get("d").isJsonNull) {
                rebuilt.addProperty("d", senderDev)
            }
            dispatchIncomingSignal(rebuilt)
        }
    }

    private fun pruneExpiredChunksLocked(nowMs: Long) {
        val iter = chunkAssemblies.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (nowMs - entry.value.createdAtMs > CHUNK_REASSEMBLY_TIMEOUT_MS) {
                iter.remove()
            }
        }
    }

    private fun dispatchIncomingSignal(msg: JsonObject) {
        val type = msg.get("t")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        if (!type.startsWith("rtc_") || type == "rtc_chunk") return
        if (type == "rtc_offer" || type == "rtc_answer") {
            val hasPlainSdp = msg.get("sdp")?.takeIf { !it.isJsonNull }?.asString?.isNotBlank() == true
            if (!hasPlainSdp) {
                val compressed = msg.get("z")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                if (compressed.isBlank()) return
                val inflated = PvpVideoCall.decompressSdp(compressed)
                if (inflated.isNullOrBlank()) {
                    Log.w(TAG, "Ignoring $type: failed to decompress SDP (len=${compressed.length})")
                    return
                }
                msg.addProperty("sdp", inflated)
                msg.remove("z")
            }
        }
        onSignal?.invoke(msg)
    }

    private fun buildSignalChunks(serialized: String): List<String> {
        val chunkId = generateChunkId()
        val pieces = ArrayList<String>()
        var offset = 0
        val len = serialized.length
        while (offset < len) {
            var end = minOf(offset + MAX_CHUNK_PIECE_CHARS, len)
            while (end > offset) {
                val candidate = serialized.substring(offset, end)
                val probe = buildChunkJson(chunkId, pieces.size, maxOf(99, pieces.size + 1), candidate)
                if (probe.length <= MAX_CHUNK_JSON_CHARS &&
                    probe.toByteArray(Charsets.UTF_8).size <= MAX_NTFY_SIGNAL_BYTES
                ) {
                    pieces.add(candidate)
                    offset = end
                    break
                }
                end = offset + ((end - offset) * 3) / 4
            }
            if (end <= offset) {
                pieces.add(serialized.substring(offset, offset + 1))
                offset += 1
            }
        }
        val total = pieces.size
        return pieces.mapIndexed { index, piece ->
            buildChunkJson(chunkId, index, total, piece)
        }
    }

    private fun buildChunkJson(chunkId: String, index: Int, total: Int, piece: String): String {
        return JsonObject().apply {
            addProperty("t", "rtc_chunk")
            addProperty("d", ApiClient.DEVICE_ID)
            addProperty("id", chunkId)
            addProperty("n", index)
            addProperty("of", total)
            addProperty("p", piece)
        }.toString()
    }

    private fun generateChunkId(): String {
        val rnd = ThreadLocalRandom.current()
        return buildString(CHUNK_ID_LEN) {
            repeat(CHUNK_ID_LEN) {
                append(CHUNK_ID_ALPHABET[rnd.nextInt(CHUNK_ID_ALPHABET.length)])
            }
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
        val gen: Long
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
            gen = connectionGen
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

        postAsync("https://ntfy.sh/${roomId}_s", TOPIC_SUFFIX_STATE, payload.toString()) { statusCode ->
            if (statusCode == HTTP_TOO_MANY_REQUESTS) {
                val retryDelayMs = synchronized(lock) { maxOf(STATE_429_RETRY_MS, stateKeepAliveIntervalMs) }
                scheduleStateRetryAfterRateLimit(gen, retryDelayMs)
                return@postAsync
            }
            val stillCurrent = synchronized(lock) {
                if (connectionGen != gen) return@synchronized false
                if (closed) {
                    statePublishInFlight.set(false)
                    stateDirty.set(false)
                    return@synchronized false
                }
                true
            }
            if (!stillCurrent) return@postAsync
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

    private fun scheduleStateRetryAfterRateLimit(gen: Long, retryDelayMs: Long) {
        synchronized(lock) {
            if (connectionGen != gen) return
            if (closed) {
                statePublishInFlight.set(false)
                stateDirty.set(false)
                return
            }
            stateDirty.set(true)
            stateRetryFuture?.cancel(false)
            val exec = scheduler
            if (exec == null || exec.isShutdown) {
                stateRetryFuture = null
                statePublishInFlight.set(false)
                return
            }
            val scheduled = runCatching {
                exec.schedule({
                    val shouldRun = synchronized(lock) {
                        if (connectionGen != gen) return@synchronized false
                        stateRetryFuture = null
                        if (closed) {
                            statePublishInFlight.set(false)
                            stateDirty.set(false)
                            false
                        } else if (SystemClock.elapsedRealtime() - lastStatePublishAtMs < stateKeepAliveIntervalMs - 50L) {
                            statePublishInFlight.set(false)
                            stateDirty.set(false)
                            false
                        } else {
                            true
                        }
                    }
                    if (shouldRun) {
                        publishLatestStateNow()
                    }
                }, retryDelayMs, TimeUnit.MILLISECONDS)
            }.getOrNull()
            if (scheduled != null) {
                stateRetryFuture = scheduled
            } else {
                stateRetryFuture = null
                statePublishInFlight.set(false)
            }
        }
    }

    private fun postSignalWithRetry(url: String, jsonBody: String, gen: Long, attempt: Int) {
        postAsync(url, TOPIC_SUFFIX_RTC, jsonBody) { statusCode ->
            val shouldRetry = (statusCode == HTTP_TOO_MANY_REQUESTS || statusCode == HTTP_IO_ERROR) &&
                attempt < SIGNAL_RETRY_BACKOFF_MS.size
            if (!shouldRetry) return@postAsync
            val delayMs = SIGNAL_RETRY_BACKOFF_MS[attempt]
            synchronized(lock) {
                if (closed || connectionGen != gen) return@synchronized
                val exec = scheduler ?: return@synchronized
                if (exec.isShutdown) return@synchronized
                runCatching {
                    exec.schedule({
                        val stillValid = synchronized(lock) { !closed && connectionGen == gen }
                        if (stillValid) {
                            postSignalWithRetry(url, jsonBody, gen, attempt + 1)
                        }
                    }, delayMs, TimeUnit.MILLISECONDS)
                }
            }
        }
    }

    private fun keepAliveStateIfNeeded() {
        val shouldSend = synchronized(lock) {
            !closed && lastState != null &&
                (SystemClock.elapsedRealtime() - lastStatePublishAtMs) >= stateKeepAliveIntervalMs - 50L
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

    private fun postAsync(
        url: String,
        topicSuffix: String,
        jsonBody: String,
        onDone: ((Int) -> Unit)?
    ) {
        val req = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        publishClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w(TAG, "ntfy POST $topicSuffix failed (IOException): ${e.message}")
                onDone?.invoke(HTTP_IO_ERROR)
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.code
                val ok = response.isSuccessful
                response.close()
                if (!ok) {
                    Log.w(TAG, "ntfy POST $topicSuffix failed: HTTP $code")
                }
                onDone?.invoke(code)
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
        private const val TAG = "PvpCloudRelay"
        private const val TOPIC_SUFFIX_STATE = "_s"
        private const val TOPIC_SUFFIX_VIDEO = "_v"
        private const val TOPIC_SUFFIX_RTC = "_r"
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_IO_ERROR = -1

        private const val STATE_KEEP_ALIVE_MS = 2000L
        private const val STATE_429_RETRY_MS = 2000L
        private const val FRAME_429_PAUSE_MS = 5000L
        private const val MIN_FRAME_INTERVAL_MS = 250L // tối đa 4 FPS trên kênh cloud
        private const val MAX_NTFY_RAW_JPEG_BYTES = 2700 // giữ Base64 < 3.7 KB nằm gọn trong tin nhắn text ntfy.sh
        private const val MAX_NTFY_SIGNAL_BYTES = 3500 // giữ gói signaling dưới ngưỡng 4096 byte attachment của ntfy.sh
        private const val MAX_CHUNK_JSON_CHARS = 3000
        private const val MAX_CHUNK_PIECE_CHARS = 2800
        private const val CHUNK_ID_LEN = 6
        private const val CHUNK_ID_ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz"
        private const val CHUNK_REASSEMBLY_TIMEOUT_MS = 10_000L
        private const val MAX_CHUNKS_PER_MESSAGE = 32
        private const val MAX_PENDING_CHUNK_SETS = 64
        private val SIGNAL_RETRY_BACKOFF_MS = longArrayOf(600L, 1500L, 3000L)
        private val BACKOFF_DELAYS_MS = longArrayOf(500L, 1000L, 2000L, 2000L, 2000L)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val gson = Gson()

        private val subscribeClient: OkHttpClient = buildClient(readTimeoutMs = 0L, pingSec = 10L)
        private val publishClient: OkHttpClient = buildClient(readTimeoutMs = 4000L, pingSec = 0L).apply {
            dispatcher.maxRequestsPerHost = 16
        }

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
