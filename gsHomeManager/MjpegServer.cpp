// MjpegServer.cpp - MJPEG HTTP 송신 (설명은 MjpegServer.h)
#if defined(__has_include)
#  if __has_include(<bits/c++config.h>)
#    include <bits/c++config.h>
#    undef _GLIBCXX_EXTERN_TEMPLATE
#    define _GLIBCXX_EXTERN_TEMPLATE -1
#  endif
#endif
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include "MjpegServer.h"
#include "CamShare.h"

#include <algorithm>
#include <atomic>
#include <cctype>
#include <cstdio>
#include <list>
#include <mutex>
#include <string>
#include <thread>

namespace mjpeg {
namespace {

struct Conn {
    SOCKET s = INVALID_SOCKET;
    std::thread th;
    std::atomic<bool> done{false};
};

std::mutex             g_mx;            // 서버 시작/중지 + 접속 목록
SOCKET                 g_listen = INVALID_SOCKET;
std::thread            g_accept;
std::atomic<bool>      g_stop{false};
std::list<Conn*>       g_conns;
int                    g_port = 0;
bool                   g_lan = false;
bool                   g_wsa = false;
std::atomic<int>       g_viewers{0};

const char kCommon[] =
    "Access-Control-Allow-Origin: *\r\n"
    "Access-Control-Allow-Methods: GET, OPTIONS\r\n"
    "Access-Control-Allow-Headers: *\r\n"
    "Cache-Control: no-cache, no-store, must-revalidate\r\n"
    "Pragma: no-cache\r\n"
    "Connection: close\r\n";

bool SendAll(SOCKET s, const char* p, size_t n) {
    while (n > 0) {
        int r = send(s, p, (int)std::min<size_t>(n, 1 << 20), 0);
        if (r <= 0) return false;
        p += r;
        n -= (size_t)r;
    }
    return true;
}
bool SendStr(SOCKET s, const std::string& t) { return SendAll(s, t.data(), t.size()); }

void SendSimple(SOCKET s, const char* status, const char* type, const std::string& body) {
    std::string h = std::string("HTTP/1.1 ") + status + "\r\n" + kCommon + "Content-Type: " + type +
                    "\r\nContent-Length: " + std::to_string(body.size()) + "\r\n\r\n";
    if (SendStr(s, h)) SendStr(s, body);
}

// 요청 머리(빈 줄까지)를 읽는다. 최대 8KB / 5초
bool ReadRequest(SOCKET s, std::string& method, std::string& path) {
    std::string buf;
    char tmp[2048];
    while (buf.find("\r\n\r\n") == std::string::npos && buf.find("\n\n") == std::string::npos) {
        if (buf.size() > 8192) return false;
        int r = recv(s, tmp, sizeof tmp, 0);
        if (r <= 0) return false;
        buf.append(tmp, (size_t)r);
    }
    size_t sp1 = buf.find(' ');
    size_t sp2 = sp1 == std::string::npos ? sp1 : buf.find(' ', sp1 + 1);
    if (sp2 == std::string::npos) return false;
    method = buf.substr(0, sp1);
    path = buf.substr(sp1 + 1, sp2 - sp1 - 1);
    size_t q = path.find('?');           // 쿼리(?t=123 같은 캐시 무력화 값)는 무시
    if (q != std::string::npos) path.resize(q);
    for (auto& c : path) c = (char)tolower((unsigned char)c);
    return true;
}

void ServeVideo(SOCKET s) {
    std::string h = std::string("HTTP/1.1 200 OK\r\n") + kCommon +
                    "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n\r\n";
    if (!SendStr(s, h)) return;
    camshare::AddUser();
    ++g_viewers;
    uint64_t seq = 0;
    std::string jpeg;
    while (!g_stop) {
        if (!camshare::WaitJpeg(seq, 1000, jpeg)) continue;     // 카메라가 없으면 연결은 유지하고 기다린다
        std::string part = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + std::to_string(jpeg.size()) + "\r\n\r\n";
        if (!SendStr(s, part) || !SendAll(s, jpeg.data(), jpeg.size()) || !SendStr(s, "\r\n")) break;   // 시청자가 끊음
    }
    --g_viewers;
    camshare::RemoveUser();
}

void ServeSnapshot(SOCKET s) {
    camshare::AddUser();
    uint64_t seq = 0;
    std::string jpeg;
    bool ok = camshare::WaitJpeg(seq, 5000, jpeg);
    camshare::RemoveUser();
    if (!ok) {
        SendSimple(s, "503 Service Unavailable", "text/plain; charset=utf-8", "camera not available\n");
        return;
    }
    std::string h = std::string("HTTP/1.1 200 OK\r\n") + kCommon + "Content-Type: image/jpeg\r\nContent-Length: " +
                    std::to_string(jpeg.size()) + "\r\n\r\n";
    if (SendStr(s, h)) SendAll(s, jpeg.data(), jpeg.size());
}

void ServeConn(Conn* c) {
    SOCKET s = c->s;
    DWORD to = 5000;
    setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, (const char*)&to, sizeof to);
    to = 10000;
    setsockopt(s, SOL_SOCKET, SO_SNDTIMEO, (const char*)&to, sizeof to);
    BOOL nd = TRUE;
    setsockopt(s, IPPROTO_TCP, TCP_NODELAY, (const char*)&nd, sizeof nd);
    std::string method, path;
    if (ReadRequest(s, method, path)) {
        if (method == "OPTIONS") {
            std::string h = std::string("HTTP/1.1 204 No Content\r\n") + kCommon + "Content-Length: 0\r\n\r\n";
            SendStr(s, h);
        } else if (method != "GET" && method != "HEAD") {
            SendSimple(s, "405 Method Not Allowed", "text/plain; charset=utf-8", "method not allowed\n");
        } else if (path == "/video" || path == "/video.mjpg" || path == "/mjpeg") {
            ServeVideo(s);
        } else if (path == "/snapshot.jpg" || path == "/snapshot") {
            ServeSnapshot(s);
        } else if (path == "/" || path == "/index.html") {
            SendSimple(s, "200 OK", "text/html; charset=utf-8",
                       "<!doctype html><meta charset=utf-8><title>gsHomeManager</title>"
                       "<body style='margin:0;background:#111'><img src='/video' style='max-width:100%'></body>\n");
        } else {
            SendSimple(s, "404 Not Found", "text/plain; charset=utf-8", "not found (/video, /snapshot.jpg)\n");
        }
    }
    shutdown(s, SD_BOTH);                 // closesocket 은 ReapLocked 가 (Stop 의 shutdown 과 겹치지 않도록)
    c->done = true;
}

// 끝난 접속 스레드를 정리 (g_mx 를 잡은 상태에서)
void ReapLocked(bool all) {
    for (auto it = g_conns.begin(); it != g_conns.end();) {
        Conn* c = *it;
        if (all || c->done) {
            if (c->th.joinable()) c->th.join();
            closesocket(c->s);
            delete c;
            it = g_conns.erase(it);
        } else {
            ++it;
        }
    }
}

void AcceptLoop(SOCKET ls) {
    while (!g_stop) {
        sockaddr_in from = {};
        int fl = sizeof from;
        SOCKET s = accept(ls, (sockaddr*)&from, &fl);
        if (s == INVALID_SOCKET) {
            if (g_stop) break;
            Sleep(50);
            continue;
        }
        std::lock_guard<std::mutex> lk(g_mx);
        ReapLocked(false);
        if (g_conns.size() >= 32) {          // 비정상적으로 많은 접속은 거절
            closesocket(s);
            continue;
        }
        Conn* c = new Conn;
        c->s = s;
        g_conns.push_back(c);
        c->th = std::thread(ServeConn, c);
    }
}

}  // namespace

