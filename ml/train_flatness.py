"""
Trains the flatness model: is this note lying flat, or is an edge lifted?

## What failed before, and why this is a classifier

Two hand-written detectors were built for this and both failed on real photographs:

    detector              curled    intact    outcome
    boundary roughness     13.9%     0.0%*    * synthetic; real intact notes sit in the same range
    edge luminance ramp    49.5%    49.3%     the note's printed border out-ranks the fold

Neither is a bug. Both are one number trying to separate classes that one number does not
separate. A curled edge is recognisable from the *shadow it throws onto the mat beside it*, the
foreshortening of the printing as the paper turns away, and the way the lifted edge falls out of
the focal plane while the rest of the note stays sharp. Those are properties of a neighbourhood,
which is what a small convolutional classifier is for and what a boundary statistic is not.

## What it is allowed to do

Refuse a capture. Nothing else.

A bent note is under-measured, because paper turned away from the camera is real paper the app
cannot see. The obvious next step — estimate the hidden area and add it back — is forbidden here,
and the prohibition is the important part of this file. Estimated area is invented area, and it
lands directly in a payout. The only safe response is to say the note is not flat and ask for it
to be photographed flat. An operator can always flatten a note; the app can never know what it did
not see.

So the output is a single probability, and the app's only use for it is to withhold. See
`core/.../ml/Flatness.kt`.

## What to photograph

The failure of the two statistics above was a data failure as much as a design one: the curled
examples were synthetic, and synthetic curl has none of the shadow, blur or foreshortening that
distinguishes the real thing. This needs real notes, deliberately bent by varying amounts, on
several surfaces, under several lights — including bends slight enough that a person has to look
twice, because those are the ones that cost money.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np

from dataset import Dataset, MIN_PER_CLASS

INPUT = 256


def require_torch():
    try:
        import torch  # noqa: F401
    except ImportError:
        sys.exit("PyTorch is not installed.\n\n    python3 -m pip install torch torchvision\n")


def build_classifier():
    """MobileNet-ish: five stride-2 blocks to a single logit. Small enough to run per capture."""
    import torch.nn as nn

    def block(i, o):
        return nn.Sequential(
            nn.Conv2d(i, o, 3, stride=2, padding=1), nn.BatchNorm2d(o), nn.ReLU(inplace=True),
        )

    return nn.Sequential(
        block(3, 16), block(16, 32), block(32, 64), block(64, 96), block(96, 128),
        nn.AdaptiveAvgPool2d(1), nn.Flatten(), nn.Dropout(0.2), nn.Linear(128, 1),
    )


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--epochs", type=int, default=80)
    ap.add_argument("--batch", type=int, default=16)
    ap.add_argument("--lr", type=float, default=1e-3)
    ap.add_argument("--out", type=Path, default=Path(__file__).parent / "artifacts" / "flatness.pt")
    ap.add_argument("--force", action="store_true")
    args = ap.parse_args()

    data = Dataset.load()
    bent = [c for c in data.captures if not c.flat]
    flat = [c for c in data.captures if c.flat]
    print(f"{len(flat)} flat · {len(bent)} not flat")

    if len(bent) < MIN_PER_CLASS or len(flat) < MIN_PER_CLASS:
        print(
            f"\nBoth classes need at least {MIN_PER_CLASS} real captures. A classifier trained on "
            f"fewer learns the notes rather than the bending — and this is the detection whose two "
            f"previous attempts failed precisely because the curled examples were synthetic.\n"
        )
        if not args.force:
            return

    require_torch()
    import torch
    from torch.utils.data import DataLoader, Dataset as TorchDataset
    from PIL import Image

    class Frames(TorchDataset):
        def __init__(self, caps): self.caps = caps
        def __len__(self): return len(self.caps)

        def __getitem__(self, i):
            c = self.caps[i]
            img = Image.open(c.image_path).convert("RGB").resize((INPUT, INPUT), Image.BILINEAR)
            x = np.asarray(img, dtype=np.float32).transpose(2, 0, 1) / 255.0
            return torch.from_numpy(x), torch.tensor([0.0 if c.flat else 1.0])

    caps = flat + bent
    loader = DataLoader(Frames(caps), batch_size=args.batch, shuffle=True, drop_last=False)
    net = build_classifier()
    opt = torch.optim.Adam(net.parameters(), lr=args.lr)

    # The classes are unbalanced and the costly error is the miss: a bent note passed as flat is
    # paid short with full confidence, while a false alarm costs one more photograph.
    pos_weight = torch.tensor([max(1.0, len(flat) / max(1, len(bent)))])
    loss_fn = torch.nn.BCEWithLogitsLoss(pos_weight=pos_weight)

    for epoch in range(args.epochs):
        total = 0.0
        for x, y in loader:
            opt.zero_grad()
            loss = loss_fn(net(x), y)
            loss.backward()
            opt.step()
            total += loss.item()
        if epoch % 10 == 0 or epoch == args.epochs - 1:
            print(f"epoch {epoch:4d}  loss {total / max(1, len(loader)):.4f}")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    torch.save({"state_dict": net.state_dict(), "input": INPUT}, args.out)
    print(f"\nwrote {args.out}")
    print("Report recall on bent notes, not accuracy. Accuracy is dominated by the flat class.")


if __name__ == "__main__":
    main()
