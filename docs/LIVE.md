# PatchCart Live

[PatchCart v1.3.1](https://github.com/esko997/patchcart/releases/tag/v1.3.1) includes 122 modules. Choose **Rack Pilot** to hear a patch right away, **Six Sends** to control an instrument or **Take Bloom** to play a recording.

The Android APK updates v1.2.0 and v1.3.0 in place. If you used the separate **PatchCart Live** preview (`org.patchcart.live`), export your patches and recordings from that app before removing it. Its library and autosave stay separate from PatchCart (`org.patchcart`).

## Play a first set

1. Open **PATCH**, scroll to **RACK PILOT** and load it. Leave MIDI disconnected. Listen for the acid voice and open **MACR**. Try S1, S4 and S8. The first six macros shape the voice and its level.
2. Tap the time value to change the fade between 0, 250, 500, 1000, 2000 and 4000 ms. The **1–4 / 5–8** button switches banks. **PADS** returns to the original switchboard, and **SCENES** brings back the scene controls.
3. Turn a knob or drag vertically on a fader. Faders appear when the screen is tall enough. Touching picks up the current value. A manual change or incoming learned CC takes over that lane for the rest of the fade.
4. **SAVE S…** stores the six macro positions and the mute states of all 16 Desk strips. Saving replaces the selected scene. Undo can restore the previous one. Use M1–M6 and DESK to choose what recalls. Lit means included. Playback continues through scene changes with sequencer position and effect history intact. Desk mutes change at the start of the fade.
5. Save the patch to keep scene edits. JSON and new share codes carry the scenes. The app still reads older `PC1:` codes. Codes needing scene data, stable execution order or more than 31 bindings per macro use an extended format. Use this build at both ends for those patches.

**Timing.** Tap **NOW** for MIDI timing, then tap again to cycle through local tempos. MIDI mode waits for incoming transport and a clock tick on a 4/4 boundary. Send Start and 24 clock ticks per quarter note. Start realigns bar one, Stop pauses counting, and Continue resumes. Local tempo uses its own timer. **RST** sets bar one and launches a waiting scene immediately. Changing timing cancels a queued launch. **WAIT** on the pad means the change is pending. The panel applies fades on display updates, so allow for display and device latency.

## Connect an instrument

**Before selecting OUT**, choose a patch and check its settings. An open output can immediately send the current controllers, clock or notes. Patches never choose a physical port. Loading another patch while connected keeps the selected port. Avoid routing a device's MIDI echo back to its input. Use a single clock source.

- **Android** — Attach a MIDI device via a USB host connection or select an available Android MIDI service. Scroll down in **CONF**, tap **MIDI**, then choose the input that plays PatchCart and the output that controls the instrument. Choose **Off** for either unused direction. Leaving the app or losing audio focus disconnects MIDI. Reconnect explicitly.
- **Linux** — **CONF → MIDI** toggles the ALSA raw MIDI port. With `libasound.so.2` and ALSA sequencer support the default name is `virtual`. Use `aconnect -l` to see routable ports. For a specific duplex port, find its address with `amidi -l` and launch with `PATCHCART_MIDI=hw:2,0,0`. Setting `PATCHCART_MIDI_IN` or `PATCHCART_MIDI_OUT` overrides the duplex setting. Supply only the direction you want, or set both to use two different ports.
- **CC learn** — With an input connected, open the scene deck, tap the **CC** button below a macro, then move an external control. The mapping includes its MIDI channel. Tap the learn button twice to clear. These mappings are local preferences shared across patches. The CC label under a macro is its learned input. The macro name above it can describe an entirely different output.
- **Stop** — **MUTE** silences local audio. **PANIC** on the performance strip or in **CONF** requests a MIDI Stop, held-note releases and All Notes Off on all 16 channels, then disconnects. This can also stop other voices sharing a destination. Ordinary disconnect releases PatchCart's own notes and clock while the port is available.

### Two starting patches for MIDI

| Patch | What leaves channel 1 | What you hear locally |
| --- | --- | --- |
| Rack Pilot | Sequencer notes, CC1 from MOVE and CC74 from the voice envelope. SYNC also sends transport and a 120 BPM clock. | The same sequence through ACID and OUT |
| Six Sends | Six controls on CC20–25. No outgoing clock or notes. | Silence by design |

**First hardware test.** Load **SIX SENDS**, choose OUT only and leave timing at NOW. Map a destination to channel 1 CC20 and move M1. S1 sets all six lanes to zero. S2 through S7 bring one lane to 75% and leave the rest at 10%. S8 centers all six. Both SEND modules have their own channel and controller selectors. If you change a controller number, the preset's macro name is still its original label.

**Eurorack.** PatchCart sends MIDI. For analog destinations route it through a MIDI-to-CV interface or a module with appropriate receiving firmware. Rack Pilot can supply pitch/gate, two modulation streams and clock. Six Sends is useful for slow, independent changes across a large patch.

### A six-lane idea for Alchemy Lab

The [Alchemy Lab hardware manual](https://hermeticmodular.com/modules/alchemy-lab/manual) describes six ringed controls and six CV jacks (J3–J8) that firmware can configure individually. The [Alchemy SDK MIDI guide](https://hermeticmodular.com/docs/midi) describes USB MIDI through the front USB-C port with the module acting as a peripheral. The phone or computer must be the host.

Check the manual for the **running firmware**. A MIDI-capable SDK alone does not establish which controllers a particular patch accepts. The following is a suggested mapping for a learnable receiver or companion firmware. Six Sends also works with a separate MIDI-to-CV interface that supports CC mapping.

| Macro | CC | Suggested role | Optional CV destination on a suitable firmware |
| --- | --- | --- | --- |
| M1 | 20 | Timbre or filter cutoff | J3 |
| M2 | 21 | Wavefold or drive | J4 |
| M3 | 22 | Envelope decay | J5 |
| M4 | 23 | Clocked movement depth | J6 |
| M5 | 24 | Delay send | J7 |
| M6 | 25 | Space or dry/wet mix | J8 |

Map the first lane only and check its direction and range. Then add the others. A companion receiver could smooth each 7-bit value, show the effective value in the corresponding ring and use pickup on its local pot. The useful part is leaving the rack's fast modulation local while one scene gesture changes the balance of the whole instrument.

## New modules

| Module | Try it |
| --- | --- |
| MIDI·1 | Select a channel. Patch V/O to oscillator pitch and GATE to an envelope. Use velocity, pitch bend, channel pressure and two selected CCs separately. The last held note has priority. |
| SYNC·1 | Receive transport or enable SEND and RUN. CLK divides the raw 24 PPQN clock by 1, 3, 6, 12, 24 or 96. RAW, RUN and RST can drive other modules. |
| SEND·4 | A rising GATE captures pitch (0 V = MIDI 60, 1 V/oct) and velocity. The falling edge releases it. Connect A–D to send four change-only CC lanes, 0–10 V to 0–127. RATE limits the update frequency to approximately 5–100 Hz. Controllers 120–127 are disabled. |
| SMP·1 | Trigger a stereo sample. Adjust start, end and tuning, reverse it, loop it or select one of 16 slices. EOC marks the end of a pass. |
| MOVE·4 | Record four dials or input CVs together for up to 16 seconds. Disarm to play. Change speed and direction or reset the loop with a trigger. The recorded gesture lives in the current engine. |
| GRAIN·1 | Load a sample, connect stereo out, then sweep position and adjust grain size, rate, spray, pitch and width. |
| SCENE·8 | Save some scenes first. Pulse NEXT or RST, or set SLOT or SEL and trigger a recall. This launches scene changes through the live session. |
| IR·1 | Load a short impulse. Up to 512 left-channel taps color a mono signal at the engine rate. Use MIX and GAIN to balance it. Without an impulse the input passes through. |
| CALC·1 | Combine four inputs as `(A op B) op (C op D)`. Choose add, subtract, multiply, divide, minimum, maximum or absolute difference. Set gain and bias. Use OUT and INV for opposing movements. |

## Record, listen, trim and reuse

Arm **DESK → REC** for the final mix, or **REC·1** for a point inside the rack. Only one recording can own the writer at a time. **SAVE** disarms the recording. Wait for the saved take number. The writer reserves names, finalizes the header before publishing the file and splits long takes near 2 GiB. A `.part` left by an interrupted process is skipped. Arm and save controls are transient.

Open **CONF → TAKE LIBRARY**. Choose a take, star it, give it a display name, audition it once or loop it. Preview replaces the listening output while the rack keeps running. The preview stays out of recordings. Stop preview to return to the rack. Adjust IN and OUT in one-percent increments, then choose **TRIM** to make a new WAV. An existing trim with the same name is preserved. **PATCH** recalls the patch attached to a manually armed take when available. The local title, star and source patch stay in the app when sharing just the audio.

**SHARE** or **MUSIC** exports a take on Android. Linux exposes its local path. **SAMPLE** loads the take into the one shared SMP/GRAIN bank. **IR** has a separate bank. For an external file, tap **LOAD WAV** or **LOAD IR** on a module. Android offers a document picker. Linux reads an absolute WAV path from the clipboard. Use mono or stereo integer PCM, 16 or 24 bits, 8–192 kHz. The sample bank reads the first 2,880,000 frames (60 s at 48 kHz). Patches store module settings. Keep the source WAVs separately and reload them after restarting.

### Make an instrument from a take

Load **PATCH → TAKE BLOOM**. Choose a recording under **CONF → TAKE LIBRARY → SAMPLE** or tap **LOAD WAV** on SMP. The patch needs a sample. One source feeds two stereo layers, a looping player on channels 1–2 and moving grains on 3–4. S1 isolates the player, S2 brings in the grains and S3 leaves the grains alone. Keep DESK lit for these scene mutes. The last five scenes change pitch, scan range, grain size and scatter. LOOP tunes the player and PITCH tunes the grains. The LFO and CALC set the span of the scan.

## Render on Linux

Download the Linux x86_64 CLI archive from the [release page](https://github.com/esko997/patchcart/releases/latest). The bundle includes a native worker, three example patches and the module catalog. It requires Python 3.9 or later. No audio, MIDI or display server is needed.

```bash
tar -xzf PatchCart-1.3.1-cli-linux-x86_64.tar.gz
cd patchcart-cli
./patchcart inspect examples/six-sends.patchcart.json
```

To build from source instead, run these commands from the repository root.

```bash
cmake -S dsp -B dsp/build -DCMAKE_BUILD_TYPE=Release
cmake --build dsp/build --parallel 2
cli/patchcart inspect cli/examples/rack-pilot.patchcart.json
cli/patchcart render cli/examples/rack-pilot.patchcart.json \
  --duration 8 --sample-rate 48000 --scene 2 --midi pilot.mid -o pilot.wav
cli/patchcart render cli/examples/take-bloom.patchcart.json \
  --sample pilot.wav --scene 2 --duration 8 --stems 1 2 3 4 --stats -o bloom.wav
cli/patchcart render my-rack.patchcart.json --duration 30 --tail 3 \
  --seed 42 --stems 1 2 5 --sample loop.wav --ir impulse.wav -o mix.wav
```

In the standalone bundle, run `./patchcart` and use `examples/` in place of `cli/examples/`. Use `--worker /absolute/path/to/patchcart_render` for a custom CMake build. The frontend reads exported JSON. In the repository it derives module IDs and categories from the Kotlin catalog. The bundled version includes that catalog as `modules.json`.

- `inspect` prints JSON with scene numbers, initial MIDI settings and connected sample dependencies. Patching CV into a control can change these values at runtime.
- `render` writes 24-bit stereo PCM at 44.1, 48 or 96 kHz. Duration and tail are seconds. The tail mutes the designated source modules while effects continue processing. A feedback patch can continue sounding. Existing output files are protected.
- `--stats` switches standard output to JSON. Peak and RMS cover the stereo mix before 24-bit clipping. `clipped_samples` counts individual left and right samples whose magnitude exceeded 1.0. `silent` is true when the entire mix rounds to zero. Stems are excluded from these measurements.
- `--stems 1 2 5` writes extra mono files `mix.ch01.wav`, `mix.ch02.wav` and `mix.ch05.wav`. These are post-strip Desk channels before the master stage. A direct OUT connection bypasses the Desk. A selected unused channel renders silence.
- `--scene 2` applies the saved positions and mutes once at startup with the patch's recall mask. Live UI actions including SCENE triggers, external MIDI and microphone input are absent in a headless render. REC modules cannot create takes. `--seed 0` retains factory RNG states.
- `--midi pilot.mid` writes the SEND modules' notes and controllers to a format 0 Standard MIDI File, 960 ticks per quarter note. One fixed tempo comes from the first sending SYNC module, or defaults to 120 BPM. The export ends held notes at the dry endpoint. Live transport bytes and clock pulses are omitted. Six Sends produces a silent WAV and controller data in the MIDI file.
- Run `(cd dsp/build && ctest --output-on-failure)` and `python3 cli/test_render.py -v` to check the native engine, CLI, factory MIDI mappings, scene input and stem output. Run `./gradlew :core:jvmTest` followed by `python3 cli/test_catalog.py` to render each catalog entry for four seconds. Add `--duration 20` for a longer check. The catalog test also compares the three live examples with Kotlin's JSON exports.

To assemble a local CLI bundle with the same module catalog as this checkout, run `python3 cli/package.py dsp/build/patchcart_render patchcart-cli.tar.gz`. The native worker targets the platform you build it on.
