"""Renders spoiled Indian banknotes with exactly known surviving areas.

The note footprint is placed to coincide with the frame the app computes, i.e. a perfectly
aligned capture. Ground truth is the largest 8-connected run of painted note pixels divided by
the full footprint, measured on the paint mask before any camera effects are applied.
"""
import json, math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage

# --- must mirror FrameGeometry.kt exactly -----------------------------------
FILL, MAX_CROSS = 0.78, 0.80
def frame_norm(image_aspect, note_aspect):
    w = FILL
    h = w * image_aspect / note_aspect
    if h > MAX_CROSS:
        s = MAX_CROSS / h; w *= s; h *= s
    return ((1-w)/2, (1-h)/2, (1-w)/2+w, (1-h)/2+h)

def to_px(n, W, H):
    r = lambda v: int(math.floor(v+0.5))
    return (r(n[0]*W), r(n[1]*H), r(n[2]*W), r(n[3]*H))

DENOMS = {
    "100_new": dict(L=14.2, W=6.6, area=93.72, full=75, half=38, paper=(198,178,216), ink=(120, 96,150)),
    "200":     dict(L=14.6, W=6.6, area=96.36, full=78, half=39, paper=(232,186, 96), ink=(150,110, 40)),
    "500":     dict(L=15.0, W=6.6, area=99.00, full=80, half=40, paper=(196,190,176), ink=(120,116,100)),
}

IMG_W, IMG_H = 900, 1200        # 3:4, matching the app's forced capture ratio

def note_layer(dn, fw, fh, rng):
    """Opaque RGB note art at fw x fh. Paper extent is tracked separately, because ImageDraw
    overwrites alpha rather than compositing and would punch holes wherever ink is drawn."""
    d = DENOMS[dn]
    img = Image.new("RGB", (fw, fh), d["paper"])
    g = ImageDraw.Draw(img)

    ink = d["ink"]
    # guilloche-ish background lines
    for i in range(0, fw, 7):
        shade = tuple(min(255, c+18) for c in d["paper"])
        g.line([(i,0),(i-40,fh)], fill=shade, width=1)
    # watermark panel (lighter)
    g.rectangle([int(fw*0.72), int(fh*0.10), int(fw*0.96), int(fh*0.90)],
                fill=tuple(min(255,c+16) for c in d["paper"]))
    # portrait oval
    g.ellipse([int(fw*0.06), int(fh*0.18), int(fw*0.30), int(fh*0.88)], outline=ink, width=3)
    for i in range(26):
        y = int(fh*0.22) + i*int(fh*0.025)
        g.line([(int(fw*0.09), y), (int(fw*0.27), y)], fill=ink, width=1)
    # security thread
    g.rectangle([int(fw*0.44), 0, int(fw*0.455), fh], fill=tuple(max(0,c-55) for c in d["paper"]))
    # denomination numerals
    num = dn.split("_")[0]
    for (bx, by, sc) in [(0.34,0.12,0.34), (0.60,0.62,0.26)]:
        x0, y0 = int(fw*bx), int(fh*by)
        s = int(fh*sc)
        g.text((x0,y0), num, fill=ink)
        g.rectangle([x0, y0, x0+int(s*1.4), y0+s], outline=ink, width=2)
    # print texture
    a = np.array(img).astype(np.int16)
    a += rng.normal(0, 7, a.shape).astype(np.int16)
    return Image.fromarray(np.clip(a,0,255).astype(np.uint8), "RGB")

