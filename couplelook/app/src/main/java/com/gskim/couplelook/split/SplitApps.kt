package com.gskim.couplelook.split

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.StringRes
import com.gskim.couplelook.R

/**
 * [모드 ▾] → [화면 ›] → 상하 분할 › (가로: 좌우 분할 ›) → 세부 메뉴: 분할한 옆 절반에 바로 띄울 앱.
 * (같은 세부 메뉴의 "앱 목록 (시계 위/아래)" 는 [SplitSide.appListLabel])
 * 고른 앱은 시스템 화면 분할로 시계 옆에 그 앱을 엶 (FLAG_ACTIVITY_LAUNCH_ADJACENT, 앱 목록에서 고를 때와 같은 방법).
 */
enum class SplitApp(@StringRes val label: Int) {
    Calculator(R.string.split_app_calculator), // 시스템 기본 계산기
    Memo(R.string.split_app_memo),             // 삼성 노트
    Recorder(R.string.split_app_recorder),     // 음성 녹음
    Gallery(R.string.split_app_gallery),       // 갤러리
}

/** 자체 분할을 켠 뒤 옆에 앱을 열기까지 기다리는 시간 (분할 화면이 그려지고 메뉴가 닫히도록). */
private const val ADJACENT_LAUNCH_DELAY_MS = 600L

/**
 * [app] 을 시스템 화면 분할로 시계 옆에 엶. 삼성 기본 앱을 먼저 찾고, 없으면 같은 종류의 다른 앱.
 * 찾지 못하면 안내를 띄우고 false.
 */
fun launchSplitApp(context: Context, app: SplitApp, clockSide: SplitSide?): Boolean {
    val pm = context.packageManager
    fun pkg(name: String): Intent? = pm.getLaunchIntentForPackage(name)
    fun selector(category: String): Intent? =
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category).takeIf { it.resolveActivity(pm) != null }
    fun action(a: String): Intent? = Intent(a).takeIf { it.resolveActivity(pm) != null }

    val candidates: List<() -> Intent?> = when (app) {
        SplitApp.Calculator -> listOf(
            { pkg("com.sec.android.app.popupcalculator") },   // 삼성 계산기
            { selector(Intent.CATEGORY_APP_CALCULATOR) },     // 기본 계산기로 지정된 앱
            { pkg("com.google.android.calculator") },
        )
        SplitApp.Memo -> listOf(
            { pkg("com.samsung.android.app.notes") },         // 삼성 노트
            { pkg("com.google.android.keep") },               // 삼성 폰이 아니면 Keep 메모
        )
        SplitApp.Recorder -> listOf(
            { pkg("com.sec.android.app.voicenote") },         // 삼성 음성 녹음
            { action(MediaStore.Audio.Media.RECORD_SOUND_ACTION) },
        )
        SplitApp.Gallery -> listOf(
            { pkg("com.sec.android.gallery3d") },             // 삼성 갤러리
            { selector(Intent.CATEGORY_APP_GALLERY) },
            { pkg("com.google.android.apps.photos") },
        )
    }
    val found = candidates.firstNotNullOfOrNull { runCatching { it() }.getOrNull() }
    if (found != null) {
        // 앱 목록에서 앱을 누를 때와 똑같은 실행 요청으로 바꿈: 찾은 앱의 첫 화면(앱 아이콘을 누를 때의 화면)을
        // MAIN + LAUNCHER + 화면 이름으로 열고, 새 작업 + 옆에 열기 (AppListPanel.launchApp 과 같음)
        val component = runCatching { found.resolveActivity(pm) }.getOrNull()
        val launcher = component?.let { cn ->
            pm.getLaunchIntentForPackage(cn.packageName)?.component ?: cn
        }
        val intent = if (launcher != null) {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(launcher)
        } else {
            found // 녹음 화면 요청처럼 앱 아이콘이 없는 화면
        }
        // 자체 분할(시계 + 빈 절반)이 화면에 그려지고 메뉴가 닫힌 뒤에 엶
        // → 앱 목록에서 앱을 누를 때와 같은 상태에서 "옆에 열기" (곧바로 열면 전체 화면으로 열리는 경우가 있음)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            launchBeside(context, intent, clockSide)
        }, ADJACENT_LAUNCH_DELAY_MS)
        return true
    }
    Toast.makeText(
        context,
        context.getString(R.string.split_app_not_found, context.getString(app.label)),
        Toast.LENGTH_SHORT,
    ).show()
    return false
}

/**
 * 시계 옆에 [intent] 의 앱을 시스템 화면 분할로 엶 (앱 목록에서 누를 때, 분할 세부 메뉴의 계산기 등).
 * 삼성 폰은 "옆에 열기" 로 새로 연 앱을 늘 아래(가로 화면은 오른쪽)에 놓음 → 下/右 분할을 골라도 시계는 위(왼쪽).
 * (앱을 먼저 열고 시계를 옆에 다시 띄우는 방법은 폰이 시계를 옆이 아니라 전체 화면으로 띄워서 안 됨, 2026-12-03 확인)
 * 자리를 바꾸려면 폰의 가운데 구분선 손잡이를 눌러 나오는 [위치 바꾸기].
 * [clockSide] 는 지금은 쓰지 않음 (나중에 자리를 정할 방법이 생기면 씀).
 */
@Suppress("UNUSED_PARAMETER")
fun launchBeside(context: Context, intent: Intent, clockSide: SplitSide?) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.app_open_failed, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, R.string.app_open_failed, Toast.LENGTH_SHORT).show()
    }
}
