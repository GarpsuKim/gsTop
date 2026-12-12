package com.jwsft.couplelook.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * [커플] 메뉴 일 (커플룩 자동 받기 · 이메일 확인 · 보내기 · TailScale 설치) 의 안내 · 오류 메시지.
 * 앱 화면이 떠 있으면 화면 가운데 큰 창 (사용자가 [확인] 을 눌러야 닫힘), 떠 있지 않으면 (앱을 닫았을 때 받기 등) 예전처럼 토스트.
 * 새 메시지가 오면 떠 있는 창의 내용을 바꿈 ("보내는 중…" → "보냈습니다").
 */
object CoupleNotice {
    private val main = Handler(Looper.getMainLooper())

    /** 지금 창에 보일 메시지 (없으면 null). */
    var message by mutableStateOf<String?>(null)
        private set

    /** 메인 화면이 앞에 떠 있는지 (MainActivity onResume · onPause). */
    @Volatile
    var foreground = false

    fun show(context: Context, text: String) {
        val app = context.applicationContext
        main.post {
            if (foreground) message = text
            else Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
    }

    fun show(context: Context, resId: Int) = show(context, context.getString(resId))

    fun dismiss() {
        message = null
    }

    /** MainActivity 화면 맨 위에 한 번. */
    @Composable
    fun Host() {
        val text = message ?: return
        NoticeDialog(text) { dismiss() }
    }
}

/**
 * 화면 가운데 큰 안내 창 ([확인] 으로만 닫힘). [CoupleNotice] 와 커플 등록 창 (이메일 인증) 이 함께 씀.
 * [link] = (보일 글자, 주소): 있으면 글 아래에 누르면 브라우저로 여는 주소 줄.
 */
@Composable
internal fun NoticeDialog(text0: String, link: Pair<String, String>? = null, onOk: () -> Unit) {
    // 이메일 주소는 줄바꿈 금지 문자로 이어서 "garpsu@nate / .com" 처럼 중간에서 끊기지 않게 (모든 안내 창 공통)
    val text = androidx.compose.runtime.remember(text0) {
        Regex("""[\w.+-]+@[\w-]+(\.[\w-]+)+""").replace(text0) { m -> m.value.toList().joinToString("\u2060") }
    }
    val context = LocalContext.current
    // 좁은 세로 화면: 창을 조금 넓게 · 여백과 글자를 조금 작게 (이메일 주소가 한 줄에 들어가게)
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 480
    run {
        Dialog(
            onDismissRequest = { }, // [확인] 으로만 닫힘
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(if (narrow) 0.94f else 0.85f)
                    .widthIn(max = 720.dp)
                    .heightIn(min = 260.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = if (narrow) 18.dp else 28.dp, vertical = 24.dp),
                ) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF6F91),
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .heightIn(min = 90.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text,
                            fontSize = if (narrow) 20.sp else 22.sp,
                            lineHeight = if (narrow) 29.sp else 32.sp,
                            // 한글도 낱말 (띄어쓰기) 단위로 줄을 바꿈 ("님에 / 게" 처럼 낱말 중간에서 끊기지 않게)
                            style = LocalTextStyle.current.copy(lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (link != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(link.first, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Text(
                            link.second,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(link.second)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }
                                .padding(vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onOk,
                        modifier = Modifier.widthIn(min = 180.dp).height(56.dp),
                    ) {
                        Text("확인", fontSize = 20.sp)
                    }
                }
            }
        }
    }
}
