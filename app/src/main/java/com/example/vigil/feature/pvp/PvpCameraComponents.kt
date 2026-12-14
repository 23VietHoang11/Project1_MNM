package com.example.vigil.feature.pvp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.C
import com.example.vigil.ui.components.POSE_BONES
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

internal class PvpPoseFrame(val pose: Pose, val w: Int, val h: Int)

/**
 * Các thành phần Camera và luồng Video Call PvP: OpponentLiveVideoFeed, SelfLiveCameraFeed và PvpSafeCameraPreview.
 * Tầng: Screen / Camera Components (feature/pvp).
 * Trích xuất khung hình JPEG 240x320 dạng Base64 (~8.5 FPS) để đồng bộ điểm và ảnh JPEG qua HTTP ~85 ms với server,
 * hoặc qua ntfy.sh khi không có server, đồng thời nhận diện khung xương AI Pose (ML Kit).
 */
@Composable
internal fun OpponentLiveVideoFeed(
    opponentName: String,
    opponentAvatar: String,
    opponentLevel: Int,
    exercise: Exercise,
    opponentAngle: Int,
    opponentHint: String,
    frameBase64: String?,
    isFullScreen: Boolean,
    modifier: Modifier = Modifier
) {
    // Giải mã khung hình Camera trên luồng nền (Dispatchers.Default) để giao diện mượt 60 FPS không bị khựng
    var remoteBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(frameBase64) {
        if (frameBase64.isNullOrBlank()) return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(frameBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
        if (decoded != null) {
            remoteBitmap = decoded
        }
    }

    val dipRatio = ((165f - opponentAngle.toFloat()).coerceIn(0f, 90f)) / 90f

    Box(
        modifier
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13112C), Color(0xFF1E1B4B), Color(0xFF0F172A))
                )
            )
    ) {
        val bmp = remoteBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Opponent Live Camera Stream",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Hiển thị khung xương AI theo góc khớp thời gian thực của đối phương trong lúc chờ khung hình Camera
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.42f
                val cy = h * 0.48f
                val scale = if (isFullScreen) min(w, h) * 0.28f else min(w, h) * 0.35f

                val gridStep = if (isFullScreen) 48.dp.toPx() else 20.dp.toPx()
                var gx = 0f
                while (gx < w) {
                    drawLine(
                        Color.White.copy(alpha = 0.04f),
                        Offset(gx, 0f),
                        Offset(gx, h),
                        strokeWidth = 1f
                    )
                    gx += gridStep
                }
                var gy = 0f
                while (gy < h) {
                    drawLine(
                        Color.White.copy(alpha = 0.04f),
                        Offset(0f, gy),
                        Offset(w, gy),
                        strokeWidth = 1f
                    )
                    gy += gridStep
                }

                val dip = dipRatio * scale * 0.38f
                val head = Offset(cx, cy - scale * 0.75f + dip)
                val neck = Offset(cx, cy - scale * 0.50f + dip)
                val lShoulder = Offset(cx - scale * 0.35f, cy - scale * 0.45f + dip)
                val rShoulder = Offset(cx + scale * 0.35f, cy - scale * 0.45f + dip)
                val lElbow = Offset(cx - scale * 0.55f, cy - scale * 0.15f + dip * 0.6f)
                val rElbow = Offset(cx + scale * 0.55f, cy - scale * 0.15f + dip * 0.6f)
                val lWrist = Offset(cx - scale * 0.45f, cy + scale * 0.10f)
                val rWrist = Offset(cx + scale * 0.45f, cy + scale * 0.10f)
                val lHip = Offset(cx - scale * 0.22f, cy + scale * 0.12f + dip)
                val rHip = Offset(cx + scale * 0.22f, cy + scale * 0.12f + dip)
                val lKnee = Offset(cx - scale * 0.32f - dip * 0.2f, cy + scale * 0.52f + dip * 0.4f)
                val rKnee = Offset(cx + scale * 0.32f + dip * 0.2f, cy + scale * 0.52f + dip * 0.4f)
                val lAnkle = Offset(cx - scale * 0.26f, cy + scale * 0.92f)
                val rAnkle = Offset(cx + scale * 0.26f, cy + scale * 0.92f)

                val segments = listOf(
                    lShoulder to rShoulder,
                    lShoulder to lElbow, lElbow to lWrist,
                    rShoulder to rElbow, rElbow to rWrist,
                    lShoulder to lHip, rShoulder to rHip,
                    lHip to rHip,
                    lHip to lKnee, lKnee to lAnkle,
                    rHip to rKnee, rKnee to rAnkle
                )

                drawCircle(Color(0xFFFF5A7A).copy(alpha = 0.22f), radius = scale * 0.22f, center = head)

                val boneStroke = if (isFullScreen) 9f else 4f
                segments.forEach { (a, b) ->
                    drawLine(
                        color = Color(0xFF4CC38A),
                        start = a,
                        end = b,
                        strokeWidth = boneStroke,
                        cap = StrokeCap.Round
                    )
                }

                val joints = listOf(
                    head, neck, lShoulder, rShoulder, lElbow, rElbow,
                    lWrist, rWrist, lHip, rHip, lKnee, rKnee, lAnkle, rAnkle
                )
                val jointRadius = if (isFullScreen) 10f else 5f
                joints.forEach { pt ->
                    drawCircle(Color(0xFFFF6B35), radius = jointRadius, center = pt)
                }
            }
        }

        // Nhãn thông tin Camera của đối phương gọn gàng ở góc dưới bên trái
        if (isFullScreen) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, bottom = 158.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x990F172A))
                    .border(1.dp, C.Pink.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(opponentAvatar, fontSize = 18.sp)
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(
                        "📹 $opponentName (Cấp $opponentLevel)",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "Góc khớp: ${opponentAngle}° · $opponentHint",
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun SelfLiveCameraFeed(
    cameraGranted: Boolean,
    useFrontCamera: Boolean,
    isMirrored: Boolean,
    playerAvatar: String,
    selfBitmap: Bitmap?,
    poseFrame: PvpPoseFrame?,
    onCameraFacingBound: (Boolean) -> Unit,
    onAutoFlipCamera: () -> Unit,
    onPoseDetected: (Pose, Int, Int) -> Unit,
    onSelfFrameReady: (Bitmap?, String) -> Unit,
    isFullScreen: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier.background(Color(0xFF0F172A))) {
        if (cameraGranted) {
            // 1. Luôn hiển thị trực tiếp Camera PreviewView thật tại đúng khung hình (PiP hoặc FullScreen)
            PvpSafeCameraPreview(
                preferFrontCamera = useFrontCamera,
                onCameraFacingBound = onCameraFacingBound,
                onAutoFlipCamera = onAutoFlipCamera,
                onPose = onPoseDetected,
                onSelfFrameReady = onSelfFrameReady,
                modifier = Modifier.fillMaxSize()
            )
            // 2. Lớp phủ Bitmap dự phòng giúp khung PiP bo góc không bao giờ bị đen trên mọi GPU Android
            if (selfBitmap != null) {
                Image(
                    bitmap = selfBitmap.asImageBitmap(),
                    contentDescription = "Self Live Camera",
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // 3. Vẽ khung xương AI Pose lên trên Camera của bản thân
            Canvas(Modifier.fillMaxSize()) {
                val f = poseFrame ?: return@Canvas
                if (f.w <= 0 || f.h <= 0) return@Canvas
                val s = min(size.width / f.w, size.height / f.h)
                val ox = (size.width - f.w * s) / 2
                val oy = (size.height - f.h * s) / 2
                fun pt(t: Int): Offset? = f.pose.getPoseLandmark(t)?.takeIf { it.inFrameLikelihood > 0.25f }?.let {
                    val x = if (isMirrored) f.w - it.position.x else it.position.x
                    Offset(ox + x * s, oy + it.position.y * s)
                }
                val strokeW = if (isFullScreen) 8f else 4f
                val radiusJoint = if (isFullScreen) 9f else 4.5f
                POSE_BONES.forEach { (a, b) ->
                    val pa = pt(a)
                    val pb = pt(b)
                    if (pa != null && pb != null) drawLine(C.Green, pa, pb, strokeWidth = strokeW)
                }
                f.pose.allPoseLandmarks.forEach { l ->
                    pt(l.landmarkType)?.let { drawCircle(C.Orange, radiusJoint, it) }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(playerAvatar, fontSize = if (isFullScreen) 48.sp else 28.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Camera của bạn",
                    color = C.Muted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// ============================================================================
// CAMERAX ENGINE AN TOÀN TUYỆT ĐỐI + TRÍCH XUẤT BITMAP TRỰC TIẾP TRÊN LUỒNG NỀN (~8.5 FPS)
// ============================================================================
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun PvpSafeCameraPreview(
    preferFrontCamera: Boolean,
    onCameraFacingBound: (Boolean) -> Unit,
    onAutoFlipCamera: () -> Unit,
    onPose: (Pose, Int, Int) -> Unit,
    onSelfFrameReady: (Bitmap?, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val detector = remember {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                .build()
        )
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val latestOnFacing by rememberUpdatedState(onCameraFacingBound)
    val latestOnAutoFlip by rememberUpdatedState(onAutoFlipCamera)
    val latestOnPose by rememberUpdatedState(onPose)
    val latestOnSelfFrame by rememberUpdatedState(onSelfFrameReady)

    val receivedAnyFrame = remember(preferFrontCamera) { AtomicBoolean(false) }
    val lastAnalyzerCaptureMs = remember { AtomicLong(0L) }

    // 1. Watchdog tự động đổi sang Camera Sau/Trước nếu Camera đang chọn không trả về khung hình nào sau 1.5 giây
    LaunchedEffect(preferFrontCamera) {
        delay(1500L)
        if (!receivedAnyFrame.get()) {
            latestOnAutoFlip()
        }
    }

    // 2. Luồng dự phòng: Nếu proxy.toBitmap() không khả dụng trên một số dòng máy, lấy trực tiếp từ previewView.bitmap
    LaunchedEffect(previewView) {
        while (true) {
            delay(180L)
            if (System.currentTimeMillis() - lastAnalyzerCaptureMs.get() > 360L) {
                val bmp = runCatching { previewView.bitmap }.getOrNull()
                if (bmp != null) {
                    receivedAnyFrame.set(true)
                    val encoded = withContext(Dispatchers.Default) {
                        runCatching {
                            val scaled = Bitmap.createScaledBitmap(bmp, 240, 320, true)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 58, out)
                            if (out.size() > 14000) {
                                out.reset()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 46, out)
                            }
                            if (scaled != bmp) scaled.recycle()
                            bmp.recycle()
                            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }.getOrNull()
                    }
                    if (!encoded.isNullOrBlank()) {
                        latestOnSelfFrame(null, encoded)
                    }
                }
            }
        }
    }

    DisposableEffect(preferFrontCamera) {
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                var isUsingFront = preferFrontCamera
                var lastFrameTimeMs = 0L

                analysis.setAnalyzer(executor) { proxy ->
                    receivedAnyFrame.set(true)
                    val now = System.currentTimeMillis()
                    if (now - lastFrameTimeMs >= 120L) {
                        lastFrameTimeMs = now
                        runCatching {
                            val rawBmp = proxy.toBitmap()
                            val rot = proxy.imageInfo.rotationDegrees
                            val matrix = android.graphics.Matrix().apply {
                                if (rot != 0) postRotate(rot.toFloat())
                                if (isUsingFront) postScale(-1f, 1f)
                            }
                            val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                            val scaled = Bitmap.createScaledBitmap(rotated, 240, 320, true)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 58, out)
                            if (out.size() > 14000) {
                                out.reset()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 46, out)
                            }
                            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            if (rotated != rawBmp && rotated != scaled) rotated.recycle()
                            if (rawBmp != scaled) rawBmp.recycle()
                            lastAnalyzerCaptureMs.set(now)
                            latestOnSelfFrame(scaled, b64)
                        }
                    }

                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val rot = proxy.imageInfo.rotationDegrees
                    val (w, h) = if (rot == 90 || rot == 270) proxy.height to proxy.width else proxy.width to proxy.height
                    detector.process(InputImage.fromMediaImage(media, rot))
                        .addOnSuccessListener { latestOnPose(it, w, h) }
                        .addOnCompleteListener { proxy.close() }
                }

                provider.unbindAll()

                val primarySelector = if (preferFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val fallbackSelector = if (preferFrontCamera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val anyCameraSelector = CameraSelector.Builder().build()

                val boundPrimary = runCatching {
                    provider.bindToLifecycle(owner, primarySelector, preview, analysis)
                    true
                }.getOrDefault(false)

                if (boundPrimary) {
                    isUsingFront = preferFrontCamera
                    latestOnFacing(isUsingFront)
                } else {
                    val boundFallback = runCatching {
                        provider.bindToLifecycle(owner, fallbackSelector, preview, analysis)
                        true
                    }.getOrDefault(false)
                    if (boundFallback) {
                        isUsingFront = !preferFrontCamera
                        latestOnFacing(isUsingFront)
                    } else {
                        runCatching {
                            provider.bindToLifecycle(owner, anyCameraSelector, preview, analysis)
                            latestOnFacing(false)
                        }
                    }
                }
            }
        }, ContextCompat.getMainExecutor(ctx))

        onDispose {
            runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { detector.close() }
            runCatching { executor.shutdown() }
        }
    }

    AndroidView({ previewView }, modifier)
}
