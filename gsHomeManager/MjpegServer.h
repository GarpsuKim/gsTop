// MjpegServer - 같은 PC / 같은 와이파이용 MJPEG HTTP 송신 (외부 라이브러리 없이 Winsock)
//   GET /video         -> multipart/x-mixed-replace; boundary=frame 으로 JPEG 를 계속 전송 (CamShare 펌프의 fps)
//   GET /snapshot.jpg  -> 현재 프레임 JPEG 한 장
//   모든 응답에 Access-Control-Allow-Origin: * / Cache-Control: no-cache
//   기본은 127.0.0.1 에만 열고, lan=true 이면 0.0.0.0 (같은 와이파이의 다른 기기에서 접속 가능)
//   접속마다 스레드 1개. 끊긴 접속은 조용히 정리한다.
#pragma once
#include <string>

namespace mjpeg {

bool Start(int port, bool lan, std::string& err);   // 이미 같은 설정으로 돌고 있으면 그대로 true
void Stop();
bool Running();
int  Port();
bool Lan();
int  ClientCount();                                  // 지금 연결된 /video 시청자 수

}  // namespace mjpeg
