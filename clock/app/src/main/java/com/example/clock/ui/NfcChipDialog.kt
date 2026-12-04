package com.example.clock.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.clock.auto.NfcChip
import com.example.clock.auto.NfcChipEntry
import com.example.clock.auto.NfcChipDispatch
import com.example.clock.auto.NfcChipUi
import com.example.clock.auto.TagKind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow

/*
 * [🏷 NFC칩 ▾] · [💳 USIM ▾] 의 창 두 개: 등록 ([NfcChipRegisterDialog]) · 사용 내역 조회 ([NfcChipHistoryDialog]).
 * 두 메뉴가 같은 창을 쓰고 [TagKind] 로 이름·안내만 다름.
 */

private val TagKind.icon: ImageVector get() = if (this == TagKind.Card) Icons.Filled.CreditCard else Icons.Filled.Nfc
/** 항목 하나를 부르는 말 (NFC칩 / 카드). */
private val TagKind.unit: String get() = if (this == TagKind.Card) "카드" else "NFC칩"
/** [unit] 뒤의 조사: 카드가·카드를 / NFC칩이·NFC칩을. */
private val TagKind.iga: String get() = if (this == TagKind.Card) "가" else "이"
private val TagKind.eulreul: String get() = if (this == TagKind.Card) "를" else "을"

/** 등록 창의 단계: 목록 → (새 NFC칩) 태그 기다리기 → 이름·앱 정하기. */
private sealed interface RegStep {
    data object List : RegStep
    data object Scan : RegStep
    data class Edit(val entry: NfcChipEntry, val isNew: Boolean) : RegStep
}

/**
 * NFC칩 등록 창: 등록한 NFC칩 목록 (누르면 고치기·삭제) + [새 NFC칩 등록].
 * 새 NFC칩: 폰 뒷면을 NFC 스티커·카드에 대면 칩 고유 번호를 읽음 (최대 [NfcChip.MAX_CHIPS] 개)
 * → 이름 + 대면 실행할 앱 (고르지 않아도 됨) → [저장].
 */
