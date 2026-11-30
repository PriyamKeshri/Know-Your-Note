"""
Know Your Note badge logo.

Built on the grammar MANI uses — circular seal, the name arched over the top, the function
spelled out around the bottom, a pictogram in the middle — but the pictogram says something
different, because the app does something different. MANI identifies a note. MAAN measures
what is left of a damaged one.

The centre is that idea literally. The dashed outline is the note's full published footprint;
the solid torn piece is what survived; the bracket corners are the app's measuring frame; and
the bottom edge of the footprint is a ruler, because in this app the frame IS the scale — the
outline standing for the whole note and the instrument measuring it are the same object.

Deliberately NOT included: the State Emblem, any Reserve Bank device, or any wording that would
let the mark be mistaken for an official RBI publication. The app is not one.
"""
import math, os
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
S = 1024
CX = CY = S / 2

LAT = os.path.join(HERE, "NotoSans.ttf")
DEVA = os.path.join(HERE, "NotoSansDevanagari.ttf")

# Every value below is a token lifted from the app's own theme, not a colour picked to look like
# it. The keys "green"/"bright" are historical: they are the brand and accent roles, and the brand
# has not been green since the palette moved to indigo — green now means full value and nothing
# else, which is exactly why it must not appear on the badge.
#
# The seal reads as a seal because the ring is SOLID brand and the lettering on it is white. An
# earlier version tinted the ring to the palest indigo in the family and set the lettering in near
# black; it was legible but it read as a label strip, and next to the app's own #3A5CC4 it looked
# like a faded copy of the brand rather than its source.
#
# "gone" is deliberately identical to "inner": the torn-away part of the note is not a lighter
# shade of note, it is the badge showing through where no paper remains. That contrast is the one
# thing in the middle of the mark that still reads once it is scaled to a launcher icon.
LIGHT = dict(
    field=(18, 22, 31),         # #12161F  the app's own ink — the ring
    inner=(250, 250, 251),      # #FAFAFB  paper
    ink=(255, 255, 255),        # #FFFFFF  lettering reversed out of the ink ring
    green=(47, 79, 168),        # #2F4FA8  note outline, tear, ruler, ₹, मान
    bright=(58, 92, 196),       # #3A5CC4  BrandSolid — the measuring brackets
    paper=(220, 229, 246),      # #DCE5F6  the surviving piece
    print=(136, 146, 166),      # #8892A6  the ghost of the full footprint
    face=(91, 101, 119),        # #5B6577  NeutralSlate — the portrait
    gone=(250, 250, 251),       # = inner
    dot=(255, 255, 255),        # ring furniture, so it matches the lettering
)

# Sits on the splash ground, #12161F. The ring drops to black so the badge still has an edge
# there: an ink ring exactly the colour of the ground would leave the paper disc floating with
# no rim at all.
DARK = dict(
    field=(0, 0, 0),            # #000000
    inner=(250, 250, 251),
    ink=(255, 255, 255),
    green=(47, 79, 168),
    bright=(58, 92, 196),
    paper=(220, 229, 246),
    print=(136, 146, 166),
    face=(91, 101, 119),
    gone=(250, 250, 251),
    dot=(255, 255, 255),
)


def font(path, size, weight=700):
    f = ImageFont.truetype(path, size)
    try:
        f.set_variation_by_axes([float(weight), 100.0])   # axes are [Weight, Width]
    except Exception:
        pass
    return f


PORTRAIT = os.environ.get("MAAN_PORTRAIT", os.path.join(HERE, "portrait.png"))
# Supplied art usually carries something around the head — the note's patterning, a border — and
# trimming to the ink alone would shrink the head to fit all of it. MAAN_PORTRAIT_CROP is
# "left,top,right,bottom" as fractions of the image, e.g. "0.30,0.04,0.72,0.92".
_c = os.environ.get("MAAN_PORTRAIT_CROP")
PORTRAIT_CROP = tuple(float(v) for v in _c.split(",")) if _c else None


