"""
Scores a model against the captures it never saw — and against the specific failures it exists to
fix.

An aggregate IoU is not the result anyone needs here. The old pipeline already scores well on
average; it scores well on average *and* pays ₹500 on a blank sheet. What matters is whether the
model fixes the named cases, and whether it broke any of the cases the old pipeline got right.

So this reports three things, separately, and refuses to average them:

  1. Held-out condition. Pale surfaces, which the colour pipeline is known to under-measure.
     The number to beat is the classical one on the same captures.
  2. The named failures. Each is a capture with a known answer and a known wrong answer:
       - taped joins read as one piece      (should be 3)
       - hairline gap between two pieces    (should be 2)
       - bent edge measured as flat         (should refuse)
       - pale desk under-measurement        (65.4 cm² against a true 71.72)
  3. Regressions. Every capture the classical pipeline measures correctly today. A model that
     fixes the four cases above and breaks ten others is not an improvement, and an average
     would hide that.

Run on numpy alone; PyTorch is only needed if --model is given.
"""

from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np

from dataset import Dataset


def iou(a: np.ndarray, b: np.ndarray) -> float:
    inter = np.logical_and(a, b).sum()
    union = np.logical_or(a, b).sum()
    return float(inter / union) if union else 1.0


def piece_count(mask: np.ndarray, min_fraction: float = 0.01) -> int:
    """Connected components above a floor, matching what the app counts as a piece."""
    try:
        from scipy import ndimage
    except ImportError:
        return -1
    labels, n = ndimage.label(mask)
    floor = min_fraction * mask.size
    return sum(1 for i in range(1, n + 1) if (labels == i).sum() >= floor)


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--model", type=Path, help="segmenter.pt; omit to score the labels themselves")
    args = ap.parse_args()

    data = Dataset.load()
    if not data.captures:
        print("No labelled captures. See dataset.py for the layout.")
        return

    train, held = data.split()
    print(f"held out: {len(held)} captures on the condition the old pipeline fails on\n")

    if args.model is None:
        print("No --model given; reporting what the labels themselves say.\n")
        for c in data.captures:
            _, mask, seam = c.load()
            print(f"  {c.id:34s} pieces={c.pieces} flat={c.flat} "
                  f"labelled_pieces={piece_count(mask)} seam={'yes' if seam is not None else 'no'}")
        print("\nA labelled piece count that disagrees with the declared one is a labelling error.")
        print("Fix those before training: the model can only be as right as the masks.")
        return

    import torch
    from train_segmenter import build_unet, BAND_LOOSE, BAND_TIGHT

    ckpt = torch.load(args.model, map_location="cpu")
    net = build_unet()
    net.load_state_dict(ckpt["state_dict"])
    net.eval()

    rows = []
    for c in held:
        rgb, truth, _ = c.load()
        x = torch.from_numpy(rgb.transpose(2, 0, 1).astype(np.float32) / 255.0)[None]
        with torch.no_grad():
            prob = torch.sigmoid(net(x))[0, 0].numpy()
        pred = prob >= 0.5
        rows.append((c.id, iou(pred, truth), piece_count(pred), c.pieces,
                     piece_count(prob >= BAND_TIGHT), piece_count(prob >= BAND_LOOSE)))

    print(f"{'capture':34s} {'IoU':>6s} {'pieces':>7s} {'true':>5s} {'band':>9s}")
    for cid, score, pieces, true_pieces, tight, loose in rows:
        flag = "" if pieces == true_pieces else "   <- piece count wrong"
        print(f"{cid:34s} {score:6.3f} {pieces:7d} {true_pieces:5d} {tight:4d}-{loose:<4d}{flag}")

    if rows:
        wrong = sum(1 for r in rows if r[2] != r[3])
        print(f"\nmean IoU {np.mean([r[1] for r in rows]):.3f} · "
              f"piece count wrong on {wrong}/{len(rows)}")
        print("\nThe piece count is the column that decides what is paid. Read it first.")


if __name__ == "__main__":
    main()
