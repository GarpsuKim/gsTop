package com.jwsft.couplelook.auto

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jwsft.couplelook.MainActivity
import com.jwsft.couplelook.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/*
 * 자동 기능 ([시보·알람] → 자동 기능)
 *  1) 뒤집으면 무음        : 폰을 엎으면 이 앱의 소리(시보·약 알림·음악·백색 소음·동영상·유튜브·인사 음악)를 끔
 *  2) 이벤트 때 화면 켜기   : 시보·약 먹을 시간 등이 오면 시계 화면을 켬 (그 뒤 화면 꺼짐은 시스템 설정대로)
 *  7) 자동 실행 (최대 5개)  : 매일 정한 시각에 인터넷 주소(기본 브라우저) 또는 앱을 엶
 *  9) 충전 시작 때 시계 켜기  : 충전기를 꽂으면 시계 화면 ("충전 중일 때 실행" 예약 작업, 보통 수 초 ~ 1~2분 뒤 → [ChargeWatch])
 * 10) 부팅 때 시계 켜기      : 폰을 켜고 잠금을 풀면 시계 화면 (기본 꺼짐)
 */

// ─────────────────────────────── 설정 ───────────────────────────────

/** 자동 실행 한 칸 (매일 [minutes] 에 인터넷 주소 또는 앱). */
data class AutoRun(
    val enabled: Boolean = false,
    val minutes: Int = 9 * 60,
    val isApp: Boolean = false,
    val url: String = "",
    val app: String = "",
    val appLabel: String = "",
) {
    val ready get() = enabled && (if (isApp) app.isNotBlank() else url.isNotBlank())
}

const val AUTO_RUN_COUNT = 5

data class AutoSettings(
    val flipMute: Boolean = false,
    val wakeOnEvent: Boolean = true,
    val runs: List<AutoRun> = List(AUTO_RUN_COUNT) { AutoRun() },
    /** 충전기를 꽂으면 시계 화면 켜기 (예약 작업, [ChargeWatch]). */
    val wakeOnCharge: Boolean = false,
    /** 폰을 켜면 (부팅 끝, 잠금 해제 뒤) 시계 화면 켜기. 기본 꺼짐. */
    val wakeOnBoot: Boolean = false,
) {
    /** "시계 켜기" 스위치가 하나라도 켜져 있음 (다른 앱 위에 표시·알림 권한이 필요). */
    val wakesClock: Boolean get() = wakeOnEvent || wakeOnCharge || wakeOnBoot
}

/** 자동 기능 설정 저장 (SharedPreferences "auto", JSON 한 덩어리). */
object AutoStore {
    private const val PREFS = "auto"

    internal fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 설정이 바뀔 때마다 늘어남 → 화면이 다시 읽음. */
    var version by mutableIntStateOf(0)
        private set

    fun load(context: Context): AutoSettings {
        val raw = prefs(context).getString("json", null) ?: return AutoSettings()
        return runCatching { fromJson(JSONObject(raw)) }.getOrElse { AutoSettings() }
    }

    /** 저장하고 자동 실행 알람·대기 서비스도 다시 맞춤. */
    fun save(context: Context, s: AutoSettings) {
        prefs(context).edit().putString("json", toJson(s).toString()).apply()
        version++
        AutoRunScheduler.update(context)
        ChargeWatch.update(context)
    }

    private fun toJson(s: AutoSettings) = JSONObject()
        .put("flipMute", s.flipMute).put("wakeOnEvent", s.wakeOnEvent)
        .put("wakeOnCharge", s.wakeOnCharge).put("wakeOnBoot", s.wakeOnBoot)
        .put(
            "runs",
            JSONArray(
                s.runs.map {
                    JSONObject().put("enabled", it.enabled).put("minutes", it.minutes).put("isApp", it.isApp)
                        .put("url", it.url).put("app", it.app).put("appLabel", it.appLabel)
                },
            ),
        )

