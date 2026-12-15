// CamShare - 앱이 이미 열어 둔 웹캠의 프레임을 원격 송신(MJPEG HTTP / WebRTC)과 나눠 쓰는 중계소.
//
//  - 카메라를 여는 쪽(tg::CameraCapture, ipcam::WebcamClient)은 프레임을 읽을 때마다 Publish() 로 원본(RGB32)을 넘긴다.
//    송신 사용자(시청자)가 없으면 Publish() 는 즉시 반환하므로 기존 기능의 부담은 없다.
//  - 카메라 주인(tg::CameraCapture)은 SetOwner() 로 "지금 한 장 읽어 줘(grab)" / "다 썼으니 놓아도 됨(release)" 함수를 등록한다.
//    송신 쪽은 카메라를 따로 열지 않고, 최근 프레임이 없을 때만 주인에게 grab 을 부탁한다.
//  - 펌프 스레드가 사용자가 있을 때만 fps 간격으로 프레임을 JPEG(WIC, 기본 640x480 / 품질 70, 200KB 초과 시 품질을 낮춰 재인코딩)로
//    한 번만 인코딩하고, 송신기들은 WaitJpeg() 로 같은 JPEG 를 가져간다.
#pragma once
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#include <cstdint>
#include <functional>
#include <string>

namespace camshare {

// ---- 카메라를 가진 쪽 ----
// data: RGB32(BGRX) 프레임, stride: 한 행 바이트 수, bottomUp: 첫 행이 화면 맨 아래 행이면 true. device: Media Foundation 장치 번호
void Publish(int device, const BYTE* data, LONG stride, UINT32 w, UINT32 h, bool bottomUp);
// 카메라 주인 등록. grab: 지금 프레임 1장을 읽어(그 과정에서 Publish 가 불림) 성공하면 true. release: 송신이 끝나 카메라가 더 필요 없을 때
void SetOwner(int device, std::function<bool()> grab, std::function<void()> release);
void ClearOwner();   // 주인이 카메라를 정리하기 전에 호출 (진행 중인 grab 이 끝날 때까지 기다림)

// ---- 송신 쪽 ----
struct Options {
    UINT   width    = 640;           // 이 크기 안에 비율을 유지해 축소 (확대는 하지 않음)
    UINT   height   = 480;
    int    fps      = 10;
    int    quality  = 70;
    size_t maxBytes = 200 * 1024;    // 이보다 크면 품질을 낮춰 다시 인코딩
};
void    Configure(const Options& o);
Options GetOptions();

void AddUser();      // 첫 사용자: 펌프 시작
void RemoveUser();   // 마지막 사용자: 펌프 중지 + 주인에게 release

// seq 보다 새 JPEG 가 나오면 jpeg 에 담고 seq 를 갱신해 true. timeoutMs 안에 없으면 false.
bool WaitJpeg(uint64_t& seq, DWORD timeoutMs, std::string& jpeg, UINT* w = nullptr, UINT* h = nullptr);
bool CameraOk();     // 최근에 프레임을 얻었는지 (false 면 카메라 없음/꺼짐)
bool HasOwner();     // 카메라 주인이 등록되어 있는지

void Shutdown();     // 앱 종료: 펌프 정리

// RemoteSender.log (exe 폴더\log) 에 한 줄 기록. UTF-8
void Log(const char* fmt, ...);

}  // namespace camshare
