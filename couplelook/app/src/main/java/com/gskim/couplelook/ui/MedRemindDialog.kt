package com.gskim.couplelook.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.gskim.couplelook.chime.MedRemindTone

/**
 * 약 미리 알림 소리가 반복되는 동안: "💊 약 먹기 10분 전 · 아침 오전 7:30" [확인].
 * 바깥을 누르거나 [뒤로] 로는 닫히지 않음 ([확인] 으로만, 5분이 지나면 저절로 닫힘).
 */
@Composable
fun MedRemindDialog() {
    val text = MedRemindTone.text ?: return
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("💊 약 알림", fontWeight = FontWeight.Bold) },
        text = { Text(text, fontSize = 20.sp) },
        confirmButton = { Button(onClick = { MedRemindTone.stop() }) { Text("확인", fontSize = 18.sp) } },
    )
}
