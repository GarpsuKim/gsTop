package com.jwsft.couplelook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwsft.couplelook.R
import com.jwsft.couplelook.auto.Cctv
import com.jwsft.couplelook.auto.CctvCamera
import com.jwsft.couplelook.auto.CctvPhase
import com.jwsft.couplelook.auto.CctvUi
import kotlinx.coroutines.delay

/** CCTV [설정] 창: 탐지 개시 대기 시간 · 알람 통보 방법 · 탐지 후 알람 통보 대기 시간 · 카메라. [저장] 으로 저장. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CctvSettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var s by remember { mutableStateOf(Cctv.load(context)) }
    var showPw by remember { mutableStateOf(false) }
    val pwOk = s.password.length >= Cctv.MIN_PASSWORD
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cctv_settings_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // 종료 암호 (4자 이상, 자유 형식): [침입탐지 종료] 때 물음, 개시 안내 메시지에도 들어감
                Text(stringResource(R.string.cctv_password), fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = s.password,
                    onValueChange = { s = s.copy(password = it.take(40).replace("\n", "")) },
                    singleLine = true,
                    isError = !pwOk,
                    visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPw = !showPw }) {
                            Text(stringResource(if (showPw) R.string.cctv_password_hide else R.string.cctv_password_show))
                        }
                    },
                    supportingText = { Text(stringResource(R.string.cctv_password_desc, Cctv.MIN_PASSWORD)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.cctv_start_delay), fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.cctv_start_delay_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DelayChips(s.startDelay) { s = s.copy(startDelay = it) }

                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.cctv_alert_methods), fontWeight = FontWeight.Bold)
                CctvCheck(stringResource(R.string.cctv_alert_alarm), s.alarm) { s = s.copy(alarm = it) }
                CctvCheck(stringResource(R.string.cctv_alert_telegram), s.telegram) { s = s.copy(telegram = it) }
                CctvCheck(stringResource(R.string.cctv_alert_kakao), s.kakao) { s = s.copy(kakao = it) }
                CctvCheck(stringResource(R.string.cctv_alert_email), false, enabled = false) {}

                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.cctv_alert_delay), fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.cctv_alert_delay_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DelayChips(s.alertDelay) { s = s.copy(alertDelay = it) }

                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.cctv_camera), fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CctvCamera.entries.forEach { c ->
                        FilterChip(selected = s.camera == c, onClick = { s = s.copy(camera = c) }, label = { Text(c.label) })
                    }
                }

                Spacer(Modifier.height(8.dp))
                CctvCheck(stringResource(R.string.cctv_pin), s.pin) { s = s.copy(pin = it) }
                Text(
                    stringResource(R.string.cctv_pin_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.cctv_note, Cctv.VIDEO_SECONDS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!pwOk) {
                    android.widget.Toast.makeText(
                        context, context.getString(R.string.cctv_password_short, Cctv.MIN_PASSWORD), android.widget.Toast.LENGTH_LONG,
                    ).show()
                    return@TextButton
                }
                Cctv.save(context, s)
                onDismiss()
            }) { Text(stringResource(R.string.user_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * [침입탐지 종료] 암호 창: 맞으면 종료, 틀리면 "암호가 틀렸습니다" 를 보이고 침입탐지는 그대로 계속.
 */
@Composable
fun CctvStopDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    // 그 사이에 다른 곳에서 끝났으면 닫음
    if (CctvUi.phase == CctvPhase.Idle) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cctv_stop)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cctv_stop_ask))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.replace("\n", ""); wrong = false },
                    singleLine = true,
                    isError = wrong,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = if (wrong) {
                        { Text(stringResource(R.string.cctv_stop_wrong)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (Cctv.passwordOk(context, typed)) {
                    Cctv.stop(context)
                    onDismiss()
                } else {
                    // 틀림: 침입탐지는 계속, 다시 넣을 수 있게 칸만 비움
                    wrong = true
                    typed = ""
                    android.util.Log.w(Cctv.TAG, "종료 암호 틀림 → 계속 진행")
                }
            }) { Text(stringResource(R.string.cctv_stop_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * 화면 고정 ([CctvSettings.pin]): 감시를 시작하면 안드로이드 "앱 고정" 으로 시계 화면을 고정 (홈·최근 앱으로 못 나감),
 * 끝나면 풀어 줌. 폰 설정의 "앱 고정" 이 꺼져 있으면 안드로이드가 먼저 켜라고 안내할 수 있음.
 */
@Composable
fun CctvScreenPin() {
    val context = LocalContext.current
    val phase = CctvUi.phase
    var pinned by remember { mutableStateOf(false) }
    LaunchedEffect(phase) {
        val activity = context.findActivity() ?: return@LaunchedEffect
        if (phase != CctvPhase.Idle && !pinned && Cctv.load(context).pin) {
            pinned = runCatching { activity.startLockTask() }
                .onFailure { android.util.Log.w(Cctv.TAG, "화면 고정 실패", it) }.isSuccess
        } else if (phase == CctvPhase.Idle && pinned) {
            runCatching { activity.stopLockTask() }
            pinned = false
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DelayChips(value: Int, onChange: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Cctv.DELAYS.forEach { d ->
            FilterChip(selected = value == d, onClick = { onChange(d) }, label = { Text("$d") })
        }
    }
}

@Composable
private fun CctvCheck(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
        Text(
            label,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 시계 화면 위의 CCTV 상태:
 *  - 대기 중 / 작동 중 / 알람 처리 중 → 위쪽 가운데 작은 표시
 *  - 탐지 발견 → 화면 가득 큰 글씨 "침입 탐지 발견. 알람 준비중" + 남은 초 + [침입탐지 종료]
 */
@Composable
fun BoxScope.CctvOverlay() {
    val context = LocalContext.current
    val phase = CctvUi.phase
    if (phase == CctvPhase.Idle) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(phase, CctvUi.until) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val left = ((CctvUi.until - now + 999) / 1000).toInt().coerceAtLeast(0)
    if (phase == CctvPhase.Detected) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xE6B71C1C))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    stringResource(R.string.cctv_big),
                    color = Color.White,
                    fontSize = 44.sp,
                    lineHeight = 54.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(if (CctvUi.messaged) R.string.cctv_big_count else R.string.cctv_big_count_nomsg, left),
                    color = Color.White,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = { CctvUi.askStop = true }, // 종료 암호를 물음
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFFB71C1C)),
                ) {
                    Text(stringResource(R.string.cctv_stop), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                }
            }
        }
    } else {
        val text = when (phase) {
            CctvPhase.Arming -> stringResource(R.string.cctv_pill_arming, left)
            CctvPhase.Alarm -> stringResource(R.string.cctv_pill_alarm)
            else -> stringResource(R.string.cctv_pill_watching)
        }
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 4.dp)
                .background(Color(0xCCB71C1C), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}
