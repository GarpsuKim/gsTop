@echo off
chcp 65001 >nul
cd /d "%~dp0"
call :main > _claude_run_log.txt 2>&1
exit /b

:main
set "ADB=C:\Android\sdk\platform-tools\adb.exe"
set "APK=app\build\outputs\apk\debug\app-debug.apk"
set "ACTIVITY=com.gskim.couplelook.debug/com.gskim.couplelook.MainActivity"
set "ADDR="
for /f "usebackq delims=" %%a in ("adb_addr.txt") do if not defined ADDR set "ADDR=%%a"
echo RUN START %date% %time%
echo ADDR=%ADDR%
"%ADB%" connect %ADDR%
"%ADB%" devices -l
echo === install ===
"%ADB%" -s %ADDR% install -r "%APK%"
echo INSTALL_EXIT=%errorlevel%
echo === start ===
"%ADB%" -s %ADDR% shell am start -n %ACTIVITY%
echo START_EXIT=%errorlevel%
echo RUN END %date% %time%
exit /b