def portrait_layer(colour, diameter, crop=None, ink=170):
    """Turn supplied black-on-white line art into the badge's portrait, in the badge's tone.

    The drawing stays exactly as drawn — this only recolours it and fits it to the medallion.
    Anything at or below `ink` is treated as a stroke and becomes opaque `colour`; the paper
    around it becomes transparent, so the badge's own interior shows through rather than a white
    square sitting on it. `crop` is (left, top, right, bottom) as fractions of the image, for
    trimming away anything around the head; without it the art is trimmed to its own ink.
    """
    src = Image.open(PORTRAIT).convert("L")
    if crop:
        w, h = src.size
        src = src.crop((int(crop[0] * w), int(crop[1] * h),
                        int(crop[2] * w), int(crop[3] * h)))

    # Ink becomes alpha: 0 (black) -> fully opaque, `ink` and above -> transparent.
    alpha = src.point(lambda v: 0 if v > ink else 255 - int(v * 255 / ink))
    box = alpha.getbbox()
    if box:
        alpha = alpha.crop(box)

    # Fit inside the medallion, preserving the aspect ratio. Line art drawn at full size has
    # strokes a pixel or two wide; reduced three or four times over they fall below a pixel and
    # come out as a grey haze. Thicken the ink first, in proportion to the reduction, so the
    # drawing arrives at the medallion with lines that still read as lines.
    w, h = alpha.size
    scale = diameter / max(w, h)
    grow = int(os.environ.get("MAAN_PORTRAIT_WEIGHT", max(0, round(0.8 / scale) - 1)))
    for _ in range(grow):
        alpha = alpha.filter(ImageFilter.MaxFilter(3))
    alpha = alpha.resize((max(1, round(w * scale)), max(1, round(h * scale))), Image.LANCZOS)

    layer = Image.new("RGBA", alpha.size, colour + (255,))
    layer.putalpha(alpha)
    return layer


def smooth(points, steps=14):
    """Catmull-Rom through the control points, sampled into a polyline.

    A head drawn as straight segments between control points facets badly — the crown comes to a
    peak and the brow, nose and chin read as a zigzag. Interpolating gives the flowing contour a
    profile needs, and keeps the control points few enough to reason about.
    """
    p = [points[0]] + list(points) + [points[-1]]
    out = []
    for i in range(len(p) - 3):
        p0, p1, p2, p3 = p[i], p[i + 1], p[i + 2], p[i + 3]
        for s in range(steps):
            t = s / steps
            t2, t3 = t * t, t * t * t
            out.append((
                0.5 * ((2 * p1[0]) + (-p0[0] + p2[0]) * t
                       + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2
                       + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3),
                0.5 * ((2 * p1[1]) + (-p0[1] + p2[1]) * t
                       + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2
                       + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3),
            ))
    out.append(points[-1])
    return out


def arc_text(img, text, radius, centre_deg, size, colour, weight=700, tracking=1.0, flip=False):
    """Draw text around a circle, one glyph at a time.

    Screen coordinates have y pointing down, so a glyph at angle a needs its right-hand direction
    along the tangent: (-sin a, cos a) on the top arc, the opposite on the bottom so letters stay
    upright to a reader rather than hanging inverted. PIL rotates anticlockwise, hence the
    negation.

    Latin only. Devanagari is never arced: its matras attach to the syllable, and rotating each
    glyph on its own tears them off the letter they belong to.
    """
    f = font(LAT, size, weight)
    probe = ImageDraw.Draw(img)
    widths = [probe.textlength(c, font=f) for c in text]
    sweep = sum(widths) * tracking / radius
    direction = -1 if flip else 1
    ang = math.radians(centre_deg) - direction * sweep / 2
    for c, w in zip(text, widths):
        step = (w * tracking) / radius
        a = ang + direction * step / 2
        theta = (math.atan2(math.cos(a), -math.sin(a)) if not flip
                 else math.atan2(-math.cos(a), math.sin(a)))
        g = Image.new("RGBA", (size * 3, size * 3), (0, 0, 0, 0))
        ImageDraw.Draw(g).text((size * 1.5, size * 1.5), c, font=f, fill=colour, anchor="mm")
        g = g.rotate(-math.degrees(theta), resample=Image.BICUBIC,
                     center=(size * 1.5, size * 1.5))
        img.alpha_composite(g, (int(CX + radius * math.cos(a) - size * 1.5),
                                int(CY + radius * math.sin(a) - size * 1.5)))
        ang += direction * step


