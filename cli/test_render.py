"""Run with python3 cli/test_render.py after building dsp/build."""
import json
import os
from pathlib import Path
import runpy
import subprocess
import sys
import tempfile
import unittest
import wave

HERE = Path(__file__).resolve().parent
CLI = HERE / "patchcart"


class RenderTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.dir = Path(tmp.name)
        self.patch = self.dir / "rack.json"
        self.doc = json.loads((HERE / "tone.patchcart.json").read_text())

    def render(self, name, *args, ok=True):
        self.patch.write_text(json.dumps(self.doc))
        path = self.dir / (name + ".wav")
        cmd = [sys.executable, CLI, "render", self.patch, "-o", path, "--duration", "0.137"]
        if "PATCHCART_WORKER" in os.environ:
            cmd.extend(["--worker", os.environ["PATCHCART_WORKER"]])
        result = subprocess.run([*cmd, *args], cwd=self.dir, capture_output=True, timeout=30)
        self.assertEqual(ok, result.returncode == 0, result.stderr.decode())
        if ok and "--stats" in args:
            self.stats = json.loads(result.stdout)
        return path

    def read(self, path, channels=2, sr=48000, frames=6576):
        with wave.open(str(path), "rb") as f:
            self.assertEqual((channels, 3, sr, frames), f.getparams()[:4])
            return f.readframes(frames)

    def test_catalog_and_duration(self):
        kinds = runpy.run_path(str(CLI))["KINDS"]
        self.assertEqual(list(range(122)), sorted(x[0] for x in kinds.values()))
        path = self.render("tone", "--sample-rate", "44100", "--tail", "0.05")
        audio = self.read(path, sr=44100, frames=6042 + 2205)
        self.assertTrue(any(audio[:6042 * 6]))
        self.assertFalse(any(audio[6042 * 6:]))

    def test_seeding_and_stems(self):
        osc = self.doc["modules"][0]
        osc.update(kind="NOIS_SH", params=[0.5] * 4)
        self.doc["cables"][0]["fromPort"] = 0
        self.doc["modules"].append(dict(id=3, kind="PLAY_DSK4", params=[0]))
        self.doc["cables"].append(dict(id=2, fromModule=1, fromPort=0, toModule=3, toPort=0))
        a = self.render("a", "--seed", "9", "--stems", "2", "1")
        self.assertTrue(any(self.read(a.with_suffix(".ch01.wav"), 1)))
        self.assertFalse(any(self.read(a.with_suffix(".ch02.wav"), 1)))
        self.assertEqual(a.read_bytes(), self.render("b", "--seed", "9").read_bytes())
        self.assertNotEqual(a.read_bytes(), self.render("c", "--seed", "4").read_bytes())

    def test_scenes_sample_and_device_free_recording(self):
        sample = self.render("sample")
        self.doc["modules"][0].update(kind="FX_SAMPLE", params=[0, 1, 0.5, 0, 0, 0])
        self.doc["modules"].append(dict(id=3, kind="REC_WAV", params=[1, 0]))
        self.doc["cables"][0]["fromPort"] = 0
        self.doc["scenes"] = {"7": {"macros": [1, 0, 0, 0, 0, 0], "mutes": 0}}
        self.doc["macros"] = [{"bindings": [{"modId": 1, "paramIdx": 3}]}]
        self.assertFalse(any(self.read(self.render("off", "--sample", sample))))
        self.assertTrue(any(self.read(self.render("on", "--scene", "8", "--sample", sample))))
        self.assertFalse(list(self.dir.glob("patchcart_take_*")))
        self.assertFalse(self.render("bad", "--sample", self.patch, ok=False).exists())

    def test_factory_controllers(self):
        for name in ("six-sends", "rack-pilot"):
            path = HERE / "examples" / (name + ".patchcart.json")
            self.doc = json.loads(path.read_text())
            report = json.loads(subprocess.check_output([sys.executable, CLI, "inspect", path]))
            self.assertEqual(list(range(1, 9)), report["scenes"])
            sends = [m for m in report["midi"] if m["role"] == "out"]
            controls = [cc for m in sends for cc in m["cc"]]
            pilot = name == "rack-pilot"
            self.assertEqual([1, 74] if pilot else list(range(20, 26)), controls)
            self.assertEqual(pilot, any(m["notes"] for m in sends))
            midi = self.dir / (name + ".mid")
            audio = self.render(name, "--scene", "2", "--midi", midi)
            self.assertEqual(pilot, any(self.read(audio)))
            for cc in controls:
                self.assertIn(bytes([0xb0, cc]), midi.read_bytes())

    def test_stats_detect_overload_before_pcm_clamping(self):
        self.doc["cables"] = []
        self.render("quiet", "--stats")
        self.assertTrue(self.stats["silent"])
        self.assertEqual(6576, self.stats["frames"])
        self.assertEqual(0, self.stats["clipped_samples"])
        # Two +5 V sources summed at OUT cross the PCM ceiling.
        self.doc["modules"] = [
            dict(id=i, kind="CV_CALC", params=[0, 0, 0, .5, 1]) for i in (1, 2)
        ] + [dict(id=3, kind="OUT_MASTER", params=[1])]
        self.doc["cables"] = [
            dict(id=i, fromModule=i, fromPort=0, toModule=3, toPort=0) for i in (1, 2)
        ]
        self.render("hot", "--stats")
        self.assertFalse(self.stats["silent"])
        self.assertGreater(self.stats["clipped_samples"], 0)
        self.assertGreater(self.stats["peak"], 1)
        self.assertGreater(self.stats["rms"], .5)

    def test_take_bloom_desk_layers(self):
        sample = self.render("source")
        self.doc = json.loads((HERE / "examples/take-bloom.patchcart.json").read_text())
        for scene, expected in [(1, [True, True, False, False]), (2, [True] * 4),
                                (3, [False, False, True, True])]:
            mix = self.render(f"scene{scene}", "--scene", str(scene), "--sample", sample,
                              "--stems", "1", "2", "3", "4")
            self.assertTrue(any(self.read(mix)))
            audible = [any(self.read(mix.with_suffix(f".ch{n:02}.wav"), 1)) for n in range(1, 5)]
            self.assertEqual(expected, audible)

    def test_midi_note_cc_tempo_and_tail(self):
        # Constant +5 V drives gate and CC1. Key is held until the dry endpoint.
        self.doc["modules"] = [
            dict(id=1, kind="CV_CALC", params=[0, 0, 0, .5, 1]),
            dict(id=2, kind="MIDI_SEND", params=[0, 1/127, 0, 0, 0, .5]),
            dict(id=3, kind="MIDI_SYNC", params=[.375, 0, 1, 1]),
        ]
        self.doc["cables"] = [
            dict(id=i, fromModule=1, fromPort=0, toModule=2, toPort=i) for i in [1, 3]
        ]
        midi = self.dir / "clip.mid"
        self.render("notes", "--midi", midi, "--duration", "0.6", "--tail", "0.1")
        data = midi.read_bytes()
        self.assertEqual(b"MThd\x00\x00\x00\x06\x00\x00\x00\x01\x03\xc0MTrk", data[:18])
        self.assertEqual(len(data)-22, int.from_bytes(data[18:22], "big"))
        self.assertEqual(bytes.fromhex(
            "00 ff 51 03 09 27 c0 "  # 100 BPM
            "00 90 3c 64 00 b0 01 40 "
            "87 40 80 3c 00 "  # 960 ticks
            "00 ff 2f 00"), data[22:])
        self.assertFalse(self.render("repeat", "--midi", midi, ok=False).exists())
        self.assertEqual(data, midi.read_bytes())

    def test_no_overwrite_or_partial_files(self):
        existing = self.dir / "keep.ch02.wav"
        existing.write_bytes(b"original")
        self.assertFalse(self.render("keep", "--stems", "1", "2", ok=False).exists())
        self.assertFalse((self.dir / "keep.ch01.wav").exists())
        self.assertEqual(b"original", existing.read_bytes())
        self.doc["cables"][0]["toModule"] = 99
        self.assertFalse(self.render("broken", ok=False).exists())
        self.assertFalse(self.render("negative", "--duration", "-1", ok=False).exists())


if __name__ == "__main__":
    unittest.main()
