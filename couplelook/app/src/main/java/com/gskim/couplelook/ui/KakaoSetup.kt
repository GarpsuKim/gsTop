package com.gskim.couplelook.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.gskim.couplelook.R
import com.gskim.couplelook.auto.Kakao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 사용자 등록 창의 [카카오톡]: [카카오톡으로 로그인] → 확인 번호 6자리를 카카오톡 "나와의 채팅" 으로 받음 → 그 번호를 넣어 [확인]
 * → 같으면 로그인 끝 (✓ 카카오 로그인됨 · [시험 전송] · [로그아웃]). 키를 넣을 필요 없음 (카카오 공식 SDK).
 * 번호를 맞히기 전에는 카카오톡으로 보내지 않음.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KakaoSetup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var linked by remember { mutableStateOf(Kakao.linked(context)) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // 보낸 확인 번호 (화면에만 둠). null 이 아니면 번호 입력 칸을 보여 줌
    var code by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var debug by remember { mutableStateOf(Kakao.debugSwitch(context)) }

    fun sendCode() {
        busy = true
        status = null
        typed = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Kakao.sendCode(context.applicationContext) } }
            busy = false
            r.onSuccess { code = it; status = context.getString(R.string.kakao_code_sent) }
                .onFailure { code = null; status = it.message ?: it.toString() }
        }
    }

    Text(stringResource(R.string.kakao_title), style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(24.dp)) // 제목 뒤 빈 줄 하나
    if (!Kakao.available) {
        Text(stringResource(R.string.kakao_no_key), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Text(stringResource(R.string.kakao_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        stringResource(
            when {
                linked -> R.string.kakao_linked
                code != null -> R.string.kakao_need_code
                else -> R.string.kakao_not_linked
            },
        ),
        fontSize = 13.sp, fontWeight = FontWeight.Bold,
        color = if (linked) Color(0xFF66BB6A) else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when {
        linked -> Column {
        // 앱 개발 디버깅 정보 전송 (텔레그램과 같은 내용, 메인 화면이 나올 때). 바꾸면 바로 저장
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("앱 개발 디버깅 정보 전송", style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.kakao_debug_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = debug, onCheckedChange = { debug = it; Kakao.setDebug(context, it) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    status = null
                    scope.launch {
                        status = withContext(Dispatchers.IO) { Kakao.sendTest(context.applicationContext) }
                        busy = false
                    }
                },
            ) { Text(stringResource(R.string.kakao_test)) }
            OutlinedButton(
                enabled = !busy,
                onClick = { Kakao.logout(context) { linked = false; code = null; status = null } },
            ) { Text(stringResource(R.string.kakao_logout)) }
        }
        }
        code != null -> {
            OutlinedTextField(
                value = typed,
                onValueChange = { v -> typed = v.filter { it.isDigit() }.take(6) },
                label = { Text(stringResource(R.string.kakao_code_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    enabled = !busy && typed.length == 6,
                    onClick = {
                        if (typed == code) {
                            Kakao.markVerified(context)
                            linked = true
                            code = null
                            status = context.getString(R.string.kakao_login_ok)
                        } else {
                            typed = ""
                            status = context.getString(R.string.kakao_code_wrong)
                        }
                    },
                ) { Text(stringResource(R.string.kakao_code_ok)) }
                OutlinedButton(enabled = !busy, onClick = { sendCode() }) { Text(stringResource(R.string.kakao_code_resend)) }
                TextButton(
                    enabled = !busy,
                    onClick = { Kakao.logout(context) { code = null; status = null } },
                ) { Text(stringResource(R.string.cancel)) }
            }
        }
        else -> OutlinedButton(
            enabled = !busy,
            onClick = {
                if (Kakao.hasToken(context)) return@OutlinedButton sendCode() // 카카오 로그인은 됐고 번호만 남음
                busy = true
                status = null
                Kakao.login(context) { err ->
                    busy = false
                    if (err == null) sendCode() else status = err
                }
            },
        ) { Text(stringResource(R.string.kakao_login)) }
    }
    status?.let { Text(it, fontSize = 12.sp) }
}
