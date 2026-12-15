// CamShare.cpp - 웹캠 프레임 공유 + JPEG 펌프 (설명은 CamShare.h)
// WinLibs(GCC 16, 정적 링크)에서 std::string 이동 생성자 링크 오류를 피하는 설정 (gsHomeManager.cpp 와 같음)
#if defined(__has_include)
#  if __has_include(<bits/c++config.h>)
#    include <bits/c++config.h>
#    undef _GLIBCXX_EXTERN_TEMPLATE
#    define _GLIBCXX_EXTERN_TEMPLATE -1
#  endif
#endif
#include "CamShare.h"

#include <objbase.h>
#include <wincodec.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <thread>
#include <vector>

namespace camshare {
namespace {

// ------------------------------------------------------------ 상태
struct Frame {
    std::vector<BYTE> bgra;      // top-down, stride = w*4
    UINT32 w = 0, h = 0;
    ULONGLONG tick = 0;
};

std::mutex        g_frameMx;     // g_latest, g_preferred
Frame             g_latest;
int               g_preferred = 0;          // 받을 장치 번호 (주인의 장치)
ULONGLONG         g_lastPublish = 0;

std::mutex        g_ownerMx;     // grab/release 호출과 주인 등록/해제를 직렬화
std::function<bool()> g_grab;
std::function<void()> g_release;
std::atomic<bool> g_hasOwner{false};

std::atomic<int>  g_users{0};
std::mutex        g_userMx;      // 펌프 시작/중지
std::thread       g_pump;
std::atomic<bool> g_pumpStop{false};

std::mutex              g_jpegMx;
std::condition_variable g_jpegCv;
std::string             g_jpeg;
UINT                    g_jpegW = 0, g_jpegH = 0;
uint64_t                g_seq = 0;
std::atomic<bool>       g_camOk{false};

std::mutex g_optMx;
Options    g_opt;

std::mutex g_logMx;

std::string ExeDir() {
    char p[MAX_PATH] = "";
    GetModuleFileNameA(nullptr, p, MAX_PATH);
    std::string d = p;
    size_t sl = d.find_last_of("\\/");
    return sl == std::string::npos ? std::string(".") : d.substr(0, sl);
}

template <class T> void SafeRelease(T*& p) { if (p) { p->Release(); p = nullptr; } }

// ------------------------------------------------------------ WIC JPEG 인코딩
class Encoder {
public:
    Encoder() { CoCreateInstance(CLSID_WICImagingFactory, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&f_)); }
    ~Encoder() { SafeRelease(f_); }
    bool Ok() const { return f_ != nullptr; }

