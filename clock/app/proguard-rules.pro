# Project specific ProGuard rules.

# ---- 카카오 SDK (카카오톡으로 로그인 · 나에게 보내기) ----
# 카카오 개발자 문서 "프로젝트 설정 > 선택: 프로가드 규칙" 의 공식 규칙 그대로.
# https://developers.kakao.com/docs/ko/android/getting-started
# (2026-12-09 추가: 카카오 SDK 를 넣은 뒤 릴리스 빌드(R8)가 "Missing class" 로 실패했음.
#  디버그 빌드는 R8 을 안 써서 문제가 안 보였음)

# 카카오 서버 응답(JSON)을 담는 클래스의 필드 이름을 바꾸지 않게 → 바뀌면 로그인 토큰·동의 정보를 못 읽음
-keep class com.kakao.sdk.**.model.* { <fields>; }

# OkHttp 는 BouncyCastle · Conscrypt · OpenJSSE 가 있을 때만 쓰는 코드를 품고 있음. 이 앱엔 없음 (안드로이드 기본 TLS)
# https://github.com/square/okhttp/pull/6792
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.*
-dontwarn org.openjsse.**

# retrofit2 (with r8 full mode)
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-if interface * { @retrofit2.http.* public *** *(...); }
-keep,allowoptimization,allowshrinking,allowobfuscation class <3>
-keep,allowobfuscation,allowshrinking class retrofit2.Response
