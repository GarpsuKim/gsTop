package com.gskim.couplelook.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gskim.couplelook.schedule.AlertSetting
import com.gskim.couplelook.schedule.CalItem
import com.gskim.couplelook.schedule.CalSource
import com.gskim.couplelook.schedule.DAY_NAMES
import com.gskim.couplelook.schedule.GoogleCal
import com.gskim.couplelook.schedule.IcalUrlCal
import com.gskim.couplelook.schedule.KakaoCal
import com.gskim.couplelook.schedule.OutlookCal
import com.gskim.couplelook.schedule.Ics
import com.gskim.couplelook.schedule.NaverCal
import com.gskim.couplelook.schedule.PhoneCal
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/*
 * 일정표 메뉴와 창들 (네이버 · 구글 · 카카오 일정표 공용, [시보·알람] → 네이버 일정표 / 구글 일정표 / 카카오 일정표).
 * 항목: 다운로드 동기화 · 지난 달 / 이번 달 / 다음 달 조회 · 지난 10일 / 향후 10일 조회 · 알림 방식 · 일정표 앱.
 * 일정표마다 다른 것은 [CalSpec] (색, 로그인 방법, 앱) 뿐.
 */

/** 로그인 방법: 네이버 = ID·비밀번호, 구글·카카오 = iCal 주소. */
enum class CalLogin { IdPassword, IcalUrl, PhoneCalendar }

/** 일정표 하나의 화면 설정. */
class CalSpec(
    val src: CalSource,
    val accent: Color,              // 글자·테두리 색 (흰 바탕에서 읽히는 색)
    val todayBg: Color,             // 목록에서 오늘 바탕
    val login: CalLogin,
    val appName: String,            // "네이버 일정표 앱"
    val appPkg: String,
    val fill: Color = accent,       // 버튼 바탕 (카카오는 노랑)
    val onFill: Color = Color.White, // 버튼 글자 (카카오는 검정)
    // iCal 주소 일정표만: 주소 칸 이름 · 보기 · 주소 얻는 법 · 설정 바로가기 (없으면 null)
    val icalLabel: String = "",
    val icalPlaceholder: String = "",
    val icalHelp: String = "",
    val settingsLink: Pair<String, String>? = null,
    // 설명문을 모두 빼고 이 한 줄만 안내 ("iCal 주소 : https://…", 누르면 브라우저). null 이면 기존 설명문 (카카오만 씀)
    val briefLink: Pair<String, String>? = null,
    // briefLink 주소 뒤에 붙는 글 (예: " → 일정 → 공유 일정 → 일정 게시")
    val briefTail: String = "",
) {
    val playUrl get() = "https://play.google.com/store/apps/details?id=$appPkg"
}

