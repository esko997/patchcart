#include "patchcart/live.hpp"
#include <cmath>
#include <cstdio>
#include <memory>

namespace patchcart {
bool SampleBank::load(const char* path, unsigned limit) {
    std::unique_ptr<FILE, int (*)(FILE*)> f(std::fopen(path, "rb"), std::fclose);
    unsigned char h[12];
    if (!f || std::fread(h, 1, 12, f.get()) != 12 || std::memcmp(h, "RIFF", 4) ||
        std::memcmp(h + 8, "WAVE", 4))
        return false;
    auto word = [](const unsigned char* b) { return unsigned(b[0]) | (unsigned(b[1]) << 8); };
    auto dword = [&](const unsigned char* b) { return word(b) | (word(b + 2) << 16); };
    unsigned channels = 0, width = 0;
    while (std::fread(h, 1, 8, f.get()) == 8) {
        unsigned len = dword(h + 4);
        if (len > 0x7fffffff)
            return false;
        if (!std::memcmp(h, "fmt ", 4)) {
            unsigned char fmt[16];
            if (len < 16 || std::fread(fmt, 1, 16, f.get()) != 16 || word(fmt) != 1)
                return false;
            channels = word(fmt + 2);
            width = word(fmt + 14) / 8;
            rate = int(dword(fmt + 4));
            if (channels < 1 || channels > 2 || (word(fmt + 14) != 16 && word(fmt + 14) != 24) ||
                rate < 8000 || rate > 192000)
                return false;
            len -= 16;
        } else if (!std::memcmp(h, "data", 4)) {
            if (!width || !channels || len % (width * channels))
                return false;
            const auto n = std::min(len / (width * channels), limit);
            if (n < 2)
                return false;
            audio.resize(n);
            unsigned char buf[4096 * 6];
            for (unsigned i = 0; i < n;) {
                const auto count = std::min(n - i, 4096u);
                if (std::fread(buf, width * channels, count, f.get()) != count)
                    return false;
                for (unsigned j = 0; j < count; ++j, ++i)
                    for (unsigned c = 0; c < 2; ++c) {
                        const auto p = buf + (j * channels + c % channels) * width;
                        int sample = width == 3 ? int(word(p)) + (int(p[2]) << 16) : int(word(p)) << 8;
                        if (sample >= 8388608)
                            sample -= 16777216;
                        audio[i][c] = sample / 8388608.f;
                    }
            }
            return true;
        }
        if (std::fseek(f.get(), long(len + (len & 1)), SEEK_CUR))
            return false;
    }
    return false;
}

LiveModule::LiveModule(int id, ModuleType type, int inputs, int outputs,
                       std::initializer_list<float> defaults)
    : Module(id, type, inputs, outputs, int(defaults.size())) {
    int i = 0;
    for (float v : defaults)
        setParam(i++, v);
}

void LiveModule::reset(float rate) noexcept {
    if (type_ == ModuleType::MOD_MOVE)
        motion_.resize(size_t(rate * 16 / BLOCK_SIZE) + 1);
    note_ = -1;
    run_ = active_ = false;
    phase_ = 0;
    count_ = index_ = 0;
    for (auto& g : gate_)
        g.reset();
    for (auto& grain : grains_)
        grain = {};
    std::fill_n(history_, 512, 0.f);
}

void LiveModule::send(const ProcessContext& c) noexcept {
    auto& m = *c.midi;
    if (generation_ != m.generation) {
        generation_ = m.generation;
        note_ = -1;
        gate_[0].reset();
        throttle_ = 0;
        std::fill_n(cc_, 4, -1);
    }
    const int ch = dial(0, 15);
    for (int i = 0; i < c.blockSize; ++i) {
        const bool rise = gate_[0].process(c.inputs[1][i]);
        if (note_ >= 0 && (!gate_[0].high || channel_ != ch)) {
            m.send(0x80 | channel_, note_, 0, i);
            note_ = -1;
        }
        if (rise) {
            note_ = std::clamp(60 + int(std::round(c.inputs[0][i] * 12)), 0, 127);
            channel_ = ch;
            int velocity = c.inputConnected[2] ? std::clamp(int(c.inputs[2][i] * 12.7f + .5f), 1, 127) : 100;
            m.send(0x90 | ch, note_, velocity, i);
        }
    }
    throttle_ -= c.blockSize;
    if (throttle_ > 0)
        return;
    throttle_ = int(c.sampleRate / (5 + 95 * knob(5)));
    for (int j = 0; j < 4; ++j)
        if (c.inputConnected[3 + j]) {
            int v = std::clamp(int(c.inputs[3 + j][0] * 12.7f + .5f), 0, 127);
            int controller = dial(1 + j, 127);
            // Channel mode commands are reserved for explicit panic.
            const int key = (ch << 16) | (controller << 8) | v;
            if (controller < 120 && key != cc_[j]) {
                m.send(0xb0 | ch, controller, v);
                cc_[j] = key;
            }
        }
}

void LiveModule::transport(const ProcessContext& c) noexcept {
    auto& m = *c.midi;
    if (generation_ != m.generation) {
        generation_ = m.generation;
        run_ = false;
        tick_ = starts_ = pulse_ = raw_ = reset_ = 0;
    }
    const int divs[] = {1, 3, 6, 12, 24, 96};
    const int div = divs[dial(1, 5)], width = int(c.sampleRate * .002f);
    const bool tx = knob(2) >= .5f;
    if (tx != active_) {
        if (active_ && run_)
            m.send(0xfc);
        active_ = tx;
        run_ = false;
        phase_ = 0;
        pulse_ = raw_ = reset_ = 0;
    }
    for (int i = 0; i < c.blockSize; ++i) {
        bool run = tx ? (c.inputConnected[0] ? c.inputs[0][i] >= 2.f : knob(3) >= .5f) : m.running;
        bool rst = gate_[0].process(c.inputs[1][i]) || (!tx && starts_ != m.starts);
        starts_ = m.starts;
        if (tx && run_ && !run)
            m.send(0xfc, 0, 0, i);
        if (!run)
            pulse_ = raw_ = 0;
        if (rst || (run && !run_)) {
            reset_ = width;
            phase_ = 1;
            tick_ = 0;
            if (tx && run)
                m.send(0xfa, 0, 0, i);
        }
        run_ = run;
        if (tx && run) {
            if (phase_ >= 1) {
                phase_ -= 1;
                m.send(0xf8, 0, 0, i);
                if (tick_++ % div == 0)
                    pulse_ = width;
                raw_ = width;
            }
            phase_ += (40 + 160 * knob(0)) * 24.0 / 60 / c.sampleRate;
        } else if (!tx && run && tick_ != m.ticks) {
            tick_ = m.ticks;
            if (tick_ && (tick_ - 1) % div == 0)
                pulse_ = width;
            if (tick_)
                raw_ = width;
        }
        c.outputs[0][i] = pulse_ > 0 ? 10 : 0;
        c.outputs[1][i] = run ? 10 : 0;
        c.outputs[2][i] = reset_ > 0 ? 10 : 0;
        c.outputs[3][i] = raw_ > 0 ? 10 : 0;
        if (pulse_)
            --pulse_;
        if (reset_)
            --reset_;
        if (raw_)
            --raw_;
    }
}

void LiveModule::motion(const ProcessContext& c) noexcept {
    const bool rec = knob(0) >= .5f || c.inputs[4][0] >= 2;
    const int n = std::min(int(motion_.size()), int(c.sampleRate * (1 + dial(1, 15)) / BLOCK_SIZE));
    if (rec && !active_) {
        phase_ = 0;
        count_ = 0;
    }
    active_ = rec;
    if (gate_[0].process(c.inputs[5][0]))
        phase_ = 0;
    std::array<float, 4> value{};
    if ((rec && count_ < n) || !count_) {
        for (int j = 0; j < 4; ++j)
            value[j] = c.inputConnected[j] ? c.inputs[j][0] : knob(4 + j) * 10;
        if (rec && count_ < n)
            motion_[count_++] = value;
    } else if (count_) {
        value = motion_[std::clamp(int(phase_), 0, count_ - 1)];
        phase_ += std::exp2(4 * knob(2) - 2) * (knob(3) >= .5f ? -1 : 1);
        phase_ = std::fmod(phase_ + count_ + 4 * count_, count_);
    }
    for (int j = 0; j < 4; ++j)
        std::fill_n(c.outputs[j], c.blockSize, value[j]);
}

void LiveModule::sampler(const ProcessContext& c, const SampleBank& bank) noexcept {
    const int n = int(bank.audio.size());
    const double ratio = bank.rate / double(c.sampleRate);
    const bool reverse = knob(4) >= .5f, loop = knob(3) >= .5f;
    for (int i = 0; i < c.blockSize; ++i) {
        int a = int((n - 1) * std::clamp(knob(0) + c.inputs[2][i] * .1f, 0.f, 1.f));
        int b = std::clamp(int(n * (knob(1) + c.inputs[3][i] * .1f)), a + 1, n);
        const int slice = dial(5, 16);
        if (slice) {
            const int base = a, len = b - a;
            a = base + len * (slice - 1) / 16;
            b = std::max(a + 1, base + len * slice / 16);
        }
        if (gate_[0].process(c.inputs[0][i]) || (!active_ && loop)) {
            phase_ = reverse ? b - 1 : a;
            active_ = true;
        }
        if (active_) {
            phase_ = std::clamp(phase_, double(a), double(b));
            const int k = std::min(int(phase_), b - 1);
            const auto& f = bank.audio[k];
            const auto& g = bank.audio[k + 1 < b ? k + 1 : (loop ? a : k)];
            const float frac = float(phase_ - k);
            for (int ch = 0; ch < 2; ++ch)
                c.outputs[ch][i] = 5 * (f[ch] + frac * (g[ch] - f[ch]));
            phase_ += (reverse ? -1 : 1) * ratio *
                      std::exp2(std::clamp(c.inputs[1][i] + 4 * knob(2) - 2, -6.f, 6.f));
            if (phase_ >= b || phase_ < a) {
                pulse_ = int(c.sampleRate * .002f);
                if (loop) {
                    // Preserve fractional overshoot, including reverse sub-slices.
                    phase_ -= std::floor((phase_ - a) / (b - a)) * (b - a);
                } else
                    active_ = false;
            }
        }
        if (pulse_ > 0) {
            c.outputs[2][i] = 10;
            --pulse_;
        }
    }
}

void LiveModule::grains(const ProcessContext& c, const SampleBank& bank) noexcept {
    const int n = int(bank.audio.size());
    auto random = [&]() {
        rng_ = 1664525 * rng_ + 1013904223;
        return (rng_ >> 8) / 8388608.f - 1.f;
    };
    for (int i = 0; i < c.blockSize; ++i) {
        if (--throttle_ <= 0) {
            auto& g = grains_[index_++ % 16];
            g.age = 0;
            g.size = int(c.sampleRate * (.01f + .24f * std::clamp(knob(1) + .1f * c.inputs[2][i], 0.f, 1.f)));
            g.pos = (n - 1) * std::clamp(knob(0) + .1f * c.inputs[1][i] + random() * knob(3) * .5f, 0.f, 1.f);
            g.pan = random() * knob(5);
            throttle_ = int(c.sampleRate / (4 + 76 * knob(2)));
        }
        const double speed = bank.rate * double(c.invSampleRate) *
                             std::exp2(std::clamp(c.inputs[0][i] + 4 * knob(4) - 2, -6.f, 6.f));
        for (auto& g : grains_)
            if (g.age < g.size) {
                const float amp = 1.f - std::cos(TWO_PI_F * g.age++ / g.size);
                const int k = int(g.pos) % n;
                const auto& frame = bank.audio[k];
                const auto& next = bank.audio[k + 1 == n ? 0 : k + 1];
                const float f = float(g.pos - int(g.pos));
                c.outputs[0][i] += (frame[0] + f * (next[0] - frame[0])) * amp * (1 - g.pan);
                c.outputs[1][i] += (frame[1] + f * (next[1] - frame[1])) * amp * (1 + g.pan);
                g.pos += speed;
            }
    }
}

static float operation(int op, float a, float b) noexcept {
    switch (op) {
    case 0:
        return a + b;
    case 1:
        return a - b;
    case 2:
        return a * b * .2f;
    case 3:
        return std::abs(b) < .001f ? 0 : 5 * a / b;
    case 4:
        return std::min(a, b);
    case 5:
        return std::max(a, b);
    default:
        return std::abs(a - b);
    }
}

void LiveModule::process(const ProcessContext& c) noexcept {
    for (int j = 0; j < numOutputs_; ++j)
        std::fill_n(c.outputs[j], c.blockSize, 0.f);
    if (!c.midi)
        return;
    auto& m = *c.midi;
    switch (type_) {
    case ModuleType::MIDI_IN: {
        auto& ch = m.channels[dial(0, 15)];
        const float v[] = {(ch.note - 60) / 12.f,
                           ch.velocity ? 10.f : 0.f,
                           ch.velocity * 10.f / 127,
                           (ch.bend - 8192) * dial(3, 24) / (8192.f * 12),
                           ch.cc[dial(1, 127)] * 10.f / 127,
                           ch.cc[dial(2, 127)] * 10.f / 127,
                           ch.pressure * 10.f / 127,
                           0};
        for (int j = 0; j < 7; ++j)
            std::fill_n(c.outputs[j], c.blockSize, v[j]);
        break;
    }
    case ModuleType::MIDI_SEND:
        send(c);
        break;
    case ModuleType::MIDI_SYNC:
        transport(c);
        break;
    case ModuleType::MOD_MOVE:
        motion(c);
        break;
    case ModuleType::FX_SAMPLE:
        if (c.bank)
            sampler(c, *c.bank);
        break;
    case ModuleType::FX_GRAIN:
        if (c.bank)
            grains(c, *c.bank);
        break;
    case ModuleType::CV_CALC:
        for (int i = 0; i < c.blockSize; ++i) {
            float a = operation(dial(0, 6), c.inputs[0][i], c.inputs[1][i]);
            float b = operation(dial(1, 6), c.inputs[2][i], c.inputs[3][i]);
            float v = operation(dial(2, 6), a, b) * 2 * knob(3) + 10 * knob(4) - 5;
            c.outputs[0][i] = v;
            c.outputs[1][i] = -v;
        }
        break;
    case ModuleType::CV_SCENE:
        for (int i = 0; i < c.blockSize; ++i) {
            bool fire = gate_[0].process(c.inputs[0][i]);
            if (fire)
                index_ = (index_ + 1) % 8;
            if (gate_[1].process(c.inputs[1][i])) {
                index_ = 0;
                fire = true;
            }
            if (gate_[2].process(c.inputs[3][i]) || gate_[3].process(knob(1) * 10)) {
                index_ = c.inputConnected[2] ? std::clamp(int(.8f * c.inputs[2][i]), 0, 7) : dial(0, 7);
                fire = true;
            }
            if (fire) {
                m.sceneRequest.store(index_ + 1);
                pulse_ = int(c.sampleRate * .002f);
            }
            c.outputs[0][i] = index_ * 10.f / 7;
            if (pulse_ > 0) {
                c.outputs[1][i] = 10;
                --pulse_;
            }
        }
        break;
    case ModuleType::FX_IR:
        for (int i = 0; i < c.blockSize; ++i) {
            const float dry = c.inputs[0][i];
            float wet = 0;
            history_[index_] = dry;
            if (c.impulse) {
                int taps = std::min(1 + dial(1, 511), int(c.impulse->audio.size()));
                for (int j = 0; j < taps; ++j)
                    wet += history_[(index_ + 512 - j) % 512] * c.impulse->audio[j][0];
            }
            index_ = (index_ + 1) % 512;
            float mix = c.impulse ? std::clamp(knob(0) + .1f * c.inputs[1][i], 0.f, 1.f) : 0;
            c.outputs[0][i] = dry * (1 - mix) + wet * mix * knob(2) * 2;
        }
        break;
    default:
        break;
    }
}
} // namespace patchcart
