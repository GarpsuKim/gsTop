// RemoteDialog.cpp - "원격 영상 송신" 창 (메뉴 F8 > 원격 영상 송신). 모델리스 창 1개, 1초마다 상태 갱신.
//   [원격 송신 켜기/끄기] [키 새로 만들기] [주소 복사] / 중계 서버 상태, 시청자 수, 주소
//   [MJPEG 송신 켜기/끄기] 포트, [같은 와이파이 허용], 같은 PC 주소 / 같은 와이파이 주소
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
#include <iphlpapi.h>
#include <shellapi.h>
#include "RemoteSender.h"
#include "CamShare.h"
#include "MjpegServer.h"

#include <string>
#include <vector>

namespace remote {
namespace {

enum {
    IDC_RTC_TOGGLE = 1001, IDC_RTC_NEWKEY, IDC_RTC_COPY, IDC_RTC_OPEN, IDC_RTC_STATUS, IDC_RTC_URL,
    IDC_MJ_TOGGLE = 1101, IDC_MJ_PORT, IDC_MJ_LAN, IDC_MJ_STATUS, IDC_MJ_URL, IDC_MJ_COPY, IDC_MJ_LANURL, IDC_MJ_LANCOPY,
    IDC_CAM = 1201, IDC_CLOSE,
    TID_REFRESH = 1,
};

HWND  g_dlg = nullptr;
HFONT g_font = nullptr;
bool  g_browserOpened = false;   // 원격 송신이 켜진 뒤 [브라우저로 열기] 를 눌렀는지 (송신이 꺼지면 초기화)

std::wstring W(const std::string& u8) {
    if (u8.empty()) return L"";
    int n = MultiByteToWideChar(CP_UTF8, 0, u8.c_str(), (int)u8.size(), nullptr, 0);
    std::wstring w((size_t)n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, u8.c_str(), (int)u8.size(), &w[0], n);
    return w;
}

void SetText(int id, const std::wstring& t) {
    HWND h = GetDlgItem(g_dlg, id);
    if (!h) return;
    wchar_t cur[1024] = L"";
    GetWindowTextW(h, cur, 1024);
    if (t != cur) SetWindowTextW(h, t.c_str());          // 바뀔 때만 (깜빡임/선택 해제 방지)
}

HWND Make(const wchar_t* cls, const wchar_t* text, DWORD style, int x, int y, int w, int h, int id, DWORD ex = 0) {
    HWND c = CreateWindowExW(ex, cls, text, WS_CHILD | WS_VISIBLE | style, x, y, w, h, g_dlg, (HMENU)(INT_PTR)id,
                             (HINSTANCE)GetWindowLongPtrW(g_dlg, GWLP_HINSTANCE), nullptr);
    SendMessageW(c, WM_SETFONT, (WPARAM)g_font, TRUE);
    return c;
}

bool CopyToClipboard(const std::wstring& t) {
    if (!OpenClipboard(g_dlg)) return false;
    EmptyClipboard();
    HGLOBAL h = GlobalAlloc(GMEM_MOVEABLE, (t.size() + 1) * sizeof(wchar_t));
    bool ok = false;
    if (h) {
        memcpy(GlobalLock(h), t.c_str(), (t.size() + 1) * sizeof(wchar_t));
        GlobalUnlock(h);
        ok = SetClipboardData(CF_UNICODETEXT, h) != nullptr;
        if (!ok) GlobalFree(h);
    }
    CloseClipboard();
    return ok;
}

// 게이트웨이가 있는(=실제 네트워크에 붙은) IPv4 주소들
std::vector<std::string> LanAddresses() {
    std::vector<std::string> out;
    ULONG sz = 16 * 1024;
    std::vector<BYTE> buf(sz);
    ULONG rc = GetAdaptersAddresses(AF_INET, GAA_FLAG_INCLUDE_GATEWAYS | GAA_FLAG_SKIP_DNS_SERVER | GAA_FLAG_SKIP_MULTICAST,
                                    nullptr, (IP_ADAPTER_ADDRESSES*)buf.data(), &sz);
    if (rc == ERROR_BUFFER_OVERFLOW) {
        buf.resize(sz);
        rc = GetAdaptersAddresses(AF_INET, GAA_FLAG_INCLUDE_GATEWAYS | GAA_FLAG_SKIP_DNS_SERVER | GAA_FLAG_SKIP_MULTICAST,
                                  nullptr, (IP_ADAPTER_ADDRESSES*)buf.data(), &sz);
    }
    if (rc != NO_ERROR) return out;
    for (auto* a = (IP_ADAPTER_ADDRESSES*)buf.data(); a; a = a->Next) {
        if (a->OperStatus != IfOperStatusUp || a->IfType == IF_TYPE_SOFTWARE_LOOPBACK || !a->FirstGatewayAddress) continue;
        for (auto* u = a->FirstUnicastAddress; u; u = u->Next) {
            auto* sin = (sockaddr_in*)u->Address.lpSockaddr;
            char ip[32];
            inet_ntop(AF_INET, &sin->sin_addr, ip, sizeof ip);
            if (strncmp(ip, "169.254.", 8) != 0) out.push_back(ip);
        }
    }
    return out;
}

int PortFromEdit() {
    wchar_t b[16] = L"";
    GetDlgItemTextW(g_dlg, IDC_MJ_PORT, b, 16);
    int p = _wtoi(b);
    return (p >= 1 && p <= 65535) ? p : 0;
}

void Refresh() {
    if (!g_dlg) return;
    // ---- 카메라
    std::wstring cam;
    if (camshare::CameraOk()) cam = L"카메라: 영상 송신 중 (앱이 쓰는 웹캠을 공유)";
    else if (camshare::HasOwner()) cam = L"카메라: 대기 (시청자가 있을 때만 앱의 웹캠에서 프레임을 받음)";
    else cam = L"카메라: 앱의 웹캠을 찾지 못함 - ini [Telegram] CAMERA=TRUE 와 카메라 연결 확인 (시청자에게 nocam)";
    SetText(IDC_CAM, cam);

    // ---- WebRTC
    // 버튼 기호: ▶ = 다음에 누를 버튼, ■ = 진행 중. 두 버튼이 모두 ■ 이면 송출이 정상 진행 중
    //   꺼짐: [▶ 원격 송신 켜기] [브라우저로 열기]  ->  켜짐: [■ 원격 송신 끄기] [▶ 브라우저로 열기]  ->  열기 후: [■ ...] [■ 브라우저로 열기]
    const bool on = WebRtcRunning();
    if (!on) g_browserOpened = false;
    SetText(IDC_RTC_TOGGLE, on ? L"■ 원격 송신 끄기" : L"▶ 원격 송신 켜기");
    SetText(IDC_RTC_OPEN, !on ? L"브라우저로 열기" : g_browserOpened ? L"■ 브라우저로 열기" : L"▶ 브라우저로 열기");
    std::wstring st = L"상태: " + W(RelayStatusText());
    if (on) st += L"   ·   시청자 " + std::to_wstring(ViewerCount()) + L"명 (최대 3명)";
    SetText(IDC_RTC_STATUS, st);
    SetText(IDC_RTC_URL, W(ViewerUrl()));
    EnableWindow(GetDlgItem(g_dlg, IDC_RTC_TOGGLE), WebRtcBuilt() || on);

    // ---- MJPEG
    const bool mon = mjpeg::Running();
    SetText(IDC_MJ_TOGGLE, mon ? L"MJPEG 송신 끄기" : L"MJPEG 송신 켜기");
    Settings s = LoadSettings();
    const int port = mon ? mjpeg::Port() : s.mjpegPort;
    std::wstring ms = mon ? (L"상태: 송신 중 (" + std::wstring(mjpeg::Lan() ? L"0.0.0.0" : L"127.0.0.1") + L":" +
                             std::to_wstring(port) + L")   ·   시청자 " + std::to_wstring(mjpeg::ClientCount()) + L"명")
                          : std::wstring(L"상태: 꺼짐");
    SetText(IDC_MJ_STATUS, ms);
    SetText(IDC_MJ_URL, L"http://127.0.0.1:" + std::to_wstring(port) + L"/video");
    std::wstring lan;
    if (s.mjpegLan) {
        auto ips = LanAddresses();
        if (ips.empty()) lan = L"(네트워크 주소를 찾지 못함)";
        for (size_t i = 0; i < ips.size() && i < 2; ++i) {
            if (i) lan += L"   ";
            lan += L"http://" + W(ips[i]) + L":" + std::to_wstring(port) + L"/video";
        }
    } else {
        lan = L"(같은 와이파이 허용을 켜면 표시)";
    }
    SetText(IDC_MJ_LANURL, lan);
    EnableWindow(GetDlgItem(g_dlg, IDC_MJ_LANCOPY), s.mjpegLan);
}

void ToggleWebRtc() {
    bool on;
    if (WebRtcRunning()) {
        StopWebRtc();
        on = false;
    } else {
        std::string err;
        if (!StartWebRtc(err)) {
            MessageBoxW(g_dlg, W(err).c_str(), L"원격 송신", MB_ICONWARNING);
            return;
        }
        on = true;
    }
    Settings s = LoadSettings();     // 송신 중에 ID 가 바뀌었을 수 있으니(ID-TAKEN) 새로 읽어 켜짐/꺼짐만 바꾼다
    s.webrtc = on;
    SaveSettings(s);
}

void StartMjpegFromUi() {
    Settings s = LoadSettings();
    int port = PortFromEdit();
    if (!port) {
        MessageBoxW(g_dlg, L"포트 번호는 1 ~ 65535 사이로 입력하세요.", L"MJPEG 송신", MB_ICONWARNING);
        return;
    }
    s.mjpegPort = port;
    std::string err;
    if (!mjpeg::Start(port, s.mjpegLan, err)) {
        MessageBoxW(g_dlg, W(err).c_str(), L"MJPEG 송신", MB_ICONWARNING);
        return;
    }
    s.mjpeg = true;
    SaveSettings(s);
}

void ToggleMjpeg() {
    if (mjpeg::Running()) {
        mjpeg::Stop();
        Settings s = LoadSettings();
        s.mjpeg = false;
        SaveSettings(s);
    } else {
        StartMjpegFromUi();
    }
}

void ToggleLan() {
    Settings s = LoadSettings();
    const bool want = IsDlgButtonChecked(g_dlg, IDC_MJ_LAN) == BST_CHECKED;
    if (want) {
        const int port = PortFromEdit() ? PortFromEdit() : s.mjpegPort;
        std::wstring msg =
            L"같은 와이파이(공유기)에 붙은 다른 기기에서도 이 PC 의 웹캠 영상을 볼 수 있게 합니다.\n"
            L"MJPEG 주소에는 보안 키가 없으므로 같은 네트워크의 누구나 볼 수 있습니다. 집 와이파이에서만 켜세요.\n\n"
            L"Windows 방화벽 안내:\n"
            L" - 방화벽 허용 창이 뜨면 '개인 네트워크' 를 허용하세요.\n"
            L" - 창이 뜨지 않았는데 다른 기기에서 접속이 안 되면, 관리자 명령 프롬프트에서:\n"
            L"   netsh advfirewall firewall add rule name=\"gsHomeManager MJPEG\" dir=in action=allow protocol=TCP localport=" +
            std::to_wstring(port) +
            L"\n - 와이파이가 '공용 네트워크' 로 되어 있으면 Windows 설정에서 '개인 네트워크' 로 바꾸세요.\n\n켤까요?";
        if (MessageBoxW(g_dlg, msg.c_str(), L"같은 와이파이 허용", MB_ICONINFORMATION | MB_OKCANCEL) != IDOK) {
            CheckDlgButton(g_dlg, IDC_MJ_LAN, BST_UNCHECKED);
            return;
        }
    }
    s.mjpegLan = want;
    SaveSettings(s);
    camshare::Log("같은 와이파이 허용: %s", want ? "켬" : "끔");
    if (mjpeg::Running()) StartMjpegFromUi();    // 새 주소(127.0.0.1 / 0.0.0.0)로 다시 연다
}

void Build(HWND d) {
    g_dlg = d;
    NONCLIENTMETRICSW ncm = {};
    ncm.cbSize = sizeof ncm;
    SystemParametersInfoW(SPI_GETNONCLIENTMETRICS, sizeof ncm, &ncm, 0);
    if (!g_font) g_font = CreateFontIndirectW(&ncm.lfMessageFont);
    Settings s = LoadSettings();

    const int L = 14, Wd = 560;
    int y = 10;
    Make(L"BUTTON", L"인터넷 너머로 송신 (WebRTC · 카메라 플레이어)", BS_GROUPBOX, 8, y, Wd, 150, 0);
    y += 24;
    Make(L"BUTTON", L"", BS_PUSHBUTTON | WS_TABSTOP, L + 6, y, 140, 28, IDC_RTC_TOGGLE);
    Make(L"BUTTON", L"키 새로 만들기", BS_PUSHBUTTON | WS_TABSTOP, L + 152, y, 120, 28, IDC_RTC_NEWKEY);
    Make(L"BUTTON", L"주소 복사", BS_PUSHBUTTON | WS_TABSTOP, L + 278, y, 100, 28, IDC_RTC_COPY);
    Make(L"BUTTON", L"", BS_PUSHBUTTON | WS_TABSTOP, L + 384, y, 140, 28, IDC_RTC_OPEN);
    y += 36;
    Make(L"STATIC", L"", SS_LEFT | SS_NOPREFIX, L + 6, y, Wd - 24, 20, IDC_RTC_STATUS);
    y += 24;
    Make(L"STATIC", L"주소 (이 주소를 열면 바로 수신):", SS_LEFT, L + 6, y, Wd - 24, 18, 0);
    y += 20;
    Make(L"EDIT", L"", ES_READONLY | ES_AUTOHSCROLL | WS_TABSTOP, L + 6, y, Wd - 24, 24, IDC_RTC_URL, WS_EX_CLIENTEDGE);
    y = 10 + 150 + 10;

    Make(L"BUTTON", L"같은 PC · 같은 와이파이로 송신 (MJPEG HTTP)", BS_GROUPBOX, 8, y, Wd, 176, 0);
    y += 24;
    Make(L"BUTTON", L"", BS_PUSHBUTTON | WS_TABSTOP, L + 6, y, 130, 28, IDC_MJ_TOGGLE);
    Make(L"STATIC", L"포트:", SS_RIGHT, L + 146, y + 6, 40, 18, 0);
    Make(L"EDIT", std::to_wstring(s.mjpegPort).c_str(), ES_NUMBER | WS_TABSTOP, L + 192, y + 2, 64, 24, IDC_MJ_PORT, WS_EX_CLIENTEDGE);
    Make(L"BUTTON", L"같은 와이파이 허용 (0.0.0.0)", BS_AUTOCHECKBOX | WS_TABSTOP, L + 272, y + 4, 240, 22, IDC_MJ_LAN);
    CheckDlgButton(d, IDC_MJ_LAN, s.mjpegLan ? BST_CHECKED : BST_UNCHECKED);
    y += 36;
    Make(L"STATIC", L"", SS_LEFT | SS_NOPREFIX, L + 6, y, Wd - 24, 20, IDC_MJ_STATUS);
    y += 24;
    Make(L"STATIC", L"같은 PC 주소:", SS_LEFT, L + 6, y + 4, 100, 18, 0);
    Make(L"EDIT", L"", ES_READONLY | ES_AUTOHSCROLL | WS_TABSTOP, L + 110, y, Wd - 230, 24, IDC_MJ_URL, WS_EX_CLIENTEDGE);
    Make(L"BUTTON", L"주소 복사", BS_PUSHBUTTON | WS_TABSTOP, Wd - 106, y, 92, 24, IDC_MJ_COPY);
    y += 30;
    Make(L"STATIC", L"같은 와이파이:", SS_LEFT, L + 6, y + 4, 100, 18, 0);
    Make(L"EDIT", L"", ES_READONLY | ES_AUTOHSCROLL | WS_TABSTOP, L + 110, y, Wd - 230, 24, IDC_MJ_LANURL, WS_EX_CLIENTEDGE);
    Make(L"BUTTON", L"주소 복사", BS_PUSHBUTTON | WS_TABSTOP, Wd - 106, y, 92, 24, IDC_MJ_LANCOPY);
    y += 30;
    Make(L"STATIC", L"카메라 플레이어: IP 카메라 → 'MJPEG 스트림' 에 위 주소 입력", SS_LEFT, L + 6, y + 2, Wd - 24, 18, 0);
    y = 170 + 176 + 10;

    Make(L"STATIC", L"", SS_LEFT | SS_NOPREFIX, 14, y + 4, Wd - 110, 36, IDC_CAM);
    Make(L"BUTTON", L"닫기", BS_DEFPUSHBUTTON | WS_TABSTOP, Wd - 86, y, 80, 28, IDC_CLOSE);
    Refresh();
    SetTimer(d, TID_REFRESH, 1000, nullptr);
}

LRESULT CALLBACK Proc(HWND h, UINT m, WPARAM w, LPARAM l) {
    switch (m) {
    case WM_CREATE:
        Build(h);
        return 0;
    case WM_TIMER:
        if (w == TID_REFRESH) Refresh();
        return 0;
    case WM_COMMAND:
        switch (LOWORD(w)) {
        case IDC_RTC_TOGGLE: ToggleWebRtc(); Refresh(); break;
        case IDC_RTC_NEWKEY:
            if (MessageBoxW(h, L"보안 키를 새로 만듭니다.\n지금 보고 있는 시청자는 연결이 끊기고, 예전 주소로는 더 이상 볼 수 없습니다.\n(잠긴 키도 이걸로 풀립니다)",
                            L"키 새로 만들기", MB_ICONQUESTION | MB_OKCANCEL) == IDOK) {
                RegenerateKey();
                Refresh();
            }
            break;
        case IDC_RTC_COPY:
            if (CopyToClipboard(W(ViewerUrl()))) MessageBoxW(h, L"주소를 복사했습니다.\n이 주소를 아는 사람은 영상을 볼 수 있으니 믿을 수 있는 사람에게만 보내세요.", L"주소 복사", MB_ICONINFORMATION);
            break;
        case IDC_RTC_OPEN:
            ShellExecuteW(h, L"open", W(ViewerUrl()).c_str(), nullptr, nullptr, SW_SHOWNORMAL);
            if (WebRtcRunning()) g_browserOpened = true;
            Refresh();
            break;
        case IDC_MJ_TOGGLE: ToggleMjpeg(); Refresh(); break;
        case IDC_MJ_LAN:
            if (HIWORD(w) == BN_CLICKED) { ToggleLan(); Refresh(); }
            break;
        case IDC_MJ_PORT:
            if (HIWORD(w) == EN_KILLFOCUS) {
                int p = PortFromEdit();
                Settings s = LoadSettings();
                if (p && p != s.mjpegPort) {
                    s.mjpegPort = p;
                    SaveSettings(s);
                    if (mjpeg::Running()) StartMjpegFromUi();   // 새 포트로 다시 연다
                    Refresh();
                }
            }
            break;
        case IDC_MJ_COPY: {
            wchar_t b[256] = L"";
            GetDlgItemTextW(h, IDC_MJ_URL, b, 256);
            CopyToClipboard(b);
            break;
        }
        case IDC_MJ_LANCOPY: {
            wchar_t b[512] = L"";
            GetDlgItemTextW(h, IDC_MJ_LANURL, b, 512);
            std::wstring t = b;
            size_t sp = t.find(L' ');
            if (sp != std::wstring::npos) t.resize(sp);
            if (t.compare(0, 7, L"http://") == 0) CopyToClipboard(t);
            break;
        }
        case IDC_CLOSE:
        case IDCANCEL: DestroyWindow(h); break;
        }
        return 0;
    case WM_CTLCOLORSTATIC: {
        HDC dc = (HDC)w;
        SetBkMode(dc, TRANSPARENT);
        return (LRESULT)GetSysColorBrush(COLOR_BTNFACE);
    }
    case WM_CLOSE:
        DestroyWindow(h);
        return 0;
    case WM_DESTROY:
        KillTimer(h, TID_REFRESH);
        g_dlg = nullptr;
        return 0;
    }
    return DefWindowProcW(h, m, w, l);
}

}  // namespace

void ShowDialog(HINSTANCE hi, HWND owner) {
    if (g_dlg) {
        ShowWindow(g_dlg, SW_SHOWNORMAL);
        SetForegroundWindow(g_dlg);
        return;
    }
    static bool reg = false;
    if (!reg) {
        WNDCLASSEXW wc = {};
        wc.cbSize = sizeof wc;
        wc.lpfnWndProc = Proc;
        wc.hInstance = hi;
        wc.hCursor = LoadCursor(nullptr, IDC_ARROW);
        wc.hbrBackground = GetSysColorBrush(COLOR_BTNFACE);
        wc.hIcon = LoadIcon(hi, MAKEINTRESOURCE(1));
        wc.lpszClassName = L"gsHomeManager_RemoteSender";
        reg = RegisterClassExW(&wc) != 0;
    }
    RECT rc = {0, 0, 576, 404};
    const DWORD style = WS_OVERLAPPED | WS_CAPTION | WS_SYSMENU | WS_MINIMIZEBOX;
    AdjustWindowRectEx(&rc, style, FALSE, 0);
    CreateWindowExW(0, L"gsHomeManager_RemoteSender", L"원격 영상 송신 - gsHomeManager", style, CW_USEDEFAULT, CW_USEDEFAULT,
                    rc.right - rc.left, rc.bottom - rc.top, nullptr, nullptr, hi, nullptr);   // 소유 창 없음: 시계 창을 숨겨도(트레이) 보이고 작업 표시줄 버튼이 생긴다
    (void)owner;
    if (g_dlg) {
        ShowWindow(g_dlg, SW_SHOWNORMAL);
        SetForegroundWindow(g_dlg);
    }
}

// 앱 종료 때 RemoteSender.cpp 의 Shutdown 보다 먼저 (같은 UI 스레드에서)
void CloseDialog() {
    if (g_dlg) DestroyWindow(g_dlg);
}

}  // namespace remote
