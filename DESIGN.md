# PatchCart — Design & Architecture

PatchCart is an open-source (GPL-3.0-or-later) pixel-art modular synthesizer for Android handhelds, phones, tablets, and (long-term) Linux / Steam Deck. It shares the **Cartridge** visual language with Thor Tracker (`Px` integer-scaled whole-pixel canvas, 5×7 bitmap font, RPG frames, gold spatial snap cursor, Full/Basic juice tiers).

## Core Principles

1. **Eurorack Voltage Standard (`float32`, 48 kHz default):**
   - Audio: `±5.0 V` nominal (`10 Vpp`), soft-clip headroom to `±10.0 V`.
   - Pitch CV: `1.0 V/oct`, `0.0 V = C4` (`261.6256 Hz`).
   - Bipolar modulators (LFO/Noise/S&H): `±5.0 V`.
   - Unipolar modulators (Envelopes): `0.0 V .. +10.0 V`.
   - Gates / Triggers: `+10.0 V` high, `0.0 V` low (Schmitt input: rise `+2.0 V`, reset `+0.5 V`).
   - Audio-rate everywhere (no separate control-rate cables), classic monophonic cables, 1-to-N fanout, active summing on N-to-1 inputs.

2. **Portable C++20 Real-Time DSP (`dsp/`):**
   - Fixed 32-sample internal block (`0.67 ms` @ 48 kHz) for ARM NEON SIMD efficiency and cache locality.
   - Topological graph sort compiled off the audio thread and atomically swapped in.
   - Deliberate feedback loops allowed (1-block delay, FTZ/DAZ, `NaN`/Inf guard, `±15 V` rail saturation).
   - Lock-free parameter updates and double-buffered UI telemetry snapshots.
   - Android audio via NDK AAudio (`LOW_LATENCY`, `EXCLUSIVE` with fallback) + ADPF performance hints (API 33+).

3. **Decoupled Rack Model vs. Display Viewports (`core/`):**
   - A Patch contains 1..N Cases, each with 1..N 3U Rows growing arbitrarily wide horizontally (`∞` HP).
   - Each physical display (Top, Bottom, or Single) renders an independent `RackViewport` (`caseId`, `mode`, `cameraX`, `cameraY`, `zoomStep`), supporting Dual-Case/Dual-Skiff, two views of one giant rack, or Focus + Overview/Navigator modes.
   - `BUS·6` links signals seamlessly across displays, cases, or distant ends of a wide row.

4. **Shared Cartridge UI (`cartridge-ui/`):**
   - Isolated KMP Gradle module vendoring Thor Tracker's zero-allocation `Px` / `CartFont` / `Cart` primitives plus modular extensions (catenary cables, bipolar jack LEDs, `RackCamera`). Intended to be extracted into a shared library consumed by both PatchCart and Thor Tracker.

## Roadmap

- **Phase A (Prototype):** `VCO·1`, `VCF·1`, `ENV·1`, `LFO·1`, `SEQ·8`, `BUS·6`, `OUT·M` + Linux C++ test bench + Android Thor dual-display APK.
- **Phase B (Full v1 — 18 modules):** `VCO·2`, `VCF·2`, `VCA·2`, `ENV·2`, `FOLD·1`, `DLY·1`, `REV·1`, `CLK·D`, `UTIL·1`, `KEYS·1`, `REC·1` (stereo 24-bit WAV recorder).
- **Phase C (Multi-host):** Retroid Pocket Duo tuning, Steam Deck / Linux x64 SDL3 AppImage, shared `cartridge-ui` library extraction.
