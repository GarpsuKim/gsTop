package com.jwsft.couplelook.auto

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.jwsft.couplelook.MainActivity
import com.jwsft.couplelook.R
import com.jwsft.couplelook.Telegram
import com.jwsft.couplelook.UserStore
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import kotlin.math.abs

/*
 * CCTV 침입 탐지 ([📹 CCTV ▾] → 설정 / 침입탐지 개시 / 침입탐지 종료).
 *
 *  [침입탐지 개시] → (탐지 개시 대기 시간) → 카메라로 감시 → 움직임 발견 → 사진 1장 + 동영상 몇 초 저장,
 *  화면에 크게 "침입 탐지 발견. 알람 준비중" → (알람 통보 대기 시간) 안에 [침입탐지 종료] 를 누르지 않으면
 *  알람 처리: 경보음 · 텔레그램 (사진·동영상) · 카카오톡 나에게 보내기 (글만) · 이메일 (추후 지원).
 *
 * 움직임 탐지는 PC 의 gsHomeManager MotionDetector 와 같은 방식: 작은 흑백 영상 + 3x3 흐림 + 이동 평균 배경,
 * 픽셀 임계값 + 변화 면적(%) + 연속 프레임 확인, 조명 급변(화면 대부분 변화)은 무시, 시작 직후 안정화 (워밍업).
 *
 * 카메라는 상시 알림이 있는 서비스 ([CctvService], 카메라 종류) 에서 써서, 시계 화면을 나가도 계속 감시.
 */

/** 진행 단계. */
enum class CctvPhase { Idle, Arming, Watching, Detected, Alarm }

/** 화면 쪽에서 보는 상태 (서비스가 메인 스레드에서 바꿈). */
object CctvUi {
    var phase by mutableStateOf(CctvPhase.Idle)

    /** Arming · Detected 의 끝나는 시각 (System.currentTimeMillis). */
    var until by mutableLongStateOf(0L)

    /** 이번 탐지에서 텔레그램·카카오톡 중 하나라도 보냈는지 (둘 다 꺼짐 → false: 경보음만). */
    var messaged by mutableStateOf(true)

    /** [설정] 창 열기. */
    var settingsOpen by mutableStateOf(false)

    /** [침입탐지 종료] 암호 묻는 창 열기 (메뉴 · 큰 글씨 화면 · 알림에서). */
    var askStop by mutableStateOf(false)
}

/** 카메라: 전면 (화면 쪽, 시계를 세워 두면 방 안을 봄) / 후면. */
enum class CctvCamera(val label: String) { Front("전면 (화면 쪽)"), Back("후면") }

data class CctvSettings(
    val startDelay: Int = 30,
    val alertDelay: Int = 30,
    val alarm: Boolean = true,
    val telegram: Boolean = true,
    val kakao: Boolean = true,
    val camera: CctvCamera = CctvCamera.Front,
    /** 종료 암호 (4자 이상, 자유 형식). 없으면 개시할 수 없음. */
    val password: String = "",
    /** 화면 고정: 감시하는 동안 시계 앱을 나가지 못하게 (안드로이드 "앱 고정"). */
    val pin: Boolean = false,
)

object Cctv {
    const val TAG = "Cctv"

    /** 대기 시간 고르기 목록 (초). */
    val DELAYS = listOf(5, 10, 15, 20, 30, 60, 90, 120, 180, 300)

    /** 탐지 때 녹화하는 동영상 길이 (초). */
    const val VIDEO_SECONDS = 5

    /** 알람을 처리한 뒤 다시 감시하기까지 쉬는 시간 (같은 침입자로 알람이 계속 반복되지 않게). */
    const val REARM_MS = 60_000L

    private const val PREFS = "cctv"

