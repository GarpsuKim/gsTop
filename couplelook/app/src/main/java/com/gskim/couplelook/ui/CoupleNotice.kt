package com.gskim.couplelook.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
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
import androidx.compose.ui.text.style.TextAlign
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
                    .fillMaxWidth(0.85f)
                    .widthIn(max = 720.dp)
                    .heightIn(min = 260.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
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
                            fontSize = 22.sp,
                            lineHeight = 32.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { dismiss() },
                        modifier = Modifier.widthIn(min = 180.dp).height(56.dp),
                    ) {
                        Text("확인", fontSize = 20.sp)
                    }
                }
            }
        }
    }
}
