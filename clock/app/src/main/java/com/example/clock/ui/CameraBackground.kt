package com.example.clock.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.max

/** 카메라 배경: 끔 / 후면 카메라 (폰 기본 카메라) / 전면 카메라. 켜져 있으면 다른 배경보다 우선. */
enum class CameraBg(val label: String) { Off("꺼짐"), Back("후면"), Front("전면") }

/** 카메라 배경 전용 상세 메뉴 ↔ 카메라 미리보기 (확대 배율 · 캡쳐할 화면). */
object CameraUi {
    /** 확대 배율 (1 = 원래). 카메라를 바꾸면 1로. */
    var zoom by androidx.compose.runtime.mutableFloatStateOf(1f)
    /** 이 카메라의 최대 배율 (최대 10배로 제한). */
    var maxZoom by androidx.compose.runtime.mutableFloatStateOf(1f)
    /** 폰을 뒤집어 일시 정지 ([FlipPause]): 카메라를 끄고 마지막 화면만 남김. */
    var paused by androidx.compose.runtime.mutableStateOf(false)
    /** 글자 읽기 창 ([TextScanDialog]) 이 카메라를 쓰는 동안: 배경 카메라를 잠시 끔 (카메라는 한 번에 하나만). */
    var scanning by androidx.compose.runtime.mutableStateOf(false)
    internal var view: TextureView? = null

    /** 지금 카메라 화면을 사진 앱 Pictures/영원한시계 에 JPEG 로 저장 (시계 글자 없이). 파일 이름 또는 null. */
    fun capture(context: Context): String? {
        val bmp = view?.bitmap ?: return null
        val name = "camera_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + ".jpg"
        return runCatching {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/영원한시계")
            }
            val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            context.contentResolver.openOutputStream(uri)!!.use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
            name
        }.getOrNull().also { bmp.recycle() }
    }
}

fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * 카메라 실시간 영상을 배경으로 (화면 가득, 가운데를 잘라 맞춤).
 * 앱이 화면에 보이는 동안만 카메라를 켜고 (ON_START), 나가면 바로 끔 (ON_STOP) → 배터리·사생활 보호.
 */
@Composable
fun CameraBackground(facing: CameraBg, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    key(facing) {
        val preview = remember { CameraPreview(context.applicationContext, front = facing == CameraBg.Front) }
        DisposableEffect(preview) {
            CameraUi.zoom = 1f
            onDispose { CameraUi.view = null }
        }
        // 전용 메뉴에서 확대·축소하면 바로 반영
        androidx.compose.runtime.LaunchedEffect(preview, CameraUi.zoom) { preview.applyZoom() }
        // 뒤집어 일시 정지 → 카메라 끄기, 다시 재생 → 켜기 (앱이 보이는 동안만)
        androidx.compose.runtime.LaunchedEffect(preview, CameraUi.paused, CameraUi.scanning) {
            if (CameraUi.paused || CameraUi.scanning) preview.stop()
            else if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) preview.start()
        }
        DisposableEffect(preview, lifecycle) {
            val observer = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> if (!CameraUi.paused && !CameraUi.scanning) preview.start()
                    Lifecycle.Event.ON_STOP -> preview.stop()
                    else -> {}
                }
            }
            lifecycle.addObserver(observer) // 이미 보이는 중이면 바로 ON_START 가 옴
            onDispose {
                lifecycle.removeObserver(observer)
                preview.stop()
            }
        }
        AndroidView(factory = { ctx -> TextureView(ctx).also { preview.attach(it) } }, modifier = modifier)
    }
}

/** Camera2 미리보기 (TextureView). 모든 콜백은 메인 스레드. */
private class CameraPreview(private val context: Context, private val front: Boolean) {
    private val main = Handler(Looper.getMainLooper())
    private var view: TextureView? = null
    private var started = false
    private var opening = false
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var previewSize: Size? = null
    private var fpsRange: android.util.Range<Int>? = null
    private var builder: CaptureRequest.Builder? = null
    /** 확대 방식: Android 11+ 는 CONTROL_ZOOM_RATIO, 그 전은 센서 영역 잘라내기. */
    private var useRatio = false
    private var activeArray: android.graphics.Rect? = null

    fun attach(v: TextureView) {
        view = v
        CameraUi.view = v
        v.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = open()
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = transform()
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                close()
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        if (v.isAvailable) open()
    }

    fun start() {
        started = true
        open()
    }

    fun stop() {
        started = false
        close()
    }

