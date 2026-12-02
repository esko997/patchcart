#include "patchcart/wav_recorder.hpp"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>

namespace patchcart {

WavRecorder::WavRecorder() : ring_(RING_FRAMES * 2, 0.0f) {
    worker_ = std::thread(&WavRecorder::writerLoop, this);
}

WavRecorder::~WavRecorder() {
    quit_.store(true, std::memory_order_release);
    if (worker_.joinable()) worker_.join();
    closeCurrentFile();
}

void WavRecorder::setOutputDirectory(const std::string& dir) {
    std::lock_guard<std::mutex> lock(pathMutex_);
    outputDir_ = dir;
}

void WavRecorder::setSampleRate(int sampleRate) {
    sampleRate_.store(std::max(8000, sampleRate), std::memory_order_relaxed);
}

void WavRecorder::requestRecord(bool active) {
    desiredRec_.store(active, std::memory_order_release);
}

void WavRecorder::requestFinalize() {
    desiredRec_.store(false, std::memory_order_release);
    finalizeReq_.store(true, std::memory_order_release);
}

void WavRecorder::notifyGateEdge(bool high) noexcept {
    desiredRec_.store(high, std::memory_order_release);
}

void WavRecorder::pushBlock(const float* leftNorm, const float* rightNorm, int count) noexcept {
    if (!recording_.load(std::memory_order_relaxed)) return;
    uint32_t wp = writePos_.load(std::memory_order_relaxed);
    const uint32_t rp = readPos_.load(std::memory_order_acquire);
    for (int i = 0; i < count; ++i) {
        if ((wp - rp) >= RING_FRAMES - 1) break; // drop on extreme disk stall rather than block audio
        const uint32_t idx = (wp & RING_MASK) * 2;
        ring_[idx]     = std::clamp(leftNorm[i], -1.0f, 1.0f);
        ring_[idx + 1] = std::clamp(rightNorm[i], -1.0f, 1.0f);
        ++wp;
    }
    writePos_.store(wp, std::memory_order_release);
}

std::string WavRecorder::lastSavedPath() const {
    std::lock_guard<std::mutex> lock(pathMutex_);
    return lastSavedPath_;
}

void WavRecorder::openNewFile() {
    if (file_) return;
    std::string dir;
    {
        std::lock_guard<std::mutex> lock(pathMutex_);
        dir = outputDir_;
    }
    if (dir.empty()) dir = ".";
    const int take = takeCounter_.fetch_add(1, std::memory_order_relaxed) + 1;
    char fname[64];
    std::snprintf(fname, sizeof(fname), "/patchcart_take_%03d.wav", take);
    std::string fullPath = dir + fname;

    file_ = std::fopen(fullPath.c_str(), "wb");
    if (!file_) return;

    const uint32_t sr = static_cast<uint32_t>(sampleRate_.load(std::memory_order_relaxed));
    const uint16_t audioFmt = 1; // PCM
    const uint16_t channels = 2;
    const uint16_t bits = 24;
    const uint16_t blockAlign = channels * (bits / 8);
    const uint32_t byteRate = sr * blockAlign;
    const uint32_t zero = 0;
    const uint32_t fmtSize = 16;

    std::fwrite("RIFF", 1, 4, file_); std::fwrite(&zero, 4, 1, file_);
    std::fwrite("WAVE", 1, 4, file_);
    std::fwrite("fmt ", 1, 4, file_); std::fwrite(&fmtSize, 4, 1, file_);
    std::fwrite(&audioFmt, 2, 1, file_);
    std::fwrite(&channels, 2, 1, file_);
    std::fwrite(&sr, 4, 1, file_);
    std::fwrite(&byteRate, 4, 1, file_);
    std::fwrite(&blockAlign, 2, 1, file_);
    std::fwrite(&bits, 2, 1, file_);
    std::fwrite("data", 1, 4, file_); std::fwrite(&zero, 4, 1, file_);

    dataBytesWritten_ = 0;
    framesWritten_.store(0, std::memory_order_relaxed);
    readPos_.store(writePos_.load(std::memory_order_acquire), std::memory_order_release);
    {
        std::lock_guard<std::mutex> lock(pathMutex_);
        currentPath_ = fullPath;
    }
    recording_.store(true, std::memory_order_release);
}

void WavRecorder::closeCurrentFile() {
    recording_.store(false, std::memory_order_release);
    if (!file_) return;

    // Drain any remaining buffered samples before closing header
    float tmp[512 * 2];
    while (true) {
        uint32_t rp = readPos_.load(std::memory_order_relaxed);
        const uint32_t wp = writePos_.load(std::memory_order_acquire);
        const uint32_t avail = wp - rp;
        if (avail == 0) break;
        const uint32_t chunk = std::min<uint32_t>(avail, 512);
        for (uint32_t i = 0; i < chunk; ++i) {
            const uint32_t idx = ((rp + i) & RING_MASK) * 2;
            tmp[i * 2]     = ring_[idx];
            tmp[i * 2 + 1] = ring_[idx + 1];
        }
        readPos_.store(rp + chunk, std::memory_order_release);
        writeFrames24(tmp, chunk);
    }

    const uint32_t dataSz = static_cast<uint32_t>(std::min<uint64_t>(dataBytesWritten_, 0x7FFFFFFFu));
    const uint32_t riffSz = 36u + dataSz;
    std::fseek(file_, 4, SEEK_SET);
    std::fwrite(&riffSz, 4, 1, file_);
    std::fseek(file_, 40, SEEK_SET);
    std::fwrite(&dataSz, 4, 1, file_);
    std::fclose(file_);
    file_ = nullptr;

    {
        std::lock_guard<std::mutex> lock(pathMutex_);
        lastSavedPath_ = currentPath_;
    }
}

void WavRecorder::writeFrames24(const float* interleaved, uint32_t frames) {
    if (!file_ || frames == 0) return;
    uint8_t bytes[512 * 6];
    uint32_t done = 0;
    while (done < frames) {
        const uint32_t n = std::min<uint32_t>(frames - done, 512);
        for (uint32_t i = 0; i < n; ++i) {
            for (int ch = 0; ch < 2; ++ch) {
                const float s = std::clamp(interleaved[(done + i) * 2 + ch], -1.0f, 1.0f);
                const int32_t v = static_cast<int32_t>(std::lround(s * 8388607.0f));
                const uint32_t bo = i * 6 + ch * 3;
                bytes[bo]     = static_cast<uint8_t>(v & 0xFF);
                bytes[bo + 1] = static_cast<uint8_t>((v >> 8) & 0xFF);
                bytes[bo + 2] = static_cast<uint8_t>((v >> 16) & 0xFF);
            }
        }
        std::fwrite(bytes, 1, n * 6, file_);
        dataBytesWritten_ += static_cast<uint64_t>(n) * 6u;
        framesWritten_.fetch_add(n, std::memory_order_relaxed);
        done += n;
    }
}

void WavRecorder::writerLoop() {
    float tmp[512 * 2];
    while (!quit_.load(std::memory_order_acquire)) {
        const bool want = desiredRec_.load(std::memory_order_acquire);
        const bool fin  = finalizeReq_.exchange(false, std::memory_order_acq_rel);

        if (fin) {
            closeCurrentFile();
        } else if (want && !file_) {
            openNewFile();
        } else if (!want && file_) {
            closeCurrentFile();
        }

        if (file_) {
            bool drainedAny = false;
            while (true) {
                uint32_t rp = readPos_.load(std::memory_order_relaxed);
                const uint32_t wp = writePos_.load(std::memory_order_acquire);
                const uint32_t avail = wp - rp;
                if (avail == 0) break;
                const uint32_t chunk = std::min<uint32_t>(avail, 512);
                for (uint32_t i = 0; i < chunk; ++i) {
                    const uint32_t idx = ((rp + i) & RING_MASK) * 2;
                    tmp[i * 2]     = ring_[idx];
                    tmp[i * 2 + 1] = ring_[idx + 1];
                }
                readPos_.store(rp + chunk, std::memory_order_release);
                writeFrames24(tmp, chunk);
                drainedAny = true;
            }
            if (drainedAny) continue;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(15));
    }
}

} // namespace patchcart
