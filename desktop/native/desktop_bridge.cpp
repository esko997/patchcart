#include "desktop_bridge.h"

#include "patchcart/engine.hpp"

#include <SDL3/SDL.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <dirent.h>
#include <memory>
#include <string>
#include <sys/stat.h>
#include <vector>

namespace {

constexpr int SAMPLE_RATE = 48000;
constexpr int RENDER_CHUNK_FRAMES = 256;

std::unique_ptr<patchcart::Engine> g_engine;
SDL_AudioStream* g_outStream = nullptr;
SDL_AudioStream* g_micStream = nullptr;
std::atomic<int> g_xruns{0};
std::atomic<int> g_burstFrames{RENDER_CHUNK_FRAMES};
std::atomic<float> g_cpuLoadPct{0.0f};
Uint64 g_lastCallbackNs = 0;

// Reusable nearest-neighbor ARGB textures (2 slots for optional F3 split-screen dual viewport!)
SDL_Texture* g_tex[2] = { nullptr, nullptr };
int g_texW[2] = { 0, 0 };
int g_texH[2] = { 0, 0 };

void SDLCALL audioOutCallback(void* /*userdata*/, SDL_AudioStream* stream, int additionalBytes, int /*totalBytes*/) {
    if (!g_engine || additionalBytes <= 0) return;
    const Uint64 t0 = SDL_GetTicksNS();
    if (g_lastCallbackNs != 0 && (t0 - g_lastCallbackNs) > 40000000ULL) {
        g_xruns.fetch_add(1, std::memory_order_relaxed);
    }
    g_lastCallbackNs = t0;

    float buf[RENDER_CHUNK_FRAMES * 2];
    int framesLeft = additionalBytes / (2 * static_cast<int>(sizeof(float)));
    if (framesLeft > 0) g_burstFrames.store(framesLeft, std::memory_order_relaxed);

    int totalFramesRendered = 0;
    while (framesLeft > 0) {
        const int n = std::min(framesLeft, RENDER_CHUNK_FRAMES);
        g_engine->render(buf, n);
        SDL_PutAudioStreamData(stream, buf, n * 2 * static_cast<int>(sizeof(float)));
        framesLeft -= n;
        totalFramesRendered += n;
    }

    const Uint64 elapsedNs = SDL_GetTicksNS() - t0;
    if (totalFramesRendered > 0) {
        const double budgetNs = (static_cast<double>(totalFramesRendered) / static_cast<double>(SAMPLE_RATE)) * 1e9;
        const float load = static_cast<float>((static_cast<double>(elapsedNs) / budgetNs) * 100.0);
        const float prev = g_cpuLoadPct.load(std::memory_order_relaxed);
        g_cpuLoadPct.store(prev * 0.85f + load * 0.15f, std::memory_order_relaxed);
    }
}

void SDLCALL audioMicCallback(void* /*userdata*/, SDL_AudioStream* stream, int additionalBytes, int /*totalBytes*/) {
    if (!g_engine || additionalBytes <= 0) return;
    float buf[512];
    int bytesLeft = additionalBytes;
    while (bytesLeft > 0) {
        const int want = std::min(bytesLeft, static_cast<int>(sizeof(buf)));
        const int got = SDL_GetAudioStreamData(stream, buf, want);
        if (got <= 0) break;
        const int samples = got / static_cast<int>(sizeof(float));
        g_engine->pushMicSamples(buf, samples);
        bytesLeft -= got;
    }
}

} // namespace