    fun load(context: Context): CctvSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = CctvSettings()
        return CctvSettings(
            startDelay = p.getInt("start_delay", d.startDelay),
            alertDelay = p.getInt("alert_delay", d.alertDelay),
            alarm = p.getBoolean("alarm", d.alarm),
            telegram = p.getBoolean("telegram", d.telegram),
            kakao = p.getBoolean("kakao", d.kakao),
            camera = CctvCamera.entries.firstOrNull { it.name == p.getString("camera", null) } ?: d.camera,
            password = if (p.contains(KEY_PASSWORD)) com.jwsft.couplelook.Secrets.dec(p.getString(KEY_PASSWORD, "")) else d.password,
            pin = p.getBoolean("pin", d.pin),
        )
    }

    fun save(context: Context, s: CctvSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("start_delay", s.startDelay)
            .putInt("alert_delay", s.alertDelay)
            .putBoolean("alarm", s.alarm)
            .putBoolean("telegram", s.telegram)
            .putBoolean("kakao", s.kakao)
            .putString("camera", s.camera.name)
            .putString(KEY_PASSWORD, com.jwsft.couplelook.Secrets.enc(s.password))
            .putBoolean("pin", s.pin)
            .apply()
    }

    /** 종료 암호 저장 이름 (설정 백업에서는 비밀값으로 다룸). */
    const val KEY_PASSWORD = "password"

    /** 종료 암호 최소 길이. */
    const val MIN_PASSWORD = 4

    /** 감시 중이라는 기록 (앱이 죽거나 폰이 꺼졌다 켜지면 "중단됨" 을 알리려고). */
    private const val KEY_ACTIVE = "active"

    fun hasPassword(context: Context) = load(context).password.length >= MIN_PASSWORD

    fun passwordOk(context: Context, typed: String): Boolean {
        val pw = load(context).password
        return pw.length >= MIN_PASSWORD && typed == pw
    }

    internal fun setActive(context: Context, on: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, on).apply()

    internal fun wasActive(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVE, false)

    /** [침입탐지 개시]: 카메라 권한·종료 암호는 부르는 쪽에서 확인. */
    fun start(context: Context) {
        ContextCompat.startForegroundService(
            context, Intent(context, CctvService::class.java).setAction(CctvService.ACTION_START),
        )
    }

    /**
     * [침입탐지 종료]: 어느 단계든 끝냄 (경보음도 멈춤). **암호가 맞은 뒤에만** 부를 것
     * ([passwordOk]. 화면에서는 [CctvUi.askStop] 으로 암호 창을 띄움).
     */
    fun stop(context: Context) {
        AlarmTone.stop()
        if (CctvUi.phase == CctvPhase.Idle) return
        context.startService(Intent(context, CctvService::class.java).setAction(CctvService.ACTION_STOP))
    }

    /** 텔레그램·카카오톡 (설정에서 고른 것) 으로 글 보내기. 백그라운드 스레드에서 보냄, 결과는 기록만. */
    fun notify(context: Context, text: String) {
        val app = context.applicationContext
        val s = load(app)
        if (!s.telegram && !s.kakao) return
        Thread {
            val results = mutableListOf<String>()
            if (s.telegram) results += "텔레그램: " + runCatching { Telegram.sendText(app, text); "보냄" }
                .getOrElse { it.message ?: it.toString() }
            if (s.kakao) results += "카카오톡: " + runCatching { Kakao.sendMemo(app, text); "보냄" }
                .getOrElse { it.message ?: it.toString() }
            Log.i(TAG, "안내 메시지: " + results.joinToString(" / "))
        }.start()
    }

    /** 폰이 새로 켜짐: 감시 중이었으면 "꺼졌다 켜졌습니다" 를 알림 (부팅 때는 카메라 서비스를 다시 켤 수 없음). */
    fun onBoot(context: Context) {
        if (!wasActive(context)) return
        setActive(context, false)
        Log.w(TAG, "감시 중에 폰이 꺼졌다 켜짐")
        notify(context, "⚠️ CoupleLook: 침입탐지 중에 폰이 꺼졌다 켜졌습니다. 침입탐지가 중단되었습니다.\n현재시각 : " + time(System.currentTimeMillis()))
    }

    fun time(ms: Long): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
}

