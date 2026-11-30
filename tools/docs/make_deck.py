"""Rebuilds the MAAN deck. Five slides, same visual language as the original."""
import os
from pptx import Presentation
from pptx.util import Inches, Pt, Emu
from pptx.dml.color import RGBColor
from pptx.enum.text import PP_ALIGN, MSO_ANCHOR
from pptx.enum.shapes import MSO_SHAPE

# The app's own tokens. "green" and "deep" are role names, not colour names — they are the accent
# on dark and on light, and the accent has been indigo since the palette moved. Green is kept out
# of the furniture on purpose: in this app green means full value and amber means half, and
# spending a verdict colour on a slide heading would say something the slide is not saying.
C = dict(
    ink=RGBColor(0x12, 0x16, 0x1F), panel=RGBColor(0x1B, 0x21, 0x30),
    green=RGBColor(0x92, 0xAE, 0xF5), deep=RGBColor(0x2F, 0x4F, 0xA8),
    card=RGBColor(0xEE, 0xF0, 0xF4), mint=RGBColor(0xDE, 0xE6, 0xFB),
    grey=RGBColor(0x56, 0x5D, 0x6B), pale=RGBColor(0xA6, 0xAC, 0xBB),
    pale2=RGBColor(0xC9, 0xCF, 0xDB), mute=RGBColor(0x8A, 0x92, 0xA3),
    mute2=RGBColor(0x8A, 0x92, 0xA3), white=RGBColor(0xFF, 0xFF, 0xFF),
    red=RGBColor(0xA3, 0x3F, 0x3F), amber=RGBColor(0xB0, 0x7B, 0x2E),
    slate=RGBColor(0x47, 0x55, 0x69),
)
FONT = "Arial"

prs = Presentation()
prs.slide_width, prs.slide_height = Emu(12192000), Emu(6858000)
BLANK = prs.slide_layouts[6]

def rect(s, x, y, w, h, fill, shape=MSO_SHAPE.RECTANGLE):
    sh = s.shapes.add_shape(shape, Inches(x), Inches(y), Inches(w), Inches(h))
    sh.fill.solid(); sh.fill.fore_color.rgb = fill; sh.line.fill.background()
    sh.shadow.inherit = False
    return sh

def circle(s, x, y, d, fill):
    return rect(s, x, y, d, d, fill, MSO_SHAPE.OVAL)

def text(s, x, y, w, h, runs, size=12, bold=False, colour=C["ink"],
         align=PP_ALIGN.LEFT, spacing=1.0, space_after=0):
    box = s.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame; tf.word_wrap = True
    tf.margin_left = tf.margin_right = tf.margin_top = tf.margin_bottom = 0
    lines = runs if isinstance(runs, list) else [runs]
    for i, line in enumerate(lines):
        para = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        para.alignment = align
        para.line_spacing = spacing
        if space_after: para.space_after = Pt(space_after)
        r = para.add_run(); r.text = line
        r.font.size = Pt(size); r.font.bold = bold
        r.font.color.rgb = colour; r.font.name = FONT
    return box

def eyebrow(s, t, colour=C["deep"], y=0.4):
    text(s, 0.72, y, 11.89, 0.26, t.upper(), size=11, bold=True, colour=colour)

def heading(s, t, colour=C["ink"], y=0.66):
    text(s, 0.72, y, 11.89, 0.72, t, size=28, bold=True, colour=colour)

# ---------------------------------------------------------------- slide 1
s = prs.slides.add_slide(BLANK)
bg = rect(s, 0, 0, 13.34, 7.5, C["ink"])
circle(s, 10.1, -1.5, 5.6, C["panel"])
circle(s, 11.6, 4.4, 3.4, C["panel"])
BADGE = os.path.expanduser("~/Downloads/MAAN-logo/MAAN-logo-dark-512.png")
if os.path.exists(BADGE):
    s.shapes.add_picture(BADGE, Inches(0.72), Inches(1.06), Inches(1.5), Inches(1.5))
else:
    text(s, 0.72, 1.35, 1.4, 1.2, "₹", size=62, bold=True, colour=C["green"])
text(s, 0.72, 2.45, 10.6, 0.7, "मान", size=30, bold=True, colour=C["pale"])
text(s, 0.72, 3.02, 10.6, 1.1, "MAAN", size=52, bold=True, colour=C["white"])
text(s, 0.72, 4.25, 10.2, 0.9,
     "Measurement And Adjudication of Notes",
     size=16, colour=C["pale"], spacing=1.25)
text(s, 0.72, 5.5, 9.0, 0.4,
     "What it does  ·  what it caught  ·  where it stands today",
     size=14, colour=C["green"])
