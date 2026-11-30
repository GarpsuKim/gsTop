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
import androidx.compose.runtime.key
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
        DisposableEffect(preview, lifecycle) {
            val observer = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> preview.start()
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

    fun attach(v: TextureView) {
        view = v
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
            val request = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            }.build()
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

    private fun close() {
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
    }
}