val NaverSpec = CalSpec(
    NaverCal, accent = Color(0xFF03A94D), todayBg = Color(0xFFE6F6EC), login = CalLogin.IdPassword,
    appName = "네이버 일정표 앱", appPkg = "com.nhn.android.calendar",
)
val GoogleSpec = CalSpec(
    GoogleCal, accent = Color(0xFF1A73E8), todayBg = Color(0xFFE8F0FE), login = CalLogin.IcalUrl,
    appName = "구글 캘린더 앱", appPkg = "com.google.android.calendar",
    icalLabel = "iCal 형식의 비공개 주소",
    icalPlaceholder = "https://calendar.google.com/calendar/ical/…/basic.ics",
    icalHelp = "구글은 ID·비밀번호로 캘린더를 받는 것을 막아 두어서, 로그인 없이 받을 수 있는 [비공개 주소] 를 씁니다.\n" +
        "주소 얻는 곳: 컴퓨터에서 calendar.google.com → 오른쪽 위 ⚙ [설정] → 왼쪽 [내 캘린더의 설정] 에서 캘린더 → " +
        "[캘린더 통합] → [iCal 형식의 비공개 주소] 복사. 캘린더가 여러 개면 주소를 한 줄에 하나씩.",
    settingsLink = "구글 캘린더 설정 열기 (브라우저)" to "https://calendar.google.com/calendar/r/settings",
    briefLink = "iCal 주소 :" to "https://calendar.google.com/calendar/u/0/r",
    briefTail = "  -->  설정(우상단 톱니바퀴)  -->  내 캘린더 설정(좌중앙)  -->  캘린더통합(좌중앙)",
)
/** 폰 캘린더: 청록. 앱 = 폰의 기본 캘린더 앱 (패키지 대신 "캘린더 앱" 종류로 엶). */
val PhoneSpec = CalSpec(
    PhoneCal, accent = Color(0xFF00897B), todayBg = Color(0xFFE0F2F1), login = CalLogin.PhoneCalendar,
    appName = "캘린더 앱", appPkg = "",
)
val KakaoSpec = CalSpec(
    KakaoCal, accent = Color(0xFF8A6A00), todayBg = Color(0xFFFFF8C4), login = CalLogin.IcalUrl,
    appName = "카카오톡 (톡캘린더)", appPkg = "com.kakao.talk",
    fill = Color(0xFFFEE500), onFill = Color(0xFF191919),
    icalLabel = "iCal 형식 주소",
    icalPlaceholder = "https://… (톡캘린더에서 만든 iCal 주소)",
    icalHelp = "카카오 톡캘린더는 로그인 대신 [iCal 형식 주소] 로 일정을 받습니다.\n" +
        "주소 얻는 곳: 카카오톡 → 톡캘린더 → 오른쪽 위 ≡ → ⚙ [설정] → [캘린더 관리] → 캘린더 선택 → " +
        "[iCal 형식 주소 만들기] → 링크 복사 (PC 카카오톡에서도 같음). 캘린더가 여러 개면 주소를 한 줄에 하나씩.",
    settingsLink = "톡캘린더 설정 열기 (브라우저)" to "https://calendar.kakao.com/settings",
    briefLink = "iCal 주소 :" to "https://calendar.kakao.com/settings",
)
/** MS 아웃룩: Outlook 파랑. 구글 일정표와 같은 구조 (Outlook 의 [일정 게시] ICS 링크로 받음). */
val OutlookSpec = CalSpec(
    OutlookCal, accent = Color(0xFF0F6CBD), todayBg = Color(0xFFDEECF9), login = CalLogin.IcalUrl,
    appName = "Microsoft Outlook 앱", appPkg = "com.microsoft.office.outlook",
    icalLabel = "ICS 링크 (게시한 일정)",
    icalPlaceholder = "https://outlook.live.com/owa/calendar/…/calendar.ics",
    icalHelp = "Outlook 은 앱 비밀번호로 일정을 받는 방법이 없어서, 로그인 없이 받을 수 있는 [게시한 일정] 의 ICS 링크를 씁니다.\n" +
        "주소 얻는 곳: 컴퓨터 브라우저에서 outlook.live.com (회사·학교 계정은 outlook.office.com) → 오른쪽 위 ⚙ [설정] → " +
        "[일정] → [공유 일정] → [일정 게시] 에서 캘린더 선택, 권한 [모든 세부 정보 보기] → [게시] → [ICS] 링크 복사. " +
        "회사·학교 계정은 관리자가 막아 두면 [일정 게시] 가 없습니다. 캘린더가 여러 개면 주소를 한 줄에 하나씩.",
    settingsLink = "Outlook 일정 열기 (브라우저)" to "https://outlook.live.com/calendar/",
    briefLink = "iCal 주소 :" to "https://outlook.live.com/calendar/options/calendar/SharedCalendars?ui=en-US&rs=US",
    briefTail = "  -->  일정  -->  공유일정  -->  일정게시",
)

/** 열린 일정표 창: [spec] 의 "sync" / "alert" / "app" / "m-1" / "m0" / "m1" / "d-10" / "d10", null = 닫힘. */
object CalUi {
    var spec by mutableStateOf<CalSpec?>(null)
        private set
    var dialog by mutableStateOf<String?>(null)
        private set

    fun open(s: CalSpec, d: String) {
        spec = s
        dialog = d
    }

    fun close() {
        backToMenu = spec
        dialog = null
    }

    /** 하위 창을 닫으면 그 일정표 → [시간표...] 메뉴의 그 일정표 목록을 다시 엶 (메인 화면으로 바로 가지 않게). */
    var backToMenu by mutableStateOf<CalSpec?>(null)
}

private val NInk = Color(0xFF13293A)
private val NSub = Color(0xFF5D7180)
private val NRed = Color(0xFFD32F2F)

/** [시보·알람] 메뉴 오른쪽 값: 동기화한 일정 수, 아직이면 "끔". */
@Composable
fun calValue(spec: CalSpec): String {
    val context = LocalContext.current
    val src = spec.src
    val n = remember(src.version) { src.events(context).size }
    return when {
        src.progress != null -> "동기화 중"
        src.lastSync(context) == 0L -> "끔"
        else -> "${n}건"
    }
}

