package com.example.clock.auto

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Build
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.clock.R
import com.example.clock.Telegram
import com.example.clock.UserStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 블루투스 기기 · 도난 방지 ([모드] → 사용자 등록).
 *
 *  - 사용자의 블루투스 기기를 10개까지 등록 (종류: 스마트워치 · 이어폰 · 스피커 · PC).
 *  - 기기마다 [연결 때 동작]: 앱 실행 · 음악 연주 · 동영상 play.
 *  - 기기마다 [도난 방지 적용] 과 [도난 기준 시간] (10초 ~ 60분).
 *  - 도난 판정: 도난 방지를 켠 기기가 **모두** 각자의 기준 시간 이상 연결되지 않음.
 *    (하나라도 연결되어 있으면 도난이 아님. 기기마다 "끊긴 시각 + 기준 시간" 중 가장 늦은 때에 알람으로 다시 확인)
 *  - 도난이면 [도난 후속 처리]: 경보음 · 텔레그램 · 카카오톡 (나에게 보내기) 로 현재 위치(구글 좌표) 와
 *    가까운 Wi-Fi 5개를 보냄. 이메일은 추후 지원.
 *  - 한 번 도난으로 판정하면, 기기가 다시 연결될 때까지는 또 보내지 않음.
 */
object BtGuard {
    private const val TAG = "BtGuard"
    private const val PREFS = "bt_guard"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_FIRED = "theft_fired"
    private const val KEY_PENDING_ACTION = "pending_action"
    const val MAX_DEVICES = 10
    private const val ACTION_CHECK = "com.example.clock.action.BT_GUARD_CHECK"

    /** 도난 기준 시간 (초): 10초, 30초, 1분, 2분, 3분, 5분, 10분, 15분, 20분, 30분, 60분. */
    val THRESHOLDS = listOf(10, 30, 60, 120, 180, 300, 600, 900, 1200, 1800, 3600)

    /** 설정 창이 다시 읽도록 (바뀔 때마다 1씩). */
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ─────────────── 저장 ───────────────

    fun load(context: Context): GuardSettings {
        val o = runCatching { JSONObject(prefs(context).getString(KEY_SETTINGS, null) ?: return GuardSettings()) }
            .getOrNull() ?: return GuardSettings()
        val arr = o.optJSONArray("devices")
        return GuardSettings(
            devices = (0 until (arr?.length() ?: 0)).mapNotNull { arr!!.optJSONObject(it)?.let(::device) },
            alarm = o.optBoolean("alarm", true),
            email = o.optBoolean("email", false),
            telegram = o.optBoolean("telegram", true),
            kakao = o.optBoolean("kakao", true),
        )
    }

    fun save(context: Context, s: GuardSettings) {
        val old = load(context)
        prefs(context).edit().putString(
            KEY_SETTINGS,
            JSONObject()
                .put("devices", JSONArray(s.devices.take(MAX_DEVICES).map(::deviceJson)))
                .put("alarm", s.alarm).put("email", s.email).put("telegram", s.telegram).put("kakao", s.kakao)
                .toString(),
        ).apply()
        // 새로 등록했거나 도난 방지를 새로 켠 기기: 지금 연결 상태부터 기록 (안 붙어 있으면 지금부터 시간을 셈)
        val oldGuarded = old.devices.filter { it.guard }.map { it.address }.toSet()
        s.devices.filter { it.guard && it.address !in oldGuarded }.forEach { d ->
            val now = isConnectedNow(context, d.address)
            setState(context, d.address, now ?: false, System.currentTimeMillis())
        }
        version++
        reschedule(context)
    }

    private fun deviceJson(d: GuardDevice) = JSONObject()
        .put("address", d.address).put("name", d.name).put("kind", d.kind.name)
        .put("guard", d.guard).put("threshold", d.thresholdSec).put("action", d.action.name)
        .put("app", d.app).put("appLabel", d.appLabel)
        .put("media", JSONArray(d.media)).put("mediaName", d.mediaName)

    private fun device(o: JSONObject): GuardDevice? {
        val address = o.optString("address").takeIf { it.isNotBlank() } ?: return null
        val media = o.optJSONArray("media")
        return GuardDevice(
            address = address,
            name = o.optString("name").ifBlank { address },
            kind = runCatching { BtKind.valueOf(o.optString("kind")) }.getOrDefault(BtKind.Watch),
            guard = o.optBoolean("guard", false),
            thresholdSec = o.optInt("threshold", 300).takeIf { it in THRESHOLDS } ?: 300,
            action = runCatching { ConnectAction.valueOf(o.optString("action")) }.getOrDefault(ConnectAction.None),
            app = o.optString("app"), appLabel = o.optString("appLabel"),
            media = (0 until (media?.length() ?: 0)).map { media!!.getString(it) },
            mediaName = o.optString("mediaName"),
        )
    }

    // ─────────────── 연결 상태 ───────────────

    private fun keyConn(a: String) = "conn_" + a.uppercase()
    private fun keySince(a: String) = "since_" + a.uppercase()

