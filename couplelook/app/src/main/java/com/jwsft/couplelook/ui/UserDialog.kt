package com.jwsft.couplelook.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.jwsft.couplelook.Mail
import com.jwsft.couplelook.MailServer
import com.jwsft.couplelook.R
import com.jwsft.couplelook.UserInfo
import com.jwsft.couplelook.UserStore
import com.jwsft.couplelook.isIpv4
import com.jwsft.couplelook.readOwnPhoneNumber
import com.jwsft.couplelook.readPickedPhone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/** 시스템 연락처 앱에서 "전화번호 하나" 를 고름. 고른 한 건만 읽을 수 있으므로 연락처 권한이 필요 없음. */
private class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/**
 * 커플 등록 창 ([커플] → 커플 등록), 위에서부터:
 *  - 사용자: 성명 · 전화번호 (창을 열 때 READ_PHONE_NUMBERS 권한을 확인 · 요청하고 폰에서 읽어 채움)
 *           · 이메일 주소 + 서버 (nate · naver · kakao · google · yahoo) · 비밀번호 · [이메일 인증]
 *  - 커플: 커플 연락처 (연락처 앱에서 선택, 위젯 두 번 누르기로 전화) · 이메일 주소 + 서버 · [커플 이메일 인증] · 커플 암호
 *  - ip주소 테스트: 사용자 Tailscale 주소 (자동 감지) → 문자로 커플에게, 커플 Tailscale 주소 (문자로 받은 것) → [테스트] (핑)
 *  - 텔레그램 · 카카오톡
 * Tailscale 주소는 넣지 않아도 됨. 커플 연락처를 고르면 위젯 두 번 누르기로 바로 전화할 수 있도록 전화 권한도 요청.
 */