/** 일정표 영역 팝업 항목들. */
@Composable
fun CalMenuItems(spec: CalSpec, close: () -> Unit) {
    val context = LocalContext.current
    listOf(
        Triple("다운로드 동기화", Icons.Filled.Sync, "sync"),
        Triple("지난 달 조회", Icons.AutoMirrored.Filled.NavigateBefore, "m-1"),
        Triple("이번 달 조회", Icons.Filled.Today, "m0"),
        Triple("다음 달 조회", Icons.AutoMirrored.Filled.NavigateNext, "m1"),
        Triple("지난 10일 조회", Icons.Filled.History, "d-10"),
        Triple("향후 10일 조회", Icons.Filled.Update, "d10"),
        Triple("알림 방식", Icons.Filled.Notifications, "alert"),
        Triple(spec.appName, Icons.AutoMirrored.Filled.OpenInNew, "app"),
    ).forEach { (label, icon, key) ->
        DropdownMenuItem(
            text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                close()
                // 일정표 앱: 설치되어 있으면 바로 실행, 없으면 설치 안내 창
                if (key == "app") {
                    if (spec.appPkg.isEmpty()) {
                        // 폰 캘린더: 기본 캘린더 앱
                        if (!openCalendarApp(context)) {
                            android.widget.Toast.makeText(context, "캘린더 앱을 찾지 못했습니다", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    } else if (!openApp(context, spec.appPkg)) CalUi.open(spec, "app")
                } else {
                    CalUi.open(spec, key)
                }
            },
        )
    }
}

/** 시계 화면이 띄우는 일정표 창들 (메뉴가 닫혀도 남도록). */
@Composable
fun CalendarDialogs() {
    // 돌아갈 메뉴가 없으면 (버튼이 숨겨진 상태 등) 요청을 버림 → 나중에 메뉴가 갑자기 열리지 않게
    LaunchedEffect(CalUi.backToMenu) {
        if (CalUi.backToMenu != null) {
            kotlinx.coroutines.delay(1_500L)
            CalUi.backToMenu = null
        }
    }
    val spec = CalUi.spec ?: return
    val d = CalUi.dialog ?: return
    // [닫기] · [뒤로] · 바깥 누르기 → 직전 화면 (그 일정표 메뉴 목록) 으로
    val dismiss = { CalUi.close() }
    when (d) {
        "sync" -> SyncDialog(spec, dismiss)
        "alert" -> AlertDialogFor(spec, dismiss)
        "app" -> AppInstallDialog(spec, dismiss)
        "d-10" -> DaysDialog(spec, past = true, dismiss)
        "d10" -> DaysDialog(spec, past = false, dismiss)
        else -> MonthDialog(spec, d.removePrefix("m").toLongOrNull() ?: 0L, dismiss)
    }
}

/** 밝은 테마의 둥근 창 (시간표 창과 같은 색). */
@Composable
private fun LightBox(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MaterialTheme(colorScheme = TimetableColors) {
            Surface(
                shape = RoundedCornerShape(20.dp), color = Color.White, contentColor = NInk,
                modifier = Modifier.padding(16.dp).widthIn(max = 560.dp).fillMaxWidth(),
            ) { content() }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NInk)

// ─────────────────────────────── 다운로드 동기화 ───────────────────────────────

@Composable
private fun SyncDialog(spec: CalSpec, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val src = spec.src
    var saved by remember { mutableStateOf<String?>(null) }
    val busy = src.progress != null
    // [동기화] 를 눌렀고 아직 동기화 팝업의 [확인] 을 안 누름 → 팝업을 계속 띄워 둠 (진행 → 결과)
    var syncPopup by remember { mutableStateOf(false) }
    val count = remember(src.version) { src.events(context).size }
    val last = remember(src.version) { src.lastSync(context) }

    // 로그인 입력 (일정표마다 다름: 네이버 = ID·비밀번호, 구글 = 주소)
    var id by remember { mutableStateOf(NaverCal.savedId(context)) }
    var pw by remember { mutableStateOf(NaverCal.savedPw(context)) }
    val ical = src as? IcalUrlCal
    var urls by remember { mutableStateOf(ical?.savedUrls(context).orEmpty()) }
    var phoneTick by remember { mutableStateOf(0) }
    val ready = when (spec.login) {
        CalLogin.IdPassword -> id.isNotBlank() && pw.isNotEmpty()
        CalLogin.IcalUrl -> IcalUrlCal.looksValid(urls)
        // 폰 캘린더: 권한이 있고 고른 캘린더가 있으면 (권한 허용·체크를 바꿀 때마다 다시 계산)
        CalLogin.PhoneCalendar -> remember(phoneTick, src.version) { PhoneCal.hasSavedLogin(context) }
    }

    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("${src.menuTitle} · 다운로드 동기화")
            when (spec.login) {
                CalLogin.IdPassword -> NaverLogin(id, { id = it; saved = null }, pw, { pw = it; saved = null }) { saved = it }
                CalLogin.IcalUrl -> IcalLogin(spec, urls, { urls = it; saved = null }) { saved = it }
                CalLogin.PhoneCalendar -> PhoneLogin(spec, phoneTick) { phoneTick++; saved = null }
            }
            Text(
                if (last == 0L) "아직 동기화하지 않았습니다"
                else "마지막 동기화: " + SimpleDateFormat("M월 d일 HH:mm", Locale.KOREAN).format(Date(last)) + " · 일정 ${count}건",
                fontSize = 14.sp, color = NInk,
            )
            // 동기화 결과는 동기화 팝업에 나옴 → 네이버 창에는 "동기화 완료 …" 를 다시 쓰지 않음
            (saved ?: if (busy) null else src.lastMessage?.takeUnless { (spec.login == CalLogin.IdPassword || spec.briefLink != null) && it.startsWith("동기화 완료") })?.let {
                Text(it, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (it.startsWith("동기화 실패")) NRed else spec.accent)
            }
            AutoSyncRow(spec)
            // [동기화] 는 가로 꽉 차게 (세로 화면·큰 글자에서도 버튼이 찌그러지지 않게), 그 아래 [닫기]
            Button(
                enabled = !busy && ready,
                colors = ButtonDefaults.buttonColors(containerColor = spec.fill, contentColor = spec.onFill),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    saved = null
                    syncPopup = true
                    // 끝나면 로그인 정보·일정 자동 저장
                    when (spec.login) {
                        CalLogin.IdPassword -> NaverCal.sync(context, id, pw)
                        CalLogin.IcalUrl -> ical?.sync(context, urls)
                        CalLogin.PhoneCalendar -> PhoneCal.sync(context)
                    }
                },
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "동기화 중…" else "동기화", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            // [다운로드 데이터 확인 (공유)]: 서버에서 받은 글을 분석하지 않고 그대로 다른 앱으로 (폰 캘린더는 서버가 없어서 없음)
            if (spec.login != CalLogin.PhoneCalendar) {
                OutlinedButton(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { shareRaw(context, src) },
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("다운로드 데이터 확인 (공유)", fontSize = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onDismiss) { Text("닫기", fontSize = 16.sp, maxLines = 1) }
        }
    }

    // 동기화 팝업: 받는 동안 진행 상황, 끝나면 같은 팝업에 결과 → [확인] 을 눌러야 닫힘
    if (syncPopup) SyncProgressDialog(spec, src.progress, src.lastMessage) { syncPopup = false }
}

/**
 * 마지막 동기화 때 서버에서 받은 글 ([CalSource.rawFile]) 을 그대로 다른 앱으로 공유.
 * 파일로 보내고 (큰 일정표도 됨), 짧으면 글로도 함께 (메모·카카오톡 등 글만 받는 앱).
 */
private fun shareRaw(context: android.content.Context, src: CalSource) {
    val f = src.rawFile(context)
    if (!f.exists() || f.length() == 0L) {
        android.widget.Toast.makeText(context, "받은 데이터가 없습니다. 먼저 [동기화] 를 누르세요", android.widget.Toast.LENGTH_LONG).show()
        return
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
    val title = "${src.menuTitle} 다운로드 데이터"
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .putExtra(android.content.Intent.EXTRA_SUBJECT, title)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (f.length() <= 100_000L) send.putExtra(android.content.Intent.EXTRA_TEXT, f.readText())
    runCatching { context.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** 네이버: [ID] [저장] / [비밀번호 👁] / 도움말. */
@Composable
private fun NaverLogin(id: String, onId: (String) -> Unit, pw: String, onPw: (String) -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }

    // [ID] 칸 바로 오른쪽에 [저장] (ID·비밀번호만 저장. 일정은 [동기화] 가 끝나면 저절로 함께 저장)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = id, onValueChange = onId, singleLine = true,
            label = { Text("네이버 ID") }, modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        SaveButton(enabled = id.isNotBlank(), modifier = Modifier.padding(top = 8.dp)) {
            NaverCal.saveLogin(context, id, pw)
            onSaved("ID·앱 비밀번호를 저장했습니다")
        }
    }
    OutlinedTextField(
        value = pw, onValueChange = onPw, singleLine = true,
        label = { Text("앱 비밀번호") }, modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        // 📷: 폰의 카메라 앱 열기 · 👁 보기
        trailingIcon = { Row { CameraAppButton(); ShowToggle(show) { show = !show } } },
    )
    // 앱 비밀번호 확인 주소 (누르면 브라우저)
    Text("앱 비밀번호 확인 주소 :", fontSize = 13.sp, color = NSub)
    Text(
        NAVER_APP_PW_URL, fontSize = 13.sp, color = Color(0xFF03A94D),
        textDecoration = TextDecoration.Underline,
        modifier = Modifier.clickable { openUrl(context, NAVER_APP_PW_URL) },
    )
}

/** 네이버 앱 비밀번호 (2단계 인증) 안내 페이지. */
private const val NAVER_APP_PW_URL = "https://nid.naver.com/user2/help/2StepVerif"

/** 구글·카카오: [iCal 주소 👁] (여러 개면 한 줄에 하나) / [붙여넣기] [저장] / 주소 얻는 법. */
@Composable
private fun IcalLogin(spec: CalSpec, urls: String, onUrls: (String) -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var show by remember { mutableStateOf(urls.isBlank()) }
    val n = IcalUrlCal.parseUrls(urls).size

    // 주소는 길고 복잡해서 손으로 칠 수 없음 → 읽기 전용 (눌러도 키보드가 뜨지 않음). 넣기는 [붙여넣기], 빼기는 [지우기]
    OutlinedTextField(
        value = urls, onValueChange = {}, readOnly = true,
        label = { Text(spec.icalLabel + if (n > 1) " (${n}개)" else "") },
        placeholder = { Text(spec.icalPlaceholder) },
        modifier = Modifier.fillMaxWidth(), singleLine = !show, maxLines = 4,
        // 주소를 아는 사람은 누구나 일정을 볼 수 있으므로 비밀번호처럼 가림
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        // 📷: 폰의 카메라 앱 열기 · 👁 보기
        trailingIcon = { Row { CameraAppButton(); ShowToggle(show) { show = !show } } },
    )
    // 짧은 안내만 (카카오): "iCal 주소 : https://…" 한 줄
    spec.briefLink?.let { (label, url) ->
        Text(
            buildAnnotatedString {
                append("$label ")
                withStyle(SpanStyle(color = spec.accent, textDecoration = TextDecoration.Underline)) { append(url) }
                append(spec.briefTail)
            },
            fontSize = 14.sp, color = NInk,
            modifier = Modifier.clickable { openUrl(context, url) },
        )
    }
    // 안내: 직접 입력은 안 되고 복사/붙여넣기로만 (강조 색)
    if (spec.briefLink == null) Text(
        buildAnnotatedString {
            append("주소는 직접 입력할 수 없습니다. 캘린더에서 주소를 ")
            withStyle(SpanStyle(color = PasteEmphasis, fontWeight = FontWeight.ExtraBold, background = PasteEmphasisBg)) {
                append("[복사/붙여넣기]하세요")
            }
            append(".")
        },
        fontSize = 15.sp, color = NInk,
    )
    // 주소 받는 순서 (빨간색 강조): 폰에서는 주소 발급이 어려우므로 PC 에서 만들어 이메일로 보내 폰에서 복사
    if (spec.briefLink == null) Text(
        "1) PC에서 iCal 주소 발급 처리\n2) PC에서 이메일로 본인에게 전송\n3) 스마트폰에서 이메일 열어보기\n4) 복사/붙여넣기 방식으로 주소 등록",
        fontSize = 15.sp, color = IcalStepsRed, fontWeight = FontWeight.Bold, lineHeight = 22.sp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        OutlinedButton(
            enabled = urls.isNotBlank(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            onClick = { onUrls("") },
        ) { Text("지우기", fontSize = 16.sp, maxLines = 1, softWrap = false) }
        OutlinedButton(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            onClick = {
                val clip = clipboard.getText()?.text?.trim().orEmpty()
                if (clip.isNotEmpty()) {
                    // 이미 주소가 있으면 다음 줄에 덧붙임 (캘린더 여러 개)
                    onUrls(if (urls.isBlank()) clip else urls.trimEnd() + "\n" + clip)
                } else {
                    onSaved("복사해 둔 글자가 없습니다")
                }
            },
        ) {
            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("붙여넣기", fontSize = 16.sp, maxLines = 1, softWrap = false)
        }
        SaveButton(enabled = urls.isNotBlank()) {
            (spec.src as? IcalUrlCal)?.saveUrls(context, urls)
            onSaved("주소를 저장했습니다")
        }
    }
    if (spec.briefLink != null) return // 짧은 안내만: 아래 설명문·설정 링크 없음
    Text(
        spec.icalHelp + "\n이 주소를 아는 사람은 누구나 일정을 볼 수 있으니 남에게 보내지 마세요. " +
            "[동기화] 가 끝나면 주소·일정이 저절로 저장됩니다 (이 폰 안에만).",
        fontSize = 12.sp, color = NSub,
    )
    spec.settingsLink?.let { (label, url) ->
        Text(
            label, fontSize = 13.sp, color = spec.accent,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable { openUrl(context, url) },
        )
    }
}

/** 📷: 폰의 기본 카메라 앱을 엶 (사진 모드). 못 열면 안내. */
@Composable
private fun CameraAppButton() {
    val context = LocalContext.current
    IconButton(onClick = {
        // 카메라 앱이 여러 개면 고르기 창이 뜨므로, 폰에 처음부터 있던 카메라(시스템 앱, 삼성은 삼성 카메라)를 골라 바로 엶
        val still = android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        val systemPkg = runCatching {
            context.packageManager.queryIntentActivities(still, 0)
                .firstOrNull { (it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 }
                ?.activityInfo?.packageName
        }.getOrNull()
        val ok = listOfNotNull(
            systemPkg?.let { android.content.Intent(still).setPackage(it) },
            systemPkg?.let { context.packageManager.getLaunchIntentForPackage(it) },
            still, // 시스템 카메라를 못 찾으면 고르기 창
            android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),
        ).any { i -> runCatching { context.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        if (!ok) android.widget.Toast.makeText(context, "카메라 앱을 열 수 없습니다", android.widget.Toast.LENGTH_SHORT).show()
    }) { Icon(Icons.Filled.PhotoCamera, contentDescription = "카메라 앱 열기") }
}

@Composable
private fun ShowToggle(show: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
    }
}

@Composable
private fun SaveButton(enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier, onClick = onClick,
    ) { Text("저장", fontSize = 16.sp, maxLines = 1, softWrap = false) }
}

// ─────────────────────────────── 달 조회 · 10일 조회 ───────────────────────────────

@Composable
private fun MonthDialog(spec: CalSpec, offset: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val src = spec.src
    val (first, list) = remember(src.version, offset) { src.month(context, offset) }
    val label = when (offset) { -1L -> "지난 달"; 0L -> "이번 달"; else -> "다음 달" }
    ListDialog(
        spec,
        title = "${src.label} · $label",
        sub = "${first.year}년 ${first.monthValue}월",
        emptyText = "이 달에는 일정이 없습니다.",
        list = list,
        shareSubject = "${src.label} ${first.year}년 ${first.monthValue}월",
        shareBody = src.monthText(first, list),
        onDismiss = onDismiss,
    )
}

/** 지난 10일 ([past]: 10일 전 ~ 어제) / 향후 10일 (오늘 ~ 9일 뒤) 조회. */
@Composable
private fun DaysDialog(spec: CalSpec, past: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val src = spec.src
    val today = LocalDate.now(Ics.KST)
    val from = if (past) today.minusDays(10) else today
    val to = if (past) today.minusDays(1) else today.plusDays(9)
    val list = remember(src.version, past) { src.range(context, from, to) }
    val label = if (past) "지난 10일" else "향후 10일"
    val span = "${from.monthValue}/${from.dayOfMonth} (${DAY_NAMES[from.dayOfWeek.value % 7]}) ~ " +
        "${to.monthValue}/${to.dayOfMonth} (${DAY_NAMES[to.dayOfWeek.value % 7]})"
    ListDialog(
        spec,
        title = "${src.label} · $label",
        sub = span,
        emptyText = "이 기간에는 일정이 없습니다.",
        list = list,
        shareSubject = "${src.label} $label",
        shareBody = src.listText("${src.label} $label $span", list),
        onDismiss = onDismiss,
    )
}

/** 일정 목록 창 (달 조회·10일 조회 공용): 제목 / 기간 · N건 / 스크롤 목록 / [텍스트 공유] / [닫기]. */
@Composable
private fun ListDialog(
    spec: CalSpec,
    title: String,
    sub: String,
    emptyText: String,
    list: List<CalItem>,
    shareSubject: String,
    shareBody: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now(Ics.KST)
    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title(title)
            Text("$sub · ${list.size}건", fontSize = 15.sp, color = NSub)
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when {
                    spec.src.lastSync(context) == 0L -> Text("아직 동기화하지 않았습니다. [다운로드 동기화] 를 먼저 하세요.", fontSize = 15.sp)
                    list.isEmpty() -> Text(emptyText, fontSize = 15.sp)
                    else -> list.forEach { ItemRow(spec, it, it.date == today) }
                }
            }
            ShareTextButton(spec.accent) { shareText(context, shareSubject, shareBody) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("닫기", fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun ItemRow(spec: CalSpec, it: CalItem, today: Boolean) {
    val sunday = it.date.dayOfWeek.value == 7
    val saturday = it.date.dayOfWeek.value == 6
    // 1줄: 날짜(요일) 시각 / 2줄: 제목 / 3줄: @장소  (큰 글자 설정에서도 칸이 찌그러지지 않게)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (today) spec.todayBg else Color(0xFFF4F6F8))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${it.date.monthValue}/${it.date.dayOfMonth} (${DAY_NAMES[it.date.dayOfWeek.value % 7]})",
                fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = when { sunday -> NRed; saturday -> Color(0xFF1565C0); else -> NInk },
            )
            Spacer(Modifier.width(10.dp))
            Text(it.time, fontSize = 14.sp, color = spec.accent, fontWeight = FontWeight.Bold, maxLines = 1)
            if (it.multiDay) {
                // 여러 날 일정: 기간 (11/26~11/28)
                Spacer(Modifier.width(8.dp))
                Text(it.span, fontSize = 13.sp, color = NSub, maxLines = 1)
            }
            if (today) {
                Spacer(Modifier.width(8.dp))
                Text("오늘", fontSize = 12.sp, color = spec.accent, fontWeight = FontWeight.Bold)
            }
        }
        Text(it.summary.ifBlank { "(제목 없음)" }, fontSize = 15.sp, color = NInk)
        if (it.location.isNotBlank()) Text("@" + it.location, fontSize = 12.sp, color = NSub)
    }
}

// ─────────────────────────────── 알림 방식 ───────────────────────────────

@Composable
private fun AlertDialogFor(spec: CalSpec, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val src = spec.src
    var a by remember { mutableStateOf(src.alert(context)) }
    fun update(n: AlertSetting) {
        a = n
        src.saveAlert(context, n)
    }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        update(a.copy(soundUri = uri.toString(), soundName = queryDisplayName(context, uri), sound = true))
    }
    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("${src.label} 알림 방식")
            AlertRow(
                label = "일정 알림", a = a, onChange = ::update,
                onPickSound = { pickSound.launch(arrayOf("audio/*")) }, accent = spec.accent,
                testText = "일정 ${a.minutesBefore}분 전 · ${src.label} 알림 테스트",
            )
            Text(
                "동기화한 일정의 시작 시각 몇 분 전에 알립니다 (앱이 꺼져 있어도). 종일 일정은 그날 오전 9시에, " +
                    "여러 날 일정은 시작하는 날에만 알립니다. 일정이 바뀌면 [다운로드 동기화] 를 다시 하거나 자동 동기화를 켜 두세요.",
                fontSize = 12.sp, color = NSub,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("닫기", fontSize = 16.sp) }
            }
        }
    }
}

