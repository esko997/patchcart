"""Render the catalog exported by :core:jvmTest. Run from the project root."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent


def check(catalog, duration):
    entries = json.loads(catalog.read_text(encoding="utf8"))
    failed = []
    with tempfile.TemporaryDirectory() as td:
        folder = Path(td)
        # Rack Pilot provides a deterministic sample for Take Bloom.
        entries.sort(key=lambda e: e["name"] != "RACK PILOT")
        if not entries or entries[0]["name"] != "RACK PILOT":
            raise ValueError("missing Rack Pilot reference patch")
        for index, entry in enumerate(entries):
            name, group = entry["name"], entry["group"]
            patch = folder / "patch.json"
            patch.write_text(json.dumps(entry["patch"]), encoding="utf8")
            cmd = [sys.executable, HERE / "patchcart", "render", patch, "--stats",
                   "--duration", str(duration), "-o", folder / f"{index}.wav"]
            if name == "TAKE BLOOM":
                cmd.extend(["--sample", folder / "0.wav"])
            if "PATCHCART_WORKER" in os.environ:
                cmd.extend(["--worker", os.environ["PATCHCART_WORKER"]])
            stats = json.loads(subprocess.check_output(cmd, timeout=120))
            silent = group == "system" or "(UNPATCHED)" in name or name == "SIX SENDS"
            print(f"{group:8} {name:31} peak {stats['peak']:.4f}   RMS {stats['rms']:.4f}"
                  f"   clipped {stats['clipped_samples']}")
            if stats["silent"] != silent or stats["clipped_samples"]:
                failed.append(name)
            if name in ("RACK PILOT", "SIX SENDS", "TAKE BLOOM"):
                example = HERE / "examples" / (name.lower().replace(" ", "-") + ".patchcart.json")
                if json.loads(example.read_text(encoding="utf8")) != entry["patch"]:
                    failed.append(name + " (stale example)")
    if failed:
        raise SystemExit("Check catalog entries " + ", ".join(failed))
    print(f"All {len(entries)} entries passed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", type=Path, default=HERE.parent / "core/build/render-catalog.json")
    parser.add_argument("--duration", type=float, default=4)
    args = parser.parse_args()
    check(args.catalog, args.duration)
