package com.example.clock.auto

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.clock.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/*
 * 차량 연결 ([🚗 차량 ▾] 메뉴): "내 차" 로 등록한 블루투스 기기(차량 오디오)가
 *  - 연결되면 : 시계 화면 + "🚗 내 차에 연결됨" 안내, (켜 두면) 음악 재생, (골라 두면) 앱 열기 (내비 등)
 *  - 끊기면   : (켜 두면) 주차 시각·위치를 기억하고 알림 ("🅿️ 주차 오후 3:12", 누르면 지도에서 위치)
 * 블루투스 연결·끊김은 자동 기능과 같은 [BtReceiver] 가 받음 (앱이 꺼져 있어도).
 */

/** 차량 연결 설정. */
data class CarSettings(
    /** 내 차 (블루투스 주소, "" = 등록 안 됨). */
    val bt: String = "",
    val btName: String = "",
    /** 연결되면 시계 화면 켜기. */
    val showClock: Boolean = true,
    /** 연결되면 음악 재생 (고른 곡들, 여러 곡이면 차례로). */
    val playMusic: Boolean = false,
    val music: List<String> = emptyList(),
    val musicName: String = "",
    /** 연결되면 열 앱 (ComponentName.flattenToString(), "" = 없음). 보통 내비. */
    val app: String = "",
    val appLabel: String = "",
    /** 끊기면 주차 시각·위치 기억 + 알림. */
    val parking: Boolean = true,
) {
    val registered get() = bt.isNotBlank()
}

/** 마지막 주차 기록 (끊긴 때). 위치를 못 얻으면 [lat]·[lon] 은 null. */
data class ParkingRecord(val time: Long, val lat: Double?, val lon: Double?) {
    val hasLocation get() = lat != null && lon != null
}

/** 차량 연결 설정·주차 기록 저장 (SharedPreferences "car"). */
object CarStore {
    private const val PREFS = "car"
    private const val KEY_JSON = "json"
    private const val KEY_PARK_TIME = "park_time"
    private const val KEY_PARK_LAT = "park_lat"
    private const val KEY_PARK_LON = "park_lon"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 설정·기록이 바뀔 때마다 늘어남 → 화면이 다시 읽음. */
    var version by mutableIntStateOf(0)
        private set

    fun load(context: Context): CarSettings {
        val raw = prefs(context).getString(KEY_JSON, null) ?: return CarSettings()
        return runCatching {
            val o = JSONObject(raw)
            val d = CarSettings()
            CarSettings(
                bt = o.optString("bt", d.bt),
                btName = o.optString("btName", d.btName),
                showClock = o.optBoolean("showClock", d.showClock),
                playMusic = o.optBoolean("playMusic", d.playMusic),
                music = o.optJSONArray("music")?.let { a -> List(a.length()) { a.getString(it) } } ?: d.music,
                musicName = o.optString("musicName", d.musicName),
                app = o.optString("app", d.app),
                appLabel = o.optString("appLabel", d.appLabel),
                parking = o.optBoolean("parking", d.parking),
            )
        }.getOrElse { CarSettings() }
    }

    fun save(context: Context, s: CarSettings) {
        val o = JSONObject()
            .put("bt", s.bt).put("btName", s.btName)
            .put("showClock", s.showClock)
            .put("playMusic", s.playMusic).put("music", JSONArray(s.music)).put("musicName", s.musicName)
            .put("app", s.app).put("appLabel", s.appLabel)
            .put("parking", s.parking)
        prefs(context).edit().putString(KEY_JSON, o.toString()).apply()
        version++
    }

    fun parking(context: Context): ParkingRecord? {
        val p = prefs(context)
        val t = p.getLong(KEY_PARK_TIME, 0L).takeIf { it > 0 } ?: return null
        val lat = p.getString(KEY_PARK_LAT, null)?.toDoubleOrNull()
        val lon = p.getString(KEY_PARK_LON, null)?.toDoubleOrNull()
        return ParkingRecord(t, lat, lon)
    }

    internal fun saveParking(context: Context, r: ParkingRecord) {
        prefs(context).edit()
            .putLong(KEY_PARK_TIME, r.time)
            .putString(KEY_PARK_LAT, r.lat?.toString())
            .putString(KEY_PARK_LON, r.lon?.toString())
            .apply()
        version++
    }
}

