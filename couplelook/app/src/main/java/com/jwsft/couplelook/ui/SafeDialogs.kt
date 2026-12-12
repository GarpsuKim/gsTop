package com.jwsft.couplelook.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/*
 * 창(대화상자) 이 상태 표시줄 · 내비게이션 바 밑으로 들어가지 않게 (2026-12-12, targetSdk 36).
 *
 * Android 15 부터 targetSdk 35 이상 앱은 모든 창이 화면 끝까지 그려져서 (edge-to-edge 강제, 36 에서는 끌 수도 없음)
 * 키가 큰 창은 아래쪽 [취소] [저장] 이 내비게이션 바와 겹침. 앱의 모든 AlertDialog · Dialog 는 이 파일의 것을 써서
 * 시스템 바 (상태 표시줄 · 내비게이션 바) · 카메라 구멍만큼 띄워서 그림.
 * decorFitsSystemWindows = false 로 직접 여백을 처리하는 창 (약 먹을 시간 · 도움말 전체 화면) 은 그대로.
 *
 * 여백 값은 메인 화면(액티비티) 창에서 읽음: 이 compose 버전의 대화상자 창 안에서는 WindowInsets 가 늘 0 으로 옴.
 * 시스템 바를 숨긴 화면 (시계 전체 화면) 에서는 0 → 여백 없음 (겹칠 것이 없으므로).
 */

/** 메인 화면 창의 시스템 바 · 카메라 구멍 여백 (화면이 돌면 다시 읽음). */
@Composable
private fun barsPadding(): PaddingValues {
    val context = LocalContext.current
    val density = LocalDensity.current
    LocalConfiguration.current // 회전 · 크기 변경 때 다시 읽게
    val view = context.activityOrNull()?.window?.decorView ?: return PaddingValues()
    val insets = ViewCompat.getRootWindowInsets(view)
        ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        ?: return PaddingValues()
    return with(density) {
        PaddingValues(insets.left.toDp(), insets.top.toDp(), insets.right.toDp(), insets.bottom.toDp())
    }
}

private tailrec fun Context.activityOrNull(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

/** material3 AlertDialog 와 같음 + 시스템 바와 겹치지 않게. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = if (properties.decorFitsSystemWindows) Modifier.padding(barsPadding()).then(modifier) else modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties,
    )
}

/** compose Dialog 와 같음 + 시스템 바와 겹치지 않게. */
@Composable
fun Dialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        if (properties.decorFitsSystemWindows) {
            Box(Modifier.padding(barsPadding()), contentAlignment = Alignment.Center) { content() }
        } else {
            content()
        }
    }
}