@Composable
fun UserRegisterDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val saved = remember { UserStore.load(context) }
    var name by rememberSaveable { mutableStateOf(saved.name) }
    var phone by rememberSaveable { mutableStateOf(saved.phone) }
    var email by rememberSaveable { mutableStateOf(saved.email) }
    var emailServer by rememberSaveable { mutableStateOf(saved.emailServer?.name.orEmpty()) }
    var emailPassword by rememberSaveable { mutableStateOf(saved.emailPassword) }
    var tailscale by rememberSaveable { mutableStateOf(saved.tailscale) }
    var coupleName by rememberSaveable { mutableStateOf(saved.coupleName) }
    var confirmUnlink by remember { mutableStateOf(false) }
    var coupleNumber by rememberSaveable { mutableStateOf(saved.coupleNumber) }
    var coupleEmail by rememberSaveable { mutableStateOf(saved.coupleEmail) }
    var coupleEmailServer by rememberSaveable { mutableStateOf(saved.coupleEmailServer?.name.orEmpty()) }
    var coupleTailscale by rememberSaveable { mutableStateOf(saved.coupleTailscale) }
    var coupleSecret by rememberSaveable { mutableStateOf(saved.coupleSecret) }
    var emailVerified by rememberSaveable { mutableStateOf(saved.emailVerified) }
    var coupleEmailVerified by rememberSaveable { mutableStateOf(saved.coupleEmailVerified) }
    var tailscaleVerified by rememberSaveable { mutableStateOf(saved.tailscaleVerified) }
    val tg = remember { com.jwsft.couplelook.Telegram.load(context) }
    var tgToken by rememberSaveable { mutableStateOf(tg.token) }
    var tgChat by rememberSaveable { mutableStateOf(tg.chatId) }
    var tgDebug by rememberSaveable { mutableStateOf(tg.debug) }

    // 전화번호: READ_PHONE_NUMBERS 권한 확인 → 없으면 요청 → 폰에서 읽어 채움 (못 읽으면 직접 넣음)
    var phoneNote by remember { mutableStateOf("") }
    fun fillPhone() {
        val n = readOwnPhoneNumber(context)
        if (n.isNotEmpty()) {
            phone = n
            phoneNote = ""
        } else if (phone.isBlank()) {
            phoneNote = "폰에서 번호를 읽지 못했습니다 (유심 · 통신사 정보 없음). 직접 넣으세요."
        }
    }
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fillPhone() else if (phone.isBlank()) phoneNote = "전화번호 권한이 없어 번호를 읽지 못했습니다. 직접 넣거나 [폰에서 읽기] 를 누르세요."
    }
    fun askPhone() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) fillPhone() else phonePermission.launch(Manifest.permission.READ_PHONE_NUMBERS)
    }
    LaunchedEffect(Unit) { askPhone() }

    // 결과와 상관없이 진행 (거부하면 전화 앱에 번호만 띄워 줌)
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val pickContact = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // 고르지 않고 돌아옴
        val picked = readPickedPhone(context, uri)
        if (picked == null) {
            Toast.makeText(context, R.string.user_couple_failed, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        coupleName = picked.first
        coupleNumber = picked.second
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) callPermission.launch(Manifest.permission.CALL_PHONE)
    }

    val emailBad = email.isNotBlank() && !Mail.isAddress(email)
    val coupleEmailBad = coupleEmail.isNotBlank() && !Mail.isAddress(coupleEmail)
    val tailscaleBad = tailscale.isNotEmpty() && !isIpv4(tailscale)
    val coupleTailscaleBad = coupleTailscale.isNotEmpty() && !isIpv4(coupleTailscale)
    val canSave = name.isNotBlank() && !emailBad && !coupleEmailBad && !tailscaleBad && !coupleTailscaleBad

    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    AlertDialog(
        onDismissRequest = onDismiss,
        // 기본 창은 가로 화면에서 좁아 칸 이름이 두 줄로 접힘 → 화면 폭의 92% (최대 600dp)
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        // 가로 화면은 높이가 낮아 칸이 2개쯤밖에 안 보이므로 큰 제목 줄을 빼고 (내용 맨 위에 작은 제목) 내용 칸을 넓게
        title = if (landscape) null else ({ Text(stringResource(R.string.user_title)) }),
        text = {
            // 가로 화면: 내용을 85% 크기로 (높이가 낮아 칸이 2개쯤만 보이던 것 → 3~4개)
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    if (landscape) androidx.compose.ui.unit.Density(base.density * 0.85f, base.fontScale) else base,
            ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (landscape) Text(stringResource(R.string.user_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                // ───── 사용자 ─────
                PartTitle("사용자")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.user_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; phoneNote = "" },
                        label = { Text("전화번호") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { askPhone() }) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = "폰에서 읽기")
                    }
                }
                if (phoneNote.isNotEmpty()) Note(phoneNote, error = true)
                EmailField("이메일 주소", email, emailServer, emailBad, onEmail = { v ->
                    email = v
                    // @ 뒤가 아는 곳이면 서버를 저절로 맞춤 (그 뒤 목록에서 바꿀 수 있음)
                    MailServer.guess(v)?.let { emailServer = it.name }
                }, onServer = { emailServer = it.name })
                val nate = MailServer.of(emailServer) == MailServer.Nate
                // 네이트는 앱 비밀번호가 없고 계정 비밀번호로 로그인
                PasswordField(if (nate) "계정 비밀번호" else "이메일 앱 비밀번호", emailPassword) { emailPassword = it }
                Note(
                    if (nate) "네이트 메일은 네이트 계정 비밀번호로 로그인합니다. 네이트 메일 환경설정에서 IMAP 사용을 켜야 합니다."
                    else "메일 서비스에서 만든 앱 비밀번호 (구글 · 야후는 꼭, 네이버 · 카카오는 2단계 인증을 켰으면). 네이버 · 카카오는 메일 환경설정에서 IMAP/SMTP 사용을 켜야 합니다.",
                )
                // 이메일 인증: 내 주소로 인증번호 6자리를 보내 받고, 사용자가 메일함에서 보고 넣으면 등록 완료
                EmailVerify(
                    name = name,
                    email = email.trim(),
                    server = MailServer.of(emailServer),
                    password = emailPassword.trim(),
                    verified = email.isNotBlank() && emailVerified.equals(email.trim(), ignoreCase = true),
                    onVerified = {
                        emailVerified = email.trim()
                        // 등록 완료: 사용자 이메일 · 서버 · 비밀번호를 바로 저장 (나머지는 저장된 그대로)
                        UserStore.save(
                            context,
                            UserStore.load(context).copy(
                                email = email.trim(),
                                emailServer = MailServer.of(emailServer),
                                emailPassword = emailPassword.trim(),
                                emailVerified = email.trim(),
                            ),
                        )
                    },
                )

                // ───── 커플 ─────
                SectionDivider(Color(0xFFFF6F91))
                PartTitle("커플")
                Text(stringResource(R.string.user_couple), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (coupleNumber.isBlank()) {
                        stringResource(R.string.user_couple_none)
                    } else {
                        "$coupleName  $coupleNumber".trim()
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
                    Text(stringResource(R.string.user_couple_pick))
                }
                EmailField("커플 이메일 주소", coupleEmail, coupleEmailServer, coupleEmailBad, onEmail = { v ->
                    coupleEmail = v
                    MailServer.guess(v)?.let { coupleEmailServer = it.name }
                }, onServer = { coupleEmailServer = it.name })
                // 커플 이메일 인증: 사용자 이메일에서 커플 이메일로 인증번호 6자리를 보내고, 커플에게 받아 넣으면 등록 완료
                EmailVerify(
                    name = name,
                    email = email.trim(),
                    server = MailServer.of(emailServer),
                    password = emailPassword.trim(),
                    couple = (coupleName.trim().ifBlank { coupleEmail.trim() }) to coupleEmail.trim(),
                    verified = coupleEmail.isNotBlank() && coupleEmailVerified.equals(coupleEmail.trim(), ignoreCase = true),
                    onVerified = {
                        coupleEmailVerified = coupleEmail.trim()
                        // 등록 완료: 커플 이메일 · 서버를 바로 저장 (나머지는 저장된 그대로)
                        UserStore.save(
                            context,
                            UserStore.load(context).copy(
                                coupleEmail = coupleEmail.trim(),
                                coupleEmailServer = MailServer.of(coupleEmailServer),
                                coupleEmailVerified = coupleEmail.trim(),
                            ),
                        )
                    },
                )
                PasswordField("커플 암호 (안 넣어도 됨)", coupleSecret) { coupleSecret = it }
                Note(
                    "두 폰의 [커플 등록] 에 똑같이 넣으면, [커플룩 보내기(이메일)] 로 받을 때 정말 커플 폰이 보낸 메일인지 확인합니다 " +
                        "(보낸 사람 주소는 꾸밀 수 있으므로). 받는 폰에 넣었으면 같은 암호로 보낸 메일만 받습니다.",
                )

                // ───── ip주소 테스트 (Tailscale: 내 주소 자동 감지 → 문자로 커플에게, 커플 주소 넣기 → 핑) ─────
                IpTest(
                    name = name,
                    coupleName = coupleName,
                    coupleNumber = coupleNumber,
                    my = tailscale,
                    onMy = { tailscale = it },
                    couple = coupleTailscale,
                    coupleBad = coupleTailscaleBad,
                    onCouple = { coupleTailscale = it },
                    verified = tailscale.isNotBlank() && coupleTailscale.isNotBlank() && tailscaleVerified == "$tailscale|$coupleTailscale",
                    onVerified = {
                        tailscaleVerified = "$tailscale|$coupleTailscale"
                        // 등록 완료: 두 주소를 바로 저장 (나머지는 저장된 그대로)
                        UserStore.save(
                            context,
                            UserStore.load(context).copy(
                                tailscale = tailscale,
                                coupleTailscale = coupleTailscale,
                                tailscaleVerified = "$tailscale|$coupleTailscale",
                            ),
                        )
                    },
                    onFailed = {
                        // 핑이 안 되면 등록 풀림 (저장된 것도)
                        if (tailscaleVerified.isNotEmpty()) {
                            tailscaleVerified = ""
                            UserStore.save(context, UserStore.load(context).copy(tailscaleVerified = ""))
                        }
                    },
                )

                // [커플 해제]: 이 폰의 커플 정보만 지움 (커플 정보가 있을 때만)
                if (coupleName.isNotBlank() || coupleNumber.isNotBlank() || coupleEmail.isNotBlank() || coupleTailscale.isNotBlank()) {
                    OutlinedButton(onClick = { confirmUnlink = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("커플 해제 (이 폰의 커플 정보 삭제)", color = Color(0xFFE53935))
                    }
                }

                // 텔레그램 연동: 봇 만들기 · 토큰 · 대화방 연결(자동) · 디버깅 정보 전송 · 시험 전송
                SectionDivider(Color(0xFF29B6F6))
                TelegramSetup(
                    token = tgToken, onToken = { tgToken = it },
                    chat = tgChat, onChat = { tgChat = it },
                    debug = tgDebug, onDebug = { tgDebug = it },
                )
                // 카카오톡 나에게 보내기 (CCTV 알림 · 디버깅 정보)
                SectionDivider(Color(0xFFFEE500))
                KakaoSetup()
            }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave, // 성명은 꼭, 이메일 · Tailscale 은 넣었으면 형식이 맞아야
                onClick = {
                    UserStore.save(
                        context,
                        UserInfo(
                            name = name.trim(),
                            phone = phone.trim(),
                            email = email.trim(),
                            emailServer = MailServer.of(emailServer),
                            emailPassword = emailPassword.trim(),
                            tailscale = tailscale,
                            coupleName = coupleName.trim(),
                            coupleNumber = coupleNumber.trim(),
                            coupleEmail = coupleEmail.trim(),
                            coupleEmailServer = MailServer.of(coupleEmailServer),
                            coupleTailscale = coupleTailscale,
                            coupleSecret = coupleSecret.trim(),
                            emailVerified = emailVerified,
                            coupleEmailVerified = coupleEmailVerified,
                            tailscaleVerified = tailscaleVerified,
                        ),
                    )
                    com.jwsft.couplelook.Telegram.save(context, tgToken, tgChat, tgDebug && tgToken.isNotBlank())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.user_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("커플을 해제할까요?") },
            text = {
                Text(
                    "이 폰에 저장된 커플 정보 (이름 · 전화번호 · 이메일 · Tailscale 주소 · 커플 암호) 를 지우고, " +
                        "커플룩 자동 받기 · 이메일로 받기도 끕니다.\n\n" +
                        "이미 커플에게 보낸 사진 · 동영상 · 음악은 상대방 폰 (갤러리 · 메일함) 에 남으며, 상대방이 직접 지워야 합니다.",
                    modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    UserStore.clearCouple(context)
                    confirmUnlink = false
                    Toast.makeText(context, "커플 정보를 지웠습니다", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) { Text("해제하고 삭제", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** "사용자" · "커플" 영역 제목. */
@Composable
private fun PartTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun Note(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else Color.Unspecified,
        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
    )
}

/** 이메일 주소 칸 + 오른쪽에 서버 목록 (naver · kakao · google · yahoo). */
@Composable
private fun EmailField(
    label: String,
    value: String,
    server: String,
    bad: Boolean,
    onEmail: (String) -> Unit,
    onServer: (MailServer) -> Unit,
) {
    // 아이디만 치고 @ 뒤 (도메인) 는 목록에서 고름. 저장은 예전처럼 "아이디@도메인" 한 줄
    // 칸에 보이는 글자: 치는 동안은 '@…' 도 그대로 두고 (한 글자씩 쳐도 @ 가 사라지지 않게), 칸을 떠나면 @ 앞만 남김
    var raw by remember { mutableStateOf(value.substringBefore('@')) }
    var domain by remember {
        mutableStateOf(
            value.substringAfter('@', "").ifBlank { MailServer.of(server)?.domain ?: EMAIL_DOMAINS.first() },
        )
    }
    var open by remember { mutableStateOf(false) }
    fun emit(newId: String, newDomain: String) {
        onEmail(if (newId.isBlank()) "" else "$newId@$newDomain")
        MailServer.guess("x@$newDomain")?.let(onServer)
    }
    // 1줄 = 아이디, 2줄 = @도메인 (세로 화면에서도 칸이 좁아지지 않게)
    Column(modifier = Modifier.padding(top = 4.dp)) {
        OutlinedTextField(
            value = raw,
            onValueChange = { typed ->
                raw = typed.filterNot { it.isWhitespace() }
                // 주소 전체를 치거나 붙여 넣었으면 @ 뒤는 도메인으로
                val d = raw.substringAfter('@', "")
                if (d.isNotBlank()) domain = d.lowercase()
                emit(raw.substringBefore('@'), domain)
            },
            label = { Text("${label.removeSuffix(" 주소")} 아이디", maxLines = 1) }, // "이메일 아이디" (짧게: 세로 화면 · 큰 글씨에서 두 줄 안 되게)
            singleLine = true,
            isError = bad,
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (!it.isFocused) raw = raw.substringBefore('@') },
        )
        Box(modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(
                onClick = { open = true },
                contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("도메인", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                Text(
                    "@$domain",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                EMAIL_DOMAINS.forEach { d ->
                    DropdownMenuItem(
                        text = { Text("@$d") },
                        onClick = { open = false; domain = d; raw = raw.substringBefore('@'); emit(raw, d) },
                    )
                }
            }
        }
    }
    if (bad) Note("이메일 아이디 형식이 아닙니다 (예: abc)", error = true)
}

/** [EmailField] 의 @ 뒤 목록 (서버는 도메인으로 저절로: 다음 · 한메일 = 카카오 메일). */
private val EMAIL_DOMAINS = listOf("nate.com", "naver.com", "kakao.com", "daum.net", "hanmail.net", "gmail.com", "yahoo.com")

/** 비밀번호 칸 (눈 아이콘으로 보이기 · 가리기). */
@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

/**
 * Tailscale 주소 칸: [___].[___].[___].[___] (숫자 0~255, 3자리를 넣거나 . 을 누르면 다음 칸으로).
 * [value]: "100.101.102.103" 또는 빈 글자 (네 칸이 다 비면). 일부만 넣으면 "1.2.." 처럼 그대로 (→ 형식 오류 표시).
 * 커플 등록 창의 사용자 · 커플 Tailscale 주소와 [커플룩 자동 받기] 의 받을 주소가 함께 씀 ([trailing] = 오른쪽 [등록] 버튼 등).
 */
@OptIn(ExperimentalMaterial3Api::class) // OutlinedTextFieldDefaults.DecorationBox / Container
@Composable
internal fun IpBoxesField(
    label: String?,
    value: String,
    bad: Boolean,
    badText: String = "주소 형식이 아닙니다: 네 칸 모두 0~255 (예: 100.101.102.103), 안 쓰려면 네 칸 모두 비움",
    trailing: (@Composable () -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    val parts = remember(value) { value.split('.').let { p -> List(4) { p.getOrElse(it) { "" } } } }
    val focus = LocalFocusManager.current
    if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).widthIn(max = 320.dp)) {
            parts.forEachIndexed { i, part ->
                // 좁은 세로 화면에서도 3자리가 다 보이게 칸 안쪽 여백을 줄임 (OutlinedTextField 는 좌우 16dp 라 숫자가 잘림)
                val interaction = remember { MutableInteractionSource() }
                val colors = OutlinedTextFieldDefaults.colors()
                // 글자 크기를 크게 해 둔 폰에서도 "255" 가 칸 안에 다 들어가게: 칸 너비에 맞춰 글자를 줄임 (숫자 폭 ≈ 0.6 em)
                BoxWithConstraints(Modifier.weight(1f)) {
                val density = LocalDensity.current
                val base = MaterialTheme.typography.bodyLarge
                val fit = with(density) { ((maxWidth - 6.dp).toPx() / (3 * 0.62f)).toSp() }
                BasicTextField(
                    value = part,
                    onValueChange = { typed ->
                        val digits = typed.filter(Char::isDigit).take(3)
                        // . 은 숫자를 넣은 칸에서만 다음 칸으로 (3자리를 넣어 이미 넘어온 빈 칸에서 친 . 은 무시: "192." 가 칸을 건너뛰지 않게)
                        val next = typed.endsWith('.') && digits.isNotEmpty() && i < 3
                        val list = parts.toMutableList().also { it[i] = digits }
                        onChange(if (list.all { it.isEmpty() }) "" else list.joinToString("."))
                        if ((next || digits.length == 3) && i < 3) focus.moveFocus(FocusDirection.Next)
                    },
                    singleLine = true,
                    textStyle = base.copy(
                        fontSize = if (fit.value < base.fontSize.value) fit else base.fontSize,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = if (i < 3) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }),
                    interactionSource = interaction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    decorationBox = { inner ->
                        OutlinedTextFieldDefaults.DecorationBox(
                            value = part,
                            innerTextField = inner,
                            enabled = true,
                            singleLine = true,
                            visualTransformation = VisualTransformation.None,
                            interactionSource = interaction,
                            isError = bad,
                            colors = colors,
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 14.dp),
                            container = {
                                OutlinedTextFieldDefaults.Container(true, bad, interaction, Modifier, colors)
                            },
                        )
                    },
                )
                }
                if (i < 3) Text(".", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 1.dp))
            }
        }
        trailing?.invoke()
    }
    if (bad) Note(badText, error = true)
}


