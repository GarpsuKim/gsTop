package com.example.clock.auto

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/*
 * Wi-Fi 기록 ([📶 Wi-Fi ▾]): 연결된 Wi-Fi 공유기가 바뀔 때마다 접속 시작·종료 시각을 기록하고,
 * 공유기마다 사용자가 소재지 이름 ("XX음식점", "공공 Wi-Fi" …) 을 붙임.
 *
 * 시각을 아는 방법
 *  - 접속 시작: 시스템의 "Wi-Fi 연결됨" 알림 ([WifiReceiver], 앱이 꺼져 있어도) → 정확.
 *  - 접속 종료: 앱이 살아 있는 동안은 연결 끊김 콜백 → 정확. 기록을 켜 두면 대기 서비스(상시 알림, [ChargeWatchService])가
 *    앱을 살려 두므로 보통 늘 정확. 그래도 시스템이 앱을 정리했으면 안드로이드가 끊김을 알려 주지 않으므로,
 *    다음에 알게 된 때 (다른 Wi-Fi 연결·앱 열기·1시간마다 지킴이) "마지막으로 연결을 확인한 시각" 으로 닫고 **추정** 표시.
 *  공유기 MAC 을 알려면 위치 권한 + 위치 켜기가 필요 (없으면 기록하지 않음).
 */

/** 접속 한 번. [end] = 0 이면 아직 연결 중. [startApprox]·[endApprox] = 추정 시각 (정확한 순간을 못 봄). */
data class WifiSession(
    val bssid: String,
    val ssid: String,
    val start: Long,
    val end: Long = 0L,
    val startApprox: Boolean = false,
    val endApprox: Boolean = false,
) {
    val ongoing get() = end == 0L
}

/**
 * 공유기 소재지의 GPS 좌표 ([📶 Wi-Fi ▾] 이름 넣기 창의 [현재 위치]). [accuracy] = 오차 반경 m, [time] = 잰 시각,
 * [address] = 좌표로 찾은 주소 ("경기도 고양시 …", 못 찾으면 null).
 */
data class WifiPlace(val lat: Double, val lon: Double, val accuracy: Int?, val time: Long, val address: String? = null)

/** 소재지 유형 (이름 넣기 창에서 고름). 목록에서는 이름 앞에 [emoji]. */
enum class PlaceType(@androidx.annotation.StringRes val label: Int, val emoji: String) {
    Home(com.example.clock.R.string.place_home, "🏠"),
    Work(com.example.clock.R.string.place_work, "💼"),
    School(com.example.clock.R.string.place_school, "🏫"),
    Restaurant(com.example.clock.R.string.place_restaurant, "🍴"),
    Hospital(com.example.clock.R.string.place_hospital, "🏥"),
    Other(com.example.clock.R.string.place_other, "📌"),
}

object WifiLog {
    private const val TAG = "WifiLog"
    private const val PREFS = "wifi_log"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_NAMES = "names"
    /** 공유기(MAC)별 소재지 좌표 (이름처럼 백업에 포함). */
    private const val KEY_PLACES = "places"
    /** 공유기(MAC)별 소재지 유형 ([PlaceType] 이름, 백업에 포함). */
    private const val KEY_TYPES = "types"
    /** 기록·상태 (백업 안 함: "log", "state_"). */
    private const val KEY_LOG = "log"
    private const val KEY_LAST_SEEN = "state_last_seen"
    /** 기록은 최근 60일 · 최대 500번까지. */
    private const val KEEP_DAYS = 60L
    private const val KEEP_MAX = 500

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 기록·이름이 바뀔 때마다 늘어남 → 화면이 다시 읽음. */
    var version by mutableIntStateOf(0)
        private set

    // ─────────── 설정 · 이름 ───────────

