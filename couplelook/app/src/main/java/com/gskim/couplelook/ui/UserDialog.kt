package com.gskim.couplelook.ui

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
import com.gskim.couplelook.DevTestAccount
import com.gskim.couplelook.Mail
import com.gskim.couplelook.MailServer
import com.gskim.couplelook.R
import com.gskim.couplelook.UserInfo
import com.gskim.couplelook.UserStore
import com.gskim.couplelook.isIpv4
import com.gskim.couplelook.readOwnPhoneNumber
import com.gskim.couplelook.readPickedPhone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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
 *           · 이메일 주소 + 서버 (naver · kakao · google · yahoo) · 이메일 앱 비밀번호 · Tailscale 주소 [ ].[ ].[ ].[ ]
 *  - 커플: 커플 연락처 (연락처 앱에서 선택, 위젯 두 번 누르기로 전화) · 이메일 주소 + 서버 · Tailscale 주소
 *  - 메일 시험: 사용자 계정으로 사용자 · 커플에게 시험 메일을 보내고 (SMTP), 사용자 메일함 모든 폴더에서 찾음 (IMAP, 네이버는 나에게 보낸 메일이 내게쓴메일함에 들어감)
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
    var coupleNumber by rememberSaveable { mutableStateOf(saved.coupleNumber) }
    var coupleEmail by rememberSaveable { mutableStateOf(saved.coupleEmail) }
    var coupleEmailServer by rememberSaveable { mutableStateOf(saved.coupleEmailServer?.name.orEmpty()) }
    var coupleTailscale by rememberSaveable { mutableStateOf(saved.coupleTailscale) }
    var coupleSecret by rememberSaveable { mutableStateOf(saved.coupleSecret) }
    val tg = remember { com.gskim.couplelook.Telegram.load(context) }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        // 기본 창은 가로 화면에서 좁아 칸 이름이 두 줄로 접힘 → 화면 폭의 92% (최대 600dp)
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        title = { Text(stringResource(R.string.user_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
                PasswordField("이메일 앱 비밀번호", emailPassword) { emailPassword = it }
                Note("메일 서비스에서 만든 앱 비밀번호 (구글 · 야후는 꼭, 네이버 · 카카오는 2단계 인증을 켰으면). 네이버 · 카카오는 메일 환경설정에서 IMAP/SMTP 사용을 켜야 합니다.")
                TailscaleField("Tailscale 주소 (안 넣어도 됨)", tailscale, tailscaleBad) { tailscale = it }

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
                TailscaleField("커플 Tailscale 주소 (안 넣어도 됨)", coupleTailscale, coupleTailscaleBad) { coupleTailscale = it }
                PasswordField("커플 암호 (안 넣어도 됨)", coupleSecret) { coupleSecret = it }
                Note(
                    "두 폰의 [커플 등록] 에 똑같이 넣으면, [커플룩 보내기(이메일)] 로 받을 때 정말 커플 폰이 보낸 메일인지 확인합니다 " +
                        "(보낸 사람 주소는 꾸밀 수 있으므로). 받는 폰에 넣었으면 같은 암호로 보낸 메일만 받습니다.",
                )

                // ───── 메일 시험 (보내기 · 받기) ─────
                MailTest(
                    name = name,
                    email = email.trim(),
                    server = MailServer.of(emailServer),
                    password = emailPassword,
                    coupleEmail = coupleEmail.trim().takeIf { Mail.isAddress(it) },
                )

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
                        ),
                    )
                    com.gskim.couplelook.Telegram.save(context, tgToken, tgChat, tgDebug && tgToken.isNotBlank())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.user_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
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
private val EMAIL_DOMAINS = listOf("naver.com", "kakao.com", "daum.net", "hanmail.net", "gmail.com", "yahoo.com")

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

/** 커플 등록 창의 Tailscale 주소 칸 (넣지 않아도 됨). */
@Composable
private fun TailscaleField(label: String, value: String, bad: Boolean, onChange: (String) -> Unit) =
    IpBoxesField(label, value, bad, onChange = onChange)

/**
 * [메일 시험]: 지금 넣은 사용자 계정 (저장 전이어도) 으로
 *  1) 보내기 (SMTP): 사용자 자신 + 커플 (주소가 있으면) 에게 시험 메일
 *  2) 받기: 개발자 메일 시험 계정 ([DevTestAccount], 디버그 앱의 [정보] 창에서 넣음) 이 사용자에게 시험 메일을 보내고,
 *     사용자 메일함 모든 폴더 (IMAP) 에서 그 메일 (제목의 받기 시험 번호) 을 찾을 때까지 최대 90초.
 *     (다른 사람이 보낸 메일을 받는지 = 커플룩 메일을 받는 것과 같은 길. 시험 계정이 없는 빌드면 1) 의 나에게 보낸 메일로 확인)
 */
@Composable
private fun MailTest(name: String, email: String, server: MailServer?, password: String, coupleEmail: String?) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var sendResult by remember { mutableStateOf("") }
    var recvResult by remember { mutableStateOf("") }
    var devNote by remember { mutableStateOf("") } // 개발자 시험 계정이 못 보냈을 때 그 이유
    var sendOk by remember { mutableStateOf<Boolean?>(null) }
    var recvOk by remember { mutableStateOf<Boolean?>(null) }
    val ready = Mail.isAddress(email) && server != null && password.isNotBlank()
    val context = LocalContext.current
    val dev = remember { DevTestAccount.active(context) } // 디버그 앱 + [정보] 에 넣었을 때만
    val devMail = dev?.first.orEmpty()

    SectionDivider(Color(0xFF66BB6A))
    PartTitle("메일 시험 (보내기 · 받기)")
    Note(
        if (ready) {
            "보내기: ${server!!.label} 계정 ($email) 으로 " + (if (coupleEmail != null) "나와 커플 ($coupleEmail) 에게" else "나에게") +
                " 시험 메일을 보냄. 받기: " +
                (if (devMail.isNotEmpty()) "개발자 시험 계정 ($devMail) 이 나에게 보낸 메일을" else "나에게 보낸 메일을") +
                " 내 메일함 (모든 폴더) 에서 받았는지 확인."
        } else {
            "사용자 이메일 주소 · 서버 · 앱 비밀번호를 넣으면 시험할 수 있습니다."
        },
    )
    OutlinedButton(
        enabled = ready && !running,
        onClick = {
            running = true
            sendOk = null; recvOk = null
            sendResult = "보내는 중…"; recvResult = ""; devNote = ""
            scope.launch {
                val s = server!!
                val token = "CL" + (100000..999999).random()
                val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                val to = listOfNotNull(email, coupleEmail).distinct()
                try {
                    Mail.send(
                        s, email, password.trim(), to,
                        subject = "CoupleLook 메일 시험 $token",
                        body = "CoupleLook 에서 보낸 시험 메일입니다.\n\n보낸 사람: ${name.ifBlank { email }} ($email)\n" +
                            "받는 사람: ${to.joinToString(", ")}\n메일 서버: ${s.label} (${s.smtpFor(email)})\n보낸 때: $now\n시험 번호: $token",
                        fromName = name.ifBlank { "CoupleLook" },
                    )
                    sendOk = true
                    sendResult = "보내기 성공 → ${to.joinToString(", ")}"
                } catch (e: Exception) {
                    sendOk = false
                    sendResult = "보내기 실패: ${e.message}"
                    if (devMail.isEmpty()) { running = false; return@launch } // 받기 시험도 내가 보낸 메일로 하므로 못 함
                }
                // 받기 시험 메일: 개발자 시험 계정 → 나 (다른 사람이 보낸 메일). 없으면 위에서 나에게 보낸 메일
                var find = token
                var fromWho = "나에게 보낸 메일"
                if (devMail.isNotEmpty()) {
                    find = "CR" + (100000..999999).random()
                    fromWho = "개발자 시험 계정 ($devMail) 이 보낸 메일"
                    recvResult = "개발자 시험 계정이 받기 시험 메일을 보내는 중…"
                    try {
                        Mail.send(
                            dev!!.third, devMail, dev.second, listOf(email),
                            subject = "CoupleLook 받기 시험 $find",
                            body = "CoupleLook [메일 시험] 의 받기 시험 메일입니다 (개발자 시험 계정이 자동으로 보냄).\n\n" +
                                "받는 사람: $email\n보낸 때: $now\n시험 번호: $find",
                            fromName = "CoupleLook 시험",
                        )
                    } catch (e: Exception) {
                        devNote = "개발자 시험 계정이 받기 시험 메일을 보내지 못함: ${e.message.orEmpty().substringBefore(" For more")}" +
                            (if (e.message.orEmpty().contains("limit", ignoreCase = true)) " (구글 하루 보내기 한도, 24시간 안에 풀림)" else "")
                        if (sendOk != true) { recvOk = false; recvResult = "받기 시험을 할 메일이 없습니다"; running = false; return@launch }
                        // 대신 위에서 나에게 보낸 메일로 받기 확인
                        find = token
                        fromWho = "나에게 보낸 메일"
                    }
                }
                val start = System.currentTimeMillis()
                try {
                    while (true) {
                        val sec = (System.currentTimeMillis() - start) / 1000
                        recvResult = "${fromWho}을 메일함 (보낸메일함 빼고 모든 폴더) 에서 찾는 중… (${sec}초)"
                        val f = Mail.countAll(s, email, password.trim(), find)
                        if (f.count > 0) {
                            val where = f.folder?.let { if (it.equals("INBOX", ignoreCase = true)) "받은편지함" else it } ?: "메일함"
                            recvOk = true
                            recvResult = "받기 성공: ${fromWho}을 $where 에서 찾음 (${(System.currentTimeMillis() - start) / 1000}초, ${s.imapFor(email)})"
                            break
                        }
                        if (sec >= 90) {
                            recvOk = false
                            recvResult = "받기: 로그인은 되었지만 90초 안에 메일함 (보낸메일함 빼고 모든 폴더) 에서 ${fromWho}을 못 찾음"
                            break
                        }
                        delay(5_000)
                    }
                } catch (e: Exception) {
                    recvOk = false
                    recvResult = "받기 실패: ${e.message}"
                }
                running = false
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (running) "시험 중…" else "메일 시험") }
    if (sendResult.isNotEmpty()) ResultLine(sendResult, sendOk)
    if (devNote.isNotEmpty()) ResultLine(devNote, false)
    if (recvResult.isNotEmpty()) ResultLine(recvResult, recvOk)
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

/** 커플 등록 창의 영역 (커플 · 메일 시험 · 텔레그램 · 카카오톡) 사이의 굵은 색 구분선. */
@Composable
private fun SectionDivider(color: Color) {
    // 위아래로 빈 줄 하나씩 (본문 한 줄 높이만큼 더) + 굵은 선
    Spacer(Modifier.height(40.dp))
    HorizontalDivider(thickness = 10.dp, color = color)
    Spacer(Modifier.height(40.dp))
}