text(s, 0.72, 6.35, 10.5, 0.35,
     "Android  ·  Kotlin  ·  classical computer vision  ·  165 tests",
     size=12, colour=C["mute"])

# ---------------------------------------------------------------- slide 2
s = prs.slides.add_slide(BLANK)
eyebrow(s, "What it does")
heading(s, "Photograph the note against a scale sized to it")
steps = [
    ("Pick the category",
     "Only mutilated notes are measured by area — soiled is full value, special-procedure notes must not be handled at all."),
    ("Choose the denomination",
     "Never guessed — face value multiplies into the payout. It also picks the ladder: ₹50 and above are adjudicated on three bands, below ₹50 on two."),
    ("Align to the frame",
     "The rectangle is the note's real published footprint — not a guide. It IS the scale the measurement is taken against."),
    ("Read the verdict",
     "Value, damage %, and a JSON audit trail of every number behind it."),
]
for i, (title, body) in enumerate(steps):
    x = 0.72 + i * 2.97
    rect(s, x, 1.55, 2.69, 2.55, C["card"])
    circle(s, x + 0.3, 1.85, 0.4, C["deep"])
    text(s, x + 0.3, 1.90, 0.4, 0.4, str(i + 1), size=13, bold=True,
         colour=C["white"], align=PP_ALIGN.CENTER)
    text(s, x + 0.3, 2.4, 2.09, 0.55, title, size=14.5, bold=True)
    text(s, x + 0.3, 2.95, 2.09, 1.1, body, size=10.8, colour=C["grey"], spacing=1.2)
rect(s, 0.72, 4.35, 11.89, 2.35, C["ink"])
text(s, 1.12, 4.58, 4.0, 0.26, "THE KEY IDEA", size=10.5, bold=True, colour=C["green"])
text(s, 1.12, 4.86, 5.6, 0.55, "The frame is the scale", size=20, bold=True, colour=C["white"])
text(s, 1.12, 5.5, 6.1, 1.1,
     "A piece covering 62% of the frame's pixels is 62% of a ₹500's 99.00 cm². Camera distance, "
     "lens and zoom all cancel out, because both sides of the ratio scale together.",
     size=12, colour=C["pale"], spacing=1.25)
text(s, 7.62, 4.58, 4.6, 0.26, "CLASSICAL, NOT LEARNED", size=10.5, bold=True, colour=C["green"])
text(s, 7.62, 4.9, 4.6, 1.7,
     "Background plane fitting, Otsu thresholding, hysteresis, morphological cleanup, connected "
     "components. Every step is inspectable and explains itself in the audit trail — which a "
     "learned model could not.",
     size=11.5, colour=C["pale"], spacing=1.25)

# ---------------------------------------------------------------- slide 3
s = prs.slides.add_slide(BLANK)
eyebrow(s, "Under the hood")
heading(s, "Six things that went wrong, and stayed fixed")
bugs = [
    ("A shadow across the desk", C["red"],
     "A single background colour under-measured a real piece by 18.9 cm². Fixed with a per-channel background plane fitted across the frame."),
    ("Otsu cut an intact note in half", C["red"],
     "A whole soiled note filled the frame; Otsu invented a split anyway. Now gated on visible background before it is allowed to run."),
    ("Wrong denomination, silently paid", C["red"],
     "Auto colour-detection confused ₹200 for ₹500 — a ₹300 error with a perfect measurement behind it. The app now objects instead."),
    ("Warned, and paid anyway", C["amber"],
     "A capture flagged its frame overfilled nine times over and still paid ₹50; another flagged its surface too pale and paid ₹500. Flags now withhold the verdict."),
    ("Three pieces measured as one", C["amber"],
     "Touching fragments read as a single note and overpaid by ₹250. Cross-checked against the piece count before valuing."),
    ("Half value where the rules say full", C["deep"],
     "Rule 8(2)(iv) was never implemented: a note torn cleanly in two, each half over 40%, is payable in full. The app was paying half."),
]
for i, (title, bar, body) in enumerate(bugs):
    col, row = i % 2, i // 2
    x = 0.72 + col * 6.09
    y = 1.5 + row * 1.72
    rect(s, x, y, 5.81, 1.58, C["card"])
    rect(s, x + 0.28, y + 0.22, 0.1, 1.1, bar)
    text(s, x + 0.52, y + 0.18, 5.01, 0.4, title, size=13, bold=True)
    text(s, x + 0.52, y + 0.58, 5.01, 0.95, body, size=10.3, colour=C["grey"], spacing=1.2)

