#include "patchcart/engine.hpp"

#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <iostream>
#include <vector>

using namespace patchcart;

static bool writeWav16(const std::string& path, const std::vector<float>& interleavedStereo, int sampleRate) {
    std::ofstream f(path, std::ios::binary);
    if (!f) return false;
    const uint32_t numSamples = static_cast<uint32_t>(interleavedStereo.size());
    const uint32_t dataBytes  = numSamples * 2;
    const uint32_t riffSize   = 36 + dataBytes;
    const uint16_t audioFmt   = 1;
    const uint16_t channels   = 2;
    const uint32_t sr         = static_cast<uint32_t>(sampleRate);
    const uint32_t byteRate   = sr * channels * 2;
    const uint16_t blockAlign = channels * 2;
    const uint16_t bits       = 16;

    f.write("RIFF", 4); f.write(reinterpret_cast<const char*>(&riffSize), 4);
    f.write("WAVE", 4);
    f.write("fmt ", 4);
    const uint32_t fmtSize = 16;
    f.write(reinterpret_cast<const char*>(&fmtSize), 4);
    f.write(reinterpret_cast<const char*>(&audioFmt), 2);
    f.write(reinterpret_cast<const char*>(&channels), 2);
    f.write(reinterpret_cast<const char*>(&sr), 4);
    f.write(reinterpret_cast<const char*>(&byteRate), 4);
    f.write(reinterpret_cast<const char*>(&blockAlign), 2);
    f.write(reinterpret_cast<const char*>(&bits), 2);
    f.write("data", 4);
    f.write(reinterpret_cast<const char*>(&dataBytes), 4);

    for (float s : interleavedStereo) {
        const float c = std::clamp(s, -1.0f, 1.0f);
        const int16_t pcm = static_cast<int16_t>(std::lround(c * 32767.0f));
        f.write(reinterpret_cast<const char*>(&pcm), 2);
    }
    return true;
}

static int fail(const char* msg) {
    std::cerr << "[FAIL] " << msg << "\n";
    return 1;
}

