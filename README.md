# PatchCart

> **Made with AI:** PatchCart is designed and directed by a human musician/developer and built extensively with AI coding assistants. Everything is open source under GPL-3.0-or-later.

A 122-module pixel-art Eurorack synthesizer for **Android** (phones, tablets, foldables, dual-screen handhelds) and **Linux `x86_64` AppImage**, built on [cartridge-ui](https://github.com/esko997/cartridge-ui) with a pure C++20 DSP engine (`±5 V` audio, `1 V/oct` pitch, audio-rate modulation everywhere, 100% offline).

- **Docs & Quick Start Guide:** [esko997.github.io/patchcart](https://esko997.github.io/patchcart/)
- [Download PatchCart](https://github.com/esko997/patchcart/releases/latest) for Android (APK) or Linux `x86_64` (AppImage or standalone CLI).

---

## Gamepad navigation in v1.3.1

The first D-pad press now moves the selection on Android. The cursor stays on visible controls as you move between the toolbar, rack and lower screen.

- To build a patch from scratch, press **Start**, choose **Systems → + New Blank Skiff** and press **A**. Press **A** again to add a module.
- On dual screens, **R3** moves focus between screens and **Select** changes the lower screen's view.
- In Patches, press **X** for the transfer tools. Choose one with **Left** or **Right**, then press **A** to use it or **B** to return to the list.

## Live performance and offline rendering

[Follow the guide](docs/LIVE.md) to play your first set, connect a MIDI instrument or render a patch from the terminal.

- Play **Rack Pilot** locally, or send its notes, clock and modulation to a MIDI instrument. **Six Sends** is a silent six-macro controller for an external rig.
- Store eight scenes, fade between macro positions, recall Desk mutes on the next bar and learn incoming CCs. The taller performance layout adds six touch faders.
- Preview and trim takes, recall their source patches, or load a recording into **Take Bloom** to play it as a loop and a moving cloud of grains. The rack adds MIDI, sync, note and CC output, motion recording, sampling, granular playback, scene selection, convolution and CV arithmetic.
- Inspect JSON patches and render 24-bit stereo WAV, Desk stems and MIDI files without opening an audio device.

## Screenshots

| Six Sends performance scenes | Take Library |
| :---: | :---: |
| ![Six macro controls mapped to CC20–25](docs/screenshots/05-six-sends.png) | ![Take preview with waveform and trim points](docs/screenshots/06-take-library.png) |

| Rack + CV Expander Wing | 16-Channel Mixing Desk (`DESK` / `F4`) |
| :---: | :---: |
| ![Rack with CV Expander Wing](docs/screenshots/01-rack-cv-expander.png) | ![16-Channel Mixing Desk](docs/screenshots/02-mixing-desk.png) |

| Spectral & Vocoder Modules | Annotated Blueprint Guide (`G`) |
| :---: | :---: |
| ![Harmonic Vocoder Lab](docs/screenshots/03-harmonic-vocoder.png) | ![Annotated Blueprint Module Guide](docs/screenshots/04-blueprint-guide.png) |

---

## Highlights

- **122 Brand-Clean Modules:** Analog/TZFM/PD/TZPM/quad/wavetable/drawbar/centroid/dual-ring oscillators (`RING·2`), vintage OTA (`OTA·2`) & diode/ladder filters, overdriving analog mixer (`CP3·3`), 4-corner vector morph pad (`MRPH·4`), 4-lane probability & scene sequencer (`PROB·4`), dual-playhead `LANE·8`, 16-slice breakbeat chopper (`BRK·8`), 4-track varispeed looper (`LOOP·4`), stage pulse-count (`STAG·8`) & stochastic dice (`DICE·1`) sequencers, 4-voice chord voice-leading (`VOIC·4`), pitch-to-CV extractor (`ESP·1`), 16 musical scales, and deep VC FX.
- **Bolted-On CV Expander Wings & Universal Modulation Dots:** Expose modulation jacks + per-jack bipolar attenuverters for un-CV'd knobs from `EDIT` while keeping default faceplates compact; every CV-modulated knob across all 122 modules shows a live yellow rim dot.
- **Studio Wide Mode, Folding & `ORGN` Auto-Organizer:** Fold utilities to `28 px` spines, expand 14 flagship modules (`LANE·8`, `GRID·8`, `STAG·8`, `DICE·1`, `LOOP·4`, `MRPH·4`, `PROB·4`, `RAIN·8`, `JOY·1`, `BRK·8`, `HARM·8`, `VOC·8`, `CURV·8`, `SCOP·2`) into wide studio layouts with dedicated Wide Blueprint Guides (`G` / `X`), or tap `ORGN` to auto-arrange racks for shortest cables (undoable).
- **Dedicated 16-Ch Mixing Desk (`DESK`):** Drop `DSK·4` into any rack for console EQ, comp, Aux A/B FX loops, Master Bus Glue, and 24-bit WAV recording.
- **Built for Touch, Gamepads & Desktop:** 2× Magnified Knob Loupe, thumb `PAN` mode, top-bar `LCK` lock, edge auto-panning cables, dual-screen & tablet Split View, and built-in Blueprint Guides (`G`).
- **Offline & Self-Contained:** Autosave/restore, ultra-compact `PC1:` clipboard share codes + `.patchcart.json` export/import, WAV export (`Music/PatchCart/` on Android, `~/.local/share/PatchCart/takes/` on Linux), zero telemetry, no `INTERNET` permission.

---

## Building & Testing

```bash
# Native C++20 DSP tests & benchmarks
git submodule update --init --recursive
cmake -S dsp -B dsp/build -DPATCHCART_BUILD_TESTS=ON
cmake --build dsp/build --parallel 2
(cd dsp/build && ctest --output-on-failure)
python3 cli/test_render.py
cli/patchcart render cli/examples/rack-pilot.patchcart.json --duration 8 --midi pilot.mid -o pilot.wav

# Side-by-side Android preview, debug key and separate application ID
./gradlew -PlivePreview :app:assembleBeta

# Core KMP tests, R8 Android Beta APK & Play Release AAB
./gradlew :core:jvmTest :app:assembleBeta :app:bundleRelease
```

Linux `x86_64` AppImages are built & smoke-tested in [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

---

## Privacy & License

100% offline, zero data collection — see [Privacy Policy](docs/PRIVACY_POLICY.md) ([web](https://esko997.github.io/patchcart/privacy.html)) and [Play Store Checklist](docs/PLAY_STORE_CHECKLIST.md).  
Licensed under **GPL-3.0-or-later** ([LICENSE](LICENSE)).
