package com.jwsft.couplelook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwsft.couplelook.R
import com.jwsft.couplelook.auto.CarLink
import com.jwsft.couplelook.auto.CarStore

/**
 * [주차 위치 공유] 창 ([🚗 차량 ▾]): 마지막 주차의 시각·주소·GPS 좌표를 보여 주고,
 * [텍스트 공유] = 문자·카카오톡 등 다른 앱으로 글 보내기 (구글 지도 링크 포함), [지도] = 지도 앱에서 보기.
 * 주소가 아직 없으면 (예전 기록·인터넷 없던 때) 창을 열 때 다시 찾아 덧붙임.
 */
@Composable
fun ParkingShareDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val r = remember(CarStore.version) { CarStore.parking(context) }
    LaunchedEffect(r?.time) { r?.let { CarLink.fillAddress(context, it) } }
    // 메모: 쓰는 대로 저장 (창을 닫았다 열어도 남고, 공유 글 둘째 줄에 들어감)
    var memo by remember(r?.time) { mutableStateOf(r?.memo.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.car_share_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r == null || !r.hasLocation) {
                    Text(stringResource(R.string.car_share_none))
                } else {
                    OutlinedTextField(
                        value = memo,
                        onValueChange = { memo = it.take(100); CarStore.setParkingMemo(context, memo) },
                        label = { Text(stringResource(R.string.car_share_memo)) },
                        placeholder = { Text(stringResource(R.string.car_share_memo_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.car_share_time, CarLink.dateTimeText(r.time)), fontSize = 15.sp)
                    Text(
                        stringResource(R.string.car_share_addr, r.address ?: stringResource(R.string.car_share_addr_unknown)),
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(stringResource(R.string.car_share_gps, CarLink.coordText(r).orEmpty()), fontSize = 15.sp)
                }
                // 버튼 3개를 나란히 (높이 같게): [지도] [텍스트 공유] [닫기]. 가운데를 조금 넓게,
                // 글자 크기를 크게 쓰는 폰에서 안 들어가면 잘리지 않고 두 줄로
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 8.dp),
                ) {
                    val pad = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    val has = r != null && r.hasLocation
                    @Composable fun label(id: Int) =
                        Text(stringResource(id), maxLines = 2, textAlign = TextAlign.Center, lineHeight = 18.sp)
                    OutlinedButton(
                        onClick = { r?.let { CarLink.mapIntent(it) }?.let { i -> runCatching { context.startActivity(i) } } },
                        enabled = has, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) { label(R.string.car_share_map) }
                    Button(
                        onClick = {
                            r?.let { runCatching { context.startActivity(CarLink.shareIntent(context, it.copy(memo = memo))) } }
                        },
                        enabled = has, contentPadding = pad, modifier = Modifier.weight(1.4f).fillMaxHeight(),
                    ) { label(R.string.car_share_button) }
                    OutlinedButton(onClick = onDismiss, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        label(R.string.car_find_close)
                    }
                }
            }
        },
        confirmButton = {},
    )
}