    private fun setState(context: Context, address: String, connected: Boolean, time: Long) {
        val e = prefs(context).edit().putBoolean(keyConn(address), connected)
        if (connected) e.remove(keySince(address)) else e.putLong(keySince(address), time)
        e.apply()
    }

    fun isConnected(context: Context, address: String) = prefs(context).getBoolean(keyConn(address), false)

    /** 끊긴 시각 (연결되어 있으면 null). */
    fun disconnectedSince(context: Context, address: String): Long? =
        if (isConnected(context, address)) null else prefs(context).getLong(keySince(address), System.currentTimeMillis())

    /** 지금 정말 연결되어 있는지 (시스템에 물어봄, 모르면 null). */
    @SuppressLint("MissingPermission")
    private fun isConnectedNow(context: Context, address: String): Boolean? {
        if (!hasBluetoothPermission(context)) return null
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        if (!adapter.isEnabled) return false
        val dev = runCatching { adapter.getRemoteDevice(address.uppercase()) }.getOrNull() ?: return null
        return runCatching { dev.javaClass.getMethod("isConnected").invoke(dev) as Boolean }.getOrNull()
    }

    /** 블루투스 연결·끊김 ([BtReceiver]): 상태 기록 + 연결 때 동작 + 도난 확인 시각 다시 맞춤. */
    fun onAcl(context: Context, address: String, connected: Boolean) {
        val s = load(context)
        val d = s.devices.firstOrNull { it.address.equals(address, ignoreCase = true) } ?: return
        val was = isConnected(context, d.address)
        setState(context, d.address, connected, System.currentTimeMillis())
        Log.i(TAG, "${d.name} ${if (connected) "연결" else "끊김"}")
        if (connected) {
            prefs(context).edit().putBoolean(KEY_FIRED, false).apply() // 다시 붙음 → 다음 도난 판정 가능
            if (!was) runConnectAction(context, d)
        }
        version++
        reschedule(context)
    }

    /** 부팅·지킴이·앱 시작 때: 저장된 상태를 실제 연결 상태에 맞추고 알람을 다시 맞춤. */
    fun refresh(context: Context, boot: Boolean = false) {
        val s = load(context)
        val now = System.currentTimeMillis()
        s.devices.filter { it.guard }.forEach { d ->
            val real = isConnectedNow(context, d.address) ?: if (boot) false else return@forEach
            if (real != isConnected(context, d.address)) setState(context, d.address, real, now)
        }
        reschedule(context)
    }

    // ─────────────── 연결 때 동작 ───────────────

    private fun runConnectAction(context: Context, d: GuardDevice) {
        when (d.action) {
            ConnectAction.None -> Unit
            ConnectAction.App -> {
                val cn = ComponentName.unflattenFromString(d.app) ?: return
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                ClockWaker.launch(context, i, d.appLabel.ifBlank { d.name })
            }
            // 음악·동영상은 시계 화면의 재생기로 → 시계를 띄우고 MainActivity 가 [takePendingAction] 으로 꺼냄
            ConnectAction.Music, ConnectAction.Video -> {
                if (d.media.isEmpty()) return
                prefs(context).edit().putString(KEY_PENDING_ACTION, d.address).apply()
                ClockWaker.bring(context, AutoEvent.BT_ACTION)
            }
        }
    }

    /** 시계 화면이 처리할 "연결 때 음악·동영상" 기기 (꺼내면 지움). */
    fun takePendingAction(context: Context): GuardDevice? {
        val a = prefs(context).getString(KEY_PENDING_ACTION, null) ?: return null
        prefs(context).edit().remove(KEY_PENDING_ACTION).apply()
        return load(context).devices.firstOrNull { it.address.equals(a, ignoreCase = true) }
    }

    // ─────────────── 도난 판정 ───────────────

    /** 도난으로 볼 시각 (도난 방지 기기가 없거나 하나라도 연결되어 있으면 null). */
    fun theftAt(context: Context, s: GuardSettings = load(context)): Long? {
        val guarded = s.devices.filter { it.guard }
        if (guarded.isEmpty()) return null
        return guarded.maxOf { d -> (disconnectedSince(context, d.address) ?: return null) + d.thresholdSec * 1000L }
    }

    private fun pendingIntent(context: Context) = PendingIntent.getBroadcast(
        context, 71, Intent(context, BtGuardReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context)
        val at = theftAt(context)
        if (at == null || prefs(context).getBoolean(KEY_FIRED, false)) {
            am.cancel(pi)
            return
        }
        val time = maxOf(at, System.currentTimeMillis() + 1_000L)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        Log.i(TAG, "도난 확인 예약: ${(time - System.currentTimeMillis()) / 1000}초 뒤")
    }

    /** 알람: 지금 도난 상태면 후속 처리 (한 번만). [done] = 끝났음 (방송 수신 마무리). */
    fun check(context: Context, done: () -> Unit) {
        val at = theftAt(context)
        if (at == null || prefs(context).getBoolean(KEY_FIRED, false)) return done()
        if (System.currentTimeMillis() + 500L < at) {
            reschedule(context)
            return done()
        }
        prefs(context).edit().putBoolean(KEY_FIRED, true).apply()
        respond(context, test = false, done = done)
    }

