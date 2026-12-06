package com.example.clock.schedule

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.ListenableWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/*
 * 일정표 공통 (네이버 · 구글 · 카카오 일정표):
 *  - [CalSource] : 받은 일정 저장, 조회 (달 / 10일), 알림, 자동 동기화 설정. 받아 오는 방법만 일정표마다 다름
 *                  ([NaverCal] = CalDAV + ID·비밀번호, [GoogleCal]·[KakaoCal]·[OutlookCal] = iCal 주소)
 *  - [Ics]       : iCalendar(.ics) 해석과 날짜 펼치기
 *
 * 처리하는 것: 여러 날 일정 (DTEND/DURATION, 조회 전에 시작했어도 겹치면), 취소된 일정 (STATUS:CANCELLED) 제외,
 * 한 회차만 고친 일정 (RECURRENCE-ID), UTC EXDATE·UNTIL (한국 날짜로), COUNT, BYMONTH 여러 값,
 * 이스케이프 (\\ \; \, \n \N), VALARM 무시, 일정 하나·파일 하나가 이상해도 그것만 건너뜀.
 * 알려진 제한: 반복은 DAILY / WEEKLY / MONTHLY / YEARLY 만, 시간대 없는 시각·TZID 시각은 한국 시간으로 봄.
 * (PC 도구 C:\tools\Calendar\NaverCal.java 와 같은 규칙)
 */

/** 저장해 둔 일정 하나 (원문 그대로, 날짜 펼치기는 조회할 때). */
data class CalEvent(
    val dtStart: String,          // 20261126 / 20261102T180000 / 20261102T090000Z
    val rrule: String = "",
    val exdates: Set<String> = emptySet(), // yyyyMMdd (한국 날짜)
    val summary: String = "",
    val location: String = "",
    /** 끝 (DTEND 원문, DURATION 이면 계산한 값, 없으면 ""). 종일 일정의 끝 날짜는 포함하지 않음 (iCalendar 규칙). */
    val dtEnd: String = "",
) {
    val allDay get() = dtStart.length == 8
}

/**
 * 펼친 일정 하나 (그 날짜에 실제로 있는 것). [start] = 한국 시간 (종일·이어지는 날은 그날 00:00).
 * 여러 날 일정은 날마다 하나씩: [first]~[last] = 그 일정의 기간, [continued] = 시작일이 아닌 날.
 */
data class CalItem(
    val date: LocalDate, val start: LocalDateTime, val allDay: Boolean, val summary: String, val location: String,
    val first: LocalDate = date, val last: LocalDate = date,
) {
    val continued get() = date != first
    val multiDay get() = last != first
    val time get() = when {
        continued -> "이어짐"
        allDay -> "종일"
        else -> "%02d:%02d".format(start.hour, start.minute)
    }
    /** 여러 날 일정의 기간 "11/26~11/28" (하루짜리는 ""). */
    val span get() = if (!multiDay) "" else "${first.monthValue}/${first.dayOfMonth}~${last.monthValue}/${last.dayOfMonth}"

    /** 2026-12-26(토)  종일  제목  (12/26~12/28)  @장소 */
    fun line() = "%s(%s)  %s  %s".format(date, DAY_NAMES[date.dayOfWeek.value % 7], time, summary) +
        (if (span.isEmpty()) "" else "  ($span)") +
        if (location.isBlank()) "" else "  @$location"
}

/** 앱에 있는 일정표들 (알림·자동 동기화가 모두 돌아봄). */
object CalSources {
    val all: List<CalSource> get() = listOf(PhoneCal, NaverCal, GoogleCal, KakaoCal, OutlookCal)
    fun byId(id: String?): CalSource? = all.firstOrNull { it.id == id }
}