    private fun fromJson(o: JSONObject): AutoSettings {
        val runs = o.optJSONArray("runs")
        return AutoSettings(
            flipMute = o.optBoolean("flipMute", false),
            wakeOnEvent = o.optBoolean("wakeOnEvent", true),
            wakeOnCharge = o.optBoolean("wakeOnCharge", false),
            wakeOnBoot = o.optBoolean("wakeOnBoot", false),
            runs = List(AUTO_RUN_COUNT) { i ->
                val r = runs?.optJSONObject(i) ?: return@List AutoRun()
                AutoRun(
                    enabled = r.optBoolean("enabled"), minutes = r.optInt("minutes", 9 * 60), isApp = r.optBoolean("isApp"),
                    url = r.optString("url"), app = r.optString("app"), appLabel = r.optString("appLabel"),
                )
            },
        )
    }
}

// ─────────────────────────────── 이벤트 → 시계 화면 ───────────────────────────────

/** 시계 화면을 띄우는 이유 (MainActivity 가 받아서 처리). */
object AutoEvent {
    const val EXTRA = "auto_event"
    const val CHIME = "chime"
    const val MEDICINE = "medicine"
    /** CCTV 침입 탐지 발견 ([CctvService]): 시계 화면에 크게 "침입 탐지 발견. 알람 준비중". */
    const val CCTV = "cctv"
    /** 시간표 알림의 팝업창 (출근·퇴근·수업 몇 분 전). */
    const val SCHEDULE = "schedule"
    /** 약 먹을 시간 30분 지남: 메인 화면 팝업 ([확인] 을 눌러야 닫힘). 폰을 쓰는 중이어도 시계를 앞으로. */
    const val MEDICINE_LATE = "medicine_late"
    /** 충전기를 꽂음. */
    const val CHARGE = "charge"
    /** 폰이 켜짐 (부팅 끝). */
    const val BOOT = "boot"
    /** 내 차(블루투스)에 연결됨 ([CarLink]). */
    const val CAR_ON = "car_on"
    /** 내 차 연결이 끊김 → 주차 모드 (주차 위치를 구하기 시작할 때, [CarLink]). */
    const val CAR_OFF = "car_off"
}

/** 화면에 보여 줄 것 (MainActivity·시계 화면이 읽음). */
object AutoUi {
    /** 처리할 이벤트 (MainActivity 가 꺼내 쓰고 null 로). */
    var pending by mutableStateOf<String?>(null)

    /** 화면 위쪽 안내 (누르면 닫힘). */
    var banner by mutableStateOf<String?>(null)

    /** 시계 화면이 지금 보이는지 (MainActivity onStart/onStop). 보이면 권한 없이도 바로 띄울 수 있음. */
    @Volatile
    var appVisible = false
}

object ClockWaker {
    private const val TAG = "ClockWaker"
    private const val CHANNEL_ID = "auto_events"