/**
 * [이메일 인증] 버튼 · [인증번호] 칸 · [확인] 버튼 (사용자 이메일 비밀번호 다음).
 *  1) [이메일 인증]: 앱이 인증번호 6자리를 사용자 계정으로 사용자 자신에게 보내고 (SMTP), 메일함에 왔는지 확인 (IMAP, 최대 30초)
 *  2) 안내 창 "메일함에서 비밀번호 6자리를 확인하여 입력하세요" [확인]
 *  3) 사용자가 인증번호 6자리를 넣고 [확인] → 보낸 번호와 같으면 등록 완료 ([onVerified]) + 안내 창 "이메일 설정에서 [imap 사용가능] 을 확인하세요"
 * 인증번호는 10분 동안만 쓸 수 있음. 주소 · 서버를 바꾸면 다시 인증.
 *
 * [couple] = (커플 이름, 커플 이메일) 이면 [커플 이메일 인증] (커플 이메일 도메인 다음):
 *  1) 앱이 인증번호 6자리를 사용자 계정 (SMTP) 에서 커플 이메일로 보냄 (받기 확인은 안 함: 커플 메일함이므로)
 *  2) 안내 창 "커플 XXXX님에게 비밀번호 6자리를 이메일로 보냈습니다. 그 번호를 확인하여 입력하세요" [확인]
 *  3) [커플 이메일 인증번호] 에 6자리를 넣고 [확인] → 같으면 커플 이메일 등록 완료 ([onVerified])
 */
