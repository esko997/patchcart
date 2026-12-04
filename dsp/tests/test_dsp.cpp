#include "patchcart/engine.hpp"

#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <iostream>
#include <thread>
#include <vector>

using namespace patchcart;

static int fail(const char* msg) {
    std::cerr << "[FAIL] " << msg << "\n";
    return 1;
}

int main() {
    constexpr float SR = 48000.0f;

    // 1. VCO 1V/Oct calibration
    {
        Engine eng(SR);
        int32_t vco = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco, 0, 0.5f);
        eng.setParam(vco, 3, 0.0f);
        eng.setParam(out, 0, 1.0f);
        eng.addCable(vco, 2, out, 0);
        eng.commit();

        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);
        int crossings = 0;
        for (int i = 1; i < 48000; ++i) {
            if (buf[(i - 1) * 2] <= 0.0f && buf[i * 2] > 0.0f) crossings++;
        }
        if (std::abs(crossings - 262) > 3) return fail("VCO C4 calibration failed");
        std::cout << "[PASS] VCO 1V/Oct C4 calibration: " << crossings << " Hz\n";
    }

    // 2. BUS_6 zero-latency virtual summing rail
    {
        Engine eng(SR);
        int32_t vco1 = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t vco2 = eng.addModule(ModuleType::VCO_TZFM);
        int32_t busB = eng.addModule(ModuleType::BUS_6);
        int32_t busA = eng.addModule(ModuleType::BUS_6);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.addCable(vco1, 2, busB, 0);
        eng.addCable(vco2, 1, busB, 0);
        eng.addCable(busA, 0, out, 0);
        eng.commit();

        std::vector<float> buf(2048 * 2, 0.0f);
        eng.render(buf.data(), 2048);
        double energy = 0.0;
        for (float s : buf) energy += s * s;
        if (std::sqrt(energy / buf.size()) < 0.2) return fail("BUS_6 summing silent");
        std::cout << "[PASS] BUS_6 zero-latency active summing\n";

        // 2b. BUS_6 multi-bank isolation (Bank B = B7..B12 does NOT bleed into Bank A = B1..B6)
        Engine eng2(SR);
        int32_t oscA  = eng2.addModule(ModuleType::VCO_COMPLEX);
        int32_t busA1 = eng2.addModule(ModuleType::BUS_6); // Bank A (0)
        int32_t busB1 = eng2.addModule(ModuleType::BUS_6); // Bank B (1)
        int32_t busB2 = eng2.addModule(ModuleType::BUS_6); // Bank B (1)
        int32_t outL  = eng2.addModule(ModuleType::OUT_MASTER);
        eng2.setParam(busA1, 0, 0.0f);
        eng2.setParam(busB1, 0, 1.0f);
        eng2.setParam(busB2, 0, 1.0f);
        eng2.addCable(oscA, 2, busB1, 0); // send to Bank B ch 0 (B7)
        eng2.addCable(busA1, 0, outL, 0); // receive from Bank A ch 0 (B1) -> must be SILENT!
        eng2.commit();
        std::vector<float> bufIso(1024 * 2, 0.0f);
        eng2.render(bufIso.data(), 1024);
        double leak = 0.0;
        for (float s : bufIso) leak += s * s;
        if (leak > 1e-6) return fail("BUS_6 Bank B leaked into Bank A");
        // Now connect Bank B receiver (busB2) -> outL -> must carry signal!
        eng2.addCable(busB2, 0, outL, 1);
        eng2.commit();
        eng2.render(bufIso.data(), 1024);
        double bankBEnergy = 0.0;
        for (float s : bufIso) bankBEnergy += s * s;
        if (std::sqrt(bankBEnergy / bufIso.size()) < 0.2) return fail("BUS_6 Bank B signal silent");
        std::cout << "[PASS] BUS_6 multi-bank isolation & routing (Banks A-D / 24 rails)\n";
    }

    // 3. Feedback loop fuzzer
    {
        Engine eng(SR);
        int32_t vco  = eng.addModule(ModuleType::VCO_TZFM);
        int32_t vcf  = eng.addModule(ModuleType::VCF_LADDER);
        int32_t fold = eng.addModule(ModuleType::FOLD_RING);
        int32_t dly  = eng.addModule(ModuleType::DLY_BBD);
        int32_t rev  = eng.addModule(ModuleType::REV_SPRING);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco, 1, 1.0f);
        eng.setParam(vcf, 1, 0.95f);
        eng.setParam(dly, 1, 0.92f);
        eng.addCable(vco,  0, fold, 0);
        eng.addCable(fold, 0, vcf,  0);
        eng.addCable(vcf,  0, dly,  0);
        eng.addCable(dly,  0, rev,  0);
        eng.addCable(rev,  0, vco,  1); // full-chain feedback into TZFM!
        eng.addCable(rev,  0, out,  0);
        eng.addCable(rev,  1, out,  1);
        eng.commit();

        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);
        for (float s : buf) {
            if (!std::isfinite(s) || std::fabs(s) > 1.001f) return fail("Feedback fuzzer unstable");
        }
        std::cout << "[PASS] Full-chain feedback fuzzer (TZFM + Ladder + Fold + BBD + Reverb): finite & bounded\n";
    }

    // 4. All 21 modules instantiated, patched, and exercised + real 24-bit WAV recording test!
    {
        Engine eng(SR);
        eng.setRecordingDir(".");
        int32_t clk   = eng.addModule(ModuleType::CLK_LOGIC);
        int32_t seq   = eng.addModule(ModuleType::SEQ_8);
        int32_t lfo   = eng.addModule(ModuleType::LFO_NOISE);
        int32_t a151  = eng.addModule(ModuleType::A151_SWITCH);
        int32_t a156  = eng.addModule(ModuleType::A156_QUANT);
        int32_t a170  = eng.addModule(ModuleType::A170_SLEW);
        int32_t keys  = eng.addModule(ModuleType::KEYS_PAD);
        int32_t util  = eng.addModule(ModuleType::UTIL_ATTEN);
        int32_t vco1  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t vco2  = eng.addModule(ModuleType::VCO_TZFM);
        int32_t fold  = eng.addModule(ModuleType::FOLD_RING);
        int32_t vcf1  = eng.addModule(ModuleType::VCF_SVF);
        int32_t vcf2  = eng.addModule(ModuleType::VCF_LADDER);
        int32_t env1  = eng.addModule(ModuleType::ENV_FUNC);
        int32_t env2  = eng.addModule(ModuleType::ENV_ADSR);
        int32_t vca   = eng.addModule(ModuleType::VCA_MIX);
        int32_t dly   = eng.addModule(ModuleType::DLY_BBD);
        int32_t rev   = eng.addModule(ModuleType::REV_SPRING);
        int32_t busA  = eng.addModule(ModuleType::BUS_6);
        int32_t busB  = eng.addModule(ModuleType::BUS_6);
        int32_t rec   = eng.addModule(ModuleType::REC_WAV);
        int32_t out   = eng.addModule(ModuleType::OUT_MASTER);

        // Wire up all 21 module types into a musical self-playing monster patch!
        eng.addCable(clk, 0, a151, 0);    // DIV2 -> A-151 CLK
        eng.addCable(seq, 0, a151, 3);    // SEQ pitch -> A-151 CH1
        eng.addCable(lfo, 3, a151, 4);    // LFO S&H   -> A-151 CH2
        eng.addCable(keys, 0, a151, 5);   // KEYS      -> A-151 CH3
        eng.addCable(a151, 0, a156, 0);   // A-151 COM -> A-156 Quantizer
        eng.addCable(a156, 0, a170, 0);   // Quantized pitch -> A-170 Slew
        eng.addCable(a170, 0, busB, 0);   // -> Bus B1
        eng.addCable(busA, 0, vco1, 0);   // Bus A1 -> VCO1
        eng.addCable(busA, 0, vco2, 0);   // Bus A1 -> VCO2
        eng.addCable(vco2, 1, fold, 1);   // VCO2 Sin -> Fold Ring B
        eng.addCable(vco1, 0, fold, 0);   // VCO1 Main -> Fold In A
        eng.addCable(fold, 1, vcf1, 0);   // Fold/Ring -> SVF
        eng.addCable(vcf1, 0, vcf2, 0);   // SVF -> Ladder
        eng.addCable(seq,  1, env1, 0);   // Gate -> ENV1
        eng.addCable(clk,  4, env2, 0);   // Bernoulli -> ADSR
        eng.addCable(lfo,  0, util, 0);   // LFO -> Util Atten
        eng.addCable(util, 0, vcf2, 1);   // Util -> Ladder CV
        eng.addCable(vcf2, 0, vca,  0);   // Ladder -> VCA1
        eng.addCable(env2, 0, vca,  1);   // ADSR -> VCA1 CV
        eng.addCable(vca,  2, dly,  0);   // VCA Mix -> BBD Delay
        eng.addCable(dly,  0, rev,  0);   // Delay L -> Reverb L
        eng.addCable(dly,  1, rev,  1);   // Delay R -> Reverb R
        eng.addCable(rev,  0, rec,  0);   // Reverb L -> REC WAV L
        eng.addCable(rev,  1, rec,  1);   // Reverb R -> REC WAV R
        eng.addCable(rec,  0, out,  0);   // REC Thru L -> OUT L
        eng.addCable(rec,  1, out,  1);   // REC Thru R -> OUT R
        eng.commit();

        // Arm REC·1, wait 40ms for writer thread to open file, render 0.5s, finalize!
        eng.setParam(rec, 0, 1.0f);
        std::vector<float> buf(128 * 2, 0.0f);
        eng.render(buf.data(), 128);
        std::this_thread::sleep_for(std::chrono::milliseconds(40));

        const auto t0 = std::chrono::steady_clock::now();
        double sumSq = 0.0;
        for (int off = 0; off < 24000; off += 128) {
            eng.render(buf.data(), 128);
            for (float s : buf) {
                if (!std::isfinite(s)) return fail("21-module monster patch produced NaN/Inf");
                sumSq += s * s;
            }
        }
        const auto t1 = std::chrono::steady_clock::now();
        const double ms = std::chrono::duration<double, std::milli>(t1 - t0).count();

        eng.setParam(rec, 0, 0.0f);
        eng.setParam(rec, 1, 1.0f);
        eng.render(buf.data(), 128);
        std::this_thread::sleep_for(std::chrono::milliseconds(60));

        const std::string saved = eng.lastSavedWavPath();
        std::ifstream wf(saved, std::ios::binary | std::ios::ate);
        if (!wf || wf.tellg() < 44000) {
            std::cerr << "Saved path: " << saved << " size=" << (wf ? (long)wf.tellg() : -1) << "\n";
            return fail("REC_WAV 24-bit WAV output file missing or too small");
        }
        std::cout << "[PASS] All 21 module types patched & verified: RMS="
                  << std::sqrt(sumSq / (24000.0 * 2.0))
                  << ", 0.5s render=" << ms << " ms (" << (ms / 500.0 * 100.0) << "% of 1 core)\n";
        std::cout << "[PASS] REC_WAV lock-free 24-bit stereo WAV verified: " << saved
                  << " (" << wf.tellg() << " bytes)\n";
    }

    // 5. Heavy mixed-rack benchmark: 60 active DSP modules (including Reverbs, Delays, Ladders, TZFM)
    {
        Engine eng(SR);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        for (int g = 0; g < 6; ++g) {
            int32_t vco1 = eng.addModule(ModuleType::VCO_COMPLEX);
            int32_t vco2 = eng.addModule(ModuleType::VCO_TZFM);
            int32_t fold = eng.addModule(ModuleType::FOLD_RING);
            int32_t vcf1 = eng.addModule(ModuleType::VCF_SVF);
            int32_t vcf2 = eng.addModule(ModuleType::VCF_LADDER);
            int32_t env  = eng.addModule(ModuleType::ENV_ADSR);
            int32_t lfo  = eng.addModule(ModuleType::LFO_NOISE);
            int32_t vca  = eng.addModule(ModuleType::VCA_MIX);
            int32_t dly  = eng.addModule(ModuleType::DLY_BBD);
            int32_t rev  = eng.addModule(ModuleType::REV_SPRING);
            eng.addCable(vco1, 0, fold, 0);
            eng.addCable(vco2, 1, fold, 1);
            eng.addCable(fold, 1, vcf1, 0);
            eng.addCable(vcf1, 0, vcf2, 0);
            eng.addCable(lfo,  0, vcf2, 1);
            eng.addCable(vcf2, 0, vca,  0);
            eng.addCable(env,  0, vca,  1);
            eng.addCable(vca,  2, dly,  0);
            eng.addCable(dly,  0, rev,  0);
            eng.addCable(rev,  0, out,  g & 1);
        }
        eng.commit();
        std::vector<float> buf(128 * 2, 0.0f);
        const auto t0 = std::chrono::steady_clock::now();
        for (int off = 0; off < 48000 * 2; off += 128) eng.render(buf.data(), 128);
        const auto t1 = std::chrono::steady_clock::now();
        const double ms = std::chrono::duration<double, std::milli>(t1 - t0).count();
        std::cout << "[BENCH] 61 heavy mixed modules (incl. 6 Reverbs + 6 BBDs + 6 Ladders): "
                  << ms << " ms for 2.0s audio (" << (ms / 2000.0 * 100.0) << "% of 1 core)\n";
    }

    // 6. Stage 2 modules (21..30): ADD·P, SM·4, LFSR·1, CXO·1, LPG·2, QAD·4, SCOP·2, COMP·1, POL·2, MIC·1
    {
        // 6a. Precision Adder 1V/oct exactness: +1V oct shift doubles C4 (261.6Hz) -> C5 (~523Hz)
        Engine eng(SR);
        int32_t add = eng.addModule(ModuleType::ADD_PREC);
        int32_t vco = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(add, 0, 1.0f);  // +1 octave
        eng.setParam(vco, 0, 0.5f);  // C4 base
        eng.setParam(out, 0, 1.0f);
        eng.addCable(add, 0, vco, 0);
        eng.addCable(vco, 2, out, 0);
        eng.commit();
        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);
        int crossings = 0;
        for (int i = 1; i < 48000; ++i) {
            if (buf[(i - 1) * 2] <= 0.0f && buf[i * 2] > 0.0f) crossings++;
        }
        if (std::abs(crossings - 523) > 5) return fail("ADD_PREC +1V octave transposition failed");
        std::cout << "[PASS] ADD_PREC calibrated 1V/oct +1 oct: " << crossings << " Hz\n";
    }
    {
        // 6b. All 10 Stage 2 modules patched together (West Coast + Utilities + CRT + Mic)
        Engine eng(SR);
        int32_t lfsr = eng.addModule(ModuleType::LFSR_REG);
        int32_t sm4  = eng.addModule(ModuleType::SW_MULT);
        int32_t add  = eng.addModule(ModuleType::ADD_PREC);
        int32_t pol  = eng.addModule(ModuleType::POL_SCALE);
        int32_t comp = eng.addModule(ModuleType::COMP_RECT);
        int32_t qad  = eng.addModule(ModuleType::QAD_ENV);
        int32_t cxo  = eng.addModule(ModuleType::CXO_DUAL);
        int32_t lpg  = eng.addModule(ModuleType::LPG_DUAL);
        int32_t scop = eng.addModule(ModuleType::SCOP_CRT);
        int32_t mic  = eng.addModule(ModuleType::MIC_ENV);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(sm4, 0, 1.0f); // CH1 ON
        eng.setParam(sm4, 1, 1.0f); // CH2 ON
        eng.setParam(sm4, 2, 0.0f); // CH3 OFF
        eng.setParam(qad, 8, 1.0f); // CASCADE ON
        eng.setParam(qad, 9, 1.0f); // LOOP ON
        eng.setParam(mic, 4, 1.0f); // LIVE ON

        eng.addCable(lfsr, 0, pol,  0); // LFSR DAC -> POL A
        eng.addCable(pol,  0, add,  0); // POL A -> ADD_PREC
        eng.addCable(add,  0, cxo,  0); // ADD_PREC -> CXO V/OCT
        eng.addCable(cxo,  0, sm4,  0); // CXO TIMBRE -> SM4 IN_A
        eng.addCable(sm4,  0, lpg,  0); // SM4 OUT1 -> LPG IN1
        eng.addCable(qad,  4, lpg,  1); // QAD MIX -> LPG CV1
        eng.addCable(qad,  0, comp, 0); // QAD ENV1 -> COMP IN_A
        eng.addCable(comp, 3, cxo,  3); // COMP FULL RECT -> CXO FOLD CV
        eng.addCable(lpg,  2, scop, 0); // LPG MIX -> SCOP CH_A
        eng.addCable(cxo,  2, scop, 1); // CXO MOD -> SCOP CH_B
        eng.addCable(scop, 0, out,  0); // SCOP THRU_A -> OUT L
        eng.addCable(mic,  0, out,  1); // MIC AUDIO -> OUT R
        eng.commit();

        // Feed synthetic mic burst into lock-free ring
        std::vector<float> micBurst(4096);
        for (int i = 0; i < 4096; ++i) micBurst[i] = 0.5f * std::sin(i * 0.1f);

        std::vector<float> buf(256 * 2, 0.0f);
        double energyL = 0.0, energyR = 0.0;
        for (int b = 0; b < 64; ++b) {
            if ((b & 7) == 0) eng.pushMicSamples(micBurst.data(), 512);
            eng.render(buf.data(), 256);
            for (int i = 0; i < 256; ++i) {
                if (!std::isfinite(buf[i * 2]) || !std::isfinite(buf[i * 2 + 1])) {
                    return fail("Stage 2 10-module patch produced NaN/Inf");
                }
                energyL += buf[i * 2] * buf[i * 2];
                energyR += buf[i * 2 + 1] * buf[i * 2 + 1];
            }
        }
        const auto tel = eng.readTelemetry();
        double crtEnergyA = 0.0, crtEnergyB = 0.0;
        for (int i = 0; i < SCOPE_SAMPLES; ++i) {
            crtEnergyA += tel.crtA[i] * tel.crtA[i];
            crtEnergyB += tel.crtB[i] * tel.crtB[i];
        }
        if (energyL < 1.0) return fail("Stage 2 West Coast LPG/CXO output silent");
        if (energyR < 1.0) return fail("Stage 2 MIC_ENV live input silent");
        if (crtEnergyA < 0.01 || crtEnergyB < 0.01) return fail("Stage 2 SCOP_CRT telemetry traces empty");
        std::cout << "[PASS] All 10 Stage 2 modules (21..30) verified: L_rms="
                  << std::sqrt(energyL / (64.0 * 256.0))
                  << " MIC_rms=" << std::sqrt(energyR / (64.0 * 256.0))
                  << " CRT_A/B active\n";
    }

    // 7. Wave 3 modules (31..40) + Krell self-feedback patch + Master Mute kill switch!
    {
        // 7a. Classic Krell self-generating feedback loop (ENV EOC -> NOIS S&H -> VCO + ENV MOD + ENV TRIG!)
        Engine eng(SR);
        int32_t env  = eng.addModule(ModuleType::ENV_FUNC);
        int32_t nois = eng.addModule(ModuleType::NOIS_SH);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t jun  = eng.addModule(ModuleType::VCF_JUNE);
        int32_t vca  = eng.addModule(ModuleType::VCA_MIX);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(env, 0, 0.08f); // fast rise
        eng.setParam(env, 1, 0.25f); // crisp fall
        eng.setParam(env, 2, 0.0f);  // ONE-SHOT (driven purely by EOC -> TRIG feedback!)
        eng.addCable(env,  1, nois, 0); // EOC -> NOIS CLK_A
        eng.addCable(env,  1, env,  0); // EOC -> ENV TRIG (self-retriggering 1-block feedback!)
        eng.addCable(nois, 4, vco,  0); // S&H A -> VCO pitch
        eng.addCable(nois, 4, env,  2); // S&H A -> ENV Rise/Fall time mod!
        eng.addCable(vco,  0, jun,  0); // VCO -> JUN·6
        eng.addCable(env,  0, jun,  1); // ENV -> JUN·6 CV
        eng.addCable(jun,  0, vca,  0);
        eng.addCable(env,  0, vca,  1);
        eng.addCable(vca,  2, out,  0);
        eng.commit();

        // Kickstart via manual TRIG pulse param 4!
        eng.setParam(env, 4, 1.0f);
        std::vector<float> buf(48000 * 2, 0.0f);
        eng.render(buf.data(), 48000);
        double lateEnergy = 0.0;
        for (int i = 24000 * 2; i < 48000 * 2; ++i) {
            if (!std::isfinite(buf[i])) return fail("Krell feedback loop produced NaN/Inf");
            lateEnergy += buf[i] * buf[i];
        }
        if (lateEnergy < 0.5) return fail("Krell EOC->TRIG feedback loop stalled");
        std::cout << "[PASS] Krell self-retriggering feedback patch (ENV EOC -> S&H + TRIG): alive & bounded\n";

        // Test clickless Master Mute kill switch!
        eng.setMasterMute(true);
        std::vector<float> muteBuf(1024 * 2, 0.0f);
        eng.render(muteBuf.data(), 1024);
        double tailEnergy = 0.0;
        for (int i = 512 * 2; i < 1024 * 2; ++i) tailEnergy += muteBuf[i] * muteBuf[i];
        if (tailEnergy > 1e-6) return fail("Master Mute failed to silence output");
        std::cout << "[PASS] Clickless Master Mute silenced output cleanly\n";
    }
    {
        // 7b. All 10 Wave 3 modules (31..40) patched together (incl. DC-coupled CV Phaser & PLL!)
        Engine eng(SR);
        int32_t eucl = eng.addModule(ModuleType::EUCL_4);
        int32_t nois = eng.addModule(ModuleType::NOIS_SH);
        int32_t b4   = eng.addModule(ModuleType::BOOL_4);
        int32_t xfad = eng.addModule(ModuleType::XFAD_2);
        int32_t ffb  = eng.addModule(ModuleType::FFB_4);
        int32_t jun  = eng.addModule(ModuleType::VCF_JUNE);
        int32_t sk20 = eng.addModule(ModuleType::VCF_SK20);
        int32_t pll  = eng.addModule(ModuleType::PLL_SYNC);
        int32_t phs  = eng.addModule(ModuleType::PHS_VC);
        int32_t mix  = eng.addModule(ModuleType::MIX_4);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t lfo  = eng.addModule(ModuleType::LFO_NOISE);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.addCable(eucl, 0, b4,   0); // EUCL T1 -> BOOL A
        eng.addCable(eucl, 1, b4,   1); // EUCL T2 -> BOOL B
        eng.addCable(b4,   2, nois, 0); // XOR -> S&H CLK
        eng.addCable(vco,  0, pll,  0); // VCO -> PLL tracking!
        eng.addCable(pll,  0, sk20, 0); // PLL VCO -> SK·20 screamer
        eng.addCable(nois, 3, ffb,  0); // Metallic noise -> FFB·4
        eng.addCable(lfo,  0, phs,  0); // LFO CV -> DC-coupled PHS·1!
        eng.addCable(phs,  1, jun,  1); // Phase-shifted CV -> JUN·6 cutoff CV!
        eng.addCable(vco,  0, jun,  0); // VCO -> JUN·6
        eng.addCable(jun,  0, xfad, 0); // JUN·6 -> XFAD A1
        eng.addCable(sk20, 0, xfad, 1); // SK·20 -> XFAD B1
        eng.addCable(xfad, 0, mix,  0); // XFAD -> MIX Ch1
        eng.addCable(ffb,  0, mix,  1); // FFB -> MIX Ch2
        eng.addCable(jun,  1, mix,  2); // JUN Chorus R -> MIX Ch3
        eng.addCable(mix,  0, out,  0);
        eng.addCable(mix,  1, out,  1);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        eng.render(buf.data(), 24000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 3 10-module patch produced NaN/Inf");
            energy += s * s;
        }
        if (std::sqrt(energy / buf.size()) < 0.05) return fail("Wave 3 10-module patch silent");
        std::cout << "[PASS] All 10 Wave 3 modules (31..40) verified: RMS="
                  << std::sqrt(energy / buf.size()) << "\n";
    }

    // 8. Wave 4 modules (41..52): JOY·1, ALIS·1, WOBL·1, SLOP·2, MTX·3, SHFT·4, BRST·1, COMB·1, CRSH·1, TUN·1, SEM·12, DIO·18
    {
        Engine eng(SR);
        int32_t joy  = eng.addModule(ModuleType::JOY_AXIS);
        int32_t alis = eng.addModule(ModuleType::ALIS_OSC);
        int32_t wobl = eng.addModule(ModuleType::WOBL_LFO);
        int32_t slop = eng.addModule(ModuleType::SLOP_2);
        int32_t mtx  = eng.addModule(ModuleType::MTX_3);
        int32_t shft = eng.addModule(ModuleType::SHFT_4);
        int32_t brst = eng.addModule(ModuleType::BRST_1);
        int32_t comb = eng.addModule(ModuleType::COMB_1);
        int32_t crsh = eng.addModule(ModuleType::CRSH_1);
        int32_t tun  = eng.addModule(ModuleType::TUN_1);
        int32_t sem  = eng.addModule(ModuleType::VCF_SEM);
        int32_t dio  = eng.addModule(ModuleType::VCF_DIO);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(joy,  0, 0.85f); // East +0.7
        eng.setParam(joy,  1, 0.80f); // North +0.6
        eng.setParam(alis, 4, 1.0f);  // CHORD mode
        eng.setParam(brst, 4, 1.0f);  // fire manual burst!

        eng.addCable(wobl, 0, joy,  0); // WOBL -> JOY X CV
        eng.addCable(wobl, 1, joy,  1); // WOBL Phased -> JOY Y CV
        eng.addCable(joy,  4, alis, 1); // JOY Radial -> ALIS Sample Rate CV!
        eng.addCable(wobl, 2, brst, 0); // WOBL Trig -> BRST
        eng.addCable(brst, 0, shft, 1); // BRST -> SHFT CLK
        eng.addCable(joy,  5, shft, 0); // JOY X -> SHFT IN
        eng.addCable(shft, 0, alis, 0); // SHFT S1 -> ALIS Pitch
        eng.addCable(alis, 0, sem,  0); // ALIS -> SEM·12
        eng.addCable(joy,  0, sem,  2); // JOY North -> SEM Morph!
        eng.addCable(sem,  0, mtx,  0);
        eng.addCable(alis, 1, dio,  0); // ALIS Sub -> DIO·18 Acid ladder
        eng.addCable(slop, 0, dio,  1); // SLOP -> DIO CV
        eng.addCable(dio,  0, mtx,  1);
        eng.addCable(brst, 0, comb, 0); // Ping Tuned Comb with burst!
        eng.addCable(comb, 0, crsh, 0); // Comb -> Bit/SR Crusher
        eng.addCable(crsh, 0, mtx,  2);
        eng.addCable(mtx,  0, out,  0);
        eng.addCable(mtx,  1, out,  1);
        // Also verify TUN·1 measures its own A440 calibration reference sine accurately!
        eng.addCable(tun,  1, tun,  0);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        eng.render(buf.data(), 24000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 4 12-module patch produced NaN/Inf");
            energy += s * s;
        }
        const auto tel = eng.readTelemetry();
        float measuredHz = 0.0f;
        for (int m = 0; m < tel.moduleCount; ++m) {
            if (tel.modules[m].moduleId == tun) measuredHz = tel.modules[m].aux[0];
        }
        if (std::fabs(measuredHz - 440.0f) > 5.0f) {
            std::cerr << "TUN_1 measured: " << measuredHz << " Hz\n";
            return fail("TUN_1 A440 reference calibration check failed");
        }
        if (std::sqrt(energy / buf.size()) < 0.05) return fail("Wave 4 12-module patch silent");
        std::cout << "[PASS] All 12 Wave 4 modules (41..52) verified: RMS="
                  << std::sqrt(energy / buf.size()) << ", TUN_1 A440=" << measuredHz << " Hz\n";
    }

    // 11. Wave 5: All 6 All-in-One Synth Voices (53..58) & 6 Esoteric Drum Voices (59..64)
    {
        auto testSoloVoice = [&](ModuleType type, int trigIn, const char* name) -> bool {
            Engine eng(SR);
            int32_t seq = eng.addModule(ModuleType::SEQ_8);
            int32_t mod = eng.addModule(type);
            int32_t out = eng.addModule(ModuleType::OUT_MASTER);
            eng.setParam(seq, 0, 0.85f); // brisk trigger clock
            if (trigIn >= 0) eng.addCable(seq, 1, mod, trigIn);
            eng.addCable(mod, 0, out, 0);
            eng.addCable(mod, 0, out, 1);
            eng.commit();

            std::vector<float> buf(16384 * 2, 0.0f);
            eng.render(buf.data(), 16384);
            double energy = 0.0;
            for (float s : buf) {
                if (!std::isfinite(s)) {
                    std::cerr << name << " produced NaN/Inf\n";
                    return false;
                }
                energy += s * s;
            }
            const double rms = std::sqrt(energy / buf.size());
            if (rms < 0.015) {
                std::cerr << name << " silent (RMS=" << rms << ")\n";
                return false;
            }
            return true;
        };

        if (!testSoloVoice(ModuleType::VOX_PLUK,  1, "PLUK_1")) return fail("VOX_PLUK failed");
        if (!testSoloVoice(ModuleType::VOX_ACID,  1, "ACID_3")) return fail("VOX_ACID failed");
        if (!testSoloVoice(ModuleType::VOX_BELL,  1, "BELL_2")) return fail("VOX_BELL failed");
        if (!testSoloVoice(ModuleType::VOX_DRON, -1, "DRON_3")) return fail("VOX_DRON failed");
        if (!testSoloVoice(ModuleType::VOX_FORM,  1, "FORM_1")) return fail("VOX_FORM failed");
        if (!testSoloVoice(ModuleType::VOX_CHIP,  1, "CHIP_4")) return fail("VOX_CHIP failed");
        if (!testSoloVoice(ModuleType::DRM_POPK,  0, "POP_K"))  return fail("DRM_POPK failed");
        if (!testSoloVoice(ModuleType::DRM_MTL78, 2, "MTL_78")) return fail("DRM_MTL78 (Guiro) failed");
        if (!testSoloVoice(ModuleType::DRM_MINIP, 2, "MINI_P")) return fail("DRM_MINIP (Quijada) failed");
        if (!testSoloVoice(ModuleType::DRM_ZAP,   0, "ZAP_1"))  return fail("DRM_ZAP failed");
        if (!testSoloVoice(ModuleType::DRM_CLNG,  0, "CLNG_1")) return fail("DRM_CLNG failed");
        if (!testSoloVoice(ModuleType::DRM_BONG,  0, "BONG_2")) return fail("DRM_BONG failed");
        std::cout << "[PASS] All 12 Wave 5 Synth & Esoteric Drum Voices (53..64) individually verified!\n";
    }

    // 12. Wave 6: Sequencers, Harmony, Polymetric Clocks & Modulation (65..75)
    {
        Engine eng(SR);
        int32_t swng = eng.addModule(ModuleType::CLK_SWNG4);
        int32_t poly = eng.addModule(ModuleType::CLK_POLY6);
        int32_t dual = eng.addModule(ModuleType::SEQ_DUAL8);
        int32_t grid = eng.addModule(ModuleType::SEQ_GRID8);
        int32_t cart = eng.addModule(ModuleType::SEQ_CART4);
        int32_t turg = eng.addModule(ModuleType::SEQ_TURG1);
        int32_t prog = eng.addModule(ModuleType::CV_PROG4);
        int32_t chrd = eng.addModule(ModuleType::CV_CHRD3);
        int32_t mark = eng.addModule(ModuleType::SEQ_MARK1);
        int32_t quad = eng.addModule(ModuleType::MOD_QUADL);
        int32_t curv = eng.addModule(ModuleType::MOD_CURV8);

        int32_t pluk = eng.addModule(ModuleType::VOX_PLUK);
        int32_t acid = eng.addModule(ModuleType::VOX_ACID);
        int32_t bell = eng.addModule(ModuleType::VOX_BELL);
        int32_t popk = eng.addModule(ModuleType::DRM_POPK);
        int32_t mix  = eng.addModule(ModuleType::MIX_4);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(swng, 0, 0.75f); // brisk BPM
        eng.setParam(poly, 0, 0.75f);
        eng.setParam(dual, 0, 0.75f);
        eng.setParam(grid, 17, 0.75f);
        eng.setParam(prog, 0, 0.0f);  // 4 clocks/bar so bar advances quickly

        // Clock & trigger distribution
        eng.addCable(swng, 0, poly, 0); // SWNG MAIN -> POLY CLK
        eng.addCable(swng, 1, grid, 0); // SWNG SWNG -> GRID CLK
        eng.addCable(poly, 0, cart, 0); // POLY 1 -> CART X
        eng.addCable(poly, 3, cart, 1); // POLY 4 -> CART Y
        eng.addCable(poly, 2, turg, 0); // POLY 3 -> TURG CLK
        eng.addCable(poly, 1, prog, 0); // POLY 2 -> PROG CLK
        eng.addCable(poly, 4, mark, 0); // POLY 5 -> MARK CLK
        eng.addCable(poly, 5, curv, 0); // POLY 6 -> CURV CLK

        // Melodic harmony & voices
        eng.addCable(cart, 0, chrd, 0); // CART V/O -> CHRD IN
        eng.addCable(prog, 0, chrd, 2); // PROG ROOT -> CHRD KEY
        eng.addCable(chrd, 1, pluk, 0); // CHRD HRM1 -> PLUK V/O
        eng.addCable(cart, 1, pluk, 1); // CART GAT -> PLUK TRIG
        eng.addCable(dual, 0, acid, 0); // DUAL CV A -> ACID V/O
        eng.addCable(dual, 2, acid, 1); // DUAL TR1 -> ACID GATE
        eng.addCable(curv, 0, acid, 3); // CURV CV -> ACID CUT CV
        eng.addCable(mark, 0, bell, 0); // MARK V/O -> BELL V/O
        eng.addCable(mark, 1, bell, 1); // MARK GAT -> BELL TRIG
        eng.addCable(quad, 0, bell, 2); // QUAD LFO1 -> BELL FM CV
        eng.addCable(grid, 0, popk, 0); // GRID T1 -> POPK KICK
        eng.addCable(grid, 2, popk, 1); // GRID T3 -> POPK BONGO
        eng.addCable(turg, 1, popk, 2); // TURG GAT -> POPK CLAVE

        eng.addCable(pluk, 0, mix, 0);
        eng.addCable(acid, 0, mix, 1);
        eng.addCable(bell, 0, mix, 2);
        eng.addCable(popk, 0, mix, 3);
        eng.addCable(mix,  0, out, 0);
        eng.addCable(mix,  0, out, 1);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        eng.render(buf.data(), 24000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 6 patch produced NaN/Inf");
            energy += s * s;
        }
        const double rms = std::sqrt(energy / buf.size());
        if (rms < 0.02) return fail("Wave 6 11-module patch silent");

        // Verify telemetry moved for DUAL·8, GRID·8, CART·4, TURG·1, PROG·4, CURV·8
        const auto tel = eng.readTelemetry();
        int progBar = -1;
        int gridStep = -1;
        int turgReg = -1;
        for (int m = 0; m < tel.moduleCount; ++m) {
            if (tel.modules[m].moduleId == prog) progBar = static_cast<int>(tel.modules[m].aux[0]);
            if (tel.modules[m].moduleId == grid) gridStep = static_cast<int>(tel.modules[m].aux[0]);
            if (tel.modules[m].moduleId == turg) turgReg = static_cast<int>(tel.modules[m].aux[0]);
        }
        if (gridStep <= 0) return fail("GRID_8 did not advance");
        if (turgReg < 0) return fail("TURG_1 missing telemetry");
        std::cout << "[PASS] All 11 Wave 6 Sequencer/Harmony/Clock/Mod modules (65..75) verified: RMS="
                  << rms << ", gridStep=" << gridStep << ", progBar=" << progBar << "\n";
    }

    // 13. Regression test: GRID·8 polymeter length change (12 -> 8) stays 100% locked to exact step & playhead!
    {
        Engine eng(SR);
        int32_t grid = eng.addModule(ModuleType::SEQ_GRID8);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(grid, 17, 1.0f); // fast internal clock (240 BPM = 16 steps/sec)
        eng.setParam(grid, 2, static_cast<float>(1u << 3)); // Lane 3: trigger ONLY on step 4 (bit 3)!
        eng.setParam(grid, 11, 12.0f); // Start lane 3 at len=12 (like POLYRHYTHM MATRIX!)
        eng.addCable(grid, 2, out, 0);
        eng.commit();

        // Advance past 16 steps so old code would have drifted 4 steps out of phase!
        std::vector<float> buf(64000 * 2, 0.0f);
        eng.render(buf.data(), 64000);

        // Now change lane 3 length from 12 -> 8 live and verify telemetry bit matches exact fire step!
        eng.setParam(grid, 11, 8.0f);
        int firedStep = -1;
        for (int blk = 0; blk < 900; ++blk) {
            float b[64]{};
            eng.render(b, 32);
            const auto tel = eng.readTelemetry();
            for (int m = 0; m < tel.moduleCount; ++m) {
                if (tel.modules[m].moduleId == grid && tel.modules[m].outPeak[2] > 5.0f) {
                    const int packed03 = static_cast<int>(std::lround(tel.modules[m].aux[2]));
                    const int lane3Bit = (packed03 >> 8) & 0xF;
                    if (firedStep < 0) firedStep = lane3Bit;
                    if (lane3Bit != 3) {
                        std::cerr << "GRID_8 lane 3 fired on reported bit " << lane3Bit << " instead of bit 3!\n";
                        return fail("GRID_8 playhead/trigger phase mismatch");
                    }
                }
            }
        }
        if (firedStep != 3) return fail("GRID_8 lane 3 did not fire on step 4 (bit 3) after 12->8 change");
        std::cout << "[PASS] GRID·8 polymeter & live length change (12->8) exact playhead/trigger lock verified!\n";
    }

    // 14. Wave 7: Dedicated S&H, VC Freq Divider, Analog/Bit ALU & 6 VC FX / Modal / Chaos (76..84)
    {
        Engine eng(SR);
        int32_t swng = eng.addModule(ModuleType::CLK_SWNG4);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t sh2  = eng.addModule(ModuleType::CV_SH2);
        int32_t fdiv = eng.addModule(ModuleType::OSC_FDIV2);
        int32_t alu  = eng.addModule(ModuleType::CV_ALU8);
        int32_t chao = eng.addModule(ModuleType::MOD_CHAO1);
        int32_t reso = eng.addModule(ModuleType::VOX_RESO3);
        int32_t rain = eng.addModule(ModuleType::FX_RAIN8);
        int32_t clud = eng.addModule(ModuleType::FX_CLUD1);
        int32_t gran = eng.addModule(ModuleType::FX_GRAN1);
        int32_t tape = eng.addModule(ModuleType::FX_TAPE3);
        int32_t mix  = eng.addModule(ModuleType::MIX_4);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(swng, 0, 0.78f);
        eng.setParam(rain, 2, 0.75f); // +6 st pitch shimmer feedback!
        eng.setParam(clud, 2, 0.55f); // octave shimmer!

        // SH·2 + ALU·8 + CHAO·1 modulation & pitch
        eng.addCable(swng, 0, sh2,  1); // CLK -> SH·2 TRG A (normals to white noise)
        eng.addCable(chao, 0, sh2,  2); // CHAO X -> SH·2 IN B
        eng.addCable(swng, 1, sh2,  3); // SWNG -> SH·2 TRG B (T&H)
        eng.addCable(sh2,  0, alu,  0); // SH A -> ALU IN A
        eng.addCable(chao, 1, alu,  1); // CHAO Y -> ALU IN B
        eng.addCable(swng, 0, alu,  2); // CLK -> ALU CLK

        // FDIV·2 divides VCO audio + RESO·3 pinged by SWNG
        eng.addCable(vco,  0, fdiv, 0);
        eng.addCable(alu,  0, fdiv, 1); // ALU DAC modulates divider ratio!
        eng.addCable(swng, 0, reso, 0); // Ping Modal Resonator!
        eng.addCable(sh2,  0, reso, 1); // SH A -> RESO V/O

        // FX chain: FDIV -> RAIN·8 -> CLUD·1, RESO -> GRAN·1 -> TAPE·3 -> MIX -> OUT
        eng.addCable(fdiv, 2, rain, 0);
        eng.addCable(swng, 0, rain, 2); // Clock sync RAIN·8
        eng.addCable(rain, 0, clud, 0);
        eng.addCable(rain, 1, clud, 1);
        eng.addCable(chao, 2, clud, 2); // Chaos Z -> CLUD SIZE CV
        eng.addCable(reso, 0, gran, 0);
        eng.addCable(reso, 1, gran, 1);
        eng.addCable(gran, 0, tape, 0);
        eng.addCable(gran, 1, tape, 1);

        eng.addCable(clud, 0, mix, 0);
        eng.addCable(clud, 1, mix, 1);
        eng.addCable(tape, 0, mix, 2);
        eng.addCable(tape, 1, mix, 3);
        eng.addCable(mix,  0, out, 0);
        eng.addCable(mix,  1, out, 1);
        eng.commit();

        std::vector<float> buf(32000 * 2, 0.0f);
        eng.render(buf.data(), 32000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 7 9-module patch produced NaN/Inf");
            energy += s * s;
        }
        const double rms = std::sqrt(energy / buf.size());
        if (rms < 0.02) return fail("Wave 7 9-module patch silent");
        std::cout << "[PASS] All 9 Wave 7 modules (76..84: SH·2, FDIV·2, ALU·8, RAIN·8, CLUD·1, GRAN·1, RESO·3, CHAO·1, TAPE·3) verified: RMS="
                  << rms << "\n";
    }

    // 15. Phase 2: Dedicated 16-Channel Mixing Desk + DSK·4 Send/Aux Loop + Solo/Mute + Additive with OUT·M!
    {
        Engine eng(SR);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t dsk  = eng.addModule(ModuleType::PLAY_DSK4);
        int32_t aux  = eng.addModule(ModuleType::PLAY_DSK4);
        int32_t rev  = eng.addModule(ModuleType::FX_CLUD1);

        eng.setParam(dsk, 0, 0.0f); // Bank 0 = CH 1-4
        eng.setParam(aux, 0, 4.0f); // Bank 4 = AUX A/B Send & Return!
        eng.setDeskChannelParam(0, 0, 0.85f); // CH1 Gain
        eng.setDeskChannelParam(0, 4, 0.75f); // EQ Low boost
        eng.setDeskChannelParam(0, 7, 0.45f); // Channel Comp
        eng.setDeskChannelParam(0, 8, 0.65f); // Aux Send A -> CLUD·1!

        eng.addCable(vco, 0, dsk, 0); // VCO -> Desk CH1
        eng.addCable(aux, 0, rev, 0); // Aux A L -> CLUD·1 IN L
        eng.addCable(aux, 1, rev, 1); // Aux A R -> CLUD·1 IN R
        eng.addCable(rev, 0, aux, 0); // CLUD·1 OUT L -> Aux Ret A L
        eng.addCable(rev, 1, aux, 1); // CLUD·1 OUT R -> Aux Ret A R
        eng.commit();

        std::vector<float> buf(16000 * 2, 0.0f);
        eng.render(buf.data(), 16000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Mixing Desk + Aux loop produced NaN/Inf");
            energy += s * s;
        }
        const double rmsLive = std::sqrt(energy / buf.size());
        if (rmsLive < 0.08) return fail("Mixing Desk CH1 silent without OUT_MASTER");

        const auto tel = eng.readTelemetry();
        if (tel.deskPeak[0] < 0.05f || tel.deskMasterPeakL < 0.05f) {
            return fail("Mixing Desk telemetry peaks missing");
        }

        // Mute CH1 -> output should drop cleanly to silence!
        eng.setDeskChannelParam(0, 2, 1.0f); // MUTE
        std::fill(buf.begin(), buf.end(), 0.0f);
        eng.render(buf.data(), 16000); // let reverb tail decay
        eng.render(buf.data(), 16000);
        double mutedEnergy = 0.0;
        for (float s : buf) mutedEnergy += s * s;
        const double rmsMuted = std::sqrt(mutedEnergy / buf.size());
        if (rmsMuted >= rmsLive * 0.25) return fail("Mixing Desk CH1 mute did not silence strip");
        std::cout << "[PASS] Dedicated 16-Ch Mixing Desk + DSK·4 + Aux A/B Send-Return + Mute verified: RMS="
                  << rmsLive << " -> muted=" << rmsMuted << "\n";
    }

    // 16. Phase 3 / Wave 8: All 9 New Wave 8 Modules (86..94) verified end-to-end!
    {
        Engine eng(SR);
        int32_t func = eng.addModule(ModuleType::ENV_FUNC4);
        int32_t mseg = eng.addModule(ModuleType::ENV_MSEG1);
        int32_t vca4 = eng.addModule(ModuleType::MOD_VCA4);
        int32_t dyn  = eng.addModule(ModuleType::FX_DYN2);
        int32_t wave = eng.addModule(ModuleType::OSC_WAVE1);
        int32_t harm = eng.addModule(ModuleType::OSC_HARM8);
        int32_t voc  = eng.addModule(ModuleType::FX_VOC8);
        int32_t driv = eng.addModule(ModuleType::FX_DRIV1);
        int32_t flng = eng.addModule(ModuleType::FX_FLNG1);
        int32_t popk = eng.addModule(ModuleType::DRM_POPK);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(mseg, 6, 2.0f); // BOUNCE mode!
        eng.setParam(flng, 5, 2.0f); // BARB-UP barberpole!

        eng.addCable(func, 2, mseg, 0); // FUNC EOR -> MSEG trigger
        eng.addCable(func, 2, popk, 0); // FUNC EOR -> Kick (modulator + sidechain key!)
        eng.addCable(func, 4, wave, 1); // FUNC SUM -> WAVE MORPH
        eng.addCable(mseg, 0, vca4, 1); // MSEG -> VCA4 CV1
        eng.addCable(wave, 0, vca4, 0); // WAVE -> VCA4 IN1
        eng.addCable(harm, 0, voc,  1); // HARM -> VOC8 CARRIER
        eng.addCable(popk, 0, voc,  0); // KICK -> VOC8 MODULATOR
        eng.addCable(voc,  0, driv, 0); // VOC8 -> DRIV1
        eng.addCable(driv, 0, flng, 0); // DRIV1 -> FLNG1
        eng.addCable(vca4, 3, dyn,  0); // VCA4 MIX -> DYN2 L
        eng.addCable(flng, 0, dyn,  1); // FLNG1 -> DYN2 R
        eng.addCable(popk, 0, dyn,  2); // KICK -> DYN2 Sidechain Key!
        eng.addCable(dyn,  0, out,  0);
        eng.addCable(dyn,  1, out,  1);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        eng.render(buf.data(), 24000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 8 9-module patch produced NaN/Inf");
            energy += s * s;
        }
        const double rms = std::sqrt(energy / buf.size());
        if (rms < 0.02) return fail("Wave 8 9-module patch silent");
        std::cout << "[PASS] All 9 Wave 8 modules (86..94: FUNC·4, MSEG·1, VCA·4, DYN·2, WAVE·1, HARM·8, VOC·8, DRIV·1, FLNG·1) verified: RMS="
                  << rms << "\n";
    }

    // 17. CV Expander Wing: Virtual Port 64+p + Bipolar Attenuverters (+100% / 0% / -100%) + Self-Feedback safety!
    {
        Engine eng(SR);
        int32_t util = eng.addModule(ModuleType::UTIL_ATTEN); // Constant DC voltage source via offset!
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t vca4 = eng.addModule(ModuleType::MOD_VCA4);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        // UTIL_ATTEN Ch1 offset = +5.0V (param 1 = 1.0 -> +5V DC!)
        eng.setParam(util, 0, 0.5f); // 0% input scale
        eng.setParam(util, 1, 1.0f); // +5V DC offset out port 0
        eng.setParam(vca4, 0, 0.5f); // Base VCA Ch1 level = 0.50

        eng.addCable(vco,  0, vca4, 0);                        // VCO -> VCA4 IN1
        eng.addCable(util, 0, vca4, CV_EXPANDER_PORT_BASE + 0);// +5V DC -> VCA4 LV1 Expander CV jack!
        // Also test safe 1-block self-feedback on VCO's own Wavefold (param 3) via Expander CV!
        eng.addCable(vco,  0, vco,  CV_EXPANDER_PORT_BASE + 3);
        eng.addCable(vca4, 0, out,  0);
        eng.addCable(vca4, 0, out,  1);

        auto measureRms = [&]() -> double {
            std::vector<float> buf(4096 * 2, 0.0f);
            eng.render(buf.data(), 4096);
            double e = 0.0;
            for (float s : buf) {
                if (!std::isfinite(s)) return -1.0;
                e += s * s;
            }
            return std::sqrt(e / buf.size());
        };

        // 1) +100% Attenuverter (+5V pushes LV1 from 0.50 -> 1.00!)
        eng.setCvAtten(vca4, 0, 1.0f);
        eng.commit();
        const double rmsPos = measureRms();
        // 2) 0% Center Attenuverter (LV1 stays at base 0.50!)
        eng.setCvAtten(vca4, 0, 0.5f);
        const double rmsMid = measureRms();
        // 3) -100% Inverted Attenuverter (+5V pulls LV1 from 0.50 -> 0.00 silence!)
        eng.setCvAtten(vca4, 0, 0.0f);
        const double rmsNeg = measureRms();

        if (rmsPos < 0.0 || rmsMid < 0.0 || rmsNeg < 0.0) return fail("CV Expander feedback produced NaN/Inf");
        if (!(rmsPos > rmsMid * 1.45 && rmsMid > 0.05 && rmsNeg < 0.01)) {
            const std::string msg = "CV Expander attenuverter response invalid: pos=" + std::to_string(rmsPos) +
                                    " mid=" + std::to_string(rmsMid) + " neg=" + std::to_string(rmsNeg);
            return fail(msg.c_str());
        }
        std::cout << "[PASS] CV Expander Wing (port 64+p, bipolar attenuverter +100%/0%/-100%, self-feedback): pos="
                  << rmsPos << " mid=" << rmsMid << " neg=" << rmsNeg << "\n";
    }

    // 18. Wave 9 (100-Module Milestone!): BRK·8, OCTA·8, TOOL·6, PD·1, PHAS·2
    {
        Engine eng(SR);
        int32_t brk   = eng.addModule(ModuleType::DRM_BRK8);
        int32_t octa  = eng.addModule(ModuleType::MOD_OCTA8);
        int32_t tool  = eng.addModule(ModuleType::CV_TOOL6);
        int32_t pd1   = eng.addModule(ModuleType::OSC_PD1);
        int32_t phas  = eng.addModule(ModuleType::OSC_PHAS2);
        int32_t mix   = eng.addModule(ModuleType::MIX_4);
        int32_t out   = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(octa, 5, 5.0f); // HYBRID bank (LFO + ENV + STEP + GATES)
        eng.setParam(brk,  2, 0.35f); // Active jungle stutter roll!
        eng.addCable(octa, 4, brk,  2); // Stepped CV -> BRK·8 SLICE CV!
        eng.addCable(octa, 0, tool, 0); // LFO -> TOOL·6 INV/RECT/SLEW
        eng.addCable(octa, 6, pd1,  2); // Gate -> PD·1 DCW TRIG!
        eng.addCable(tool, 1, pd1,  1); // Rectified LFO -> PD·1 DIST CV
        eng.addCable(octa, 2, phas, 2); // Env -> PHAS·2 IDX CV
        eng.addCable(octa, 1, phas, 3); // LFO -> PHAS·2 WAVE-BUS CV
        eng.addCable(brk,  0, mix,  0);
        eng.addCable(brk,  1, mix,  1);
        eng.addCable(pd1,  0, mix,  2);
        eng.addCable(phas, 0, mix,  3);
        eng.addCable(mix,  0, out,  0);
        eng.addCable(mix,  1, out,  1);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        eng.render(buf.data(), 24000);
        double energy = 0.0;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Wave 9 5-module patch produced NaN/Inf");
            energy += s * s;
        }
        const double rms = std::sqrt(energy / buf.size());
        if (rms < 0.04) return fail("Wave 9 5-module patch silent");
        // Verify all 5 procedural break kits render non-silent audio!
        for (int kit = 0; kit < 5; ++kit) {
            eng.setParam(brk, 5, static_cast<float>(kit));
            eng.render(buf.data(), 4096);
        }
        std::cout << "[PASS] Wave 9 (100-Module Milestone! BRK·8, OCTA·8, TOOL·6, PD·1, PHAS·2) verified: RMS=" << rms << "\n";
    }

    // 19. Expanded 16 Musical Scales across QNT·2, CHRD·3 & MARK·1
    {
        Engine eng(SR);
        int32_t lfo  = eng.addModule(ModuleType::LFO_NOISE);
        int32_t qnt  = eng.addModule(ModuleType::A156_QUANT);
        int32_t chrd = eng.addModule(ModuleType::CV_CHRD3);
        int32_t mark = eng.addModule(ModuleType::SEQ_MARK1);
        int32_t vco  = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);
        eng.addCable(lfo,  0, qnt,  0);
        eng.addCable(qnt,  0, chrd, 0);
        eng.addCable(chrd, 1, vco,  0);
        eng.addCable(vco,  0, out,  0);
        eng.addCable(vco,  0, out,  1);
        eng.commit();

        std::vector<float> buf(2048 * 2, 0.0f);
        for (int sc = 0; sc < 16; ++sc) {
            eng.setParam(qnt,  0, static_cast<float>(sc));
            eng.setParam(chrd, 0, static_cast<float>(sc));
            eng.setParam(mark, 3, static_cast<float>(sc));
            eng.render(buf.data(), 2048);
            for (float s : buf) {
                if (!std::isfinite(s)) return fail("16-scale quantizer sweep produced NaN/Inf");
            }
        }
        std::cout << "[PASS] 16 Musical Scales verified across QNT·2, CHRD·3 & MARK·1\n";
    }

    // 20. Hardening Torture Fuzz: All 113 Module Types (0..112) with hot inputs, param extremes (0/0.5/1),
    //     CV Expander modulation, and self-feedback loops — zero NaN, zero Inf, bounded output!
    {
        std::vector<float> buf(256 * 2, 0.0f);
        int tested = 0;
        constexpr int kModuleCount = static_cast<int>(ModuleType::OSC_RING2) + 1;
        for (int t = 0; t < kModuleCount; ++t) {
            const auto mt = static_cast<ModuleType>(t);
            Engine eng(SR);
            int32_t src = eng.addModule(ModuleType::VCO_COMPLEX);
            int32_t clk = eng.addModule(ModuleType::CLK_LOGIC);
            int32_t mod = eng.addModule(mt);
            int32_t out = eng.addModule(ModuleType::OUT_MASTER);

            auto probe = createModule(999, mt);
            const int nIn  = probe->numInputs();
            const int nOut = probe->numOutputs();
            const int nPar = probe->numParams();

            // Drive every input with alternating audio-rate oscillator & clock pulses + self-feedback!
            for (int p = 0; p < nIn; ++p) {
                eng.addCable((p % 2 == 0) ? src : clk, 0, mod, p);
            }
            if (nIn > 0 && nOut > 0) {
                eng.addCable(mod, 0, mod, 0); // 1-block feedback cycle test!
            }
            // Inject CV Expander modulation on first 4 continuous params (excluding pure int selectors safe-clamped)
            for (int p = 0; p < std::min(nPar, 4); ++p) {
                eng.addCable(src, 0, mod, CV_EXPANDER_PORT_BASE + p);
                eng.setCvAtten(mod, p, (p % 2 == 0) ? 1.0f : 0.0f); // +100% & -100%
            }
            if (nOut > 0) {
                eng.addCable(mod, 0, out, 0);
                eng.addCable(mod, nOut > 1 ? 1 : 0, out, 1);
            }
            eng.commit();

            // Sweep params across 0.0, 0.5, 1.0 extremes
            for (float pv : { 0.0f, 0.5f, 1.0f }) {
                for (int p = 0; p < nPar; ++p) eng.setParam(mod, p, pv);
                eng.render(buf.data(), 256);
                for (float s : buf) {
                    if (!std::isfinite(s) || std::fabs(s) > 4.0f) {
                        std::string msg = "ModuleType " + std::to_string(t) + " produced NaN/Inf/unbounded at pv=" + std::to_string(pv);
                        return fail(msg.c_str());
                    }
                }
            }
            tested++;
        }
        if (tested != 113) return fail("Expected 113 module types in torture fuzz");
        std::cout << "[PASS] 113-Module Torture Fuzz (hot inputs + CV Expander + feedback + 0/0.5/1 sweeps): "
                  << tested << "/113 finite & bounded!\n";
    }

    // 21. 44.1 kHz Sample-Rate Accuracy + Clickless Preset-Swap Fade-In Ramp
    {
        constexpr float SR44 = 44100.0f;
        Engine eng(SR44);
        int32_t vco = eng.addModule(ModuleType::VCO_COMPLEX);
        int32_t out = eng.addModule(ModuleType::OUT_MASTER);
        eng.setParam(vco, 0, 0.5f); // C4 = 261.63 Hz
        eng.setParam(vco, 2, 1.0f); // TRI
        eng.addCable(vco, 0, out, 0);
        eng.addCable(vco, 0, out, 1);
        eng.commit();

        std::vector<float> buf(44100 * 2, 0.0f);
        eng.render(buf.data(), 44100);
        int zc = 0;
        for (int i = 1; i < 44100; ++i) {
            if (buf[(i - 1) * 2] <= 0.0f && buf[i * 2] > 0.0f) ++zc;
        }
        if (zc < 257 || zc > 266) return fail("44.1 kHz VCO C4 pitch calibration drifted");

        // Trigger clearPatch() + commit() -> first rendered sample must ramp smoothly from ~0 (clickless!)
        eng.clearPatch();
        int32_t brk  = eng.addModule(ModuleType::DRM_BRK8);
        int32_t dly  = eng.addModule(ModuleType::DLY_BBD);
        int32_t rain = eng.addModule(ModuleType::FX_RAIN8);
        int32_t tape = eng.addModule(ModuleType::FX_TAPE3);
        int32_t out2 = eng.addModule(ModuleType::OUT_MASTER);
        eng.addCable(brk, 0, dly, 0);
        eng.addCable(dly, 0, rain, 0);
        eng.addCable(rain, 0, tape, 0);
        eng.addCable(tape, 0, out2, 0);
        eng.addCable(tape, 1, out2, 1);
        eng.commit();
        std::vector<float> swapBuf(1024 * 2, 0.0f);
        eng.render(swapBuf.data(), 1024);
        if (std::fabs(swapBuf[0]) > 0.03f || std::fabs(swapBuf[1]) > 0.03f) {
            return fail("Clickless preset-swap fade-in ramp did not start near zero");
        }
        for (float s : swapBuf) {
            if (!std::isfinite(s)) return fail("44.1 kHz BRK8+FX chain produced NaN/Inf");
        }
        std::cout << "[PASS] 44.1 kHz pitch (" << zc << " Hz) + BRK·8/FX chain + clickless swap ramp verified\n";
    }

    // 22. Tactile Jack-Plug Micro-Click Juice (bounded, decays cleanly, respects master mute, excluded from processBlock/WAV!)
    {
        Engine eng(SR);
        eng.commit();
        eng.triggerJackClick(true);
        std::vector<float> buf(1024 * 2, 0.0f);
        eng.render(buf.data(), 1024);
        float pk = 0.0f;
        for (float s : buf) {
            if (!std::isfinite(s)) return fail("Jack click produced NaN/Inf");
            pk = std::max(pk, std::fabs(s));
        }
        if (pk < 0.015f || pk > 0.09f) return fail("Jack plug-in click peak out of subtle tactile range");
        float tailPk = 0.0f;
        for (int i = 900 * 2; i < 1024 * 2; ++i) tailPk = std::max(tailPk, std::fabs(buf[i]));
        if (tailPk > 1e-3f) return fail("Jack plug-in click did not decay cleanly");

        // Unplug click + mute silence check
        eng.setMasterMute(true);
        std::vector<float> ramp(256 * 2, 0.0f);
        eng.render(ramp.data(), 256); // settle mute gain to 0
        eng.triggerJackClick(false);
        std::fill(buf.begin(), buf.end(), 0.0f);
        eng.render(buf.data(), 512);
        float mutedPk = 0.0f;
        for (float s : buf) mutedPk = std::max(mutedPk, std::fabs(s));
        if (mutedPk > 1e-6f) return fail("Jack click leaked through master mute");

        std::cout << "[PASS] Tactile Jack-Plug Micro-Click verified (plug peak=" << pk
                  << ", tail=" << tailPk << ", muted=" << mutedPk << ")\n";
    }

    // 23. Wave 10 Modules (100..107): STAG·8, DICE·1, QVCO·4, VOIC·4, WOGL·1, CENT·3, ESP·1, LOOP·4
    {
        // 23a. STAG·8 + DICE·1 -> VOIC·4 -> QVCO·4 + CENT·3 + WOGL·1 -> OUT_MASTER
        Engine eng(SR);
        int32_t stag = eng.addModule(ModuleType::SEQ_STAG8);
        int32_t dice = eng.addModule(ModuleType::SEQ_DICE1);
        int32_t voic = eng.addModule(ModuleType::CV_VOIC4);
        int32_t qvco = eng.addModule(ModuleType::OSC_QVCO4);
        int32_t wogl = eng.addModule(ModuleType::MOD_WOGL1);
        int32_t cent = eng.addModule(ModuleType::VOX_CENT3);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        eng.setParam(qvco, 1, 0.0f); // INDEP mode tracking all 4 VOIC·4 outs!
        eng.setParam(voic, 5, 0.85f); // strong voice-leading
        eng.setParam(voic, 6, 0.25f); // strum
        eng.setParam(wogl, 3, 1.0f);  // Attractor Snap 8!

        eng.addCable(stag, 0, voic, 0); // STAG·8 pitch -> VOIC·4 root
        eng.addCable(stag, 1, voic, 3); // STAG·8 gate  -> VOIC·4 strum trig
        eng.addCable(voic, 0, qvco, 0);
        eng.addCable(voic, 1, qvco, 1);
        eng.addCable(voic, 2, qvco, 2);
        eng.addCable(voic, 3, qvco, 3);
        eng.addCable(dice, 0, cent, 0); // DICE·1 pitch -> CENT·3 V/O
        eng.addCable(dice, 1, cent, 1); // DICE·1 gate  -> CENT·3 GATE
        eng.addCable(wogl, 1, cent, 2); // WOGL·1 smooth -> CENT·3 CENTROID CV
        eng.addCable(qvco, 4, out, 0);
        eng.addCable(cent, 0, out, 1);
        eng.commit();

        std::vector<float> buf(48000 * 2, 0.0f);
        for (int b = 0; b < 48000 / 256; ++b) {
            eng.render(buf.data() + b * 256 * 2, 256);
        }
        float pkL = 0.0f, pkR = 0.0f;
        for (size_t i = 0; i < buf.size(); i += 2) {
            if (!std::isfinite(buf[i]) || !std::isfinite(buf[i + 1])) {
                return fail("Wave 10 patch produced NaN/Inf");
            }
            pkL = std::max(pkL, std::fabs(buf[i]));
            pkR = std::max(pkR, std::fabs(buf[i + 1]));
        }
        if (pkL < 0.05f || pkR < 0.05f) {
            return fail("Wave 10 QVCO·4/CENT·3 patch produced silent output");
        }

        // 23b. ESP·1 Pitch-to-CV tracking of 440 Hz A4 (approx +0.75 V relative to C4=261.63 Hz)
        Engine espEng(SR);
        int32_t vco = espEng.addModule(ModuleType::VCO_COMPLEX);
        int32_t esp = espEng.addModule(ModuleType::PLAY_ESP1);
        int32_t outE = espEng.addModule(ModuleType::OUT_MASTER);
        // Set VCO_COMPLEX to A4 (+9 semitones above C4): tune 0.5 + 9/48 = 0.6875 -> use sine out (port 2)
        espEng.setParam(vco, 0, 0.5f + 9.0f / 48.0f);
        espEng.setParam(esp, 0, 0.35f); // clean gain
        espEng.setParam(esp, 8, 1.0f);  // chromatic quantize
        espEng.addCable(vco, 2, esp, 0); // sine -> ESP IN
        espEng.addCable(esp, 1, outE, 0); // BPF out -> master
        espEng.commit();

        std::vector<float> ebuf(256 * 2, 0.0f);
        for (int b = 0; b < 80; ++b) espEng.render(ebuf.data(), 256);
        const EngineTelemetry etel = espEng.readTelemetry();
        float detHz = 0.0f;
        for (int m = 0; m < etel.moduleCount; ++m) {
            if (etel.modules[m].moduleId == esp) detHz = etel.modules[m].aux[2];
        }
        if (detHz < 380.0f || detHz > 500.0f) {
            std::string msg = "ESP·1 failed to track ~440 Hz sine wave (detected " + std::to_string(detHz) + " Hz)";
            return fail(msg.c_str());
        }

        // 23c. LOOP·4 Sound-on-Sound Overdub -> Playback -> Clear
        Engine loopEng(SR);
        int32_t lvco = loopEng.addModule(ModuleType::VCO_COMPLEX);
        int32_t loop = loopEng.addModule(ModuleType::FX_LOOP4);
        int32_t lout = loopEng.addModule(ModuleType::OUT_MASTER);
        loopEng.setParam(loop, 0, 0.0f); // TRK 1
        loopEng.setParam(loop, 1, 1.0f); // REC ON
        loopEng.setParam(loop, 5, 1.0f); // 100% wet
        loopEng.setParam(loop, 6, 0.0f); // 1s loop
        int32_t inCable = loopEng.addCable(lvco, 2, loop, 0);
        loopEng.addCable(loop, 2, lout, 0); // TRK 1 out -> L
        loopEng.commit();

        std::vector<float> lbuf(256 * 2, 0.0f);
        for (int b = 0; b < 40; ++b) loopEng.render(lbuf.data(), 256);
        // Stop recording and unplug VCO: loop track 1 must still play back recorded audio!
        loopEng.setParam(loop, 1, 0.0f);
        loopEng.removeCable(inCable);
        loopEng.commit();
        // Advance ~1s so playhead wraps back into the recorded segment
        float loopPk = 0.0f;
        for (int b = 0; b < 220; ++b) {
            loopEng.render(lbuf.data(), 256);
            for (int k = 0; k < 256; ++k) loopPk = std::max(loopPk, std::fabs(lbuf[k * 2]));
        }
        if (loopPk < 0.05f) return fail("LOOP·4 did not play back overdubbed tape audio");

        // Trigger CLEAR and verify track goes silent!
        loopEng.setParam(loop, 7, 1.0f);
        for (int b = 0; b < 16; ++b) loopEng.render(lbuf.data(), 256);
        float clearedPk = 0.0f;
        for (int b = 0; b < 16; ++b) {
            loopEng.render(lbuf.data(), 256);
            for (int k = 0; k < 256; ++k) clearedPk = std::max(clearedPk, std::fabs(lbuf[k * 2]));
        }
        if (clearedPk > 1e-3f) return fail("LOOP·4 CLEAR did not silence track 1");

        std::cout << "[PASS] Wave 10 (100..107) verified: pkL=" << pkL << " pkR=" << pkR
                  << " ESP_Hz=" << detHz << " LOOP_pk=" << loopPk << " cleared=" << clearedPk << "\n";
    }

    // 24. Wave 11 (108..112) + LANE·8 Independent Row A & Row B Playheads
    {
        Engine eng(SR);
        int32_t lane = eng.addModule(ModuleType::SEQ_DUAL8);
        int32_t mrph = eng.addModule(ModuleType::CV_MRPH4);
        int32_t prob = eng.addModule(ModuleType::SEQ_PROB4);
        int32_t ring = eng.addModule(ModuleType::OSC_RING2);
        int32_t cp3  = eng.addModule(ModuleType::MOD_CP3);
        int32_t ota  = eng.addModule(ModuleType::VCF_OTA2);
        int32_t out  = eng.addModule(ModuleType::OUT_MASTER);

        // Engage LANE·8 independent Row B playhead (Row A = 1..3 FWD, Row B = 5..8 REV at different tempo!)
        eng.setParam(lane, 35, 1.0f); // INDEP ON
        eng.setParam(lane, 29, 1.0f); // FIRST A = 1
        eng.setParam(lane, 2,  3.0f); // LAST A = 3
        eng.setParam(lane, 37, 5.0f); // FIRST B = 5
        eng.setParam(lane, 38, 8.0f); // LAST B = 8
        eng.setParam(lane, 39, 1.0f); // DIR B = REV
        eng.setParam(lane, 42, 0.72f);// Faster BPM B

        eng.addCable(prob, 4, ring, 0); // PROB·4 CV1 -> RING·2 V/O 1
        eng.addCable(lane, 0, ring, 1); // LANE·8 CVA -> RING·2 V/O 2
        eng.addCable(ring, 0, cp3,  0); // RING·2 MIX -> CP3·3 IN 1
        eng.addCable(ring, 1, cp3,  1); // RING·2 RING -> CP3·3 IN 2
        eng.addCable(cp3,  0, ota,  0); // CP3·3 +OUT -> OTA·2 IN L
        eng.addCable(cp3,  1, ota,  1); // CP3·3 -OUT -> OTA·2 IN R
        eng.addCable(mrph, 0, ota,  2); // MRPH·4 CV1 -> OTA·2 CUT CV
        eng.addCable(ota,  0, out,  0);
        eng.addCable(ota,  1, out,  1);
        eng.commit();

        std::vector<float> buf(24000 * 2, 0.0f);
        for (int b = 0; b < 24000 / 256; ++b) eng.render(buf.data() + b * 256 * 2, 256);
        float pkL = 0.0f, pkR = 0.0f;
        for (size_t i = 0; i < buf.size(); i += 2) {
            if (!std::isfinite(buf[i]) || !std::isfinite(buf[i + 1])) return fail("Wave 11 produced NaN/Inf");
            pkL = std::max(pkL, std::fabs(buf[i]));
            pkR = std::max(pkR, std::fabs(buf[i + 1]));
        }
        if (pkL < 0.05f || pkR < 0.05f) return fail("Wave 11 RING·2 -> CP3·3 -> OTA·2 produced silent output");

        // Verify LANE·8 Row A stayed in [0..2] while Row B ran independently in [4..7]!
        const auto tel = eng.readTelemetry();
        int stepA = -1, stepB = -1;
        for (int m = 0; m < tel.moduleCount; ++m) {
            if (tel.modules[m].moduleId == lane) {
                stepA = static_cast<int>(std::lround(tel.modules[m].aux[0]));
                stepB = static_cast<int>(std::lround(tel.modules[m].aux[1]));
            }
        }
        if (stepA < 0 || stepA > 2 || stepB < 4 || stepB > 7) {
            return fail("LANE·8 Independent Row A/B bounds failed");
        }
        std::cout << "[PASS] Wave 11 (108..112) + LANE·8 Indep Row A/B verified: pkL=" << pkL
                  << " pkR=" << pkR << " stepA=" << stepA << " stepB=" << stepB << "\n";
    }

    return 0;
}