    /** 화면 켜기: 잠깐 켜고 놓아 줌 (ON_AFTER_RELEASE → 그 뒤 화면 꺼짐은 시스템 설정대로). */
    @Suppress("DEPRECATION")
    fun wakeScreen(context: Context) {
        val pm = context.getSystemService(PowerManager::class.java) ?: return
        if (pm.isInteractive) return
        runCatching {
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "clock:event",
            ).acquire(3_000L)
        }
    }

    /**
     * 이벤트로 시계 화면을 켜고 앞으로 가져옴.
     * [다른 앱 위에 표시] 권한이 있으면 바로 열고, 없으면 전체 화면 알림으로 (화면이 꺼져 있을 때 열림).
     * [AutoSettings.wakeOnEvent] 를 끈 경우 약 이벤트는 화면을 켜지 않음. (시보는 늘 켬)
     */
    fun bring(context: Context, event: String) {
        val s = AutoStore.load(context)
        // 매시 시보는 늘 메인 화면을 띄움 ("N시를 알려드립니다" 팝업)
        if (event == AutoEvent.MEDICINE) {
            if (!s.wakeOnEvent) return
            // 시보·약은 "화면 켜기": 이미 화면을 보고 있으면(다른 앱을 쓰는 중 등) 끼어들지 않음 (약은 알림이 따로 뜸)
            if (context.getSystemService(PowerManager::class.java)?.isInteractive == true) return
        }
        Log.i(TAG, "이벤트 $event: 화면 ${if (context.getSystemService(PowerManager::class.java)?.isInteractive == true) "켜져 있음" else "꺼져 있음 → 켬"}, 다른 앱 위에 표시=${Settings.canDrawOverlays(context)}")
        wakeScreen(context)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(AutoEvent.EXTRA, event)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // 권한이 있거나, 시계가 이미 화면에 보이면 (보이는 앱은 화면을 열 수 있음) 바로 처리
        if (Settings.canDrawOverlays(context) || AutoUi.appVisible) {
            try {
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "시계 화면 열기 실패 → 알림으로", e)
            }
        }
        notifyFullScreen(context, eventTitle(context, event), PendingIntent.getActivity(
            context, 51, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
    }

    /** 다른 화면(브라우저·앱)을 열기. 권한이 있으면 바로, 없으면 알림 (누르면 열림). */
    fun launch(context: Context, target: Intent, title: String) {
        wakeScreen(context)
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // 권한이 있거나, 시계가 화면에 보이면 (보이는 앱은 다른 화면을 열 수 있음) 바로 열기
        if (Settings.canDrawOverlays(context) || AutoUi.appVisible) {
            try {
                context.startActivity(target)
                return
            } catch (e: Exception) {
                Log.w(TAG, "열기 실패 → 알림으로", e)
            }
        }
        notifyFullScreen(context, title, PendingIntent.getActivity(
            context, 52 + (title.hashCode() and 0xFF), target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
    }

    private fun notifyFullScreen(context: Context, title: String, pi: PendingIntent) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.auto_channel), NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null) },
            )
        }
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.auto_tap_to_open))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000L)
            .build()
        try {
            nm.notify(9100 + (title.hashCode() and 0xFF), n)
        } catch (_: SecurityException) {
        }
    }

    fun eventTitle(context: Context, event: String): String = context.getString(
        when (event) {
            AutoEvent.CCTV -> R.string.cctv_notif_detected
            AutoEvent.MEDICINE -> R.string.med_now_title
            AutoEvent.CHIME -> R.string.chime_title
            AutoEvent.MEDICINE_LATE -> R.string.med_late_title
            AutoEvent.CHARGE -> R.string.auto_charge_hello
            AutoEvent.BOOT -> R.string.auto_boot_hello
            AutoEvent.CAR_ON -> R.string.car_connected
            AutoEvent.CAR_OFF -> R.string.car_parking_mode
            else -> R.string.app_name
        },
    )
}

// ─────────────────────────────── 소리 ───────────────────────────────

/** 경보음 (CCTV 침입 탐지): 알람 소리를 최대 음량으로 반복 ([seconds] 초까지, 화면을 만지거나 [stop] 하면 멈춤). */
object AlarmTone {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    fun start(context: Context, seconds: Int = 60) {
        stop()
        // 알람 음량을 최대로 (경보가 들리게). 멈추면 원래 음량으로 되돌림
        runCatching {
            val am = context.getSystemService(android.media.AudioManager::class.java) ?: return@runCatching
            audio = am
            savedVolume = am.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
            am.setStreamVolume(android.media.AudioManager.STREAM_ALARM, am.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM), 0)
        }
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: return
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setDataSource(context.applicationContext, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        handler.postDelayed({ stop() }, seconds * 1_000L)
        // CCTV 경보음은 폰을 엎어도 끄지 않음 (뒤집기 감지 안 함)
    }

    /** 울리는 중인지 ([FlipStopGuard] 가 봄). */
    val active get() = player != null

    private var audio: android.media.AudioManager? = null
    private var savedVolume = -1

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        if (savedVolume >= 0) runCatching { audio?.setStreamVolume(android.media.AudioManager.STREAM_ALARM, savedVolume, 0) }
        savedVolume = -1
        audio = null
        FlipStopGuard.release()
    }
}

/** 시간표 알림 소리 · [▶ 들어보기]: 한 번만 재생. 앱을 나가도 끝까지 (뒤집으면 멈춤). */
object GreetingPlayer {
    private var player: MediaPlayer? = null

