# PatchCart

> **Made with AI:** PatchCart is designed and directed by a human musician/developer and built extensively with AI coding assistants (C++ DSP, Kotlin Multiplatform UI, pixel-art module faceplates, tests, and documentation). Everything is open source under GPL-3.0-or-later so you can inspect, learn from, fork, or modify every line.

**PatchCart** is a pixel-art modular synthesizer for **Android handhelds, phones, tablets** (including dual-screen devices like the AYN Thor and Retroid Pocket Duo) and **Linux `x86_64` AppImage** (Bazzite, Steam Deck, Arch, Ubuntu) — built in the integer-scaled **Cartridge** visual language shared with [Thor Tracker](https://github.com/esko997/thortracker) via [cartridge-ui](https://github.com/esko997/cartridge-ui).

All **100 modules**, presets, and UI controls are **100% original and brand-clean** while speaking real Eurorack voltage conventions (`±5 V` audio, `1 V/oct` pitch, audio-rate modulation everywhere).

---

## Screenshots

| Rack + Bolted-On CV Expander Wing | Dedicated 16-Channel Mixing Desk (`DESK` / `F4`) |
| :---: | :---: |
| ![PatchCart Rack with CV Expander Wing](docs/screenshots/01-rack-cv-expander.png) | ![PatchCart 16-Channel Mixing Desk](docs/screenshots/02-mixing-desk.png) |
| **`STUDIO DESK JAM`** with `ACID·3` expanded to expose its 5 un-CV'd dials + per-jack bipolar attenuverters, live gold modulation rim dots, and live jack voltage probe. | **`DESK` Console View** with auto-labeled strips from `DSK·4`, 3-band EQ, punch comp, Aux A/B sends, vertical faders, glowing VU meters, and Master Bus Glue + 24-bit WAV recorder. |

| Wave 8 Spectral & Vocoder Lab | Annotated Blueprint Module Guide (`G`) |
| :---: | :---: |
| ![PatchCart Harmonic Vocoder Lab](docs/screenshots/03-harmonic-vocoder.png) | ![PatchCart Annotated Blueprint Module Guide](docs/screenshots/04-blueprint-guide.png) |
| **`HARMONIC VOCODER LAB`** featuring `HARM·8` interactive drawbars, `VOC·8` 8-band animated spectrum vocoder, `FLNG·1` Barberpole Phaser, and `MSEG·1` bouncing-ball envelope. | **Annotated Blueprint Guide** built into `+MOD`, `REPLACE`, and `EDIT` (or press `G`): 1:1 live faceplate with gold orthogonal callout leader lines to every knob, button, and jack. |

---

## Unique Features

- **100 Brand-Clean Modules, 5 Curated Live Presets & 5 Prebuilt Unpatched Systems:** Spanning classic analog oscillators/filters, West Coast wavefolders & LPGs, Phase-Distortion (`PD·1`) & Dual Thru-Zero Linear Phase-Modulation (`PHAS·2`) oscillators, physical modeling (`PLUK·1`, `RESO·3`, `COMB·1`), vintage-inspired esoteric drum machines (`POP·K`, `MTL·78`, `MINI·P`, `ZAP·1`, `CLNG·1`, `BONG·2`) + a **16-slice breakbeat chopper & live resampler (`BRK·8`)**, polymetric & generative sequencers (`GRID·8` w/ expandable `ALL 16` wide mode, `DUAL·8`, `CART·4`, `TURG·1`, `POLY·6`, `PROG·4`, `CHRD·3`, `MARK·1`, `CURV·8`), an **8-channel master clock-synced modulation engine (`OCTA·8`)**, a **6-in-1 analog utility toolbox (`TOOL·6`)**, dedicated S&H / VC frequency divider / 8-bit analog computer (`SH·2`, `FDIV·2`, `ALU·8`), deep VC FX (`RAIN·8`, `CLUD·1`, `GRAN·1`, `TAPE·3`, `VOC·8`, `DRIV·1`, `FLNG·1`), and an analog function computer (`FUNC·4`) + bouncing-ball envelope (`MSEG·1`). Organized in a clean 3-tab `PATCHES` browser: **`PRESETS (5)`** (all-killer-no-filler live showcases with pre-bound `MACR` macros), **`SYSTEMS (5)`** (curated unpatched jumping-off rigs: `STUDIO STARTER`, `SOLAR LAB II`, `WEST COAST LAB`, `JUNGLE BREAKS RIG`, `POLYRHYTHM STUDIO` + `+ NEW BLANK SKIFF`), and **`MY SAVES`**.
- **First-Run Welcome & 60-Second Interactive First Patch:** New users choose between instant music (`PLAY A LIVE PATCH`), a non-blocking **4-step spotlight guide** (`60s FIRST PATCH`) with pulsing gold jack beacons that auto-advances as you patch your first voice, or starting cleanly unpatched — replayable anytime in `CONF`.
- **Single-Screen Split View & Tactile Jack-Plug Juice:** Tablets and unfolded foldables (`smallestScreenWidth >= 560dp`) automatically open a vertical Rack + `MACR`/`DESK` **Split View** (`AUTO`/`ON`/`OFF` in `CONF`) with rotation/fold safety; subtle mechanical **3.5 mm jack-plug micro-click SFX** (`ON`/`OFF` in `CONF`, completely excluded from WAV recordings) makes patching feel physical.
- **Bolted-On CV Expander Wings (`L2+B` / Right-Click → Expand CV Wing):** Keep base module faceplates compact and readable, then bolt a right-hand CV Expander Wing onto any module to expose modulation jacks + **per-jack bipolar attenuverter dials (`-100%` to `+100%`, center `0%` notch)** for every un-CV'd continuous knob. Live modulation dances around the base knob's rim — and collapsing the wing keeps all patched CV cables alive on a compact right-edge `CV` anchor badge.
- **Dedicated 16-Channel Mixing Desk (`DESK` / `F4`) — Purely Additive:** Mix entirely in-rack (`MIX·4`, `VCA·4`, `DYN·2`, `OUT·M`, `REC·1`) whenever you want, *or* drop a compact **`DSK·4`** bridge into your rack to route up to 16 channels + shared stereo Aux A/B FX loops into a full console surface with auto-labeled strips, 3-band EQ, channel comp, Stereo-Link, Mute/Solo, vertical faders, glowing VU meters, Master Bus Glue Compressor, and built-in **24-bit stereo WAV recording**.
- **Module Folding (`28 px` Spine) & Studio Wide Mode (`EDIT` → Wide Mode):** Collapse finished utilities down to a 28 px vertical spine to reclaim rack space, OR expand 8 curated complex/visual modules (**`GRID·8`**, **`RAIN·8`**, **`JOY·1`**, **`BRK·8`**, **`HARM·8`**, **`VOC·8`**, **`CURV·8`**, **`SCOP·2`**) into roomy **Studio Wide Mode** faceplates with giant touch X/Y pads, direct 1-tap pattern/kit strips, fat finger-friendly drawbars, 8-stage draggable curve editors, and studio CRT scopes — all composing cleanly with Bolted-On CV Expander Wings.
- **Split-Pane Browser, Cross-Category Tags & Annotated Blueprint Guides:** Search or cycle 8 cross-category tags (`CLOCK`, `CHORD`, `PITCH`, `CHAOS`, `LOGIC`, `STEREO`, `WEST`, `MIX`) with **`L1 / R1`** on controller (or mouse click) inside `+MOD` / `REPLACE` with live 1:1 faceplate previews, or open any module's **Annotated Blueprint Guide** (`OVERVIEW` / `CONTROLS` / `JACKS`) with live callout leader lines.
- **Tactile Eurorack Ergonomics:**
  - **Cable Spotlight** dims unrelated patch cords when focusing a module, and **Live Jack Voltage Probe** reads exact live voltage (`[+3.8V]`, `[+10.0V HI]`) right in the footer.
  - **Zero-Latency `BUS·6` Inter-Display Rails:** 4 selectable banks (`A`–`D` = 24 summing rails) bridging multi-row skiffs and dual-screen handheld displays with zero extra latency.
  - **Performance Macro Switchboard (`MACR` / `F2`):** 8 live switchboard pads + 6 auto-relabeling **invertible** macro knobs (`INV`) + clickless ~3 ms Master Mute (`L3` / `M`).
  - **Config, Rack Justification & Touch-First Mode (`CONF`):** Set persisted default rack justification (`CENTER`, `LEFT`, or `RIGHT`), a thumb-friendly bottom **Touch Action Bar** (`+MOD`, `PATCH`, `EDIT`, `S1/2` Skiff Switcher, `MACR`, `DESK`, `CONF` — `AUTO` on touch-only phones/tablets, auto-hiding when a gamepad connects, or `ON`/`OFF`), tap-vs-swipe menu scrolling + category swiping, invisible forgiving touch hitboxes, and safe skiff-rail panning.
  - **Magnified Knob Loupe & Mechanical Haptics:** Adjusting any dial pops a smart-docked **2× Magnified Knob Loupe** in the opposite top corner (never under your thumb!) with live CV modulation dot, exact musical readout, and `FINE` / `NOTCH` badges (`ON`/`TOUCH`/`OFF` in `CONF`), backed by crisp mechanical `PRIMITIVE_CLICK`/`PRIMITIVE_THUD` haptic strength levels (`OFF`/`SOFT`/`CRISP`/`STRONG`).
  - **Drag-to-Reorder Modules & 2-Finger Edit:** Hold and drag any module's title bar on PC or touchscreen to reorder within a row or drop across 3U rows with a glowing gold insertion guide and full Undo/Redo; on touchscreen, a **2-finger stationary hold** over any module opens `EDIT` without fighting drags or pans.
  - **16 Musical Scales:** Full scale library (`Chromatic`, `Major`, `Natural Minor`, `Minor/Major Pentatonic`, `Dorian`, `Phrygian`, `Lydian`, `Mixolydian`, `Harmonic/Melodic Minor`, `Blues`, `Whole Tone`, `Hirajoshi`, `In Sen`, `Diminished`) across `QNT·2`, `CART·4`, `TURG·1`, `CHRD·3`, and `MARK·1`.
  - **Magnetic Concert-Pitch Detents & Auto-Tune:** Gentle haptic/rumble notches at `C4 (261.6 Hz)`, `A4 (440 Hz)`, and bipolar centers, plus one-tap concert auto-tuning in `EDIT`.
  - **Session Autosave, Patch Sharing & WAV Export:** Automatically saves and restores your active rack on pause/exit; share or import `.patchcart.json` patches via Android Share Sheet / file picker, type module searches & patch names with Android's soft keyboard, and export 24-bit WAV takes straight to **`Music/PatchCart/`** (`MediaStore`) or Share Sheet.
  - **Android Audio Armor:** Hardened AAudio recovery with Bluetooth/headphone route-change retries & `44.1 kHz` fallback, `AudioFocus` handling for phone calls, automatic headphone-unplug mute (`ACTION_AUDIO_BECOMING_NOISY`), and a 5 ms clickless preset-swap ramp.
  - **Unlimited Named User Patches** + 4 quick slots + full Undo/Redo + expandable **8×16 Wide Mode** on `GRID·8`.

---

## Module Categories (100 Total)

| Category | Highlights |
| :--- | :--- |
| **VOX (7)** | `PLUK·1` · `ACID·3` · `BELL·2` · `DRON·3` · `FORM·1` · `CHIP·4` · `RESO·3` |
| **DRUM (7)** | `POP·K` · `MTL·78` · `MINI·P` · `ZAP·1` · `CLNG·1` · `BONG·2` · `BRK·8` |
| **OSC (9)** | `VCO·1` · `VCO·2` (TZFM) · `CXO·1` · `ALIS·1` · `FDIV·2` · `WAVE·1` · `HARM·8` · `PD·1` · `PHAS·2` |
| **FILT (8)** | `VCF·1` (SVF) · `VCF·2` (Ladder) · `LPG·2` · `FFB·4` · `JUN·6` · `SK·20` · `SEM·12` · `DIO·18` |
| **ENV (6)** | `ENV·1` · `ENV·2` (ADSR) · `QAD·4` · `SLOP·2` · `FUNC·4` · `MSEG·1` |
| **MOD (10)** | `LFO·1` · `VCA·2` · `NOIS·1` · `PLL·1` · `WOBL·1` · `QUAD·L` · `CURV·8` · `CHAO·1` · `VCA·4` · `OCTA·8` |
| **FX (14)** | `DLY·1` · `FOLD·1` · `REV·1` · `PHS·1` · `COMB·1` · `CRSH·1` · `RAIN·8` · `CLUD·1` · `GRAN·1` · `TAPE·3` · `DYN·2` · `VOC·8` · `DRIV·1` · `FLNG·1` |
| **SEQ (11)** | `SEQ·8` · `CLK·D` · `EUCL·4` · `BRST·1` · `DUAL·8` · `GRID·8` · `CART·4` · `TURG·1` · `POLY·6` · `MARK·1` · `SWNG·4` |
| **CV (18)** | `UTIL·1` · `SW·4` · `QNT·2` · `SLW·2` · `ADD·P` · `SM·4` · `LFSR·1` · `COMP·1` · `POL·2` · `XFAD·2` · `BOOL·4` · `MTX·3` · `SHFT·4` · `PROG·4` · `CHRD·3` · `SH·2` · `ALU·8` · `TOOL·6` |
| **PLAY (10)** | `BUS·6` · `OUT·M` · `KEYS·1` · `REC·1` · `SCOP·2` · `MIC·1` · `MIX·4` · `JOY·1` · `TUN·1` · `DSK·4` |

---

## Architecture

- **`dsp/` (Portable C++17/C++20 DSP Engine):** Fixed 32-sample blocks (`0.67 ms` @ 48 kHz), active N-to-1 cable summing, lock-free topological plan swaps with deterministic 1-block feedback safety (`±15 V` clamp + FTZ/DAZ), zero-latency `BUS·6`, per-parameter CV Expander modulation (`1.5 kHz` control rate + bipolar attenuverters), dedicated 16-ch Mixing Desk DSP, procedural studio breakbeat bank + live resampler (`BRK·8`), lock-free SPSC mic ring, and SPSC 24-bit stereo WAV tape recorder. Zero heap allocations or locks on the real-time audio thread.
- **`core/` (Kotlin Multiplatform `commonMain`):** Shared across Android JVM and Linux `x86_64` Kotlin/Native — decoupled Rack model (`PatchDocument` + `DeskState`) vs. independent Display Viewports (`RACK`, `PERFORM`/`MACR`, `DESK`, `OVERVIEW`), fixed Eurorack 3U row height (`228 px`), spatial snap navigation, 100 bespoke faceplates, guides, tuning helpers, and JSON serialization.
- **`app/` (Android):** `minSdk 28` / `compileSdk 35`, NDK AAudio (`LOW_LATENCY` / `EXCLUSIVE` fallback) + dynamic ADPF scheduler hints + optional mic capture + dual-display `Presentation` host.
- **`desktop/` (Linux `x86_64` AppImage):** Kotlin/Native `linuxX64` + bundled SDL3 (`3.2.18`) audio/video/gamepad host, built cleanly in CI for broad distro compatibility (Bazzite, SteamOS, Arch, Fedora, Ubuntu).

---

## Controls Quick Reference

### Desktop (Mouse + Keyboard)
- **Left-drag dial / fader:** Adjust value (hold **`Shift`** or slide mouse sideways for fine tune; **double-click** resets to default).
- **Drag jack → jack** (or click → click): Patch cable. **Right-click** plugged jack to unplug; **Right-click** any mode button for a full value picker; **Right-click** any module faceplate for **Edit / Fold / Expand CV Wing / Replace / Blueprint Guide**.
- **Middle-drag / Space+drag / Wheel:** Pan & scroll wide racks.
- **Hotkeys:** `A` (`+MOD`) · `O` (`PATCHES`) · `E` (`EDIT`) · `G` (`BLUEPRINT GUIDE`) · `F` (Module Jump) · `F2` (`MACR`) · `F3` (Split-Screen Dual View) · `F4` (`DESK` Mixing Console) · `M` (Master Mute) · `C` (Cable visibility) · `Z` (Integer Zoom) · `Tab` (Switch Screen/Skiff) · `F1` / `?` (Help).

### Handheld / Gamepad & Touch
- **Touch:** Drag dials vertically (slide sideways = fine); double-tap dial to reset; drag jack-to-jack; long-press jack to unplug; long-press mode button for Value Picker; long-press module title to Edit/Expand/Fold; 2-finger drag to pan; 2-finger pinch for integer zoom; 3-finger hold for gestures overlay.
- **Gamepad:** `D-pad` spatial snap cursor (`Hold B + D-pad` jumps module-to-module) · `Hold A + Left Stick` rotary knob turn (`L2` fine) · `Hold A` on mode button opens Value Picker · `A` plug/toggle · `B` cancel/unplug · `X` cycle cables · `Y` cycle zoom · `Select` cycle `RACK / MACR / DESK` · `L2+B` Edit Module (Fold / Expand CV Wing / Guide / Auto-Tune) · `L2+↑` Master Mute · `L2+↓` Module Finder · `L2+→ / ←` Follow Cable / Jump Back.

---

## Building & Testing

```bash
# 1. Native C++ DSP unit tests & 61-module real-time benchmark
cmake -S dsp -B dsp/build -DPATCHCART_BUILD_TESTS=ON
cmake --build dsp/build -j
./dsp/build/patchcart_dsp_test

# 2. Core KMP unit tests, R8 Beta APK & Play Store Release AAB
./gradlew :core:jvmTest :app:assembleBeta :app:bundleRelease
```

Linux `x86_64` AppImages are built automatically by GitHub Actions (`.github/workflows/ci.yml`, `linux-appimage` job) with bundled SDL3 and headless smoke verification.

---

## Privacy & Play Store Compliance

PatchCart is 100% offline with zero telemetry, zero ads, and no `INTERNET` permission. See [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) and [docs/PLAY_STORE_CHECKLIST.md](docs/PLAY_STORE_CHECKLIST.md).

---

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
