"""
Know Your Note README banner.

Draws the header banner for the repository README in two variants, one for GitHub's light theme
and one for its dark theme, from the same tokens as the badge and the app's own theme.

    python3 make_logo.py      # writes the badge this banner places
    python3 make_banner.py    # writes .github/assets/banner-light.png and banner-dark.png

The illustration on the right is the app's central idea drawn plainly. The dashed outline is the
note's full footprint and the measuring frame at once; the torn piece inside it is what survived.
The tear is placed so the piece covers exactly 62% of the footprint, so the figure printed on it is
true of the drawing rather than a number chosen to look right.

Same rule as the badge: no State Emblem, no Reserve Bank device, and nothing that would let the
banner be mistaken for an official Reserve Bank of India publication. It says "Unofficial" on its
face, as the repository description does.
"""
import os
from PIL import Image, ImageChops, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, ".github", "assets")
LAT = os.path.join(HERE, "NotoSans.ttf")

# Twice the ~880px a README column is shown at, so it stays sharp on high-density screens.
W, H = 1760, 480
# Drawn at three times that and reduced: ImageDraw does not anti-alias lines or polygons.
SS = 3

SURVIVING = 0.62

# Tokens from app/src/main/java/com/noteadjudicator/ui/Theme.kt and the badge, not new colours.
DARK = dict(
    badge="maan_logo_dark.png",           # black ring, made for the #12161F splash ground
    ground=(18, 22, 31),                  # #12161F  dark surface
    border=(42, 49, 64),                  # #2A3140  dark outlineVariant
    glow=(36, 53, 110), glow_alpha=90,    # #24356E  dark primaryContainer
    grid=(255, 255, 255), grid_alpha=14,
    overline=(146, 174, 245),             # #92AEF5  dark primary
    title=(236, 238, 243),                # #ECEEF3  dark onSurface
    body=(166, 172, 187),                 # #A6ACBB  dark onSurfaceVariant
    accent=(199, 213, 255),               # #C7D5FF  dark onPrimaryContainer
    chip_fill=(27, 33, 48),               # #1B2130  dark surfaceVariant
    chip_line=(42, 49, 64),
    chip_text=(199, 213, 255),
    outline=(136, 146, 166),              # #8892A6  the ghost of the full footprint
    piece=(36, 53, 110),                  # #24356E
    piece_edge=(146, 174, 245),
    frame=(146, 174, 245),
    figure=(236, 238, 243),
    figure_sub=(166, 172, 187),
)

LIGHT = dict(
    badge="maan_logo.png",                # ink ring, made for a light ground
    ground=(255, 255, 255),               # #FFFFFF  light background
    border=(221, 225, 232),               # #DDE1E8  light outlineVariant
    glow=(222, 230, 251), glow_alpha=150, # #DEE6FB  light primaryContainer
    grid=(47, 79, 168), grid_alpha=20,
    overline=(47, 79, 168),               # #2F4FA8  light primary
    title=(25, 28, 34),                   # #191C22  light onSurface
    body=(86, 93, 107),                   # #565D6B  light onSurfaceVariant
    accent=(47, 79, 168),
    chip_fill=(238, 240, 244),            # #EEF0F4  light surfaceVariant
    chip_line=(221, 225, 232),
    chip_text=(23, 37, 92),               # #17255C  light onPrimaryContainer
    outline=(136, 146, 166),
    piece=(220, 229, 246),                # #DCE5F6  the badge's surviving piece
    piece_edge=(47, 79, 168),
    frame=(58, 92, 196),                  # #3A5CC4  BrandSolid, the badge's brackets
    figure=(23, 37, 92),
    figure_sub=(86, 93, 107),
)


def s(v):
    return int(round(v * SS))


def font(size, weight=700):
    f = ImageFont.truetype(LAT, s(size))
    try:
        f.set_variation_by_axes([float(weight), 100.0])   # axes are [Weight, Width]
    except Exception:
        pass
    return f


def tracked(d, xy, text, f, fill, tracking):
    """Letter-spaced text, left-aligned on the baseline. Returns the width drawn."""
    x, y = xy
    for c in text:
        d.text((x, y), c, font=f, fill=fill, anchor="ls")
        x += d.textlength(c, font=f) + tracking
    return x - xy[0] - tracking