    /** 지금 나오는 음악 (설정 창의 [들어보기] ↔ [멈추기] 표시용, null = 안 나옴). */
    var playingUri by mutableStateOf<String?>(null)
        private set

    fun play(context: Context, uri: String) {
        stop()
        if (uri.isBlank()) return
        playingUri = uri
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                )
                setDataSource(context.applicationContext, Uri.parse(uri))
                setOnCompletionListener { stop() }
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ -> stop(); true } // 파일이 지워졌거나 권한이 없어진 경우 등
                prepareAsync()
            }
        }.getOrNull()
        if (player == null) {
            playingUri = null
        } else {
            FlipStopGuard.watch(context)
            watchFlip(context)
        }
    }

    /**
     * 시간표 알림 소리 등: 소리가 나오는 동안 폰을 뒤집으면 끝냄 (설정과 상관없이 항상).
     * [뒤집으면 무음] 을 켰으면 엎어 둔 채로 울려도 바로 멈춤, 껐으면 울리는 도중 뒤집을 때만 멈춤.
     */
    private var flipDetector: FaceDownDetector? = null

    private fun watchFlip(context: Context) {
        flipDetector?.stop()
        val app = context.applicationContext
        val flipMute = AutoStore.load(app).flipMute
        flipDetector = FaceDownDetector(app, needFaceUpFirst = !flipMute) {
            Handler(Looper.getMainLooper()).post { stop() }
        }.also { it.start() }
    }

    /** 나오는 중인지 ([FlipStopGuard] 가 봄). */
    val active get() = player != null

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
        playingUri = null
        flipDetector?.stop()
        flipDetector = null
        FlipStopGuard.release()
    }
}

// ─────────────────────────────── 뒤집기 감지 ───────────────────────────────

/**
 * 알림 소리가 나는 동안 폰을 엎으면 소리를 끔 ([뒤집으면 무음] 을 켠 경우).
 * 메인 화면이 떠 있지 않아도 (앱이 백그라운드여도) 동작: 소리가 시작될 때 감지를 켜고, 모든 소리가 끝나면 끔.
 * 대상: 시간표 알림 소리 (출근·퇴근·수업·학원 시작·끝, [GreetingPlayer]). 시보는 [com.jwsft.couplelook.chime.ChimeService] 가 따로 감지.
 * 약 먹을 시간 알림 소리 ([com.jwsft.couplelook.chime.MedRemindTone]) · CCTV 경보음 ([AlarmTone]) 은 엎어도 끄지 않음 (항상 울림).
 */
object FlipStopGuard {
    private var detector: FaceDownDetector? = null

    /** 소리가 시작됨 → (설정이 켜져 있고 아직 감지 중이 아니면) 뒤집기 감지 시작. */
    fun watch(context: Context) {
        if (detector != null) return
        val app = context.applicationContext
        if (!AutoStore.load(app).flipMute) return
        detector = FaceDownDetector(app) {
            Handler(Looper.getMainLooper()).post {
                // 약 먹을 시간 알림 소리 · CCTV 경보음은 엎어도 끄지 않음 (항상 울림)
                val wasPlaying = GreetingPlayer.active
                GreetingPlayer.stop()
                if (wasPlaying) android.widget.Toast.makeText(app, R.string.auto_flip_muted, android.widget.Toast.LENGTH_SHORT).show()
                stopDetector()
            }
        }.also { it.start() }
    }

    /** 소리 하나가 멈춤 → 남은 소리가 없으면 감지 끔 (배터리). */
    fun release() {
        if (!GreetingPlayer.active) stopDetector()
    }

    /** 지금 뒤집기를 감지하는 중인지 (시험용 기록). */
    val watching get() = detector != null

    private fun stopDetector() {
        detector?.stop()
        detector = null
    }
}

/**
 * 폰을 엎었는지 감지 (가속도 센서). 화면이 바닥을 향한 채 0.8초 → [onFaceDown] 한 번.
 * 다시 세우면(화면이 위를 향하면) 다음에 또 알림.
 */
