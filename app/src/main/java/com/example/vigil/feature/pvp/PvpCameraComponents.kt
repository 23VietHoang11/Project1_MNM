package com.example.vigil.feature.pvp

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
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
import org.webrtc.SurfaceViewRenderer
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

internal class PvpPoseFrame(val pose: Pose, val w: Int, val h: Int)

/**
 * Các thành phần Camera và luồng Video Call PvP: OpponentLiveVideoFeed, SelfLiveCameraFeed và PvpSafeCameraPreview.
 * Tầng: Screen / Camera Components (feature/pvp).
 * Tách tốc độ khung hình video WebRTC (24-30 FPS) khỏi tốc độ suy luận AI Pose (ML Kit) và giữ kênh dự phòng JPEG.
 */
@Composable
internal fun OpponentLiveVideoFeed(
    opponentName: String,
    opponentAvatar: String,
    opponentLevel: Int,
    exercise: Exercise,
    opponentAngle: Int,
    opponentHint: String,
    opponentImage: ImageBitmap?,
    useWebRtcVideo: Boolean,
    onAttachRemoteRenderer: (SurfaceViewRenderer) -> Unit,
    onDetachRemoteRenderer: (SurfaceViewRenderer) -> Unit,
    isFullScreen: Boolean,
    modifier: Modifier = Modifier
) {
    val dipRatio = ((165f - opponentAngle.toFloat()).coerceIn(0f, 90f)) / 90f

    Box(
        modifier
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13112C), Color(0xFF1E1B4B), Color(0xFF0F172A))
                )
            )
    ) {
        if (useWebRtcVideo) {
            var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
            AndroidView(
                factory = { context ->
                    SurfaceViewRenderer(context).also { renderer ->
                        renderer.setZOrderMediaOverlay(false)
                        rendererRef = renderer
                        onAttachRemoteRenderer(renderer)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(Unit) {
                onDispose {
                    rendererRef?.let { renderer ->
                        onDetachRemoteRenderer(renderer)
                        runCatching { renderer.release() }
                    }
                    rendererRef = null
                }
            }
        } else if (opponentImage != null) {
            Image(
                bitmap = opponentImage,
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

                val joints = listOf(head, neck, lShoulder, rShoulder, lElbow, rElbow, lWrist, rWrist, lHip, rHip, lKnee, rKnee, lAnkle, rAnkle)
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
    jpegFallbackEnabled: Boolean,
    onCameraFacingBound: (Boolean) -> Unit,
    onAutoFlipCamera: () -> Unit,
    onVideoFrame: (ImageProxy) -> Unit,
    onPoseDetected: (Pose, Int, Int) -> Unit,
    onSelfFrameReady: (Bitmap?, ByteArray) -> Unit,
    isFullScreen: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier.background(Color(0xFF0F172A))) {
        if (cameraGranted) {
            // 1. Luôn hiển thị trực tiếp Camera PreviewView thật tại đúng khung hình (PiP hoặc FullScreen)
            PvpSafeCameraPreview(
                preferFrontCamera = useFrontCamera,
                jpegFallbackEnabled = jpegFallbackEnabled,
                onCameraFacingBound = onCameraFacingBound,
                onAutoFlipCamera = onAutoFlipCamera,
                onVideoFrame = onVideoFrame,
                onPose = onPoseDetected,
                onSelfFrameReady = onSelfFrameReady,
                modifier = Modifier.fillMaxSize()
            )
            // 2. Lớp phủ Bitmap dự phòng chỉ dùng khi đang ở chế độ dự phòng JPEG (khi WebRTC thông, PreviewView chạy trực tiếp 30 FPS)
            if (jpegFallbackEnabled && selfBitmap != null) {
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

@SuppressLint("UnsafeOptInUsageError")
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
@Composable
private fun PvpSafeCameraPreview(
    preferFrontCamera: Boolean,
    jpegFallbackEnabled: Boolean,
    onCameraFacingBound: (Boolean) -> Unit,
    onAutoFlipCamera: () -> Unit,
    onVideoFrame: (ImageProxy) -> Unit,
    onPose: (Pose, Int, Int) -> Unit,
    onSelfFrameReady: (Bitmap?, ByteArray) -> Unit,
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
    val frameEncoderExecutor = remember {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "Vigil-PvpFrameEncoder").apply { isDaemon = true }
        }
    }
    val encoderBusy = remember { AtomicBoolean(false) }
    val poseBusy = remember { AtomicBoolean(false) }

    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val latestJpegFallback by rememberUpdatedState(jpegFallbackEnabled)
    val latestOnFacing by rememberUpdatedState(onCameraFacingBound)
    val latestOnAutoFlip by rememberUpdatedState(onAutoFlipCamera)
    val latestOnVideoFrame by rememberUpdatedState(onVideoFrame)
    val latestOnPose by rememberUpdatedState(onPose)
    val latestOnSelfFrame by rememberUpdatedState(onSelfFrameReady)

    var receivedAnyFrame by remember(preferFrontCamera) { mutableStateOf(false) }
    val lastAnalyzerCaptureMs = remember { AtomicLong(0L) }

    // 1. Watchdog tự động đổi sang Camera Sau/Trước nếu Camera đang chọn không trả về khung hình nào sau 1.5 giây
    LaunchedEffect(preferFrontCamera) {
        delay(1500L)
        if (!receivedAnyFrame) {
            latestOnAutoFlip()
        }
    }

    // 2. Luồng dự phòng JPEG: chỉ chạy khi WebRTC chưa kết nối và proxy.toBitmap() không khả dụng
    LaunchedEffect(previewView) {
        while (true) {
            delay(180L)
            if (latestJpegFallback && !encoderBusy.get() && System.currentTimeMillis() - lastAnalyzerCaptureMs.get() > 360L) {
                val bmp = runCatching { previewView.bitmap }.getOrNull()
                if (bmp != null) {
                    receivedAnyFrame = true
                    val jpegBytes = withContext(Dispatchers.Default) {
                        runCatching {
                            val scaled = Bitmap.createScaledBitmap(bmp, 240, 320, true)
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 60, out)
                            if (out.size() > 14000) {
                                out.reset()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 45, out)
                            }
                            if (scaled != bmp) scaled.recycle()
                            bmp.recycle()
                            out.toByteArray()
                        }.getOrNull()
                    }
                    if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                        latestOnSelfFrame(null, jpegBytes)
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
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                var isUsingFront = preferFrontCamera
                var lastFrameTimeMs = 0L

                val analyzer = ImageAnalysis.Analyzer { proxy ->
                    try {
                        receivedAnyFrame = true
                        val now = System.currentTimeMillis()
                        val rot = proxy.imageInfo.rotationDegrees

                        // 1. Đẩy khung hình YUV trực tiếp sang WebRTC ở tốc độ camera (24-30 FPS), sao chép nhanh đồng bộ
                        latestOnVideoFrame(proxy)

                        // 2. Suy luận AI Pose chạy bất đồng bộ trên bản sao NV21 nếu bộ dò đang rảnh (tách rời FPS video)
                        if (poseBusy.compareAndSet(false, true)) {
                            val nv21 = runCatching { imageProxyToNv21(proxy) }.getOrNull()
                            if (nv21 != null) {
                                val srcW = proxy.width
                                val srcH = proxy.height
                                val (poseW, poseH) = if (rot == 90 || rot == 270) srcH to srcW else srcW to srcH
                                try {
                                    val input = InputImage.fromByteArray(
                                        nv21,
                                        srcW,
                                        srcH,
                                        rot,
                                        InputImage.IMAGE_FORMAT_NV21
                                    )
                                    detector.process(input)
                                        .addOnSuccessListener { latestOnPose(it, poseW, poseH) }
                                        .addOnCompleteListener { poseBusy.set(false) }
                                } catch (_: Throwable) {
                                    poseBusy.set(false)
                                }
                            } else {
                                poseBusy.set(false)
                            }
                        }

                        // 3. Nhánh nén JPEG dự phòng (~9 FPS) chỉ bật khi WebRTC chưa chảy đủ hai chiều
                        if (latestJpegFallback && now - lastFrameTimeMs >= 110L && encoderBusy.compareAndSet(false, true)) {
                            val rawBmp = runCatching { proxy.toBitmap() }.getOrNull()
                            if (rawBmp != null) {
                                lastAnalyzerCaptureMs.set(now)
                                lastFrameTimeMs = now
                                val frontSnapshot = isUsingFront
                                val submitted = runCatching {
                                    frameEncoderExecutor.execute {
                                        try {
                                            val matrix = android.graphics.Matrix().apply {
                                                if (rot != 0) postRotate(rot.toFloat())
                                                if (frontSnapshot) postScale(-1f, 1f)
                                            }
                                            val rotated = Bitmap.createBitmap(
                                                rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true
                                            )
                                            val scaled = Bitmap.createScaledBitmap(rotated, 240, 320, true)
                                            val out = ByteArrayOutputStream()
                                            scaled.compress(Bitmap.CompressFormat.JPEG, 60, out)
                                            if (out.size() > 14000) {
                                                out.reset()
                                                scaled.compress(Bitmap.CompressFormat.JPEG, 45, out)
                                            }
                                            val jpegBytes = out.toByteArray()
                                            if (rotated != rawBmp && rotated != scaled) rotated.recycle()
                                            if (rawBmp != scaled) rawBmp.recycle()
                                            latestOnSelfFrame(scaled, jpegBytes)
                                        } catch (_: Throwable) {
                                            runCatching { rawBmp.recycle() }
                                        } finally {
                                            encoderBusy.set(false)
                                        }
                                    }
                                    true
                                }.getOrDefault(false)
                                if (!submitted) {
                                    runCatching { rawBmp.recycle() }
                                    encoderBusy.set(false)
                                }
                            } else {
                                encoderBusy.set(false)
                            }
                        }
                    } finally {
                        // 4. Đóng ImageProxy ngay lập tức (không chờ ML Kit hoàn tất) để giữ nhịp camera 24-30 FPS
                        proxy.close()
                    }
                }

                fun buildAnalysisFor(cameraInfo: CameraInfo?): ImageAnalysis {
                    val analysisBuilder = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    pickTargetFpsRange(cameraInfo)?.let { fpsRange ->
                        Camera2Interop.Extender(analysisBuilder)
                            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
                    }
                    return analysisBuilder.build().also { it.setAnalyzer(executor, analyzer) }
                }

                provider.unbindAll()

                val availableInfos = runCatching { provider.availableCameraInfos }.getOrDefault(emptyList())
                val primarySelector = if (preferFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val fallbackSelector = if (preferFrontCamera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val anyCameraSelector = CameraSelector.Builder().build()

                val candidates = listOf(
                    Triple(
                        primarySelector,
                        preferFrontCamera,
                        runCatching { primarySelector.filter(availableInfos).firstOrNull() }.getOrNull()
                    ),
                    Triple(
                        fallbackSelector,
                        !preferFrontCamera,
                        runCatching { fallbackSelector.filter(availableInfos).firstOrNull() }.getOrNull()
                    ),
                    Triple(
                        anyCameraSelector,
                        false,
                        runCatching { anyCameraSelector.filter(availableInfos).firstOrNull() }.getOrNull()
                    )
                )

                for ((selector, frontFlag, camInfo) in candidates) {
                    val analysis = buildAnalysisFor(camInfo)
                    val bound = runCatching {
                        provider.bindToLifecycle(owner, selector, preview, analysis)
                        true
                    }.getOrDefault(false)
                    if (bound) {
                        isUsingFront = frontFlag
                        latestOnFacing(isUsingFront)
                        break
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
            runCatching { frameEncoderExecutor.shutdown() }
        }
    }

    AndroidView({ previewView }, modifier)
}

/**
 * Chọn dải FPS hợp lệ từ `CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES` của camera đang dùng:
 * ưu tiên `upper == 30` với `lower >= 15` cao nhất; nếu không có, chọn dải có `upper <= 30` cao nhất.
 * Trả về `null` nếu không đọc được hoặc danh sách rỗng (không ép FPS phần cứng).
 */
@SuppressLint("UnsafeOptInUsageError")
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
private fun pickTargetFpsRange(cameraInfo: CameraInfo?): Range<Int>? {
    if (cameraInfo == null) return null
    val ranges = runCatching {
        Camera2CameraInfo.from(cameraInfo)
            .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
    }.getOrNull()
    if (ranges.isNullOrEmpty()) return null

    val preferred = ranges
        .filter { it.upper == 30 && it.lower >= 15 }
        .maxByOrNull { it.lower }
    if (preferred != null) return preferred

    return ranges
        .filter { it.upper <= 30 }
        .maxWithOrNull(compareBy<Range<Int>> { it.upper }.thenBy { it.lower })
}

/**
 * Chuyển đổi khung hình YUV_420_888 của CameraX sang mảng byte NV21 (Y + xen kẽ VU) để chạy ML Kit bất đồng bộ
 * mà không cần giữ [ImageProxy] mở trong suốt thời gian suy luận AI.
 */
private fun imageProxyToNv21(image: ImageProxy): ByteArray? {
    val planes = image.planes
    if (planes.size < 3) return null
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null

    val ySize = width * height
    val chromaW = (width + 1) / 2
    val chromaH = (height + 1) / 2
    val out = ByteArray(ySize + chromaW * chromaH * 2)

    // 1. Sao chép mặt phẳng độ sáng Y
    val yPlane = planes[0]
    val yBuf = yPlane.buffer.duplicate()
    val yRowStride = yPlane.rowStride
    val yPixelStride = yPlane.pixelStride
    val yCap = yBuf.capacity()
    if (yPixelStride == 1 && yRowStride == width) {
        val toRead = minOf(ySize, yCap)
        yBuf.position(0)
        yBuf.get(out, 0, toRead)
    } else if (yPixelStride == 1) {
        var dstPos = 0
        for (row in 0 until height) {
            val rowStart = row * yRowStride
            if (rowStart >= yCap) break
            val toRead = minOf(width, yCap - rowStart)
            yBuf.limit(yCap)
            yBuf.position(rowStart)
            yBuf.get(out, dstPos, toRead)
            dstPos += width
        }
    } else {
        var dstPos = 0
        for (row in 0 until height) {
            val rowStart = row * yRowStride
            for (col in 0 until width) {
                val idx = rowStart + col * yPixelStride
                out[dstPos++] = if (idx < yCap) yBuf.get(idx) else 0
            }
        }
    }

    // 2. Sao chép xen kẽ V (chẵn) và U (lẻ) chuẩn NV21 (hỗ trợ cả pixelStride == 1 và pixelStride == 2)
    val uPlane = planes[1]
    val vPlane = planes[2]
    val uBuf = uPlane.buffer.duplicate()
    val vBuf = vPlane.buffer.duplicate()
    val uRowStride = uPlane.rowStride
    val vRowStride = vPlane.rowStride
    val uPixelStride = uPlane.pixelStride
    val vPixelStride = vPlane.pixelStride
    val uCap = uBuf.capacity()
    val vCap = vBuf.capacity()

    val uNeed = (chromaW - 1) * uPixelStride + 1
    val vNeed = (chromaW - 1) * vPixelStride + 1
    val uRowBytes = ByteArray(uNeed)
    val vRowBytes = ByteArray(vNeed)

    var uvDst = ySize
    for (row in 0 until chromaH) {
        val uRowStart = row * uRowStride
        val vRowStart = row * vRowStride
        val uAvail = if (uRowStart < uCap) minOf(uNeed, uCap - uRowStart) else 0
        val vAvail = if (vRowStart < vCap) minOf(vNeed, vCap - vRowStart) else 0

        if (uAvail > 0) {
            uBuf.limit(uCap)
            uBuf.position(uRowStart)
            uBuf.get(uRowBytes, 0, uAvail)
        }
        if (vAvail > 0) {
            vBuf.limit(vCap)
            vBuf.position(vRowStart)
            vBuf.get(vRowBytes, 0, vAvail)
        }

        var uIdx = 0
        var vIdx = 0
        for (col in 0 until chromaW) {
            out[uvDst++] = if (vIdx < vAvail) vRowBytes[vIdx] else 128.toByte()
            out[uvDst++] = if (uIdx < uAvail) uRowBytes[uIdx] else 128.toByte()
            vIdx += vPixelStride
            uIdx += uPixelStride
        }
    }
    return out
}
