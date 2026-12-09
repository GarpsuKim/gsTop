package com.gskim.couplelook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gskim.couplelook.chime.hour12
import java.time.LocalTime

/** 매시 시보 팝업 상태: [show] 하면 메인 화면 앞에 "N시를 알려드립니다" (30초, 12시는 "자정/정오를 알려드립니다"). */
object ChimePopup {
    const val SHOW_MS = 30_000L

    /** 보여 줄 시 (24시간제 0~23, 자정·정오 구분용), null = 안 보임. */
    var hour by mutableStateOf<Int?>(null)
        private set

    /** 보이기 시작한 때 (같은 시가 다시 와도 처음부터 30초). */
    var shownAt by mutableStateOf(0L)
        private set

    fun show(h: Int = LocalTime.now().hour) {
        hour = h
        shownAt = System.currentTimeMillis()
    }

    fun close() {
        hour = null
    }
}

/** "N시를 알려드립니다" (0시 = "자정을", 12시 = "정오를") 팝업: 남은 시간 막대가 30초 동안 줄어들고, 다 되거나 [확인] 을 누르면 닫힘. */
@Composable
fun ChimeHourPopup() {
    val h = ChimePopup.hour ?: return
    val start = ChimePopup.shownAt
    var left by remember(start) { mutableFloatStateOf(1f) }
    LaunchedEffect(start) {
        while (true) {
            val elapsed = withFrameMillis { System.currentTimeMillis() - start }
            left = (1f - elapsed / ChimePopup.SHOW_MS.toFloat()).coerceIn(0f, 1f)
            if (left <= 0f) break
            kotlinx.coroutines.delay(200L) // 막대는 0.2초마다면 충분 (발열 줄이기)
        }
        ChimePopup.close()
    }
    AlertDialog(
        onDismissRequest = { ChimePopup.close() },
        title = { Text("시보") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    chimeAnnounceText(h),
                    Modifier.fillMaxWidth(),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                LinearProgressIndicator(progress = { left }, modifier = Modifier.fillMaxWidth().height(8.dp))
                Spacer(Modifier.height(6.dp))
                Text(
                    "${kotlin.math.ceil(left * ChimePopup.SHOW_MS / 1000f).toInt()}초 뒤 닫힘",
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                )
            }
        },
        confirmButton = { Button(onClick = { ChimePopup.close() }) { Text("확인") } },
    )
}

/** 시보 안내 문구: 0시 → "자정을 알려드립니다", 12시 → "정오를 알려드립니다", 그 밖 → "N시를 알려드립니다" (12시간제). */
internal fun chimeAnnounceText(hour24: Int): String = when (hour24) {
    0 -> "자정을 알려드립니다"
    12 -> "정오를 알려드립니다"
    else -> "${hour12(hour24)}시를 알려드립니다"
}
