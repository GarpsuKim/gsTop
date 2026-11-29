package com.example.clock.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.clock.schedule.DAY_NAMES
import com.example.clock.schedule.NaverCal
import com.example.clock.schedule.NaverItem
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** 네이버 일정표 창: "sync" / "alert" / "m-1" / "m0" / "m1" (지난 달 / 이번 달 / 다음 달), null = 닫힘. */
object NaverUi {
    var dialog by mutableStateOf<String?>(null)
}

private val NaverGreen = Color(0xFF03A94D)
private val NInk = Color(0xFF13293A)
private val NSub = Color(0xFF5D7180)

/** [시보·알람] 메뉴 오른쪽 값: 동기화한 일정 수, 아직이면 "끔". */
@Composable
fun naverValue(): String {
    val context = LocalContext.current
    val n = remember(NaverCal.version) { NaverCal.events(context).size }
    return when {
        NaverCal.progress != null -> "동기화 중"
        NaverCal.lastSync(context) == 0L -> "끔"
        else -> "${n}건"
    }
}

/** [네이버 일정표] 영역 팝업 항목들. */
@Composable
fun NaverMenuItems(close: () -> Unit) {
    listOf(
        Triple("다운로드 동기화", Icons.Filled.Sync, "sync"),
        Triple("지난 달 조회", Icons.AutoMirrored.Filled.NavigateBefore, "m-1"),
        Triple("이번 달 조회", Icons.Filled.Today, "m0"),
        Triple("다음 달 조회", Icons.AutoMirrored.Filled.NavigateNext, "m1"),
        Triple("알림 방식", Icons.Filled.Notifications, "alert"),
    ).forEach { (label, icon, key) ->
        DropdownMenuItem(
            text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = { close(); NaverUi.dialog = key },
        )
    }
}

/** 시계 화면이 띄우는 네이버 일정표 창들 (메뉴가 닫혀도 남도록). */
@Composable
fun NaverDialogs() {
    val d = NaverUi.dialog ?: return
    val dismiss = { NaverUi.dialog = null }
    when (d) {
        "sync" -> NaverSyncDialog(dismiss)
        "alert" -> NaverAlertDialog(dismiss)
        else -> NaverMonthDialog(d.removePrefix("m").toLongOrNull() ?: 0L, dismiss)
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
private fun NaverSyncDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var id by remember { mutableStateOf(NaverCal.savedId(context)) }
    var pw by remember { mutableStateOf(NaverCal.savedPw(context)) }
    var show by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    val busy = NaverCal.progress != null
    val count = remember(NaverCal.version) { NaverCal.events(context).size }
    val last = remember(NaverCal.version) { NaverCal.lastSync(context) }

    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("다운로드 동기화")
            OutlinedTextField(
                value = id, onValueChange = { id = it; saved = null }, singleLine = true,
                label = { Text("네이버 ID") }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            OutlinedTextField(
                value = pw, onValueChange = { pw = it; saved = null }, singleLine = true,
                label = { Text("비밀번호") }, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { show = !show }) {
                        Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
                    }
                },
            )
            Text(
                "2단계 인증을 쓰면 네이버 [보안설정 → 애플리케이션 비밀번호] 에서 만든 앱 비밀번호를 넣으세요. " +
                    "ID·비밀번호는 이 폰 안에만 저장됩니다.",
                fontSize = 12.sp, color = NSub,
            )
            Text(
                if (last == 0L) "아직 동기화하지 않았습니다"
                else "마지막 동기화: " + SimpleDateFormat("M월 d일 HH:mm", Locale.KOREAN).format(Date(last)) + " · 일정 ${count}건",
                fontSize = 14.sp, color = NInk,
            )
            (NaverCal.progress ?: saved ?: NaverCal.lastMessage)?.let {
                Text(it, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (it.startsWith("동기화 실패")) Color(0xFFD32F2F) else NaverGreen)
            }
            // [동기화] 는 가로 꽉 차게 (세로 화면·큰 글자에서도 버튼이 찌그러지지 않게), 그 아래 [저장] [닫기]
            Button(
                enabled = !busy && id.isNotBlank() && pw.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = NaverGreen),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    NaverCal.saveLogin(context, id, pw) // 동기화에 쓴 값도 저장
                    saved = null
                    NaverCal.sync(context, id, pw)
                },
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "동기화 중…" else "동기화", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                    NaverCal.saveLogin(context, id, pw)
                    saved = "저장했습니다"
                }) { Text("저장", fontSize = 16.sp, maxLines = 1) }
                OutlinedButton(modifier = Modifier.weight(1f), onClick = onDismiss) { Text("닫기", fontSize = 16.sp, maxLines = 1) }
            }
        }
    }
}

