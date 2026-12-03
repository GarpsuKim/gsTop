package com.example.clock.auto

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
import android.net.wifi.WifiManager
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
    /** 시계 화면에 휴대폰 이동 속도 표시 ("42 km/h", GPS) — 손으로 켠 것 (차와 상관없이 계속). */
    val showSpeed: Boolean = false,
    /** 내 차에 연결돼 있는 동안 속도 표시를 저절로 켬 (끊기면 꺼짐). */
    val speedInCar: Boolean = true,
) {
    val registered get() = bt.isNotBlank()
}

/** 주차할 때 주변에 보인 Wi-Fi 공유기. [level] = 신호 세기 (dBm, 0 에 가까울수록 셈). */
data class ParkingWifi(val ssid: String, val bssid: String, val level: Int)

/**
 * 마지막 주차 기록 (끊긴 때). 위치를 못 얻으면 [lat]·[lon] 은 null. [accuracy] = 오차 반경 (m, 모르면 null).
 * [wifi] = 주변 Wi-Fi 공유기 중 신호가 센 것 최대 [CarLink.PARKING_WIFI_MAX] 개 (센 순).
 * [cells] = 주변 기지국 최대 [CellScan.MAX] 개 (연결된 것 먼저, 신호 센 순) — 지하처럼 Wi-Fi·GPS 가 없는 곳의 단서.
 * [address] = 좌표로 찾은 주소 (인터넷이 필요해서 저장 뒤에 덧붙임, 못 찾으면 null).
 * [memo] = 사용자가 [주차 위치 공유] 창에서 쓴 메모 ("지하 2층 B-12" 등, 새로 주차하면 비워짐).
 */