@Composable
private fun EmailVerify(
    name: String,
    email: String,
    server: MailServer?,
    password: String,
    verified: Boolean,
    couple: Pair<String, String>? = null,
    onVerified: () -> Unit,
) {
    val target = couple?.second ?: email                    // 인증번호를 받을 주소
    val what = if (couple != null) "커플 이메일" else "이메일"
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }      // 보낸 인증번호 (안 보냈으면 빈 글자)
    var codeFor by rememberSaveable { mutableStateOf("") }   // 그 번호를 보낸 주소
    var sentAt by rememberSaveable { mutableStateOf(0L) }
    var input by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var statusOk by remember { mutableStateOf<Boolean?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var imapNotice by remember { mutableStateOf(false) }
    val ready = Mail.isAddress(email) && server != null && password.isNotBlank() && Mail.isAddress(target)

    Spacer(Modifier.height(6.dp))
    if (verified) {
        ResultLine("$what 인증됨 ($target)", true)
    } else if (couple != null && !ready && target.isNotBlank()) {
        Note("커플 이메일 인증은 사용자 이메일 · 비밀번호로 보냅니다 (위의 사용자 이메일을 먼저 넣으세요)")
    }
    OutlinedButton(
        enabled = ready && !busy,
        onClick = {
            busy = true
            statusOk = null
            status = "인증번호를 보내는 중…"
            scope.launch {
                val s = server!!
                val n = (100000..999999).random().toString()
                try {
                    if (couple == null) {
                        Mail.send(
                            s, email, password, listOf(email),
                            subject = "CoupleLook 이메일 인증번호 $n",
                            body = "CoupleLook 이메일 인증번호: $n\n\n앱의 [커플 등록] → [인증번호] 칸에 이 6자리를 넣고 [확인] 을 누르세요.\n" +
                                "(10분 동안 쓸 수 있습니다. 직접 요청하지 않았으면 이 메일을 지우세요.)",
                            fromName = name.ifBlank { "CoupleLook" },
                        )
                    } else {
                        val me = name.ifBlank { email }
                        Mail.send(
                            s, email, password, listOf(target),
                            subject = "CoupleLook 커플 이메일 인증번호 $n",
                            body = "${me}님이 CoupleLook 커플 등록에서 이 이메일 ($target) 을 커플 이메일로 등록하려고 보낸 인증번호입니다.\n\n" +
                                "커플 이메일 인증번호: $n\n\n이 6자리를 ${me}님에게 알려 주세요. (10분 동안 쓸 수 있습니다. 모르는 사람이면 이 메일을 지우세요.)",
                            fromName = name.ifBlank { "CoupleLook" },
                        )
                    }
                } catch (e: Exception) {
                    statusOk = false
                    status = "인증번호를 보내지 못함: ${e.message}"
                    busy = false
                    return@launch
                }
                code = n; codeFor = target; sentAt = System.currentTimeMillis(); input = ""
                if (couple != null) {
                    // 커플 메일함은 이 폰에서 못 보므로 받기 확인 없이 바로 안내
                    statusOk = null
                    status = "커플 이메일 인증번호를 보냈습니다 → $target"
                    notice = "커플 ${couple.first}님에게 비밀번호 6자리를 이메일로 보냈습니다. 그 번호를 확인하여 입력하세요"
                    busy = false
                    return@launch
                }
                // 받기: 내 메일함 (보낸메일함 빼고 모든 폴더) 에 왔는지 (최대 30초)
                val start = System.currentTimeMillis()
                var where: String? = null
                var recvError: String? = null
                while (where == null && recvError == null) {
                    val sec = (System.currentTimeMillis() - start) / 1000
                    status = "인증번호를 보냈습니다. 메일함에 왔는지 확인 중… (${sec}초)"
                    try {
                        val f = Mail.countAll(s, email, password, n)
                        if (f.count > 0) where = f.folder?.let { if (it.equals("INBOX", ignoreCase = true)) "받은편지함" else it } ?: "메일함"
                    } catch (e: Exception) {
                        recvError = e.message.orEmpty()
                    }
                    if (where == null && recvError == null) {
                        if (sec >= 30) break
                        delay(4_000)
                    }
                }
                when {
                    where != null -> { statusOk = true; status = "인증번호 메일이 ${where}에 왔습니다" }
                    recvError != null -> { statusOk = null; status = "인증번호를 보냈습니다 (받기 확인 못 함: $recvError)" }
                    else -> { statusOk = null; status = "인증번호를 보냈습니다 (30초 안에 메일함에서 아직 못 찾음, 조금 뒤 메일함을 보세요)" }
                }
                notice = "메일함에서 비밀번호 6자리를 확인하여 입력하세요"
                busy = false
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    ) { Text(if (busy) "보내는 중…" else "$what 인증") }
    val focus = LocalFocusManager.current
    val canCheck = code.isNotEmpty() && input.length == 6 && !busy
    fun check() {
        focus.clearFocus() // 자판을 닫아 결과 줄이 보이게
        when {
            codeFor != target -> { statusOk = false; status = "주소가 바뀌었습니다. [$what 인증] 을 다시 누르세요." }
            System.currentTimeMillis() - sentAt > 10 * 60_000L -> {
                statusOk = false; status = "인증번호 시간 (10분) 이 지났습니다. [$what 인증] 을 다시 누르세요."
            }
            input != code -> { statusOk = false; status = "인증번호가 맞지 않습니다" }
            else -> {
                code = ""; input = ""
                statusOk = true
                status = "$what 인증 완료: $target 을 등록했습니다"
                onVerified()
                if (couple == null) imapNotice = true
            }
        }
    }
    val field: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            value = input,
            onValueChange = { v -> input = v.filter(Char::isDigit).take(6) },
            label = { Text(if (couple != null) "커플 이메일 인증번호" else "인증번호", maxLines = 1) },
            singleLine = true,
            enabled = code.isNotEmpty(),
            // 자판의 [완료] = [확인] (세로 화면에서는 자판이 [확인] 버튼을 가림)
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canCheck) check() else focus.clearFocus() }),
            modifier = m,
        )
    }
    val confirm: @Composable (Modifier) -> Unit = { m ->
        Button(
            enabled = canCheck,
            onClick = { check() },
            modifier = m,
        ) { Text("확인") }
    }
    // 넓으면 (가로 화면) [인증번호 칸][확인] 한 줄, 좁으면 (세로 화면) 칸 한 줄 + [확인] 한 줄 ("커플 이메일 인증번호" 가 잘리지 않게)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 420.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                field(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                confirm(Modifier)
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                field(Modifier.fillMaxWidth())
                confirm(Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
    }
    if (status.isNotEmpty()) ResultLine(status, statusOk)

    notice?.let { NoticeDialog(it) { notice = null } }
    if (imapNotice) {
        val nate = server == MailServer.Nate
        NoticeDialog(
            "이메일 인증이 끝났습니다.\n\n이메일 설정에서 [imap 사용가능]을 확인하세요." +
                (if (nate) "" else "\n\n기타 이메일의 IMAP 설정 주소: (추후 안내 예정)"),
            link = if (nate) "네이트 IMAP 설정:" to "https://mail3.nate.com/app/option/out_imap" else null,
        ) { imapNotice = false }
    }
}

