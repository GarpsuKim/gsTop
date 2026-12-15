// RemoteSender.cpp - 웹캠 영상 원격 송신: 설정 / 수명 / WebRTC(PeerJS 호환) 송신 (설명은 RemoteSender.h)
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
#include <windows.h>
#include <bcrypt.h>
#include "RemoteSender.h"
#include "CamShare.h"
#include "MjpegServer.h"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#ifdef HAVE_LIBDATACHANNEL
#include <rtc/rtc.hpp>
#include <nlohmann/json.hpp>
#endif

namespace remote {

// ============================================================ 공통 도우미
namespace {

std::string ExeDir() {
    char p[MAX_PATH] = "";
    GetModuleFileNameA(nullptr, p, MAX_PATH);
    std::string d = p;
    size_t sl = d.find_last_of("\\/");
    return sl == std::string::npos ? std::string(".") : d.substr(0, sl);
}

// 암호학적 난수로 alphabet 에서 n 글자 (치우침 없이: 거절 샘플링)
std::string RandomString(size_t n, const char* alphabet) {
    const size_t m = strlen(alphabet);
    const unsigned limit = 256u - (256u % (unsigned)m);
    std::string out;
    while (out.size() < n) {
        unsigned char buf[64];
        if (BCryptGenRandom(nullptr, buf, sizeof buf, BCRYPT_USE_SYSTEM_PREFERRED_RNG) != 0) {
            for (auto& b : buf) b = (unsigned char)(GetTickCount64() * 2654435761u >> 13) ^ (unsigned char)rand();
        }
        for (unsigned char b : buf) {
            if (b >= limit) continue;
            out += alphabet[b % m];
            if (out.size() == n) break;
        }
    }
    return out;
}

const char kLower36[] = "abcdefghijklmnopqrstuvwxyz0123456789";
const char kAlnum62[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

std::string NewPeerId() { return "gshm-" + RandomString(12, kLower36); }
std::string NewPin() { return RandomString(16, kAlnum62); }

bool ValidId(const std::string& s) {
    if (s.size() != 17 || s.compare(0, 5, "gshm-") != 0) return false;
    for (size_t i = 5; i < s.size(); ++i)
        if (!strchr(kLower36, s[i])) return false;
    return true;
}
bool ValidPin(const std::string& s) {
    if (s.size() != 16) return false;
    for (char c : s)
        if (!c || !strchr(kAlnum62, c)) return false;
    return true;
}

const char kSec[] = "RemoteSender";

std::string IniGet(const char* key, const char* def) {
    char b[512] = "";
    GetPrivateProfileStringA(kSec, key, def, b, sizeof b, IniPath().c_str());
    std::string v = b;
    for (const char* mark : {" ;", " #", "\t;", "\t#"}) {     // 값 뒤 주석 제거
        size_t k = v.find(mark);
        if (k != std::string::npos) v.resize(k);
    }
    while (!v.empty() && (v.back() == ' ' || v.back() == '\t')) v.pop_back();
    while (!v.empty() && (v[0] == ' ' || v[0] == '\t')) v.erase(0, 1);
    return v;
}
int IniInt(const char* key, int def) {
    std::string v = IniGet(key, "");
    if (v.empty()) return def;
    if (v == "TRUE" || v == "true" || v == "True") return 1;
    if (v == "FALSE" || v == "false" || v == "False") return 0;
    return atoi(v.c_str());
}
void IniPut(const char* key, const std::string& v) { WritePrivateProfileStringA(kSec, key, v.c_str(), IniPath().c_str()); }

std::mutex g_setMx;   // 설정 읽기/쓰기 직렬화

}  // namespace

std::string IniPath() { return ExeDir() + "\\gsHomeManager.ini"; }

Settings LoadSettings() {
    std::lock_guard<std::mutex> lk(g_setMx);
    Settings s;
    s.webrtc    = IniInt("WEBRTC", 0) != 0;
    s.peerId    = IniGet("PEER_ID", "");
    s.pin       = IniGet("PIN", "");
    s.pinLocked = IniInt("PIN_LOCKED", 0) != 0;
    s.mjpeg     = IniInt("MJPEG", 0) != 0;
    s.mjpegPort = IniInt("MJPEG_PORT", 8090);
    s.mjpegLan  = IniInt("MJPEG_LAN", 0) != 0;
    s.width     = IniInt("WIDTH", 640);
    s.height    = IniInt("HEIGHT", 480);
    s.fps       = IniInt("FPS", 10);
    s.quality   = IniInt("QUALITY", 70);
    s.viewerUrl = IniGet("VIEWER_URL", "\x01");                 // \x01 = 키 없음 (빈 값과 구분)
    if (s.viewerUrl == "\x01") {                                 // 처음: 기본 주소를 ini 에 적어 두어 바꿀 수 있게 한다
        s.viewerUrl = kDefaultViewerUrl;
        IniPut("VIEWER_URL", s.viewerUrl);
    } else if (s.viewerUrl.empty()) {
        s.viewerUrl = kDefaultViewerUrl;
    }
    if (s.mjpegPort < 1 || s.mjpegPort > 65535) s.mjpegPort = 8090;
    if (!ValidId(s.peerId)) {
        s.peerId = NewPeerId();
        IniPut("PEER_ID", s.peerId);
        camshare::Log("내 ID 생성: %s", s.peerId.c_str());
    }
    if (!ValidPin(s.pin)) {
        s.pin = NewPin();
        IniPut("PIN", s.pin);
        IniPut("PIN_LOCKED", "0");
        s.pinLocked = false;
        camshare::Log("보안 키 생성");
    }
    return s;
}

void SaveSettings(const Settings& s) {
    std::lock_guard<std::mutex> lk(g_setMx);
    IniPut("WEBRTC", s.webrtc ? "1" : "0");
    IniPut("PEER_ID", s.peerId);
    IniPut("PIN", s.pin);
    IniPut("PIN_LOCKED", s.pinLocked ? "1" : "0");
    IniPut("MJPEG", s.mjpeg ? "1" : "0");
    IniPut("MJPEG_PORT", std::to_string(s.mjpegPort));
    IniPut("MJPEG_LAN", s.mjpegLan ? "1" : "0");
    IniPut("WIDTH", std::to_string(s.width));
    IniPut("HEIGHT", std::to_string(s.height));
    IniPut("FPS", std::to_string(s.fps));
    IniPut("QUALITY", std::to_string(s.quality));
    IniPut("VIEWER_URL", s.viewerUrl.empty() ? std::string(kDefaultViewerUrl) : s.viewerUrl);
}

// VIEWER_URL 뒤에 rid / rk 를 붙인다. 주소에 이미 ? 가 있으면 & 로 잇는다 (예: https://example.com/player?lang=ko)
std::string ViewerUrl() {
    Settings s = LoadSettings();
    std::string base = s.viewerUrl.empty() ? std::string(kDefaultViewerUrl) : s.viewerUrl;
    const size_t hash = base.find('#');                          // #조각 은 쿼리 뒤로 보낸다
    std::string frag;
    if (hash != std::string::npos) { frag = base.substr(hash); base.resize(hash); }
    const char sep = base.find('?') == std::string::npos ? '?' : (base.back() == '?' || base.back() == '&' ? '\0' : '&');
    std::string url = base;
    if (sep) url += sep;
    return url + "rid=" + s.peerId + "&rk=" + s.pin + frag;
}

static void ApplyOptions(const Settings& s) {
    camshare::Options o;
    o.width = (UINT)std::max(64, s.width);
    o.height = (UINT)std::max(48, s.height);
    o.fps = s.fps;
    o.quality = s.quality;
    camshare::Configure(o);
}

// ============================================================ WebRTC (PeerJS 호환)
#ifdef HAVE_LIBDATACHANNEL
namespace {

using json = nlohmann::json;

const char  kServer[]        = "wss://0.peerjs.com/peerjs?key=peerjs";
const int   kMaxViewers      = 3;          // 동시 시청자 (초과 시 busy)
const int   kMaxPeers        = 10;         // 보안 키 확인 전 연결까지 합친 상한 (넘는 OFFER 는 무시)
const int   kMaxPinFails     = 5;          // 같은 시청자 ID 가 이만큼 틀리면 키 잠금
const size_t kMaxBuffered    = 1024 * 1024; // bufferedAmount 가 이보다 크면 그 프레임은 건너뜀
const DWORD kHeartbeatMs     = 5000;
const DWORD kReconnectMs     = 3000;
const DWORD kPinWaitMs       = 30000;      // 연결 후 이 시간 안에 보안 키가 오지 않으면 닫음
const DWORD kNoCamAfterMs    = 3000;       // 키 확인 후 이 시간 동안 프레임이 없으면 nocam

struct Peer {
    std::string connId;       // PeerJS connectionId (= DataChannel label)
    std::string src;          // 상대(브라우저) peer ID
    std::shared_ptr<rtc::PeerConnection> pc;
    std::shared_ptr<rtc::DataChannel> dc;
    ULONGLONG created = 0;
    ULONGLONG authTick = 0;
    bool authed = false;      // 보안 키 확인 통과 (camshare 사용자로 등록됨)
    bool helloSent = false;
    bool nocamSent = false;
    bool closing = false;
    ULONGLONG closeAt = 0;
    std::mutex sigMx;                    // ANSWER / CANDIDATE 전송 순서 보장
    bool answerSent = false;
    std::vector<nlohmann::json> pendingCands;
};

std::mutex g_mx;                                   // 아래 상태 전부
std::shared_ptr<rtc::WebSocket> g_ws;
std::map<std::string, std::shared_ptr<Peer>> g_peers;
std::map<std::string, int> g_pinFails;             // 시청자 ID 별 틀린 횟수
std::string g_myId, g_token, g_pin;
bool        g_locked = false;
std::atomic<bool> g_running{false};
std::atomic<bool> g_relayOk{false};
std::atomic<bool> g_wsBusy{false};                 // 연결 시도 중 (open 전)
std::string g_relayErr;
ULONGLONG   g_reconnectAt = 0;
ULONGLONG   g_lastBeat = 0;
std::thread g_maint, g_sender;
bool        g_rtcInit = false;

void WsSend(const std::shared_ptr<rtc::WebSocket>& ws, const json& j) {
    if (!ws) return;
    try {
        if (ws->isOpen()) ws->send(j.dump());
    } catch (const std::exception& e) {
        camshare::Log("중계 서버 전송 실패: %s", e.what());
    }
}

void DcSendText(const std::shared_ptr<rtc::DataChannel>& dc, const json& j) {
    if (!dc) return;
    try {
        if (dc->isOpen()) dc->send(j.dump());
    } catch (const std::exception& e) {
        camshare::Log("데이터 채널 전송 실패: %s", e.what());
    }
}

// g_mx 를 잡은 상태에서: 연결을 닫기 예약 (보낸 메시지가 나갈 시간을 조금 준다)
void ScheduleCloseLocked(const std::shared_ptr<Peer>& p, DWORD delayMs, const char* why) {
    if (p->closing) return;
    p->closing = true;
    p->closeAt = GetTickCount64() + delayMs;
    camshare::Log("연결 닫기 예약 [%s] %s: %s", p->connId.c_str(), p->src.c_str(), why);
}

int AuthedCountLocked() {
    int n = 0;
    for (auto& kv : g_peers)
        if (kv.second->authed && !kv.second->closing) ++n;
    return n;
}

// 보안 키 확인 (DataChannel 첫 메시지 {"pin":"..."})
void OnPin(const std::shared_ptr<Peer>& p, const std::string& text) {
    std::string pin;
    try {
        json j = json::parse(text);
        if (j.is_object() && j.contains("pin") && j["pin"].is_string()) pin = j["pin"].get<std::string>();
    } catch (...) {
    }
    std::lock_guard<std::mutex> lk(g_mx);
    if (p->closing || p->authed) return;
    if (g_locked) {
        DcSendText(p->dc, {{"type", "locked"}});
        ScheduleCloseLocked(p, 500, "잠긴 키");
        return;
    }
    if (pin.empty() || pin != g_pin) {
        int n = ++g_pinFails[p->src];
        if (n >= kMaxPinFails) {
            g_locked = true;
            Settings s = LoadSettings();
            s.pinLocked = true;
            SaveSettings(s);
            camshare::Log("보안 키 잠금: %s 가 %d회 틀림 ([키 새로 만들기] 로 해제)", p->src.c_str(), n);
            DcSendText(p->dc, {{"type", "locked"}});
            ScheduleCloseLocked(p, 500, "키 잠금");
        } else {
            DcSendText(p->dc, {{"type", "badpin"}});
            ScheduleCloseLocked(p, 500, "보안 키 틀림");
        }
        return;
    }
    if (AuthedCountLocked() >= kMaxViewers) {
        DcSendText(p->dc, {{"type", "busy"}});
        ScheduleCloseLocked(p, 500, "동시 시청자 초과");
        return;
    }
    g_pinFails.erase(p->src);
    p->authed = true;
    p->authTick = GetTickCount64();
    camshare::AddUser();                     // 이제부터 프레임 필요 (hello / nocam 은 송신 스레드가)
    camshare::Log("시청자 인증 [%s] %s (시청자 %d명)", p->connId.c_str(), p->src.c_str(), AuthedCountLocked());
}

void AttachDataChannel(const std::shared_ptr<Peer>& p, std::shared_ptr<rtc::DataChannel> dc) {
    std::weak_ptr<Peer> wp = p;
    {
        std::lock_guard<std::mutex> lk(g_mx);
        p->dc = dc;
    }
    dc->onOpen([wp] {
        if (auto p = wp.lock()) camshare::Log("데이터 채널 열림 [%s]", p->connId.c_str());
    });
    dc->onClosed([wp] {
        if (auto p = wp.lock()) {
            std::lock_guard<std::mutex> lk(g_mx);
            ScheduleCloseLocked(p, 0, "데이터 채널 닫힘");
        }
    });
    dc->onError([wp](std::string e) {
        if (auto p = wp.lock()) camshare::Log("데이터 채널 오류 [%s]: %s", p->connId.c_str(), e.c_str());
    });
    dc->onMessage([wp](rtc::message_variant m) {
        auto p = wp.lock();
        if (!p) return;
        if (auto s = std::get_if<std::string>(&m)) OnPin(p, *s);
        else if (auto b = std::get_if<rtc::binary>(&m)) {     // 문자열을 바이너리로 보내는 브라우저 대비
            std::string s((const char*)b->data(), b->size());
            if (s.size() < 512) OnPin(p, s);
        }
    });
}

void OnOffer(const std::shared_ptr<rtc::WebSocket>& ws, const json& msg) {
    const std::string src = msg.value("src", "");
    const json& pl = msg.contains("payload") ? msg["payload"] : json::object();
    const std::string connId = pl.value("connectionId", "");
    const std::string type = pl.value("type", "data");
    std::string sdp;
    if (pl.contains("sdp") && pl["sdp"].is_object()) sdp = pl["sdp"].value("sdp", "");
    if (src.empty() || connId.empty() || sdp.empty()) {
        camshare::Log("OFFER 형식 오류 - 무시");
        return;
    }
    if (type != "data") {
        camshare::Log("미디어 연결 OFFER(%s) 는 지원하지 않음 - 무시", type.c_str());
        return;
    }
    {
        std::lock_guard<std::mutex> lk(g_mx);
        if (g_peers.count(connId)) return;
        if ((int)g_peers.size() >= kMaxPeers) {
            camshare::Log("연결이 너무 많아 OFFER 무시 (%s)", src.c_str());
            return;
        }
    }

    rtc::Configuration cfg;
    cfg.iceServers.emplace_back("stun:stun.l.google.com:19302");
    cfg.iceServers.emplace_back("stun:stun1.l.google.com:19302");
    auto p = std::make_shared<Peer>();
    p->connId = connId;
    p->src = src;
    p->created = GetTickCount64();
    try {
        p->pc = std::make_shared<rtc::PeerConnection>(cfg);
    } catch (const std::exception& e) {
        camshare::Log("PeerConnection 생성 실패: %s", e.what());
        return;
    }
    std::weak_ptr<Peer> wp = p;
    std::weak_ptr<rtc::WebSocket> wws = ws;
    p->pc->onLocalDescription([wp, wws](rtc::Description d) {
        auto p = wp.lock();
        auto ws = wws.lock();
        if (!p || !ws) return;
        json j = {{"type", "ANSWER"},
                  {"dst", p->src},
                  {"payload",
                   {{"sdp", {{"type", d.typeString()}, {"sdp", std::string(d)}}},
                    {"type", "data"},
                    {"connectionId", p->connId},
                    {"browser", "gsHomeManager"}}}};
        // ANSWER 를 먼저 보내고, 그동안 모아 둔 CANDIDATE 를 보낸다 (두 콜백은 서로 다른 스레드에서 올 수 있다.
        // 브라우저가 ANSWER 보다 CANDIDATE 를 먼저 받으면 원격 설명이 없어 후보를 버리고 연결이 실패할 수 있음)
        std::lock_guard<std::mutex> lk(p->sigMx);
        WsSend(ws, j);
        p->answerSent = true;
        for (auto& c : p->pendingCands) WsSend(ws, c);
        camshare::Log("ANSWER 전송 [%s] -> %s (+ 후보 %zu개)", p->connId.c_str(), p->src.c_str(), p->pendingCands.size());
        p->pendingCands.clear();
    });
    p->pc->onLocalCandidate([wp, wws](rtc::Candidate c) {
        auto p = wp.lock();
        auto ws = wws.lock();
        if (!p || !ws) return;
        json j = {{"type", "CANDIDATE"},
                  {"dst", p->src},
                  {"payload",
                   {{"candidate", {{"candidate", c.candidate()}, {"sdpMid", c.mid()}, {"sdpMLineIndex", 0}}},
                    {"type", "data"},
                    {"connectionId", p->connId}}}};
        std::lock_guard<std::mutex> lk(p->sigMx);
        if (p->answerSent) WsSend(ws, j);
        else p->pendingCands.push_back(std::move(j));
    });
    p->pc->onStateChange([wp](rtc::PeerConnection::State st) {
        auto p = wp.lock();
        if (!p) return;
        if (st == rtc::PeerConnection::State::Connected) camshare::Log("P2P 연결됨 [%s]", p->connId.c_str());
        if (st == rtc::PeerConnection::State::Failed || st == rtc::PeerConnection::State::Closed ||
            st == rtc::PeerConnection::State::Disconnected) {
            std::lock_guard<std::mutex> lk(g_mx);
            ScheduleCloseLocked(p, 0, st == rtc::PeerConnection::State::Failed ? "P2P 실패" : "P2P 끊김");
        }
    });
    p->pc->onDataChannel([wp](std::shared_ptr<rtc::DataChannel> dc) {
        if (auto p = wp.lock()) AttachDataChannel(p, std::move(dc));
    });
    {
        std::lock_guard<std::mutex> lk(g_mx);
        g_peers[connId] = p;
    }
    camshare::Log("OFFER 수신 [%s] <- %s", connId.c_str(), src.c_str());
    try {
        p->pc->setRemoteDescription(rtc::Description(sdp, "offer"));   // 자동으로 answer 생성 -> onLocalDescription
    } catch (const std::exception& e) {
        camshare::Log("setRemoteDescription 실패: %s", e.what());
        std::lock_guard<std::mutex> lk(g_mx);
        ScheduleCloseLocked(p, 0, "SDP 오류");
    }
}

void OnCandidate(const json& msg) {
    const json& pl = msg.contains("payload") ? msg["payload"] : json::object();
    const std::string connId = pl.value("connectionId", "");
    if (!pl.contains("candidate") || !pl["candidate"].is_object()) return;
    const json& c = pl["candidate"];
    std::string cand = c.value("candidate", "");
    std::string mid = c.contains("sdpMid") && c["sdpMid"].is_string() ? c["sdpMid"].get<std::string>() : std::string("0");
    if (cand.empty()) return;
    std::shared_ptr<Peer> p;
    {
        std::lock_guard<std::mutex> lk(g_mx);
        auto it = g_peers.find(connId);
        if (it == g_peers.end() || it->second->closing) return;
        p = it->second;
    }
    try {
        p->pc->addRemoteCandidate(rtc::Candidate(cand, mid));
    } catch (const std::exception& e) {
        camshare::Log("addRemoteCandidate 실패 [%s]: %s", connId.c_str(), e.what());
    }
}

void OnLeave(const json& msg, const char* why) {
    const std::string src = msg.value("src", "");
    std::lock_guard<std::mutex> lk(g_mx);
    for (auto& kv : g_peers)
        if (kv.second->src == src) ScheduleCloseLocked(kv.second, 0, why);
}

void ConnectRelay();

void OnServerMessage(const std::shared_ptr<rtc::WebSocket>& ws, const std::string& text) {
    json msg;
    try {
        msg = json::parse(text);
    } catch (...) {
        camshare::Log("중계 서버: JSON 아님 - 무시");
        return;
    }
    const std::string type = msg.value("type", "");
    if (type == "OPEN") {
        g_relayOk = true;
        {
            std::lock_guard<std::mutex> lk(g_mx);
            g_relayErr.clear();
        }
        camshare::Log("중계 서버 연결됨 (ID %s)", g_myId.c_str());
    } else if (type == "ID-TAKEN") {
        Settings s = LoadSettings();
        const std::string old = s.peerId;
        s.peerId = NewPeerId();
        SaveSettings(s);
        {
            std::lock_guard<std::mutex> lk(g_mx);
            g_myId = s.peerId;
            g_relayErr = "ID 가 이미 사용 중이라 새 ID 로 바꿨습니다";
            g_reconnectAt = GetTickCount64();       // 곧바로 새 ID 로 재접속
        }
        camshare::Log("ID-TAKEN: %s -> 새 ID %s 로 재접속", old.c_str(), s.peerId.c_str());
        try { ws->close(); } catch (...) {}
    } else if (type == "ERROR" || type == "INVALID-KEY") {
        std::string m = msg.contains("payload") && msg["payload"].is_object() ? msg["payload"].value("msg", "") : "";
        camshare::Log("중계 서버 오류 %s: %s", type.c_str(), m.c_str());
        std::lock_guard<std::mutex> lk(g_mx);
        g_relayErr = type + (m.empty() ? "" : ": " + m);
    } else if (type == "OFFER") {
        OnOffer(ws, msg);
    } else if (type == "CANDIDATE") {
        OnCandidate(msg);
    } else if (type == "LEAVE") {
        OnLeave(msg, "LEAVE");
    } else if (type == "EXPIRE") {
        OnLeave(msg, "EXPIRE");
    }
}

// 중계 서버에 접속 (이전 소켓은 버림). g_mx 밖에서 호출
void ConnectRelay() {
    std::string id, token;
    {
        std::lock_guard<std::mutex> lk(g_mx);
        id = g_myId;
        token = g_token;
    }
    // 참고: libdatachannel 0.24 는 Windows 에서 wss 서버 인증서를 검증하지 않는다 (암호화는 되지만, 네트워크에서 중계 서버를 가장하는 중간자 공격은 막지 못함).
    rtc::WebSocket::Configuration wcfg;
    wcfg.connectionTimeout = std::chrono::milliseconds(15000);
    auto ws = std::make_shared<rtc::WebSocket>(wcfg);
    std::weak_ptr<rtc::WebSocket> wws = ws;
    ws->onOpen([] { camshare::Log("중계 서버 소켓 열림 - OPEN 대기"); g_wsBusy = false; });
    ws->onClosed([wws] {
        g_relayOk = false;
        g_wsBusy = false;
        std::lock_guard<std::mutex> lk(g_mx);
        if (g_ws == wws.lock() && g_running) {
            if (g_reconnectAt <= GetTickCount64()) g_reconnectAt = GetTickCount64() + kReconnectMs;
            g_ws.reset();
            camshare::Log("중계 서버 연결 끊김 - %u초 후 재접속", (unsigned)(kReconnectMs / 1000));
        }
    });
    ws->onError([](std::string e) {
        camshare::Log("중계 서버 소켓 오류: %s", e.c_str());
        std::lock_guard<std::mutex> lk(g_mx);
        g_relayErr = "중계 서버 연결 오류";
    });
    ws->onMessage([wws](rtc::message_variant m) {
        auto ws = wws.lock();
        if (!ws) return;
        if (auto s = std::get_if<std::string>(&m)) OnServerMessage(ws, *s);
    });
    {
        std::lock_guard<std::mutex> lk(g_mx);
        g_ws = ws;
        g_lastBeat = GetTickCount64();
        g_reconnectAt = GetTickCount64() + 15000;   // open 이 15초 안에 안 되면 다시 시도
    }
    g_wsBusy = true;
    const std::string url = std::string(kServer) + "&id=" + id + "&token=" + token;
    camshare::Log("중계 서버 접속: wss://0.peerjs.com/peerjs?key=peerjs&id=%s&token=...", id.c_str());
    try {
        ws->open(url);
    } catch (const std::exception& e) {
        camshare::Log("중계 서버 접속 실패: %s", e.what());
        std::lock_guard<std::mutex> lk(g_mx);
        g_relayErr = "중계 서버 접속 실패";
        g_ws.reset();
        g_reconnectAt = GetTickCount64() + kReconnectMs;
    }
}

// 관리 스레드: 재접속 / HEARTBEAT / 닫기 예약 처리 / 키 대기 시간 초과
void MaintLoop() {
    while (g_running) {
        const ULONGLONG now = GetTickCount64();
        bool reconnect = false;
        std::shared_ptr<rtc::WebSocket> ws, stale;
        std::vector<std::shared_ptr<Peer>> dead;
        {
            std::lock_guard<std::mutex> lk(g_mx);
            ws = g_ws;
            if (ws && ws->isOpen() && now - g_lastBeat >= kHeartbeatMs) {
                g_lastBeat = now;
                WsSend(ws, {{"type", "HEARTBEAT"}});
            }
            if (now >= g_reconnectAt && (!ws || !ws->isOpen())) {
                stale = g_ws;
                g_ws.reset();
                reconnect = true;
            }
            for (auto& kv : g_peers) {
                auto& p = kv.second;
                if (!p->authed && !p->closing && now - p->created > kPinWaitMs) ScheduleCloseLocked(p, 0, "보안 키 대기 시간 초과");
            }
            for (auto it = g_peers.begin(); it != g_peers.end();) {
                if (it->second->closing && now >= it->second->closeAt) {
                    dead.push_back(it->second);
                    it = g_peers.erase(it);
                } else {
                    ++it;
                }
            }
        }
        for (auto& p : dead) {                // 콜백 스레드가 아닌 여기서 닫는다 (잠금 밖)
            if (p->authed) camshare::RemoveUser();
            try {
                if (p->dc) p->dc->close();
                if (p->pc) p->pc->close();
            } catch (...) {
            }
            camshare::Log("연결 정리 [%s] %s", p->connId.c_str(), p->src.c_str());
        }
        if (reconnect) {
            if (stale) {
                try { stale->close(); } catch (...) {}
            }
            ConnectRelay();
        }
        Sleep(200);
    }
}

// 송신 스레드: 새 JPEG 가 나올 때마다 인증된 시청자 모두에게 (바이너리 1메시지 = JPEG 1장)
void SenderLoop() {
    uint64_t seq = 0;
    std::string jpeg;
    while (g_running) {
        UINT w = 0, h = 0;
        const bool got = camshare::WaitJpeg(seq, 300, jpeg, &w, &h);
        const bool camOk = camshare::CameraOk();
        const camshare::Options o = camshare::GetOptions();
        std::vector<std::shared_ptr<Peer>> list;
        {
            std::lock_guard<std::mutex> lk(g_mx);
            for (auto& kv : g_peers)
                if (kv.second->authed && !kv.second->closing) list.push_back(kv.second);
        }
        const ULONGLONG now = GetTickCount64();
        for (auto& p : list) {
            auto dc = p->dc;
            if (!dc || !dc->isOpen()) continue;
            if (camOk && got && !p->helloSent) {
                DcSendText(dc, {{"type", "hello"}, {"name", "gsHomeManager"}, {"w", (int)(w ? w : o.width)},
                                {"h", (int)(h ? h : o.height)}, {"fps", o.fps}});
                p->helloSent = true;
                p->nocamSent = false;
            } else if (!camOk && !p->nocamSent && now - p->authTick >= kNoCamAfterMs) {
                DcSendText(dc, {{"type", "nocam"}});
                p->nocamSent = true;
                p->helloSent = false;     // 카메라가 돌아오면 hello 부터 다시
                camshare::Log("nocam 전송 [%s]", p->connId.c_str());
            }
            if (!got || !p->helloSent) continue;
            try {
                if (dc->bufferedAmount() > kMaxBuffered) continue;    // 밀림 방지: 이 프레임은 건너뜀
                dc->send(reinterpret_cast<const std::byte*>(jpeg.data()), jpeg.size());
            } catch (const std::exception& e) {
                camshare::Log("프레임 전송 실패 [%s]: %s", p->connId.c_str(), e.what());
            }
        }
    }
}

}  // namespace

bool WebRtcBuilt() { return true; }

bool StartWebRtc(std::string& err) {
    if (g_running) return true;
    Settings s = LoadSettings();
    ApplyOptions(s);
    if (!g_rtcInit) {
        rtc::InitLogger(rtc::LogLevel::Warning, [](rtc::LogLevel, std::string m) { camshare::Log("[rtc] %s", m.c_str()); });
        g_rtcInit = true;
    }
    {
        std::lock_guard<std::mutex> lk(g_mx);
        g_myId = s.peerId;
        g_pin = s.pin;
        g_locked = s.pinLocked;
        if (g_token.empty()) g_token = RandomString(10, kLower36);   // 실행 동안 같은 토큰: 재접속 때 내 ID 를 다시 쓸 수 있음
        g_pinFails.clear();
        g_relayErr.clear();
        g_reconnectAt = 0;     // 관리 스레드가 바로 접속
    }
    g_relayOk = false;
    g_running = true;
    g_maint = std::thread(MaintLoop);
    g_sender = std::thread(SenderLoop);
    camshare::Log("원격(WebRTC) 송신 시작: ID %s", s.peerId.c_str());
    (void)err;
    return true;
}

void StopWebRtc() {
    if (!g_running) return;
    g_running = false;
    if (g_maint.joinable()) g_maint.join();
    if (g_sender.joinable()) g_sender.join();
    std::shared_ptr<rtc::WebSocket> ws;
    std::map<std::string, std::shared_ptr<Peer>> peers;
    {
        std::lock_guard<std::mutex> lk(g_mx);
        ws = std::move(g_ws);
        peers.swap(g_peers);
    }
    for (auto& kv : peers) {
        auto& p = kv.second;
        if (p->authed) camshare::RemoveUser();
        try {
            if (p->dc) p->dc->close();
            if (p->pc) p->pc->close();
        } catch (...) {
        }
    }
    if (ws) {
        try { ws->close(); } catch (...) {}
    }
    g_relayOk = false;
    camshare::Log("원격(WebRTC) 송신 중지");
}

bool WebRtcRunning() { return g_running; }
bool RelayConnected() { return g_running && g_relayOk; }

int ViewerCount() {
    std::lock_guard<std::mutex> lk(g_mx);
    return AuthedCountLocked();
}

std::string RelayStatusText() {
    if (!g_running) return "꺼짐";
    std::lock_guard<std::mutex> lk(g_mx);
    std::string s = g_relayOk ? "중계 서버 연결됨" : (g_wsBusy ? "중계 서버 연결 중..." : "중계 서버 끊김 (재접속 대기)");
    if (g_locked) s += " / 보안 키 잠김";
    if (!g_relayErr.empty() && !g_relayOk) s += " (" + g_relayErr + ")";
    return s;
}

void RegenerateKey() {
    Settings s = LoadSettings();
    s.pin = NewPin();
    s.pinLocked = false;
    SaveSettings(s);
    camshare::Log("보안 키 새로 만들기 (기존 시청자 연결 끊음)");
    std::lock_guard<std::mutex> lk(g_mx);
    g_pin = s.pin;
    g_locked = false;
    g_pinFails.clear();
    for (auto& kv : g_peers) ScheduleCloseLocked(kv.second, 0, "보안 키 변경");
}

#else   // ------------------------------------------------ libdatachannel 없이 빌드한 경우

bool WebRtcBuilt() { return false; }
bool StartWebRtc(std::string& err) {
    err = "이 exe 는 WebRTC(libdatachannel) 없이 빌드되었습니다. vcpkg 로 libdatachannel 을 설치한 뒤 _build.bat 으로 다시 빌드하세요.";
    return false;
}
void StopWebRtc() {}
bool WebRtcRunning() { return false; }
bool RelayConnected() { return false; }
int  ViewerCount() { return 0; }
std::string RelayStatusText() { return "이 빌드에는 WebRTC 미포함"; }
void RegenerateKey() {
    Settings s = LoadSettings();
    s.pin = NewPin();
    s.pinLocked = false;
    SaveSettings(s);
}

#endif

// ============================================================ 앱 수명
void Startup() {
    Settings s = LoadSettings();     // ID / 키가 없으면 여기서 만들어 저장
    ApplyOptions(s);
    camshare::Log("===== 시작: WebRTC=%d MJPEG=%d (포트 %d, 같은 와이파이 %d), ID %s", (int)s.webrtc, (int)s.mjpeg,
                  s.mjpegPort, (int)s.mjpegLan, s.peerId.c_str());
    std::string err;
    if (s.mjpeg && !mjpeg::Start(s.mjpegPort, s.mjpegLan, err)) camshare::Log("MJPEG 자동 시작 실패: %s", err.c_str());
    if (s.webrtc && !StartWebRtc(err)) camshare::Log("WebRTC 자동 시작 실패: %s", err.c_str());
}

void Shutdown() {
    CloseDialog();
    StopWebRtc();
    mjpeg::Stop();
    camshare::Shutdown();
#ifdef HAVE_LIBDATACHANNEL
    if (g_rtcInit) {
        try { rtc::Cleanup(); } catch (...) {}
    }
#endif
    camshare::Log("===== 종료");
}

}  // namespace remote
