package com.jwsft.couplelook.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jwsft.couplelook.Telegram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val OkGreen = Color(0xFF2E7D32)
private val ErrRed = Color(0xFFC62828)
private val PasteHint = Color(0xFFE65100)

/**
 * 텔레그램 연동 설정 (커플 등록 창 아래쪽), 단계별 도우미:
 *  ① 봇 만들기: [BotFather 열기] [/newbot 복사]
 *  ② 봇 토큰: [붙여넣기] = 복사한 BotFather 메시지에서 토큰만 골라 넣음, [확인] = getMe → "✓ 확인됨: @봇"
 *  ③ 받을 대화방 연결: [텔레그램에서 연결] (이 폰) / [링크 보내기] (다른 폰) → 봇에서 [시작] 을 누르면
 *     3초마다 확인해서 Chat ID 를 저절로 채움 (초대 코드가 맞는 대화방만). Chat ID 를 직접 넣어도 됨
 *  ④ 앱 개발 디버깅 정보 전송 켜기/끄기  ⑤ [시험 전송]
 * 값은 [저장] 할 때 저장 (자동 연결된 토큰·대화방과 [시험 전송] 때는 바로 저장).
 */
@Composable
fun TelegramSetup(
    token: String,
    onToken: (String) -> Unit,
    chat: String,
    onChat: (String) -> Unit,
    debug: Boolean,
    onDebug: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var bot by remember { mutableStateOf<String?>(null) } // 확인된 봇 아이디
    var tokenMsg by remember { mutableStateOf<Pair<String, Color>?>(null) }
    var connectMsg by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf(Telegram.inviteCode(context)) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val currentToken by rememberUpdatedState(token)

    fun verify(tk: String) {
        if (tk.isBlank()) return
        tokenMsg = "확인 중…" to Color.Gray
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Telegram.getMe(tk) } }
            if (tk != currentToken) return@launch // 그 사이에 토큰이 바뀜
            r.onSuccess {
                bot = it
                tokenMsg = "✓ 확인됨: @$it" to OkGreen
            }.onFailure {
                bot = null
                // 토큰이 틀렸을 때만 다시 붙여 넣으라고, 서버·인터넷 문제면 다시 [확인]
                val hint = if (it is Telegram.BadTokenException) "토큰을 다시 복사해 붙여 넣으세요." else "[확인] 을 다시 눌러 보세요."
                tokenMsg = "✗ 확인 실패: ${it.message}\n$hint" to ErrRed
            }
        }
    }
    // 이미 넣은 토큰이 있으면 창을 열 때 바로 확인
    LaunchedEffect(Unit) { verify(token) }

    // ③ 연결 기다리기: 토큰이 확인됐고 Chat ID 가 비어 있는 동안 3초마다 "/start 코드" 확인
    LaunchedEffect(bot, chat.isBlank(), code) {
        val tk = token
        if (bot == null || chat.isNotBlank()) return@LaunchedEffect
        while (true) {
            val found = withContext(Dispatchers.IO) { runCatching { Telegram.checkStart(context, tk, code) }.getOrNull() }
            if (found != null) {
                onChat(found.first)
                connectMsg = "✓ 연결됨: ${found.second}"
                Toast.makeText(context, "${found.second} 연결되었습니다 ✓", Toast.LENGTH_LONG).show()
                break
            }
            delay(3_000L)
        }
    }

    fun open(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(context, "텔레그램을 열 수 없습니다. 텔레그램을 설치하세요.", Toast.LENGTH_LONG).show() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("사용자 본인 텔레그램 연동", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(24.dp)) // 제목 뒤 빈 줄 하나

        // ① 봇 만들기
        StepTitle("① 봇 만들기 (처음 한 번)")
        Small(
            "BotFather(봇을 만들어 주는 텔레그램 공식 계정)에게 /newbot → 봇 이름 → 봇 아이디(끝이 bot)를 차례로 보내면 " +
                "토큰이 담긴 메시지가 옵니다. 그 메시지를 길게 눌러 복사하세요. (이미 봇이 있으면 /mybots → 봇 → API Token)",
        )
        // 좁은 세로 화면에서는 위아래로 (옆으로 두면 "BotFath / er 열기" 처럼 깨지거나 잘림)
        val botFather: @Composable (Modifier) -> Unit = { m ->
            OutlinedButton(onClick = { open("https://t.me/BotFather") }, m) { Text("BotFather 열기", maxLines = 1) }
        }
        val newbot: @Composable (Modifier) -> Unit = { m ->
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString("/newbot"))
                Toast.makeText(context, "/newbot 을 복사했습니다", Toast.LENGTH_SHORT).show()
            }, m) { Text("/newbot 복사", maxLines = 1) }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 400.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    botFather(Modifier.weight(1f))
                    newbot(Modifier.weight(1f))
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    botFather(Modifier.fillMaxWidth())
                    newbot(Modifier.fillMaxWidth())
                }
            }
        }

        // ② 봇 토큰
        StepTitle("② 봇 토큰 넣기")
        OutlinedTextField(
            value = token,
            onValueChange = {
                onToken(it.trim())
                bot = null
                tokenMsg = "토큰이 바뀌었습니다. [확인]을 눌러 주세요." to Color.Gray
            },
            label = { Text("텔레그램 Bot Token ID") },
            placeholder = { Text("123456789:AAH…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                // 복사한 BotFather 메시지 전체에서 토큰만 골라 넣음
                val found = Telegram.extractToken(clipboard.getText()?.text)
                if (found == null) {
                    tokenMsg = "복사한 글자에 토큰이 없습니다. BotFather 의 토큰 메시지를 복사하세요." to ErrRed
                } else {
                    onToken(found)
                    verify(found)
                }
            }, Modifier.weight(1f)) { Text("붙여넣기") }
            OutlinedButton(onClick = { verify(token) }, Modifier.weight(1f), enabled = token.isNotBlank()) { Text("확인") }
        }
        tokenMsg?.let { (t, c) -> Small(t, c) }

        // ③ 받을 대화방 연결
        StepTitle("③ 받을 대화방 연결")
        val b = bot
        if (b == null) {
            Small("(토큰을 확인하면 연결 링크가 생깁니다)")
        } else {
            Small(
                "[텔레그램에서 연결] 을 누르고, 열린 봇 화면에서 [시작] 을 누르세요. 3초마다 확인해서 Chat ID 를 저절로 채웁니다. " +
                    "다른 폰(또는 단체방)에서 받으려면 [링크 보내기].",
            )
            // 이미 대화한 적 있는 봇은 [시작] 버튼이 안 나오고 링크의 코드도 안 감 → "/start 코드" 를 복사해 둠
            Small(
                "※ [시작] 버튼이 안 보이면 (전에 이 봇과 대화한 적 있음): 메시지 칸을 길게 눌러 [붙여넣기] → 보내기. " +
                    "(\"/start ${code}\" 가 복사돼 있습니다)",
                PasteHint,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    clipboard.setText(AnnotatedString("/start $code"))
                    open(Telegram.link(b, code))
                }, Modifier.weight(1f)) { Text("텔레그램에서 연결") }
                OutlinedButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(
                        Intent.EXTRA_TEXT,
                        "CoupleLook 알림을 텔레그램으로 받으려면 아래 링크를 누르고 [시작] 을 누르세요.\n" + Telegram.link(b, code),
                    )
                    runCatching { context.startActivity(Intent.createChooser(send, "링크 보내기").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, Modifier.weight(1f)) { Text("링크 보내기") }
            }
            if (chat.isBlank()) Small("받는 대화방이 [시작] 을 누르기를 기다리는 중… (3초마다 자동 확인)")
        }
        OutlinedTextField(
            value = chat,
            onValueChange = { v -> onChat(v.filter { it.isDigit() || it == '-' }) },
            label = { Text("텔레그램 Chat ID (대화방 번호)") },
            placeholder = { Text("저절로 채워짐 · 직접 넣어도 됨") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        connectMsg?.let { Small(it, OkGreen) }
        if (chat.isNotBlank()) {
            TextButton(onClick = {
                // 다른 대화방으로 다시 연결: 새 초대 코드 (예전 링크는 더 이상 안 됨)
                code = Telegram.newInviteCode(context)
                connectMsg = null
                onChat("")
            }) { Text("다른 대화방으로 다시 연결") }
        }

        // ④ 디버깅 정보 전송
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("앱 개발 디버깅 정보 전송", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = debug, onCheckedChange = onDebug, enabled = token.isNotBlank() || debug)
        }
        Small("켜면 메인 화면이 나올 때마다 앱 버전·기기·배터리·메모리·주요 설정을 텔레그램으로 보냅니다.")

        // ⑤ 시험 전송
        TextButton(
            enabled = token.isNotBlank() && !sending,
            onClick = {
                sending = true
                testMsg = "보내는 중…"
                scope.launch {
                    // 시험 전에 토큰·대화방을 저장 (비어 있던 대화방은 찾으면 저장됨 → 칸에도 채움)
                    Telegram.save(context, token, chat, debug)
                    testMsg = withContext(Dispatchers.IO) { Telegram.sendTest(context) }
                    onChat(Telegram.load(context).chatId)
                    sending = false
                }
            },
        ) { Text("시험 전송") }
        testMsg?.let { Small(it, MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun Small(text: String, color: Color = Color.Unspecified) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}