    // ─────────────── 후속 처리 ───────────────

    /**
     * 도난 후속 처리: 경보음 + 시계 화면, 위치·Wi-Fi 를 구해 텔레그램·카카오톡으로.
     * [test] = 사용자 등록 창의 [도난 시험] (경보음 5초, 메시지에 "[시험]").
     * [onResult] = 보낸 결과 문구 (메인 스레드).
     */
    fun respond(context: Context, test: Boolean, done: () -> Unit = {}, onResult: (String) -> Unit = {}) {
        val app = context.applicationContext
        val s = load(app)
        Log.w(TAG, if (test) "도난 시험" else "도난 의심 → 후속 처리")
        if (s.alarm) AlarmTone.start(app, if (test) 5 else 180)
        if (!test) ClockWaker.bring(app, AutoEvent.THEFT)
        if (!s.telegram && !s.kakao) {
            onResult(app.getString(R.string.guard_send_none))
            return done()
        }
        var location: Location? = null
        var wifi: List<ParkingWifi> = emptyList()
        var waiting = 2
        fun oneDone() {
            if (--waiting > 0) return
            val text = message(app, location, wifi, test)
            Thread {
                val results = mutableListOf<String>()
                if (s.telegram) results += "텔레그램: " + runCatching { Telegram.sendText(app, text); "보냄" }
                    .getOrElse { it.message ?: it.toString() }
                if (s.kakao) results += "카카오톡: " + runCatching { Kakao.sendMemo(app, text); "보냄" }
                    .getOrElse { it.message ?: it.toString() }
                Log.i(TAG, results.joinToString(" / "))
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    onResult(results.joinToString("\n"))
                    done()
                }
            }.start()
        }
        CarLink.currentLocation(app) { location = it; oneDone() }
        CarLink.scanWifi(app, CarLink.PARKING_WIFI_MAX) { list, _ -> wifi = list; oneDone() }
    }

    private fun mapLink(l: Location?): String? =
        l?.let { "https://maps.google.com/?q=%.6f,%.6f".format(java.util.Locale.US, it.latitude, it.longitude) }

    private fun message(context: Context, l: Location?, wifi: List<ParkingWifi>, test: Boolean): String = buildString {
        val name = UserStore.load(context).name
        append(if (test) "[시험] " else "")
        append("🚨 영원한 시계: 도난 의심\n")
        if (name.isNotBlank()) append("사용자: $name\n")
        append("시각: ").append(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(Instant.now().atZone(ZoneId.systemDefault())),
        ).append('\n')
        if (l != null) {
            append("위치: %.6f, %.6f".format(java.util.Locale.US, l.latitude, l.longitude))
            if (l.hasAccuracy()) append(" (±${Math.round(l.accuracy)}m)")
            append('\n').append(mapLink(l)).append('\n')
        } else {
            append("위치: 알 수 없음 (위치 권한·위치 꺼짐)\n")
        }
        if (wifi.isEmpty()) append("주변 Wi-Fi: 없음\n")
        else {
            append("주변 Wi-Fi ${wifi.size}개:\n")
            wifi.forEachIndexed { i, w -> append("${i + 1}. ${w.ssid.ifBlank { "(이름 없음)" }} ${w.bssid} ${w.level}dBm\n") }
        }
    }.trimEnd()
}

enum class BtKind(@StringRes val label: Int) {
    Watch(R.string.guard_kind_watch), Earphone(R.string.guard_kind_earphone),
    Speaker(R.string.guard_kind_speaker), PC(R.string.guard_kind_pc),
}

enum class ConnectAction(@StringRes val label: Int) {
    None(R.string.guard_action_none), App(R.string.guard_action_app),
    Music(R.string.guard_action_music), Video(R.string.guard_action_video),
}

data class GuardDevice(
    val address: String,
    val name: String,
    val kind: BtKind = BtKind.Watch,
    val guard: Boolean = true,
    val thresholdSec: Int = 300,
    val action: ConnectAction = ConnectAction.None,
    val app: String = "",
    val appLabel: String = "",
    val media: List<String> = emptyList(),
    val mediaName: String = "",
)

data class GuardSettings(
    val devices: List<GuardDevice> = emptyList(),
    /** 도난 후속 처리. */
    val alarm: Boolean = true,
    val email: Boolean = false,
    val telegram: Boolean = true,
    val kakao: Boolean = true,
)

/** 도난 확인 알람 (우리 앱만 보냄). */
class BtGuardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        var finished = false
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        fun finish() {
            if (finished) return
            finished = true
            runCatching { pending.finish() }
        }
        handler.postDelayed({ finish() }, 9_000L) // 위치·전송이 길어져도 방송은 9초 안에 마무리 (작업은 계속)
        BtGuard.check(context) { finish() }
    }
}
