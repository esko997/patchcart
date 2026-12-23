#pragma once
#include <array>
#include <atomic>
#include <cstdint>

namespace patchcart {

// Three single-producer queues. Device -> DSP, DSP -> device and DSP -> UI.
// Timestamps are monotonic nanoseconds. Zero requests the next block.
struct MidiPort {
    struct Event {
        int message;
        unsigned session;
        int64_t time;
    };
    struct Queue {
        std::array<Event, 512> messages{};
        std::atomic<unsigned> write{0}, read{0};
        bool push(int message, unsigned session, int64_t time = 0) noexcept {
            auto w = write.load(std::memory_order_relaxed);
            if (w - read.load(std::memory_order_acquire) >= messages.size())
                return false;
            messages[w % messages.size()] = {message, session, time};
            write.store(w + 1, std::memory_order_release);
            return true;
        }
        int pop(unsigned session, int64_t until = 0, int64_t* time = nullptr) noexcept {
            auto r = read.load(std::memory_order_relaxed);
            const unsigned end = write.load(std::memory_order_acquire);
            while (r != end) {
                const Event v = messages[r % messages.size()];
                if (v.session == session && until && v.time > until)
                    return 0;
                read.store(++r, std::memory_order_release);
                if (v.session == session) {
                    if (time)
                        *time = v.time;
                    return v.message;
                }
            }
            return 0;
        }
        void discard() noexcept { read.store(write.load()); }
    } incoming, outgoing, controllers;
    struct Channel {
        int note = 60, velocity = 0, bend = 8192, pressure = 0, cc[128]{};
        uint8_t held[128]{};
        unsigned order[128]{}, age = 0;
    } channels[16];
    std::atomic<int> sceneRequest{0};
    std::atomic<unsigned> inputBars{0};
    unsigned generation = 0, ticks = 0, starts = 0;
    bool running = false;

    // Connection changes and next() are serialized by the host's output
    // worker. Start a fresh input parser before attaching the new receiver.
    void connect(bool output) noexcept {
        status = 0;
        data = -1;
        overflow = false;
        outgoing.discard();
        // The previous port may have vanished mid-drain. Its note state
        // and emergency release belong to that destination alone.
        transportSent = releaseStop = false;
        for (auto& active : sounding)
            active = false;
        releaseIndex = 2048;
        panicLeft = 0;
        outputEnabled = output;
        ++session;
    }
    void disconnect(bool panic = false) noexcept {
        outputEnabled = false;
        ++session;
        outgoing.discard();
        release(panic);
    }
    int nextCC() noexcept { return controllers.pop(session.load()); }
    int64_t timestamp = 0;
    // Track what actually reached the port. On a patch swap or disconnect
    // only stop our own clock and notes. Explicit Panic also sends CC123.
    int next() noexcept {
        timestamp = 0;
        if (overflow.load() && overflow.exchange(false)) {
            outgoing.discard();
            resetRequested = true;
            release(true);
        }
        for (;;) {
            if (releaseStop) {
                releaseStop = false;
                return 0xfc;
            }
            while (releaseIndex < 2048) {
                const int i = releaseIndex++;
                if (sounding[i]) {
                    sounding[i] = false;
                    return 0x80 | (i >> 7) | ((i & 127) << 8);
                }
            }
            if (panicLeft)
                return (0xb0 | --panicLeft) | (123 << 8);
            const int v = outgoing.pop(session.load(), 0, &timestamp);
            if (v == endPatch) {
                release(false);
                continue;
            }
            const int s = v & 255;
            const int index = ((s & 15) << 7) | ((v >> 8) & 127);
            if ((s & 240) == 0x90)
                sounding[index] = true;
            if ((s & 240) == 0x80)
                sounding[index] = false;
            if (s == 0xfa || s == 0xfb)
                transportSent = true;
            if (s == 0xfc)
                transportSent = false;
            return v;
        }
    }
    void byte(uint8_t b, int64_t when = 0) noexcept {
        auto accept = [&](int v) {
            if (!incoming.push(v, session.load(), when))
                resetRequested = true;
        };
        if (b >= 0xf8) {
            if (b != 0xfe)
                accept(b);
        } else if (b & 128) {
            status = b < 0xf0 ? b : 0;
            data = -1;
        } else if (status) {
            const int kind = status & 0xf0;
            if (kind == 0xc0 || kind == 0xd0)
                accept(status | (int(b) << 8));
            else if (data == -1)
                data = b;
            else {
                accept(status | (data << 8) | (int(b) << 16));
                data = -1;
            }
        }
    }

