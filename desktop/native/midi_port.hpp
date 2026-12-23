#pragma once
#include "patchcart/midi.hpp"
#include <atomic>
#include <cerrno>
#include <chrono>
#include <cstdlib>
#include <dlfcn.h>
#include <thread>
#include <unistd.h>

// Keep ALSA optional for portable AppImages and headless runs. Open only on
// explicit user action. A duplex virtual port can be routed with aconnect.
class DesktopMidi {
    struct Raw;
    void* lib_ = nullptr;
    Raw *rx_ = nullptr, *tx_ = nullptr;
    int (*open_)(Raw**, Raw**, const char*, int) = nullptr;
    int (*close_)(Raw*) = nullptr;
    ssize_t (*read_)(Raw*, void*, size_t) = nullptr;
    ssize_t (*write_)(Raw*, const void*, size_t) = nullptr;
    std::thread thread_;
    std::atomic<bool> run_{false}, panic_{false};
    void pump(patchcart::MidiPort& m) {
        unsigned char data[256], out[3];
        int pos = 0, n = 0;
        int64_t due = 0;
        while (run_) {
            if (rx_) {
                auto got = read_(rx_, data, sizeof(data));
                if (got < 0 && got != -EAGAIN && got != -EINTR)
                    break;
                for (ssize_t i = 0; i < got; ++i)
                    m.byte(data[i]);
            }
            if (tx_)
                for (int budget = 0; budget < 128; ++budget) {
                    if (pos == n) {
                        const int msg = m.next();
                        if (!msg)
                            break;
                        due = m.timestamp;
                        for (int j = 0; j < 3; ++j)
                            out[j] = (msg >> (8 * j)) & 255;
                        n = out[0] >= 0xf8 ? 1 : 3;
                        pos = 0;
                    }
                    if (due > std::chrono::duration_cast<std::chrono::nanoseconds>(
                                  std::chrono::steady_clock::now().time_since_epoch())
                                  .count())
                        break;
                    auto sent = write_(tx_, out + pos, n - pos);
                    if (sent < 0 && sent != -EAGAIN && sent != -EINTR) {
                        run_ = false;
                        break;
                    }
                    if (sent <= 0)
                        break;
                    pos += int(sent);
                }
            std::this_thread::sleep_for(std::chrono::milliseconds(1));
        }
        m.disconnect(panic_.load());
        if (tx_) {
            // Never let a missing or stalled device hold up shutdown.
            const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(80);
            // A timestamped note-off already dequeued still needs sending.
            if (pos == 0 && n && (out[0] & 0xf0) != 0x80 && out[0] != 0xfc)
                n = 0;
            while (std::chrono::steady_clock::now() < deadline) {
                if (pos == n) {
                    const int msg = m.next();
                    if (!msg)
                        break;
                    for (int j = 0; j < 3; ++j)
                        out[j] = (msg >> (8 * j)) & 255;
                    n = out[0] >= 0xf8 ? 1 : 3;
                    pos = 0;
                }
                auto sent = write_(tx_, out + pos, n - pos);
                if (sent < 0 && sent != -EAGAIN && sent != -EINTR)
                    break;
                if (sent > 0)
                    pos += int(sent);
                else
                    std::this_thread::sleep_for(std::chrono::milliseconds(1));
            }
        }
        run_ = false;
    }

  public:
    ~DesktopMidi() { stop(); }
    void stop(bool panic = false) {
        panic_ = panic;
        run_ = false;
        if (thread_.joinable())
            thread_.join();
        if (rx_)
            close_(rx_);
        if (tx_)
            close_(tx_);
        if (lib_)
            dlclose(lib_);
        rx_ = tx_ = nullptr;
        lib_ = nullptr;
    }
    int toggle(patchcart::MidiPort& m) {
        bool was = run_;
        stop();
        if (was)
            return 0;
        lib_ = dlopen("libasound.so.2", RTLD_NOW | RTLD_LOCAL);
        if (!lib_)
            return -1;
        open_ = reinterpret_cast<decltype(open_)>(dlsym(lib_, "snd_rawmidi_open"));
        close_ = reinterpret_cast<decltype(close_)>(dlsym(lib_, "snd_rawmidi_close"));
        read_ = reinterpret_cast<decltype(read_)>(dlsym(lib_, "snd_rawmidi_read"));
        write_ = reinterpret_cast<decltype(write_)>(dlsym(lib_, "snd_rawmidi_write"));
        if (!open_ || !close_ || !read_ || !write_) {
            stop();
            return -1;
        }
        const char* name = std::getenv("PATCHCART_MIDI");
        if (!name || !*name)
            name = "virtual";
        constexpr int nonblock = 2;
        const char* in = std::getenv("PATCHCART_MIDI_IN");
        const char* out = std::getenv("PATCHCART_MIDI_OUT");
        if (in || out) {
            if (in && *in && open_(&rx_, nullptr, in, nonblock) < 0) {
                rx_ = nullptr;
                stop();
                return -1;
            }
            if (out && *out && open_(nullptr, &tx_, out, nonblock) < 0) {
                tx_ = nullptr;
                stop();
                return -1;
            }
            if (!rx_ && !tx_) {
                stop();
                return -1;
            }
        } else if (open_(&rx_, &tx_, name, nonblock) < 0) {
            rx_ = tx_ = nullptr;
            if (open_(nullptr, &tx_, name, nonblock) < 0 && open_(&rx_, nullptr, name, nonblock) < 0) {
                rx_ = tx_ = nullptr;
                stop();
                return -1;
            }
        }
        m.connect(tx_ != nullptr);
        run_ = true;
        thread_ = std::thread([this, &m] { pump(m); });
        return (rx_ ? 1 : 0) | (tx_ ? 2 : 0);
    }
};