/**
 * 폰을 엎으면 (화면이 바닥) [onFaceDown]. 엎어짐 + 주변이 완전히 깜깜함 ([DARK_LUX] 이하, 화면 쪽 조도 센서) 이
 * 0.8초 넘게 이어져야 함 → 누워서 폰을 얼굴 위로 들고 볼 때처럼 화면이 아래여도 방이 밝으면 반응 안 함.
 * 조도 센서가 없는 폰은 엎어지기만 보고 판단.
 * [needFaceUpFirst] = true: 처음부터 엎어져 있던 경우는 무시하고, 바로 놓인 것을 본 뒤에
 * "뒤집는 동작" 이 있어야 [onFaceDown] (엎어 둔 채로 울리는 소리는 그대로 들리게).
 */
class FaceDownDetector(
    context: Context,
    needFaceUpFirst: Boolean = false,
    private val onFaceDown: () -> Unit,
) : SensorEventListener {
    companion object {
        /** 주변이 "완전히 깜깜" 하다고 보는 조도 (럭스, 이하). 바닥에 엎어 두면 센서가 가려져 거의 0. 폰마다 다르면 이 값만 조절. */
        const val DARK_LUX = 2f
    }

    private val sm = context.getSystemService(SensorManager::class.java)
    private val light = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private var lux = Float.NaN // 아직 값을 못 받음 = 어둡지 않은 것으로 봄
    private var since = 0L
    private var fired = needFaceUpFirst

    fun start() {
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
        if (light != null) sm.registerListener(this, light, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sm?.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_LIGHT) {
            lux = e.values[0]
            return // 판단은 가속도 값이 올 때 (계속 들어옴)
        }
        val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
        val down = z < -8.0f && kotlin.math.abs(x) < 3f && kotlin.math.abs(y) < 3f
        val dark = light == null || lux <= DARK_LUX
        val now = SystemClock.elapsedRealtime()
        when {
            down && dark && !fired -> {
                if (since == 0L) since = now
                if (now - since > 800L) {
                    fired = true
                    onFaceDown()
                }
            }
            !down || !dark -> {
                since = 0L
                if (z > 3f) fired = false
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

// ─────────────────────────────── 블루투스 (내 차) ───────────────────────────────

/**
 * 블루투스 기기 연결·끊김 (시스템 방송). 내 차 → 연결 때 음악·앱, 끊김 때 주차 기록.
 * 같은 기기가 잠깐 끊겼다 붙는 경우가 많아 15초 안의 같은 알림은 한 번만.
 */
class BtReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 디버그 빌드 전용 시험: adb 로 "이 주소가 연결/끊김" 을 흉내 (시스템 방송은 adb 로 보낼 수 없어서)
        //   adb shell am broadcast -n <앱>/com.jwsft.couplelook.auto.BtReceiver -a com.jwsft.couplelook.debug.BT_TEST --es address AA:BB:.. --ez connected true
        val testing = com.jwsft.couplelook.BuildConfig.DEBUG && intent.action == DEBUG_ACTION
        // 디버그 전용 소리 시험: --es sound med (약 알림 소리) / alert (시간표 알림 소리) / stop
        if (testing && intent.getStringExtra("sound") != null) {
            when (intent.getStringExtra("sound")) {
                "med" -> com.jwsft.couplelook.chime.MedRemindTone.start(context, "", "약 알림 소리 시험")
                "alert" -> com.jwsft.couplelook.schedule.ScheduleAlarm.fire(
                    context,
                    com.jwsft.couplelook.schedule.AlertItem(
                        "debug", System.currentTimeMillis(),
                        com.jwsft.couplelook.schedule.AlertSetting(enabled = true, notify = false, popup = false, sound = true),
                        "시간표 알림 소리 시험",
                    ),
                )
                else -> { com.jwsft.couplelook.chime.MedRemindTone.stop(); GreetingPlayer.stop() }
            }
            Log.i("FlipStop", "소리 시험 ${intent.getStringExtra("sound")}: 뒤집기 감지=${FlipStopGuard.watching}")
            return
        }
        // 시험: --ei delay 초 → 앱이 그만큼 뒤에 스스로 같은 시험을 보냄 (그 사이 화면을 꺼서 "화면 켜기" 를 시험)
        if (testing && intent.getIntExtra("delay", 0) > 0) {
            val again = Intent(intent).setComponent(ComponentName(context, BtReceiver::class.java)).putExtra("delay", 0)
            val pi = PendingIntent.getBroadcast(context, 61, again, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java)?.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + intent.getIntExtra("delay", 0) * 1000L, pi,
            )
            Log.i("ClockWaker", "시험 예약: ${intent.getIntExtra("delay", 0)}초 뒤")
            return
        }
        val connected = when {
            testing -> intent.getBooleanExtra("connected", true)
            intent.action == BluetoothDevice.ACTION_ACL_CONNECTED -> true
            intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val address = if (testing) {
            intent.getStringExtra("address") ?: return
        } else {
            @Suppress("DEPRECATION")
            val device: BluetoothDevice = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE) ?: return
            device.address ?: return
        }
        // 내 차 ([🚗 차량 ▾]): 연결 → 시계 화면·음악·앱, 끊김 → 주차 기록. 잠깐 끊겼다 붙는 것은 15초 안에 한 번만
        if (CarLink.isCar(context, address)) {
            val p = AutoStore.prefs(context)
            val key = "bt_last_car_$connected"
            val now = System.currentTimeMillis()
            if (now - p.getLong(key, 0L) < 15_000L) return
            p.edit().putLong(key, now).apply()
            CarStore.setConnected(context, connected) // 속도 표시 자동 켜기·끄기
            if (connected) CarLink.onConnected(context) else carDisconnected(context)
        }
    }

    companion object {
        const val DEBUG_ACTION = "com.jwsft.couplelook.debug.BT_TEST"
    }
}

/** 블루투스 권한 (Android 12+ 는 BLUETOOTH_CONNECT). */
fun hasBluetoothPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

// ─────────────────────────────── 자동 실행 (시각) ───────────────────────────────

object AutoRunScheduler {
    private const val ACTION = "com.jwsft.couplelook.action.AUTO_RUN"

    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context, 41, Intent(context, AutoRunReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 다음 칸의 시각 (오늘 그 시각이 지났으면 내일). */
    private fun nextTime(minutes: Int): ZonedDateTime {
        val now = ZonedDateTime.now()
        val t = now.truncatedTo(ChronoUnit.DAYS).plusMinutes(minutes.toLong())
        return if (t.isAfter(now.plusSeconds(1))) t else t.plusDays(1)
    }

    fun update(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context)
        val next = AutoStore.load(context).runs.filter { it.ready }
            .minOfOrNull { nextTime(it.minutes).toInstant().toEpochMilli() }
        if (next == null) {
            am.cancel(pi)
            return
        }
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, next, 60_000L, pi)
    }

    /**
     * 지금 실행할 칸들: 시각이 지금 ~ 3분 전 사이이고 오늘 아직 안 한 것.
     * (칸마다 "오늘 실행함" 을 기록 → 비슷한 시각의 칸이 여러 개여도 한 번씩만)
     */
    internal fun dueNow(context: Context, s: AutoSettings): List<AutoRun> {
        val now = ZonedDateTime.now()
        val nowMin = now.hour * 60 + now.minute
        val today = LocalDate.now().toEpochDay()
        val p = AutoStore.prefs(context)
        return s.runs.withIndex().filter { (i, r) ->
            r.ready && nowMin - r.minutes in 0..3 && p.getLong("run_day_$i", -1L) != today
        }.map { (i, r) ->
            p.edit().putLong("run_day_$i", today).apply()
            r
        }
    }

    /** 칸 하나 실행: 인터넷 주소 → 기본 브라우저, 앱 → 그 앱. */
    fun run(context: Context, r: AutoRun) {
        val intent = if (r.isApp) {
            val cn = ComponentName.unflattenFromString(r.app) ?: return
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
        } else {
            val url = r.url.trim().let { if (it.contains("://")) it else "https://$it" }
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }
        ClockWaker.launch(context, intent, if (r.isApp) r.appLabel else r.url)
    }
}

class AutoRunReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoRunScheduler.dueNow(context, AutoStore.load(context)).forEach { AutoRunScheduler.run(context, it) }
        AutoRunScheduler.update(context)
    }
}
