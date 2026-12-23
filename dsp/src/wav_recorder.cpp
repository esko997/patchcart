#include "patchcart/wav_recorder.hpp"

#include <algorithm>
#include <cerrno>
#include <chrono>
#include <cmath>
#include <cstdio>

namespace patchcart {

WavRecorder::WavRecorder() { worker_ = std::thread(&WavRecorder::writerLoop, this); }

WavRecorder::~WavRecorder() {
    quit_.store(true, std::memory_order_release);
    if (worker_.joinable())
        worker_.join();
    closeCurrentFile();
}

void WavRecorder::setOutputDirectory(const std::string& dir) {
    std::lock_guard<std::mutex> lock(pathMutex_);
    outputDir_ = dir;
}

void WavRecorder::select(int source, bool active) noexcept {
    if (active && owner_ == -1) {
        owner_ = source;
        frames_ = 0;
    } else if (!active && owns(source)) {
        stop();
    } else if (active && !owns(source)) {
        status_.store(-3);
    }
}

void WavRecorder::stop(bool truncated) noexcept {
    if (owner_ < 0)
        return;
    const unsigned w = write_.load(std::memory_order_relaxed);
    // pushBlock always reserves an entry for the end of a nonempty take.
    if (frames_) {
        ring_[w % capacity].count = truncated ? -1 : 0;
        write_.store(w + 1, std::memory_order_release);
    }
    owner_ = -1;
}

void WavRecorder::pushBlock(int source, const float* left, const float* right, int count) noexcept {
    if (!owns(source))
        return;
    seen_ = true;
    const unsigned w = write_.load(std::memory_order_relaxed);
    if (count <= 0 || count > 32 || w - read_.load(std::memory_order_acquire) >= capacity - 1) {
        stop(true);
        status_.store(-2);
        return;
    }
    auto& b = ring_[w % capacity];
    b.count = count;
    b.rate = rate_;
    for (int i = 0; i < count; ++i) {
        b.samples[2 * i] = left[i];
        b.samples[2 * i + 1] = right[i];
    }
    frames_ += count;
    write_.store(w + 1, std::memory_order_release);
}

std::string WavRecorder::lastSavedPath() const {
    std::lock_guard<std::mutex> lock(pathMutex_);
    return lastSavedPath_;
}

void WavRecorder::openNewFile(int rate) {
    if (file_)
        return;
    std::string dir;
    {
        std::lock_guard<std::mutex> lock(pathMutex_);
        dir = outputDir_;
    }
    if (dir.empty())
        dir = ".";
    status_.store(0);
    do {
        const int take = ++takeCounter_;
        char fname[64];
        std::snprintf(fname, sizeof(fname), "/patchcart_take_%03d.wav", take);
        currentPath_ = dir + fname;
        file_ = pending_.open(currentPath_);
    } while (!file_ && errno == EEXIST);
    if (!file_) {
        failed_ = true;
        status_.store(-1);
        return;
    }
    const uint32_t sr = rate;
    const uint16_t audioFmt = 1; // PCM
    const uint16_t channels = 2;
    const uint16_t bits = 24;
    const uint16_t blockAlign = channels * (bits / 8);
    const uint32_t byteRate = sr * blockAlign;
    const uint32_t zero = 0;
    const uint32_t fmtSize = 16;

    std::fwrite("RIFF", 1, 4, file_);
    std::fwrite(&zero, 4, 1, file_);
    std::fwrite("WAVE", 1, 4, file_);
    std::fwrite("fmt ", 1, 4, file_);
    std::fwrite(&fmtSize, 4, 1, file_);
    std::fwrite(&audioFmt, 2, 1, file_);
    std::fwrite(&channels, 2, 1, file_);
    std::fwrite(&sr, 4, 1, file_);
    std::fwrite(&byteRate, 4, 1, file_);
    std::fwrite(&blockAlign, 2, 1, file_);
    std::fwrite(&bits, 2, 1, file_);
    std::fwrite("data", 1, 4, file_);
    std::fwrite(&zero, 4, 1, file_);

    dataBytesWritten_ = 0;
}

void WavRecorder::closeCurrentFile(bool truncated) {
    if (!file_)
        return;
    const uint32_t dataSz = static_cast<uint32_t>(dataBytesWritten_);
    const uint32_t riffSz = 36u + dataSz;
    bool ok = !failed_ && !std::ferror(file_) && std::fseek(file_, 4, SEEK_SET) == 0 &&
              std::fwrite(&riffSz, 4, 1, file_) == 1 && std::fseek(file_, 40, SEEK_SET) == 0 &&
              std::fwrite(&dataSz, 4, 1, file_) == 1;
    ok = pending_.finish(ok);
    file_ = nullptr;
    if (!ok) {
        failed_ = true;
        status_.store(-1);
        return;
    }
    std::lock_guard<std::mutex> lock(pathMutex_);
    lastSavedPath_ = currentPath_;
    status_.store(truncated ? -2 : takeNumber());
}

void WavRecorder::writeFrames24(const float* interleaved, uint32_t frames) {
    if (!file_ || frames == 0)
        return;
    uint8_t bytes[512 * 6];
    uint32_t done = 0;
    while (done < frames) {
        const uint32_t n = std::min<uint32_t>(frames - done, 512);
        for (uint32_t i = 0; i < n; ++i) {
            for (int ch = 0; ch < 2; ++ch) {
                const float s = std::clamp(interleaved[(done + i) * 2 + ch], -1.0f, 1.0f);
                const int32_t v = static_cast<int32_t>(std::lround(s * 8388607.0f));
                const uint32_t bo = i * 6 + ch * 3;
                bytes[bo] = static_cast<uint8_t>(v & 0xFF);
                bytes[bo + 1] = static_cast<uint8_t>((v >> 8) & 0xFF);
                bytes[bo + 2] = static_cast<uint8_t>((v >> 16) & 0xFF);
            }
        }
        if (std::fwrite(bytes, 1, n * 6, file_) != n * 6) {
            failed_ = true;
            status_.store(-1);
            return;
        }
        dataBytesWritten_ += static_cast<uint64_t>(n) * 6u;

        done += n;
    }
}

void WavRecorder::writerLoop() {
    for (;;) {
        const unsigned r = read_.load(std::memory_order_relaxed);
        if (r == write_.load(std::memory_order_acquire)) {
            if (quit_.load(std::memory_order_acquire) && r == write_.load(std::memory_order_acquire))
                break;
            std::this_thread::sleep_for(std::chrono::milliseconds(5));
            continue;
        }
        const auto& b = ring_[r % capacity];
        if (b.count <= 0) {
            closeCurrentFile(b.count < 0);
            failed_ = false;
        } else if (!failed_) {
            if (file_ && dataBytesWritten_ + b.count * 6 > 0x7fffffffU)
                closeCurrentFile();
            if (!file_ && !failed_)
                openNewFile(b.rate);
            writeFrames24(b.samples, b.count);
        }
        read_.store(r + 1, std::memory_order_release);
    }
}

} // namespace patchcart
