package com.gskim.couplelook.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gskim.couplelook.R

/**
 * 슬라이드쇼 전용 상세 메뉴 (사진 여러 장 배경이 나오는 동안, 기존 메뉴와 따로 노는 임시 메뉴).
 *  - 위쪽 판: 지금 사진 (번호/장수 · 이름) · 화면 전환 효과 · 전환 속도 (1초 ~ 30분) · 무한 반복 On/Off
 *  - 아래쪽 판: 사진 순서 슬라이더 (끌어서 놓으면 그 사진으로) · 후진 / 일시멈춤·play / 전진
 * 두 판 사이의 빈 화면을 누르면 (ClockScreen 에서) 이 메뉴를 닫고 기존 전체 메뉴로.
 */
@Composable
fun BoxScope.SlideshowControlPanel(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    onClose: () -> Unit,
    onSend: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    fun toast(res: Int) = Toast.makeText(context, context.getString(res), Toast.LENGTH_SHORT).show()
    val panel = Modifier
        .padding(8.dp)
        .widthIn(max = if (landscape) 760.dp else 640.dp)
        .fillMaxWidth()
        .background(Color(0xF21E1E1E), RoundedCornerShape(16.dp))
        .pointerInput(Unit) { detectTapGestures { } }
        .padding(horizontal = 12.dp, vertical = 6.dp)

    val count = SlideshowUi.count
    val index = BackgroundStore.shownIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
    val names by produceState(emptyList<String>(), settings.backgroundVersion) {
        value = BackgroundStore.names(context)
    }

    // ───── 위쪽 ─────
    val title = "${index + 1}/$count  " + names.getOrElse(index) { "" }
    val titleText: @Composable (Modifier) -> Unit = { m ->
        Text(title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)
    }
    val effectPick: @Composable () -> Unit = {
        PickButton(
            icon = Icons.Filled.AutoAwesome,
            text = stringResource(settings.slideEffect.label),
            items = SlideEffect.entries.map { stringResource(it.label) },
            selected = SlideEffect.entries.indexOf(settings.slideEffect),
        ) { onSettingsChange(settings.copy(slideEffect = SlideEffect.entries[it])) }
    }
    val intervalPick: @Composable () -> Unit = {
        PickButton(
            icon = Icons.Filled.Timer,
            text = secondsText(settings.slideSeconds),
            items = SLIDE_SECONDS.map { secondsText(it) },
            selected = SLIDE_SECONDS.indexOf(settings.slideSeconds),
        ) { onSettingsChange(settings.copy(slideSeconds = SLIDE_SECONDS[it])) }
    }
    val repeatButton: @Composable () -> Unit = {
        FilledIconToggleButton(checked = settings.imageRepeat, onCheckedChange = {
            onSettingsChange(settings.copy(imageRepeat = it))
            toast(if (it) R.string.ss_repeat_on else R.string.ss_repeat_off)
        }) { Icon(Icons.Filled.Repeat, contentDescription = stringResource(R.string.ss_repeat)) }
    }
    // 화면 녹화: 이 메뉴를 닫고 폰의 빠른 설정을 열어 시스템 [화면 녹화] 타일을 누르게 함
    val recordButton: @Composable () -> Unit = {
        IconButton(onClick = {
            onClose()
            val opened = SystemScreenRecord.openQuickSettings(context)
            Toast.makeText(
                context,
                context.getString(if (opened) R.string.ss_record_hint else R.string.ss_record_manual),
                Toast.LENGTH_LONG,
            ).show()
        }) { Icon(Icons.Filled.FiberManualRecord, contentDescription = stringResource(R.string.ss_record), tint = Color(0xFFFF5252)) }
    }
    // 배경화면 전송: 지금 슬라이드쇼 사진들을 상대 폰으로 (창은 ClockScreen 이 띄움)
    val sendButton: @Composable () -> Unit = {
        if (onSend != null) IconButton(onClick = onSend) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "배경화면 전송", tint = Color.White)
        }
    }
    if (landscape) {
        Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().then(panel), verticalAlignment = Alignment.CenterVertically) {
            titleText(Modifier.weight(1f))
            effectPick()
            intervalPick()
            repeatButton()
            recordButton()
            sendButton()
        }
    } else {
        // 세로: 효과 · 넘김 초가 잘리지 않게 (예전엔 "무작위" 가 "무작" 으로) 버튼은 제목 줄로, 효과 · 초는 아래 줄에 넓게
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().then(panel)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                titleText(Modifier.weight(1f))
                repeatButton()
                recordButton()
                sendButton()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { effectPick() }
                Box(Modifier.weight(1f)) { intervalPick() }
            }
        }
    }

    // ───── 아래쪽 ─────
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().then(panel)) {
        // 사진 순서 슬라이더: 끄는 동안 번호만 보이고, 놓으면 그 사진으로
        var dragging by remember { mutableStateOf<Float?>(null) }
        val shown = dragging?.let { Math.round(it) } ?: index
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${shown + 1}", color = Color.White, fontSize = 12.sp)
            Slider(
                value = dragging ?: index.toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { SlideshowUi.jump(Math.round(it).coerceIn(0, count - 1)) }
                    dragging = null
                },
                valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                steps = (count - 2).coerceAtLeast(0),
                enabled = count > 1,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text("$count", color = Color.White, fontSize = 12.sp)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(Icons.Filled.SkipPrevious, stringResource(R.string.ss_prev), !landscape) {
                SlideshowUi.jump(if (index == 0) count - 1 else index - 1)
            }
            val paused = SlideshowUi.paused
            FilledIconToggleButton(
                checked = !paused,
                onCheckedChange = { SlideshowUi.paused = !paused },
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(if (paused) R.string.vc_play else R.string.vc_pause),
                    modifier = Modifier.size(32.dp),
                )
            }
            StepButton(Icons.Filled.SkipNext, stringResource(R.string.ss_next), !landscape) {
                SlideshowUi.jump((index + 1) % count.coerceAtLeast(1))
            }
        }
        Text(
            when {
                SlideshowUi.paused -> stringResource(R.string.ss_status_paused)
                !settings.imageRepeat && index == count - 1 -> stringResource(R.string.ss_status_end)
                else -> stringResource(R.string.ss_status_playing, secondsText(settings.slideSeconds))
            },
            color = Color(0xFFBDBDBD),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** "3초" / "2분". */
@Composable
private fun secondsText(s: Int): String = slideSecondsText(s)

/** 아이콘 + 지금 값 ▾ → 눌러서 목록에서 고름. */
@Composable
private fun PickButton(icon: ImageVector, text: String, items: List<String>, selected: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(text, color = Color.White, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Color.White)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = { Text(if (i == selected) "✓ $label" else "    $label") },
                    onClick = { open = false; onPick(i) },
                )
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, showLabel: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
        if (showLabel) Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

/**
 * 안드로이드(삼성) 시스템 화면 녹화로 연결.
 * 시스템 화면 녹화는 다른 앱이 바로 시작할 수 없고 빠른 설정의 [화면 녹화] 타일로만 켜지므로, 빠른 설정 판을 열어 줌.
 */
object SystemScreenRecord {
    /** 빠른 설정 판을 펼침 (EXPAND_STATUS_BAR 권한). 실패하면 false → 직접 내리라고 안내. */
    @android.annotation.SuppressLint("WrongConstant")
    fun openQuickSettings(context: android.content.Context): Boolean = runCatching {
        val sbm = context.getSystemService("statusbar") ?: return false
        sbm.javaClass.getMethod("expandSettingsPanel").invoke(sbm)
        true
    }.onFailure { android.util.Log.w("ScreenRecord", "빠른 설정 열기 실패", it) }.getOrDefault(false)
}