/**
 * 일정표 하나 (네이버 / 구글). 받아 오는 방법([fetchSaved])과 문구만 다르고 나머지는 같음.
 * @param id          "naver" / "google" (자동 동기화 작업이 어느 일정표인지 찾을 때)
 * @param prefsName   SharedPreferences 이름 (받은 일정·로그인 정보·알림 설정·자동 동기화 간격)
 * @param label       "네이버 일정" (알림·공유 글자 앞머리)
 * @param menuTitle   "네이버 일정표" (메뉴 이름, 알림에서 "시계 → 네이버 일정표 → …")
 * @param alertPrefix 알림 키 앞머리 (일정표끼리 겹치지 않게)
 */
abstract class CalSource(
    val id: String,
    private val prefsName: String,
    val label: String,
    val menuTitle: String,
    private val alertPrefix: String,
) {
    /** 로그인 정보 이름 ("ID·비밀번호" / "주소"). */
    abstract val loginWhat: String
    /** 로그인 정보가 틀렸을 때 짧은 문구 ("ID 또는 비밀번호가 맞지 않음"). */
    abstract val authFailShort: String
    /** 로그인 정보가 틀렸을 때 [다운로드 동기화] 창에 보일 문구. */
    abstract val authFailText: String

    /** 자동 동기화 주기 작업 이름 · 작업 클래스 · 알림 번호 (바뀜 / 실패). */
    abstract val workName: String
    /** 받을 때 인터넷이 필요한지 (폰 캘린더는 폰 안에서 읽으므로 필요 없음). */
    open val needsNetwork: Boolean get() = true
    open val workerClass: Class<out ListenableWorker> get() = CalSyncWorker::class.java
    abstract val changedNoticeId: Int
    abstract val failedNoticeId: Int

    /** 로그인 정보가 저장돼 있음 (자동 동기화를 할 수 있음). */
    abstract fun hasSavedLogin(context: Context): Boolean

    /** 저장된 로그인 정보로 모든 일정을 받음 (이 스레드에서 끝까지, 실패하면 예외). */
    protected abstract fun fetchSaved(context: Context, onProgress: (String) -> Unit): List<CalEvent>

    /** 이 예외가 로그인 정보가 틀려서인지 (다시 해도 안 됨). */
    abstract fun isAuthFailure(e: Throwable): Boolean

    protected fun prefs(context: Context) = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    /** 바뀔 때마다 늘어남 → 화면이 다시 읽음. */
    var version by mutableIntStateOf(0)
        private set

    protected fun changed() { version++ }

    /** 동기화 진행 상황 (null = 쉬는 중). */
    var progress by mutableStateOf<String?>(null)
        private set

    /** 마지막 동기화 결과 안내 (성공 / 실패 이유). */
    var lastMessage by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ── 알림 설정 ──

    fun alert(context: Context): AlertSetting {
        val o = prefs(context).getString("alert", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return AlertSetting(minutesBefore = 30)
        return AlertSetting(
            enabled = o.optBoolean("enabled"), minutesBefore = o.optInt("min", 30),
            notify = o.optBoolean("notify", true), popup = o.optBoolean("popup", true), sound = o.optBoolean("sound", true),
            soundUri = o.optString("uri"), soundName = o.optString("uriName"),
        )
    }

    fun saveAlert(context: Context, a: AlertSetting) {
        val o = JSONObject().put("enabled", a.enabled).put("min", a.minutesBefore)
            .put("notify", a.notify).put("popup", a.popup).put("sound", a.sound).put("uri", a.soundUri).put("uriName", a.soundName)
        prefs(context).edit().putString("alert", o.toString()).apply()
        version++
        ScheduleAlarm.update(context)
    }

    // ── 저장한 일정 ──

    fun events(context: Context): List<CalEvent> {
        val raw = prefs(context).getString("events", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val ex = o.optJSONArray("ex")
                CalEvent(
                    dtStart = o.getString("ds"), rrule = o.optString("rr"),
                    exdates = if (ex == null) emptySet() else (0 until ex.length()).map { ex.getString(it) }.toSet(),
                    summary = o.optString("sum"), location = o.optString("loc"), dtEnd = o.optString("de"),
                )
            }
        }.getOrElse { emptyList() }
    }

    /** 마지막 동기화 시각 (밀리초, 0 = 아직 안 함). */
    fun lastSync(context: Context): Long = prefs(context).getLong("syncedAt", 0L)

    private fun saveEvents(context: Context, list: List<CalEvent>) {
        val a = JSONArray(list.map {
            JSONObject().put("ds", it.dtStart).put("rr", it.rrule).put("ex", JSONArray(it.exdates.toList()))
                .put("sum", it.summary).put("loc", it.location).put("de", it.dtEnd)
        })
        prefs(context).edit().putString("events", a.toString()).putLong("syncedAt", System.currentTimeMillis())
            .putInt("fmt", EVENTS_FORMAT).apply()
        version++
        ScheduleAlarm.update(context)
    }

    // ── 조회 ──

    /** 한 달 (오늘 기준 [offset] 달: -1 지난 달, 0 이번 달, 1 다음 달) 일정. */
    fun month(context: Context, offset: Long): Pair<LocalDate, List<CalItem>> {
        val first = LocalDate.now(Ics.KST).withDayOfMonth(1).plusMonths(offset)
        return first to Ics.items(events(context), first, first.withDayOfMonth(first.lengthOfMonth()))
    }

    /** [from]~[to] (둘 다 포함) 일정 (지난 10일 / 향후 10일 조회). */
    fun range(context: Context, from: LocalDate, to: LocalDate): List<CalItem> = Ics.items(events(context), from, to)

    /** 공유용 글자 (달 조회). */
    fun monthText(first: LocalDate, list: List<CalItem>): String = listText("$label ${first.year}년 ${first.monthValue}월", list)

    /** 공유용 글자: 머리줄 "[title] (N건)" + 빈 줄 + 일정들 (일정 사이에 빈 줄). */
    fun listText(title: String, list: List<CalItem>): String = buildString {
        append("$title (${list.size}건)\n\n")
        if (list.isEmpty()) append("(일정 없음)\n")
        // 일정 사이에 빈 줄 하나 (문자·카톡에서 눈에 잘 띄게)
        list.forEach { append(it.line()).append("\n\n") }
    }.trimEnd()

    /** 시간표 알림과 함께 맞출 알림들 ([ScheduleAlarm] 이 씀). */
    internal fun alertItems(context: Context, from: LocalDate, days: Int): List<AlertItem> {
        val a = alert(context)
        if (!a.enabled || !(a.notify || a.popup || a.sound)) return emptyList()
        // 종일 일정은 그날 9시에, 시각 일정은 [minutesBefore] 분 전 (다음 날 이른 일정을 위해 하루 더 봄).
        // 여러 날 일정은 시작하는 날에만 알림
        return Ics.items(events(context), from, from.plusDays(days.toLong())).filter { !it.continued }.map { n ->
            val at = if (n.allDay) n.date.atTime(ALL_DAY_ALERT_HOUR, 0) else n.start.minusMinutes(a.minutesBefore.toLong())
            val head = if (n.allDay) "오늘 일정" else "일정 ${a.minutesBefore}분 전"
            val body = (if (n.allDay) "" else "${n.time} ") + n.summary + if (n.location.isBlank()) "" else " @${n.location}"
            AlertItem("$alertPrefix:${n.date.toEpochDay()}:${n.time}:${n.summary.hashCode()}", at.atZone(Ics.KST).toInstant().toEpochMilli(), a, "$head · $body")
        }
    }

    // ── 동기화 ──

    /**
     * [다운로드 동기화] 창의 [동기화] (화면을 닫아도 끝까지). 끝나면 [lastMessage].
     * [fetch] 로 받고, 성공하면 [onSuccess] (입력한 로그인 정보 저장) 뒤 일정 저장.
     */
    protected fun runSync(context: Context, fetch: ((String) -> Unit) -> List<CalEvent>, onSuccess: (Context) -> Unit) {
        if (progress != null) return
        // [Wi-Fi 연결일 때만 동기화] 를 켰는데 지금 Wi-Fi 가 아니면 받지 않음 (모바일 데이터 아낌)
        if (wifiOnly(context) && !onWifi(context)) {
            lastMessage = "동기화 실패: Wi-Fi 에 연결되어 있지 않습니다 ([Wi-Fi 연결일 때만 동기화] 켜짐)"
            return
        }
        val app = context.applicationContext
        progress = "접속 중…"
        lastMessage = null
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { fetch { p -> scope.launch { progress = p } } } }
            result.onSuccess { list ->
                // 동기화가 끝나면 바로 자동 저장: 로그인 정보 · 받은 일정 모두
                onSuccess(app)
                saveEvents(app, list)
                lastMessage = "동기화 완료: 일정 ${list.size}건 ($loginWhat·일정 저장됨)"
            }.onFailure { e ->
                Log.w(id, "동기화 실패", e)
                lastMessage = "동기화 실패: " + explain(e)
            }
            progress = null
        }
    }

    /** 실패 이유를 사람이 읽을 문구로. */
    fun explain(e: Throwable): String = when {
        isAuthFailure(e) -> authFailText
        e is java.net.UnknownHostException -> "인터넷에 연결되어 있지 않습니다"
        e is java.net.SocketTimeoutException -> "서버가 응답하지 않습니다 (잠시 뒤 다시 하세요)"
        else -> e.message ?: e.javaClass.simpleName
    }

    // ── Wi-Fi 연결일 때만 동기화 ([동기화] 버튼과 자동 동기화 모두. 기본 꺼짐) ──

    fun wifiOnly(context: Context): Boolean = prefs(context).getBoolean("wifiOnly", false)

    fun setWifiOnly(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("wifiOnly", on).apply()
        version++
        CalAutoSync.update(context, this) // 자동 동기화 조건(인터넷 / Wi-Fi) 다시 맞춤
    }

    // ── 자동 동기화 (WorkManager 주기 작업, 인터넷 연결 때만, 실패하면 재시도) ──

    /** 자동 동기화 간격 (분, 0 = 끔. 시스템 주기 작업이라 최소 15분). 예전 "시간" 값도 읽음. */
    fun autoMinutes(context: Context): Int {
        val p = prefs(context)
        return if (p.contains("autoMin")) p.getInt("autoMin", 0) else p.getInt("autoHours", 0) * 60
    }

    fun setAutoMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt("autoMin", minutes).remove("autoHours").apply()
        version++
        CalAutoSync.update(context, this)
    }

    /** 마지막 자동 동기화 결과 ("11월 30일 09:00 자동 동기화 완료: 일정 721건" 등, 없으면 null). */
    fun lastAutoMessage(context: Context): String? = prefs(context).getString("autoMsg", null)

    internal fun setLastAutoMessage(context: Context, msg: String) {
        val at = LocalDateTime.now().format(AUTO_MSG_TIME)
        prefs(context).edit().putString("autoMsg", "$at $msg").apply()
        version++
    }

    /** 자동 동기화 한 번의 결과. [added]·[removed] 는 지난번 저장한 일정과 비교 (내용이 바뀐 일정은 삭제 1 + 추가 1). */
    internal data class SyncResult(val total: Int, val added: Int, val removed: Int, val firstSync: Boolean) {
        val changed get() = added + removed
    }

    /** 저장된 로그인 정보로 지금 받아서 저장 (자동 동기화 작업용, 이 스레드에서 끝까지). */
    internal fun syncBlocking(context: Context): SyncResult {
        check(hasSavedLogin(context)) { "저장된 $loginWhat 없음" }
        val firstSync = lastSync(context) == 0L || prefs(context).getInt("fmt", 1) < EVENTS_FORMAT
        val old = events(context)
        val list = fetchSaved(context) {}
        saveEvents(context, list)
        val (added, removed) = Ics.diff(old, list)
        return SyncResult(list.size, added, removed, firstSync)
    }

    private companion object {
        /**
         * 저장 형식 판: 2 = 끝 시각(de)·바뀐 반복 회차·UTC EXDATE 반영.
         * 판이 바뀐 뒤 첫 자동 동기화는 내용이 같아도 모두 달라 보이므로 "바뀜" 알림을 내지 않음.
         */
        const val EVENTS_FORMAT = 2

        /** 종일 일정 알림 시각 (그날 오전 9시). */
        const val ALL_DAY_ALERT_HOUR = 9

        val AUTO_MSG_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 HH:mm", java.util.Locale.KOREAN)
    }
}