data class ParkingRecord(
    val time: Long, val lat: Double?, val lon: Double?, val accuracy: Int? = null,
    val wifi: List<ParkingWifi> = emptyList(),
    val cells: List<ParkingCell> = emptyList(),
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
    private const val KEY_PARK_WIFI = "park_wifi"
    private const val KEY_PARK_CELLS = "park_cells"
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
        val wifi = runCatching {
            val a = JSONArray(p.getString(KEY_PARK_WIFI, null) ?: "[]")
            List(a.length()) { i ->
                a.getJSONObject(i).let { ParkingWifi(it.optString("ssid"), it.optString("bssid"), it.optInt("level")) }
            }
        }.getOrDefault(emptyList())
        val cells = ParkingCell.listFromJson(p.getString(KEY_PARK_CELLS, null))
        val addr = p.getString(KEY_PARK_ADDR, null)?.takeIf { it.isNotBlank() }
        val memo = p.getString(KEY_PARK_MEMO, null).orEmpty()
        return ParkingRecord(t, lat, lon, acc, wifi, cells, addr, memo)
    }

    internal fun saveParking(context: Context, r: ParkingRecord) {
        prefs(context).edit()
            .putLong(KEY_PARK_TIME, r.time)
            .putString(KEY_PARK_LAT, r.lat?.toString())
            .putString(KEY_PARK_LON, r.lon?.toString())
            .putInt(KEY_PARK_ACC, r.accuracy ?: -1)
            .putString(KEY_PARK_ADDR, r.address)
            .putString(KEY_PARK_MEMO, r.memo)
            .putString(
                KEY_PARK_WIFI,
                JSONArray(r.wifi.map { JSONObject().put("ssid", it.ssid).put("bssid", it.bssid).put("level", it.level) }).toString(),
            )
            .putString(KEY_PARK_CELLS, ParkingCell.listToJson(r.cells))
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
    /** 주차 기록에 남길 주변 Wi-Fi 공유기 수 (신호 센 순). */
    const val PARKING_WIFI_MAX = 5
    /** Wi-Fi 검색 결과를 기다리는 최대 시간. 못 받으면 폰이 최근에 검색해 둔 결과. */
    private const val WIFI_SCAN_TIMEOUT_MS = 8_000L
    /** 이보다 오래된 검색 결과는 주차 자리 주변이 아닐 수 있어서 쓰지 않음. */
    private const val WIFI_RESULT_MAX_AGE_MS = 2 * 60_000L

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
        // 먼저 시계 화면 + "주차 모드 입니다" 안내 (앱이 앞에 나오면 Wi-Fi 검색 제한도 느슨해짐)
        ClockWaker.bring(app, AutoEvent.CAR_OFF)
        // 위치·주변 Wi-Fi·기지국을 함께 구하고, 모두 끝나면 저장 (콜백은 모두 메인 스레드)
        var location: Location? = null
        var wifi: List<ParkingWifi> = emptyList()
        var cells: List<ParkingCell> = emptyList()
        var waiting = 3
        fun oneDone() {
            if (--waiting > 0) return
            val loc = location
            val r = ParkingRecord(
                time, loc?.latitude, loc?.longitude, loc?.takeIf { it.hasAccuracy() }?.accuracy?.let { Math.round(it) }, wifi, cells,
            )
            Log.i(TAG, "주차 위치: ${loc?.provider} 오차=${r.accuracy}m, 주변 Wi-Fi ${wifi.size}개, 기지국 ${cells.size}개")
            CarStore.saveParking(app, r)
            notifyParking(app, r)
            fillAddress(app, r)
            done()
        }
        currentLocation(app) { location = it; oneDone() }
        scanWifi(app, PARKING_WIFI_MAX) { list, _ -> wifi = list; oneDone() }
        CellScan.scan(app, CellScan.MAX) { list, _ -> cells = list; oneDone() }
    }

    /**
     * 주변 Wi-Fi 공유기 검색 → 신호가 센 것 [limit] 개 (0 = 모두). 새로 검색을 요청하고 [WIFI_SCAN_TIMEOUT_MS] 까지
     * 결과를 기다림 (안드로이드는 백그라운드 검색을 30분에 한 번 정도로 제한 → 요청이 거절되면 폰이 최근에 검색해 둔 결과,
     * [WIFI_RESULT_MAX_AGE_MS] 안의 것만). 위치 권한·위치 켜기가 필요 (Wi-Fi 가 꺼져 있어도 "Wi-Fi 검색" 설정이 켜져 있으면 됨).
     * [onResult] 는 메인 스레드에서 한 번: (공유기 목록, 새로 검색했는지).
     */
    @Suppress("MissingPermission", "DEPRECATION")
    internal fun scanWifi(context: Context, limit: Int, onResult: (List<ParkingWifi>, Boolean) -> Unit) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val wm = context.getSystemService(WifiManager::class.java)
        if (wm == null || !hasLocationPermission(context)) {
            handler.post { onResult(emptyList(), false) }
            return
        }
        var started = false
        var finished = false
        lateinit var receiver: BroadcastReceiver
        fun finish() {
            if (finished) return
            finished = true
            runCatching { context.unregisterReceiver(receiver) }
            val now = SystemClock.elapsedRealtime()
            val list = runCatching { wm.scanResults }.getOrNull().orEmpty()
                .filter { now - it.timestamp / 1000 < WIFI_RESULT_MAX_AGE_MS } // timestamp = 부팅 뒤 마이크로초
                .sortedByDescending { it.level }
                .distinctBy { it.BSSID }
                .let { if (limit > 0) it.take(limit) else it }
                .map { ParkingWifi(it.SSID.orEmpty().removeSurrounding("\""), it.BSSID.orEmpty(), it.level) }
            onResult(list, started)
        }
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = finish()
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        started = runCatching { wm.startScan() }.getOrDefault(false)
        Log.i(TAG, "Wi-Fi 검색 요청: ${if (started) "시작" else "거절 → 최근 결과"}")
        if (started) handler.postDelayed({ finish() }, WIFI_SCAN_TIMEOUT_MS) else handler.post { finish() }
    }

    /**
     * [주차 위치 찾기]: 지금 주변 Wi-Fi·기지국을 검색해서, 주차할 때 저장한 공유기들 (MAC 으로 비교) 과
     * 기지국들 ([ParkingCell.key] 로 비교) 중 몇 개가 보이는지. [onResult] 는 메인 스레드에서 한 번 (둘 다 끝난 뒤).
     */
    fun findParking(context: Context, onResult: (ParkingFindResult) -> Unit) {
        val record = CarStore.parking(context)
        val saved = record?.wifi.orEmpty()
        val savedCells = record?.cells.orEmpty()
        val app = context.applicationContext
        var wifiNow: List<ParkingWifi> = emptyList()
        var wifiFresh = false
        var cellsNow: List<ParkingCell> = emptyList()
        var waiting = 2
        fun oneDone() {
            if (--waiting > 0) return
            val byMac = wifiNow.associateBy { it.bssid.lowercase() }
            val byKey = cellsNow.associateBy { it.key }
            onResult(
                ParkingFindResult(
                    matches = saved.map { ParkingMatch(it, byMac[it.bssid.lowercase()]) },
                    scanned = wifiNow.size,
                    fresh = wifiFresh,
                    permission = hasLocationPermission(app),
                    cellMatches = savedCells.map { ParkingCellMatch(it, byKey[it.key]) },
                    cellsScanned = cellsNow.size,
                    servingSame = savedCells.firstOrNull { it.serving }?.key?.let { k -> cellsNow.firstOrNull { it.serving }?.key == k },
                ),
            )
        }
        scanWifi(app, 0) { now, fresh -> wifiNow = now; wifiFresh = fresh; oneDone() }
        CellScan.scan(app, 0) { now, _ -> cellsNow = now; oneDone() }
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
        WifiLog.lookupAddress(app, r.lat!!, r.lon!!) { addr ->
            if (addr == null) return@lookupAddress
            val now = CarStore.parking(app) ?: return@lookupAddress
            if (now.time == r.time && now.address == null) CarStore.saveParking(app, now.copy(address = addr))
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
            .setSmallIcon(R.drawable.ic_launcher_foreground)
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

/** 주차할 때 저장한 공유기 하나와, 지금 검색에서 보인 같은 공유기 ([now] = 안 보이면 null). */
data class ParkingMatch(val saved: ParkingWifi, val now: ParkingWifi?) {
    val found get() = now != null
}

/** 주차할 때 저장한 기지국 하나와, 지금 보이는 같은 기지국 ([now] = 안 보이면 null). */
data class ParkingCellMatch(val saved: ParkingCell, val now: ParkingCell?) {
    val found get() = now != null
}

/**
 * [주차 위치 찾기] 결과. [scanned] = 지금 보인 공유기 수, [fresh] = 새로 검색했는지 (거절되면 최근 결과).
 * [cellMatches]·[cellsScanned] = 기지국, [servingSame] = 지금 연결된 기지국이 주차 때와 같은지 (모르면 null).
 */
data class ParkingFindResult(
    val matches: List<ParkingMatch>,
    val scanned: Int,
    val fresh: Boolean,
    val permission: Boolean,
    val cellMatches: List<ParkingCellMatch> = emptyList(),
    val cellsScanned: Int = 0,
    val servingSame: Boolean? = null,
) {
    val foundCount get() = matches.count { it.found }
    val cellFoundCount get() = cellMatches.count { it.found }
}

/** 차량 메뉴의 창 열림 상태 (창은 시계 화면이 띄움). */
object CarUi {
    var open by mutableStateOf(false)
    /** [주차 위치 찾기] 창. */
    var find by mutableStateOf(false)
    /** [주차 위치 공유] 창. */
    var share by mutableStateOf(false)
}

/** 끊김 처리를 방송 수신 안에서 마칠 수 있게 ([BroadcastReceiver.goAsync]). */
internal fun BroadcastReceiver.carDisconnected(context: Context) {
    val pending = goAsync()
    CarLink.onDisconnected(context) { runCatching { pending.finish() } }
}