// ─────────────────────────────── 달 조회 ───────────────────────────────

@Composable
private fun NaverMonthDialog(offset: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val (first, list) = remember(NaverCal.version, offset) { NaverCal.month(context, offset) }
    val label = when (offset) { -1L -> "지난 달"; 0L -> "이번 달"; else -> "다음 달" }
    val today = LocalDate.now(NaverCal.KST)

    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("네이버 일정 · $label")
            Text("${first.year}년 ${first.monthValue}월 · ${list.size}건", fontSize = 15.sp, color = NSub)
            Column(
                Modifier.weight(1f, fill = false).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when {
                    NaverCal.lastSync(context) == 0L -> Text("아직 동기화하지 않았습니다. [다운로드 동기화] 를 먼저 하세요.", fontSize = 15.sp)
                    list.isEmpty() -> Text("이 달에는 일정이 없습니다.", fontSize = 15.sp)
                    else -> list.forEach { ItemRow(it, it.date == today) }
                }
            }
            ShareTextButton(NaverGreen) { shareText(context, "네이버 일정 ${first.year}년 ${first.monthValue}월", NaverCal.monthText(first, list)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("닫기", fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun ItemRow(it: NaverItem, today: Boolean) {
    val sunday = it.date.dayOfWeek.value == 7
    val saturday = it.date.dayOfWeek.value == 6
    // 1줄: 날짜(요일) 시각 / 2줄: 제목 / 3줄: @장소  (큰 글자 설정에서도 칸이 찌그러지지 않게)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (today) Color(0xFFE6F6EC) else Color(0xFFF4F6F8))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${it.date.monthValue}/${it.date.dayOfMonth} (${DAY_NAMES[it.date.dayOfWeek.value % 7]})",
                fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = when { sunday -> Color(0xFFD32F2F); saturday -> Color(0xFF1565C0); else -> NInk },
            )
            Spacer(Modifier.width(10.dp))
            Text(it.time, fontSize = 14.sp, color = NaverGreen, fontWeight = FontWeight.Bold, maxLines = 1)
            if (today) {
                Spacer(Modifier.width(8.dp))
                Text("오늘", fontSize = 12.sp, color = NaverGreen, fontWeight = FontWeight.Bold)
            }
        }
        Text(it.summary.ifBlank { "(제목 없음)" }, fontSize = 15.sp, color = NInk)
        if (it.location.isNotBlank()) Text("@" + it.location, fontSize = 12.sp, color = NSub)
    }
}

// ─────────────────────────────── 알림 방식 ───────────────────────────────

@Composable
private fun NaverAlertDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var a by remember { mutableStateOf(NaverCal.alert(context)) }
    fun update(n: com.example.clock.schedule.AlertSetting) {
        a = n
        NaverCal.saveAlert(context, n)
    }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        update(a.copy(soundUri = uri.toString(), soundName = queryDisplayName(context, uri), sound = true))
    }
    LightBox(onDismiss) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("네이버 일정 알림 방식")
            AlertRow(
                label = "일정 알림", a = a, onChange = ::update,
                onPickSound = { pickSound.launch(arrayOf("audio/*")) }, accent = NaverGreen,
                testText = "일정 ${a.minutesBefore}분 전 · 네이버 일정 알림 테스트",
            )
            Text(
                "동기화한 일정의 시작 시각 몇 분 전에 알립니다 (앱이 꺼져 있어도). 종일 일정은 그날 오전 9시에 알립니다. " +
                    "일정이 바뀌면 [다운로드 동기화] 를 다시 하세요.",
                fontSize = 12.sp, color = NSub,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("닫기", fontSize = 16.sp) }
            }
        }
    }
}