/** 지금 Wi-Fi 로 인터넷에 연결돼 있는지. */
internal fun onWifi(context: Context): Boolean {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
}

/** iCalendar(.ics) 해석과 날짜 펼치기 (네이버·구글 공용). */
object Ics {
    val KST: ZoneId = ZoneId.of("Asia/Seoul")

    /**
     * .ics 하나 → 일정들.
     *  - 취소된 일정 (STATUS:CANCELLED) 은 뺌
     *  - 반복 일정에서 한 회차만 고친 것 (RECURRENCE-ID) 은 따로 한 건으로 두고, 원래 반복에서는 그 날을 뺌
     *  - VALARM (미리 알림) 안의 속성은 무시
     */
    fun parse(raw: String): List<CalEvent> {
        val ics = raw.replace(Regex("\r?\n[ \t]"), "") // 줄 접기 해제
        val blocks = ics.split("BEGIN:VEVENT").filter { "END:VEVENT" in it }
            .map { it.substringBefore("END:VEVENT").replace(Regex("BEGIN:VALARM.*?END:VALARM", RegexOption.DOT_MATCHES_ALL), "") }
        // 고친 회차·취소된 회차의 원래 날짜 → 같은 UID 반복 일정에서 뺌
        val movedDays = mutableMapOf<String, MutableSet<String>>()
        for (b in blocks) {
            val rid = prop(b, "RECURRENCE-ID")
            if (rid.isEmpty()) continue
            val day = toDT(rid)?.toLocalDate()?.format(DateTimeFormatter.BASIC_ISO_DATE) ?: continue
            movedDays.getOrPut(prop(b, "UID")) { mutableSetOf() } += day
        }
        val out = mutableListOf<CalEvent>()
        for (b in blocks) {
            runCatching {
                if (prop(b, "STATUS").equals("CANCELLED", ignoreCase = true)) return@runCatching
                val ds = prop(b, "DTSTART")
                val st = toDT(ds) ?: return@runCatching
                val isOverride = prop(b, "RECURRENCE-ID").isNotEmpty()
                val rr = if (isOverride) "" else prop(b, "RRULE")
                val ex = exdates(b) + (if (rr.isEmpty()) emptySet() else movedDays[prop(b, "UID")].orEmpty())
                val de = prop(b, "DTEND").ifEmpty { durationEnd(prop(b, "DURATION"), st, ds.length == 8) }
                out += CalEvent(ds, rr, ex, prop(b, "SUMMARY"), prop(b, "LOCATION"), de)
            }
        }
        return out
    }

