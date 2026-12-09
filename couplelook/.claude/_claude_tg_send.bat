@echo off
chcp 65001 >nul
cd /d "%~dp0"
call :main > _claude_tg_send_log.txt 2>&1
exit /b

:main
set "APK=app\build\outputs\apk\debug\app-debug.apk"
echo SEND START %date% %time%
call "%~dp0telegram_config.bat"
for %%F in ("%APK%") do echo APK size=%%~zF bytes, modified=%%~tF
set "CAP=KJA시계 재전송 %TIME:~0,5%"
echo caption=%CAP%
curl -s --connect-timeout 20 --max-time 180 -o "%TEMP%\tg_clock2.json" -w "HTTP=%%{http_code} time=%%{time_total}s\n" -F "chat_id=%CHAT_ID%" -F "caption=%CAP%" -F "document=@%APK%;filename=KJA_CoupleLook.apk" "https://api.telegram.org/bot%BOT_TOKEN%/sendDocument"
echo CURL_EXIT=%errorlevel%
findstr /c:"\"ok\":true" "%TEMP%\tg_clock2.json" >nul && (echo RESULT=OK) || (echo RESULT=FAIL & type "%TEMP%\tg_clock2.json")
echo SEND END %date% %time%
exit /b