/** 차량 연결·끊김 처리 ([BtReceiver] 가 부름). */
object CarLink {
    private const val TAG = "CarLink"
    private const val CHANNEL_ID = "car_parking"
    private const val NOTIFICATION_ID = 9301
    /** 위치를 새로 얻기까지 기다리는 최대 시간. 못 얻으면 마지막으로 알던 위치. */
    private const val LOCATION_TIMEOUT_MS = 10_000L
    /** 마지막으로 알던 위치는 이보다 오래되면 쓰지 않음. */
    private const val LAST_KNOWN_MAX_AGE_MS = 10 * 60_000L

    /** 이 주소가 내 차인지. */
    fun isCar(context: Context, address: String): Boolean =
        CarStore.load(context).bt.let { it.isNotBlank() && it.equals(address, ignoreCase = true) }

    /** 내 차 연결됨 → 시계 화면 (MainActivity 가 [AutoEvent.CAR_ON] 을 받아 음악·앱). */
    fun onConnected(context: Context) {
        val s = CarStore.load(context)
        Log.i(TAG, "내 차 연결됨: 시계=${s.showClock} 음악=${s.playMusic} 앱=${s.appLabel}")
        // 시계 화면을 켜지 않아도 음악·앱이 있으면 시계를 거쳐서 실행 (음악 재생기가 시계 화면에 있음)
        if (s.showClock || (s.playMusic && s.music.isNotEmpty()) || s.app.isNotBlank()) {
            ClockWaker.bring(context, AutoEvent.CAR_ON)
        }
    }

    /** 내 차 끊김 → 주차 기록 (위치는 잠깐 기다려 얻음). [done] 은 끝나면 부름 (방송 수신 마무리). */
    fun onDisconnected(context: Context, done: () -> Unit) {
        val s = CarStore.load(context)
        if (!s.parking) return done()
        val app = context.applicationContext
        val time = System.currentTimeMillis()
        Log.i(TAG, "내 차 끊김 → 주차 기록")
        currentLocation(app) { loc ->
            val r = ParkingRecord(time, loc?.latitude, loc?.longitude)
            CarStore.saveParking(app, r)
            notifyParking(app, r)
            done()
        }
    }

    private fun hasLocationPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 지금 위치 (권한·위치 꺼짐이면 null). 새로 얻기를 [LOCATION_TIMEOUT_MS] 까지 기다리고, 안 되면 최근 위치. */
    @Suppress("MissingPermission")
    private fun currentLocation(context: Context, onResult: (Location?) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null || !hasLocationPermission(context)) return onResult(null)
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        fun lastKnown(): Location? = providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < LAST_KNOWN_MAX_AGE_MS }
            .maxByOrNull { it.time }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return onResult(lastKnown())
        val provider = providers.firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return onResult(lastKnown())
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val cancel = CancellationSignal()
        var finished = false
        fun finish(loc: Location?) {
            if (finished) return
            finished = true
            onResult(loc ?: lastKnown())
        }
        handler.postDelayed({ cancel.cancel(); finish(null) }, LOCATION_TIMEOUT_MS)
        runCatching {
            lm.getCurrentLocation(provider, cancel, Executors.newSingleThreadExecutor()) { loc -> handler.post { finish(loc) } }
        }.onFailure { handler.post { finish(null) } }
    }

    /** "오후 3:12" 처럼. */
    fun timeText(time: Long): String =
        DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

    /** 주차 위치를 지도 앱으로 여는 화면 요청 (위치가 없으면 null). */
    fun mapIntent(r: ParkingRecord): Intent? {
        if (!r.hasLocation) return null
        val q = "${r.lat},${r.lon}"
        return Intent(Intent.ACTION_VIEW, Uri.parse("geo:$q?q=$q(${Uri.encode("주차 위치")})"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun notifyParking(context: Context, r: ParkingRecord) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.car_parking_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = mapIntent(r)?.let {
            PendingIntent.getActivity(context, 71, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.car_parking_title, timeText(r.time)))
            .setContentText(
                context.getString(if (r.hasLocation) R.string.car_parking_text else R.string.car_parking_no_location),
            )
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        try {
            nm.notify(NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
        }
    }
}

/** 차량 메뉴의 창 열림 상태 (창은 시계 화면이 띄움). */
object CarUi {
    var open by mutableStateOf(false)
}

/** 끊김 처리를 방송 수신 안에서 마칠 수 있게 ([BroadcastReceiver.goAsync]). */
internal fun BroadcastReceiver.carDisconnected(context: Context) {
    val pending = goAsync()
    CarLink.onDisconnected(context) { runCatching { pending.finish() } }
}