def runs(d, xy, parts):
    """Draw (text, font, colour) runs one after another on a shared baseline."""
    x, y = xy
    for text, f, fill in parts:
        d.text((x, y), text, font=f, fill=fill, anchor="ls")
        x += d.textlength(text, font=f)
    return x - xy[0]


def dashed(d, a, b, fill, width, dash, gap):
    (x0, y0), (x1, y1) = a, b
    length = ((x1 - x0) ** 2 + (y1 - y0) ** 2) ** 0.5
    ux, uy = (x1 - x0) / length, (y1 - y0) / length
    t = 0.0
    while t < length:
        e = min(t + dash, length)
        d.line([(x0 + ux * t, y0 + uy * t), (x0 + ux * e, y0 + uy * e)], fill=fill, width=width)
        t += dash + gap


def glow(size, colour, alpha):
    """A soft round wash of colour, opaque at the centre and gone at the rim."""
    g = ImageChops.invert(Image.radial_gradient("L"))          # 255 at centre, 0 at radius 128
    g = g.point(lambda v: int(alpha * (v / 255) ** 1.8))
    g = g.resize((size, size), Image.BICUBIC)
    layer = Image.new("RGBA", (size, size), colour + (0,))
    layer.putalpha(g)
    return layer


def build(P):
    img = Image.new("RGBA", (s(W), s(H)), P["ground"] + (255,))
    d = ImageDraw.Draw(img)

    # ---- the measuring frame on the right, where the eye lands after the name ----------------
    fx0, fx1 = 1214, 1700
    fw = fx1 - fx0
    fh = fw * 66 / 150                     # the proportions of a 150 x 66 mm note
    cy = 236
    fy0, fy1 = cy - fh / 2, cy + fh / 2

    halo = glow(s(760), P["glow"], P["glow_alpha"])
    img.alpha_composite(halo, (s((fx0 + fx1) / 2) - halo.width // 2, s(cy) - halo.height // 2))

    # Graph paper behind the frame, fading out before it reaches the lettering.
    grid = Image.new("RGBA", img.size, P["grid"] + (0,))
    gd = ImageDraw.Draw(grid)
    step = 32
    for x in range(0, W + step, step):
        gd.line([(s(x), 0), (s(x), s(H))], fill=P["grid"] + (P["grid_alpha"],), width=s(1))
    for y in range(0, H + step, step):
        gd.line([(0, s(y)), (s(W), s(y))], fill=P["grid"] + (P["grid_alpha"],), width=s(1))
    start, full = 1080, 1260
    row = Image.new("L", (W, 1))
    row.putdata([max(0, min(255, int(255 * (x - start) / (full - start)))) for x in range(W)])
    fade = row.resize(img.size, Image.BILINEAR)
    grid.putalpha(ImageChops.multiply(grid.getchannel("A"), fade))
    img.alpha_composite(grid)

    # The tear. Fixed offsets rather than random ones, so the banner is identical on every build,
    # and finer than the badge's: at this size the badge's few large teeth read as a machine cut.
    # Its base line is solved for, so the polygon's area is SURVIVING of the footprint exactly.
    offs = [0, 9, 3, 14, 6, -4, 5, 12, 2, -8, -2, 7, 15, 8, -3,
            4, -9, -3, 6, 1, -7, 2, 11, 5, -4, 3, 13, 6, 10]
    mean_off = sum((offs[i] + offs[i + 1]) / 2 for i in range(len(offs) - 1)) / (len(offs) - 1)
    tear_x = fx0 + SURVIVING * fw - mean_off
    edge = [(tear_x + o, fy0 + fh * i / (len(offs) - 1)) for i, o in enumerate(offs)]

    S_ = lambda pts: [(s(x), s(y)) for x, y in pts]
    d.polygon(S_([(fx0, fy0)] + edge + [(fx0, fy1)]), fill=P["piece"])

    # The full footprint: dashed where no paper remains, a ruler along the bottom.
    dashed(d, (s(edge[0][0]), s(fy0)), (s(fx1), s(fy0)), P["outline"], s(3), s(12), s(10))
    dashed(d, (s(fx1), s(fy0)), (s(fx1), s(fy1)), P["outline"], s(3), s(12), s(10))
    d.line(S_([(fx0, fy0), edge[0]]), fill=P["piece_edge"], width=s(3))
    d.line(S_([(fx0, fy0), (fx0, fy1)]), fill=P["piece_edge"], width=s(3))
    d.line(S_(edge), fill=P["piece_edge"], width=s(3), joint="curve")
    d.line(S_([(fx0, fy1), (fx1, fy1)]), fill=P["piece_edge"], width=s(3))
    for i in range(33):
        x = fx0 + fw * i / 32
        long = i % 4 == 0
        d.line(S_([(x, fy1), (x, fy1 + (16 if long else 9))]),
               fill=P["piece_edge"], width=s(3 if long else 2))

    # The app's measuring brackets, on the frame and not on the paper.
    arm, t = 46, 7
    for px, py, sx, sy in [(fx0, fy0, 1, 1), (fx1, fy0, -1, 1), (fx0, fy1, 1, -1), (fx1, fy1, -1, -1)]:
        ox, oy = px - sx * 22, py - sy * 22
        d.line(S_([(ox, oy), (ox + sx * arm, oy)]), fill=P["frame"], width=s(t))
        d.line(S_([(ox, oy), (ox, oy + sy * arm)]), fill=P["frame"], width=s(t))

    pcx = (fx0 + tear_x + min(offs)) / 2
    d.text((s(pcx), s(cy - 6)), f"{round(SURVIVING * 100)}%", font=font(70, 760),
           fill=P["figure"], anchor="ms")
    d.text((s(pcx), s(cy + 34)), "of the note", font=font(24, 500), fill=P["figure_sub"], anchor="ms")

    # ---- the badge and the name ------------------------------------------------------------------
    bd = 280
    badge = Image.open(os.path.join(HERE, P["badge"])).convert("RGBA").resize((s(bd), s(bd)), Image.LANCZOS)
    img.alpha_composite(badge, (s(56), s(cy - bd / 2)))

    tx, right = 376, 1110
    over = font(21, 700)
    tracked(d, (s(tx), s(106)), "SOILED · MUTILATED · IMPERFECT NOTES", over, P["overline"], s(3.2))

    size = 96
    while True:
        title_f = font(size, 780)
        if d.textlength("Know Your Note", font=title_f) <= s(right - tx) or size <= 60:
            break
        size -= 2
    d.text((s(tx - 4), s(194)), "Know Your Note", font=title_f, fill=P["title"], anchor="ls")

    body, strong = font(31, 400), font(31, 640)
    runs(d, (s(tx), s(256)), [("Measures a damaged banknote and applies", body, P["body"])])
    runs(d, (s(tx), s(300)), [("the ", body, P["body"]),
                              ("RBI (Note Refund) Rules, 2009", strong, P["accent"]),
                              (".", body, P["body"])])

    chip_f = font(22, 600)
    x, top, h = tx, 332, 46
    for label in ("Android 8.0+", "Works offline", "Unofficial · indicative only"):
        w = d.textlength(label, font=chip_f) / SS + 36
        d.rounded_rectangle([s(x), s(top), s(x + w), s(top + h)], radius=s(h / 2),
                            fill=P["chip_fill"], outline=P["chip_line"], width=s(2))
        d.text((s(x + w / 2), s(top + h / 2 + 1)), label, font=chip_f, fill=P["chip_text"], anchor="mm")
        x += w + 12

    # ---- a card with rounded corners and a hairline edge, so it sits on either theme --------------
    r = 26
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, s(W) - 1, s(H) - 1], radius=s(r), fill=255)
    img.putalpha(ImageChops.multiply(img.getchannel("A"), mask))
    ImageDraw.Draw(img).rounded_rectangle([s(1), s(1), s(W) - s(1) - 1, s(H) - s(1) - 1],
                                          radius=s(r), outline=P["border"], width=s(2))
    return img.resize((W, H), Image.LANCZOS)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, palette in (("banner-light", LIGHT), ("banner-dark", DARK)):
        if not os.path.exists(os.path.join(HERE, palette["badge"])):
            raise SystemExit(f"{palette['badge']} is missing: run make_logo.py first")
        path = os.path.join(OUT, f"{name}.png")
        build(palette).save(path, optimize=True)
        print(f"{os.path.relpath(path, ROOT)}  {os.path.getsize(path) // 1024} KB")