@Composable
fun NfcChipRegisterDialog(kind: TagKind, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf<RegStep>(RegStep.List) }
    val chips = remember(NfcChip.version) { NfcChip.chips(context, kind) }
    // 설정 화면에서 돌아오면 NFC 켜짐을 다시 봄
    val nfcOn = remember(PermissionGuide.tick) { NfcChipDispatch.enabled(context) }

    when (val s = step) {
        RegStep.List -> AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(kind.icon, contentDescription = null) },
            title = { Text("${kind.title} 등록") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    NfcState(nfcOn)
                    if (chips.isEmpty()) {
                        Text("등록한 ${kind.unit}${kind.iga} 없습니다.", fontSize = 15.sp)
                    } else {
                        chips.forEach { chip ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { step = RegStep.Edit(chip, isNew = false) }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(chip.name.ifBlank { kind.unit }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                if (chip.memo.isNotBlank()) Text("📝 ${chip.memo}", fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (chip.app.isBlank()) "대면 실행할 앱: 없음" else "대면 실행할 앱: ${chip.appLabel}",
                                    fontSize = 13.sp,
                                )
                                Text(chip.label.ifBlank { "NFC 번호 ${chip.uid}" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                        }
                    }
                    Spacer(Modifier.padding(top = 8.dp))
                    val full = chips.size >= NfcChip.MAX_CHIPS
                    OutlinedButton(
                        onClick = { step = RegStep.Scan },
                        enabled = nfcOn == true && !full,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("새 ${kind.unit} 등록 (${chips.size} / ${NfcChip.MAX_CHIPS})")
                    }
                    if (full) Text("최대 ${NfcChip.MAX_CHIPS}개까지 등록할 수 있습니다. 쓰지 않는 ${kind.unit}${kind.eulreul} 삭제하면 새로 등록할 수 있습니다.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.padding(top = 8.dp))
                    Text(
                        (if (kind == TagKind.Card) "신용카드·체크카드·교통카드를 폰 뒷면에 대면 카드 칩의 카드 번호로 어느 카드인지 알아봅니다 " +
                            "(카드 번호는 저장하지 않고 끝 4자리만 보여 줌, 결제는 하지 않음). " else "") +
                            "등록한 ${kind.unit}에 폰을 대면 그 시각을 사용 내역에 남기고, 정해 둔 앱을 엽니다. " +
                            "폰 화면이 켜져 있고 잠금이 풀려 있어야 NFC 가 읽힙니다 (시계 앱이 꺼져 있어도 됨).",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        )

        RegStep.Scan -> {
            // 이 단계에 있는 동안만 읽은 태그를 기록·앱 실행 없이 이 창으로 받음
            DisposableEffect(Unit) {
                NfcChipUi.scanned = null
                NfcChipUi.scanError = null
                NfcChipUi.scanning = kind
                onDispose { NfcChipUi.scanning = null; NfcChipUi.reading = false }
            }
            val got = NfcChipUi.scanned
            LaunchedEffect(got) {
                if (got != null) {
                    NfcChipUi.scanned = null
                    val old = NfcChip.find(context, kind, got.uid)
                    step = RegStep.Edit(
                        old?.copy(label = got.label) ?: NfcChipEntry(got.uid, "${kind.unit} ${chips.size + 1}", label = got.label),
                        isNew = old == null,
                    )
                }
            }
            AlertDialog(
                onDismissRequest = { step = RegStep.List },
                icon = { Icon(kind.icon, contentDescription = null) },
                title = { Text(if (kind == TagKind.Card) "카드를 폰 뒷면에 대세요" else "NFC칩에 폰을 대세요") },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressIndicator()
                        Spacer(Modifier.padding(top = 12.dp))
                        Text(
                            when {
                                NfcChipUi.reading -> "카드를 읽는 중입니다. 떼지 마세요…"
                                kind == TagKind.Card ->
                                    "신용카드·체크카드·교통카드를 폰 뒷면(NFC 위치)에 붙이고 2~3초 기다리세요.\n\n" +
                                        "카드 번호는 저장하지 않습니다 (끝 4자리만 보여 줌). 결제는 하지 않습니다."
                                else ->
                                    "폰 뒷면(NFC 위치)을 NFC 스티커나 카드에 대세요.\n\n" +
                                        "도어락·교통카드 단말기처럼 폰을 읽는 기계는 등록할 수 없습니다."
                            },
                            fontSize = 14.sp,
                        )
                        NfcChipUi.scanError?.let {
                            Spacer(Modifier.padding(top = 8.dp))
                            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { step = RegStep.List }) { Text("취소") } },
            )
        }

        is RegStep.Edit -> {
            var name by remember(s) { mutableStateOf(s.entry.name) }
            var app by remember(s) { mutableStateOf(s.entry.app) }
            var appLabel by remember(s) { mutableStateOf(s.entry.appLabel) }
            var memo by remember(s) { mutableStateOf(s.entry.memo) }
            var picking by remember { mutableStateOf(false) }
            var confirmDelete by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { step = RegStep.List },
                icon = { Icon(kind.icon, contentDescription = null) },
                title = { Text(if (s.isNew) "새 ${kind.unit}" else "${kind.unit} 고치기") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(s.entry.label.ifBlank { "NFC 번호 ${s.entry.uid}" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.padding(top = 8.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(if (kind == TagKind.Card) "이름 (예: 회사 카드)" else "이름 (예: 우리 집 현관)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.padding(top = 8.dp))
                        OutlinedTextField(
                            value = memo,
                            onValueChange = { memo = it.take(500) },
                            label = { Text("메모") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.padding(top = 12.dp))
                        Text("대면 실행할 앱", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(if (app.isBlank()) "없음 (기록만 함)" else appLabel, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { picking = true }) {
                                Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("앱 고르기")
                            }
                            if (app.isNotBlank()) {
                                TextButton(onClick = { app = ""; appLabel = "" }) { Text("앱 없음") }
                            }
                        }
                        if (!s.isNew) {
                            Spacer(Modifier.padding(top = 8.dp))
                            TextButton(onClick = { confirmDelete = true }) {
                                Text("이 ${kind.unit} 삭제", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        NfcChip.put(context, kind, s.entry.copy(name = name.trim().ifBlank { kind.unit }, app = app, appLabel = appLabel, memo = memo.trim()))
                        step = RegStep.List
                    }) { Text("저장") }
                },
                dismissButton = { TextButton(onClick = { step = RegStep.List }) { Text("취소") } },
            )
            if (picking) {
                AutoAppPicker(
                    onPick = { component, label -> app = component; appLabel = label; picking = false },
                    onDismiss = { picking = false },
                )
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("${kind.unit} 삭제") },
                    text = { Text("${s.entry.name.ifBlank { kind.unit }} 을(를) 삭제할까요? (사용 내역은 남음)") },
                    confirmButton = {
                        TextButton(onClick = {
                            NfcChip.remove(context, kind, s.entry.uid)
                            confirmDelete = false
                            step = RegStep.List
                        }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
                )
            }
        }
    }
}

/** NFC 가 없거나 꺼져 있을 때 안내 (+ [NFC 설정 열기]). 켜져 있으면 아무것도 없음. */
@Composable
private fun NfcState(on: Boolean?) {
    val context = LocalContext.current
    when (on) {
        null -> Text("이 폰에는 NFC 가 없어 쓸 수 없습니다.", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        false -> Column {
            Text("NFC 가 꺼져 있습니다. 켜야 읽을 수 있습니다.", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                    .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }
            }) { Text("NFC 설정 열기") }
        }
        true -> return
    }
    Spacer(Modifier.padding(top = 8.dp))
}

/** 사용 내역 조회 창: 등록한 NFC칩·카드에 폰을 댄 시각, 최근 것부터 (그 항목의 메모 한 줄). [기록 지우기]. */
@Composable
fun NfcChipHistoryDialog(kind: TagKind, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uses = remember(NfcChip.version) { NfcChip.uses(context, kind).asReversed() }
    val memos = remember(NfcChip.version) { NfcChip.chips(context, kind).associate { it.uid to it.memo } }
    var confirmClear by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.History, contentDescription = null) },
        title = { Text("${kind.title} 사용 내역 (${uses.size}건)") },
        text = {
            if (uses.isEmpty()) {
                Text("아직 기록이 없습니다. 등록한 ${kind.unit}에 폰을 대면 그 시각이 여기에 남습니다.", fontSize = 15.sp)
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(uses) { u ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(NfcChip.timeText(u.time), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(u.name.ifBlank { kind.unit }, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            memos[u.uid]?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    "📝 $it", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        dismissButton = {
            if (uses.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("기록 지우기") }
        },
    )
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("기록 지우기") },
            text = { Text("${kind.title} 사용 내역 ${uses.size}건을 모두 지울까요?") },
            confirmButton = {
                TextButton(onClick = {
                    NfcChip.clearUses(context, kind)
                    confirmClear = false
                }) { Text("지우기", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
        )
    }
}
