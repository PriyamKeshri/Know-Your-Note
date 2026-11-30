"""
Exports a trained checkpoint to the file the app loads.

The app reads `app/src/main/assets/`:

    segmenter.tflite     the mask model
    flatness.tflite      the bent-note classifier
    MODELS.json          identity, hashes and thresholds

MODELS.json is not optional bookkeeping. Every decision the app records names the model and the
weight hash behind it (see ModelEvidence.kt), so that a refund questioned six months later can be
traced to exactly one artefact. A .tflite dropped into assets without its entry here will be
refused at load rather than used anonymously.

    python3 -m pip install torch onnx onnx2tf
"""

from __future__ import annotations

import argparse
import hashlib
import json
import subprocess
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "assets"


def sha256(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--segmenter", type=Path)
    ap.add_argument("--flatness", type=Path)
    ap.add_argument("--tag", required=True, help='version written into the record, e.g. "v1"')
    args = ap.parse_args()

    try:
        import torch  # noqa: F401
    except ImportError:
        sys.exit("PyTorch is not installed.\n\n    python3 -m pip install torch onnx onnx2tf\n")

    ASSETS.mkdir(parents=True, exist_ok=True)
    manifest = {}

    for name, ckpt, builder, shape in [
        ("segmenter", args.segmenter, "train_segmenter.build_unet", (1, 3, 512, 512)),
        ("flatness", args.flatness, "train_flatness.build_classifier", (1, 3, 256, 256)),
    ]:
        if ckpt is None:
            continue
        import torch, importlib
        module, fn = builder.rsplit(".", 1)
        net = getattr(importlib.import_module(module), fn)()
        net.load_state_dict(torch.load(ckpt, map_location="cpu")["state_dict"])
        net.eval()

        onnx_path = ckpt.with_suffix(".onnx")
        torch.onnx.export(net, torch.zeros(*shape), onnx_path,
                          input_names=["input"], output_names=["output"], opset_version=13)
        print(f"{name}: wrote {onnx_path}")

        try:
            subprocess.run(["onnx2tf", "-i", str(onnx_path), "-o", str(ckpt.parent / name),
                            "-osd"], check=True)
            produced = next((ckpt.parent / name).glob("*_float32.tflite"))
            target = ASSETS / f"{name}.tflite"
            target.write_bytes(produced.read_bytes())
            manifest[name] = {"file": target.name, "sha256": sha256(target), "tag": args.tag}
            print(f"{name}: wrote {target}")
        except (subprocess.CalledProcessError, FileNotFoundError, StopIteration):
            print(f"{name}: onnx2tf unavailable or failed; ONNX left at {onnx_path}")

    if manifest:
        (ASSETS / "MODELS.json").write_text(json.dumps(manifest, indent=2) + "\n")
        print(f"\nwrote {ASSETS / 'MODELS.json'}")
        print("The app refuses any model file whose hash is not listed here.")


if __name__ == "__main__":
    main()
