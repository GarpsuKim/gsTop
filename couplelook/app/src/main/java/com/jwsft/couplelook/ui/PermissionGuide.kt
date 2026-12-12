package com.jwsft.couplelook.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

/**
 * 앱을 시작할 때 꼭 필요한 권한을 점검하고, 빠진 것은 그 권한의 시스템 설정 화면을 바로 열어 줌.
 * (위치·블루투스는 자동 기능에서만 쓰므로 [자동 기능] 창에서 따로)
 */
enum class AppPerm(val title: String, val why: String) {
    Notify("알림", "시보·약 먹을 시간·시간표 알림, 음악 재생 중 [정지] 버튼이 보이게"),
    Battery("배터리 제한 없음", "절전 기능 때문에 알림이 늦거나 안 울리는 일이 없게"),
    Overlay("다른 앱 위에 표시", "다른 앱을 쓰는 중에도 시계 화면·팝업·녹음 앱이 앞으로 뜨게"),
    FullScreen("전체 화면 알림", "화면이 꺼져 있을 때 알람처럼 시계 화면을 켜도록"),
}

object PermissionGuide {
    /** 권한 설정 창이 열려 있는지. 앱을 새로 시작할 때 빠진 권한이 있으면 true. */
    var open by mutableStateOf(false)

    /** 설정 화면에서 돌아올 때마다 늘어남 → 창이 다시 점검. */
    var tick by mutableIntStateOf(0)

    fun granted(context: Context, p: AppPerm): Boolean = when (p) {
        AppPerm.Notify -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        AppPerm.Battery -> context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        AppPerm.Overlay -> Settings.canDrawOverlays(context)
        AppPerm.FullScreen -> if (Build.VERSION.SDK_INT >= 34) {
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
        } else true
    }

    fun missing(context: Context): List<AppPerm> = AppPerm.entries.filterNot { granted(context, it) }

    /** 앱을 새로 시작할 때: 빠진 권한이 있으면 창을 엶. */
    fun onAppStart(context: Context) {
        if (missing(context).isNotEmpty()) open = true
    }

    /** 그 권한의 시스템 설정 화면 열기 (안 되면 앱 정보 화면). */
    fun openSettings(context: Context, p: AppPerm) {
        val pkg = context.packageName
        val pkgUri = Uri.parse("package:$pkg")
        val candidates = when (p) {
            AppPerm.Notify -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
            AppPerm.Battery -> listOf(
                @Suppress("BatteryLife")
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            AppPerm.Overlay -> listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri))
            AppPerm.FullScreen -> if (Build.VERSION.SDK_INT >= 34) {
                listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri))
            } else emptyList()
        } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        for (i in candidates) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }
}

/**
 * 권한 설정 창: 항목마다 ✅ / ⚠️ + 왜 필요한지. [설정 열기] = 아직 안 된 첫 항목의 설정 화면.
 * 설정에서 돌아오면 다시 점검해서 다음 항목으로, 모두 되면 저절로 닫힘. [나중에] = 이번에는 닫기 (다음 시작 때 다시).
 */
@Composable
fun PermissionGuideDialog() {
    if (!PermissionGuide.open) return
    val context = LocalContext.current
    val missing = remember(PermissionGuide.tick) { PermissionGuide.missing(context) }
    LaunchedEffect(missing) { if (missing.isEmpty()) PermissionGuide.open = false }
    if (missing.isEmpty()) return
    val all = AppPerm.entries.filter { it != AppPerm.FullScreen || Build.VERSION.SDK_INT >= 34 }
    val done = all.size - missing.size
    val next = missing.first()
    // 넓은 창 (가로 화면에서도 목록·버튼이 겹치지 않게): 목록만 스크롤, 버튼 줄은 늘 아래에
    Dialog( // SafeDialogs.kt: 내비게이션 바와 겹치지 않게
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false,
        ),
    ) {
        androidx.compose.material3.Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(16.dp).widthIn(max = 640.dp),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("권한 설정", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text("$done / ${all.size} 완료", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("[설정 열기] 를 누르면 설정 화면이 열립니다. 허용한 뒤 뒤로가기로 돌아오세요.", fontSize = 15.sp)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    all.forEach { p ->
                        val ok = p !in missing
                        // 지금 처리할 권한: 밝은 바탕에 빨간 글자 (잘 보이게)
                        val current = p == next
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (current) androidx.compose.ui.graphics.Color(0xFFFFEBEE)
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                (if (ok) "✅ " else if (current) "👉 " else "⚠️ ") + p.title, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                color = if (current) androidx.compose.ui.graphics.Color(0xFFD50000) else androidx.compose.ui.graphics.Color.Unspecified,
                            )
                            Text(
                                p.why, fontSize = 13.sp,
                                color = if (current) androidx.compose.ui.graphics.Color(0xFFC62828) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { PermissionGuide.open = false }) { Text("나중에", fontSize = 16.sp) }
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
                    Button(onClick = { PermissionGuide.openSettings(context, next) }) {
                        Text("설정 열기: ${next.title}", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}
