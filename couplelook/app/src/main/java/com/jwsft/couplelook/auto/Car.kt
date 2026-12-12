package com.jwsft.couplelook.auto

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jwsft.couplelook.R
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
    /** 시계 화면에 휴대폰 이동 속도 표시 ("42 km/h", GPS) — 손으로 켠 것 (차와 상관없이 계속). */
    val showSpeed: Boolean = false,
    /** 내 차에 연결돼 있는 동안 속도 표시를 저절로 켬 (끊기면 꺼짐). */
    val speedInCar: Boolean = true,
) {
    val registered get() = bt.isNotBlank()
}

/**
 * 마지막 주차 기록 (끊긴 때). 위치를 못 얻으면 [lat]·[lon] 은 null. [accuracy] = 오차 반경 (m, 모르면 null).
 * [address] = 좌표로 찾은 주소 (인터넷이 필요해서 저장 뒤에 덧붙임, 못 찾으면 null).
 * [memo] = 사용자가 [주차 위치 공유] 창에서 쓴 메모 ("지하 2층 B-12" 등, 새로 주차하면 비워짐).
 */
data class ParkingRecord(
    val time: Long, val lat: Double?, val lon: Double?, val accuracy: Int? = null,
    val address: String? = null,
    val memo: String = "",
) {
    val hasLocation get() = lat != null && lon != null
}

/** 차량 연결 설정·주차 기록 저장 (SharedPreferences "car"). */
object CarStore {
    private const val PREFS = "car"
    private const val KEY_JSON = "json"
    private const val KEY_PARK_TIME = "park_time"
    private const val KEY_PARK_LAT = "park_lat"
    private const val KEY_PARK_LON = "park_lon"
    private const val KEY_PARK_ACC = "park_acc"
    private const val KEY_PARK_ADDR = "park_addr"
    private const val KEY_PARK_MEMO = "park_memo"
    /** 지금 내 차에 연결돼 있는지 (블루투스 연결·끊김 때 바뀜, 부팅하면 false). 백업 안 함 ("state_"). */
    private const val KEY_CONNECTED = "state_connected"
    /** 이번 운행에서 [속도 표시] 를 손으로 끔 → 다음 연결 때까지 저절로 켜지 않음. */
    private const val KEY_SPEED_HIDDEN = "state_speed_hidden"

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
                showSpeed = o.optBoolean("showSpeed", d.showSpeed),
                speedInCar = o.optBoolean("speedInCar", d.speedInCar),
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
            .put("showSpeed", s.showSpeed)
            .put("speedInCar", s.speedInCar)
        prefs(context).edit().putString(KEY_JSON, o.toString()).apply()
        version++
    }

    /** 지금 내 차에 연결돼 있는지. */
    fun connected(context: Context): Boolean = prefs(context).getBoolean(KEY_CONNECTED, false)

    /** 연결·끊김 기록. 새로 연결되면 "이번 운행에서 속도 표시 끔" 도 풂. */
    fun setConnected(context: Context, connected: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONNECTED, connected)
            .apply { if (connected) putBoolean(KEY_SPEED_HIDDEN, false) }
            .apply()
        version++
    }

    /** 속도 표시가 지금 켜져 있는지: 손으로 켰거나, (차 연결 자동 켜기 + 연결 중 + 이번 운행에서 끄지 않음). */
    fun speedVisible(context: Context, s: CarSettings = load(context)): Boolean =
        s.showSpeed || (s.speedInCar && connected(context) && !prefs(context).getBoolean(KEY_SPEED_HIDDEN, false))

    /** [속도 표시] 메뉴를 누름: 켜져 있으면 끔 (차 연결로 켜진 것이면 이번 운행 동안만), 꺼져 있으면 손으로 켬. */
    fun toggleSpeed(context: Context): Boolean {
        val s = load(context)
        return if (speedVisible(context, s)) {
            prefs(context).edit().putBoolean(KEY_SPEED_HIDDEN, true).apply()
            save(context, s.copy(showSpeed = false))
            false
        } else {
            save(context, s.copy(showSpeed = true))
            true
        }
    }

    fun parking(context: Context): ParkingRecord? {
        val p = prefs(context)
        val t = p.getLong(KEY_PARK_TIME, 0L).takeIf { it > 0 } ?: return null
        val lat = p.getString(KEY_PARK_LAT, null)?.toDoubleOrNull()
        val lon = p.getString(KEY_PARK_LON, null)?.toDoubleOrNull()
        val acc = p.getInt(KEY_PARK_ACC, -1).takeIf { it >= 0 }
        val addr = p.getString(KEY_PARK_ADDR, null)?.takeIf { it.isNotBlank() }
        val memo = p.getString(KEY_PARK_MEMO, null).orEmpty()
        return ParkingRecord(t, lat, lon, acc, addr, memo)
    }

    internal fun saveParking(context: Context, r: ParkingRecord) {
        prefs(context).edit()
            .putLong(KEY_PARK_TIME, r.time)
            .putString(KEY_PARK_LAT, r.lat?.toString())
            .putString(KEY_PARK_LON, r.lon?.toString())
            .putInt(KEY_PARK_ACC, r.accuracy ?: -1)
            .putString(KEY_PARK_ADDR, r.address)
            .putString(KEY_PARK_MEMO, r.memo)
            .remove("park_wifi").remove("park_cells") // 예전 버전의 주변 Wi-Fi·기지국 기록 지움
            .apply()
        version++
    }

    /** 마지막 주차 기록의 메모만 바꿈 (기록이 없으면 무시). */
    fun setParkingMemo(context: Context, memo: String) {
        if (prefs(context).getLong(KEY_PARK_TIME, 0L) <= 0L) return
        prefs(context).edit().putString(KEY_PARK_MEMO, memo).apply()
        version++
    }
}

