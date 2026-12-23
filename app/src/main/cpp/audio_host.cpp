#include "patchcart/engine.hpp"

#include <aaudio/AAudio.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <unistd.h>

#include <atomic>
#include <chrono>
#include <memory>
#include <mutex>
#include <thread>

#define LOG_TAG "PatchCartDSP"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Dynamic ADPF loader (API 33+) so minSdk 26 runs cleanly while modern Android gets scheduler hints.
struct AdpfApi {
    using GetManagerFn = void* (*)();
    using CreateSessionFn = void* (*)(void*, const int32_t*, size_t, int64_t);
    using ReportDurationFn = int (*)(void*, int64_t);
    using CloseSessionFn = void (*)(void*);

    GetManagerFn getManager = nullptr;
    CreateSessionFn createSession = nullptr;
    ReportDurationFn reportDuration = nullptr;
    CloseSessionFn closeSession = nullptr;

    void* session = nullptr;
    std::atomic<bool> sessionReady{ false };

    AdpfApi() {
        void* lib = dlopen("libandroid.so", RTLD_NOW);
        if (!lib) return;
        getManager     = reinterpret_cast<GetManagerFn>(dlsym(lib, "APerformanceHint_getManager"));
        createSession  = reinterpret_cast<CreateSessionFn>(dlsym(lib, "APerformanceHint_createSession"));
        reportDuration = reinterpret_cast<ReportDurationFn>(dlsym(lib, "APerformanceHint_reportActualWorkDuration"));
        closeSession   = reinterpret_cast<CloseSessionFn>(dlsym(lib, "APerformanceHint_closeSession"));
    }

    void ensureAudioThreadSession(int64_t targetDurationNs) {
        if (sessionReady.load(std::memory_order_relaxed)) return;
        if (!getManager || !createSession) {
            sessionReady.store(true, std::memory_order_relaxed);
            return;
        }
        void* mgr = getManager();
        if (mgr) {
            int32_t tid = static_cast<int32_t>(gettid());
            session = createSession(mgr, &tid, 1, targetDurationNs);
            if (session) LOGI("ADPF performance hint session attached (tid=%d, target=%lld ns)", tid, (long long)targetDurationNs);
        }
        sessionReady.store(true, std::memory_order_relaxed);
    }

    void reportWork(int64_t actualNs) {
        if (session && reportDuration && actualNs > 0) {
            reportDuration(session, actualNs);
        }
    }

    void close() {
        if (session && closeSession) {
            closeSession(session);
            session = nullptr;
        }
        sessionReady.store(false, std::memory_order_relaxed);
    }
};

struct AudioHost {
    patchcart::Engine engine{ 48000.0f };
    AdpfApi adpf;
    std::mutex streamMutex;
    AAudioStream* stream = nullptr;
    AAudioStream* micStream = nullptr;
    std::atomic<bool> running{ false };
    std::atomic<uint64_t> lifecycle{1};
    std::atomic<bool> restarting{ false };
    std::atomic<bool> micWanted{ false };
    int64_t targetCallbackNs = 4000000; // updated once stream opens

    static aaudio_data_callback_result_t onMicData(
        AAudioStream* /*stream*/, void* userData, void* audioData, int32_t numFrames
    ) {
        auto* host = static_cast<AudioHost*>(userData);
        host->engine.pushMicSamples(static_cast<const float*>(audioData), numFrames);
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }

    static aaudio_data_callback_result_t onAudioData(
        AAudioStream* /*stream*/, void* userData, void* audioData, int32_t numFrames
    ) {
        auto* host = static_cast<AudioHost*>(userData);
        host->adpf.ensureAudioThreadSession(host->targetCallbackNs);
        const auto t0 = std::chrono::steady_clock::now();
        host->engine.render(static_cast<float*>(audioData), numFrames);
        const auto t1 = std::chrono::steady_clock::now();
        const int64_t workNs = std::chrono::duration_cast<std::chrono::nanoseconds>(t1 - t0).count();
        host->adpf.reportWork(workNs);
        return AAUDIO_CALLBACK_RESULT_CONTINUE;
    }

