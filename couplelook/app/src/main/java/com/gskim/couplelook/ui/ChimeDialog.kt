package com.gskim.couplelook.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import android.provider.AlarmClock
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gskim.couplelook.R
import com.gskim.couplelook.chime.ChimeLength
import com.gskim.couplelook.chime.ChimeScheduler
import com.gskim.couplelook.chime.ChimeService
import com.gskim.couplelook.chime.ChimeSettings
import com.gskim.couplelook.chime.ChimeStore
import androidx.compose.material.icons.filled.Sync
import java.time.format.DateTimeFormatter

/**
 * [🔔 스케쥴 ▾] 버튼 (2단계 메뉴, [SectionedMenuButton]). 영역 목록:
 *  - 약 먹을 시간 · 시간표 · 기념일 → 바로 그 창
 *  - 폰 캘린더 → 영역 팝업 (동기화·조회·알림 방식). 네이버·구글·카카오·아웃룩 일정표는 [일정관리 연동 ▾] ([CalLinkButton])
 *  - 시보 (켜짐/꺼짐) → 바로 시보 설정 창 (켜기/끄기, 음악 파일, 연주 시간 …)
 *  - 알람/스톱워치/타이머 → 시스템 시계 앱의 그 화면
 * (자동 기능 · 닫힘 은 [모드 ▾] 의 첫 번째 · 두 번째 항목으로 옮김)
 * 버튼 아이콘으로 시보 켜짐/꺼짐 표시 (설정 창을 닫을 때 다시 읽음).
 */
@Composable
fun ChimeAlarmButton(
    /** 맨 끝에 붙일 영역 (시계 화면 설정을 다루는 것: [스케쥴Hide]). */
    extraSections: List<MenuSection> = emptyList(),
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(ChimeStore.load(context).enabled) }

    SectionedMenuButton(
        // 폰 캘린더 하위 창을 닫으면 그 목록으로 돌아옴 (3번째 영역). 네이버·구글·카카오·아웃룩은 [일정관리 연동 ▾]
        openSectionRequest = when (CalUi.backToMenu) {
            PhoneSpec -> 2
            else -> null
        },
        onOpenSectionRequestHandled = { CalUi.backToMenu = null },
        sections = listOf(
            // 약 먹을 시간 (맨 위): 회차별 계획·실행 체크, 30분 지나도 체크 안 하면 알림
            MenuSection(
                title = R.string.med_section,
                icon = Icons.Filled.Medication,
                value = { medicineValue() },
                active = { isOn(medicineValue()) },
                // 창은 시계 화면(ClockScreen)이 띄움: 버튼이 숨겨져 있어도 알림으로 열 수 있게
                action = { MedicineUi.open = true },
            ),
            // 시간표: 근무 · 학교 수업 · 학원 수업 (지금 상황 표시, 출근·퇴근·수업 알림)
            MenuSection(
                title = R.string.timetable,
                icon = Icons.Filled.CalendarViewWeek,
                value = { timetableValue() },
                active = { isOn(timetableValue()) },
                action = { TimetableUi.open = true },
            ),
            // 폰 캘린더: 폰에 이미 있는 캘린더(구글 계정·삼성 캘린더 등)를 주소 없이 바로 읽음
            MenuSection(
                title = R.string.phone_cal,
                icon = Icons.Filled.EventAvailable,
                value = { calValue(PhoneSpec) },
                active = { isOn(calValue(PhoneSpec)) },
            ) { close ->
                CalMenuItems(PhoneSpec, close)
            },
            // 기념일: 생일·커플 첫 만남·기념일 (경과 일수 D+, 다음 회까지 D-)
            MenuSection(
                title = R.string.anniversary,
                icon = Icons.Filled.Cake,
                value = { anniversaryValue() },
                active = { isOn(anniversaryValue()) },
                action = { AnniversaryUi.open = true },
            ),
            // 자동 기능은 [모드 ▾] 의 첫 번째 항목으로 옮김
            MenuSection(
                title = R.string.chime,
                icon = if (enabled) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                value = { stringResource(if (enabled) R.string.chime_state_on else R.string.chime_state_off) },
                active = { enabled },
                action = { open = true },
            ),
            // 알람/스톱워치/타이머 → 폰 기본 시계 앱의 그 화면으로 바로
            MenuSection(
                title = R.string.alarm_menu,
                icon = Icons.Filled.Alarm,
            ) { close ->
                listOf(
                    Triple(R.string.alarm, Icons.Filled.Alarm, ClockPage.Alarm),
                    Triple(R.string.stopwatch, Icons.Filled.Timer, ClockPage.Stopwatch),
                    Triple(R.string.timer, Icons.Filled.HourglassTop, ClockPage.Timer),
                ).forEach { (label, icon, page) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(label), style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { close(); openSystemClock(context, page) },
                    )
                }
            },
            // 닫힘 (시계 닫히는 시간) 은 [모드 ▾] 의 두 번째 항목으로 옮김
        ) + extraSections,
    ) {
        Icon(
            if (enabled) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.chime_alarm), style = MaterialTheme.typography.labelMedium)
    }

    if (open) {
        ChimeDialog(onDismiss = {
            open = false
            enabled = ChimeStore.load(context).enabled
        })
    }
}