bool Start(int port, bool lan, std::string& err) {
    if (Running() && port == g_port && lan == g_lan) return true;
    Stop();
    if (port < 1 || port > 65535) {
        err = "포트 번호가 올바르지 않습니다 (1~65535)";
        return false;
    }
    std::lock_guard<std::mutex> lk(g_mx);
    if (!g_wsa) {
        WSADATA wd;
        if (WSAStartup(MAKEWORD(2, 2), &wd) != 0) {
            err = "WSAStartup 실패";
            return false;
        }
        g_wsa = true;
    }
    SOCKET ls = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP);
    if (ls == INVALID_SOCKET) {
        err = "socket() 실패 (" + std::to_string(WSAGetLastError()) + ")";
        return false;
    }
    BOOL ex = TRUE;
    setsockopt(ls, SOL_SOCKET, SO_EXCLUSIVEADDRUSE, (const char*)&ex, sizeof ex);
    sockaddr_in a = {};
    a.sin_family = AF_INET;
    a.sin_port = htons((u_short)port);
    a.sin_addr.s_addr = htonl(lan ? INADDR_ANY : INADDR_LOOPBACK);
    if (bind(ls, (sockaddr*)&a, sizeof a) != 0 || listen(ls, SOMAXCONN) != 0) {
        int e = WSAGetLastError();
        closesocket(ls);
        err = e == WSAEADDRINUSE ? "포트 " + std::to_string(port) + " 를 다른 프로그램이 쓰고 있습니다"
                                 : "포트 " + std::to_string(port) + " 열기 실패 (" + std::to_string(e) + ")";
        camshare::Log("MJPEG 서버 시작 실패: %s", err.c_str());
        return false;
    }
    g_listen = ls;
    g_port = port;
    g_lan = lan;
    g_stop = false;
    g_accept = std::thread(AcceptLoop, ls);
    camshare::Log("MJPEG 서버 시작: %s:%d", lan ? "0.0.0.0" : "127.0.0.1", port);
    return true;
}

void Stop() {
    std::thread acc;
    {
        std::lock_guard<std::mutex> lk(g_mx);
        if (g_listen == INVALID_SOCKET) return;
        g_stop = true;
        closesocket(g_listen);                    // accept() 를 깨움
        g_listen = INVALID_SOCKET;
        for (Conn* c : g_conns)
            if (!c->done) shutdown(c->s, SD_BOTH);  // recv/send 를 깨움 (닫기는 각 스레드가)
        acc = std::move(g_accept);
    }
    if (acc.joinable()) acc.join();
    std::lock_guard<std::mutex> lk(g_mx);
    ReapLocked(true);
    camshare::Log("MJPEG 서버 중지");
}

bool Running() {
    std::lock_guard<std::mutex> lk(g_mx);
    return g_listen != INVALID_SOCKET;
}
int  Port() { return g_port; }
bool Lan() { return g_lan; }
int  ClientCount() { return g_viewers; }

}  // namespace mjpeg