    /**
     * [from]~[to] (둘 다 포함) 에 실제로 있는 일정들 (날짜·시각 순, 같은 시각은 받은 순서).
     * 여러 날 일정은 기간이 조회 기간과 겹치면 (조회 전에 시작했어도) 겹치는 날마다 하나씩.
     * 일정 하나가 이상해도 그 일정만 건너뜀.
     */
    fun items(events: List<CalEvent>, from: LocalDate, to: LocalDate): List<CalItem> {
        val out = mutableListOf<CalItem>()
        for (e in events) {
            runCatching {
                val st = toDT(e.dtStart) ?: return@runCatching
                val sd = st.toLocalDate()
                val span = spanDays(e, st)
                // 이 일정(회차)이 시작하는 날들: 조회 시작보다 [span] 일 앞에서 시작한 것도 조회 기간에 걸침
                val starts = if (e.rrule.isBlank()) {
                    listOf(sd).filter { !it.plusDays(span).isBefore(from) && !it.isAfter(to) }
                } else {
                    val countEnd = countEnd(e.rrule, sd)
                    generateSequence(maxOf(sd, from.minusDays(span))) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
                        .filter {
                            (countEnd == null || !it.isAfter(countEnd)) && occurs(e.rrule, sd, it) &&
                                it.format(DateTimeFormatter.BASIC_ISO_DATE) !in e.exdates
                        }
                        .toList()
                }
                for (o in starts) {
                    val last = o.plusDays(span)
                    for (k in 0..span) {
                        val d = o.plusDays(k)
                        if (d.isBefore(from) || d.isAfter(to)) continue
                        val at = if (k == 0L) d.atTime(st.toLocalTime()) else d.atStartOfDay()
                        out += CalItem(d, at, e.allDay, e.summary, e.location, o, last)
                    }
                }
            }.onFailure { Log.w("Ics", "일정 건너뜀: ${e.summary} ${e.dtStart} ${e.rrule}", it) }
        }
        // 그날 안에서: 이어지는 일정·종일 일정 먼저, 그다음 시각 순 (sortedWith 는 안정 정렬 → 같으면 받은 순서)
        return out.sortedWith(compareBy({ it.date }, { !(it.allDay || it.continued) }, { it.start }))
    }