/**
 * [🔄 일정관리 연동 ▾] 버튼 (메뉴 2그룹 (오른쪽 아래) 맨 앞, 2단계 메뉴): 구글 · 네이버 · 카카오 · MS 아웃룩 일정표.
 * 영역마다 다운로드 동기화 · 조회 · 알림 방식 ([CalMenuItems]). 하위 창을 닫으면 그 일정표 목록으로 돌아옴.
 */
@Composable
fun CalLinkButton() {
    SectionedMenuButton(
        openSectionRequest = when (CalUi.backToMenu) {
            GoogleSpec -> 0
            NaverSpec -> 1
            KakaoSpec -> 2
            OutlookSpec -> 3
            else -> null
        },
        onOpenSectionRequestHandled = { CalUi.backToMenu = null },
        sections = listOf(
// 구글 일정표: 네이버 일정표와 같은 구조 (받는 방법만 iCal 비공개 주소)
            MenuSection(
                title = R.string.google_cal,
                icon = Icons.Filled.CalendarMonth,
                value = { calValue(GoogleSpec) },
                active = { isOn(calValue(GoogleSpec)) },
            ) { close ->
                CalMenuItems(GoogleSpec, close)
            },
// 네이버 일정표: 다운로드 동기화 · 지난 달 / 이번 달 / 다음 달 조회 · 알림 방식 (창은 시계 화면이 띄움)
            MenuSection(
                title = R.string.naver_cal,
                icon = Icons.Filled.EventNote,
                value = { calValue(NaverSpec) },
                active = { isOn(calValue(NaverSpec)) },
            ) { close ->
                CalMenuItems(NaverSpec, close)
            },
// 카카오 일정표: 같은 구조 (톡캘린더의 iCal 형식 주소로 받음)
            MenuSection(
                title = R.string.kakao_cal,
                icon = Icons.Filled.Event,
                value = { calValue(KakaoSpec) },
                active = { isOn(calValue(KakaoSpec)) },
            ) { close ->
                CalMenuItems(KakaoSpec, close)
            },
// MS 아웃룩 일정표: 같은 구조 (Outlook 의 [일정 게시] ICS 링크로 받음)
            MenuSection(
                title = R.string.outlook_cal,
                icon = Icons.Filled.DateRange,
                value = { calValue(OutlookSpec) },
                active = { isOn(calValue(OutlookSpec)) },
            ) { close ->
                CalMenuItems(OutlookSpec, close)
            },
        ),
    ) {
        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.cal_link_menu), style = MaterialTheme.typography.labelMedium)
    }
}

private enum class ClockPage { Alarm, Stopwatch, Timer }

private const val SAMSUNG_CLOCK = "com.sec.android.app.clockpackage"

/** 폰 기본 시계 앱 (알람 화면을 여는 앱, 삼성 폰은 삼성 시계). 못 찾으면 null. */
private fun clockPackage(context: Context): String? =
    runCatching { context.packageManager.resolveActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0)?.activityInfo?.packageName }
        .getOrNull()?.takeIf { it != "android" } // "android" = 앱 고르기 창

/**
 * 폰 기본 시계 앱의 알람 / 스톱워치 / 타이머 화면 열기.
 *  - 삼성 시계: 첫 화면 + 탭 번호 (삼성 시계의 스톱워치 전용 요청은 삼성 앱만 쓸 수 있는 권한이 필요해서 못 씀)
 *  - 그 밖: 알람·타이머는 안드로이드 표준 요청 (ACTION_SHOW_ALARMS / ACTION_SHOW_TIMERS), 스톱워치는 구글 시계의 요청
 *  못 열면 시계 앱 첫 화면을 열고 안내, 시계 앱이 없으면 안내만.
 */
