@echo off
chcp 65001
setlocal
cd /d "%~dp0"
set APP=gsHomeManager
set Launcher=gsHomeManagerLauncher
set ERR=build_ERR.txt

rem --- 필수 도구/입력 파일 확인
where g++ >nul 2>&1 || (echo [%APP%] g++ not found in PATH & pause & exit /b 1)
where windres >nul 2>&1 || (echo [%APP%] windres not found in PATH & pause & exit /b 1)
for %%f in (%APP%.cpp %APP%.rc %APP%.ico version.h) do if not exist %%f (echo [%APP%] missing file: %%f & pause & exit /b 1)

rem --- 원격 영상 송신 (별도 파일): CamShare / MjpegServer / RemoteSender / RemoteDialog
set REMOTE_SRC=CamShare.cpp MjpegServer.cpp RemoteSender.cpp RemoteDialog.cpp
for %%f in (%REMOTE_SRC%) do if not exist %%f (echo [%APP%] missing file: %%f & pause & exit /b 1)
rem     WebRTC(인터넷 송신)는 vcpkg 의 libdatachannel(x64-mingw-static) 이 있을 때만 포함. 없으면 MJPEG 만 들어간 exe 가 만들어진다.
rem     설치: vcpkg install libdatachannel nlohmann-json --triplet x64-mingw-static --host-triplet x64-mingw-static
if not defined VCPKG_ROOT set VCPKG_ROOT=C:\tools\vcpkg
set VCPKG_INST=%VCPKG_ROOT%\installed\x64-mingw-static
set RTC_FLAGS=
set RTC_LIBS=
if exist "%VCPKG_INST%\include\rtc\rtc.hpp" if exist "%VCPKG_INST%\include\nlohmann\json.hpp" (
    set RTC_FLAGS=-DHAVE_LIBDATACHANNEL -DRTC_STATIC -DRTC_ENABLE_WEBSOCKET=1 -DRTC_ENABLE_MEDIA=0 -I"%VCPKG_INST%\include"
    set RTC_LIBS=-L"%VCPKG_INST%\lib" -ldatachannel -ljuice -lusrsctp -lssl -lcrypto -lcrypt32 -lbcrypt -lws2_32 -liphlpapi
)
if defined RTC_FLAGS (echo [%APP%] WebRTC: libdatachannel 포함 ^(%VCPKG_INST%^)) else (echo [%APP%] WebRTC: libdatachannel 없음 - MJPEG 송신만 포함)

rem --- 실행 중인 시계가 exe 를 잠그고 있으면 링크가 Permission denied 로 실패하므로 먼저 종료
rem     (screen_telegram.exe 는 gsHomeManager.cpp 에 통합됨. 옛 exe 가 떠 있으면 텔레그램 getUpdates 409 충돌이 나므로 같이 종료)

taskkill /f /im %Launcher%.exe >nul 2>&1
taskkill /f /im %APP%.exe >nul 2>&1 && timeout /t 1 /nobreak >nul
if exist %ERR% del %ERR%

rem --- 1) 버전 리소스 (gsHomeManager.rc + version.h -> gsHomeManager_res.o)

@echo on
echo  ========================
windres -c 65001 -I. -O coff -i %APP%.rc -o %APP%_res.o > %ERR% 2>&1
if errorlevel 1 goto :fail

rem --- 2) 컴파일 + 링크 (-lwininet 은 불필요: wininet.dll 을 실행 중에 불러옴. 텔레그램 통합으로 -lwinhttp -lmfuuid -loleaut32 추가)
rem     원격 영상 송신 추가: %REMOTE_SRC% + -lwindowscodecs(WIC JPEG) -lbcrypt(난수) [+ libdatachannel]
g++ -Os -s -static -mwindows -Wl,--gc-sections %RTC_FLAGS% -o %APP%.exe %APP%.cpp %REMOTE_SRC% %APP%_res.o %RTC_LIBS% -lcomdlg32 -lole32 -loleaut32 -lcomctl32 -liphlpapi -lws2_32 -lbthprops -lgdiplus -lgdi32 -lwinhttp -lmfuuid -lwindowscodecs -lbcrypt -lcrypt32 >> %ERR% 2>&1
if errorlevel 1 goto :fail
@echo off

rem --- 성공: 경고가 있으면 보여 주고, 중간 파일/로그 정리
set VER=?
for /f "tokens=3" %%v in ('findstr /b /c:"#define APP_VERSION_STR" version.h') do set VER=%%~v
rem --- 새 version.txt 생성 (내용: version.h 의 APP_VERSION_STR). exe 와 함께 GitHub 에 올려야 launcher 가 갱신을 인식함
if not "%VER%"=="?" (>version.txt echo %VER%)
for %%f in (%ERR%) do if %%~zf gtr 0 (echo [%APP%] warnings: & type %ERR%)
del %APP%_res.o >nul 2>&1
del %ERR% >nul 2>&1
echo ================
for %%f in (%APP%.exe) do echo [%APP%] BUILD OK  v%VER%  %%~zf bytes
echo ================
pause
exit /b 0

:fail
echo [%APP%] Build FAILED. See %ERR%
start "" c:\Windows\system32\notepad.exe %APP%.cpp
start "" c:\Windows\system32\notepad.exe %ERR%
exit /b 1