    /** Wi-Fi 기록 켜짐 (기본 켜짐). */
    fun enabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, on).apply()
        if (!on) closeOpen(context, System.currentTimeMillis(), approx = false)
        version++
        WifiMonitor.register(context)
        ChargeWatch.update(context) // 대기 서비스 켜기·끄기 (끊긴 순간을 알려면 앱이 살아 있어야 함)
    }

    private fun names(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(KEY_NAMES, null) ?: "{}") }.getOrDefault(JSONObject())

    /** 공유기(MAC)에 붙인 소재지 이름 ("" = 없음). */
    fun nameOf(context: Context, bssid: String): String = names(context).optString(bssid.lowercase(), "")

    /** 소재지 이름 저장 (빈 글자면 지움). */
    fun setName(context: Context, bssid: String, name: String) {
        val o = names(context)
        if (name.isBlank()) o.remove(bssid.lowercase()) else o.put(bssid.lowercase(), name.trim())
        prefs(context).edit().putString(KEY_NAMES, o.toString()).apply()
        version++
    }

    private fun types(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(KEY_TYPES, null) ?: "{}") }.getOrDefault(JSONObject())

    /** 공유기(MAC)에 붙인 소재지 유형 (없으면 null). */
    fun typeOf(context: Context, bssid: String): PlaceType? =
        types(context).optString(bssid.lowercase()).let { n -> PlaceType.entries.firstOrNull { it.name == n } }

    /** 소재지 유형 저장 (null = 지움). */
    fun setType(context: Context, bssid: String, type: PlaceType?) {
        val o = types(context)
        if (type == null) o.remove(bssid.lowercase()) else o.put(bssid.lowercase(), type.name)
        prefs(context).edit().putString(KEY_TYPES, o.toString()).apply()
        version++
    }

    /**
     * 목록에 보일 이름: 유형이 있으면 "🍴 XX음식점" (이름이 없으면 "🍴 음식점"), 유형이 없으면 이름 그대로 ("" = 둘 다 없음).
     */
    fun labelOf(context: Context, bssid: String): String {
        val name = nameOf(context, bssid)
        val type = typeOf(context, bssid) ?: return name
        return "${type.emoji} ${name.ifBlank { context.getString(type.label) }}"
    }

    private fun places(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(KEY_PLACES, null) ?: "{}") }.getOrDefault(JSONObject())

    /** 공유기(MAC)에 저장한 소재지 좌표 (없으면 null). */
    fun placeOf(context: Context, bssid: String): WifiPlace? = places(context).optJSONObject(bssid.lowercase())?.let {
        WifiPlace(
            it.optDouble("lat"), it.optDouble("lon"), it.optInt("acc", -1).takeIf { a -> a >= 0 }, it.optLong("t"),
            it.optString("addr").takeIf { a -> a.isNotBlank() },
        )
    }?.takeIf { !it.lat.isNaN() && !it.lon.isNaN() }

    /** 소재지 좌표 저장·갱신 (null = 지움). */
    fun setPlace(context: Context, bssid: String, place: WifiPlace?) {
        val o = places(context)
        if (place == null) o.remove(bssid.lowercase())
        else o.put(
            bssid.lowercase(),
            JSONObject().put("lat", place.lat).put("lon", place.lon).put("acc", place.accuracy ?: -1).put("t", place.time)
                .put("addr", place.address ?: ""),
        )
        prefs(context).edit().putString(KEY_PLACES, o.toString()).apply()
        version++
    }

    /**
     * 좌표 → 주소 (안드로이드 Geocoder, 한국어, 인터넷 필요). [onResult] 는 메인 스레드에서 한 번 (못 찾으면 null).
     * "대한민국 " 은 뺌. 안드로이드 13+ 는 비동기 API, 그 전은 백그라운드 스레드.
     */
    fun lookupAddress(context: Context, lat: Double, lon: Double, onResult: (String?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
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

    /**
     * [지도 연결]: 구글 지도 앱에서 그 좌표 (핀 이름 = 소재지 이름). 구글 지도 앱이 없으면 다른 지도 앱, 그것도 없으면 웹 구글 지도.
     */
    fun openMap(context: Context, place: WifiPlace, label: String) {
        val q = "${place.lat},${place.lon}"
        val pin = label.ifBlank { "Wi-Fi" }.replace("(", " ").replace(")", " ")
        val geo = android.net.Uri.parse("geo:$q?q=$q(${android.net.Uri.encode(pin)})")
        val tries = listOf(
            android.content.Intent(android.content.Intent.ACTION_VIEW, geo).setPackage("com.google.android.apps.maps"),
            android.content.Intent(android.content.Intent.ACTION_VIEW, geo),
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=$q"),
            ),
        )
        for (i in tries) {
            if (runCatching { context.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    // ─────────── 기록 ───────────

    /** 기록 전체 (오래된 것 → 새것). */
    fun sessions(context: Context): List<WifiSession> = runCatching {
        val a = JSONArray(prefs(context).getString(KEY_LOG, null) ?: "[]")
        List(a.length()) { i ->
            a.getJSONObject(i).let {
                WifiSession(
                    it.optString("b"), it.optString("s"), it.optLong("t0"), it.optLong("t1"),
                    it.optBoolean("a0"), it.optBoolean("a1"),
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun save(context: Context, list: List<WifiSession>) {
        val since = System.currentTimeMillis() - KEEP_DAYS * 24 * 3600_000L
        val kept = list.filter { it.ongoing || it.end >= since }.takeLast(KEEP_MAX)
        val a = JSONArray(
            kept.map {
                JSONObject().put("b", it.bssid).put("s", it.ssid).put("t0", it.start).put("t1", it.end)
                    .put("a0", it.startApprox).put("a1", it.endApprox)
            },
        )
        prefs(context).edit().putString(KEY_LOG, a.toString()).apply()
        version++
    }

    /** 기록 모두 지우기 (이름은 그대로). 지금 연결 중이면 지금부터 새로 시작. */
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_LOG).apply()
        version++
        check(context, exact = false)
    }

    private fun closeOpen(context: Context, end: Long, approx: Boolean) {
        val list = sessions(context).toMutableList()
        val i = list.indexOfLast { it.ongoing }
        if (i < 0) return
        val s = list[i]
        list[i] = s.copy(end = end.coerceAtLeast(s.start), endApprox = approx)
        save(context, list)
    }

    private fun hasLocation(context: Context): Boolean {
        val perm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val on = runCatching { context.getSystemService(LocationManager::class.java)?.isLocationEnabled }.getOrNull() ?: false
        return perm && on
    }

    /** 공유기 MAC 을 알 수 있는지 (위치 권한 + 위치 켜기). 없으면 기록하지 않음. */
    fun canRecord(context: Context) = hasLocation(context)

    /** 지금 Wi-Fi 에 연결돼 있는지 (MAC 을 몰라도). */
    private fun wifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    /**
     * 지금 연결 상태를 보고 기록을 맞춤. [exact] = 연결·끊김 바로 그 순간에 불림 (시각이 정확).
     * 아니면 (앱 열기·지킴이) 끊긴 것을 늦게 안 것이므로 종료 시각 = 마지막으로 연결을 확인한 시각 (추정).
     */
    @Synchronized
    fun check(context: Context, exact: Boolean) {
        val ctx = context.applicationContext
        if (!enabled(ctx) || !hasLocation(ctx)) return
        val now = System.currentTimeMillis()
        val connected = wifiConnected(ctx)
        val bssid = if (connected) WifiMonitor.currentBssid(ctx) else null
        if (connected && bssid == null) return // 연결은 됐는데 MAC 을 아직 모름 → 다음에
        val ssid = if (bssid != null) WifiMonitor.currentSsid(ctx).orEmpty() else ""
        val p = prefs(ctx)
        val lastSeen = p.getLong(KEY_LAST_SEEN, 0L)
        val list = sessions(ctx).toMutableList()
        val i = list.indexOfLast { it.ongoing }
        val open = list.getOrNull(i)

        if (open != null && bssid != null && open.bssid.equals(bssid, ignoreCase = true)) {
            p.edit().putLong(KEY_LAST_SEEN, now).apply() // 같은 공유기 그대로
            return
        }
        var changed = false
        if (open != null) {
            // 끊김 (또는 다른 공유기로 바뀜)
            val end = if (exact) now else lastSeen.takeIf { it >= open.start } ?: now
            list[i] = open.copy(end = end, endApprox = !exact)
            Log.i(TAG, "종료: ${open.ssid} (${if (exact) "정확" else "추정"})")
            changed = true
        }
        if (bssid != null) {
            list += WifiSession(bssid, ssid, now, startApprox = !exact)
            Log.i(TAG, "시작: $ssid $bssid (${if (exact) "정확" else "추정"})")
            changed = true
        }
        p.edit().putLong(KEY_LAST_SEEN, now).apply()
        if (changed) save(ctx, list)
    }

    // ─────────── 앱이 살아 있는 동안: 연결·끊김 바로 그 순간 ───────────

    private var liveCallback: ConnectivityManager.NetworkCallback? = null

    /** 이 앱 프로세스가 살아 있는 동안 Wi-Fi 연결·끊김을 바로 받음 (한 번만 등록). */
    fun watchLive(context: Context) {
        if (liveCallback != null) return
        val ctx = context.applicationContext
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        val main = Handler(Looper.getMainLooper())
        val registeredAt = System.currentTimeMillis()
        val cb = object : ConnectivityManager.NetworkCallback() {
            // 연결 직후에는 MAC 을 아직 모를 수 있어서 잠깐 뒤에 봄.
            // 등록하자마자 오는 것은 "이미 연결돼 있던 것" 이라 그 시각이 접속 시작이 아님 → 추정으로
            override fun onAvailable(network: Network) {
                val fresh = System.currentTimeMillis() - registeredAt > 3_000L
                main.postDelayed({ check(ctx, exact = fresh) }, 1500L)
            }
            override fun onLost(network: Network) { main.post { check(ctx, exact = true) } }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        if (runCatching { cm.registerNetworkCallback(request, cb) }.isSuccess) liveCallback = cb
    }
}

/** [📶 Wi-Fi ▾] 의 창 열림 상태. [nameFor] = 이름 넣기 창을 띄울 공유기 (MAC 과 이름). */
object WifiLogUi {
    var open by mutableStateOf(false)
    var nameFor by mutableStateOf<Pair<String, String>?>(null)
    /** 주변 Wi-Fi · 기지국 보기 창. */
    var nearby by mutableStateOf(false)
}