/** 차량 연결·끊김 처리 ([BtReceiver] 가 부름). */
object CarLink {
    private const val TAG = "CarLink"
    private const val CHANNEL_ID = "car_parking"
    private const val NOTIFICATION_ID = 9301
    /** 위치를 새로 얻기까지 기다리는 최대 시간. 그동안 받은 것 중 가장 정확한 위치를 씀. */
    private const val LOCATION_TIMEOUT_MS = 10_000L
    /** 마지막으로 알던 위치는 이보다 오래되면 쓰지 않음 (운전 중이었다면 그사이 멀리 움직였을 수 있으므로). */
    private const val LAST_KNOWN_MAX_AGE_MS = 2 * 60_000L
    /** 이만큼 정확한(오차 m) 위치를 받으면 더 기다리지 않음. */
    private const val GOOD_ACCURACY_M = 15f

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

    /** 내 차 끊김 → 시계 화면 + "주차 모드 입니다" 안내, 주차 기록 (위치는 잠깐 기다려 얻음). [done] 은 끝나면 부름 (방송 수신 마무리). */
    fun onDisconnected(context: Context, done: () -> Unit) {
        val s = CarStore.load(context)
        if (!s.parking) return done()
        val app = context.applicationContext
        val time = System.currentTimeMillis()
        Log.i(TAG, "내 차 끊김 → 주차 기록")
        // 먼저 시계 화면 + "주차 모드 입니다" 안내
        ClockWaker.bring(app, AutoEvent.CAR_OFF)
        // 위치를 구한 뒤 저장 (콜백은 메인 스레드)
        currentLocation(app) { loc ->
            val r = ParkingRecord(
                time, loc?.latitude, loc?.longitude, loc?.takeIf { it.hasAccuracy() }?.accuracy?.let { Math.round(it) },
            )
            Log.i(TAG, "주차 위치: ${loc?.provider} 오차=${r.accuracy}m")
            CarStore.saveParking(app, r)
            notifyParking(app, r)
            fillAddress(app, r)
            done()
        }
    }

