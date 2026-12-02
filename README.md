# PatchCart

A pixel-art modular synthesizer for Android handhelds, phones, tablets, and (planned) Linux/Steam Deck—built in the **Cartridge** visual language shared with [Thor Tracker](https://github.com/esko997/thortracker).

## Highlights

- **Eurorack Voltage Standard (`±5 V` audio, `1 V/oct` pitch, audio-rate modulation everywhere):** Classic monophonic cables with active N-to-1 input summing and deliberate 1-block feedback safety (`±15 V` rail clamp).
- **Portable C++20 DSP Engine (`dsp/`):** Fixed 32-sample block processing (`0.67 ms` @ 48 kHz), lock-free topological graph swaps, NDK AAudio (`LOW_LATENCY`) + ADPF hints on Android, and a headless Linux unit-test/benchmark suite.
- **Dual-Display & Inter-Display Bus (`BUS·6`):** Decoupled Rack Cases/Rows and Display Viewports supporting dual-screen handhelds (AYN Thor, Retroid Pocket Duo) as well as single-screen devices, with `BUS·6` bridging displays at zero extra latency.
- **Cartridge Pixel-Art UI (`cartridge-ui/`, `core/`):** Integer-scaled whole-pixel rendering (`Px`, 5×7 bitmap font, zoom steps for wide racks), touch + spatial D-pad snap-cursor controls.

## Phase A Prototype Modules

`VCO·1` · `VCF·1` · `ENV·1` · `LFO·1` · `SEQ·8` · `BUS·6` · `OUT·M`

See [DESIGN.md](DESIGN.md) for the voltage spec, architecture, and 18-module v1 roadmap.

## Controls (Android / Gamepad)

- **Touch:** Drag dials vertically; drag jack-to-jack (or tap jack → tap jack) to patch; drag empty rail to pan.
- **Controller:** `D-pad` spatial snap cursor · `A` + `D-pad` turn dial (`L2` fine) · `A` on jack pick up / plug · `B` cancel / unplug · `X` cycle cables (`Full` / `Dim` / `Hide`) · `Y` cycle zoom · `L1`/`R1` switch display/skiff · `Select` toggle bottom Overview mode · `Start` reset patch.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