def build(P):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # Outer radius 504, inner disc 396: a 108px ring. The lettering is set on its centre line at
    # radius 450, and at these sizes the caps clear both edges by about 20px. The ring used to be
    # 84px with the name set at 104px, which overflowed it at both edges — invisible while the
    # lettering was dark on a pale ring, but white lettering spilling onto a white disc simply
    # disappears, so the colour change forces the geometry to be right.
    d.ellipse([8, 8, S - 8, S - 8], fill=P["field"])
    d.ellipse([116, 116, S - 116, S - 116], fill=P["inner"])

    fx0, fy0, fx1, fy1 = 232, 398, 792, 694
    dash = 22
    for x in range(int(fx0), int(fx1), dash * 2):
        d.line([x, fy0, min(x + dash, fx1), fy0], fill=P["print"], width=6)
    for y in range(int(fy0), int(fy1), dash * 2):
        d.line([fx0, y, fx0, min(y + dash, fy1)], fill=P["print"], width=6)
        d.line([fx1, y, fx1, min(y + dash, fy1)], fill=P["print"], width=6)

    # the footprint's bottom edge doubles as the ruler
    d.line([fx0, fy1, fx1, fy1], fill=P["green"], width=8)
    for i in range(17):
        x = fx0 + (fx1 - fx0) * i / 16
        long = (i % 4 == 0)
        d.line([x, fy1, x, fy1 + (30 if long else 17)], fill=P["green"], width=9 if long else 6)

    # Fixed offsets rather than random ones, so the mark is byte-identical on every build. An
    # even sawtooth read as a machine cut; paper tears unevenly.
    tear_x = 616
    JAG = [0, 42, -22, 32, -38, 18, 50, -28, 10, -42, 26, -16, 38]
    edge = [(tear_x + off, fy0 + (fy1 - fy0) * i / (len(JAG) - 1)) for i, off in enumerate(JAG)]

    d.polygon([edge[0], (fx1, fy0), (fx1, fy1)] + list(reversed(edge)), fill=P["gone"])
    d.polygon([(fx0, fy0)] + edge + [(fx0, fy1)], fill=P["paper"])
    d.line([(fx0, fy0), edge[0]], fill=P["green"], width=7)
    d.line([(fx0, fy0), (fx0, fy1)], fill=P["green"], width=7)
    d.line(edge, fill=P["green"], width=6, joint="curve")

    # The portrait. When line art is supplied — MAAN_PORTRAIT, or portrait.png beside this file —
    # it is used as drawn and only recoloured and fitted; the strokes below are the fallback for
    # when it is not, and are a drawing of the note's proportions rather than a copy of it.
    mcx, mcy, mr = fx0 + 108, (fy0 + fy1) / 2, 84
    hx, hy = mcx, mcy - 10                       # the head's centre, set high to leave shoulders
    face = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    fd_ = ImageDraw.Draw(face)

    def stroke(pts, width=4, close=False):
        p = [(hx + x, hy + y) for x, y in pts]
        if close:
            p = p + [p[0]]
        fd_.line(smooth(p), fill=P["face"], width=width, joint="curve")

    if os.path.exists(PORTRAIT):
        art = portrait_layer(P["face"], mr * 2, crop=PORTRAIT_CROP)
        face.alpha_composite(art, (int(mcx - art.width / 2), int(mcy - art.height / 2)))
    else:
        # Measured off the outline, against the head's height H. The head is turned further than
        # an earlier pass had it: the chin lands about a quarter of H right of the head's centre,
        # and both lenses sit right of centre too. Drawn nearly frontal, none of it read as him.
        stroke([
            (-5, -59), (14, -57), (32, -49), (45, -35), (51, -18),   # crown, over the top
            (52, 0), (50, 16), (46, 30), (40, 44),                   # the far cheek, past the nose
            (30, 55), (23, 59), (12, 57), (0, 51),                   # chin, well right of centre
            (-14, 42), (-25, 30), (-34, 16), (-40, 0),               # jaw, then behind the ear
            (-42, -16), (-38, -34), (-28, -48), (-16, -56), (-5, -59),
        ], width=4)

        # The ear, large and protruding past the skull, with the inner fold.
        stroke([(-32, -17), (-45, -12), (-50, 0), (-45, 12), (-30, 16)], width=4)
        stroke([(-37, -8), (-42, 0), (-38, 9)], width=3)

        # Two creases across the bald forehead. The outline carries several; at this size more
        # than a couple close up into a grey band.
        stroke([(-14, -34), (6, -39), (30, -33)], width=2)
        stroke([(-10, -24), (8, -29), (33, -23)], width=2)

        # Round wire spectacles, the eyes behind them, and the long temple arm back to the ear.
        fd_.ellipse([hx + 11, hy - 7, hx + 31, hy + 13], outline=P["face"], width=4)
        fd_.ellipse([hx + 35, hy - 8, hx + 55, hy + 12], outline=P["face"], width=4)
        fd_.line([hx + 31, hy + 3, hx + 35, hy + 2], fill=P["face"], width=4)      # bridge
        stroke([(11, 1), (-10, -4), (-32, -8)], width=3)                            # temple arm
        fd_.ellipse([hx + 18, hy + 0, hx + 24, hy + 6], fill=P["face"])             # near eye
        fd_.ellipse([hx + 42, hy - 1, hx + 48, hy + 5], fill=P["face"])             # far eye
        stroke([(11, -12), (21, -15), (31, -12)], width=2)                          # near brow
        stroke([(36, -13), (45, -15), (55, -12)], width=2)                          # far brow

        # The nose. It is a large feature on the note and needs to be drawn as one line with a
        # real tip, not a squiggle: bridge, tip, and the near nostril turning back under it.
        stroke([(34, 6), (31, 17), (34, 25), (39, 28), (33, 32), (25, 30)], width=3)
        # The fold from beside the nose down past the corner of the mouth.
        stroke([(24, 30), (18, 40), (18, 49)], width=3)

        # The moustache, then the smile clear of it.
        stroke([(16, 35), (27, 33), (38, 31)], width=3)
        stroke([(15, 41), (27, 46), (40, 37)], width=4)

        # Shoulders, which the medallion clips.
        stroke([(-25, 32), (-36, 60), (-62, 84)], width=4)
        stroke([(30, 55), (40, 72), (64, 90)], width=4)

    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).ellipse([mcx - mr, mcy - mr, mcx + mr, mcy + mr], fill=255)
    img.paste(face, (0, 0), Image.composite(face.split()[3], Image.new("L", (S, S), 0), mask))
    d.ellipse([mcx - mr, mcy - mr, mcx + mr, mcy + mr], outline=P["face"], width=6)

    d.text((fx0 + 282, mcy - 2), "₹", font=font(LAT, 142, 700), fill=P["green"], anchor="mm")

    b, t = 92, 16
    for (px, py, sx, sy) in [(fx0, fy0, 1, 1), (fx1, fy0, -1, 1),
                             (fx0, fy1, 1, -1), (fx1, fy1, -1, -1)]:
        d.line([px, py, px + sx * b, py], fill=P["bright"], width=t)
        d.line([px, py, px, py + sy * b], fill=P["bright"], width=t)

    # "KNOW YOUR NOTE" is fourteen characters where "MAAN" was four, so the top arc runs at 58pt
    # rather than 96 and with tighter tracking. The name still reads at launcher size because it
    # is the only thing on that arc.
    arc_text(img, "KNOW YOUR NOTE", 450, 270, 58, P["ink"], tracking=1.12)

    # The medallion no longer carries मान: the Devanagari was the name, and the name has changed.
    # The note-and-ruler mark below it says what the app does without needing a word.

    # The lower arc used to expand the acronym. With no acronym to expand it names the rules the
    # app measures against, which is more use to an officer than an expansion was.
    #
    # Deliberately NOT "Reserve Bank Note Refund Rules". This badge is a circular seal, and the
    # Bank's name arcing round a seal reads as endorsement — which the app does not have, and
    # which its own disclaimer denies on every result. Naming the rules is a statement about what
    # is applied; naming the Bank would be a statement about who approved it.
    arc_text(img, "NOTE REFUND RULES, 2009", 450, 90, 44,
             P["ink"], tracking=1.06, flip=True)

    # Seal grammar: a dot closes each end of the two arcs. These were RejectRed, borrowed purely
    # as ornament — but red carries a verdict everywhere else in this app, and the badge is not
    # the place to spend it. They now sit on the ring's centre line in the light accent.
    for deg in (0, 180):
        a = math.radians(deg)
        x, y = CX + 450 * math.cos(a), CY + 450 * math.sin(a)
        d.ellipse([x - 13, y - 13, x + 13, y + 13], fill=P["dot"])
    return img


for name, palette, ground in (("maan_logo", LIGHT, (255, 255, 255)),
                              ("maan_logo_dark", DARK, (15, 23, 32))):
    img = build(palette)
    img.save(os.path.join(HERE, f"{name}.png"))
    for size in (512, 256, 128):
        img.resize((size, size), Image.LANCZOS).save(os.path.join(HERE, f"{name}_{size}.png"))
    flat = Image.new("RGB", (S, S), ground)
    flat.paste(img, (0, 0), img)
    flat.save(os.path.join(HERE, f"{name}_flat.png"))
print("light and dark badges written")
