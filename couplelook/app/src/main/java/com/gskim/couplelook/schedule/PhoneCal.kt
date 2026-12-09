package com.gskim.couplelook.schedule

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/*
 * 폰 캘린더 ([시보·알람] → 폰 캘린더): 폰에 이미 들어 있는 캘린더의 일정을 주소·비밀번호 없이 바로 읽음.
 *  - 폰에 로그인한 구글 계정의 구글 캘린더, 삼성 캘린더, 폰 설정에 추가한 네이버(CalDAV) 계정 등
 *    폰의 캘린더 앱에 보이는 캘린더는 모두 안드로이드 캘린더 저장소(CalendarContract)에 있으므로 거기서 읽음.
 *  - "캘린더 읽기" 권한만 필요 (읽기만 하고 고치지 않음). 인터넷도 필요 없음 (동기화는 폰이 이미 해 둠).
 *  - 반복 일정은 폰이 실제 날짜로 펼쳐 둔 것(Instances)을 읽으므로 반복 규칙·고친 회차·취소가 그대로 맞음.
 *    읽는 기간: 400일 전 ~ 2년 뒤.
 *  - 읽을 캘린더는 고를 수 있음 (처음에는 폰 캘린더 앱에 보이는 것 모두).
 *  - 저장·조회·알림·자동 동기화는 다른 일정표와 같음 ([CalSource])
 */
object PhoneCal : CalSource(id = "phone", prefsName = "phone_cal", label = "폰 일정", menuTitle = "폰 캘린더", alertPrefix = "p") {
    override val loginWhat = "읽을 캘린더"
    override val authFailShort = "캘린더 읽기 권한이 없음"
    override val authFailText = "캘린더 읽기 권한이 없습니다 (위의 [캘린더 읽기 허용] 을 누르세요)"
    override val workName = "phone_auto_sync"
    override val needsNetwork = false
    override val changedNoticeId get() = com.gskim.couplelook.InfoNotice.ID_PHONE_CHANGED
    override val failedNoticeId get() = com.gskim.couplelook.InfoNotice.ID_PHONE_FAILED

    private const val PAST_DAYS = 400L
    private const val FUTURE_DAYS = 730L

    /** 폰의 캘린더 하나 (계정 이름: 구글 메일 주소, "My calendar"(삼성) 등). */
    data class PhoneCalendar(val id: Long, val name: String, val account: String, val color: Int, val visible: Boolean)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** 폰에 있는 캘린더 목록 (권한이 없으면 빈 목록). 계정 → 이름 순. */
    fun calendars(context: Context): List<PhoneCalendar> {
        if (!hasPermission(context)) return emptyList()
        val proj = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.VISIBLE,
        )
        val out = mutableListOf<PhoneCalendar>()
        runCatching {
            context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    out += PhoneCalendar(
                        id = c.getLong(0),
                        name = c.getString(1).orEmpty(),
                        account = c.getString(2).orEmpty(),
                        color = c.getInt(3),
                        visible = c.getInt(4) != 0,
                    )
                }
            }
        }
        return out.sortedWith(compareBy({ it.account.lowercase() }, { it.name.lowercase() }))
    }

    /** 고른 캘린더 (null = 아직 안 고름 → 폰 캘린더 앱에 보이는 것 모두). */
    private fun savedIds(context: Context): Set<Long>? =
        prefs(context).getStringSet("calIds", null)?.mapNotNull { it.toLongOrNull() }?.toSet()

    /** 실제로 읽을 캘린더 id들. */
    fun selectedIds(context: Context, all: List<PhoneCalendar> = calendars(context)): Set<Long> =
        savedIds(context)?.filter { id -> all.any { it.id == id } }?.toSet() ?: all.filter { it.visible }.map { it.id }.toSet()

    fun setSelected(context: Context, ids: Set<Long>) {
        prefs(context).edit().putStringSet("calIds", ids.map { it.toString() }.toSet()).apply()
        changed()
    }

    override fun hasSavedLogin(context: Context): Boolean = hasPermission(context) && selectedIds(context).isNotEmpty()

    override fun isAuthFailure(e: Throwable): Boolean = e is SecurityException

    // ── 동기화 (= 폰 캘린더에서 읽기) ──

    /** [다운로드 동기화] 창의 [동기화]: 고른 캘린더의 일정을 읽어 저장. */
    fun sync(context: Context) = runSync(context, { p -> read(context, p) }) {}

    override fun fetchSaved(context: Context, onProgress: (String) -> Unit): List<CalEvent> = read(context, onProgress)

    private val DAY: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private fun read(context: Context, onProgress: (String) -> Unit): List<CalEvent> {
        if (!hasPermission(context)) throw SecurityException("캘린더 읽기 권한 없음")
        val ids = selectedIds(context)
        require(ids.isNotEmpty()) { "읽을 캘린더를 고르세요" }
        onProgress("폰 캘린더 읽는 중…")
        val now = System.currentTimeMillis()
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(b, now - PAST_DAYS * 86_400_000L)
        ContentUris.appendId(b, now + FUTURE_DAYS * 86_400_000L)
        val proj = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.STATUS,
        )
        val sel = "${CalendarContract.Instances.CALENDAR_ID} IN (${ids.joinToString(",")})"
        val out = mutableListOf<CalEvent>()
        context.contentResolver.query(b.build(), proj, sel, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                // 취소된 일정은 뺌
                if (!c.isNull(5) && c.getInt(5) == CalendarContract.Events.STATUS_CANCELED) continue
                val begin = c.getLong(2)
                val end = if (c.isNull(3)) begin else c.getLong(3)
                val allDay = c.getInt(4) != 0
                val (ds, de) = if (allDay) {
                    // 종일 일정은 UTC 자정 기준 (끝 날짜는 포함 안 함: iCalendar 와 같음)
                    Instant.ofEpochMilli(begin).atOffset(ZoneOffset.UTC).toLocalDate().format(DAY) to
                        Instant.ofEpochMilli(end).atOffset(ZoneOffset.UTC).toLocalDate().format(DAY)
                } else {
                    Instant.ofEpochMilli(begin).atZone(Ics.KST).toLocalDateTime().format(TIME) to
                        Instant.ofEpochMilli(end).atZone(Ics.KST).toLocalDateTime().format(TIME)
                }
                out += CalEvent(ds, summary = c.getString(0).orEmpty(), location = c.getString(1).orEmpty(), dtEnd = de)
            }
        }
        return out
    }
}