    // Audio thread only below this line.
    void send(int s, int a = 0, int b = 0, int offset = 0) noexcept {
        if (!canSend)
            return;
        const auto when = blockTime ? blockTime + int64_t(offset * nsPerFrame) : 0;
        if (!outgoing.push(s | (a << 8) | (b << 16), audioSession, when))
            overflow = true;
        sent = true;
    }
    void endGraph() noexcept {
        if (sent)
            send(endPatch);
        sent = false;
        ++generation;
    }
    void beginBlock(int64_t time = 0, double nanosPerFrame = 0) noexcept {
        blockTime = time;
        nsPerFrame = nanosPerFrame;
        const auto id = session.load();
        const bool reset = resetRequested.load() && resetRequested.exchange(false);
        if (reset || id != audioSession) {
            if (reset)
                incoming.discard();
            audioSession = id;
            canSend = outputEnabled.load();
            for (auto& ch : channels)
                ch = Channel{};
            running = false;
            ticks = starts = 0;
            ++generation;
        }
        for (int i = 0; i < 64; ++i) {
            const int msg = incoming.pop(audioSession, time);
            if (!msg)
                break;
            const int s = msg & 255, a = (msg >> 8) & 127, b = (msg >> 16) & 127;
            if (s == 0xf8) {
                if (running && ticks % 96 == 0)
                    ++inputBars;
                ++ticks;
            }
            if (s == 0xfa) {
                ++starts;
                running = true;
                ticks = 0;
            }
            if (s == 0xfb)
                running = true;
            if (s == 0xfc)
                running = false;
            if (s == 0xff) {
                for (auto& ch : channels)
                    ch = Channel{};
                running = false;
                ticks = 0;
            }
            auto& ch = channels[s & 15];
            const int kind = s & 0xf0;
            if (kind == 0x90 && b) {
                ch.note = a;
                ch.velocity = b;
                ch.held[a] = uint8_t(b);
                ch.order[a] = ++ch.age;
            } else if (kind == 0x80 || kind == 0x90) {
                ch.held[a] = 0;
                if (a == ch.note) {
                    unsigned newest = 0;
                    for (int j = 0; j < 128; ++j)
                        if (ch.held[j] && ch.order[j] > newest) {
                            ch.note = j;
                            newest = ch.order[j];
                        }
                    ch.velocity = ch.held[ch.note];
                }
            } else if (kind == 0xb0) {
                ch.cc[a] = b;
                if (a == 120 || a == 123)
                    ch = Channel{};
                else if (a < 120)
                    controllers.push(msg, audioSession);
            } else if (kind == 0xd0)
                ch.pressure = a;
            else if (kind == 0xe0)
                ch.bend = a | (b << 7);
        }
    }

  private:
    static constexpr int endPatch = 1 << 24;
    std::atomic<unsigned> session{0};
    std::atomic<bool> resetRequested{false}, overflow{false}, outputEnabled{false};
    unsigned audioSession = 0;
    int64_t blockTime = 0;
    double nsPerFrame = 0;
    bool canSend = false, sent = false;
    int status = 0, data = -1;
    bool transportSent = false, releaseStop = false, sounding[2048]{};
    int releaseIndex = 2048, panicLeft = 0;
    void release(bool panic) noexcept {
        releaseStop = transportSent || panic;
        transportSent = false;
        releaseIndex = 0;
        panicLeft = panic ? 16 : 0;
    }
};
} // namespace patchcart