    private fun hasLocationPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * 지금 위치 (권한·위치 꺼짐이면 null). GPS 와 네트워크(Wi-Fi·기지국) 에 함께 요청하고,
     * [LOCATION_TIMEOUT_MS] 안에 받은 것 중 **가장 정확한** 위치 (오차 반경이 가장 작은 것).
     * [GOOD_ACCURACY_M] 이하를 받거나 모두 답하면 일찍 끝냄. 아무것도 못 받으면 [LAST_KNOWN_MAX_AGE_MS] 안의 최근 위치.
     */
    @Suppress("MissingPermission")
    internal fun currentLocation(context: Context, onResult: (Location?) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null || !hasLocationPermission(context)) return onResult(null)
        fun acc(l: Location) = if (l.hasAccuracy()) l.accuracy else Float.MAX_VALUE
        fun best(list: List<Location>) = list.minByOrNull { acc(it) }
        fun lastKnown(): Location? = best(
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .filter { System.currentTimeMillis() - it.time < LAST_KNOWN_MAX_AGE_MS },
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return onResult(lastKnown())
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return onResult(lastKnown())

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val cancel = CancellationSignal()
        val executor = Executors.newSingleThreadExecutor()
        val got = mutableListOf<Location>()   // 메인 스레드에서만 만짐
        var answered = 0
        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            cancel.cancel()
            executor.shutdown()
            onResult(best(got) ?: lastKnown())
        }
        fun receive(loc: Location?) {
            if (finished) return
            answered++
            if (loc != null) got += loc
            if (answered >= providers.size || (loc != null && acc(loc) <= GOOD_ACCURACY_M)) finish()
        }
        handler.postDelayed({ finish() }, LOCATION_TIMEOUT_MS)
        providers.forEach { provider ->
            runCatching {
                lm.getCurrentLocation(provider, cancel, executor) { loc -> handler.post { receive(loc) } }
            }.onFailure { handler.post { receive(null) } }
        }
    }

    /** 주차 기록 표시: "오전 10:55 (±12m)" (오차를 모르면 시각만). */
    /**
     * 주차 기록에 주소가 없고 좌표가 있으면 주소를 찾아 덧붙여 저장 (그 사이 새 주차 기록이 생겼으면 버림).
     * 주차할 때 자동으로 부르고, 예전 기록은 차량 창·주차 위치 공유 창을 열 때 부름.
     */
    fun fillAddress(context: Context, r: ParkingRecord) {
        if (r.address != null || !r.hasLocation) return
        val app = context.applicationContext
        lookupAddress(app, r.lat!!, r.lon!!) { addr ->
            if (addr == null) return@lookupAddress
            val now = CarStore.parking(app) ?: return@lookupAddress
            if (now.time == r.time && now.address == null) CarStore.saveParking(app, now.copy(address = addr))
        }
    }

    /**
     * 좌표 → 주소 (안드로이드 Geocoder, 한국어, 인터넷 필요). [onResult] 는 메인 스레드에서 한 번 (못 찾으면 null).
     * "대한민국 " 은 뺌. 안드로이드 13+ 는 비동기 API, 그 전은 백그라운드 스레드.
     */
    fun lookupAddress(context: Context, lat: Double, lon: Double, onResult: (String?) -> Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        fun done(list: List<android.location.Address>?) {
            val line = list?.firstOrNull()?.let { a ->
                a.getAddressLine(0) ?: listOfNotNull(a.adminArea, a.locality, a.subLocality, a.thoroughfare, a.featureName).joinToString(" ")
            }?.removePrefix("대한민국")?.trim()?.takeIf { it.isNotBlank() }
            main.post { onResult(line) }
        }
        if (!android.location.Geocoder.isPresent()) return done(null)
        val geocoder = android.location.Geocoder(context.applicationContext, java.util.Locale.KOREA)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                geocoder.getFromLocation(lat, lon, 1, object : android.location.Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<android.location.Address>) = done(addresses)
                    override fun onError(errorMessage: String?) = done(null)
                })
            }.onFailure { done(null) }
        } else {
            Thread {
                @Suppress("DEPRECATION")
                done(runCatching { geocoder.getFromLocation(lat, lon, 1) }.getOrNull())
            }.start()
        }
    }

    /** "12월 3일 (목) 오전 10:55". */
    fun dateTimeText(time: Long): String =
        DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm", Locale.KOREAN).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

    /** "37.63074, 126.83091 (±12m)" (위치가 없으면 null). */
    fun coordText(r: ParkingRecord): String? = if (!r.hasLocation) null else
        "%.5f, %.5f".format(Locale.US, r.lat, r.lon) + (r.accuracy?.let { " (±${it}m)" } ?: "")

    /** 구글 지도 웹 링크 (받는 사람이 눌러서 열 수 있게). */
    fun mapLink(r: ParkingRecord): String? = if (!r.hasLocation) null else
        "https://maps.google.com/?q=${r.lat},${r.lon}"

    /** [주차 위치 공유] 의 공유 글. */
    fun shareText(context: Context, r: ParkingRecord): String = buildString {
        appendLine(context.getString(R.string.car_share_text_title))
        r.memo.takeIf { it.isNotBlank() }?.let { appendLine(context.getString(R.string.car_share_text_memo, it.trim())) }
        appendLine(context.getString(R.string.car_share_text_time, dateTimeText(r.time)))
        r.address?.let { appendLine(context.getString(R.string.car_share_text_addr, it)) }
        coordText(r)?.let { appendLine(context.getString(R.string.car_share_text_gps, it)) }
        mapLink(r)?.let { append(context.getString(R.string.car_share_text_map, it)) }
    }.trim()

    /** 문자·카카오톡 등 다른 앱으로 글 보내기 (앱 고르는 창). */
    fun shareIntent(context: Context, r: ParkingRecord): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(context, r)),
        context.getString(R.string.car_share_title),
    )

    fun recordText(r: ParkingRecord): String =
        timeText(r.time) + (r.accuracy?.takeIf { r.hasLocation }?.let { " (±${it}m)" } ?: "")

    /** "오후 3:12" 처럼. */
    fun timeText(time: Long): String =
        DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

    /** 주차 위치를 지도 앱으로 여는 화면 요청 (위치가 없으면 null). */
    fun mapIntent(r: ParkingRecord): Intent? {
        if (!r.hasLocation) return null
        val q = "${r.lat},${r.lon}"
        val label = "주차 위치" + (r.accuracy?.let { " ±${it}m" } ?: "")
        return Intent(Intent.ACTION_VIEW, Uri.parse("geo:$q?q=$q(${Uri.encode(label)})"))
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
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.car_parking_title, recordText(r)))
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
    /** [주차 위치 공유] 창. */
    var share by mutableStateOf(false)
}

/** 끊김 처리를 방송 수신 안에서 마칠 수 있게 ([BroadcastReceiver.goAsync]). */
internal fun BroadcastReceiver.carDisconnected(context: Context) {
    val pending = goAsync()
    CarLink.onDisconnected(context) { runCatching { pending.finish() } }
}