    @SuppressLint("MissingPermission")
    private fun open() {
        val v = view ?: return
        if (!started || !v.isAvailable || device != null || opening) return
        if (!hasCameraPermission(context)) return
        val cm = context.getSystemService(CameraManager::class.java) ?: return
        try {
            val want = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == want }
                ?: cm.cameraIdList.firstOrNull() ?: return
            val ch = cm.getCameraCharacteristics(id)
            val sizes = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(SurfaceTexture::class.java).orEmpty()
            // 배경이라 선명할 필요가 적으므로 1280×720 이하 중 가장 큰 것 (1080p 는 카메라·화면 처리 부담 → 발열)
            previewSize = sizes.filter { it.width <= MAX_W && it.height <= MAX_H }.maxByOrNull { it.width * it.height }
                ?: sizes.minByOrNull { it.width * it.height } ?: return
            // 초당 장수: 15장 이하 중 가장 빠른 것 (없으면 가장 느린 것). 30장 → 15장이면 카메라·화면 일이 절반
            val ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
            fpsRange = ranges.filter { it.upper <= MAX_FPS }.maxWithOrNull(compareBy({ it.upper }, { it.lower }))
                ?: ranges.minByOrNull { it.upper }
            // 확대 한계 (최대 10배)
            val ratioRange = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R)
                ch.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) else null
            useRatio = ratioRange != null
            activeArray = ch.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val maxZ = ratioRange?.upper ?: ch.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
            CameraUi.maxZoom = maxZ.coerceIn(1f, MAX_ZOOM)
            opening = true
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(cam: CameraDevice) {
                    opening = false
                    if (!started) {
                        cam.close()
                        return
                    }
                    device = cam
                    startSession(cam)
                }
                override fun onDisconnected(cam: CameraDevice) {
                    opening = false
                    cam.close()
                    if (device === cam) device = null
                }
                override fun onError(cam: CameraDevice, error: Int) {
                    Log.w(TAG, "카메라 오류 $error")
                    onDisconnected(cam)
                }
            }, main)
        } catch (e: Exception) {
            opening = false
            Log.w(TAG, "카메라 열기 실패", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun startSession(cam: CameraDevice) {
        val st = view?.surfaceTexture ?: return
        val ps = previewSize ?: return
        try {
            st.setDefaultBufferSize(ps.width, ps.height)
            val surface = Surface(st)
            val b = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            }
            builder = b
            setZoomOn(b)
            val request = b.build()
            cam.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (device !== cam) {
                        s.close()
                        return
                    }
                    session = s
                    runCatching { s.setRepeatingRequest(request, null, main) }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) {
                    Log.w(TAG, "카메라 미리보기 설정 실패")
                }
            }, main)
            transform()
        } catch (e: Exception) {
            Log.w(TAG, "카메라 미리보기 시작 실패", e)
        }
    }

    /** 확대 배율을 바꿔 미리보기를 다시 요청. */
    fun applyZoom() {
        val s = session ?: return
        val b = builder ?: return
        setZoomOn(b)
        runCatching { s.setRepeatingRequest(b.build(), null, main) }
    }

    private fun setZoomOn(b: CaptureRequest.Builder) {
        val z = CameraUi.zoom.coerceIn(1f, CameraUi.maxZoom)
        if (useRatio && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            b.set(CaptureRequest.CONTROL_ZOOM_RATIO, z)
        } else {
            val a = activeArray ?: return
            val w = (a.width() / z).toInt()
            val h = (a.height() / z).toInt()
            val l = a.left + (a.width() - w) / 2
            val t = a.top + (a.height() - h) / 2
            b.set(CaptureRequest.SCALER_CROP_REGION, android.graphics.Rect(l, t, l + w, t + h))
        }
    }

    private fun close() {
        builder = null
        runCatching { session?.close() }
        session = null
        runCatching { device?.close() }
        device = null
    }

    /** 화면 방향에 맞게 돌리고, 비율을 유지한 채 화면을 꽉 채움 (넘치는 가장자리는 잘림). */
    private fun transform() {
        val v = view ?: return
        val ps = previewSize ?: return
        val vw = v.width.toFloat()
        val vh = v.height.toFloat()
        if (vw <= 0f || vh <= 0f) return
        val rotation = v.display?.rotation ?: Surface.ROTATION_0
        val cx = vw / 2f
        val cy = vh / 2f
        val m = Matrix()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            val viewRect = RectF(0f, 0f, vw, vh)
            val bufferRect = RectF(0f, 0f, ps.height.toFloat(), ps.width.toFloat())
            bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
            m.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = max(vh / ps.height, vw / ps.width)
            m.postScale(scale, scale, cx, cy)
            m.postRotate(90f * (rotation - 2), cx, cy)
        } else {
            // 세로 화면: 영상은 (높이 × 너비) 모양으로 늘어나 들어옴 → 비율을 되돌려 가운데 자르기
            val bufAspect = ps.height.toFloat() / ps.width
            val viewAspect = vw / vh
            if (viewAspect < bufAspect) m.setScale(bufAspect / viewAspect, 1f, cx, cy)
            else m.setScale(1f, viewAspect / bufAspect, cx, cy)
            if (rotation == Surface.ROTATION_180) m.postRotate(180f, cx, cy)
        }
        v.setTransform(m)
    }

    companion object {
        private const val TAG = "ClockCamera"
        /** 배경 영상 최대 크기·초당 장수 (발열을 줄이려고 낮춤). */
        private const val MAX_W = 1280
        private const val MAX_H = 720
        private const val MAX_FPS = 15
        private const val MAX_ZOOM = 10f
    }
}