    // frame 을 (maxW x maxH) 안에 맞춰 축소한 뒤 JPEG 로. maxBytes 를 넘으면 품질을 15씩 낮춰 다시 (최저 20)
    bool Encode(const Frame& fr, UINT maxW, UINT maxH, int quality, size_t maxBytes, std::string& out, UINT& ow, UINT& oh) {
        if (!f_ || fr.w == 0 || fr.h == 0) return false;
        double sc = std::min(1.0, std::min((double)maxW / fr.w, (double)maxH / fr.h));
        ow = std::max<UINT>(2, (UINT)(fr.w * sc + 0.5) & ~1u);
        oh = std::max<UINT>(2, (UINT)(fr.h * sc + 0.5) & ~1u);

        IWICBitmap* bmp = nullptr;
        IWICBitmapScaler* scaler = nullptr;
        IWICFormatConverter* conv = nullptr;
        HRESULT hr = f_->CreateBitmapFromMemory(fr.w, fr.h, GUID_WICPixelFormat32bppBGR, fr.w * 4,
                                                (UINT)fr.bgra.size(), (BYTE*)fr.bgra.data(), &bmp);
        IWICBitmapSource* src = bmp;
        if (SUCCEEDED(hr) && (ow != fr.w || oh != fr.h)) {
            hr = f_->CreateBitmapScaler(&scaler);
            if (SUCCEEDED(hr)) hr = scaler->Initialize(bmp, ow, oh, WICBitmapInterpolationModeFant);
            src = scaler;
        }
        if (SUCCEEDED(hr)) hr = f_->CreateFormatConverter(&conv);
        if (SUCCEEDED(hr)) hr = conv->Initialize(src, GUID_WICPixelFormat24bppBGR, WICBitmapDitherTypeNone, nullptr, 0.0, WICBitmapPaletteTypeCustom);
        bool ok = false;
        if (SUCCEEDED(hr)) {
            for (int q = quality;; q -= 15) {
                if (q < 20) q = 20;
                ok = EncodeOnce(conv, ow, oh, q, out);
                if (!ok || out.size() <= maxBytes || q == 20) break;
            }
        }
        SafeRelease(conv);
        SafeRelease(scaler);
        SafeRelease(bmp);
        return ok && !out.empty();
    }

private:
    bool EncodeOnce(IWICBitmapSource* src, UINT w, UINT h, int quality, std::string& out) {
        IStream* st = nullptr;
        IWICBitmapEncoder* enc = nullptr;
        IWICBitmapFrameEncode* fe = nullptr;
        IPropertyBag2* bag = nullptr;
        HRESULT hr = CreateStreamOnHGlobal(nullptr, TRUE, &st);
        if (SUCCEEDED(hr)) hr = f_->CreateEncoder(GUID_ContainerFormatJpeg, nullptr, &enc);
        if (SUCCEEDED(hr)) hr = enc->Initialize(st, WICBitmapEncoderNoCache);
        if (SUCCEEDED(hr)) hr = enc->CreateNewFrame(&fe, &bag);
        if (SUCCEEDED(hr)) {
            PROPBAG2 opt = {};
            opt.pstrName = (LPOLESTR)L"ImageQuality";
            VARIANT v;
            VariantInit(&v);
            v.vt = VT_R4;
            v.fltVal = (float)quality / 100.0f;
            bag->Write(1, &opt, &v);
            hr = fe->Initialize(bag);
        }
        if (SUCCEEDED(hr)) hr = fe->SetSize(w, h);
        WICPixelFormatGUID pf = GUID_WICPixelFormat24bppBGR;
        if (SUCCEEDED(hr)) hr = fe->SetPixelFormat(&pf);
        if (SUCCEEDED(hr)) hr = fe->WriteSource(src, nullptr);
        if (SUCCEEDED(hr)) hr = fe->Commit();
        if (SUCCEEDED(hr)) hr = enc->Commit();
        bool ok = false;
        if (SUCCEEDED(hr)) {
            HGLOBAL hg = nullptr;
            STATSTG ss = {};
            if (SUCCEEDED(st->Stat(&ss, STATFLAG_NONAME)) && SUCCEEDED(GetHGlobalFromStream(st, &hg)) && hg) {
                const void* p = GlobalLock(hg);
                if (p) {
                    out.assign((const char*)p, (size_t)ss.cbSize.QuadPart);
                    GlobalUnlock(hg);
                    ok = true;
                }
            }
        }
        SafeRelease(bag);
        SafeRelease(fe);
        SafeRelease(enc);
        SafeRelease(st);
        return ok;
    }