/**
 * [ip주소 테스트] (커플 등록 창, 예전 [메일 시험] 자리): 두 폰이 Tailscale 로 서로 닿는지.
 *  - 사용자 Tailscale 주소: 앱이 이 폰의 Tailscale 주소 (100.64.0.0/10) 를 자동으로 감지 (창을 열 때 · [다시 감지])
 *  - [문자로 커플에게 보내기]: 기본 문자 앱을 커플 번호 + "내 Tailscale 주소" 문구로 엶 (보내기는 사용자가)
 *  - 커플 Tailscale 주소: 커플이 문자로 보내 준 주소를 넣음 (📋 = 복사해 둔 문자에서 주소만 붙여넣기)
 *  - [테스트]: 두 주소가 있으면 커플 주소로 핑 (3번) → 정상이면 등록 완료 ([onVerified])
 */
@Composable
private fun IpTest(
    name: String,
    coupleName: String,
    coupleNumber: String,
    my: String,
    onMy: (String) -> Unit,
    couple: String,
    coupleBad: Boolean,
    onCouple: (String) -> Unit,
    verified: Boolean,
    onVerified: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detected by remember { mutableStateOf<String?>(null) }
    var detecting by remember { mutableStateOf(true) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var statusOk by remember { mutableStateOf<Boolean?>(null) }
    fun detect() {
        detecting = true
        scope.launch {
            val ip = withContext(Dispatchers.IO) { BgShare.tailscaleAddress() }
            detected = ip
            if (ip != null && ip != my) onMy(ip)
            detecting = false
        }
    }
    LaunchedEffect(Unit) { detect() }
    val myOk = isIpv4(my)
    val coupleOk = isIpv4(couple)
    // 커플 주소를 바꾸면 지난 결과 줄은 지움
    val setCouple: (String) -> Unit = { v -> if (v != couple) { status = ""; statusOk = null }; onCouple(v) }

    SectionDivider(Color(0xFF66BB6A))
    PartTitle("사용자와 커플의 ip주소 테스트")
    Note("두 폰이 Tailscale 로 서로 연결되는지 확인합니다: ① 내 주소를 문자로 커플에게 보냄 ② 커플이 문자로 보낸 주소를 넣음 ③ [테스트] (핑)")

    // 사용자 Tailscale 주소 (자동 감지)
    Text("사용자 Tailscale 주소 (자동 감지)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            when {
                detecting -> "감지 중…"
                myOk -> my
                else -> "없음"
            },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(enabled = !detecting, onClick = { detect() }) {
            Icon(Icons.Filled.Refresh, contentDescription = "다시 감지")
        }
    }
    if (!detecting && detected == null) {
        Note(
            if (myOk) "지금은 Tailscale 주소를 찾지 못해 저장된 주소를 보여 줍니다. Tailscale 앱을 켜고 로그인한 뒤 ⟳ 를 누르세요."
            else "Tailscale 주소를 찾지 못했습니다. Tailscale 앱을 켜고 로그인한 뒤 ⟳ 를 누르세요 ([커플] → TailScale 설치).",
            error = true,
        )
    }
    OutlinedButton(
        enabled = myOk,
        onClick = {
            val number = coupleNumber.filter { it.isDigit() || it == '+' }
            if (number.isEmpty()) {
                statusOk = false
                status = "커플 연락처가 없습니다. 위의 [연락처에서 선택] 으로 커플을 고르세요."
                return@OutlinedButton
            }
            val body = "[CoupleLook] ${name.ifBlank { "커플" }}님의 Tailscale 주소: $my\n" +
                "CoupleLook [커플] → [커플 등록] → [ip주소 테스트] 의 [커플 Tailscale 주소] 에 넣고 [테스트] 를 누르세요."
            try {
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).putExtra("sms_body", body),
                )
            } catch (e: ActivityNotFoundException) {
                statusOk = false
                status = "문자 앱을 찾을 수 없습니다"
            }
        },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), // 큰 글씨에서도 한 줄로
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("문자로 커플에게 보내기")
    }

    // 커플 Tailscale 주소 (문자로 받은 주소)
    IpBoxesField(
        "커플 Tailscale 주소 (커플에게 문자로 받은 주소)",
        couple,
        coupleBad,
        trailing = {
            IconButton(onClick = {
                // 복사해 둔 문자 (클립보드) 에서 100.x.x.x 주소만 꺼내 넣음
                val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                val ip = Regex("""\b(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})\b""").findAll(clip).map { it.value }
                    .firstOrNull { isIpv4(it) && it != my }
                if (ip != null) {
                    setCouple(ip)
                    statusOk = null
                    status = "복사해 둔 글에서 주소를 넣었습니다: $ip"
                } else {
                    statusOk = false
                    status = "복사해 둔 글에 주소가 없습니다 (커플이 보낸 문자를 길게 눌러 복사한 뒤 📋)"
                }
            }) { Icon(Icons.Filled.ContentPaste, contentDescription = "붙여넣기") }
        },
        onChange = setCouple,
    )
    if (verified) ResultLine("ip주소 등록됨 (나 $my ↔ 커플 $couple)", true)
    Button(
        enabled = myOk && coupleOk && !running,
        onClick = {
            running = true
            statusOk = null
            status = "핑 테스트 중… ($couple)"
            scope.launch {
                // 먼저 Tailscale 이 아는 기기인지 (아니면 핑이 Tailscale 이 아닌 길로 나가 엉뚱한 곳이 답할 수 있음)
                when (BgShare.inTailnet(context, couple)) {
                    null -> {
                        statusOk = false
                        status = "Tailscale 이 꺼져 있습니다. Tailscale 앱을 켜고 로그인한 뒤 다시 [테스트] 를 누르세요."
                        onFailed()
                        running = false
                        return@launch
                    }
                    false -> {
                        statusOk = false
                        status = "$couple 은 내 Tailscale 에 연결된 기기가 아닙니다. 주소가 맞는지, 커플 폰도 Tailscale 이 켜져 있고 " +
                            "같은 Tailscale 계정 (tailnet) 에 들어와 있는지 확인하세요."
                        onFailed()
                        running = false
                        return@launch
                    }
                    true -> Unit
                }
                val r = ping(couple)
                if (r.ok) {
                    statusOk = true
                    status = "핑 정상: $couple 이 Tailscale 로 응답함 (${r.detail}) → ip주소 등록 완료"
                    onVerified()
                } else {
                    statusOk = false
                    status = "핑 실패: $couple 이 응답하지 않음 (${r.detail}). 두 폰 모두 Tailscale 이 켜져 있고 같은 계정 (tailnet) 인지, 주소가 맞는지 확인하세요."
                    onFailed()
                }
                running = false
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) { Text(if (running) "테스트 중…" else "테스트") }
    if (status.isNotEmpty()) ResultLine(status, statusOk)
}

private class PingResult(val ok: Boolean, val detail: String)

/** [ip] 로 핑 3번 (폰의 ping 명령, 안 되면 InetAddress.isReachable). 하나라도 오면 ok. */
private suspend fun ping(ip: String): PingResult = withContext(Dispatchers.IO) {
    try {
        val p = ProcessBuilder("/system/bin/ping", "-c", "3", "-W", "3", ip).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        val got = Regex("""(\d+) (?:packets )?received""").find(out)?.groupValues?.get(1)?.toIntOrNull()
        if (got != null) {
            val avg = Regex("""= [\d.]+/([\d.]+)/""").find(out)?.groupValues?.get(1)?.toDoubleOrNull()
            return@withContext PingResult(
                got > 0,
                "3번 중 ${got}번 응답" + (if (avg != null) ", 평균 ${"%.0f".format(avg)} ms" else ""),
            )
        }
        throw IllegalStateException(out.lines().firstOrNull { it.isNotBlank() } ?: "ping 결과 없음")
    } catch (e: Exception) {
        val reach = runCatching { java.net.InetAddress.getByName(ip).isReachable(3000) }.getOrDefault(false)
        PingResult(reach, if (reach) "응답함" else "응답 없음 (${e.message ?: "ping 명령 실패"})")
    }
}

@Composable
private fun ResultLine(text: String, ok: Boolean?) {
    Text(
        (when (ok) { true -> "✅ "; false -> "❌ "; null -> "⏳ " }) + text,
        style = MaterialTheme.typography.bodySmall,
        color = if (ok == false) MaterialTheme.colorScheme.error else Color.Unspecified,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** 커플 등록 창의 영역 (커플 · ip주소 테스트 · 텔레그램 · 카카오톡) 사이의 굵은 색 구분선. */
@Composable
private fun SectionDivider(color: Color) {
    // 위아래로 빈 줄 하나씩 (본문 한 줄 높이만큼 더) + 굵은 선
    Spacer(Modifier.height(40.dp))
    HorizontalDivider(thickness = 10.dp, color = color)
    Spacer(Modifier.height(40.dp))
}
