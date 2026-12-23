// Small, device-free worker. The Python frontend owns JSON and WAV I/O.
#include "patchcart/engine.hpp"
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <iostream>
using namespace patchcart;

int main(int argc, char** argv) {
    int sr, mask;
    bool midi, stats;
    uint32_t seed;
    int64_t frames, dry;
    if (!(std::cin >> sr >> frames >> dry >> seed >> mask >> midi >> stats) || sr < 8000 || sr > 192000 ||
        frames <= 0 || dry < 0 || dry > frames)
        return 2;
    Engine engine(sr);
    float stems[DESK_CHANNELS][BLOCK_SIZE]{};
    engine.offline(seed, mask ? stems : nullptr, dry);
    if (midi)
        engine.midi.connect(true);
    char op;
    int a, b, c, d;
    float v;
    while (std::cin >> op && op != '!') {
        if (!(std::cin >> a >> b))
            return 2;
        if (op == 'm') {
            int source;
            if (!(std::cin >> source) || a <= 0 || a >= 0xfe00 ||
                engine.addModule(static_cast<ModuleType>(b), a) != a)
                return 3;
            if (source)
                engine.markSource(a);
        } else if (op == 'c') {
            if (!(std::cin >> c >> d) || engine.addCable(a, b, c, d) < 0)
                return 4;
        } else {
            if (!(std::cin >> v) || !std::isfinite(v))
                return 2;
            switch (op) {
            case 'p':
                engine.setParam(a, b, v);
                break;
            case 'a':
                engine.setCvAtten(a, b, v);
                break;
            case 'd':
                engine.setDeskChannelParam(a, b, v);
                break;
            case 'g':
                engine.setDeskMasterParam(b, v);
                break;
            default:
                return 2;
            }
        }
    }
    if (!std::cin)
        return 2;
    engine.commit();
    for (int i = 1; i < argc && i <= 2; ++i) {
        if (argv[i][0] && !engine.loadSample(argv[i], i == 2)) {
            std::cerr << "Cannot load WAV. Supply a 16- or 24-bit PCM file.\n";
            return 6;
        }
    }
    unsigned char pcm[BLOCK_SIZE * (DESK_CHANNELS + 2) * 3];
    const int64_t total = frames;
    double peak = 0, sumSquares = 0;
    unsigned long long clipped = 0;
    while (frames > 0) {
        float l[BLOCK_SIZE], r[BLOCK_SIZE];
        // Nonzero virtual epoch preserves sub-block timestamps in the MIDI port.
        const int64_t begin = total - frames;
        const int64_t now = midi ? 1 + begin * 1000000000LL / sr : 0;
        engine.processBlock(l, r, now);
        int n = static_cast<int>(std::min<int64_t>(frames, BLOCK_SIZE));
        int pos = 0;
        auto emit = [&](float x) {
            uint32_t q = static_cast<int32_t>(std::lround(std::clamp(x, -1.f, 1.f) * 8388607.f));
            for (int k = 0; k < 3; ++k)
                pcm[pos++] = (q >> (8 * k)) & 255;
        };
        for (int i = 0; i < n; ++i) {
            if (stats) {
                for (double x : {l[i], r[i]}) {
                    if (!std::isfinite(x)) return 8;
                    peak = std::max(peak, std::abs(x));
                    sumSquares += x * x;
                    clipped += std::abs(x) > 1;
                }
            }
            emit(l[i]);
            emit(r[i]);
        }
        for (int ch = 0; ch < DESK_CHANNELS; ++ch)
            if (mask & (1 << ch))
                for (int i = 0; i < n; ++i)
                    emit(stems[ch][i]);
        if (std::fwrite(pcm, 1, pos, stdout) != size_t(pos))
            return 5;
        if (midi) {
            // Optional packet after each block of PCM. Little-endian count, then
            // (sample offset, status, data1, data2) per note/controller message.
            unsigned char events[2 + 4 * 512];
            int count = 0;
            while (int msg = engine.midi.next()) {
                const int kind = msg & 0xf0;
                if (kind != 0x80 && kind != 0x90 && kind != 0xb0)
                    continue;
                if (!engine.midi.timestamp || count >= 512) {
                    std::cerr << "MIDI output queue overflow. Reduce the event rate.\n";
                    return 7;
                }
                int offset = int(std::lround((engine.midi.timestamp - now) * sr / 1e9));
                if (begin + offset >= dry || offset >= n)
                    continue;
                unsigned char* dst = events + 2 + count++ * 4;
                dst[0] = offset;
                for (int j = 0; j < 3; ++j)
                    dst[j + 1] = (msg >> (8 * j)) & 255;
            }
            events[0] = count & 255;
            events[1] = count >> 8;
            size_t bytes = 2 + count * 4;
            if (std::fwrite(events, 1, bytes, stdout) != bytes)
                return 5;
        }
        frames -= n;
    }
    if (stats && std::printf("%.12g %.12g %llu\n", peak, std::sqrt(sumSquares / (total * 2)), clipped) < 0)
        return 5;
    return std::fflush(stdout) == 0 ? 0 : 5;
}