private fun openSystemClock(context: Context, page: ClockPage) {
    fun start(i: Intent): Boolean =
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    // 삼성 시계: 첫 화면 + 탭 번호 (0 알람, 1 세계시각, 2 스톱워치, 3 타이머). 이미 열려 있어도 그 탭으로 바뀌고 아래 탭도 보임
    val tab = when (page) { ClockPage.Alarm -> 0; ClockPage.Stopwatch -> 2; ClockPage.Timer -> 3 }
    val opened = (clockPackage(context) == SAMSUNG_CLOCK &&
        start(Intent().setClassName(SAMSUNG_CLOCK, "$SAMSUNG_CLOCK.ClockPackage").putExtra("clockpackage.select.tab", tab))) ||
        when (page) {
            ClockPage.Alarm -> start(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            ClockPage.Timer -> start(Intent(AlarmClock.ACTION_SHOW_TIMERS))
            ClockPage.Stopwatch -> start(Intent("com.android.deskclock.action.SHOW_STOPWATCH")) // 구글 시계 등
        }
    if (opened) return
    // 그 화면을 못 열면: 시계 앱 첫 화면 + 안내
    val launch = clockPackage(context)?.let { context.packageManager.getLaunchIntentForPackage(it) }
    if (launch != null && start(launch)) {
        Toast.makeText(context, context.getString(R.string.clock_page_hint, context.getString(
            when (page) { ClockPage.Alarm -> R.string.alarm; ClockPage.Stopwatch -> R.string.stopwatch; ClockPage.Timer -> R.string.timer },
        )), Toast.LENGTH_LONG).show()
    } else {
        Toast.makeText(context, R.string.alarm_not_found, Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChimeDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    // 바꿀 때마다 바로 저장 → 정각 알람도 바로 다시 맞춤
    var s by remember { mutableStateOf(ChimeStore.load(context)) }
    fun update(new: ChimeSettings) {
        s = new
        ChimeStore.save(context, new)
    }

    // 알림 권한 (Android 13+): 연주 중 알림의 [정지] 버튼이 보이도록. 거부해도 시보는 울림.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 시스템 기본 파일 선택기에서 음악 파일 하나 선택. 앱이 꺼져 있어도 읽을 수 있게 영구 권한을 받아 둠.
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Toast.makeText(context, R.string.chime_file_failed, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        // 이전 파일의 영구 권한은 반납 (권한은 앱당 개수 제한이 있음)
        s.fileUri?.takeIf { it != uri }?.let { old ->
            try {
                context.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                // 이미 없음
            }
        }
        // 파일을 고르면 시보도 켬 (파일이 없어서 못 켰던 경우)
        update(s.copy(uri = uri.toString(), fileName = displayName(context, uri), enabled = true))
        askNotificationPermission()
    }
    fun launchPicker() {
        try {
            pickFile.launch(arrayOf("audio/*"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.chime_picker_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chime_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // 시보 켜기/끄기
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.chime_on), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = s.enabled,
                        onCheckedChange = { on ->
                            if (on && !s.hasFile) {
                                launchPicker() // 파일부터 고르게 함 (고르면 자동으로 켜짐)
                            } else {
                                update(s.copy(enabled = on))
                                if (on) askNotificationPermission()
                            }
                        },
                    )
                }
                if (s.enabled && s.hasFile) {
                    val next = ChimeScheduler.nextChimeTime(s)
                    Text(
                        if (next == null) {
                            stringResource(R.string.chime_all_skipped)
                        } else {
                            stringResource(
                                R.string.chime_next,
                                next.format(DateTimeFormatter.ofPattern(if (s.minute == 0) "a h시" else "a h시 m분")),
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (next == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                // 진동·무음 모드에서도 울리기 (끄면: 소리 모드일 때만 울림)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .toggleable(
                            value = s.ringWhenSilent,
                            role = Role.Checkbox,
                            onValueChange = { update(s.copy(ringWhenSilent = it)) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = s.ringWhenSilent, onCheckedChange = null) // 줄 전체를 눌러도 체크
                    Column(Modifier.padding(start = 4.dp)) {
                        Text(stringResource(R.string.chime_ring_silent), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.chime_ring_silent_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                // 울리는 분: 목록에서 0~59분 중 선택 (기본 0 = 정각)
                Text(stringResource(R.string.chime_minute), style = MaterialTheme.typography.labelLarge)
                Box {
                    var minuteMenu by remember { mutableStateOf(false) }
                    TextButton(onClick = { minuteMenu = true }) {
                        Text(minuteLabel(s.minute), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = minuteMenu,
                        onDismissRequest = { minuteMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp), // 60개 → 목록 안에서 스크롤
                    ) {
                        for (m in 0..59) {
                            DropdownMenuItem(
                                text = { Text(minuteLabel(m)) },
                                onClick = {
                                    minuteMenu = false
                                    update(s.copy(minute = m))
                                },
                                trailingIcon = if (m == s.minute) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // 음악 파일
                Text(stringResource(R.string.chime_file), style = MaterialTheme.typography.labelLarge)
                Text(
                    when {
                        s.isBuiltinBell -> stringResource(R.string.chime_bell)
                        else -> s.fileName.ifBlank { stringResource(R.string.chime_file_none) }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = ::launchPicker) {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chime_pick))
                }
                // 파일 대신 앱에 들어 있는 괘종시계 종소리 (시각 수만큼 "뎅~")
                val bellName = stringResource(R.string.chime_bell)
                TextButton(onClick = {
                    // 이전에 고른 파일의 영구 권한은 반납
                    s.fileUri?.let { old ->
                        try {
                            context.contentResolver.releasePersistableUriPermission(
                                old, Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        } catch (e: SecurityException) {
                            // 이미 없음
                        }
                    }
                    // 12번 치면 약 28초 → 중간에 끊기지 않게 연주 시간은 "끝까지" 로
                    update(
                        s.copy(
                            uri = ChimeSettings.BUILTIN_BELL,
                            fileName = bellName,
                            length = ChimeLength.ToEnd,
                            enabled = true,
                        ),
                    )
                    askNotificationPermission()
                }) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chime_use_bell))
                }
                Spacer(Modifier.height(8.dp))

                // 연주 시간
                Text(stringResource(R.string.chime_length), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChimeLength.entries.forEach { len ->
                        FilterChip(
                            selected = s.length == len,
                            onClick = { update(s.copy(length = len)) },
                            label = { Text(chimeLengthLabel(len)) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                // 건너뛸 시각: 체크한 시각에는 울리지 않음 (0시 ~ 23시)
                Text(stringResource(R.string.chime_skip), style = MaterialTheme.typography.labelLarge)
                FlowRow {
                    for (h in 0..23) {
                        Row(
                            Modifier
                                .width(76.dp)
                                .toggleable(
                                    value = s.isSkipped(h),
                                    role = Role.Checkbox,
                                    onValueChange = { update(s.withSkip(h, it)) },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = s.isSkipped(h), onCheckedChange = null) // 줄 전체를 눌러도 체크
                            Text(stringResource(R.string.chime_hour, h), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                // 들어보기 / 정지
                Row {
                    TextButton(
                        enabled = s.hasFile,
                        onClick = { ChimeService.preview(context) },
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chime_preview))
                    }
                    TextButton(onClick = { ChimeService.stop(context) }) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chime_stop))
                    }
                }
                Text(
                    stringResource(R.string.chime_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.chime_close)) }
        },
    )
}

/** "매시 정각 (00분)", "매시 15분" … */
@Composable
private fun minuteLabel(m: Int): String =
    if (m == 0) stringResource(R.string.chime_minute_zero) else stringResource(R.string.chime_minute_format, m)

@Composable
private fun chimeLengthLabel(len: ChimeLength): String =
    if (len == ChimeLength.ToEnd) stringResource(len.unit) else stringResource(len.unit, len.amount)

/** 고른 파일의 이름 (예: "뻐꾸기.mp3"). 못 읽으면 주소 끝부분. */
private fun displayName(context: Context, uri: Uri): String = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (e: Exception) {
    null
} ?: uri.lastPathSegment.orEmpty()

/** [시간표...] 메뉴 영역이 작동 중인지: 오른쪽 값이 "꺼짐"·"끔" 이 아니면 작동 중 (영역 목록에서 파란 바탕으로 강조). */
@Composable
private fun isOn(value: String): Boolean = value != "끔" && value != stringResource(R.string.chime_state_off)
