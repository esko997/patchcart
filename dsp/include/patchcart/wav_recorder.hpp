#pragma once

#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

namespace patchcart {

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) stereo 24-bit WAV recorder.
 * The real-time audio thread only pushes samples into a fixed power-of-two ring buffer;
 * a low-priority writer thread drains the ring and streams 24-bit PCM WAV files to disk.
 */
class WavRecorder {
public:
    WavRecorder();
    ~WavRecorder();

    WavRecorder(const WavRecorder&) = delete;
    WavRecorder& operator=(const WavRecorder&) = delete;

    // Control thread API
    void setOutputDirectory(const std::string& dir);
    void setSampleRate(int sampleRate);
    void requestRecord(bool active);
    void requestFinalize();

    // Real-time audio thread API (ZERO locks, ZERO allocations!)
    void pushBlock(const float* leftNorm, const float* rightNorm, int count) noexcept;
    void notifyGateEdge(bool high) noexcept;

    // Telemetry (lock-free atomic reads)
    bool isRecording() const noexcept { return recording_.load(std::memory_order_relaxed); }
    float recordedSeconds() const noexcept {
        const int sr = sampleRate_.load(std::memory_order_relaxed);
        return sr > 0 ? static_cast<float>(framesWritten_.load(std::memory_order_relaxed)) / static_cast<float>(sr) : 0.0f;
    }
    int takeNumber() const noexcept { return takeCounter_.load(std::memory_order_relaxed); }
    std::string lastSavedPath() const;

private:
    static constexpr uint32_t RING_FRAMES = 65536; // power of 2 (~1.36s @ 48kHz)
    static constexpr uint32_t RING_MASK   = RING_FRAMES - 1;

    void writerLoop();
    void openNewFile();
    void closeCurrentFile();
    void writeFrames24(const float* interleaved, uint32_t frames);

    std::vector<float> ring_; // size = RING_FRAMES * 2
    std::atomic<uint32_t> writePos_{ 0 };
    std::atomic<uint32_t> readPos_{ 0 };

    std::atomic<bool> quit_{ false };
    std::atomic<bool> desiredRec_{ false };
    std::atomic<bool> finalizeReq_{ false };
    std::atomic<bool> recording_{ false };
    std::atomic<int> sampleRate_{ 48000 };
    std::atomic<uint64_t> framesWritten_{ 0 };
    std::atomic<int> takeCounter_{ 0 };

    mutable std::mutex pathMutex_;
    std::string outputDir_;
    std::string currentPath_;
    std::string lastSavedPath_;

    FILE* file_ = nullptr;
    uint64_t dataBytesWritten_ = 0;
    std::thread worker_;
};

} // namespace patchcart
