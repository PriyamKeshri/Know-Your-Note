"""
The data contract: what a labelled capture is, and how to get from photographs to one.

Nothing here trains anything. This is the part that decides what the model will learn, which
matters more than the architecture does — the two detections this project exists to add are both
failures of *labelling* first. A model cannot learn to find a hairline join between two taped
pieces unless somebody drew that join, and it cannot learn that a note is not lying flat unless
somebody marked which captures were bent.

## Layout

    ml/data/
      captures/            the photographs, as taken
        <id>.jpg
      masks/               one PNG per capture, same pixel size
        <id>.png           0 = not paper, 255 = paper
      seams/               optional, for notes in pieces
        <id>.png           255 on the join between two pieces, 0 elsewhere
      labels.json          per-capture flags and provenance

`labels.json` is one object per capture id:

    {
      "real_500_taped": {
        "denomination": "500",
        "flat": false,
        "pieces": 3,
        "surface": "pale",
        "source": "field",
        "mask_origin": "hand",
        "notes": "taped, hairline gap visible along both joins"
      }
    }

## Why seams are labelled separately from masks

A mask says which pixels are paper. Two pieces of a taped note are both paper, and the one to
three pixels of mat visible between them are frequently *not* resolvable in a hand-drawn mask —
the labeller's own brush is wider than the gap.

So the join is labelled as its own thin line, and the training loss weights those pixels far above
the rest (see `train_segmenter.py`). This is the standard way to make a segmentation network
separate touching instances rather than merging them, and it is the specific reason this pipeline
can plausibly do what colour thresholding demonstrably cannot.

## Bootstrapping

Hand-drawing masks for every capture is the bottleneck, and most of them do not need it. The
classical segmenter is accurate on a dark mat at good contrast — that is exactly the case it was
calibrated for — so those masks can be generated and spot-checked instead of drawn.

Bootstrap only where the classical pipeline is trustworthy. Every capture that motivated this
project — pale desk, taped joins, bent edges — is a capture where it is *wrong*, and using its
output as ground truth there would teach the model to reproduce the bug.

`mask_origin` records which happened, per capture. An evaluation that does not separate
hand-labelled from bootstrapped results is measuring how well the model imitates the old code.
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
DATA = HERE / "data"
CAPTURES = DATA / "captures"
MASKS = DATA / "masks"
SEAMS = DATA / "seams"
LABELS = DATA / "labels.json"

# Anything below this many hand-labelled captures is not a training set, it is a demonstration.
# Stated here rather than in a README because it is the number that decides whether a result means
# anything, and it should be in front of whoever runs the training.
MIN_HAND_LABELLED = 200
MIN_PER_CLASS = 40


@dataclass
class Capture:
    id: str
    denomination: str
    flat: bool
    pieces: int
    surface: str          # "dark" | "pale" | "mid" | "unknown"
    source: str           # "field" | "synthetic" | "fixture"
    mask_origin: str      # "hand" | "bootstrap"
    notes: str = ""

    @property
    def image_path(self) -> Path:
        for ext in (".jpg", ".jpeg", ".png"):
            p = CAPTURES / f"{self.id}{ext}"
            if p.exists():
                return p
        raise FileNotFoundError(f"no capture image for {self.id}")

    @property
    def mask_path(self) -> Path:
        return MASKS / f"{self.id}.png"

    @property
    def seam_path(self) -> Path | None:
        p = SEAMS / f"{self.id}.png"
        return p if p.exists() else None

    def load(self) -> tuple[np.ndarray, np.ndarray, np.ndarray | None]:
        """Returns (rgb uint8 HxWx3, mask bool HxW, seam bool HxW or None)."""
        rgb = np.asarray(Image.open(self.image_path).convert("RGB"), dtype=np.uint8)
        mask = np.asarray(Image.open(self.mask_path).convert("L"), dtype=np.uint8) > 127
        if mask.shape != rgb.shape[:2]:
            raise ValueError(f"{self.id}: mask {mask.shape} does not match image {rgb.shape[:2]}")
        seam = None
        if self.seam_path is not None:
            seam = np.asarray(Image.open(self.seam_path).convert("L"), dtype=np.uint8) > 127
            if seam.shape != mask.shape:
                raise ValueError(f"{self.id}: seam does not match mask")
        return rgb, mask, seam


@dataclass
class Dataset:
    captures: list[Capture] = field(default_factory=list)

    @classmethod
    def load(cls) -> "Dataset":
        if not LABELS.exists():
            return cls([])
        raw = json.loads(LABELS.read_text())
        return cls([
            Capture(
                id=cid,
                denomination=str(v["denomination"]),
                flat=bool(v["flat"]),
                pieces=int(v["pieces"]),
                surface=v.get("surface", "unknown"),
                source=v.get("source", "field"),
                mask_origin=v.get("mask_origin", "hand"),
                notes=v.get("notes", ""),
            )
            for cid, v in sorted(raw.items())
        ])

    def hand_labelled(self) -> list[Capture]:
        return [c for c in self.captures if c.mask_origin == "hand"]

    def split(self, holdout_surfaces=("pale",)) -> tuple[list[Capture], list[Capture]]:
        """
        Splits by *capture condition*, never at random.

        A random split puts near-duplicate photographs of the same note on both sides and reports a
        score that means nothing. Worse, it hides the only result anyone should care about: whether
        the model works on the conditions the old pipeline failed on. So the held-out set is
        defined by condition — pale surfaces by default — and the score on it is the answer to the
        question this project was started to ask.
        """
        train = [c for c in self.captures if c.surface not in holdout_surfaces]
        test = [c for c in self.captures if c.surface in holdout_surfaces]
        return train, test

    def readiness(self) -> list[str]:
        """Plain statements about whether this data can support a model. Empty means it can."""
        problems: list[str] = []
        hand = self.hand_labelled()
        if len(hand) < MIN_HAND_LABELLED:
            problems.append(
                f"{len(hand)} hand-labelled captures; {MIN_HAND_LABELLED} is the floor for a "
                f"result that generalises rather than memorises"
            )
        bent = [c for c in self.captures if not c.flat]
        if len(bent) < MIN_PER_CLASS:
            problems.append(
                f"{len(bent)} captures marked not flat; a flatness classifier needs at least "
                f"{MIN_PER_CLASS}, deliberately curled at varying degrees"
            )
        taped = [c for c in self.captures if c.pieces > 1 and c.seam_path is not None]
        if len(taped) < MIN_PER_CLASS:
            problems.append(
                f"{len(taped)} captures with a labelled seam; separating hairline joins needs at "
                f"least {MIN_PER_CLASS}, at a range of gap widths"
            )
        pale = [c for c in self.captures if c.surface == "pale"]
        if len(pale) < MIN_PER_CLASS:
            problems.append(f"{len(pale)} pale-surface captures; this is the held-out condition")
        return problems


def summarise() -> str:
    d = Dataset.load()
    if not d.captures:
        return (
            "No labelled captures yet.\n\n"
            "Put photographs in ml/data/captures/, masks in ml/data/masks/, and describe each one "
            "in ml/data/labels.json. See this file's docstring for the shape.\n"
        )
    lines = [f"{len(d.captures)} captures, {len(d.hand_labelled())} hand-labelled"]
    for key in ("surface", "source", "mask_origin"):
        counts: dict[str, int] = {}
        for c in d.captures:
            counts[getattr(c, key)] = counts.get(getattr(c, key), 0) + 1
        lines.append(f"  {key}: " + ", ".join(f"{k}={v}" for k, v in sorted(counts.items())))
    lines.append(f"  not flat: {sum(1 for c in d.captures if not c.flat)}")
    lines.append(f"  in pieces: {sum(1 for c in d.captures if c.pieces > 1)}")
    problems = d.readiness()
    if problems:
        lines.append("\nNot ready to train:")
        lines += [f"  - {p}" for p in problems]
    else:
        lines.append("\nReady to train.")
    return "\n".join(lines)


if __name__ == "__main__":
    print(summarise())
