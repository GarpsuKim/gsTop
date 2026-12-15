// RemoteSender - 웹캠 영상 원격 송신 (gsHomeManager 에서 분리된 모듈)
//
//  1) MJPEG HTTP 송신 (같은 PC / 같은 와이파이)  : MjpegServer.cpp. 외부 라이브러리 없음
//  2) WebRTC 송신 (인터넷 너머, PeerJS 클라우드 중계 서버 호환) : 이 파일의 .cpp. libdatachannel + nlohmann-json
//     빌드할 때 HAVE_LIBDATACHANNEL 이 정의되지 않으면 WebRTC 부분만 빠지고(안내 문구) 나머지는 그대로 동작한다.
//  받는 쪽: 카메라 플레이어 https://jwsft.github.io/camera/?rid=<내ID>&rk=<보안키>  (앞부분은 ini VIEWER_URL 로 바꿀 수 있음)
//  웹캠은 앱이 이미 쓰는 것을 CamShare 로 공유한다 (따로 열지 않음).
//  설정: gsHomeManager.ini [RemoteSender], 로그: log\RemoteSender.log
#pragma once
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#include <string>

namespace remote {

struct Settings {
    bool        webrtc    = false;   // WEBRTC=1     원격(WebRTC) 송신 켜짐
    std::string peerId;              // PEER_ID      "gshm-" + 영문 소문자/숫자 12자리 (처음 한 번 만들어 저장)
    std::string pin;                 // PIN          영문/숫자 16자리 보안 키
    bool        pinLocked = false;   // PIN_LOCKED=1 한 시청자 ID 가 5회 틀려 잠긴 키 ([키 새로 만들기] 로 해제)
    bool        mjpeg     = false;   // MJPEG=1      MJPEG HTTP 송신 켜짐
    int         mjpegPort = 8090;    // MJPEG_PORT
    bool        mjpegLan  = false;   // MJPEG_LAN=1  같은 와이파이 허용 (0.0.0.0)
    int         width = 640, height = 480, fps = 10, quality = 70;   // WIDTH / HEIGHT / FPS / QUALITY
    std::string viewerUrl;           // VIEWER_URL   카메라 플레이어 주소 (비어 있으면 kDefaultViewerUrl). 뒤에 ?rid=<ID>&rk=<키> 를 붙인다
};

constexpr const char* kDefaultViewerUrl = "https://jwsft.github.io/camera/";

Settings    LoadSettings();          // 비어 있는 PEER_ID / PIN 은 만들어 저장한다
void        SaveSettings(const Settings& s);
std::string IniPath();

// ---- WebRTC ----
bool        WebRtcBuilt();           // 이 exe 에 WebRTC(libdatachannel)가 들어 있는지
bool        StartWebRtc(std::string& err);
void        StopWebRtc();
bool        WebRtcRunning();
bool        RelayConnected();        // 중계 서버(0.peerjs.com) 에 등록됨 (OPEN 받음)
int         ViewerCount();           // 보안 키 확인을 통과한 시청자 수
std::string ViewerUrl();             // <VIEWER_URL>?rid=<ID>&rk=<KEY>
std::string RelayStatusText();       // UI 용 한 줄 상태
void        RegenerateKey();         // 새 보안 키 (잠금 해제, 기존 시청자 연결 끊음)

// ---- 앱 수명 ----
void Startup();                      // WinMain: 저장된 설정대로 자동 시작 (WEBRTC=1 / MJPEG=1)
void Shutdown();                     // WinMain 종료 직전: 모두 정리
void ShowDialog(HINSTANCE hi, HWND owner);   // 메뉴: 원격 영상 송신 창 (한 개만, 모델리스)
void CloseDialog();                          // 그 창이 떠 있으면 닫기 (Shutdown 이 부름)

}  // namespace remote
