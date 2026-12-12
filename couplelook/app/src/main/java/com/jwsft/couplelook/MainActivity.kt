package com.jwsft.couplelook

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.Rational
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import com.jwsft.couplelook.split.SplitSide
import com.jwsft.couplelook.ui.AppListPanel
import com.jwsft.couplelook.ui.SplitDivider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.material3.ScaffoldDefaults
import com.jwsft.couplelook.split.opposite
import com.jwsft.couplelook.split.screenEdgeSides
import com.jwsft.couplelook.ui.BackgroundSlideshow
import com.jwsft.couplelook.ui.WebBackground
import com.jwsft.couplelook.ui.extractWebUrl
import com.jwsft.couplelook.ui.normalizeWebUrl
import android.widget.Toast
import android.net.Uri
import android.content.ComponentName
import android.os.Build
import androidx.compose.runtime.DisposableEffect
import com.jwsft.couplelook.auto.AlarmTone
import com.jwsft.couplelook.auto.AutoEvent
import com.jwsft.couplelook.auto.AutoRunScheduler
import com.jwsft.couplelook.auto.AutoStore
import com.jwsft.couplelook.auto.AutoUi
import com.jwsft.couplelook.auto.ClockWaker
import com.jwsft.couplelook.auto.FaceDownDetector
import com.jwsft.couplelook.auto.GreetingPlayer
import androidx.activity.viewModels
import com.jwsft.couplelook.ui.MusicViewModel
import com.jwsft.couplelook.ui.SleepTimer
import com.jwsft.couplelook.ui.SleepTimerEffect
import com.jwsft.couplelook.ui.WhiteNoise
import com.jwsft.couplelook.ui.Flashlight
import com.jwsft.couplelook.ui.NightLight
import com.jwsft.couplelook.ui.NightLightBackground
import com.jwsft.couplelook.ui.VideoBackground
import com.jwsft.couplelook.ui.VideoBackgroundViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.jwsft.couplelook.ui.ClockScreen
import com.jwsft.couplelook.widget.ClockWidgetProvider
import com.jwsft.couplelook.chime.ChimeScheduler
import com.jwsft.couplelook.ui.loadClockSettings
import com.jwsft.couplelook.ui.saveClockSettings
import com.jwsft.couplelook.ui.theme.ClockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 아직 평문으로 저장된 비밀번호 · 토큰이 있으면 암호화해서 다시 저장 (업데이트 직후 한 번)
        if (savedInstanceState == null) Thread { runCatching { Secrets.migrate(applicationContext) } }.start()
        // 앱을 새로 시작할 때 (회전 등으로 다시 만들어질 때 제외): 빠진 권한이 있으면 권한 설정 창
        if (savedInstanceState == null) com.jwsft.couplelook.ui.PermissionGuide.onAppStart(this)
        // 메인 화면 밖 재생 (음악·백색 소음): 알림 [정지] 가 이 재생기를 멈출 수 있게
        com.jwsft.couplelook.ui.BackgroundSound.music = music
        // 모든 테마가 검은 바탕: 상태바/내비게이션바도 투명 + 흰 아이콘
        val barStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        // 앱이 화면에 떠 있는 동안 화면이 꺼지지 않게 (앱을 나가면 자동 해제)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // 창 표면은 처음부터 반투명 형식으로 만든다. 창이 화면에 붙은 뒤에 setFormat 으로 바꾸면
        // 이미 만들어진 불투명 표면/렌더러가 그대로 남아 배경화면이 비치지 않는 기기가 있음.
        window.setFormat(PixelFormat.TRANSLUCENT)
        // 홈 화면 위젯을 다시 그림 (누르기 동작·성명·글자색).
        // 재부팅·앱 업데이트 뒤 위젯 갱신 신호가 늦거나 막혀도(삼성 절전 앱 등) 앱을 한 번 열면 복구됨
        ClockWidgetProvider.updateAll(this)
        // 시보 설정이 한 번도 저장된 적 없으면 기본값으로 강제 저장 (켜짐·매시 00분·괘종시계·끝까지·1~5시 건너뜀)
        // 하고, 어떤 소리인지 한 번 들려줌 (들어보기)
        val chimeFirst = com.jwsft.couplelook.chime.ChimeStore.ensureDefaults(this)
        // 시보 정각 알람 다시 맞춤 (강제 중지 등으로 알람이 지워졌어도 앱을 열면 복구)
        ChimeScheduler.update(this)
        if (chimeFirst) com.jwsft.couplelook.chime.ChimeService.preview(this)
        if (savedInstanceState == null) {
            // 앱이 꺼져 있을 때 시보·각종 알림으로 열림 → 메인 화면을 축소 화면(작은 창)으로 띄움
            // (이벤트 extra 를 receiveEvent 가 지우기 전에 판단)
            pipOnStart = startedByAlert(intent)
            updateHomeShortcut()
            receiveShared(intent) // 앱이 꺼져 있을 때 "공유 → 시계" 로 시작된 경우
            receiveWidget(intent) // 앱이 꺼져 있을 때 위젯을 눌러 시작된 경우
            receiveEvent(intent) // 자동 기능 이벤트(시보·약·차량·CCTV)로 시작된 경우
        }
        removeOldWifiData()
        removeOldGuardNfcData()
        // 자동 기능: 자동 실행 알람·대기 서비스를 다시 맞춤 (강제 중지 등으로 지워졌어도 복구)
        com.jwsft.couplelook.auto.ChargeWatch.update(this) // 충전 시작 때 시계 켜기 (켜 두었으면 예약 작업)
        AutoRunScheduler.update(this)
        com.jwsft.couplelook.schedule.ScheduleAlarm.update(this) // 시간표 알림
        Periodic.schedule(this) // 지킴이 (1시간마다 알람·감시 점검) + 새 버전 확인 (하루 1번)
        // 커플룩 자동 받기 (켜 두었으면 수신 서비스). 받은 것은 화면이 있는 동안 바로 틀고,
        // 앱이 꺼져 있는 동안 받은 것은 지금 틂
        com.jwsft.couplelook.ui.BgShare.update(this)
        com.jwsft.couplelook.ui.BgShare.listener = bgShareListener
        com.jwsft.couplelook.ui.BgShare.takePending(this).forEach(::applyReceivedBg)
        setContent {
            // [뒤로] 버튼: 열린 것을 한 단계씩 닫고, 메인 화면(아무것도 안 열림)에서 누르면 앱 종료.
            //  - 설정 창(AlertDialog 등)은 별도 창이라 창이 먼저 받음 → 창만 닫힘
            //  - 메뉴 팝업(InlineMenuLayer) → 한 단계 위 메뉴로 (영역 항목 → 영역 목록 → 닫힘)
            //  - 전용 메뉴·전체 메뉴 버튼 (ClockScreen) → 숨김
            //  - 그다음 = 여기: 앱 종료. 단 침입탐지(CCTV) 중에는 종료하지 않음 (침입자가 [뒤로] 로 화면을 치우지 못하게)
            BackHandler {
                if (com.jwsft.couplelook.auto.CctvUi.phase == com.jwsft.couplelook.auto.CctvPhase.Idle) finish()
            }

            var settings by remember { mutableStateOf(loadClockSettings(this)) }

            val context = this

            // 다른 앱에서 바로 받은 사진·동영상 → 곧바로 배경으로 (사진 여러 장 = 슬라이드쇼, 동영상 = 소리 켜고 재생)
            // 주의: sharedMedia 를 처리가 끝난 뒤에 비움. 먼저 비우면 이 LaunchedEffect 가 다시 시작되면서
            // 사진 복사(시간이 걸림) 중인 작업이 취소되어, 파일만 복사되고 배경은 바뀌지 않음.
            // 처리 중에 새로 공유받으면 키가 바뀌어 이 작업은 취소되고 새 것을 처리 (나중 것이 이김).
            LaunchedEffect(sharedMedia) {
                val m = sharedMedia ?: return@LaunchedEffect
                applySharedMedia({ settings }, m)?.let {
                    settings = it
                    saveClockSettings(context, it)
                }
                sharedMedia = null
            }
            // 커플이 보낸 시계 화면 설정을 받음 (ClockLook 이 이미 저장함) → 다시 읽어 바로 바꿈.
            // 배경 출처 (사진 · 동영상 · 인터넷 · 카메라) 는 받는 설정에 없으므로 저장된 값 그대로, 스크롤은 지금 상태 그대로
            LaunchedEffect(com.jwsft.couplelook.ui.ClockLook.applied) {
                if (com.jwsft.couplelook.ui.ClockLook.applied == 0) return@LaunchedEffect
                settings = loadClockSettings(context).copy(digitalScroll = settings.digitalScroll)
            }
            // 다른 앱에서 받은 인터넷 주소 → 주소 창 없이 곧바로 인터넷 배경 (소리 나옴)
            LaunchedEffect(sharedWeb) {
                val url = sharedWeb ?: return@LaunchedEffect
                sharedWeb = null
                // 인터넷 주소 입력 창은 "마지막으로 [열기] 한 주소" 를 먼저 채우므로, 공유받은 주소도 그 기록에 남김
                // (안 남기면 창을 열었을 때 예전 주소가 나와, 공유받은 주소가 들어오지 않은 것처럼 보임)
                com.jwsft.couplelook.ui.WebUrlMemory.save(context, normalizeWebUrl(url) ?: url)
                val next = com.jwsft.couplelook.ui.exclusiveBackground(
                    settings, settings.copy(webUrl = normalizeWebUrl(url) ?: url), context,
                )
                settings = next
                saveClockSettings(context, next)
                SleepTimer.releaseSoundOff() // 잠들기 타이머로 꺼 둔 동영상·인터넷 소리도 다시
            }

            // 투명도: 모든 배경(검정·카메라·이미지·동영상·인터넷)에 적용. 투명할수록 폰 배경화면이 비쳐 보임
            // (축소 화면일 때는 작은 창에 배경화면이 비치면 어색하므로 늘 불투명)
            val transparency = if (!inPip) settings.blackTransparency else 0f

            // 자체 화면 분할: 시계(배경 포함)를 고른 절반에만 그리고, 나머지 절반은 투명 → 폰 배경화면이 보임.
            // 화면을 돌리면 左↔上, 右↔下 로 자리를 맞춤. 축소 화면(PIP)에서는 분할하지 않음.
            // 고른 자리는 설정에 저장 → 앱을 다시 열어도 분할된 채로 시작 ([초기화] 하면 분할 해제)
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            // 시스템 화면 분할로 다른 앱과 나란히 떠 있으면(앱 목록에서 연 앱이 옆에 열린 경우 등) 자체 분할은 하지 않음
            val activeSplit = if (inPip || inMultiWindow) null else settings.splitSide?.forOrientation(landscape)

            val showWallpaper = transparency > 0f || activeSplit != null
            LaunchedEffect(showWallpaper) { setWallpaperVisible(showWallpaper) }

            // 시스템 분할이 끝나면 (폰의 가운데 구분선을 끝까지 끌기 등) 시계만 남김: 저장된 자체 분할(앱 목록)도 해제
            // (앱 목록·분할 세부 메뉴에서 연 앱이 닫혔을 때 앱 목록이 다시 나오지 않게)
            var wasMultiWindow by remember { mutableStateOf(inMultiWindow) }
            LaunchedEffect(inMultiWindow) {
                if (wasMultiWindow && !inMultiWindow && settings.splitSide != null) {
                    settings = settings.copy(splitSide = null)
                    saveClockSettings(context, settings)
                }
                wasMultiWindow = inMultiWindow
            }

            // 시계 / 앱 목록 비율: 구분선을 끄는 동안은 이 값만 바뀌고, 손을 떼면 설정에 저장
            var liveRatio by remember(settings.splitRatio) { mutableFloatStateOf(settings.splitRatio) }

            // 잠들기 타이머 진행 (음악·동영상 소리를 서서히 줄이고, 끝나면 끔)
            SleepTimerEffect(music, videoBackground)

            // 자동 기능 이벤트 처리 (시보·약 창·차량·CCTV)
            LaunchedEffect(AutoUi.pending) {
                val e = AutoUi.pending ?: return@LaunchedEffect
                AutoUi.pending = null
                handleEvent(e, settings) {
                    settings = it
                    saveClockSettings(context, it)
                }
            }
            // 안내는 30초 뒤 저절로 닫힘
            LaunchedEffect(AutoUi.banner) {
                if (AutoUi.banner != null) {
                    kotlinx.coroutines.delay(30_000L)
                    AutoUi.banner = null
                }
            }
            // 뒤집으면 무음 (앱이 떠 있는 동안): 엎으면 이 앱의 소리를 모두 끔
            val flipMute = remember(AutoStore.version) { AutoStore.load(context).flipMute }
            DisposableEffect(flipMute) {
                val d = if (flipMute) FaceDownDetector(context) {
                    com.jwsft.couplelook.chime.ChimeService.stop(context)
                    SleepTimer.muteNow()
                    GreetingPlayer.stop()
                    // 약 먹을 시간 알림 소리 · CCTV 경보음은 엎어도 끄지 않음 (항상 울림)
                    Toast.makeText(context, R.string.auto_flip_muted, Toast.LENGTH_SHORT).show()
                }.also { it.start() } else null
                onDispose { d?.stop() }
            }

            ClockTheme(darkTheme = true) {
                // 권한 설정 창 (시작할 때 빠진 권한이 있으면): [설정 열기] = 그 권한의 시스템 설정 화면
                com.jwsft.couplelook.ui.PermissionGuideDialog()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                val clockPart = liveRatio
                val listPart = 1f - liveRatio
                // 빈 쪽: 앱 목록 (누르면 그 앱을 엶)
                val appListArea = when (activeSplit) {
                    null -> null
                    SplitSide.Left -> Modifier.fillMaxHeight().fillMaxWidth(listPart).align(Alignment.CenterEnd)
                    SplitSide.Right -> Modifier.fillMaxHeight().fillMaxWidth(listPart).align(Alignment.CenterStart)
                    SplitSide.Top -> Modifier.fillMaxWidth().fillMaxHeight(listPart).align(Alignment.BottomCenter)
                    SplitSide.Bottom -> Modifier.fillMaxWidth().fillMaxHeight(listPart).align(Alignment.TopCenter)
                }
                if (appListArea != null && activeSplit != null) {
                    // 앱 목록이 화면 가장자리에 닿은 쪽에만 여백 (구분선 쪽에 상태바·내비게이션바 여백이 생기지 않게).
                    // safeDrawing = 시스템 바 + 카메라 구멍 + 키보드 (목록이 아래쪽이면 검색 키보드 위로 줄어듦)
                    AppListPanel(
                        appListArea.windowInsetsPadding(WindowInsets.safeDrawing.only(screenEdgeSides(activeSplit.opposite()))),
                        clockSide = activeSplit,
                    )
                }
                val clockArea = when (activeSplit) {
                    null -> Modifier.fillMaxSize()
                    SplitSide.Left -> Modifier.fillMaxHeight().fillMaxWidth(clockPart).align(Alignment.CenterStart)
                    SplitSide.Right -> Modifier.fillMaxHeight().fillMaxWidth(clockPart).align(Alignment.CenterEnd)
                    SplitSide.Top -> Modifier.fillMaxWidth().fillMaxHeight(clockPart).align(Alignment.TopCenter)
                    SplitSide.Bottom -> Modifier.fillMaxWidth().fillMaxHeight(clockPart).align(Alignment.BottomCenter)
                }
                Box(
                    clockArea
                        .clipToBounds() // 배경 사진·동영상·애니메이션이 나머지 절반으로 넘치지 않게
                        .background(Color.Black.copy(alpha = 1f - transparency)),
                ) {
                    // 배경 우선순위: 카메라 > 인터넷 > 동영상 > 이미지 > 검정
                    // (카메라 권한을 나중에 거두면 카메라는 건너뜀)
                    // CCTV 침입 탐지가 카메라를 쓰는 동안은 카메라 배경을 끔 (카메라는 한 곳만 쓸 수 있음)
                    val hasCamera = settings.cameraBg != com.jwsft.couplelook.ui.CameraBg.Off &&
                        com.jwsft.couplelook.ui.hasCameraPermission(context) &&
                        com.jwsft.couplelook.auto.CctvUi.phase == com.jwsft.couplelook.auto.CctvPhase.Idle
                    val hasWeb = normalizeWebUrl(settings.webUrl) != null
                    val hasVideo = settings.videoUris.isNotEmpty()
                    val showVideo = hasVideo && !hasWeb && !hasCamera
                    // 동영상 배경이 화면에 없으면 재생 멈춤 (회전으로 다시 불려도 보이는 중이면 그대로)
                    LaunchedEffect(showVideo) { if (!showVideo) videoBackground.clear() }

                    if (hasCamera || hasWeb || hasVideo || settings.backgroundVersion != 0L) {
                      // 배경 전체에 투명도 (카메라·동영상은 TextureView, 인터넷은 WebView 라 투명하게 합성됨)
                      Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - transparency }) {
                        when {
                            hasCamera ->
                                // 폰 카메라 실시간 영상 (화면에 보이는 동안만 카메라 켜짐)
                                com.jwsft.couplelook.ui.CameraBackground(settings.cameraBg, Modifier.fillMaxSize())
                            hasWeb ->
                                // 인터넷 주소(웹 페이지)를 내장 WebView 로
                                WebBackground(settings.webUrl, Modifier.fillMaxSize())
                            showVideo ->
                                // 여러 동영상을 이어서 반복 재생
                                VideoBackground(
                                    videoBackground, settings.videoUris, settings.videoSound, settings.videoRepeat,
                                    Modifier.fillMaxSize(),
                                )
                            else ->
                                // 배경 사진: 1장이면 고정, 여러 장이면 슬라이드쇼
                                BackgroundSlideshow(
                                    settings.backgroundVersion, settings.imageRepeat, settings.slideEffect,
                                    settings.slideSeconds,
                                    Modifier.fillMaxSize(),
                                )
                        }
                        // 시계·글자가 잘 보이도록 살짝 어둡게
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = BACKGROUND_DIM)),
                        )
                      }
                    }
                    // 수면등: 배경 위, 시계 밑에 단색 빛 (축소 화면에서는 끔)
                    if (NightLight.on && !inPip) {
                        NightLightBackground(
                            color = settings.nightColor,
                            brightness = settings.nightBrightness,
                            offTimer = settings.nightOffTimer,
                            onExit = { NightLight.on = false },
                        )
                    }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    // 자체 분할 중에는 시계가 화면 가장자리에 닿은 쪽에만 시스템 바 여백
                    // (예: 上 분할 시계는 화면 아래에 닿지 않으므로 내비게이션바 여백 없음 → 버튼 줄이 구분선 가까이)
                    contentWindowInsets = if (activeSplit == null) {
                        ScaffoldDefaults.contentWindowInsets
                    } else {
                        ScaffoldDefaults.contentWindowInsets.only(screenEdgeSides(activeSplit))
                    },
                ) { innerPadding ->
                    ClockScreen(
                        settings = settings,
                        onSettingsChange = {
                            settings = it
                            saveClockSettings(context, it)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        music = music,
                        video = videoBackground,
                        inPip = inPip,
                        onEnterPip = ::enterPip,
                        fullscreenRequest = widgetLaunch,
                        split = activeSplit,
                        onSplitChange = {
                            settings = settings.copy(splitSide = it)
                            saveClockSettings(context, settings)
                            // 시스템 분할 중 분할 해제 (스와이프·메뉴) → 시계만 전체 화면으로
                            if (it == null && inMultiWindow) exitSystemSplit()
                        },
                        inSystemSplit = inMultiWindow,
                        systemSplitSide = ::systemSplitSide,
                    )
                }
                }
                // 시계와 앱 목록 사이 구분선: 끌어서 비율 조절, 두 번 누르면 반반
                if (activeSplit != null) {
                    val vertical = activeSplit == SplitSide.Left || activeSplit == SplitSide.Right
                    SplitDivider(
                        side = activeSplit,
                        ratio = liveRatio,
                        totalPx = (if (vertical) constraints.maxWidth else constraints.maxHeight).toFloat(),
                        onRatioChange = { liveRatio = it },
                        onDragEnd = {
                            settings = settings.copy(splitRatio = liveRatio)
                            saveClockSettings(context, settings)
                        },
                        onReset = {
                            liveRatio = SplitSide.DEFAULT_RATIO
                            settings = settings.copy(splitRatio = SplitSide.DEFAULT_RATIO)
                            saveClockSettings(context, settings)
                        },
                    )
                }
                }
                // [커플] 메뉴 일의 안내 · 오류 메시지 (화면 가운데 큰 창, [확인] 으로 닫힘)
                com.jwsft.couplelook.ui.CoupleNotice.Host()
            }
        }
    }

    /**
     * 폰 배경화면을 앱 뒤에 보이게/안 보이게.
     * 투명도 0% 일 때는 끄고 창 바탕을 검정으로 → 배경화면을 그리는 부담이 없음.
     * (창 형식은 onCreate 에서 TRANSLUCENT 로 고정, 여기서는 플래그와 바탕만 바꿈)
     */
    private fun setWallpaperVisible(visible: Boolean) {
        if (visible) {
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        }
    }

    /** 축소 화면(화면 속 화면, PIP) 모드인지. 축소 중에는 버튼을 숨기고 시계만 보여 준다. */
    private var inPip by mutableStateOf(false)

    /** 시스템 화면 분할 중인지 (그때는 자체 분할 대신 시계를 창 전체에). */
    private var inMultiWindow by mutableStateOf(false)

    override fun onResume() {
        com.jwsft.couplelook.ui.CoupleNotice.foreground = true
        // 설정 화면에서 돌아옴 → 권한 설정 창이 다시 점검
        com.jwsft.couplelook.ui.PermissionGuide.tick++
        super.onResume()
        inMultiWindow = isInMultiWindowMode && !isInPictureInPictureMode
        tryPipOnStart()
    }

    /**
     * 시스템 화면 분할 중 시계 창이 놓인 자리 (화면 안에서 창의 위치로 판단). 분할 중이 아니면 null.
     * 창 폭이 화면보다 좁으면 左/右, 아니면 上/下.
     */
    private fun systemSplitSide(): SplitSide? {
        if (!inMultiWindow) return null
        val v = window.decorView
        if (v.width == 0 || v.height == 0) return null
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val (sw, sh) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
        val cx = loc[0] + v.width / 2f
        val cy = loc[1] + v.height / 2f
        return if (v.width < sw * 0.9f) {
            if (cx < sw / 2f) SplitSide.Left else SplitSide.Right
        } else {
            if (cy < sh / 2f) SplitSide.Top else SplitSide.Bottom
        }
    }

    /**
     * 시스템 화면 분할을 풀고 시계만 전체 화면으로. 앱이 분할을 직접 푸는 기능은 없으므로
     * 홈 화면으로 나가 분할을 접은 뒤 (옆 앱은 뒤로 감) 곧바로 시계를 다시 앞으로 띄움.
     */
    private fun exitSystemSplit() {
        val app = applicationContext
        // 깜빡임 줄이기: 화면 전환 효과(밀려나기·커지기 등) 없이 바꾸고, 홈 화면이 보이는 시간을 짧게
        val noAnim = android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                noAnim,
            )
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        android.os.Handler(mainLooper).postDelayed({
            runCatching {
                app.startActivity(
                    Intent(app, MainActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION,
                        ),
                    android.app.ActivityOptions.makeCustomAnimation(app, 0, 0).toBundle(),
                )
            }
        }, EXIT_SPLIT_RELAUNCH_MS)
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        inMultiWindow = isInMultiWindowMode && !isInPictureInPictureMode
    }

    /**
     * 축소 화면으로 전환: 다른 앱 위에 작은 창으로 시계가 떠 있음.
     * 창 비율: 디지털 = 가로로 긴 16:9, 아날로그/하이브리드 = 정사각형.
     * 작은 창을 누르면 나오는 확대 버튼으로 다시 전체 화면이 된다.
     */
    private fun enterPip(digital: Boolean) {
        val supported = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(if (digital) Rational(16, 9) else Rational(1, 1))
            .build()
        val ok = supported && runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (!ok) {
            Toast.makeText(this, getString(R.string.pip_failed, getString(R.string.app_name)), Toast.LENGTH_LONG).show()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    /** 다른 앱에서 공유받은 인터넷 주소 → 곧바로 인터넷 배경. */
    private var sharedWeb by mutableStateOf<String?>(null)

    /** 다른 앱에서 곧바로 받은 사진·동영상 (배경으로 처리할 것). */
    private class SharedMedia(val images: List<Uri>, val videos: List<Uri>)

    private var sharedMedia by mutableStateOf<SharedMedia?>(null)

    /**
     * "사진 및 동영상" 권한 (동영상 읽기): 있으면 공유받은 동영상(갤러리 등 폰 미디어 저장소의 것)을
     * 복사하지 않고 원본 주소 그대로 배경에 저장 → 앱을 다시 켜도 그 주소로 재생됨.
     * Android 13 이상 = READ_MEDIA_VIDEO, 12 이하 = READ_EXTERNAL_STORAGE.
     */
    private val videoReadPermission =
        if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_VIDEO
        else android.Manifest.permission.READ_EXTERNAL_STORAGE

    private fun hasVideoReadPermission() =
        androidx.core.content.ContextCompat.checkSelfPermission(this, videoReadPermission) == PackageManager.PERMISSION_GRANTED

    /** 권한을 묻는 동안 기다리는 공유받은 동영상. */
    private var pendingVideos: List<Uri> = emptyList()

    private val videoPermissionRequest =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
            // 허용하면 원본 주소 그대로, 거부하면 앱 안에 복사 ([applySharedMedia] 에서 판단)
            val v = pendingVideos
            pendingVideos = emptyList()
            if (v.isNotEmpty()) sharedMedia = SharedMedia(images = emptyList(), videos = v)
        }

    /** 폰 미디어 저장소(갤러리 등)의 주소인지: 이것만 권한으로 나중에도 읽을 수 있음. */
    private fun Uri.isMediaStore() = authority == android.provider.MediaStore.AUTHORITY

    /** 공유받은 동영상: 권한이 없으면 먼저 "사진 및 동영상" 권한을 물음 (한 번 거부하면 시스템이 더 묻지 않을 수 있음). */
    private fun receiveVideos(videos: List<Uri>) {
        if (videos.all { it.isMediaStore() } && !hasVideoReadPermission()) {
            pendingVideos = videos
            runCatching { videoPermissionRequest.launch(videoReadPermission) }
                .onFailure { sharedMedia = SharedMedia(images = emptyList(), videos = videos) }
        } else {
            sharedMedia = SharedMedia(images = emptyList(), videos = videos)
        }
    }

    /**
     * 받은 사진·동영상을 배경으로 바꾼 새 설정 (실패하면 안내하고 null).
     * 사진은 앱 안에 복사 (배경 사진 고르기와 같음). 동영상은 "사진 및 동영상" 권한이 있으면 원본 주소 그대로,
     * 없으면 앱 안에 복사 (공유받은 주소의 임시 권한은 앱을 다시 켜면 사라지므로). 다른 배경(카메라·인터넷 등)은 끔.
     */
    private suspend fun applySharedMedia(
        current: () -> com.jwsft.couplelook.ui.ClockSettings,
        m: SharedMedia,
    ): com.jwsft.couplelook.ui.ClockSettings? {
        if (m.images.isNotEmpty()) {
            // 여러 장은 줄여서 복사하는 데 몇 초 걸릴 수 있으므로 먼저 안내
            if (m.images.size > 1) {
                Toast.makeText(this, getString(R.string.share_images_preparing, m.images.size), Toast.LENGTH_SHORT).show()
            }
            val saved = com.jwsft.couplelook.ui.BackgroundStore.saveAll(this, m.images)
            if (saved == 0) {
                Toast.makeText(this, R.string.background_failed, Toast.LENGTH_SHORT).show()
                return null
            }
            if (saved > 1) Toast.makeText(this, getString(R.string.background_slideshow, saved), Toast.LENGTH_SHORT).show()
            // 복사하는 동안 설정이 바뀌었을 수 있으므로 지금 설정에 반영
            val s = current()
            return com.jwsft.couplelook.ui.exclusiveBackground(s, s.copy(backgroundVersion = System.currentTimeMillis()), this)
        }
        // "사진 및 동영상" 권한이 있고 모두 폰 미디어 저장소의 동영상이면 → 복사 없이 원본 주소 그대로.
        // 아니면 (권한 거부, 다른 앱 전용 주소) → 앱 안에 복사 (다음에 앱을 켜도 재생되도록)
        val keepOriginal = hasVideoReadPermission() && m.videos.all { it.isMediaStore() }
        val uris: List<String> = if (keepOriginal) {
            m.videos.map(Uri::toString)
        } else {
            Toast.makeText(this, R.string.share_video_preparing, Toast.LENGTH_SHORT).show()
            val files = com.jwsft.couplelook.ui.SharedVideoStore.copy(this, m.videos)
            if (files.isEmpty()) {
                Toast.makeText(this, R.string.video_failed, Toast.LENGTH_SHORT).show()
                return null
            }
            files.map { Uri.fromFile(it).toString() }
        }
        val s = current() // 복사하는 동안 설정이 바뀌었을 수 있으므로 지금 설정에 반영
        // 전에 고른 동영상의 읽기 권한은 반납
        s.videoUris.forEach {
            runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        SleepTimer.releaseSoundOff()
        return com.jwsft.couplelook.ui.exclusiveBackground(
            s,
            s.copy(videoUris = uris, videoSound = true),
            this,
        )
    }

    /**
     * 앱이 꺼져 있을 때 시보·각종 알림으로 열렸으면 true → 화면이 뜨면 축소 화면(작은 창)으로.
     * 화면을 만지면 취소 (큰 화면으로 쓰는 중). 분실 폰 찾기 알람은 알람음을 끄기 쉽도록 큰 화면 그대로.
     */
    private var pipOnStart = false

    /**
     * Wi-Fi 기능 삭제 (2026-12) 뒤 한 번만: 예전 Wi-Fi 기록, 출근·귀가 공유기 등록, [Wi-Fi 연결 때 시계 켜기],
     * 주차 때 저장한 주변 Wi-Fi·기지국을 지우고, 시스템에 걸어 둔 Wi-Fi 연결 감시도 풂.
     */
    private fun removeOldWifiData() {
        val autoPrefs = getSharedPreferences("auto", MODE_PRIVATE)
        if (autoPrefs.getBoolean("wifi_removed", false)) return
        runCatching {
            val pi = android.app.PendingIntent.getBroadcast(
                this, 31, Intent().setClassName(packageName, "com.jwsft.couplelook.auto.WifiReceiver"),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE,
            )
            getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(pi)
            pi.cancel()
        }
        deleteSharedPreferences("wifi_log")
        AutoStore.save(this, AutoStore.load(this)) // 출근·귀가·Wi-Fi 켜기 값이 빠진 채로 다시 저장
        autoPrefs.edit()
            .remove("last_place").remove("last_place_day").remove("greet_pending").remove("greet_pending_day")
            .remove("wifi_last_net").remove("wifi_last_net_at")
            .putBoolean("wifi_removed", true).apply()
        getSharedPreferences("car", MODE_PRIVATE).edit().remove("park_wifi").remove("park_cells").apply()
    }

    /**
     * 블루투스 기기·도난 방지, NFC칩·USIM 삭제 (2026-12) 뒤 한 번만: 저장된 기기·칩·카드·사용 내역을 지우고
     * 걸려 있던 도난 확인 알람을 풂.
     */
    private fun removeOldGuardNfcData() {
        val autoPrefs = getSharedPreferences("auto", MODE_PRIVATE)
        if (autoPrefs.getBoolean("guard_nfc_removed", false)) return
        runCatching {
            val pi = android.app.PendingIntent.getBroadcast(
                this, 71,
                Intent("com.jwsft.couplelook.action.BT_GUARD_CHECK").setClassName(packageName, "com.jwsft.couplelook.auto.BtGuardReceiver"),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            getSystemService(android.app.AlarmManager::class.java)?.cancel(pi)
            pi.cancel()
        }
        deleteSharedPreferences("bt_guard")
        deleteSharedPreferences("nfc_chip")
        autoPrefs.edit().putBoolean("guard_nfc_removed", true).apply()
    }

    private fun startedByAlert(intent: Intent?): Boolean {
        intent ?: return false
        val event = intent.getStringExtra(AutoEvent.EXTRA)
        // CCTV, "시계 켜기" (충전·부팅) 는 큰 화면 그대로
        if (event != null) return event !in setOf(
            AutoEvent.CHARGE, AutoEvent.BOOT, AutoEvent.CAR_ON,
            AutoEvent.CAR_OFF, AutoEvent.CCTV,
        )
        return intent.getBooleanExtra(com.jwsft.couplelook.chime.MedScheduler.EXTRA_OPEN, false) ||
            intent.getBooleanExtra(EXTRA_FROM_ALERT, false)
    }

    /** 잠금 화면이 풀리면 축소 화면으로 (잠금 화면 위에서는 작은 창이 뜰 수 없음). */
    private var unlockReceiver: android.content.BroadcastReceiver? = null

    private fun tryPipOnStart() {
        if (!pipOnStart) return
        val km = getSystemService(android.app.KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) {
            // 잠금이 풀리면 다시 시도 (그동안은 잠금 화면 위에 큰 화면으로)
            if (unlockReceiver == null) {
                val r = object : android.content.BroadcastReceiver() {
                    override fun onReceive(c: android.content.Context, i: Intent) {
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) tryPipOnStart()
                    }
                }
                unlockReceiver = r
                androidx.core.content.ContextCompat.registerReceiver(
                    this, r, android.content.IntentFilter(Intent.ACTION_USER_PRESENT),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }
            return
        }
        pipOnStart = false
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
        unlockReceiver = null
        // 화면이 다 뜬 뒤에 축소 (onResume 안에서 바로 하면 거절되는 기기가 있음)
        android.os.Handler(mainLooper).postDelayed({
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && !isInPictureInPictureMode) {
                enterPip(loadClockSettings(this).mode == com.jwsft.couplelook.ui.DisplayMode.Digital)
            }
        }, 600L)
    }

    /** 음악 재생기: 화면 회전으로 액티비티가 다시 만들어져도 유지. */
    private val music: MusicViewModel by viewModels()

    /** 배경(동영상) 재생기: 화면 회전으로 액티비티가 다시 만들어져도 유지. */
    private val videoBackground: VideoBackgroundViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        AutoUi.appVisible = true
        // 앱이 꺼져 있는 동안 생긴 "30분 지남" 팝업도 다시 읽어 띄움
        com.jwsft.couplelook.chime.MedLatePopup.version++
        // 텔레그램 연동: [앱 개발 디버깅 정보 전송] 을 켰으면 메인 화면이 나올 때마다 전송
        Telegram.onMainScreen(this, "화면 나옴")
        // 잠들기 타이머로 소리를 모두 끈 뒤 앱을 다시 열면 → 동영상·유튜브 소리를 원래대로
        // (음악·백색 소음은 멈춘 채로, 사용자가 다시 켤 때 나옴)
        SleepTimer.releaseSoundOff()
        music.onAppShown()
        // 앱으로 돌아옴 → 메인 화면 밖 재생 알림 끄기 (소리는 그대로 이어짐)
        com.jwsft.couplelook.ui.BackgroundSound.onAppShown(this)
        videoBackground.onAppShown()
        com.jwsft.couplelook.ui.SlideshowUi.onAppShown()
        WhiteNoise.onAppShown()
    }

    /** 커플룩 자동 받기으로 받은 것 → 공유로 받은 것과 똑같이 바로 틂 (음악 = 재생, 동영상 = 배경 동영상, 사진 = 슬라이드쇼). */
    private val bgShareListener: (com.jwsft.couplelook.ui.BgShare.Received) -> Unit = { applyReceivedBg(it) }

    private fun applyReceivedBg(r: com.jwsft.couplelook.ui.BgShare.Received) {
        val uris = r.files.map { Uri.fromFile(it) }
        when (r.kind) {
            com.jwsft.couplelook.ui.BgShare.Kind.Music -> music.play(uris)
            com.jwsft.couplelook.ui.BgShare.Kind.Video -> receiveVideos(uris)
            com.jwsft.couplelook.ui.BgShare.Kind.Images -> sharedMedia = SharedMedia(images = uris, videos = emptyList())
            com.jwsft.couplelook.ui.BgShare.Kind.Look -> Unit // 시계 설정은 받을 때 바로 씀 (ClockLook)
        }
    }

    override fun onDestroy() {
        if (com.jwsft.couplelook.ui.BgShare.listener === bgShareListener) com.jwsft.couplelook.ui.BgShare.listener = null
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
        unlockReceiver = null
        // 화면이 완전히 닫히면 (회전 제외) 음악 재생기도 사라지므로 연결을 끊음
        if (!isChangingConfigurations && com.jwsft.couplelook.ui.BackgroundSound.music === music) {
            com.jwsft.couplelook.ui.BackgroundSound.music = null
        }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        com.jwsft.couplelook.ui.CoupleNotice.foreground = false
    }

    override fun onStop() {
        super.onStop()
        AutoUi.appVisible = false
        // 화면 회전 때문에 잠깐 멈추는 경우는 제외하고, 앱을 나가면 동영상 배경 일시정지 (음악·백색 소음은 계속)
        if (!isChangingConfigurations) {
            videoBackground.onAppHidden()
            com.jwsft.couplelook.ui.SlideshowUi.onAppHidden() // 슬라이드쇼도 동영상처럼 멈춤
            // 음악·백색 소음은 멈추지 않고 계속 (알림 [정지] 로 멈춤). 동영상 배경은 화면용이라 멈춤
            com.jwsft.couplelook.ui.BackgroundSound.onAppHidden(this)
            Flashlight.turnOff(this) // 손전등은 앱을 나가면 끔 (배터리·발열)
            clearShowWhenLocked()
        }
    }

    /** 앱이 떠 있을 때 "공유 → 시계" 로 돌아온 경우 (singleTask). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShared(intent)
        receiveWidget(intent)
        receiveEvent(intent)
    }

    /** 위젯을 눌러 들어올 때마다 1씩 커짐 → 시계 화면이 버튼을 숨긴 전체화면으로 바뀜. */
    private var widgetLaunch by mutableIntStateOf(0)

    /**
     * 이벤트(시보·약·차량·CCTV)로 열린 상태.
     * 이때는 화면 켜짐 유지를 끄고 시스템 화면 꺼짐 시간을 따름. 화면을 만지면 다시 평소처럼 켜짐 유지.
     */
    private var eventMode = false

    /** 자동 기능 이벤트로 열림 → 잠금 화면 위로 화면을 켜고, 처리할 이벤트를 넘김. */
    private fun receiveEvent(intent: Intent?) {
        val event = intent?.getStringExtra(AutoEvent.EXTRA) ?: return
        intent.removeExtra(AutoEvent.EXTRA) // 회전 등으로 다시 처리하지 않게
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        // 그 뒤 화면 꺼짐은 시스템이 관리 (화면을 만지기 전까지).
        // 단, 시계를 이미 보고 있던 경우(화면 켜짐 + 이 창이 앞)는 평소처럼 켜짐 유지
        val watching = getSystemService(android.os.PowerManager::class.java)?.isInteractive == true && hasWindowFocus()
        if (!watching) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            eventMode = true
        }
        AutoUi.pending = event
    }

    /** 이벤트로 열린 뒤 화면을 만지면: 알람음 끄기 + 다시 화면 켜짐 유지 (평소 시계처럼). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            pipOnStart = false // 큰 화면을 만지며 쓰는 중 → 축소하지 않음
            AlarmTone.stop()
            if (eventMode) {
                eventMode = false
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** 잠금 화면 위 표시는 이벤트 때만 (화면이 꺼지거나 앱을 나가면 원래대로). */
    private fun clearShowWhenLocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        if (eventMode) {
            eventMode = false
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /**
     * 출근·귀가 인사로 등록한 앱을 시계보다 앞에 띄움 (시간 제한 없이 그대로 둠, 시계가 다시 앞으로 오지 않음).
     * 시계가 앞으로 나오는 동작이 끝난 뒤(1초) 띄워서 순서가 뒤바뀌지 않게 하고,
     * 잠금 화면이면 시계만 잠금 위에 떠 있으므로 먼저 잠금을 풀어 달라고 한 뒤 띄움.
     */
    private fun launchInFront(cn: ComponentName) {
        val app = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        fun go() {
            // 시계를 잠금 화면 위에 띄우던 설정을 풀어야 앱이 시계 앞으로 옴
            clearShowWhenLocked()
            runCatching { startActivity(app) }
        }
        android.os.Handler(mainLooper).postDelayed({
            val km = getSystemService(android.app.KeyguardManager::class.java)
            if (km?.isKeyguardLocked == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                km.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = go()
                })
            } else {
                go()
            }
        }, 1_000L)
    }

    /** 이벤트별 처리 (화면이 뜬 뒤). [settings]·[updateSettings]: 블루투스 기기 연결 때 동영상 배경. */
    private fun handleEvent(event: String, settings: com.jwsft.couplelook.ui.ClockSettings, updateSettings: (com.jwsft.couplelook.ui.ClockSettings) -> Unit) {
        val auto = AutoStore.load(this)
        when (event) {
            AutoEvent.MEDICINE -> com.jwsft.couplelook.ui.MedicineUi.open = true
            // 매시 시보: 메인 화면 앞에 "N시를 알려드립니다" 팝업 (30초 뒤 저절로 닫힘)
            AutoEvent.CHIME -> com.jwsft.couplelook.ui.ChimePopup.show()
            // 30분 지남 팝업: 저장된 목록을 다시 읽어 메인 화면에 띄움
            AutoEvent.MEDICINE_LATE -> com.jwsft.couplelook.chime.MedLatePopup.version++
            // 충전 시작 / 부팅: 시계 화면 + 위쪽 안내
            AutoEvent.CHARGE, AutoEvent.BOOT -> AutoUi.banner = ClockWaker.eventTitle(this, event)
            AutoEvent.SCHEDULE -> {
                // 시간표 알림 팝업창: 위쪽 안내로 보여 줌
                com.jwsft.couplelook.schedule.ScheduleAlarm.takePopupText(this)?.let { AutoUi.banner = "⏰ $it" }
            }
            // 내 차 연결: 위쪽 안내 + (켜 두면) 음악 + (골라 두면) 앱 (내비 등)
            AutoEvent.CAR_ON -> {
                val car = com.jwsft.couplelook.auto.CarStore.load(this)
                AutoUi.banner = ClockWaker.eventTitle(this, event)
                if (car.playMusic && car.music.isNotEmpty()) music.play(car.music.map { Uri.parse(it) })
                ComponentName.unflattenFromString(car.app)?.let { launchInFront(it) }
            }
            // 내 차 끊김: 주차 위치를 구하는 동안 "주차 모드 입니다" 안내.
            // 음악은 일시정지 (차 스피커로 듣던 음악이 폰 스피커로 이어 나오지 않게, [재생] 으로 이어 듣기)
            AutoEvent.CAR_OFF -> {
                AutoUi.banner = ClockWaker.eventTitle(this, event)
                music.pauseIfPlaying()
            }
        }
    }

    private fun receiveWidget(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_FROM_WIDGET, false) == true) widgetLaunch++
        // 디버그 빌드 시험용: adb 로 "뒤집힘" 흉내 (am start --ez debug_face_down true|false)
        if (BuildConfig.DEBUG && intent?.hasExtra("debug_face_down") == true) {
            com.jwsft.couplelook.ui.FlipPause.faceDown = intent.getBooleanExtra("debug_face_down", false)
        }
        // CCTV 알림의 [침입탐지 종료] → 종료 암호 창
        if (intent?.getBooleanExtra(com.jwsft.couplelook.auto.CctvService.EXTRA_ASK_STOP, false) == true &&
            com.jwsft.couplelook.auto.CctvUi.phase != com.jwsft.couplelook.auto.CctvPhase.Idle
        ) {
            com.jwsft.couplelook.auto.CctvUi.askStop = true
        }
        // 약 알림을 눌러 열린 경우 → 약 먹는 시간 창
        if (intent?.getBooleanExtra(com.jwsft.couplelook.chime.MedScheduler.EXTRA_OPEN, false) == true) {
            com.jwsft.couplelook.ui.MedicineUi.open = true
        }
    }

    /**
     * 다른 앱에서 곧바로 받은 것 ("공유 → 시계", "다음으로 열기 → 시계"):
     *  - 음악 파일 (한 곡·여러 곡) → 바로 재생
     *  - 사진 1장 → 곧바로 배경 사진, 여러 장 → 곧바로 배경 슬라이드쇼
     *  - 동영상 → 곧바로 배경 동영상, 소리 켬 (여러 개면 이어서 재생)
     *  - 인터넷 주소 → 곧바로 인터넷 배경 (주소 창 없이, 소리 나옴)
     */
    private fun receiveShared(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE && action != Intent.ACTION_VIEW) return
        val uris = when (action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.streamUri())
            Intent.ACTION_SEND_MULTIPLE -> intent.streamUris()
            else -> listOfNotNull(intent.data)
        }.ifEmpty {
            // 일부 앱은 파일 목록을 EXTRA_STREAM 대신 ClipData 에만 담아 보냄
            if (action == Intent.ACTION_VIEW) emptyList() else intent.clipUris()
        }
        if (uris.isNotEmpty()) {
            // 파일마다 종류를 봄 (여러 종류를 함께 보내면 형식이 "*/*" 로 옴)
            val given = intent.type.orEmpty()
            fun typeOf(u: Uri) = runCatching { contentResolver.getType(u) }.getOrNull() ?: given
            val audio = uris.filter { typeOf(it).startsWith("audio/") }
            val images = uris.filter { typeOf(it).startsWith("image/") }
            val videos = uris.filter { typeOf(it).startsWith("video/") }
            when {
                audio.isNotEmpty() -> music.play(audio)
                videos.isNotEmpty() -> receiveVideos(videos)
                images.isNotEmpty() -> sharedMedia = SharedMedia(images = images, videos = emptyList())
                else -> Toast.makeText(this, R.string.share_unsupported, Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (action != Intent.ACTION_SEND) return
        // 인터넷 주소 공유 → 인터넷 배경 주소 창
        val url = extractWebUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        if (url != null) {
            sharedWeb = url
        } else {
            Toast.makeText(this, R.string.web_invalid, Toast.LENGTH_SHORT).show()
        }
    }

    /** relax 모드 유튜브: 주소를 유튜브 앱(없으면 브라우저)으로 엶. */
    private fun openYouTube(url: String) {
        val u = if (url.startsWith("http")) url else "https://$url"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this, R.string.youtube_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 예전 버전이 첫 실행 때 만들게 했던 홈 화면 바로가기가 있으면 이름만 앱 이름에 맞춰 고침.
     * (새로 만들라는 "홈 화면에 추가" 요청은 띄우지 않음: 설치하면 런처가 아이콘을 이미 만들어서 아이콘이 2개 됨)
     */
    private fun updateHomeShortcut() {
        if (!getSharedPreferences("clock_prefs", MODE_PRIVATE).getBoolean(KEY_SHORTCUT_REQUESTED, false)) return
        runCatching { ShortcutManagerCompat.updateShortcuts(this, listOf(homeShortcut())) }
    }

    /** 홈 화면 바로가기 (이름 = 앱 이름). */
    private fun homeShortcut(): ShortcutInfoCompat {
        val launchIntent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
        return ShortcutInfoCompat.Builder(this, "home_clock")
            .setShortLabel(getString(R.string.app_name))
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(launchIntent)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun Intent.streamUri(): Uri? = getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun Intent.streamUris(): List<Uri> =
        runCatching { getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) }.getOrNull().orEmpty()
            .ifEmpty { listOfNotNull(runCatching { streamUri() }.getOrNull()) } // 여러 개라면서 1개만 담아 보낸 경우

    /** ClipData 에 담긴 파일 주소들. */
    private fun Intent.clipUris(): List<Uri> {
        val clip = clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    companion object {
        /** 위젯에서 시작했다는 표시 (true 면 전체화면으로 시작). */
        const val EXTRA_FROM_WIDGET = "com.jwsft.couplelook.FROM_WIDGET"

        /** 알림(시보·시간표·안내 등)을 눌러 시작했다는 표시 (앱이 꺼져 있었으면 축소 화면으로 시작). */
        const val EXTRA_FROM_ALERT = "com.jwsft.couplelook.FROM_ALERT"

        const val KEY_SHORTCUT_REQUESTED = "home_shortcut_requested"

        /** 시스템 분할 해제: 홈으로 나간 뒤 시계를 다시 띄우기까지 기다리는 시간. */
        const val EXIT_SPLIT_RELAUNCH_MS = 150L

        /** 배경 사진 위에 덮는 검은색 투명도 (0 = 사진 그대로, 1 = 완전 검정). */
        const val BACKGROUND_DIM = 0.3f
    }
}
