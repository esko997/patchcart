#include "patchcart/engine.hpp"
#include "patchcart/live.hpp"
#include <array>
#include <chrono>
#include <cmath>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <stdexcept>
#include <thread>
using namespace patchcart;
namespace fs = std::filesystem;
using namespace std::chrono_literals;
#define CHECK(expr)                                                                                          \
    do {                                                                                                     \
        if (!(expr))                                                                                         \
            throw std::runtime_error(#expr);                                                                 \
    } while (false)

namespace {
struct Lab {
    float in[MAX_PORTS][BLOCK_SIZE]{}, out[MAX_PORTS][BLOCK_SIZE]{};
    ProcessContext c{};
    MidiPort midi{};
    Lab() {
        c.midi = &midi;
        midi.connect(true);
        midi.beginBlock();
        for (int i = 0; i < MAX_PORTS; ++i) {
            c.inputs[i] = in[i];
            c.outputs[i] = out[i];
        }
    }
    void input(int j, float value) {
        c.inputConnected[j] = true;
        std::fill_n(in[j], BLOCK_SIZE, value);
    }
    void message(std::initializer_list<uint8_t> packet) {
        for (auto b : packet)
            midi.byte(b);
        midi.beginBlock();
    }
};
template <class F> void waitUntil(F test) {
    for (int i = 0; i < 1000; ++i) {
        if (test())
            return;
        std::this_thread::sleep_for(2ms);
    }
    throw std::runtime_error("I/O timed out");
}
void testMidi() {
    Lab lab;
    auto rx = createModule(1, ModuleType::MIDI_IN);
    auto tx = createModule(2, ModuleType::MIDI_SEND);
    lab.message({0x90, 60, 100, 72, 0xf8, 80, 0xb0, 74, 127});
    rx->process(lab.c);
    CHECK(lab.out[0][0] == 1 && lab.out[1][0] == 10 && lab.out[5][0] == 10);
    CHECK(lab.midi.ticks == 1);
    CHECK(lab.midi.nextCC() == (0xb0 | (74 << 8) | (127 << 16)));
    lab.message({0x90, 72, 0});
    rx->process(lab.c);
    CHECK(lab.out[0][0] == 0 && lab.out[1][0] == 10);
    CHECK(std::abs(lab.out[2][0] - 1000.f / 127) < .0001f);
    lab.message({0x80, 60, 0});
    rx->process(lab.c);
    CHECK(lab.out[1][0] == 0);
    lab.input(0, 1);
    lab.input(1, 10);
    lab.input(2, 10);
    lab.input(3, 10);
    tx->process(lab.c);
    CHECK(lab.midi.next() == (0x90 | (72 << 8) | (127 << 16)));
    CHECK(lab.midi.next() == (0xb0 | (1 << 8) | (127 << 16)));
    tx->process(lab.c);
    CHECK(!lab.midi.next());
    lab.input(1, 0);
    tx->process(lab.c);
    CHECK(lab.midi.next() == (0x80 | (72 << 8)));
    lab.midi.disconnect(true);
    CHECK(lab.midi.next() == 0xfc);
    for (int i = 15; i >= 0; --i)
        CHECK(lab.midi.next() == (0xb0 | i | (123 << 8)));
    lab.midi.connect(true);
    lab.midi.beginBlock();
    auto clock = createModule(3, ModuleType::MIDI_SYNC);
    lab.input(0, 0);
    lab.message({0xfa, 0xf8});
    clock->process(lab.c);
    CHECK(lab.out[0][0] == 10 && lab.out[1][0] == 10 && lab.out[2][0] == 10);
    CHECK(lab.midi.inputBars.load() == 1);
    for (int i = 0; i < 95; ++i)
        lab.message({0xf8});
    CHECK(lab.midi.inputBars.load() == 1);
    lab.message({0xf8});
    CHECK(lab.midi.inputBars.load() == 2);
    lab.message({0xfc});
    clock->process(lab.c);
    CHECK(lab.out[1][0] == 0);
    lab.input(0, 10);
    clock->setParam(2, 1);
    for (int i = 0; i < 1500; ++i)
        clock->process(lab.c);
    CHECK(lab.midi.next() == 0xfa);
    int ticks = 0;
    while (lab.midi.next() == 0xf8)
        ++ticks;
    CHECK(ticks == 48);
    lab.midi.endGraph();
    CHECK(lab.midi.next() == 0xfc);
    CHECK(!lab.midi.next());
    lab.midi.send(0x92, 62, 98);
    CHECK(lab.midi.next() == (0x92 | (62 << 8) | (98 << 16)));
    lab.midi.endGraph();
    CHECK(lab.midi.next() == (0x82 | (62 << 8)));
    CHECK(!lab.midi.next());
    lab.midi.byte(0x90, 100);
    lab.midi.byte(62, 100);
    lab.midi.byte(98, 100);
    lab.midi.beginBlock(99);
    CHECK(lab.midi.channels[0].velocity == 0);
    lab.midi.beginBlock(101, 20000);
    CHECK(lab.midi.channels[0].velocity == 98);
    lab.midi.send(0xf8, 0, 0, 4);
    CHECK(lab.midi.next() == 0xf8 && lab.midi.timestamp == 80101);
    lab.midi.disconnect();
    lab.midi.beginBlock();
    CHECK(lab.midi.channels[0].velocity == 0);
    lab.midi.send(0x93, 60, 90);
    lab.midi.connect(true);
    lab.midi.beginBlock();
    CHECK(!lab.midi.next());
    for (int i = 0; i < 600; ++i)
        lab.midi.send(0x92, 62, 98);
    CHECK(lab.midi.next() == 0xfc);
    for (int i = 0; i < 16; ++i)
        CHECK((lab.midi.next() & 240) == 0xb0);
    CHECK(!lab.midi.next());

    // A port may disappear before draining all release messages. Never
    // deliver its pending note-offs, stop, or panic to a different device.
    lab.midi.connect(false);
    lab.midi.disconnect(true);
    lab.midi.connect(true);
    lab.midi.beginBlock();
    CHECK(!lab.midi.next());
    lab.midi.send(0x93, 64, 112);
    CHECK(lab.midi.next() == (0x93 | (64 << 8) | (112 << 16)));
    lab.midi.disconnect(true);
    CHECK(lab.midi.next() == 0xfc);
    lab.midi.connect(true);
    lab.midi.beginBlock();
    CHECK(!lab.midi.next());
    lab.midi.disconnect();
    CHECK(!lab.midi.next());
}
void testPatchLifecycle() {
    Engine e;
    e.midi.connect(true);
    const auto source = e.addModule(ModuleType::CV_CALC);
    const auto send = e.addModule(ModuleType::MIDI_SEND);
    e.setParam(source, 4, 1); // constant 5V gate
    e.addCable(source, 0, send, 1);
    e.commit();
    float l[32], r[32];
    e.processBlock(l, r);
    CHECK(e.midi.next() == (0x90 | (60 << 8) | (100 << 16)));
    e.removeModule(send);
    e.commit();
    e.processBlock(l, r);
    CHECK(e.midi.next() == (0x80 | (60 << 8)));
    CHECK(!e.midi.next());

    e.clearPatch();
    const auto trigger = e.addModule(ModuleType::CV_SCENE, 2049);
    e.setParam(trigger, 1, 1);
    e.commit();
    for (int i = 0; i < 16; ++i)
        e.processBlock(l, r);
    auto t = e.readTelemetry();
    CHECK(t.moduleCount == 1 && t.modules[0].moduleId == 2049);
    CHECK(t.modules[0].outPeak[1] == 10); // 2 ms pulse ended before publication
    for (int i = 0; i < 8; ++i)
        e.processBlock(l, r);
    CHECK(e.readTelemetry().modules[0].outPeak[1] == 0);
    float packed[Engine::TELEMETRY_FLOATS];
    CHECK(e.packTelemetry(packed, Engine::TELEMETRY_FLOATS) == 259);
    CHECK(packed[3] == 1 && packed[220] == 2049 && packed[257] == 0);
    CHECK(e.packTelemetry(packed, 220) == 0);
}
void testPerformance() {
    Lab l;
    SampleBank half;
    half.rate = 24000;
    half.audio = {{{0.f, 1.f}}, {{1.f, 0.f}}};
    auto sample = createModule(10, ModuleType::FX_SAMPLE);
    l.c.bank = &half;
    sample->setParam(3, 1);
    sample->process(l.c);
    CHECK(l.out[0][0] == 0 && l.out[0][1] == 2.5f && l.out[0][2] == 5.f && l.out[0][3] == 2.5f);
    auto move = createModule(1, ModuleType::MOD_MOVE);
    move->reset(48000);
    l.input(0, 3);
    l.input(4, 10);
    move->process(l.c);
    l.input(0, -2);
    move->process(l.c);
    l.input(4, 0);
    move->process(l.c);
    CHECK(l.out[0][0] == 3);
    move->process(l.c);
    CHECK(l.out[0][0] == -2);
    auto calc = createModule(2, ModuleType::CV_CALC);
    l.input(1, 5);
    l.input(2, 2);
    l.input(3, 0);
    calc->process(l.c);
    CHECK(l.out[0][0] == 5 && l.out[1][0] == -5);
    auto scene = createModule(3, ModuleType::CV_SCENE);
    l.input(1, 0);
    l.input(2, 10);
    l.input(3, 10);
    scene->process(l.c);
    CHECK(l.midi.sceneRequest.exchange(0) == 8);
    scene->process(l.c);
    CHECK(l.midi.sceneRequest.exchange(0) == 0);
}
void testTakes(const fs::path& dir) {
    const auto original = dir / "patchcart_take_001.wav";
    std::ofstream(original) << "existing";
    float l[32], r[32];
    for (int rec = 0; rec < 3; ++rec) {
        Engine e(44100);
        e.setRecordingDir(dir.string());
        if (rec)
            e.addModule(ModuleType::REC_WAV);
        if (rec == 2)
            e.addModule(ModuleType::REC_WAV);
        e.commit();
        e.setDeskMasterParam(4, 1);
        for (int i = 0; i < 100; ++i)
            e.processBlock(l, r);
        e.setDeskMasterParam(4, 0);
        e.processBlock(l, r);
        waitUntil([&] { return !e.lastSavedWavPath().empty(); });
        CHECK(e.recorderStatus() == rec + 2);
        CHECK(fs::file_size(e.lastSavedWavPath()) == 44 + 3200 * 6);
    }
    CHECK(fs::file_size(original) == 8);
    std::fill_n(l, 32, .5f);
    std::fill_n(r, 32, -.25f);
    std::string file;
    {
        WavRecorder w;
        w.setOutputDirectory(dir.string());
        w.setSampleRate(44100);
        w.select(7, true);
        for (int i = 0; i < 100; ++i) {
            w.pushBlock(7, l, r, 32);
            w.pushBlock(8, r, l, 32);
        }
        w.stop();
        waitUntil([&] { return w.status() > 0; });
        file = w.lastSavedPath();
        CHECK(fs::file_size(file) == 44 + 3200 * 6);
    }
    SampleBank bank;
    CHECK(bank.load(file.c_str()));
    CHECK(bank.rate == 44100 && bank.audio.size() == 3200);
    CHECK(std::abs(bank.audio[0][0] - .5f) < 1e-5 && std::abs(bank.audio[0][1] + .25f) < 1e-5);
    Lab lab;
    lab.c.bank = &bank;
    lab.input(0, 10);
    auto sampler = createModule(1, ModuleType::FX_SAMPLE);
    sampler->process(lab.c);
    CHECK(std::abs(lab.out[0][0] - 2.5f) < .001);
    lab.input(0, 0);
    auto grain = createModule(2, ModuleType::FX_GRAIN);
    for (int i = 0; i < 80; ++i)
        grain->process(lab.c);
    CHECK(lab.out[0][0] > 0 && lab.out[1][0] < 0);
    auto ir = createModule(3, ModuleType::FX_IR);
    ir->setParam(0, 1);
    ir->setParam(1, 0);
    lab.input(0, 1);
    ir->process(lab.c);
    CHECK(lab.out[0][0] == 1); // a sampler WAV is not an impulse
    lab.c.impulse = &bank;
    ir->process(lab.c);
    CHECK(std::abs(lab.out[0][0] - .5f) < .001);
    TakePlayer player;
    float info[TakePlayer::infoSize]{};
    auto name = fs::path(file).filename().string();
    player.command(dir.string(), name, TakePlayer::Inspect, 0, 100, 44100);
    waitUntil([&] {
        player.poll(info);
        return info[0] == 1;
    });
    CHECK(info[2] > .49f);
    player.command(dir.string(), name, TakePlayer::Loop, 0, 100, 44100);
    float buf[64]{};
    waitUntil([&] {
        player.mix(buf, 32, 1);
        return buf[0] > .49f && buf[1] < -.24f;
    });
    player.poll(info);
    CHECK(info[82] > 0.f && info[82] < 1.f);
    player.command(dir.string(), name, TakePlayer::Trim, 25, 75, 44100);
    waitUntil([&] {
        player.poll(info);
        return info[0] == 3;
    });
    CHECK(fs::file_size(dir / "patchcart_take_005_25-75.wav") == 44 + 1600 * 6);
    CHECK(fs::file_size(file) == 44 + 3200 * 6);
    WavRecorder bad;
    bad.setOutputDirectory((dir / "missing").string());
    bad.select(7, true);
    bad.pushBlock(7, l, r, 32);
    bad.stop();
    waitUntil([&] { return bad.status() == -1; });
    CHECK(bad.lastSavedPath().empty());
    bad.setOutputDirectory(dir.string());
    bad.select(7, true);
    bad.pushBlock(7, l, r, 32);
    bad.stop();
    waitUntil([&] { return bad.status() > 0; });
    CHECK(fs::file_size(bad.lastSavedPath()) == 44 + 32 * 6);

    // Two short gates in a single audio callback. Shutdown must drain the tail.
    fs::create_directory(dir / "short");
    {
        WavRecorder gate;
        gate.setOutputDirectory((dir / "short").string());
        auto rec = createModule(19, ModuleType::REC_WAV);
        Lab g;
        g.c.recorder = &gate;
        g.input(2, 0);
        for (int i : {1, 2, 3, 20, 21})
            g.in[2][i] = 8;
        gate.beginBlock();
        rec->process(g.c);
        gate.endBlock();
    }
    CHECK(fs::file_size(dir / "short" / "patchcart_take_001.wav") == 44 + 3 * 6);
    CHECK(fs::file_size(dir / "short" / "patchcart_take_002.wav") == 44 + 2 * 6);
    for (auto& f : fs::recursive_directory_iterator(dir))
        CHECK(f.path().extension() != ".part");
}
// Only edges inside a cycle need feedback delay. The B -> C cable
// must arrive in this block even if the C/D loop has the lowest IDs.
void testChainedCycles() {
    float reference = 0.f;
    for (bool downstreamFirst : {false, true}) {
        Engine e;
        int a = e.addModule(ModuleType::ADD_PREC, downstreamFirst ? 3 : 1);
        int b = e.addModule(ModuleType::ADD_PREC, downstreamFirst ? 4 : 2);
        int c = e.addModule(ModuleType::ADD_PREC, downstreamFirst ? 1 : 3);
        int d = e.addModule(ModuleType::ADD_PREC, downstreamFirst ? 2 : 4);
        int out = e.addModule(ModuleType::OUT_MASTER, 5);
        e.setParam(a, 0, 1);
        e.setParam(out, 0, 1);
        e.addCable(a, 0, b, 0);
        e.addCable(b, 1, a, 0);
        e.addCable(b, 0, c, 0);
        e.addCable(c, 0, d, 0);
        e.addCable(d, 1, c, 1);
        e.addCable(d, 0, out, 0);
        e.commit();
        float left[BLOCK_SIZE], right[BLOCK_SIZE];
        e.processBlock(left, right);
        if (downstreamFirst) {
            CHECK(left[0] == reference);
        } else {
            CHECK(left[0] > 0.f);
            reference = left[0];
        }
    }
}

void testConcurrentPlans() {
    Engine e;
    std::atomic<bool> done{false};
    std::thread audio([&] {
        float buf[514];
        while (!done.load())
            e.render(buf, 257);
    });
    for (int i = 0; i < 500; ++i) {
        e.clearPatch();
        int id = e.addModule(ModuleType::ADD_PREC);
        int out = e.addModule(ModuleType::OUT_MASTER);
        e.addCable(id, 0, out, 0);
        e.commit();
        e.readTelemetry();
    }
    done = true;
    audio.join();
}
} // namespace
int main() {
    auto dir =
        fs::temp_directory_path() /
        ("patchcart-live-" + std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()));
    CHECK(fs::create_directory(dir));
    testMidi();
    testPatchLifecycle();
    testPerformance();
    testTakes(dir);
    testChainedCycles();
    testConcurrentPlans();
    fs::remove_all(dir);
    std::cout << "[PASS] MIDI, scenes, automation, WAV ownership, sample bank, trim, preview and concurrent "
                 "plans\n";
}