int main() {
    constexpr float SR = 48000.0f;

    // 1. Test 1V/Oct calibration of VCO_COMPLEX (sine output zero-crossing frequency)
    {
        Engine eng(SR);
        int32_t vco = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco, 0, 0.5f); // 0.0 oct offset -> C4 (261.63 Hz)
        eng.setParam(vco, 3, 0.0f); // fold off
        eng.setParam(out, 0, 1.0f);
        eng.addCable(vco, 2, out, 0); // SINE -> OUT L
        eng.commit();

        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);

        int risingCrossings = 0;
        for (int i = 1; i < 48000; ++i) {
            float prev = buf[(i - 1) * 2];
            float cur  = buf[i * 2];
            if (prev <= 0.0f && cur > 0.0f) risingCrossings++;
        }
        if (std::abs(risingCrossings - 262) > 3) {
            std::cerr << "Measured crossings: " << risingCrossings << " (expected ~262)\n";
            return fail("VCO 1V/Oct C4 calibration out of tolerance");
        }
        std::cout << "[PASS] VCO 1V/Oct C4 calibration: " << risingCrossings << " Hz\n";
    }

    // 2. Test BUS_6 inter-display link + active summing
    {
        Engine eng(SR);
        int32_t vco1 = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t vco2 = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t busB = eng.addModule(ModuleType::BUS_6);
        int32_t busA = eng.addModule(ModuleType::BUS_6);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco1, 0, 0.5f);
        eng.setParam(vco2, 0, 0.75f); // +1 oct
        eng.setParam(out, 0, 0.8f);
        // Active sum both VCOs into BUS_B channel 0, receive from BUS_A channel 0
        eng.addCable(vco1, 2, busB, 0);
        eng.addCable(vco2, 2, busB, 0);
        eng.addCable(busA, 0, out, 0);
        eng.commit();

        std::vector<float> buf(2048 * 2, 0.0f);
        eng.render(buf.data(), 2048);
        double energy = 0.0;
        for (float s : buf) energy += s * s;
        const double rms = std::sqrt(energy / buf.size());
        if (rms < 0.2) return fail("BUS_6 virtual summing rail silent");
        auto tel = eng.readTelemetry();
        if (std::fabs(tel.busPeak[0]) < 1.0f) return fail("BUS_6 telemetry peak missing");
        std::cout << "[PASS] BUS_6 active sum + zero-latency link (RMS=" << rms << ", busPeak=" << tel.busPeak[0] << "V)\n";
    }

    // 3. Test deliberate feedback loop stability (VCO -> VCF -> BUS -> VCO FM + self-loop)
    {
        Engine eng(SR);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t vcf  = eng.addModule(ModuleType::VCF_SVF);
        int32_t busA = eng.addModule(ModuleType::BUS_6);
        int32_t busB = eng.addModule(ModuleType::BUS_6);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco, 4, 1.0f);  // Max FM
        eng.setParam(vcf, 1, 0.98f); // Self-oscillating resonance!
        eng.setParam(vcf, 4, 1.0f);  // Max drive
        eng.addCable(vco,  0, vcf,  0);
        eng.addCable(vcf,  0, busA, 4);
        eng.addCable(busB, 4, vco,  1); // Feedback via Bus!
        eng.addCable(vcf,  0, vcf,  2); // Direct self-feedback on VCF FM!
        eng.addCable(vcf,  0, out,  0);
        eng.commit();

        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);
        for (float s : buf) {
            if (!std::isfinite(s) || std::fabs(s) > 1.001f) {
                return fail("Feedback fuzzer produced NaN/Inf or unclipped sample");
            }
        }
        std::cout << "[PASS] Feedback loop fuzzer (1s max FM + self-oscillating VCF + Bus loop): finite & bounded\n";
    }

    // 4. Default Fenix Acid Drift patch render + WAV export + CPU benchmark
    {
        Engine eng(SR);
        eng.loadDefaultFenixPatch();

        constexpr int seconds = 4;
        constexpr int totalFrames = static_cast<int>(SR) * seconds;
        std::vector<float> wav(totalFrames * 2, 0.0f);

        const auto t0 = std::chrono::steady_clock::now();
        constexpr int cbFrames = 128; // realistic Android low-latency callback size
        for (int off = 0; off < totalFrames; off += cbFrames) {
            int n = std::min(cbFrames, totalFrames - off);
            eng.render(wav.data() + off * 2, n);
        }
        const auto t1 = std::chrono::steady_clock::now();
        const double renderMs = std::chrono::duration<double, std::milli>(t1 - t0).count();
        const double rtFactor = (seconds * 1000.0) / renderMs;

        double sumSq = 0.0;
        float peak = 0.0f;
        for (float s : wav) {
            if (!std::isfinite(s)) return fail("Fenix patch produced NaN/Inf");
            sumSq += s * s;
            peak = std::max(peak, std::fabs(s));
        }
        const double rms = std::sqrt(sumSq / wav.size());
        if (rms < 0.05 || peak < 0.2) return fail("Fenix patch output too quiet");

        writeWav16("fenix_acid_drift.wav", wav, static_cast<int>(SR));
        std::cout << "[PASS] Default Fenix patch 4s render: RMS=" << rms
                  << ", peak=" << peak
                  << ", time=" << renderMs << " ms (" << rtFactor << "x real-time, ~"
                  << (100.0 / rtFactor) << "% of 1 core)\n";
    }

    // 5. Heavy stress benchmark: 10× Fenix voices (50 DSP modules) running simultaneously!
    {
        Engine eng(SR);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        for (int v = 0; v < 10; ++v) {
            int32_t vco = eng.addModule(ModuleType::VCO_COMPLEX);
            int32_t vcf = eng.addModule(ModuleType::VCF_SVF);
            int32_t env = eng.addModule(ModuleType::ENV_FUNC);
            int32_t lfo = eng.addModule(ModuleType::LFO_NOISE);
            int32_t seq = eng.addModule(ModuleType::SEQ_8);
            eng.setParam(vco, 0, 0.3f + v * 0.04f);
            eng.addCable(seq, 0, vco, 0);
            eng.addCable(seq, 1, env, 0);
            eng.addCable(lfo, 0, vcf, 2);
            eng.addCable(vco, 0, vcf, 0);
            eng.addCable(env, 0, vcf, 1);
            eng.addCable(vcf, 0, out, v & 1);
        }
        eng.commit();

        constexpr int totalFrames = 48000 * 2; // 2 seconds of 51 active modules
        std::vector<float> buf(128 * 2, 0.0f);
        const auto t0 = std::chrono::steady_clock::now();
        for (int off = 0; off < totalFrames; off += 128) {
            eng.render(buf.data(), 128);
        }
        const auto t1 = std::chrono::steady_clock::now();
        const double ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
        const double pct = (ms / 2000.0) * 100.0;
        std::cout << "[BENCH] 51 active DSP modules @ 48 kHz: " << ms << " ms for 2.0s audio ("
                  << pct << "% of 1 x86_64 core)\n";
    }

    return 0;
}
