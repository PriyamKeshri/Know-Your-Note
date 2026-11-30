"""
Trains the mask model: which pixels are banknote.

This replaces one step of the existing pipeline — colour distance from a fitted background plane —
and nothing else. The output is a probability map the app thresholds; everything downstream of
that is the same arithmetic as before. See `core/.../ml/NoteLocator.kt`.

## Why a weighted boundary, and why that is the whole point

A note in three pieces, taped together, with a hairline gap still visible along each join, is
measured by the current pipeline as one undivided piece. That is not a tuning failure. The gap
shows one to three pixels of mat that differ from the paper by less than the hysteresis low
threshold, and any threshold low enough to carve it also carves the note's own dark printing.

An ordinary segmentation loss will not fix this either. Those few pixels are a vanishing fraction
of the image, so a network minimising mean cross-entropy is correct to ignore them — it loses
almost nothing by merging the pieces, which is exactly the behaviour being replaced.

So the loss weights each pixel by how close it is to a labelled seam:

    w(x) = 1 + W0 * exp(-d(x)^2 / (2 * SIGMA^2))

with `d` the distance to the nearest seam pixel. At `W0 = 10` a pixel on the join matters eleven
times as much as one in the middle of the note. This is Ronneberger's separation weighting from
the original U-Net paper, used here for the reason it was invented: to force a network to keep
touching instances apart instead of merging them.

That is the difference between this and the code it replaces. Colour thresholding has no way to
be *told* that a particular line matters; this does, and the seam labels are how it is told.

## Requirements

    python3 -m pip install torch torchvision

Not installed in this checkout. The script states what it needs and exits rather than failing
halfway through an epoch.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np

from dataset import Dataset

TILE = 512          # training crop; the app resizes its frame to this before inference
W0 = 10.0           # how much more a seam pixel counts than an interior one
SIGMA = 3.0         # pixels; roughly the width of a hairline join plus the labeller's brush
BAND_LOOSE = 0.40   # the app's looser decision boundary, for the uncertainty band
BAND_TIGHT = 0.60


def require_torch():
    try:
        import torch  # noqa: F401
        import torch.nn as nn  # noqa: F401
    except ImportError:
        sys.exit(
            "PyTorch is not installed.\n\n"
            "    python3 -m pip install torch torchvision\n\n"
            "Nothing else in this pipeline needs it: dataset.py and evaluate.py run on numpy."
        )


def seam_weights(seam: np.ndarray | None, shape: tuple[int, int]) -> np.ndarray:
    """
    Per-pixel loss weights: 1 everywhere, rising to 1 + W0 on a labelled join.

    Computed with an exact Euclidean distance transform when SciPy is available and a cheap
    dilation ladder otherwise, because the weighting only has to fall off smoothly over a few
    pixels — it is not itself a measurement.
    """
    w = np.ones(shape, dtype=np.float32)
    if seam is None or not seam.any():
        return w
    try:
        from scipy import ndimage
        d = ndimage.distance_transform_edt(~seam)
    except ImportError:
        d = np.full(shape, np.inf, dtype=np.float32)
        current = seam.copy()
        for step in range(int(SIGMA * 3) + 1):
            d[current & np.isinf(d)] = step
            grown = current.copy()
            grown[1:, :] |= current[:-1, :]
            grown[:-1, :] |= current[1:, :]
            grown[:, 1:] |= current[:, :-1]
            grown[:, :-1] |= current[:, 1:]
            current = grown
        d[np.isinf(d)] = SIGMA * 4
    return w + W0 * np.exp(-(d.astype(np.float32) ** 2) / (2 * SIGMA ** 2))


def build_unet():
    """A four-stage U-Net at 16 base channels — about 0.5M parameters, which runs on a phone."""
    import torch.nn as nn

    def block(i, o):
        return nn.Sequential(
            nn.Conv2d(i, o, 3, padding=1), nn.BatchNorm2d(o), nn.ReLU(inplace=True),
            nn.Conv2d(o, o, 3, padding=1), nn.BatchNorm2d(o), nn.ReLU(inplace=True),
        )

    import torch

    class UNet(nn.Module):
        def __init__(self, base=16):
            super().__init__()
            self.d1, self.d2, self.d3 = block(3, base), block(base, base * 2), block(base * 2, base * 4)
            self.bottom = block(base * 4, base * 8)
            self.up3 = nn.ConvTranspose2d(base * 8, base * 4, 2, stride=2)
            self.u3 = block(base * 8, base * 4)
            self.up2 = nn.ConvTranspose2d(base * 4, base * 2, 2, stride=2)
            self.u2 = block(base * 4, base * 2)
            self.up1 = nn.ConvTranspose2d(base * 2, base, 2, stride=2)
            self.u1 = block(base * 2, base)
            self.out = nn.Conv2d(base, 1, 1)
            self.pool = nn.MaxPool2d(2)

        def forward(self, x):
            c1 = self.d1(x)
            c2 = self.d2(self.pool(c1))
            c3 = self.d3(self.pool(c2))
            b = self.bottom(self.pool(c3))
            x = self.u3(torch.cat([self.up3(b), c3], 1))
            x = self.u2(torch.cat([self.up2(x), c2], 1))
            x = self.u1(torch.cat([self.up1(x), c1], 1))
            return self.out(x)          # logits; the app applies the sigmoid

    return UNet()


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--epochs", type=int, default=120)
    ap.add_argument("--batch", type=int, default=4)
    ap.add_argument("--lr", type=float, default=3e-4)
    ap.add_argument("--out", type=Path, default=Path(__file__).parent / "artifacts" / "segmenter.pt")
    ap.add_argument("--force", action="store_true",
                    help="train anyway on data the readiness check calls insufficient")
    args = ap.parse_args()

    data = Dataset.load()
    problems = data.readiness()
    if problems:
        print("This dataset cannot support a model that generalises:\n")
        for p in problems:
            print(f"  - {p}")
        print(
            "\nA model trained on less will score well on its own training data and fail on the "
            "counter, which is worse than no model: the app would stop withholding on captures it "
            "currently refuses, and pay out on them instead.\n"
        )
        if not args.force:
            print("Re-run with --force only for a throwaway experiment, never for a shipped file.")
            return

    require_torch()
    import torch
    from torch.utils.data import DataLoader, Dataset as TorchDataset

    train_caps, test_caps = data.split()
    print(f"train {len(train_caps)} · held out {len(test_caps)} (pale surfaces)")

    class Tiles(TorchDataset):
        def __init__(self, caps): self.caps = caps
        def __len__(self): return len(self.caps)

        def __getitem__(self, i):
            rgb, mask, seam = self.caps[i].load()
            h, w = mask.shape
            y = np.random.randint(0, max(1, h - TILE))
            x = np.random.randint(0, max(1, w - TILE))
            rgb = rgb[y:y + TILE, x:x + TILE]
            mask = mask[y:y + TILE, x:x + TILE]
            seam = seam[y:y + TILE, x:x + TILE] if seam is not None else None
            weights = seam_weights(seam, mask.shape)
            return (
                torch.from_numpy(rgb.transpose(2, 0, 1).astype(np.float32) / 255.0),
                torch.from_numpy(mask.astype(np.float32))[None],
                torch.from_numpy(weights)[None],
            )

    loader = DataLoader(Tiles(train_caps), batch_size=args.batch, shuffle=True, drop_last=True)
    net = build_unet()
    opt = torch.optim.Adam(net.parameters(), lr=args.lr)
    loss_fn = torch.nn.BCEWithLogitsLoss(reduction="none")

    for epoch in range(args.epochs):
        total = 0.0
        for rgb, mask, weights in loader:
            opt.zero_grad()
            logits = net(rgb)
            loss = (loss_fn(logits, mask) * weights).mean()
            loss.backward()
            opt.step()
            total += loss.item()
        if epoch % 10 == 0 or epoch == args.epochs - 1:
            print(f"epoch {epoch:4d}  weighted BCE {total / max(1, len(loader)):.4f}")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    torch.save(
        {
            "state_dict": net.state_dict(),
            "tile": TILE,
            "band": {"loose": BAND_LOOSE, "tight": BAND_TIGHT},
            "trained_on": [c.id for c in train_caps],
            "held_out": [c.id for c in test_caps],
        },
        args.out,
    )
    print(f"\nwrote {args.out}")
    print("Next: evaluate.py against the held-out condition, then export_tflite.py.")
    print("Do not ship a file that has not been scored on captures it never saw.")


if __name__ == "__main__":
    main()