/**
 * 움직임 탐지 (PC gsHomeManager 의 MotionDetector 를 옮김). 흑백 프레임을 넣고 침입으로 확정되면 true.
 */
class MotionDetector(
    private val pixelThreshold: Int = 25,
    private val areaPercent: Double = 1.0,
    private val confirmFrames: Int = 2,
    private val lightingPercent: Double = 60.0,
    private val warmupFrames: Int = 10,
    private val alpha: Float = 0.05f,
) {
    private var bg = FloatArray(0)
    private var w = 0
    private var h = 0
    private var warmup = 0
    private var consec = 0

    /** 마지막 프레임의 변화 면적 (%), 기록용. */
    var lastArea = 0.0
        private set

    fun reset() {
        bg = FloatArray(0)
        consec = 0
    }

    fun update(gray: ByteArray, width: Int, height: Int): Boolean {
        val cur = blur(gray, width, height)
        val n = cur.size
        if (bg.size != n || w != width || h != height) {
            w = width
            h = height
            bg = FloatArray(n) { cur[it] }
            warmup = warmupFrames
            return false
        }
        val mask = BooleanArray(n)
        var changed = 0
        for (i in 0 until n) {
            if (abs(cur[i] - bg[i]) > pixelThreshold) {
                mask[i] = true
                changed++
            }
        }
        val pct = 100.0 * changed / n
        lastArea = pct
        if (warmup > 0) { // 노출 안정화 중: 배경을 빠르게 따라감
            warmup--
            for (i in 0 until n) bg[i] += 0.5f * (cur[i] - bg[i])
            consec = 0
            return false
        }
        if (pct >= lightingPercent) { // 조명·노출 급변: 침입이 아니라 장면 전체 변화
            for (i in 0 until n) bg[i] = cur[i]
            warmup = 3
            consec = 0
            return false
        }
        if (pct >= areaPercent) consec++ else consec = 0
        if (consec >= confirmFrames) {
            consec = 0
            for (i in 0 until n) bg[i] = cur[i] // 새 장면을 배경으로 (같은 변화로 반복 탐지되지 않게)
            return true
        }
        // 배경 갱신: 변화 없는 픽셀은 보통 속도, 변한 픽셀은 아주 느리게 (침입자가 배경에 녹지 않게)
        val slow = alpha * 0.1f
        for (i in 0 until n) bg[i] += (if (mask[i]) slow else alpha) * (cur[i] - bg[i])
        return false
    }

    private fun blur(g: ByteArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(g.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                var cnt = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        sum += g[yy * w + xx].toInt() and 0xFF
                        cnt++
                    }
                }
                out[y * w + x] = sum.toFloat() / cnt
            }
        }
        return out
    }
}

/**
 * 카메라 감시 서비스 (상시 알림, 카메라 종류). 단계: Arming (대기) → Watching (감시) → Detected (알람 대기)
 * → Alarm (알람 처리) → [Cctv.REARM_MS] 쉬고 다시 Watching. [침입탐지 종료] 까지 계속.
 */
class CctvService : LifecycleService() {
    companion object {
        const val ACTION_START = "com.jwsft.couplelook.cctv.START"
        const val ACTION_STOP = "com.jwsft.couplelook.cctv.STOP"
        /** 시계 화면을 열면서 종료 암호 창을 띄움 (알림의 [침입탐지 종료]). */
        const val EXTRA_ASK_STOP = "cctv_ask_stop"
        private const val CHANNEL_ID = "cctv"
        private const val NOTIFICATION_ID = 7710
        private const val FRAME_MS = 200L // 1초에 5장만 분석 (배터리·발열)
        private const val TARGET_COLS = 80 // 분석용 흑백 영상 가로 크기 (80 x 60 정도)
    }