def carve(alpha, kind, fw, fh, rng, severity):
    """Erase paper from the alpha channel. severity in 0..1 = roughly how much is destroyed."""
    m = Image.fromarray(alpha, "L")
    g = ImageDraw.Draw(m)
    if kind == "clean_tear":
        g.rectangle([int(fw*(1-severity)), 0, fw, fh], fill=0)
    elif kind == "ragged_tear":
        x = int(fw*(1-severity))
        pts = [(fw,0)]
        y = 0
        while y <= fh:
            pts.append((x + rng.integers(-int(fh*0.10), int(fh*0.10)), y)); y += max(4,int(fh*0.06))
        pts.append((fw,fh))
        g.polygon(pts, fill=0)
    elif kind == "corner_loss":
        s = severity*2.0
        g.polygon([(fw,0),(fw,int(fh*min(1,s))),(int(fw*(1-min(1,s*0.9))),0)], fill=0)
    elif kind == "burnt":
        # irregular charred boundary eaten from one corner
        x = int(fw*(1-severity))
        pts=[(fw,fh),(fw,0)]
        y=0
        while y<=fh:
            pts.append((x + int(rng.normal(0, fh*0.14)), y)); y += max(4,int(fh*0.05))
        pts.append((fw,fh))
        g.polygon(pts, fill=0)
        m = m.filter(ImageFilter.GaussianBlur(2))
        m = Image.fromarray((np.array(m) > 128).astype(np.uint8)*255, "L")
    elif kind == "hole":
        side = int(math.sqrt(severity*fw*fh))
        cx, cy = fw//2, fh//2
        g.ellipse([cx-side//2, cy-side//2, cx+side//2, cy+side//2], fill=0)
    elif kind == "split":
        # a gap that separates a smaller right-hand piece; largest piece = 1 - severity - gap
        gap = int(fw*0.05)
        x = int(fw*(1-severity))
        g.rectangle([x, 0, x+gap, fh], fill=0)
    elif kind == "soiled":
        pass
    return np.array(m)

def scene(dn, kind, severity, rng, soil=0.0):
    d = DENOMS[dn]
    fr = to_px(frame_norm(IMG_W/IMG_H, d["L"]/d["W"]), IMG_W, IMG_H)
    fw, fh = fr[2]-fr[0], fr[3]-fr[1]

    art = note_layer(dn, fw, fh, rng)
    alpha = carve(np.full((fh, fw), 255, np.uint8), kind, fw, fh, rng, severity)

    # ground truth from the paint mask, before any camera effects
    mask = alpha > 128
    lab, n = ndimage.label(mask, structure=np.ones((3,3)))
    sizes = ndimage.sum(mask, lab, range(1, n+1)) if n else np.array([0])
    largest = float(sizes.max()) if n else 0.0
    truth_frac = largest / float(fw*fh)

    rgba = np.dstack([np.array(art), alpha])
    if soil:                                   # grime darkens and blotches the paper
        f = rgba.astype(np.float64)
        f[...,:3] *= (1.0 - soil)
        f[...,:3] += rng.normal(0, 255*soil*0.30, f[...,:3].shape)
        rgba = np.clip(f, 0, 255).astype(np.uint8)
        rgba[...,3] = alpha
    note = Image.fromarray(rgba, "RGBA")

    # dark mat, mild lighting gradient, sensor noise
    bg = np.zeros((IMG_H, IMG_W, 3), np.float64); bg[:,:] = (22, 21, 24)
    canvas = Image.fromarray(bg.astype(np.uint8), "RGB")
    canvas.paste(note, (fr[0], fr[1]), note)
    a = np.array(canvas).astype(np.float64)
    a *= np.linspace(0.88, 1.12, IMG_W)[None,:,None]
    a += rng.normal(0, 3.0, a.shape)
    img = Image.fromarray(np.clip(a,0,255).astype(np.uint8), "RGB")
    img = img.filter(ImageFilter.GaussianBlur(0.6))     # lens softness

    truth_cm2 = truth_frac * d["area"]
    verdict = "FULL_VALUE" if truth_cm2 >= d["full"] else ("HALF_VALUE" if truth_cm2 >= d["half"] else "REJECTED")
    return img, dict(denomination=dn, damage=kind, truthCm2=round(truth_cm2,2),
                     truthPercent=round(truth_frac*100,2), expectedVerdict=verdict)

OUT = "/Users/priyamkeshri/Downloads/Drop/core/src/test/resources/notes"
rng = np.random.default_rng(20260823)
cases = []
plan = [
    # (denom, damage, severity destroyed, soil)  -- chosen to land in each tier and near boundaries
    ("100_new","soiled",      0.00, 0.45),
    ("100_new","corner_loss", 0.08, 0.10),
    ("100_new","ragged_tear", 0.35, 0.15),
    ("100_new","hole",        0.30, 0.10),
    ("100_new","clean_tear",  0.65, 0.20),
    ("200","soiled",          0.00, 0.55),
    ("200","burnt",           0.15, 0.25),
    ("200","ragged_tear",     0.45, 0.15),
    ("200","split",           0.30, 0.10),
    ("200","clean_tear",      0.70, 0.20),
    ("500","soiled",          0.00, 0.50),
    ("500","corner_loss",     0.10, 0.15),
    ("500","burnt",           0.42, 0.30),
    ("500","ragged_tear",     0.55, 0.15),
    ("500","hole",            0.62, 0.10),
]
for dn, kind, sev, soil in plan:
    img, meta = scene(dn, kind, sev, rng, soil)
    name = f"{dn}_{kind}_{int(sev*100):02d}.png"
    img.save(f"{OUT}/{name}")
    meta["file"] = name
    cases.append(meta)

json.dump(cases, open(f"{OUT}/expected.json","w"), indent=2)
with open(f"{OUT}/expected.csv","w") as fh:
    fh.write("# file,denominationId,truthCm2,truthPercent,expectedVerdict\n")
    for c in cases:
        fh.write(f"{c['file']},{c['denomination']},{c['truthCm2']},{c['truthPercent']},{c['expectedVerdict']}\n")
print(f"{'file':<34}{'truth cm2':>10}{'truth %':>9}  expected")
for c in cases:
    print(f"{c['file']:<34}{c['truthCm2']:>10.2f}{c['truthPercent']:>8.1f}%  {c['expectedVerdict']}")
