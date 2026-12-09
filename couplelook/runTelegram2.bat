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

rem Check the bot token before sending (a blocked/invalid token stops here).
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
rem Show the bot name and the chat the APK will go to.
powershell -NoProfile -Command "$m = (Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_getme.json') | ConvertFrom-Json).result; Write-Host ('  봇 이름  : ' + $m.first_name + '  (@' + $m.username + ')'); try { $c = (Invoke-RestMethod ('https://api.telegram.org/bot' + $env:BOT_TOKEN + '/getChat?chat_id=' + $env:CHAT_ID)).result; $n = @($c.title, (($c.first_name + ' ' + $c.last_name).Trim())) | Where-Object { $_ } | Select-Object -First 1; if ($c.username) { $n = $n + '  (@' + $c.username + ')' }; Write-Host ('  받는 곳  : ' + $n + '  [' + $c.type + ']'); if ($c.type -eq 'private') { Write-Host ('  폰 텔레그램에서 [' + $m.first_name + '] 봇 대화방을 여세요') } } catch { Write-Host '  받는 곳  : (확인 실패)' }"

rem No build here: send the APK that is already built (run _BUILD_Telegram.BAT first).
if not exist "%APK%" (
    echo ■ APK 파일이 없습니다: %APK%
    echo   먼저 _BUILD_Telegram.BAT 로 빌드하세요
    pause
    exit /b 1
)
for %%F in ("%APK%") do echo APK 만든 시각: %%~tF

rem Delete the old result first, so a failed upload can never show an old "ok":true.
rem --max-time: stop instead of waiting forever (40MB at ~200KB/s is about 3-4 min).
for %%F in ("%APK%") do echo APK 크기: %%~zF bytes
echo 텔레그램으로 APK 전송 중... ^(크기에 따라 몇 분 걸릴 수 있음^)
del "%TEMP%\tg_clock.json" 2>nul
set "CURL_EXIT="
curl -s --connect-timeout 20 --max-time 600 -o "%TEMP%\tg_clock.json" -w "HTTP %%{http_code}, %%{time_total}s\n" -F "chat_id=%CHAT_ID%" -F "caption=Clock %DATE% %TIME%" -F "document=@%APK%;filename=CoupleLook.apk" "https://api.telegram.org/bot%BOT_TOKEN%/sendDocument"
set "CURL_EXIT=%errorlevel%"
if not "%CURL_EXIT%"=="0" (
    echo ■ 전송 실패 - curl 오류 코드 %CURL_EXIT% ^(28 = 시간 초과, 6/7 = 인터넷 연결 문제^)
    if exist "%TEMP%\tg_clock.json" type "%TEMP%\tg_clock.json"
    echo.
    pause
    exit /b 1
)
if not exist "%TEMP%\tg_clock.json" (
    echo ■ 전송 실패 - 텔레그램 응답이 없습니다
    pause
    exit /b 1
)
findstr /c:"\"ok\":true" "%TEMP%\tg_clock.json" >nul
if errorlevel 1 (
    echo ■ 전송 실패:
    type "%TEMP%\tg_clock.json"
    echo.
    pause
    exit /b 1
)
rem Show which chat the file actually went to (from Telegram's answer).
powershell -NoProfile -Command "$m = (Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_getme.json') | ConvertFrom-Json).result; $j = Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_clock.json') | ConvertFrom-Json; $c = $j.result.chat; $n = @($c.title, (($c.first_name + ' ' + $c.last_name).Trim())) | Where-Object { $_ } | Select-Object -First 1; if ($c.username) { $n = $n + '  (@' + $c.username + ')' }; Write-Host ('  보낸 봇  : ' + $m.first_name + '  (@' + $m.username + ')'); Write-Host ('  받은 곳  : ' + $n + '  [' + $c.type + ']'); Write-Host ('  파일     : ' + $j.result.document.file_name + '  / 설명: ' + $j.result.caption)"
echo 전송 완료 - 위 [받은 곳]의 봇 대화방에서 Clock.apk 를 받아 설치하세요
pause
