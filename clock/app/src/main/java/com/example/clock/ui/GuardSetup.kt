package com.example.clock.ui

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
import com.example.clock.R
import com.example.clock.auto.BtGuard
import com.example.clock.auto.BtKind
import com.example.clock.auto.ConnectAction
import com.example.clock.auto.GuardDevice
import com.example.clock.auto.GuardSettings
import com.example.clock.auto.Kakao
import com.example.clock.auto.hasBluetoothPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "10초" · "1분" · "60분". */
@Composable
fun thresholdText(sec: Int): String =
    if (sec < 60) stringResource(R.string.guard_sec, sec) else stringResource(R.string.guard_min, sec / 60)

// ─────────────────────────────── 블루투스 기기 · 도난 방지 ───────────────────────────────

/**
 * 사용자 등록 창의 [블루투스 기기] (최대 10개) 와 [도난 후속 처리]. 바꾸는 즉시 저장 ([BtGuard.save]).
 */
@Composable
fun GuardSetup() {
    val context = LocalContext.current
    var s by remember { mutableStateOf(BtGuard.load(context)) }
    fun update(n: GuardSettings) {
        s = n
        BtGuard.save(context, n)
    }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) } // 주소
    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) picking = true
    }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val tick = BtGuard.version // 연결·끊김이 바뀌면 다시 그림

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.guard_devices_title, s.devices.size, BtGuard.MAX_DEVICES),
            style = MaterialTheme.typography.labelLarge,
        )
    }
    Spacer(Modifier.height(24.dp)) // 제목 뒤 빈 줄 하나
    Text(stringResource(R.string.guard_devices_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    s.devices.forEach { d ->
        Column(
            Modifier.fillMaxWidth().clickable { editing = d.address }.padding(vertical = 6.dp),
        ) {
            Text(
                "${stringResource(d.kind.label)} · ${d.name}",
                fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            val connected = BtGuard.isConnected(context, d.address)
            Text(
                buildString {
                    append(if (connected) "🔵 " + stringResource(R.string.guard_connected) else "⚪ " + stringResource(R.string.guard_disconnected))
                    append(" · ")
                    append(
                        if (d.guard) stringResource(R.string.guard_on_short, thresholdText(d.thresholdSec))
                        else stringResource(R.string.guard_off_short),
                    )
                    if (d.action != ConnectAction.None) append(" · ").append(stringResource(d.action.label))
                },
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    TextButton(
        enabled = s.devices.size < BtGuard.MAX_DEVICES,
        onClick = {
            if (!hasBluetoothPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                picking = true
            }
        },
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.guard_add_device))
    }

    // ── 도난 후속 처리 ──
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.guard_followup_title), style = MaterialTheme.typography.labelLarge)
    }
    Text(stringResource(R.string.guard_followup_hint), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    CheckRow(stringResource(R.string.guard_follow_alarm), s.alarm) { update(s.copy(alarm = it)) }
    CheckRow(stringResource(R.string.guard_follow_email), false, enabled = false) {}
    CheckRow(stringResource(R.string.guard_follow_telegram), s.telegram) { update(s.copy(telegram = it)) }
    CheckRow(stringResource(R.string.guard_follow_kakao), s.kakao) { update(s.copy(kakao = it)) }
    OutlinedButton(
        enabled = !testing,
        onClick = {
            testing = true
            testResult = null
            BtGuard.respond(context, test = true, onResult = { testResult = it; testing = false })
        },
    ) { Text(stringResource(if (testing) R.string.guard_testing else R.string.guard_test)) }
    testResult?.let { Text(it, fontSize = 12.sp) }

    if (picking) {
        BluetoothPicker(
            onPick = { address, name ->
                picking = false
                if (s.devices.none { it.address.equals(address, ignoreCase = true) }) {
                    update(s.copy(devices = s.devices + GuardDevice(address = address, name = name)))
                }
                editing = address
            },
            onDismiss = { picking = false },
        )
    }
    editing?.let { addr ->
        val d = s.devices.firstOrNull { it.address == addr }
        if (d == null) {
            editing = null
        } else {
            GuardDeviceDialog(
                device = d,
                onSave = { nd -> update(s.copy(devices = s.devices.map { if (it.address == addr) nd else it })); editing = null },
                onDelete = { update(s.copy(devices = s.devices.filterNot { it.address == addr })); editing = null },
                onDismiss = { editing = null },
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
        Text(label, fontSize = 14.sp, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 기기 하나 설정: 종류 · 도난 방지 적용 · 도난 기준 시간 · 연결 때 동작 (앱 / 음악 / 동영상). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuardDeviceDialog(
    device: GuardDevice,
    onSave: (GuardDevice) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var d by remember { mutableStateOf(device) }
    var pickApp by remember { mutableStateOf(false) }
    var thresholdOpen by remember { mutableStateOf(false) }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uris.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        val first = queryDisplayName(context, uris.first())
        val name = if (uris.size > 1) context.getString(R.string.auto_music_many, first, uris.size - 1) else first
        d = d.copy(media = uris.map { it.toString() }, mediaName = name)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Bluetooth, contentDescription = null) },
        title = { Text(d.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(d.address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.guard_kind), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BtKind.entries.forEach { k ->
                        FilterChip(selected = d.kind == k, onClick = { d = d.copy(kind = k) }, label = { Text(stringResource(k.label)) })
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.guard_apply), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.guard_apply_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = d.guard, onCheckedChange = { d = d.copy(guard = it) })
                }
                if (d.guard) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.guard_threshold), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Column {
                            TextButton(onClick = { thresholdOpen = true }) { Text(thresholdText(d.thresholdSec) + " ▾") }
                            DropdownMenu(expanded = thresholdOpen, onDismissRequest = { thresholdOpen = false }) {
                                BtGuard.THRESHOLDS.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text((if (t == d.thresholdSec) "✓ " else "") + thresholdText(t)) },
                                        onClick = { d = d.copy(thresholdSec = t); thresholdOpen = false },
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.guard_on_connect), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConnectAction.entries.forEach { a ->
                        FilterChip(
                            selected = d.action == a,
                            onClick = {
                                // 음악 ↔ 동영상을 바꾸면 고른 파일은 지움 (종류가 다름)
                                val keepMedia = (a == d.action)
                                d = d.copy(action = a, media = if (keepMedia) d.media else emptyList(), mediaName = if (keepMedia) d.mediaName else "")
                            },
                            label = { Text(stringResource(a.label)) },
                        )
                    }
                }
                when (d.action) {
                    ConnectAction.None -> Unit
                    ConnectAction.App -> TextButton(onClick = { pickApp = true }) {
                        Text(d.appLabel.ifBlank { stringResource(R.string.guard_pick_app) })
                    }
                    ConnectAction.Music, ConnectAction.Video -> TextButton(
                        onClick = { pickMedia.launch(arrayOf(if (d.action == ConnectAction.Music) "audio/*" else "video/*")) },
                    ) {
                        Text(
                            d.mediaName.ifBlank {
                                stringResource(if (d.action == ConnectAction.Music) R.string.guard_pick_music else R.string.guard_pick_video)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.guard_delete), color = Color(0xFFFF6E6E))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(d) }) { Text(stringResource(R.string.user_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickApp) {
        AppPicker(
            onPick = { cn, label -> d = d.copy(app = cn, appLabel = label); pickApp = false },
            onDismiss = { pickApp = false },
        )
    }
}

// ─────────────────────────────── 카카오톡 나에게 보내기 ───────────────────────────────

/**
 * 사용자 등록 창의 [카카오톡]: [카카오톡으로 로그인] → 확인 번호 6자리를 카카오톡 "나와의 채팅" 으로 받음 → 그 번호를 넣어 [확인]
 * → 같으면 로그인 끝 (✓ 카카오 로그인됨 · [시험 전송] · [로그아웃]). 키를 넣을 필요 없음 (카카오 공식 SDK).
 * 번호를 맞히기 전에는 도난 알림을 카카오톡으로 보내지 않음.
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
