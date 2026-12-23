#!/usr/bin/env python3
"""Bundle the Python CLI with a matching native worker, catalog and example patches."""
import argparse
import json
from pathlib import Path
import runpy
import shutil
import tarfile
import tempfile


def package(worker, archive):
    here = Path(__file__).resolve().parent
    root = here.parent
    catalog = runpy.run_path(str(here / "patchcart"))["KINDS"]
    if not catalog:
        raise ValueError("missing Kotlin module catalog")
    with tempfile.TemporaryDirectory() as tmp:
        stage = Path(tmp) / "patchcart-cli"
        stage.mkdir()
        shutil.copyfile(worker, stage / "patchcart_render").chmod(0o755)
        shutil.copyfile(here / "patchcart", stage / "patchcart").chmod(0o755)
        (stage / "modules.json").write_text(json.dumps(catalog, indent=2) + "\n", encoding="utf8")
        shutil.copytree(here / "examples", stage / "examples")
        shutil.copy(root / "LICENSE", stage)
        shutil.copy(root / "docs/LIVE.md", stage / "README.md")
        with tarfile.open(archive, "x:gz") as tar:
            tar.add(stage, arcname=stage.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("worker", type=Path)
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    package(args.worker, args.archive)
