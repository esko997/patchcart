#include "patchcart/takes.hpp"
#include "patchcart/pending_wav.hpp"
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <memory>
#include <vector>

namespace patchcart {
namespace {
using File = std::unique_ptr<FILE, int (*)(FILE*)>;
float sample(const unsigned char* p) {
    const int value = p[0] | (p[1] << 8) | (p[2] << 16);
    return (value - ((value & 0x800000) ? 0x1000000 : 0)) / 8388608.f;
}
} // namespace

TakePlayer::~TakePlayer() {
    cancel_ = true;
    if (worker_.joinable())
        worker_.join();
}

void TakePlayer::command(const std::string& dir, const std::string& name, int op, int first, int last,
                         int rate) {
    cancel_ = true;
    if (worker_.joinable())
        worker_.join();
    playing_ = false;
    status_ = 0;
    position_ = 0;
    if (op == Stop)
        return;
    if (name.size() < 5 || name.find('/') != std::string::npos || name.substr(name.size() - 4) != ".wav" ||
        first < 0 || last > 100 || first >= last || rate <= 0) {
        status_ = -1;
        return;
    }
    if (op == Inspect) {
        seconds_ = 0;
        for (auto& peak : peaks_)
            peak = 0;
    }
    cancel_ = false;
    worker_ = std::thread(&TakePlayer::run, this, dir + "/" + name, op, first, last, rate);
}

void TakePlayer::poll(float* out) const {
    out[0] = float(status_.load());
    out[1] = seconds_.load();
    out[82] = position_.load();
    for (unsigned i = 0; i < peaks_.size(); ++i)
        out[2 + i] = peaks_[i].load();
}

void TakePlayer::mix(float* output, int frames, float gain) noexcept {
    const unsigned w = write_.load();
    if (!playing_) {
        read_.store(w);
        return;
    }
    unsigned r = read_.load();
    float position = position_.load();
    for (int i = 0; i < frames; ++i) {
        Pair p{};
        if (r != w) {
            p = ring_[r++ % capacity];
            position = p.position;
        }
        output[2 * i] = p.l * gain;
        output[2 * i + 1] = p.r * gain;
    }
    read_.store(r);
    position_.store(position);
}

void TakePlayer::run(std::string path, int op, int first, int last, int rate) {
    File f(std::fopen(path.c_str(), "rb"), std::fclose);
    unsigned char header[44];
    struct OnFailure {
        std::atomic<int>& status;
        ~OnFailure() {
            if (status == 0)
                status = -1;
        }
    } onFailure{status_};
    if (!f || std::fread(header, 1, 44, f.get()) != 44 || std::memcmp(header, "RIFF", 4) ||
        std::memcmp(header + 8, "WAVEfmt ", 8) || std::memcmp(header + 36, "data", 4) || header[20] != 1 ||
        header[22] != 2 || header[34] != 24)
        return;
    uint32_t bytes, sr;
    std::memcpy(&sr, header + 24, 4);
    std::memcpy(&bytes, header + 40, 4);
    if (!bytes || bytes % 6 || bytes > 0x7fffffff || sr < 8000 || sr > 192000 ||
        std::fseek(f.get(), 0, SEEK_END) || std::ftell(f.get()) != 44L + bytes)
        return;
    const int n = int(bytes / 6);
    seconds_ = float(n) / sr;
    const int begin = int(int64_t(first) * n / 100), end = int(int64_t(last) * n / 100);
    if (end <= begin)
        return;
    unsigned char block[4096 * 6];
    if (op == Inspect) {
        for (int i = 0; i < 80 && !cancel_; ++i) {
            const int pos = int(int64_t(i) * n / 80);
            const int length = std::max(1, int(int64_t(i + 1) * n / 80) - pos);
            // Read the full bin on short takes. Bound work on hour-long files
            // with evenly distributed windows instead of just the first samples.
            const int windows = std::min(8, (length + 4095) / 4096);
            const int count = std::min(4096, (length + windows - 1) / windows);
            float pk = 0;
            for (int k = 0; k < windows && !cancel_; ++k) {
                int at = pos + int(int64_t(k) * (length - count) / std::max(1, windows - 1));
                if (std::fseek(f.get(), 44L + at * 6L, SEEK_SET) ||
                    std::fread(block, 6, count, f.get()) != size_t(count))
                    return;
                for (int j = 0; j < count * 2; ++j)
                    pk = std::max(pk, std::abs(sample(block + 3 * j)));
            }
            peaks_[i] = pk;
        }
        status_ = 1;
        return;
    }
    if (std::fseek(f.get(), 44L + 6L * begin, SEEK_SET))
        return;
    if (op == Trim) {
        const auto dst = path.substr(0, path.size() - 4) + "_" + std::to_string(first) + "-" +
                         std::to_string(last) + ".wav";
        PendingWav pending;
        FILE* out = pending.open(dst);
        if (!out)
            return;
        bytes = (end - begin) * 6;
        const uint32_t riff = bytes + 36;
        std::memcpy(header + 4, &riff, 4);
        std::memcpy(header + 40, &bytes, 4);
        bool ok = std::fwrite(header, 1, 44, out) == 44;
        status_ = 4;
        for (int i = begin; i < end && ok && !cancel_; i += 4096) {
            const auto size = size_t(std::min(4096, end - i)) * 6;
            ok = std::fread(block, 1, size, f.get()) == size && std::fwrite(block, 1, size, out) == size;
        }
        status_ = pending.finish(ok && !cancel_) ? 3 : -1;
        return;
    }
    // Wait for the audio thread to discard any outstanding previous audition.
    while (write_.load() != read_.load() && !cancel_)
        std::this_thread::sleep_for(std::chrono::milliseconds(2));
    if (cancel_)
        return;
    double cursor = 0;
    status_ = 2;
    playing_ = true;
    do {
        if (std::fseek(f.get(), 44L + 6L * begin, SEEK_SET)) {
            status_ = -1;
            break;
        }
        for (int i = begin; i < end && !cancel_; i += 4096) {
            int count = std::min(4096, end - i);
            if (std::fread(block, 6, count, f.get()) != size_t(count)) {
                playing_ = false;
                status_ = -1;
                return;
            }
            while (cursor < count && !cancel_) {
                unsigned w = write_.load();
                if (w - read_.load() >= capacity) {
                    std::this_thread::sleep_for(std::chrono::milliseconds(2));
                    continue;
                }
                auto p = block + 6 * int(cursor);
                auto q = int(cursor) + 1 < count ? p + 6 : p;
                const float mix = float(cursor - int(cursor));
                auto interp = [&](int ch) { return sample(p + ch) * (1.f - mix) + sample(q + ch) * mix; };
                ring_[w % capacity] = {interp(0), interp(3), float((i + cursor) / n)};
                write_.store(w + 1);
                cursor += double(sr) / rate;
            }
            cursor -= count;
        }
    } while (op == Loop && !cancel_);
    while (!cancel_ && read_.load() != write_.load())
        std::this_thread::sleep_for(std::chrono::milliseconds(2));
    playing_ = false;
    if (status_ == 2)
        status_ = 1;
}
} // namespace patchcart
