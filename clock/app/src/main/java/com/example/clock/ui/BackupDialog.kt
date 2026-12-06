package com.example.clock.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.clock.SettingsBackup

/**
 * [모드] → 설정 백업 · 복원 창.
 *  - [백업 파일 만들기]: 모든 설정을 일반 텍스트 파일(.txt)로 저장 (저장할 곳·이름은 시스템 파일 창에서 고름)
 *  - [백업 파일에서 복원]: 고른 파일을 읽어 확인 창 → [복원] → 설정을 바꾸고 앱을 다시 시작
 *  - ☐ 비밀번호·일정 주소도 넣기 (기본 꺼짐: 파일을 열면 그대로 보이므로)
 * 형식과 넣는 것·안 넣는 것은 [SettingsBackup].
 */
@Composable
fun BackupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var includeSecrets by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (문구, 실패인지)
    var pending by remember { mutableStateOf<SettingsBackup.Backup?>(null) }

    // 백업: 시스템 "파일 만들기" 창 (다운로드·내 파일·구글 드라이브 등 원하는 곳)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = SettingsBackup.export(context, includeSecrets)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            SettingsBackup.parse(text).count
        }.onSuccess { n ->
            message = "백업했습니다: ${queryDisplayName(context, uri)} (설정 ${n}개" +
                (if (includeSecrets) ", 비밀번호·일정 주소 포함)" else ")") to false
        }.onFailure {
            message = "백업하지 못했습니다: ${it.message ?: it.javaClass.simpleName}" to true
        }
    }

    // 복원: 시스템 "파일 열기" 창 → 읽어서 확인 창
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            require(bytes.size <= 5_000_000) { "파일이 너무 큽니다 (시계 설정 백업 파일이 아닌 것 같습니다)" }
            SettingsBackup.parse(String(bytes, Charsets.UTF_8))
        }.onSuccess {
            message = null
            pending = it
        }.onFailure {
            message = "복원하지 못했습니다: ${it.message ?: it.javaClass.simpleName}" to true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        title = { Text("설정 백업 · 복원") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 가로 화면에서도 버튼이 바로 보이게: 비밀 넣기(백업 옵션) → 버튼 → 결과 → 설명 순서
                Row(
                    Modifier.fillMaxWidth().clickable { includeSecrets = !includeSecrets },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = includeSecrets, onCheckedChange = { includeSecrets = it })
                    Column {
                        Text("네이버 비밀번호 · 구글·카카오·아웃룩 일정 주소 · 텔레그램 봇 토큰도 넣기", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "파일을 열면 그대로 보이니 남에게 보내지 마세요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(modifier = Modifier.fillMaxWidth(), onClick = { save.launch(SettingsBackup.suggestedFileName()) }) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("백업 파일 만들기", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    // .txt 가 기기에 따라 text/plain 이 아닌 종류로 보일 수 있어 넓게
                    onClick = { open.launch(arrayOf("text/plain", "text/*", "application/octet-stream")) },
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("백업 파일에서 복원", fontWeight = FontWeight.Bold)
                }
                message?.let { (text, failed) ->
                    Text(
                        text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        color = if (failed) Color(0xFFFF6E6E) else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    "모든 설정(시계 화면, 시보, 약 먹을 시간, 시간표, 기념일, 자동 기능, 일정표의 알림·자동 동기화, " +
                        "사용자 등록, 블루투스 기기·도난 방지, 차량·Wi-Fi 기록 설정, NFC칩·USIM 등록, 고정한 앱, 위젯 색)을 " +
                        "일반 텍스트 파일 하나로 저장하고, 그 파일로 되돌립니다. " +
                        "폰을 바꾸거나 앱을 다시 설치할 때 쓰세요. 파일은 메모장으로 열어 볼 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "들어가지 않는 것: 배경 사진·동영상 파일, 받아 둔 일정 (복원한 뒤 다시 동기화하세요), " +
                        "주차 기록·Wi-Fi 접속 기록·NFC칩/USIM 사용 내역, 카카오톡 로그인 (복원한 뒤 다시 로그인하세요).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )

    // 복원 확인: 무엇이 바뀌는지 보여 주고 [복원] 을 눌러야 바꿈
    pending?.let { b ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("이 백업으로 복원할까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        (b.created?.let { "만든 때: $it\n" } ?: "") +
                            "설정 ${b.count}개 · 묶음 ${b.sections.size}개\n" +
                            "비밀번호·일정 주소: " + (if (b.hasSecrets) "들어 있음 (지금 것을 바꿈)" else "없음 (지금 것을 그대로 둠)"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "지금 설정이 이 파일의 값으로 바뀌고, 앱이 다시 시작됩니다. 되돌릴 수 없으니 필요하면 먼저 [백업 파일 만들기] 를 하세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    runCatching { SettingsBackup.apply(context, b) }
                        .onSuccess { context.findActivity()?.let { SettingsBackup.restartApp(it) } }
                        .onFailure { message = "복원하지 못했습니다: ${it.message ?: it.javaClass.simpleName}" to true }
                }) { Text("복원", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("취소") } },
        )
    }
}

/** 창(Dialog) 안의 Context 는 Activity 를 감싼 것일 수 있으므로 벗겨서 찾음. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