// ─────────────────────────────── 일정표 앱 ───────────────────────────────

/** 앱 실행. 설치되어 있지 않으면 false. */
private fun openApp(context: android.content.Context, pkg: String): Boolean {
    val i = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    return runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/** 폰의 기본 캘린더 앱 실행 (삼성 캘린더·구글 캘린더 등). 없으면 false. */
private fun openCalendarApp(context: android.content.Context): Boolean = runCatching {
    context.startActivity(
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}.isSuccess

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** 일정표 앱이 없을 때: 설치 안내 + 구글 플레이 주소 (누르면 열림). */
@Composable
private fun AppInstallDialog(spec: CalSpec, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val openPlay = { openUrl(context, spec.playUrl) }
    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Title(spec.appName)
            Text("${spec.appName}: 이 폰에 설치되어 있지 않습니다.\n구글 플레이에서 설치하세요.", fontSize = 16.sp, color = NInk)
            Text(
                spec.playUrl, fontSize = 14.sp, color = Color(0xFF1565C0),
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(onClick = openPlay),
            )
            Button(
                onClick = openPlay,
                colors = ButtonDefaults.buttonColors(containerColor = spec.fill, contentColor = spec.onFill),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("구글 플레이에서 설치", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onDismiss) { Text("닫기", fontSize = 16.sp, maxLines = 1) }
        }
    }
}

// ─────────────────────────────── 자동 동기화 ───────────────────────────────

/** 자동 동기화 간격 (분). 0 = 끔. 시스템 주기 작업은 15분보다 짧게 할 수 없음. */
private val AUTO_MINUTES = listOf(0, 15, 30, 60, 180, 360, 720, 1440)

private fun intervalText(m: Int) = when {
    m == 0 -> "끔"
    m < 60 -> "${m}분"
    else -> "${m / 60}시간"
}

/**
 * "자동 동기화"  [끔] [15분] [30분] [1시간] [3시간] [6시간] [12시간] [24시간] + 마지막 자동 동기화 결과.
 * 저장된 로그인 정보로, 인터넷이 연결돼 있을 때 정한 간격마다 (앱이 꺼져 있어도).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoSyncRow(spec: CalSpec) {
    val context = LocalContext.current
    val src = spec.src
    val minutes = remember(src.version) { src.autoMinutes(context) }
    val last = remember(src.version) { src.lastAutoMessage(context) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("자동 동기화", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NInk)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AUTO_MINUTES.forEach { m ->
                val selected = m == minutes
                FilterChip(
                    selected = selected,
                    onClick = { src.setAutoMinutes(context, m) },
                    label = { Text(intervalText(m), fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = spec.fill, selectedLabelColor = spec.onFill,
                    ),
                )
            }
        }
        if (spec.briefLink == null) Text(
            if (minutes == 0) "끄면 [동기화] 를 누를 때만 받습니다."
            else "${intervalText(minutes)}마다 저장된 ${src.loginWhat}로 받습니다 (" +
                (if (!src.needsNetwork) "인터넷 없이 폰 안에서" else "인터넷이 연결돼 있을 때") +
                ", 앱이 꺼져 있어도). " +
                "일정이 바뀌었거나 ${src.loginWhat}가 맞지 않을 때만 알림을 보냅니다. 실패하면 잠시 뒤 다시 시도합니다. " +
                "시스템이 배터리를 아끼려고 몇 분 늦추거나, 화면이 꺼진 절전 중에는 더 늦출 수 있습니다.",
            fontSize = 12.sp, color = NSub,
        )
        last?.let { Text(it, fontSize = 13.sp, color = if ("실패" in it || "못 함" in it) NRed else spec.accent) }
    }
}

/** [복사/붙여넣기]하세요 강조 색 (주황 글자 + 연한 주황 바탕). */
private val PasteEmphasis = Color(0xFFE65100)
private val PasteEmphasisBg = Color(0xFFFFF3E0)
/** iCal 주소 받는 순서 안내 (빨간색). */
private val IcalStepsRed = Color(0xFFD32F2F)

/**
 * 동기화 팝업 (하나): 받는 동안은 돌아가는 원 + "일정 받는 중… 12 / 340",
 * 끝나면 같은 팝업에 결과 ("동기화 완료: 일정 120건" / 빨간 "동기화 실패: …") + [확인].
 * 저절로 닫히지 않고 [확인] 으로만 닫힘 (바깥 누르기·뒤로 버튼으로도 안 닫힘). 받는 동안은 [확인] 없음.
 */
@Composable
private fun SyncProgressDialog(spec: CalSpec, progress: String?, result: String?, onOk: () -> Unit) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = false)) {
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White, contentColor = NInk) {
            Column(
                Modifier.padding(24.dp).widthIn(min = 260.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("${spec.src.menuTitle} 동기화", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = NInk)
                if (progress != null) {
                    androidx.compose.material3.CircularProgressIndicator(color = spec.accent, strokeWidth = 4.dp)
                    Text(progress, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = spec.accent)
                } else {
                    val msg = result ?: "동기화가 끝났습니다"
                    Text(msg, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (msg.startsWith("동기화 실패")) NRed else spec.accent)
                    Button(
                        onClick = onOk,
                        colors = ButtonDefaults.buttonColors(containerColor = spec.fill, contentColor = spec.onFill),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("확인", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/**
 * 폰 캘린더: [캘린더 읽기 허용] (권한이 없을 때) / 읽을 캘린더 체크 목록 (색 · 이름 · 계정) / 안내.
 * [tick] = 권한 허용·체크를 바꿀 때마다 늘림 → 목록을 다시 읽음. [onChanged] = 바뀜 알림.
 */
@Composable
private fun PhoneLogin(spec: CalSpec, tick: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    val granted = remember(tick) { PhoneCal.hasPermission(context) }
    Text(
        "폰에 이미 들어 있는 캘린더(폰에 로그인한 구글 계정의 구글 캘린더, 삼성 캘린더, 폰 설정에 추가한 네이버 계정 등)의 일정을 " +
            "주소·비밀번호 없이 바로 읽습니다. 읽기만 하고 고치지 않습니다. 인터넷도 쓰지 않습니다 (폰이 이미 동기화해 둔 것을 읽음).",
        fontSize = 13.sp, color = NSub,
    )
    if (!granted) {
        Button(
            onClick = { askPermission.launch(android.Manifest.permission.READ_CALENDAR) },
            colors = ButtonDefaults.buttonColors(containerColor = spec.fill, contentColor = spec.onFill),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("캘린더 읽기 허용", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Text("허용하지 않으면 읽을 수 없습니다. 거부했다면 폰 설정 → 애플리케이션 → 이 앱 → 권한 → 캘린더 에서 허용하세요.", fontSize = 12.sp, color = NSub)
        return
    }
    val cals = remember(tick) { PhoneCal.calendars(context) }
    val selected = remember(tick) { PhoneCal.selectedIds(context, cals) }
    Text("읽을 캘린더", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NInk)
    if (cals.isEmpty()) {
        Text("폰에 캘린더가 없습니다. 폰 설정 → 계정 에서 구글 계정 등을 추가하고 캘린더 동기화를 켜세요.", fontSize = 13.sp, color = NRed)
        return
    }
    cals.forEach { cal ->
        val on = cal.id in selected
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                PhoneCal.setSelected(context, if (on) selected - cal.id else selected + cal.id)
                onChanged()
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Checkbox(
                checked = on, onCheckedChange = null,
                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = spec.fill, checkmarkColor = spec.onFill),
                modifier = Modifier.padding(8.dp),
            )
            androidx.compose.foundation.layout.Box(
                Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(cal.color or 0xFF000000.toInt())),
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(cal.name.ifBlank { "(이름 없음)" }, fontSize = 15.sp, color = NInk)
                if (cal.account.isNotBlank() && cal.account != cal.name) Text(cal.account, fontSize = 12.sp, color = NSub)
            }
        }
    }
}