extern "C" {

void pc_init(const char* rec_dir) {
    if (!g_engine) {
        g_engine = std::make_unique<patchcart::Engine>(static_cast<float>(SAMPLE_RATE));
    }
    if (rec_dir && rec_dir[0] != '\0') {
        g_engine->setRecordingDir(rec_dir);
    }
}

void pc_shutdown(void) {
    pc_set_mic_enabled(0);
    pc_stop_audio();
    pc_release_texture();
    g_engine.reset();
}

int pc_start_audio(void) {
    if (!g_engine) pc_init("");
    if (g_outStream) return 1;

    SDL_AudioSpec spec;
    spec.format = SDL_AUDIO_F32;
    spec.channels = 2;
    spec.freq = SAMPLE_RATE;

    g_lastCallbackNs = 0;
    g_outStream = SDL_OpenAudioDeviceStream(SDL_AUDIO_DEVICE_DEFAULT_PLAYBACK, &spec, audioOutCallback, nullptr);
    if (!g_outStream) {
        SDL_Log("PatchCart: SDL_OpenAudioDeviceStream playback failed: %s", SDL_GetError());
        return 0;
    }
    SDL_ResumeAudioStreamDevice(g_outStream);
    return 1;
}

void pc_stop_audio(void) {
    if (g_outStream) {
        SDL_DestroyAudioStream(g_outStream);
        g_outStream = nullptr;
    }
}

int pc_set_mic_enabled(int enabled) {
    if (!enabled) {
        if (g_micStream) {
            SDL_DestroyAudioStream(g_micStream);
            g_micStream = nullptr;
        }
        return 1;
    }
    if (g_micStream) return 1;
    SDL_AudioSpec spec;
    spec.format = SDL_AUDIO_F32;
    spec.channels = 1;
    spec.freq = SAMPLE_RATE;
    g_micStream = SDL_OpenAudioDeviceStream(SDL_AUDIO_DEVICE_DEFAULT_RECORDING, &spec, audioMicCallback, nullptr);
    if (!g_micStream) {
        SDL_Log("PatchCart: SDL_OpenAudioDeviceStream mic failed: %s", SDL_GetError());
        return 0;
    }
    SDL_ResumeAudioStreamDevice(g_micStream);
    return 1;
}

void pc_set_master_mute(int muted) {
    if (g_engine) g_engine->setMasterMute(muted != 0);
}

void pc_trigger_jack_click(int plug_in) {
    if (g_engine) g_engine->triggerJackClick(plug_in != 0);
}

void pc_set_record_dir(const char* rec_dir) {
    if (g_engine && rec_dir) g_engine->setRecordingDir(rec_dir);
}

void pc_clear_patch(void) {
    if (g_engine) g_engine->clearPatch();
}

int pc_add_module(int type_ord, int req_id) {
    if (!g_engine) return -1;
    return g_engine->addModule(static_cast<patchcart::ModuleType>(type_ord), req_id);
}

void pc_remove_module(int mod_id) {
    if (g_engine) g_engine->removeModule(mod_id);
}

void pc_set_param(int mod_id, int param_idx, float value) {
    if (g_engine) g_engine->setParam(mod_id, param_idx, value);
}

void pc_set_cv_atten(int mod_id, int param_idx, float value) {
    if (g_engine) g_engine->setCvAtten(mod_id, param_idx, value);
}

void pc_set_desk_channel_param(int ch, int param_idx, float value) {
    if (g_engine) g_engine->setDeskChannelParam(ch, param_idx, value);
}

void pc_set_desk_master_param(int param_idx, float value) {
    if (g_engine) g_engine->setDeskMasterParam(param_idx, value);
}

int pc_add_cable(int fm, int fp, int tm, int tp, int req_id) {
    if (!g_engine) return -1;
    return g_engine->addCable(fm, fp, tm, tp, req_id);
}

void pc_remove_cable(int cable_id) {
    if (g_engine) g_engine->removeCable(cable_id);
}

void pc_commit(void) {
    if (g_engine) g_engine->commit();
}

void pc_read_telemetry(float* out_buf, int max_floats) {
    if (!out_buf || max_floats < 220 || !g_engine) return;
    const patchcart::EngineTelemetry t = g_engine->readTelemetry();

    out_buf[0] = t.masterPeakL;
    out_buf[1] = t.masterPeakR;
    out_buf[2] = g_cpuLoadPct.load(std::memory_order_relaxed);
    const int maxMods = std::min(static_cast<int>(t.moduleCount), (max_floats - 220) / 37);
    out_buf[3] = static_cast<float>(maxMods);
    for (int i = 0; i < 64; ++i) out_buf[4 + i] = t.scope[i];
    for (int i = 0; i < 64; ++i) out_buf[68 + i] = t.crtA[i];
    for (int i = 0; i < 64; ++i) out_buf[132 + i] = t.crtB[i];
    for (int i = 0; i < 6; ++i) out_buf[196 + i] = t.busPeak[i];
    for (int i = 0; i < 16; ++i) out_buf[202 + i] = t.deskPeak[i];
    out_buf[218] = t.deskMasterPeakL;
    out_buf[219] = t.deskMasterPeakR;

    int off = 220;
    for (int m = 0; m < maxMods; ++m) {
        const auto& mt = t.modules[m];
        out_buf[off] = static_cast<float>(mt.moduleId);
        for (int p = 0; p < 16; ++p) out_buf[off + 1 + p] = mt.inPeak[p];
        for (int p = 0; p < 16; ++p) out_buf[off + 17 + p] = mt.outPeak[p];
        for (int a = 0; a < 4; ++a) out_buf[off + 33 + a] = mt.aux[a];
        off += 37;
    }
}

void pc_read_diagnostics(int* out4) {
    if (!out4) return;
    out4[0] = SAMPLE_RATE;
    out4[1] = g_burstFrames.load(std::memory_order_relaxed);
    out4[2] = (g_outStream != nullptr) ? 1 : 0;
    out4[3] = g_xruns.load(std::memory_order_relaxed);
}

float pc_render_smoke_rms(int num_frames) {
    if (!g_engine || num_frames <= 0) return 0.0f;
    std::vector<float> buf(static_cast<size_t>(num_frames) * 2, 0.0f);
    g_engine->render(buf.data(), num_frames);
    double sumSq = 0.0;
    for (float s : buf) sumSq += static_cast<double>(s) * static_cast<double>(s);
    return static_cast<float>(std::sqrt(sumSq / static_cast<double>(buf.size())));
}

int pc_list_wav_takes(const char* rec_dir, char* out_buf, int max_bytes) {
    if (!rec_dir || !out_buf || max_bytes <= 1) return 0;
    DIR* d = opendir(rec_dir);
    if (!d) { out_buf[0] = '\0'; return 0; }
    std::string acc;
    struct dirent* ent = nullptr;
    while ((ent = readdir(d)) != nullptr) {
        std::string name(ent->d_name);
        if (name.size() < 4) continue;
        std::string tail = name.substr(name.size() - 4);
        for (char& c : tail) if (c >= 'A' && c <= 'Z') c = static_cast<char>(c - 'A' + 'a');
        if (tail != ".wav") continue;
        std::string full = std::string(rec_dir) + "/" + name;
        struct stat st{};
        long kb = 1;
        if (stat(full.c_str(), &st) == 0) {
            kb = std::max(1L, static_cast<long>(st.st_size / 1024));
        }
        char line[320];
        std::snprintf(line, sizeof(line), "%s (%ld KB)\n", name.c_str(), kb);
        if (static_cast<int>(acc.size() + std::strlen(line) + 1) >= max_bytes) break;
        acc += line;
    }
    closedir(d);
    std::memcpy(out_buf, acc.data(), acc.size());
    out_buf[acc.size()] = '\0';
    return static_cast<int>(acc.size());
}

void pc_blit_argb(void* sdl_renderer, int slot, const int32_t* argb, int w, int h, float left, float top, int scale) {
    auto* renderer = static_cast<SDL_Renderer*>(sdl_renderer);
    if (!renderer || !argb || w <= 0 || h <= 0) return;
    const int s = (slot == 1) ? 1 : 0;

    if (!g_tex[s] || g_texW[s] != w || g_texH[s] != h) {
        if (g_tex[s]) SDL_DestroyTexture(g_tex[s]);
        g_tex[s] = SDL_CreateTexture(renderer, SDL_PIXELFORMAT_ARGB8888, SDL_TEXTUREACCESS_STREAMING, w, h);
        if (!g_tex[s]) return;
        SDL_SetTextureScaleMode(g_tex[s], SDL_SCALEMODE_NEAREST);
        g_texW[s] = w;
        g_texH[s] = h;
    }
    SDL_UpdateTexture(g_tex[s], nullptr, argb, w * static_cast<int>(sizeof(int32_t)));
    SDL_FRect dst{ left, top, static_cast<float>(w * scale), static_cast<float>(h * scale) };
    SDL_RenderTexture(renderer, g_tex[s], nullptr, &dst);
}

void pc_release_texture(void) {
    for (int s = 0; s < 2; ++s) {
        if (g_tex[s]) {
            SDL_DestroyTexture(g_tex[s]);
            g_tex[s] = nullptr;
            g_texW[s] = 0;
            g_texH[s] = 0;
        }
    }
}

int pc_save_bmp(void* sdl_renderer, const char* path) {
    auto* renderer = static_cast<SDL_Renderer*>(sdl_renderer);
    if (!renderer || !path) return 0;
    SDL_Surface* surf = SDL_RenderReadPixels(renderer, nullptr);
    if (!surf) return 0;
    const bool ok = SDL_SaveBMP(surf, path);
    SDL_DestroySurface(surf);
    return ok ? 1 : 0;
}

} // extern "C"
