package com.example.clock.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.clock.R
import com.example.clock.UserInfo
import com.example.clock.UserStore
import com.example.clock.readPickedPhone

/** 시스템 연락처 앱에서 "전화번호 하나" 를 고름. 고른 한 건만 읽을 수 있으므로 연락처 권한이 필요 없음. */
private class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/**
 * 사용자 등록 창: 사용자 성명 + 긴급 연락처 (연락처 앱에서 선택).
 * 긴급 연락처를 고르면 위젯 두 번 누르기로 바로 전화할 수 있도록 전화 권한도 요청.
 */
@Composable
fun UserRegisterDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val saved = remember { UserStore.load(context) }
    var name by rememberSaveable { mutableStateOf(saved.name) }
    var emergencyName by rememberSaveable { mutableStateOf(saved.emergencyName) }
    var emergencyNumber by rememberSaveable { mutableStateOf(saved.emergencyNumber) }
    val tg = remember { com.example.clock.Telegram.load(context) }
    var tgToken by rememberSaveable { mutableStateOf(tg.token) }
    var tgDebug by rememberSaveable { mutableStateOf(tg.debug) }
    var tgResult by remember { mutableStateOf<String?>(null) }
    var tgSending by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // 결과와 상관없이 진행 (거부하면 전화 앱에 번호만 띄워 줌)
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val pickContact = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // 고르지 않고 돌아옴
        val picked = readPickedPhone(context, uri)
        if (picked == null) {
            Toast.makeText(context, R.string.user_emergency_failed, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        emergencyName = picked.first
        emergencyNumber = picked.second
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) callPermission.launch(Manifest.permission.CALL_PHONE)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.user_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.user_name)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.user_emergency), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (emergencyNumber.isBlank()) {
                        stringResource(R.string.user_emergency_none)
                    } else {
                        "$emergencyName  $emergencyNumber".trim()
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = {
                    try {
                        pickContact.launch(Unit)
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, R.string.user_contacts_not_found, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.user_emergency_pick))
                }
                // 텔레그램 연동: 봇 토큰 + 앱 개발 디버깅 정보 전송 (켜면 메인 화면이 나올 때마다 전송)
                Spacer(Modifier.height(16.dp))
                Text("텔레그램 연동", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = tgToken,
                    onValueChange = { tgToken = it.trim() },
                    label = { Text("텔레그램 Bot Token ID") },
                    placeholder = { Text("123456789:AA…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("앱 개발 디버깅 정보 전송", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = tgDebug, onCheckedChange = { tgDebug = it }, enabled = tgToken.isNotBlank() || tgDebug)
                }
                Text(
                    "켜면 메인 화면이 나올 때마다 앱 버전·기기·배터리·메모리·주요 설정을 텔레그램으로 보냅니다. " +
                        "처음에는 텔레그램에서 봇에게 먼저 아무 말이나 보내 두세요 (받을 대화방을 찾기 위해).",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(
                    enabled = tgToken.isNotBlank() && !tgSending,
                    onClick = {
                        tgSending = true
                        tgResult = "보내는 중…"
                        val token = tgToken
                        scope.launch {
                            // 시험 전에 토큰을 저장해 둠 (찾은 대화방을 이 토큰과 함께 기억)
                            com.example.clock.Telegram.save(context, token, tgDebug)
                            tgResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.example.clock.Telegram.sendTest(context, token)
                            }
                            tgSending = false
                        }
                    },
                ) { Text("시험 전송") }
                tgResult?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(), // 성명은 꼭 입력
                onClick = {
                    UserStore.save(
                        context,
                        UserInfo(name.trim(), emergencyName.trim(), emergencyNumber.trim()),
                    )
                    com.example.clock.Telegram.save(context, tgToken.trim(), tgDebug && tgToken.isNotBlank())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.user_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
