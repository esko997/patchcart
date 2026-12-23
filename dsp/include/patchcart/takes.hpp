#pragma once
#include <array>
#include <atomic>
#include <memory>
#include <cstdint>
#include <string>
#include <thread>

namespace patchcart {

// A separate disk reader feeds a bounded audition FIFO. Never feed audition
// audio into recorder inputs, desk returns or the microphone.
class TakePlayer {
  public:
    ~TakePlayer();
    enum Command { Stop, Inspect, Play, Loop, Trim };
    void command(const std::string& directory, const std::string& name, int operation, int first, int last,
                 int rate);
    static constexpr int infoSize = 83; // state, seconds, 80 waveform bins, normalized playhead
    void poll(float* out) const;
    void mix(float* output, int frames, float gain) noexcept;

  private:
    static constexpr unsigned capacity = 16384;
    struct Pair {
        float l, r, position;
    };
    std::unique_ptr<Pair[]> ring_ = std::make_unique<Pair[]>(capacity);
    std::atomic<unsigned> read_{0}, write_{0};
    std::atomic<bool> cancel_{false}, playing_{false};
    std::atomic<int> status_{0};
    std::atomic<float> seconds_{0}, position_{0};
    std::array<std::atomic<float>, 80> peaks_{};
    std::thread worker_;
    void run(std::string path, int operation, int first, int last, int rate);
};
} // namespace patchcart
