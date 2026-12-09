package com.gskim.couplelook.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gskim.couplelook.R

/** 확대·축소 한 번에 바뀌는 배율 (×1.25). */
private const val ZOOM_STEP = 1.25f

/**
 * 카메라 배경 전용 상세 메뉴 (카메라 배경이 나오는 동안, 기존 메뉴와 따로 노는 임시 메뉴).
 *  - 위쪽 판: [전면 카메라] [후면 카메라] · 녹화 소리 포함 On/Off
 *  - 아래쪽 판: 축소 · 배율 · 확대 · [1배] · 현재 화면 캡쳐 · ● 화면 녹화 (시스템 기본 기능)
 * 두 판 사이의 빈 화면을 누르면 (ClockScreen 에서) 이 메뉴를 닫고 기존 전체 메뉴로.
 */
@Composable
fun BoxScope.CameraControlPanel(settings: ClockSettings, onSettingsChange: (ClockSettings) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val panel = Modifier
        .padding(8.dp)
        .widthIn(max = if (landscape) 760.dp else 640.dp)
        .fillMaxWidth()
        .background(Color(0xF21E1E1E), RoundedCornerShape(16.dp))
        .pointerInput(Unit) { detectTapGestures { } }
        .padding(horizontal = 12.dp, vertical = 6.dp)

    // ───── 위쪽: 카메라 고르기 · 녹화 소리 ─────
    Row(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().then(panel),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val pad = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        listOf(CameraBg.Front to R.string.cam_front, CameraBg.Back to R.string.cam_back).forEach { (bg, label) ->
            val text = @Composable { Text(stringResource(label), fontSize = 14.sp, maxLines = 1) }
            if (settings.cameraBg == bg) {
                Button(onClick = {}, contentPadding = pad, modifier = Modifier.weight(1f)) { text() }
            } else {
                OutlinedButton(
                    onClick = { onSettingsChange(settings.copy(cameraBg = bg)) },
                    contentPadding = pad,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(label), fontSize = 14.sp, maxLines = 1, color = Color.White) }
            }
        }
        // 녹화 소리 포함 (시스템 화면 녹화의 소리 설정을 안내)
        FilledIconToggleButton(checked = settings.cameraSound, onCheckedChange = {
            onSettingsChange(settings.copy(cameraSound = it))
            toast(context.getString(if (it) R.string.cam_sound_on else R.string.cam_sound_off))
        }) {
            Icon(
                if (settings.cameraSound) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                contentDescription = stringResource(R.string.cam_sound),
            )
        }
    }

    // ───── 아래쪽: 확대·축소 · 캡쳐 · 화면 녹화 ─────
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().then(panel)) {
        val zoom = CameraUi.zoom
        val max = CameraUi.maxZoom
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CamButton(Icons.Filled.ZoomOut, stringResource(R.string.cam_zoom_out), !landscape, enabled = zoom > 1f) {
                CameraUi.zoom = (zoom / ZOOM_STEP).coerceAtLeast(1f)
            }
            // 배율 (누르면 1배로). 버튼들과 같은 높이에 오도록 아래에 빈 이름 줄
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { CameraUi.zoom = 1f }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(stringResource(R.string.cam_zoom, "%.1f".format(zoom)), color = Color.White, fontSize = 15.sp)
                }
                if (!landscape) Text(" ", fontSize = 11.sp)
            }
            CamButton(Icons.Filled.ZoomIn, stringResource(R.string.cam_zoom_in), !landscape, enabled = zoom < max) {
                CameraUi.zoom = (zoom * ZOOM_STEP).coerceAtMost(max)
            }
            CamButton(Icons.Filled.PhotoCamera, stringResource(R.string.cam_capture_short), !landscape) {
                val name = CameraUi.capture(context)
                toast(if (name != null) context.getString(R.string.vc_captured, name) else context.getString(R.string.vc_capture_failed))
            }
            CamButton(Icons.Filled.FiberManualRecord, stringResource(R.string.cam_record_short), !landscape, tint = Color(0xFFFF5252)) {
                onClose()
                val opened = SystemScreenRecord.openQuickSettings(context)
                val sound = context.getString(if (settings.cameraSound) R.string.cam_rec_sound_on else R.string.cam_rec_sound_off)
                Toast.makeText(
                    context,
                    if (opened) sound else context.getString(R.string.ss_record_manual) + "\n" + sound,
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
        Text(
            stringResource(R.string.cam_status, "%.1f".format(max)),
            color = Color(0xFFBDBDBD),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun CamButton(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick, enabled = enabled) {
            if (tint != null) Icon(icon, contentDescription = label, tint = tint) else Icon(icon, contentDescription = label)
        }
        if (showLabel) Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}