    static void onAudioError(AAudioStream* /*stream*/, void* userData, aaudio_result_t error) {
        auto* host = static_cast<AudioHost*>(userData);
        LOGE("AAudio stream error (%d): scheduling safe restart", error);
        const auto epoch = host->lifecycle.load();
        if (!host->running.load(std::memory_order_relaxed)) return;
        bool expected = false;
        if (!host->restarting.compare_exchange_strong(expected, true, std::memory_order_acq_rel)) {
            return; // already recovering from a route change / BT disconnect
        }
        std::thread([host, epoch]() {
            host->stopStreamInternal(false, epoch);
            bool started = false;
            for (int attempt = 0; attempt < 4 && !started; ++attempt) {
                if (attempt > 0) std::this_thread::sleep_for(std::chrono::milliseconds(140 * attempt));
                started = host->startStream(epoch);
            }
            if (started) {
                host->startMicStream(epoch);
            }
            host->restarting.store(false, std::memory_order_release);
        }).detach();
    }

    bool startStream(uint64_t epoch = 0) {
        std::lock_guard<std::mutex> lock(streamMutex);
        if (epoch && epoch != lifecycle.load()) return false;
        if (stream) return true;

        AAudioStreamBuilder* builder = nullptr;
        if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK || !builder) {
            LOGE("Failed to create AAudioStreamBuilder");
            return false;
        }
        AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
        AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
        AAudioStreamBuilder_setChannelCount(builder, 2);
        AAudioStreamBuilder_setSampleRate(builder, 48000);
        AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
        AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_EXCLUSIVE);
        if (__builtin_available(android 28, *)) {
            AAudioStreamBuilder_setUsage(builder, AAUDIO_USAGE_MEDIA);
            AAudioStreamBuilder_setContentType(builder, AAUDIO_CONTENT_TYPE_MUSIC);
        }
        AAudioStreamBuilder_setDataCallback(builder, &AudioHost::onAudioData, this);
        AAudioStreamBuilder_setErrorCallback(builder, &AudioHost::onAudioError, this);

        aaudio_result_t res = AAudioStreamBuilder_openStream(builder, &stream);
        if (res != AAUDIO_OK) {
            // Fallback 1: shared mode @ 48 kHz
            AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_SHARED);
            res = AAudioStreamBuilder_openStream(builder, &stream);
        }
        if (res != AAUDIO_OK) {
            // Fallback 2: native device sample rate (e.g. 44.1 kHz Bluetooth / USB DAC!) & default perf mode
            AAudioStreamBuilder_setSampleRate(builder, AAUDIO_UNSPECIFIED);
            AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_NONE);
            res = AAudioStreamBuilder_openStream(builder, &stream);
        }
        AAudioStreamBuilder_delete(builder);

        if (res != AAUDIO_OK || !stream) {
            LOGE("AAudioStreamBuilder_openStream failed: %d", res);
            stream = nullptr;
            return false;
        }

        const int32_t actualSr = AAudioStream_getSampleRate(stream);
        const int32_t burst = AAudioStream_getFramesPerBurst(stream);
        AAudioStream_setBufferSizeInFrames(stream, burst * 2);
        engine.setSampleRate(static_cast<float>(actualSr));
        targetCallbackNs = static_cast<int64_t>((static_cast<double>(burst) / actualSr) * 1e9);

        res = AAudioStream_requestStart(stream);
        if (res != AAUDIO_OK) {
            LOGE("AAudioStream_requestStart failed: %d", res);
            AAudioStream_close(stream);
            stream = nullptr;
            return false;
        }
        running.store(true, std::memory_order_relaxed);
        LOGI("AAudio started: sr=%d, burst=%d, sharing=%d", actualSr, burst, AAudioStream_getSharingMode(stream));
        return true;
    }

    bool startMicStream(uint64_t epoch = 0) {
        std::lock_guard<std::mutex> lock(streamMutex);
        if (epoch && epoch != lifecycle.load()) return false;
        if (epoch && !micWanted.load()) return false;
        micWanted.store(true, std::memory_order_relaxed);
        if (micStream) return true;
        AAudioStreamBuilder* builder = nullptr;
        if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK || !builder) return false;
        AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_INPUT);
        AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
        AAudioStreamBuilder_setChannelCount(builder, 1);
        AAudioStreamBuilder_setSampleRate(builder, static_cast<int32_t>(engine.sampleRate()));
        AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
        AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_SHARED);
        if (__builtin_available(android 28, *)) {
            AAudioStreamBuilder_setInputPreset(builder, AAUDIO_INPUT_PRESET_UNPROCESSED);
        }
        AAudioStreamBuilder_setDataCallback(builder, &AudioHost::onMicData, this);
        aaudio_result_t res = AAudioStreamBuilder_openStream(builder, &micStream);
        if (res != AAUDIO_OK) {
            if (__builtin_available(android 28, *)) {
                AAudioStreamBuilder_setInputPreset(builder, AAUDIO_INPUT_PRESET_GENERIC);
            }
            res = AAudioStreamBuilder_openStream(builder, &micStream);
        }
        AAudioStreamBuilder_delete(builder);
        if (res != AAUDIO_OK || !micStream) {
            LOGE("AAudio mic open failed: %d", res);
            micStream = nullptr;
            return false;
        }
        res = AAudioStream_requestStart(micStream);
        if (res != AAUDIO_OK) {
            AAudioStream_close(micStream);
            micStream = nullptr;
            return false;
        }
        LOGI("AAudio mic input started (sr=%d)", AAudioStream_getSampleRate(micStream));
        return true;
    }

    void stopMicStream() {
        std::lock_guard<std::mutex> lock(streamMutex);
        micWanted.store(false, std::memory_order_relaxed);
        if (micStream) {
            AAudioStream_requestStop(micStream);
            AAudioStream_close(micStream);
            micStream = nullptr;
            LOGI("AAudio mic input stopped");
        }
    }

    void stopStreamInternal(bool clearWantMic, uint64_t epoch = 0) {
        std::lock_guard<std::mutex> lock(streamMutex);
        if (epoch && epoch != lifecycle.load()) return;
        if (clearWantMic) ++lifecycle;
        running.store(false, std::memory_order_relaxed);
        if (clearWantMic) micWanted.store(false, std::memory_order_relaxed);
        if (micStream) {
            AAudioStream_requestStop(micStream);
            AAudioStream_close(micStream);
            micStream = nullptr;
        }
        if (stream) {
            AAudioStream_requestStop(stream);
            AAudioStream_close(stream);
            stream = nullptr;
        }
        engine.streamStopped();
        adpf.close();
    }

    void stopStream() {
        stopStreamInternal(/*clearWantMic*/ true);
    }
};