    IWICImagingFactory* f_ = nullptr;
};

// ------------------------------------------------------------ 펌프
bool CopyLatest(Frame& out, ULONGLONG maxAge) {
    std::lock_guard<std::mutex> lk(g_frameMx);
    if (!g_latest.tick || GetTickCount64() - g_latest.tick > maxAge) return false;
    out.w = g_latest.w;
    out.h = g_latest.h;
    out.tick = g_latest.tick;
    out.bgra = g_latest.bgra;
    return true;
}

bool LatestFresh(ULONGLONG maxAge) {
    std::lock_guard<std::mutex> lk(g_frameMx);
    return g_latest.tick && GetTickCount64() - g_latest.tick <= maxAge;
}

void PumpLoop() {
    const bool com = SUCCEEDED(CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED));   // MF 카메라(STA) + WIC
    {
        Encoder enc;
        if (!enc.Ok()) Log("WIC 초기화 실패 - JPEG 인코딩을 할 수 없습니다");
        ULONGLONG nextGrabOk = 0;     // grab 실패 후 다시 시도할 시각 (2초 간격)
        bool lastOk = true;
        Log("프레임 펌프 시작");
        while (!g_pumpStop) {
            const Options o = GetOptions();
            const DWORD interval = (DWORD)(1000 / std::max(1, std::min(30, o.fps)));
            const ULONGLONG t0 = GetTickCount64();

            // 다른 기능(침입 탐지, 카메라 영상 창 등)이 이미 읽고 있어 최근 프레임이 있으면 그대로 쓰고, 없을 때만 주인에게 읽어 달라고 한다
            if (!LatestFresh(interval) && t0 >= nextGrabOk) {
                std::lock_guard<std::mutex> lk(g_ownerMx);
                bool got = false;
                if (g_grab) {
                    try { got = g_grab(); } catch (...) { got = false; }
                }
                if (!got) nextGrabOk = GetTickCount64() + 2000;
            }

            Frame fr;
            bool have = CopyLatest(fr, 1500);
            std::string jpeg;
            UINT w = 0, h = 0;
            if (have && !enc.Encode(fr, o.width, o.height, o.quality, o.maxBytes, jpeg, w, h)) have = false;
            if (have != lastOk) {
                Log(have ? "카메라 프레임 수신 (%ux%u -> JPEG %ux%u)" : "카메라 프레임 없음 (카메라 없음/꺼짐/사용 중)",
                    fr.w, fr.h, w, h);
                lastOk = have;
            }
            g_camOk = have;
            {
                std::lock_guard<std::mutex> lk(g_jpegMx);
                if (have) {
                    g_jpeg.swap(jpeg);
                    g_jpegW = w;
                    g_jpegH = h;
                    ++g_seq;
                }
            }
            g_jpegCv.notify_all();

            const ULONGLONG el = GetTickCount64() - t0;
            DWORD wait = el < interval ? (DWORD)(interval - el) : 1;
            std::unique_lock<std::mutex> lk(g_jpegMx);
            g_jpegCv.wait_for(lk, std::chrono::milliseconds(wait), [] { return g_pumpStop.load(); });
        }
        Log("프레임 펌프 중지");
    }
    if (com) CoUninitialize();
}

void StopPumpLocked() {   // g_userMx 를 잡은 상태에서
    if (!g_pump.joinable()) return;
    g_pumpStop = true;
    g_jpegCv.notify_all();
    g_pump.join();
    g_camOk = false;
    {
        std::lock_guard<std::mutex> lk(g_ownerMx);
        if (g_release) {
            try { g_release(); } catch (...) {}
        }
    }
    std::lock_guard<std::mutex> lk(g_frameMx);
    g_latest = Frame();
}

}  // namespace

// ------------------------------------------------------------ 공개 함수
void Publish(int device, const BYTE* data, LONG stride, UINT32 w, UINT32 h, bool bottomUp) {
    if (g_users.load(std::memory_order_relaxed) == 0 || !data || w == 0 || h == 0 || stride < (LONG)w * 4) return;
    std::lock_guard<std::mutex> lk(g_frameMx);
    if (device != g_preferred) return;
    const ULONGLONG now = GetTickCount64();
    if (now - g_lastPublish < 40) return;               // 30fps 카메라를 모두 복사하지 않도록 (펌프는 최대 30fps)
    g_lastPublish = now;
    g_latest.w = w;
    g_latest.h = h;
    g_latest.tick = now;
    g_latest.bgra.resize((size_t)w * h * 4);
    for (UINT32 y = 0; y < h; ++y)
        memcpy(&g_latest.bgra[(size_t)y * w * 4], data + (size_t)(bottomUp ? (h - 1 - y) : y) * stride, (size_t)w * 4);
}

