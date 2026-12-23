#pragma once
#include "module.hpp"
#include <algorithm>
#include <array>
#include <vector>

namespace patchcart {
struct SampleBank {
    int rate = 0;
    std::vector<std::array<float, 2>> audio;
    static constexpr unsigned maxFrames = 2880000;
    bool load(const char* path, unsigned limit = maxFrames);
};

class LiveModule final : public Module {
  public:
    LiveModule(int id, ModuleType type, int inputs, int outputs, std::initializer_list<float> defaults);
    void process(const ProcessContext& ctx) noexcept override;
    void seedRandom(uint32_t v) noexcept override { rng_ ^= v; }
    void reset(float rate) noexcept override;

  private:
    float knob(int i) const { return std::clamp(getParam(i), 0.f, 1.f); }
    int dial(int i, int top) const { return int(knob(i) * top + 0.5f); }
    SchmittTrigger gate_[4];
    int note_ = -1, channel_ = 0, cc_[4]{-1, -1, -1, -1}, throttle_ = 0;
    unsigned generation_ = 0, tick_ = 0, starts_ = 0;
    int pulse_ = 0, reset_ = 0, raw_ = 0;
    bool run_ = false, active_ = false;
    double phase_ = 0;
    int index_ = 0, count_ = 0;
    std::vector<std::array<float, 4>> motion_;
    float history_[512]{};
    struct Grain {
        double pos = 0;
        int age = 0, size = 0;
        float pan = 0;
    };
    Grain grains_[16]{};
    uint32_t rng_ = 0x8e234517;
    void transport(const ProcessContext& ctx) noexcept;
    void send(const ProcessContext& ctx) noexcept;
    void motion(const ProcessContext& ctx) noexcept;
    void sampler(const ProcessContext& ctx, const SampleBank& bank) noexcept;
    void grains(const ProcessContext& ctx, const SampleBank& bank) noexcept;
};
} // namespace patchcart