AudioHost& getHost() {
    static AudioHost host;
    return host;
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_midiReceive(JNIEnv* env, jobject, jbyteArray data, jint start, jint count, jlong when) {
    if (start<0 || count<0 || start>env->GetArrayLength(data)-count) return;
    auto& m = getHost().engine.midi;
    jbyte chunk[128];
    while (count>0) {
        int n = std::min(128,int(count));
        env->GetByteArrayRegion(data,start,n,chunk);
        for (int i=0;i<n;++i) m.byte(uint8_t(chunk[i]), when);
        start+=n; count-=n;
    }
}
JNIEXPORT jint JNICALL Java_org_patchcart_android_NativeDsp_midiNext(JNIEnv*, jobject) {
    return getHost().engine.midi.next();
}
JNIEXPORT jlong JNICALL Java_org_patchcart_android_NativeDsp_midiTime(JNIEnv*, jobject) {
    return getHost().engine.midi.timestamp;
}
JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_midiOpen(JNIEnv*, jobject, jboolean output) {
    getHost().engine.midi.connect(output);
}
JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_midiClose(JNIEnv*, jobject, jboolean panic) {
    getHost().engine.midi.disconnect(panic);
}
JNIEXPORT jint JNICALL Java_org_patchcart_android_NativeDsp_liveEvent(JNIEnv*, jobject, jboolean scene) {
    auto& m = getHost().engine.midi;
    return scene ? m.sceneRequest.exchange(0) : m.nextCC();
}
JNIEXPORT jboolean JNICALL Java_org_patchcart_android_NativeDsp_loadSample(JNIEnv* env, jobject, jstring name, jboolean impulse) {
    const char* str = env->GetStringUTFChars(name, nullptr);
    if (!str) return JNI_FALSE;
    bool ok = getHost().engine.loadSample(str, impulse);
    env->ReleaseStringUTFChars(name,str);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_takeCommand(JNIEnv* env, jobject, jstring name, jint op, jint first, jint last) {
    const char* str = env->GetStringUTFChars(name, nullptr);
    if (!str) return;
    getHost().engine.takeCommand(str,op,first,last);
    env->ReleaseStringUTFChars(name,str);
}
JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_takeInfo(JNIEnv* env, jobject, jfloatArray out) {
    constexpr auto count = patchcart::TakePlayer::infoSize;
    if (env->GetArrayLength(out) < count) return;
    float data[count];
    getHost().engine.takeInfo(data);
    env->SetFloatArrayRegion(out,0,count,data);
}

JNIEXPORT jboolean JNICALL Java_org_patchcart_android_NativeDsp_nativeStart(JNIEnv*, jobject) {
    return getHost().startStream() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeStop(JNIEnv*, jobject) {
    getHost().stopStream();
}

JNIEXPORT jboolean JNICALL Java_org_patchcart_android_NativeDsp_nativeStartMic(JNIEnv*, jobject) {
    return getHost().startMicStream() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeStopMic(JNIEnv*, jobject) {
    getHost().stopMicStream();
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetMasterMute(JNIEnv*, jobject, jboolean muted) {
    getHost().engine.setMasterMute(muted == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeTriggerJackClick(JNIEnv*, jobject, jboolean plugIn) {
    getHost().engine.triggerJackClick(plugIn == JNI_TRUE);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeClearPatch(JNIEnv*, jobject) {
    getHost().engine.clearPatch();
}

JNIEXPORT jint JNICALL Java_org_patchcart_android_NativeDsp_nativeAddModule(JNIEnv*, jobject, jint typeOrd, jint reqId) {
    return getHost().engine.addModule(static_cast<patchcart::ModuleType>(typeOrd), reqId);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetParam(JNIEnv*, jobject, jint modId, jint paramIdx, jfloat value) {
    getHost().engine.setParam(modId, paramIdx, value);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetCvAtten(JNIEnv*, jobject, jint modId, jint paramIdx, jfloat value) {
    getHost().engine.setCvAtten(modId, paramIdx, value);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetDeskChannelParam(JNIEnv*, jobject, jint ch, jint paramIdx, jfloat value) {
    getHost().engine.setDeskChannelParam(ch, paramIdx, value);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetDeskMasterParam(JNIEnv*, jobject, jint paramIdx, jfloat value) {
    getHost().engine.setDeskMasterParam(paramIdx, value);
}

JNIEXPORT jint JNICALL Java_org_patchcart_android_NativeDsp_nativeAddCable(JNIEnv*, jobject, jint fm, jint fp, jint tm, jint tp, jint reqId) {
    return getHost().engine.addCable(fm, fp, tm, tp, reqId);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeRemoveCable(JNIEnv*, jobject, jint cableId) {
    getHost().engine.removeCable(cableId);
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeCommit(JNIEnv*, jobject) {
    getHost().engine.commit();
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeSetRecordDir(JNIEnv* env, jobject, jstring jDir) {
    if (!jDir) return;
    const char* c = env->GetStringUTFChars(jDir, nullptr);
    if (c) {
        getHost().engine.setRecordingDir(std::string(c));
        env->ReleaseStringUTFChars(jDir, c);
    }
}

JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeReadDiagnostics(JNIEnv* env, jobject, jintArray out4) {
    if (!out4 || env->GetArrayLength(out4) < 4) return;
    auto& host = getHost();
    std::lock_guard<std::mutex> lock(host.streamMutex);
    jint vals[4] = { 48000, 128, 0, 0 };
    if (host.stream) {
        vals[0] = AAudioStream_getSampleRate(host.stream);
        vals[1] = AAudioStream_getFramesPerBurst(host.stream);
        vals[2] = (AAudioStream_getSharingMode(host.stream) == AAUDIO_SHARING_MODE_EXCLUSIVE) ? 1 : 0;
        vals[3] = AAudioStream_getXRunCount(host.stream);
    }
    env->SetIntArrayRegion(out4, 0, 4, vals);
}

// Flat telemetry layout (zero-allocation JNI transfer):
// [0] masterPeakL, [1] masterPeakR, [2] cpuLoadPct, [3] moduleCount
// [4..67] scope[64]
// [68..131] crtA[64]
// [132..195] crtB[64]
// [196..201] busPeak[6]
// [202..217] deskPeak[16], [218] deskMasterPeakL, [219] deskMasterPeakR
// [220 + m*37]: modId, inPeak[16], outPeak[16], aux[4]
JNIEXPORT void JNICALL Java_org_patchcart_android_NativeDsp_nativeReadTelemetry(JNIEnv* env, jobject, jfloatArray outArr) {
    jfloat packed[patchcart::Engine::TELEMETRY_FLOATS];
    const auto n = getHost().engine.packTelemetry(packed, env->GetArrayLength(outArr));
    if (n) env->SetFloatArrayRegion(outArr, 0, n, packed);
}

} // extern "C"
