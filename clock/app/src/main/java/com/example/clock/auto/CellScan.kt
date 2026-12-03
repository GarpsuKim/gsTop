package com.example.clock.auto

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * 기지국 하나 (주차 기록·주차 위치 찾기). 모르는 값은 -1.
 * [type] = "LTE" / "5G" / "3G" / "2G", [plmn] = 통신사 "450-05" (모르면 ""), [area] = TAC/LAC (구역),
 * [cid] = 셀 번호 (ECI/NCI/CID, 주변 기지국은 흔히 모름), [pci] = 물리 번호 (PCI/PSC/BSIC), [channel] = 주파수 채널,
 * [dbm] = 신호 세기 (0 에 가까울수록 셈), [serving] = 지금 연결된 기지국.
 */
data class ParkingCell(
    val type: String,
    val plmn: String,
    val area: Int,
    val cid: Long,
    val pci: Int,
    val channel: Int,
    val dbm: Int,
    val serving: Boolean,
) {
    /**
     * 같은 기지국인지 비교할 열쇠: 셀 번호를 알면 (종류·통신사·셀 번호), 모르면 (종류·채널·물리 번호).
     * (물리 번호는 지역마다 되풀이되지만 같은 채널·같은 번호가 근처에 둘 있는 경우는 드묾)
     */
    val key: String get() = if (cid >= 0) "$type/$plmn/c$cid" else "$type/ch$channel/p$pci"

    /** 보여 줄 글자: "LTE 450-05 · 셀 12345678 · 구역 1234" / 셀 번호를 모르면 "LTE · 채널 1850 · PCI 123". */
    fun describe(): String = buildString {
        append(type)
        if (cid >= 0) {
            if (plmn.isNotBlank()) append(" ").append(plmn)
            append(" · 셀 ").append(cid)
            if (area >= 0) append(" · 구역 ").append(area)
        } else {
            if (channel >= 0) append(" · 채널 ").append(channel)
            if (pci >= 0) append(" · PCI ").append(pci)
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("t", type).put("p", plmn).put("a", area).put("c", cid).put("i", pci).put("ch", channel).put("d", dbm).put("s", serving)

    companion object {
        fun fromJson(o: JSONObject) = ParkingCell(
            o.optString("t"), o.optString("p"), o.optInt("a", -1), o.optLong("c", -1L), o.optInt("i", -1),
            o.optInt("ch", -1), o.optInt("d"), o.optBoolean("s"),
        )

        fun listToJson(list: List<ParkingCell>) = JSONArray(list.map { it.toJson() }).toString()

        fun listFromJson(raw: String?): List<ParkingCell> = runCatching {
            val a = JSONArray(raw ?: "[]")
            List(a.length()) { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}

/** 기지국 정보 읽기 (위치 권한 필요, 앱이 꺼져 있을 때는 "항상 허용"). */
object CellScan {
    private const val TAG = "CellScan"
    /** 새로 측정한 결과를 기다리는 최대 시간. 넘으면 폰이 마지막으로 알던 값. */
    private const val TIMEOUT_MS = 5_000L
    /** 저장할 기지국 수 (연결된 것 먼저, 그다음 신호 센 순). */
    const val MAX = 8

    private fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * 주변 기지국 (연결된 것 먼저, 신호 센 순, 최대 [limit] 개, 0 = 모두). [onResult] 는 메인 스레드에서 한 번:
     * (목록, 새로 측정했는지). 안드로이드 10+ 는 새로 측정을 요청 ([TIMEOUT_MS] 까지), 그 전·실패면 마지막으로 알던 값.
     */
    @Suppress("MissingPermission")
    fun scan(context: Context, limit: Int, onResult: (List<ParkingCell>, Boolean) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val tm = context.applicationContext.getSystemService(TelephonyManager::class.java)
        if (tm == null || !hasPermission(context)) {
            main.post { onResult(emptyList(), false) }
            return
        }
        var finished = false
        fun finish(cells: List<CellInfo>?, fresh: Boolean) {
            if (finished) return
            finished = true
            val raw = cells ?: runCatching { tm.allCellInfo }.getOrNull().orEmpty()
            val list = raw.mapNotNull { parse(it) }
                .sortedWith(compareByDescending<ParkingCell> { it.serving }.thenByDescending { it.dbm })
                .distinctBy { it.key }
                .let { if (limit > 0) it.take(limit) else it }
            Log.i(TAG, "기지국 ${list.size}개 (${if (fresh) "새로 측정" else "최근 값"})")
            onResult(list, fresh && cells != null)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            main.post { finish(null, false) }
            return
        }
        main.postDelayed({ finish(null, false) }, TIMEOUT_MS)
        val executor = Executors.newSingleThreadExecutor()
        runCatching {
            tm.requestCellInfoUpdate(executor, object : TelephonyManager.CellInfoCallback() {
                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                    val copy = cellInfo.toList()
                    main.post { finish(copy, true) }
                    executor.shutdown()
                }
                override fun onError(errorCode: Int, detail: Throwable?) {
                    main.post { finish(null, false) }
                    executor.shutdown()
                }
            })
        }.onFailure {
            executor.shutdown()
            main.post { finish(null, false) }
        }
    }

    /** 모르는 값 (Int.MAX_VALUE 등) → -1. */
    private fun known(v: Int) = if (v == Int.MAX_VALUE || v == CellInfo.UNAVAILABLE || v < 0) -1 else v
    private fun known(v: Long) = if (v == Long.MAX_VALUE || v < 0) -1L else v
    /** 셀 번호·구역: 0 도 모름 (삼성 등은 주변 기지국의 모르는 번호를 0 으로 줌). */
    private fun cellId(v: Int) = known(v).let { if (it == 0) -1 else it }
    private fun cellId(v: Long) = known(v).let { if (it == 0L) -1L else it }

    @Suppress("DEPRECATION")
    private fun plmn(mcc: String?, mnc: String?, mccInt: Int, mncInt: Int): String = when {
        !mcc.isNullOrBlank() && !mnc.isNullOrBlank() -> "$mcc-$mnc"
        known(mccInt) >= 0 && known(mncInt) >= 0 -> "$mccInt-${"%02d".format(mncInt)}"
        else -> ""
    }

    @Suppress("DEPRECATION")
    private fun parse(c: CellInfo): ParkingCell? = runCatching {
        val dbm = when (c) {
            is CellInfoLte -> c.cellSignalStrength.dbm
            is CellInfoWcdma -> c.cellSignalStrength.dbm
            is CellInfoGsm -> c.cellSignalStrength.dbm
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && c is CellInfoNr) c.cellSignalStrength.dbm else return null
        }.let { if (it == Int.MAX_VALUE) -140 else it }
        when {
            c is CellInfoLte -> c.cellIdentity.let { id ->
                val p = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) plmn(id.mccString, id.mncString, -1, -1) else plmn(null, null, id.mcc, id.mnc)
                ParkingCell("LTE", p, cellId(id.tac), cellId(id.ci).toLong(), known(id.pci), known(id.earfcn), dbm, c.isRegistered)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && c is CellInfoNr -> (c.cellIdentity as CellIdentityNr).let { id ->
                ParkingCell("5G", plmn(id.mccString, id.mncString, -1, -1), cellId(id.tac), cellId(id.nci),
                    known(id.pci), known(id.nrarfcn), dbm, c.isRegistered)
            }
            c is CellInfoWcdma -> c.cellIdentity.let { id ->
                val p = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) plmn(id.mccString, id.mncString, -1, -1) else plmn(null, null, id.mcc, id.mnc)
                ParkingCell("3G", p, cellId(id.lac), cellId(id.cid).toLong(), known(id.psc), known(id.uarfcn), dbm, c.isRegistered)
            }
            c is CellInfoGsm -> c.cellIdentity.let { id ->
                val p = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) plmn(id.mccString, id.mncString, -1, -1) else plmn(null, null, id.mcc, id.mnc)
                ParkingCell("2G", p, cellId(id.lac), cellId(id.cid).toLong(), known(id.bsic), known(id.arfcn), dbm, c.isRegistered)
            }
            else -> null
        }
    }.getOrNull()
}