    private val main = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private val detector = MotionDetector()
    private lateinit var settings: CctvSettings

    @Volatile private var watching = false
    private var lastFrame = 0L
    private var frames = 0
    private var detectedAt = 0L
    private var snapshot: File? = null
    private var video: File? = null
    private var videoDone = true
    private var alarmPending = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                finish(getString(R.string.cctv_toast_stopped))
                return START_NOT_STICKY
            }
            ACTION_START -> begin(resume = false)
            else -> {
                // 시스템이 서비스를 다시 띄운 경우 (메모리 부족 등으로 앱이 죽었다가, START_STICKY):
                // 감시 중이었으면 바로 다시 감시 (대기 없이). 카메라 서비스를 못 켜면 "중단됨" 을 알림
                if (!Cctv.wasActive(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                Log.w(Cctv.TAG, "앱이 다시 시작됨 → 감시 이어서")
                begin(resume = true)
            }
        }
        // 감시 중에 앱이 죽으면 시스템이 서비스를 다시 띄우게 (강제 중지는 막을 수 없음)
        return START_STICKY
    }

    /** 앱 목록(최근 앱)에서 시계를 밀어 없애도 서비스는 그대로 (안내만 기록). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (CctvUi.phase != CctvPhase.Idle) Log.w(Cctv.TAG, "최근 앱에서 시계가 지워짐 → 감시는 계속")
    }

    private fun begin(resume: Boolean) {
        settings = Cctv.load(this)
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(getString(R.string.cctv_notif_arming)),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0,
            )
        }.onFailure { Log.w(Cctv.TAG, "서비스 시작 실패", it) }.isSuccess
        if (!ok) {
            CctvUi.phase = CctvPhase.Idle
            if (resume) {
                // 앱이 뒤에서 다시 시작되면 안드로이드가 카메라 서비스를 막을 수 있음 → 중단을 알림
                Cctv.setActive(this, false)
                Cctv.notify(this, "⚠️ CoupleLook: 앱이 닫혀 침입탐지가 중단되었습니다.\n현재시각 : " + Cctv.time(System.currentTimeMillis()))
            } else {
                toast(getString(R.string.cctv_toast_fail, "카메라 서비스를 시작하지 못했습니다"))
            }
            stopSelf()
            return
        }
        main.removeCallbacksAndMessages(null)
        unbindCamera()
        Cctv.setActive(this, true)
        if (resume) {
            Cctv.notify(this, "⚠️ CoupleLook: 앱이 닫혔다가 다시 켜져 침입탐지를 이어서 합니다.\n현재시각 : " + Cctv.time(System.currentTimeMillis()))
            // 새로 뜬 앱이라 화면 상태는 "꺼짐" → 감시 단계로 표시한 뒤 카메라를 켬 (안 그러면 startWatching 이 그냥 돌아감)
            CctvUi.phase = CctvPhase.Arming
            CctvUi.until = 0L
            startWatching()
            return
        }
        // 개시 안내 메시지 (텔레그램·카카오톡): 현재시각과 해제 암호
        Cctv.notify(
            this,
            "침입탐지 시작합니다. 현재시각 : " + Cctv.time(System.currentTimeMillis()) + "  해제 암호 : " + settings.password,
        )
        CctvUi.phase = CctvPhase.Arming
        CctvUi.until = System.currentTimeMillis() + settings.startDelay * 1000L
        toast(getString(R.string.cctv_toast_arming, settings.startDelay))
        Log.i(Cctv.TAG, "개시: ${settings.startDelay}초 뒤 감시")
        main.postDelayed({ startWatching() }, settings.startDelay * 1000L)
    }

    /** 카메라를 켜고 감시 시작. */
    private fun startWatching() {
        if (CctvUi.phase == CctvPhase.Idle) return
        CctvUi.phase = CctvPhase.Watching
        CctvUi.until = 0L
        updateNotification(getString(R.string.cctv_notif_watching))
        ProcessCameraProvider.getInstance(this).addListener({
            val p = runCatching { ProcessCameraProvider.getInstance(this).get() }.getOrNull()
            if (p == null || CctvUi.phase == CctvPhase.Idle) {
                if (p == null) finish(getString(R.string.cctv_toast_fail, "카메라를 열지 못했습니다"))
                return@addListener
            }
            provider = p
            if (!bindCamera(p)) return@addListener
            detector.reset()
            watching = true
            toast(getString(R.string.cctv_toast_watching))
            Log.i(Cctv.TAG, "감시 시작")
        }, ContextCompat.getMainExecutor(this))
    }

    /** 분석 + 동영상 녹화를 함께 묶음. 둘을 함께 못 쓰는 폰이면 분석만 (동영상 없이). */
    private fun bindCamera(p: ProcessCameraProvider): Boolean {
        val selector = if (settings.camera == CctvCamera.Front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        @Suppress("DEPRECATION")
        val analysis = ImageAnalysis.Builder()
            .setTargetResolution(android.util.Size(640, 480))
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(analysisExecutor) { img -> runCatching { analyze(img) }; img.close() }
        val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.SD)).build()
        val vc = VideoCapture.withOutput(recorder)
        p.unbindAll()
        val withVideo = runCatching { p.bindToLifecycle(this, selector, analysis, vc) }
            .onFailure { Log.w(Cctv.TAG, "분석+동영상 묶기 실패 → 분석만", it) }.isSuccess
        videoCapture = if (withVideo) vc else null
        if (!withVideo) {
            val ok = runCatching { p.bindToLifecycle(this, selector, analysis) }
                .onFailure { Log.w(Cctv.TAG, "카메라 묶기 실패", it) }.isSuccess
            if (!ok) {
                finish(getString(R.string.cctv_toast_fail, "카메라를 쓸 수 없습니다 (다른 앱이 쓰는 중이거나 이 카메라가 없음)"))
                return false
            }
        }
        return true
    }

    /** 분석 스레드: 작은 흑백 영상으로 움직임 판정, 탐지되면 그 프레임을 사진으로 저장. */
    private fun analyze(img: ImageProxy) {
        if (!watching) return
        val now = System.currentTimeMillis()
        if (now - lastFrame < FRAME_MS) return
        lastFrame = now
        val plane = img.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixStride = plane.pixelStride
        val step = maxOf(1, img.width / TARGET_COLS)
        val gw = img.width / step
        val gh = img.height / step
        val gray = ByteArray(gw * gh)
        for (y in 0 until gh) {
            val row = y * step * rowStride
            for (x in 0 until gw) gray[y * gw + x] = buf.get(row + x * step * pixStride)
        }
        val hit = detector.update(gray, gw, gh)
        if (++frames % 25 == 0) Log.d(Cctv.TAG, "분석 ${frames}장 (${gw}x$gh), 변화 %.2f%%".format(detector.lastArea))
        if (hit) {
            watching = false
            Log.w(Cctv.TAG, "움직임 탐지: 변화 %.1f%%".format(detector.lastArea))
            saveSnapshot(img)
            main.post { onDetected() }
        }
    }

    private fun saveSnapshot(img: ImageProxy) {
        runCatching {
            var bmp = img.toBitmap()
            val rot = img.imageInfo.rotationDegrees
            if (rot != 0) {
                val m = Matrix().apply { postRotate(rot.toFloat()) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            val f = File(cacheDir, "cctv/cctv_photo.jpg").apply { parentFile?.mkdirs() }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            snapshot = f
        }.onFailure { Log.w(Cctv.TAG, "사진 저장 실패", it) }
    }

    /** 탐지: 텔레그램·카카오톡 메시지는 바로 보냄 (사진 → 동영상은 녹화가 끝나는 대로). 경보음만 대기 시간 뒤 (그 사이 암호로 끄면 안 울림). */
    private fun onDetected() {
        if (CctvUi.phase != CctvPhase.Watching) return
        detectedAt = System.currentTimeMillis()
        CctvUi.phase = CctvPhase.Detected
        CctvUi.until = detectedAt + settings.alertDelay * 1000L
        updateNotification(getString(R.string.cctv_notif_detected))
        ClockWaker.bring(this, AutoEvent.CCTV)
        val anyMsg = settings.telegram || settings.kakao
        CctvUi.messaged = anyMsg
        toast(getString(if (anyMsg) R.string.cctv_toast_detected else R.string.cctv_toast_detected_nomsg, settings.alertDelay))
        startVideo()
        if (anyMsg) sendDetectedMessages() else Log.i(Cctv.TAG, "텔레그램·카카오톡 둘 다 꺼짐 → 메시지 건너뜀, 경보음만")
        main.postDelayed({ processAlarm() }, settings.alertDelay * 1000L)
    }

    @SuppressLint("MissingPermission")
    private fun startVideo() {
        val vc = videoCapture ?: return
        val f = File(cacheDir, "cctv/cctv_video.mp4").apply { parentFile?.mkdirs(); delete() }
        video = null
        videoDone = false
        recording = runCatching {
            vc.output.prepareRecording(this, FileOutputOptions.Builder(f).build())
                .start(ContextCompat.getMainExecutor(this)) { e ->
                    if (e is VideoRecordEvent.Finalize) {
                        if (e.hasError()) Log.w(Cctv.TAG, "동영상 녹화 오류 ${e.error}", e.cause)
                        // 오류가 있어도 파일이 만들어졌으면 보냄 (카메라가 먼저 꺼진 경우 등)
                        video = f.takeIf { it.length() > 0 }
                        videoDone = true
                        recording = null
                        if (alarmPending) sendVideo()
                    }
                }
        }.onFailure { Log.w(Cctv.TAG, "동영상 녹화 시작 실패", it); videoDone = true }.getOrNull()
        main.postDelayed({ recording?.stop() }, Cctv.VIDEO_SECONDS * 1000L)
    }

    private fun detectedText(): String = buildString {
        append("🚨 CoupleLook: 침입 탐지\n")
        UserStore.load(this@CctvService).name.takeIf { it.isNotBlank() }?.let { append("사용자: $it\n") }
        append("탐지 시각: ").append(Cctv.time(detectedAt)).append('\n')
        append("기기: ${Build.MANUFACTURER} ${Build.MODEL}")
    }

    /** 탐지 즉시: 텔레그램 (사진 + 글) · 카카오톡 (글). 동영상은 녹화가 끝나면 텔레그램으로 이어서 보냄. */
    private fun sendDetectedMessages() {
        val s = settings
        val photo = snapshot
        val text = detectedText()
        val alarmNote = if (s.alarm) "\n${s.alertDelay}초 뒤 경보음 (그 전에 종료 암호로 끄면 안 울림)" else ""
        val app = applicationContext
        alarmPending = s.telegram // 동영상 녹화가 끝나면 sendVideo
        if (s.telegram && videoDone) sendVideo()
        Thread {
            val results = mutableListOf<String>()
            if (s.telegram) {
                results += "텔레그램: " + runCatching {
                    if (photo != null && photo.exists()) Telegram.sendFile(app, "sendPhoto", "photo", photo, "image/jpeg", text + alarmNote)
                    else Telegram.sendText(app, "$text$alarmNote\n(사진 없음)")
                    "사진 보냄"
                }.getOrElse { it.message ?: it.toString() }
            }
            if (s.kakao) {
                val note = if (s.telegram) "\n(사진·동영상은 텔레그램으로 보냅니다)" else "\n(카카오톡 나에게 보내기는 사진·동영상을 보낼 수 없습니다)"
                results += "카카오톡: " + runCatching { Kakao.sendMemo(app, text + alarmNote + note); "보냄" }
                    .getOrElse { it.message ?: it.toString() }
            }
            Log.i(Cctv.TAG, "탐지 즉시 전송: " + results.joinToString(" / "))
            main.post {
                AutoUi.banner = getString(R.string.cctv_banner, Cctv.time(detectedAt).substring(11)) +
                    if (results.isEmpty()) "" else "\n" + results.joinToString("\n")
            }
        }.start()
    }

    /** 녹화가 끝난 동영상을 텔레그램으로 (탐지 즉시 보낸 사진 다음). 암호로 이미 끝냈어도 찍힌 것은 보냄. */
    private fun sendVideo() {
        alarmPending = false
        val clip = video?.takeIf { it.exists() && it.length() > 0 } ?: run { Log.i(Cctv.TAG, "동영상 없음"); return }
        val app = applicationContext
        Thread {
            val r = runCatching {
                Telegram.sendFile(app, "sendVideo", "video", clip, "video/mp4", "🎥 침입 탐지 동영상 (${Cctv.VIDEO_SECONDS}초)")
                "보냄"
            }.getOrElse { it.message ?: it.toString() }
            Log.i(Cctv.TAG, "텔레그램 동영상: $r")
        }.start()
    }

    /** 대기 시간 뒤: 경보음만 (메시지는 탐지 즉시 이미 보냄). 그 사이 암호로 끝냈으면 phase 가 Idle 이라 아무것도 안 함. */
    private fun processAlarm() {
        if (CctvUi.phase != CctvPhase.Detected) return
        CctvUi.phase = CctvPhase.Alarm
        CctvUi.until = 0L
        updateNotification(getString(R.string.cctv_notif_alarm))
        Log.w(Cctv.TAG, "알람 처리: 경보음 " + if (settings.alarm) "울림" else "끔 (설정)")
        if (settings.alarm) AlarmTone.start(this, 180)
        rearm()
    }

    /** 알람 뒤: 잠시 쉬었다가 다시 감시 ([침입탐지 종료] 까지 계속). */
    private fun rearm() {
        if (CctvUi.phase == CctvPhase.Idle) return
        CctvUi.phase = CctvPhase.Watching
        updateNotification(getString(R.string.cctv_notif_watching))
        main.postDelayed({
            if (CctvUi.phase == CctvPhase.Watching) {
                detector.reset()
                watching = true
            }
        }, Cctv.REARM_MS)
    }

    private fun finish(message: String) {
        watching = false
        alarmPending = false
        main.removeCallbacksAndMessages(null)
        recording?.stop()
        recording = null
        unbindCamera()
        AlarmTone.stop()
        val wasActive = CctvUi.phase != CctvPhase.Idle
        Cctv.setActive(this, false)
        CctvUi.phase = CctvPhase.Idle
        CctvUi.until = 0L
        if (wasActive) toast(message)
        Log.i(Cctv.TAG, "종료")
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun unbindCamera() {
        runCatching { provider?.unbindAll() }
        videoCapture = null
    }

    override fun onDestroy() {
        watching = false
        main.removeCallbacksAndMessages(null)
        recording?.stop()
        unbindCamera()
        analysisExecutor.shutdown()
        if (CctvUi.phase != CctvPhase.Idle) CctvUi.phase = CctvPhase.Idle
        super.onDestroy()
    }

    private fun toast(text: String) = main.post { Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show() }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.cctv_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        val open = PendingIntent.getActivity(
            this, 77,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 알림의 [침입탐지 종료]: 바로 끄지 않고 시계 화면을 열어 종료 암호를 물음
        val stop = PendingIntent.getActivity(
            this, 78,
            Intent(this, MainActivity::class.java).putExtra(EXTRA_ASK_STOP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.cctv_notif_title))
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.cctv_stop), stop)
            .build()
    }
}
