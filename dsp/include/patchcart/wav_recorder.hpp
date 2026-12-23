#pragma once
#include "pending_wav.hpp"
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

namespace patchcart {

// The audio thread alone owns source selection. The FIFO includes end markers,
// so even two gate edges inside one writer sleep produce distinct takes.
class WavRecorder {
  public:
    WavRecorder();
    ~WavRecorder();
    void setOutputDirectory(const std::string& dir);
    void setSampleRate(int rate) { rate_ = rate; } // while stream is stopped
    void beginBlock() noexcept { seen_ = false; }
    void endBlock() noexcept {
        if (!seen_)
            stop();
    }
    void select(int source, bool active) noexcept;
    void stop(bool truncated = false) noexcept;
    void pushBlock(int source, const float* left, const float* right, int count) noexcept;
    bool owns(int source) const noexcept { return owner_ == source; }
    float recordedSeconds() const noexcept { return float(frames_) / rate_; }
    int status() const noexcept { return status_.load(); }
    int takeNumber() const noexcept { return takeCounter_.load(); }
    std::string lastSavedPath() const;

  private:
    struct Block {
        int count = 0, rate = 0;
        float samples[64]{};
    };
    static constexpr unsigned capacity = 2048;
    std::vector<Block> ring_{capacity};
    std::atomic<unsigned> write_{0}, read_{0};
    int owner_ = -1, rate_ = 48000;
    bool seen_ = false;
    uint64_t frames_ = 0;
    std::atomic<bool> quit_{false};
    std::atomic<int> takeCounter_{0}, status_{0}; // positive saved take, negative error
    mutable std::mutex pathMutex_;
    std::string outputDir_, currentPath_, lastSavedPath_;
    PendingWav pending_;
    FILE* file_ = nullptr;
    uint64_t dataBytesWritten_ = 0;
    bool failed_ = false;
    void writerLoop();
    void openNewFile(int rate);
    void closeCurrentFile(bool truncated = false);
    void writeFrames24(const float* samples, uint32_t frames);
    std::thread worker_;
};
} // namespace patchcart