    /** (추가된 수, 삭제된 수). 같은 일정이 여러 개 있어도 개수대로 비교. */
    internal fun diff(old: List<CalEvent>, new: List<CalEvent>): Pair<Int, Int> {
        val left = old.groupingBy { it }.eachCount().toMutableMap()
        var added = 0
        for (e in new) {
            val c = left[e] ?: 0
            if (c > 0) left[e] = c - 1 else added++
        }
        return added to left.values.sum()
    }

    /** iCalendar 날짜/시각 → 한국 시간 (종일은 00:00). 형식이 다르면 null. */
    fun toDT(v: String): LocalDateTime? = runCatching {
        val f = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        when {
            v.endsWith("Z") -> LocalDateTime.parse(v.dropLast(1), f).atZone(ZoneOffset.UTC).withZoneSameInstant(KST).toLocalDateTime()
            v.contains("T") -> LocalDateTime.parse(v.substring(0, 15), f)
            else -> LocalDate.parse(v.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay()
        }
    }.getOrNull()

    /** 이 일정이 시작일 뒤로 며칠 더 이어지는지 (하루짜리 = 0). 너무 긴 것은 1년으로 자름. */
    private fun spanDays(e: CalEvent, st: LocalDateTime): Long {
        val end = toDT(e.dtEnd) ?: return 0
        // 종일: 끝 날짜는 포함 안 함 (11/26~11/27 = 하루) / 시각: 끝이 다음 날 00:00 이면 그날은 안 침
        val lastDay = if (e.allDay || end.toLocalTime() == LocalTime.MIDNIGHT) end.toLocalDate().minusDays(1) else end.toLocalDate()
        return ChronoUnit.DAYS.between(st.toLocalDate(), lastDay).coerceIn(0, 366)
    }

    /** DURATION (P1D, PT1H30M, P1W …) → 끝 ("yyyyMMdd" 또는 "yyyyMMdd'T'HHmmss", 한국 시간). 없거나 못 읽으면 "". */
    private fun durationEnd(dur: String, st: LocalDateTime, allDay: Boolean): String {
        val m = Regex("^P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$").find(dur.trim()) ?: return ""
        val n = m.groupValues.drop(1).map { it.toLongOrNull() ?: 0L }
        val end = st.plusWeeks(n[0]).plusDays(n[1]).plusHours(n[2]).plusMinutes(n[3]).plusSeconds(n[4])
        if (end == st) return ""
        return if (allDay) end.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
        else end.format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
    }

    /** 속성 값 (이름 바로 뒤가 ; 또는 : 인 줄). 이스케이프 풂: 역슬래시+[역슬래시 ; ,] → 그 글자, \n \N → 빈칸. */
    private fun prop(ev: String, name: String): String {
        val v = Regex("(?m)^$name(?:;[^:\r\n]*)?:(.*)$").find(ev)?.groupValues?.get(1)?.trim() ?: return ""
        return Regex("\\\\([\\\\;,nN])").replace(v) { if (it.groupValues[1] == "n" || it.groupValues[1] == "N") " " else it.groupValues[1] }
    }

    /** EXDATE 들 → 한국 날짜 yyyyMMdd (UTC "…Z" 는 한국 시간으로 바꿔서: 새벽 일정이 하루 어긋나지 않게). */
    private fun exdates(ev: String): Set<String> =
        Regex("(?m)^EXDATE(?:;[^:\r\n]*)?:(.*)$").findAll(ev)
            .flatMap { m -> m.groupValues[1].split(",").asSequence() }
            .mapNotNull { toDT(it.trim())?.toLocalDate()?.format(DateTimeFormatter.BASIC_ISO_DATE) }
            .toSet()

    /** 반복 규칙 [rr] 로 [s] 에 시작한 일정이 [d] 에 있는지 (COUNT 는 [countEnd] 가 따로). */
    private fun occurs(rr: String, s: LocalDate, d: LocalDate): Boolean {
        if (d.isBefore(s)) return false
        val m = rr.split(";").mapNotNull { kv -> kv.indexOf('=').takeIf { it > 0 }?.let { kv.substring(0, it).uppercase() to kv.substring(it + 1) } }.toMap()
        // UNTIL 이 UTC ("…T145959Z") 면 한국 날짜로 바꿔서 비교
        m["UNTIL"]?.let { u -> toDT(u)?.toLocalDate()?.let { if (d.isAfter(it)) return false } }
        val iv = m["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val byDay = m["BYDAY"]
        val byMD = m["BYMONTHDAY"]
        return when (m["FREQ"]) {
            "DAILY" -> ChronoUnit.DAYS.between(s, d) % iv == 0L
            "WEEKLY" -> ChronoUnit.WEEKS.between(s.with(DayOfWeek.MONDAY), d.with(DayOfWeek.MONDAY)) % iv == 0L &&
                (if (byDay == null) d.dayOfWeek == s.dayOfWeek else dayMatch(byDay, d))
            "MONTHLY" -> ChronoUnit.MONTHS.between(s.withDayOfMonth(1), d.withDayOfMonth(1)) % iv == 0L && monthDay(byDay, byMD, s, d)
            "YEARLY" -> (d.year - s.year) % iv == 0 &&
                // BYMONTH=1,7 처럼 여러 달일 수 있음
                d.monthValue in (m["BYMONTH"]?.split(",")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty().ifEmpty { listOf(s.monthValue) }) &&
                monthDay(byDay, byMD, s, d)
            else -> false
        }
    }

    /** COUNT 가 있으면 마지막 회차 날짜 (없으면 null). 시작일부터 세어 봄 (최대 50년). */
    private fun countEnd(rr: String, s: LocalDate): LocalDate? {
        val count = Regex("(?i)(?:^|;)COUNT=(\\d+)").find(rr)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        var n = 0
        var d = s
        val limit = s.plusYears(50)
        while (!d.isAfter(limit)) {
            if (occurs(rr, s, d) && ++n >= count) return d
            d = d.plusDays(1)
        }
        return limit
    }

    private fun monthDay(byDay: String?, byMD: String?, s: LocalDate, d: LocalDate): Boolean {
        if (byMD != null) return byMD.split(",").mapNotNull { it.trim().toIntOrNull() }.any { n ->
            if (n > 0) d.dayOfMonth == n else d.dayOfMonth == d.lengthOfMonth() + n + 1
        }
        if (byDay != null) return dayMatch(byDay, d)
        return d.dayOfMonth == s.dayOfMonth
    }

    private fun dayMatch(byDay: String, d: LocalDate): Boolean {
        val names = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
        for (x in byDay.split(",").map { it.trim() }.filter { it.length >= 2 }) {
            if (names[d.dayOfWeek.value - 1] != x.takeLast(2)) continue
            val num = x.dropLast(2)
            if (num.isEmpty()) return true
            val n = num.toIntOrNull() ?: continue
            if (n > 0 && (d.dayOfMonth - 1) / 7 + 1 == n) return true
            if (n < 0 && (d.lengthOfMonth() - d.dayOfMonth) / 7 + 1 == -n) return true
        }
        return false
    }
}