void SetOwner(int device, std::function<bool()> grab, std::function<void()> release) {
    {
        std::lock_guard<std::mutex> lk(g_ownerMx);
        g_grab = std::move(grab);
        g_release = std::move(release);
        g_hasOwner = (bool)g_grab;
    }
    std::lock_guard<std::mutex> lk(g_frameMx);
    g_preferred = device < 0 ? 0 : device;
    Log("카메라 주인 등록 (장치 #%d)", g_preferred);
}

void ClearOwner() {
    std::lock_guard<std::mutex> lk(g_ownerMx);   // 진행 중인 grab 이 끝날 때까지 기다린다
    if (g_grab) Log("카메라 주인 해제");
    g_grab = nullptr;
    g_release = nullptr;
    g_hasOwner = false;
}

bool HasOwner() { return g_hasOwner; }

void Configure(const Options& o) {
    std::lock_guard<std::mutex> lk(g_optMx);
    g_opt = o;
    if (g_opt.fps < 1) g_opt.fps = 1;
    if (g_opt.fps > 30) g_opt.fps = 30;
    if (g_opt.quality < 20) g_opt.quality = 20;
    if (g_opt.quality > 95) g_opt.quality = 95;
    if (g_opt.width < 64) g_opt.width = 64;
    if (g_opt.height < 48) g_opt.height = 48;
}

Options GetOptions() {
    std::lock_guard<std::mutex> lk(g_optMx);
    return g_opt;
}

void AddUser() {
    std::lock_guard<std::mutex> lk(g_userMx);
    if (g_users.fetch_add(1) == 0 && !g_pump.joinable()) {
        g_pumpStop = false;
        g_pump = std::thread(PumpLoop);
    }
}

void RemoveUser() {
    std::lock_guard<std::mutex> lk(g_userMx);
    if (g_users.load() <= 0) return;
    if (g_users.fetch_sub(1) == 1) StopPumpLocked();
}

bool WaitJpeg(uint64_t& seq, DWORD timeoutMs, std::string& jpeg, UINT* w, UINT* h) {
    std::unique_lock<std::mutex> lk(g_jpegMx);
    if (!g_jpegCv.wait_for(lk, std::chrono::milliseconds(timeoutMs), [&] { return g_seq > seq && g_camOk.load(); }))
        return false;
    seq = g_seq;
    jpeg = g_jpeg;
    if (w) *w = g_jpegW;
    if (h) *h = g_jpegH;
    return true;
}

bool CameraOk() { return g_camOk; }

void Shutdown() {
    std::lock_guard<std::mutex> lk(g_userMx);
    StopPumpLocked();
    g_users = 0;
}

void Log(const char* fmt, ...) {
    char msg[1024];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(msg, sizeof msg, fmt, ap);
    va_end(ap);
    SYSTEMTIME t;
    GetLocalTime(&t);
    std::lock_guard<std::mutex> lk(g_logMx);
    const std::string dir = ExeDir() + "\\log";
    CreateDirectoryA(dir.c_str(), nullptr);
    const std::string path = dir + "\\RemoteSender.log";
    WIN32_FILE_ATTRIBUTE_DATA fa;
    if (GetFileAttributesExA(path.c_str(), GetFileExInfoStandard, &fa) && fa.nFileSizeLow > 2u * 1024 * 1024) {
        const std::string old = path + ".old";
        MoveFileExA(path.c_str(), old.c_str(), MOVEFILE_REPLACE_EXISTING);
    }
    FILE* fp = fopen(path.c_str(), "ab");
    if (!fp) return;
    fprintf(fp, "%04d-%02d-%02d %02d:%02d:%02d.%03d [T%lu] %s\r\n", t.wYear, t.wMonth, t.wDay, t.wHour, t.wMinute,
            t.wSecond, t.wMilliseconds, GetCurrentThreadId(), msg);
    fclose(fp);
}

}  // namespace camshare
