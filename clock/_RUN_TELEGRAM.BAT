@echo off
chcp 65001 >nul
cd /d "%~dp0"
set "APK=app\build\outputs\apk\debug\app-debug.apk"

if not exist telegram_config.bat (
    echo telegram_config.bat 파일이 없습니다
    pause
    exit /b 1
)
call "%~dp0telegram_config.bat"
if "%BOT_TOKEN%"=="" (
    echo telegram_config.bat 에 BOT_TOKEN, CHAT_ID 를 입력하세요
    pause
    exit /b 1
)
if "%CHAT_ID%"=="" (
    echo telegram_config.bat 에 CHAT_ID 를 입력하세요
    pause
    exit /b 1
)

rem Check the bot token BEFORE building (a blocked/invalid token stops here, no build).
rem 1) format: digits ":" then letters  2) ask Telegram getMe -> must answer "ok":true
echo %BOT_TOKEN%| findstr /r /c:"^[0-9][0-9]*:[A-Za-z0-9_-][A-Za-z0-9_-]*$" >nul
if errorlevel 1 (
    echo ■ 텔레그램 봇 토큰 형식이 틀립니다 ^(숫자:영문 형식이어야 함^) - 빌드하지 않고 멈춥니다
    echo   telegram_config.bat 의 BOT_TOKEN 을 확인하세요
    pause
    exit /b 1
)
echo 텔레그램 봇 토큰 확인 중...
del "%TEMP%\tg_getme.json" 2>nul
curl -s -o "%TEMP%\tg_getme.json" "https://api.telegram.org/bot%BOT_TOKEN%/getMe"
findstr /c:"\"ok\":true" "%TEMP%\tg_getme.json" >nul
if errorlevel 1 (
    echo ■ 텔레그램이 이 봇 토큰을 받지 않습니다 - 빌드하지 않고 멈춥니다
    type "%TEMP%\tg_getme.json"
    echo.
    echo   telegram_config.bat 의 BOT_TOKEN 을 확인하세요 ^(인터넷 연결도 확인^)
    pause
    exit /b 1
)
echo 봇 토큰 확인 완료

call "%~dp0_BUILD_Telegram.BAT" nopause
if errorlevel 1 (
    pause
    exit /b 1
)

echo 텔레그램으로 APK 전송 중...
curl -s -o "%TEMP%\tg_clock.json" -F "chat_id=%CHAT_ID%" -F "caption=Clock %DATE% %TIME%" -F "document=@%APK%;filename=Clock.apk" "https://api.telegram.org/bot%BOT_TOKEN%/sendDocument"
findstr /c:"\"ok\":true" "%TEMP%\tg_clock.json" >nul
if errorlevel 1 (
    echo 전송 실패:
    type "%TEMP%\tg_clock.json"
    pause
    exit /b 1
)
echo 전송 완료 - 폰 텔레그램에서 Clock.apk 를 받아 설치하세요
pause