# ---------------------------------------------------------------- slide 4
s = prs.slides.add_slide(BLANK)
eyebrow(s, "Trustworthy by construction")
heading(s, "Built to say when it might be wrong")
guards = [
    ("Borderline", C["amber"],
     "Flags any note within 2 cm² of a statutory threshold — close enough that alignment error could flip the verdict."),
    ("Verdict certain", C["deep"],
     "Re-measures at nudged thresholds. A band crossing a boundary is marked unsafe to act on."),
    ("Quality gates", C["slate"],
     "Each maps to a physical fix, not an error code. Three of them withhold the verdict outright rather than printing a caveat under a payout."),
    ("Audit trail", C["ink"],
     "Every capture writes the photo plus every number behind the verdict, including which rule was applied and what the alternative would have paid."),
]
for i, (title, bar, body) in enumerate(guards):
    x = 0.72 + i * 2.97
    rect(s, x, 1.5, 2.71, 2.55, C["card"])
    rect(s, x + 0.3, 1.78, 0.55, 0.14, bar)
    text(s, x + 0.3, 2.05, 2.11, 0.45, title, size=14, bold=True)
    text(s, x + 0.3, 2.55, 2.11, 1.35, body, size=10.5, colour=C["grey"], spacing=1.2)
rect(s, 0.72, 4.35, 11.89, 2.35, C["mint"])
text(s, 1.12, 4.58, 6.0, 0.26, "HOW WE KNOW IT WORKS", size=10.5, bold=True, colour=C["deep"])
for i, (n, label) in enumerate([("165", "tests"), ("0", "failures"),
                                ("0.09 cm²", "worst fixture error"), ("3", "kinds of test")]):
    x = 1.12 + i * 2.87
    text(s, x, 4.95, 2.57, 0.55, n, size=28, bold=True)
    text(s, x, 5.5, 2.57, 0.35, label, size=11.5, colour=C["grey"])
text(s, 1.12, 6.05, 11.09, 0.55,
     "Pure-rules tests sweep every denomination across every possible area. Synthetic fixtures "
     "check the vision pipeline against known answers. Real photographs guard the calibration.",
     size=10.8, colour=C["grey"], spacing=1.2)

# ---------------------------------------------------------------- slide 5
s = prs.slides.add_slide(BLANK)
rect(s, 0, 0, 13.34, 7.5, C["ink"])
circle(s, 10.4, 3.9, 4.6, C["panel"])
text(s, 0.72, 0.55, 11.89, 0.28, "WHERE IT STANDS", size=11, bold=True, colour=C["green"])
text(s, 0.72, 0.86, 11.0, 0.75, "The next work is evidence, not features",
     size=28, bold=True, colour=C["white"])
rect(s, 0.72, 1.75, 5.81, 3.55, C["panel"])
text(s, 1.07, 1.98, 4.0, 0.26, "WORKING", size=10.5, bold=True, colour=C["green"])
text(s, 1.07, 2.32, 5.2, 2.85, [
    "All four RBI categories, in the Bank's own wording",
    "Live measurement in the viewfinder, ~5 times a second",
    "Denomination reading that objects when the choice looks wrong",
    "Mismatched notes valued as two separate notes, seam placed by the operator",
    "Rule 8(2)(iv): one note in two pieces, each over 40%, paid in full",
    "Rule 8(1) for ₹10 and ₹20: one threshold, and no half value at all",
    "Runs entirely offline — no image ever leaves the phone",
], size=11.5, colour=C["pale2"], spacing=1.35, space_after=6)
rect(s, 6.81, 1.75, 5.81, 3.55, C["panel"])
text(s, 7.16, 1.98, 4.0, 0.26, "OPEN QUESTIONS", size=10.5, bold=True, colour=C["amber"])
text(s, 7.16, 2.32, 5.1, 2.85, [
    "No validation set — never checked against an officer's own adjudication",
    "A capture measured a large visible tear as fully intact; undiagnosed",
    "The two-piece flow is unit-tested but never run on a real torn note",
    "No check that the thing measured is a banknote — a blank sheet measured 84.5% of a ₹500",
    "Debug-signed build; not yet distributable",
], size=11.5, colour=C["pale2"], spacing=1.35, space_after=6)
text(s, 0.72, 5.55, 11.89, 0.5,
     "Detection working says nothing about whether a note that is 60% intact measures 60%.",
     size=14.5, bold=True, colour=C["green"])
text(s, 0.72, 6.05, 11.89, 0.4,
     "Next: build a real validation set against officer adjudications before any release.",
     size=12, colour=C["mute2"])

out = "/Users/priyamkeshri/Downloads/MAAN.pptx"
prs.save(out)
print("saved", out)
