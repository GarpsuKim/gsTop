import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ---- 버전 정보 (앱의 [정보] 창에 표시) ----
// 버전 이름 = 빌드 날짜 (예: 2026.11.26), 버전 번호 = yyMMdd (예: 261126, 날마다 커짐).
// git 커밋 번호 (예: a99d6bf, 커밋 안 한 변경이 있으면 끝에 +). git 이 없으면 "unknown".
val buildNow: LocalDateTime = LocalDateTime.now()
fun gitOutput(vararg args: String): String = try {
    providers.exec {
        commandLine("git", *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
} catch (e: Exception) {
    ""
}
val gitHash: String = gitOutput("rev-parse", "--short", "HEAD").ifBlank { "unknown" } +
    (if (gitOutput("status", "--porcelain", "--untracked-files=no").isNotBlank()) "+" else "")

// ---- 도움말: 프로젝트 맨 위의 README.md 를 앱 안(assets)에 넣음 → README 를 고치면 다음 빌드에 자동 반영 ----
abstract class CopyReadmeTask : DefaultTask() {
    @get:InputFile
    abstract val readme: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.mkdirs()
        readme.get().asFile.copyTo(File(out, "README.md"), overwrite = true)
    }
}
val copyReadme = tasks.register<CopyReadmeTask>("copyReadme") {
    readme.set(rootProject.layout.projectDirectory.file("README.md"))
}

// 앱 ID: Play 스토어·폰이 이 앱을 구분하는 고유 이름. Play 에 한 번 올리면 바꿀 수 없음.
// (2026-11-26 com.example.clock → io.github.garpsukim.clock: Play 는 com.example 을 받지 않음.
//  코드 위치 namespace 는 com.example.clock 그대로 → 화면 이름은 io.github.garpsukim.clock/com.example.clock.MainActivity)
val baseAppId = "io.github.garpsukim.clock"

android {
    namespace = "com.example.clock"
    compileSdk = 34

    defaultConfig {
        applicationId = baseAppId
        minSdk = 26
        targetSdk = 34
        // 버전 번호 = yyMMddHH (예: 26112715). 업로드·배포마다 커져야 하므로 시 단위까지 (하루 여러 번 배포 가능)
        versionCode = buildNow.format(DateTimeFormatter.ofPattern("yyMMddHH")).toInt()
        versionName = buildNow.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))
        // APK 에 넣을 CPU 종류: 요즘 폰 (arm64) 만. 글자 읽기(ML Kit) 엔진이 CPU 종류마다 약 7~12MB 라서,
        // 4종류를 다 넣으면 70MB 가 넘어 텔레그램 봇 전송 한도 (50MB) 를 넘음. 32비트 옛 폰·PC 에뮬레이터(x86) 는 설치 안 됨.
        ndk { abiFilters += listOf("arm64-v8a") }
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        buildConfigField("String", "BUILD_TIME", "\"${buildNow.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}\"")
        // 카카오 네이티브 앱 키 (카카오톡으로 로그인 · 나에게 보내기). 앱에 들어가도 되는 공개용 키 (REST 키·Client Secret 은 넣지 않음).
        // gradle.properties 의 kakao.nativeKey. 비어 있으면 카카오톡 기능이 꺼진 빌드.
        val kakaoKey = (project.findProperty("kakao.nativeKey") as String?)?.trim().orEmpty()
        buildConfigField("String", "KAKAO_NATIVE_KEY", "\"$kakaoKey\"")
        // 카카오 계정(웹) 로그인이 끝나고 앱으로 돌아오는 주소: kakao{네이티브 앱 키}://oauth
        manifestPlaceholders["kakaoScheme"] = if (kakaoKey.isNotEmpty()) "kakao$kakaoKey" else "kakaonokey"

        // 앱 이름 + 앱 ID 꼬리 (빌드 bat 마다 다르게 → 한 폰에 두 앱을 따로 설치 가능).
        // 빌드 bat 의 'set "AppIcon=..."' (앱 이름), 'set "AppIdSuffix=..."' (앱 ID 꼬리) 줄을 이 파일이 직접(UTF-8) 읽음.
        // bat → 환경 변수 → gradle 데몬으로 한글을 넘기면 깨지거나 데몬이 예전 값을 쓰는 일이 있어서,
        // bat 은 자기 파일 이름(영문)만 -PappNameBat=... 으로 넘기고, 값은 여기서 그 파일을 읽어 얻음.
        //   _BUILD_WIFI.BAT     (← _RUN_WIFI.BAT)     → io.github.garpsukim.clock.debug      (꼬리 없음 + 디버그 .debug)
        //   _BUILD_Telegram.BAT (← _RUN_TELEGRAM.BAT) → io.github.garpsukim.clock.kja.debug  (꼬리 .kja + 디버그 .debug)
        //   _BUILD_RELEASE.BAT  (배포용 릴리스)        → io.github.garpsukim.clock            (꼬리 없음)
        // -PappNameBat 없이 빌드하면 (gradlew 직접, Android Studio) _BUILD_WIFI.BAT. 파일이 없으면 기본 이름·꼬리 없음.
        val appNameBat = (project.findProperty("appNameBat") as String?)?.takeIf { it.isNotBlank() } ?: "_BUILD_WIFI.BAT"
        val buildBat = rootProject.file(appNameBat)
        val batLines = if (buildBat.exists()) buildBat.readLines(Charsets.UTF_8) else emptyList()
        fun batValue(key: String): String? =
            Regex("""^\s*set\s+"?\s*$key\s*=\s*"?([^"\r\n]*?)"?\s*$""", RegexOption.IGNORE_CASE)
                .let { re -> batLines.firstNotNullOfOrNull { re.find(it)?.groupValues?.get(1) } }
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        val appLabel = batValue("AppIcon") ?: "영원한 시계"
        // 꼬리는 ".영문소문자/숫자" 만 허용 (잘못 적으면 설치가 안 되므로 빌드를 멈춤)
        val idSuffix = batValue("AppIdSuffix")?.let { if (it.startsWith(".")) it else ".$it" }.orEmpty()
        require(idSuffix.isEmpty() || Regex("""(\.[a-z][a-z0-9_]*)+""").matches(idSuffix)) {
            "$appNameBat 의 AppIdSuffix 가 잘못됨: '$idSuffix' (예: .kja — 영문 소문자로 시작, 영문 소문자·숫자·_ 만)"
        }
        applicationIdSuffix = idSuffix
        logger.lifecycle("앱 이름(AppIcon) = $appLabel, 앱 ID = $baseAppId$idSuffix (디버그 빌드는 끝에 .debug)  ($appNameBat)")
        resValue("string", "app_name", appLabel)
    }

    // ---- 릴리스 서명 (GitHub Releases·Play 스토어 배포용) ----
    // 키 파일: -Pclock.keystore=경로 (기본 C:\Android\keys\garpsukim-release.jks, 프로젝트 밖이라 git 에 안 올라감), 별칭 garpsukim.
    // 비밀번호: 환경 변수 CLOCK_KEYSTORE_PASSWORD (_BUILD_RELEASE.BAT 이 매번 물어서 넘김, 어디에도 저장하지 않음).
    // 키 파일이나 비밀번호가 없으면 서명 설정을 만들지 않음 → 디버그 빌드는 그대로, 릴리스 빌드는 서명 안 된 APK.
    // ⚠ 이 키를 잃으면 이미 설치한 사용자에게 업데이트를 줄 수 없음 → 키 파일 + 비밀번호를 PC 밖에도 백업.
    val releaseKeystore = file(
        (project.findProperty("clock.keystore") as String?)?.takeIf { it.isNotBlank() }
            ?: "C:/Android/keys/garpsukim-release.jks",
    )
    val releasePassword = System.getenv("CLOCK_KEYSTORE_PASSWORD")?.takeIf { it.isNotEmpty() }
    val canSignRelease = releaseKeystore.exists() && releasePassword != null
    if (canSignRelease) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = "garpsukim"
                keyPassword = releasePassword // PKCS12 키 저장소는 키 비밀번호 = 저장소 비밀번호
            }
        }
    }

    buildTypes {
        // 디버그(개발·텔레그램 시험용)는 앱 ID 끝에 .debug → 배포용 릴리스(다른 서명 키)와 한 폰에 따로 함께 설치됨.
        // 같은 앱 ID 에 서명 키가 다르면 덮어 설치가 거부되기 때문 (2026-11-27)
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            if (canSignRelease) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true // BuildConfig.GIT_HASH, BUILD_TIME ([정보] 창)
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyReadme, CopyReadmeTask::outputDir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation("com.kakao.sdk:v2-user:2.20.1") // 카카오톡으로 로그인
    implementation("com.kakao.sdk:v2-talk:2.20.1") // 카카오톡 나에게 보내기
    implementation(libs.androidx.media3.exoplayer) // 배경(동영상) 재생
    implementation(libs.androidx.media3.ui)
    // CCTV 침입 탐지: 카메라 프레임 분석 + 짧은 동영상 녹화 (CameraX 1.3 = compileSdk 34)
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-video:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4") // 글자 읽기: 카메라 화면 (PreviewView)
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation(libs.commonmark) // 도움말: README.md → HTML
    implementation("com.google.mlkit:text-recognition-korean:16.0.1") // 글자 읽기: 카메라로 찍은 PC 화면의 비밀번호·주소 (폰 안에서, 인터넷 없이)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.androidx.work.runtime.ktx) // 네이버 일정 자동 동기화 (주기 작업, 인터넷 연결 때만, 실패하면 재시도)
    debugImplementation(libs.androidx.ui.tooling)
}
