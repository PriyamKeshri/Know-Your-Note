"""Renders the PARIMAAN technical interview to PDF, in the layout of the original."""
import os, sys
from reportlab.lib.pagesizes import A4
from reportlab.lib.units import mm
from reportlab.lib.colors import HexColor
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.enums import TA_JUSTIFY
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (BaseDocTemplate, PageTemplate, Frame, Paragraph, Image,
                                Spacer, KeepTogether, Table, TableStyle, PageBreak)

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from content_a import SECTIONS_A
from content_b import SECTIONS_B

SECTIONS = SECTIONS_A + SECTIONS_B

# Noto Serif / Noto Sans Mono, SIL Open Font Licence 1.1 — embeddable without question.
pdfmetrics.registerFont(TTFont("Serif", os.path.join(HERE, "NotoSerif-Regular.ttf")))
pdfmetrics.registerFont(TTFont("Serif-Bold", os.path.join(HERE, "NotoSerif-Bold.ttf")))
pdfmetrics.registerFont(TTFont("Serif-Italic", os.path.join(HERE, "NotoSerif-Italic-Static.ttf")))
pdfmetrics.registerFont(TTFont("Mono", os.path.join(HERE, "NotoSansMono-Regular.ttf")))
# Noto Serif carries no Devanagari, so the one Devanagari word needs its own face or it
# renders as blanks. Same family, same licence.
pdfmetrics.registerFont(TTFont("SerifDeva", os.path.join(HERE, "NotoSerifDeva-Regular.ttf")))
pdfmetrics.registerFontFamily("Serif", normal="Serif", bold="Serif-Bold", italic="Serif-Italic")

# The app's own tokens. Green is deliberately absent: since the palette moved to indigo, green
# means full value and amber means half, and spending either on document furniture would put a
# verdict colour where no verdict is being reported.
INK   = HexColor("#191C22")      # onSurface
BRAND = HexColor("#2F4FA8")      # light-theme primary
GREY  = HexColor("#565D6B")      # onSurfaceVariant
RULE  = HexColor("#DDE1E8")      # outlineVariant
CARD  = HexColor("#EEF0F4")      # surfaceVariant
BAR   = HexColor("#12161F")      # the badge's ink ring

TITLE = "MAAN — A Technical Interview"
FOOT  = "Indicative documentation — not an official Reserve Bank of India publication"

body = ParagraphStyle("body", fontName="Serif", fontSize=9.6, leading=14.6,
                      textColor=INK, alignment=TA_JUSTIFY, spaceAfter=7)
q    = ParagraphStyle("q", fontName="Serif-Bold", fontSize=11.2, leading=15.5,
                      textColor=BRAND, spaceBefore=11, spaceAfter=5)
code = ParagraphStyle("code", fontName="Mono", fontSize=7.9, leading=11.6,
                      textColor=HexColor("#24292F"))
note = ParagraphStyle("note", fontName="Serif-Italic", fontSize=9.3, leading=14.0,
                      textColor=HexColor("#3D4A55"))
h1   = ParagraphStyle("h1", fontName="Serif-Bold", fontSize=30, leading=35, textColor=INK)
h2   = ParagraphStyle("h2", fontName="Serif-Bold", fontSize=15.5, leading=20, textColor=BRAND)
lead = ParagraphStyle("lead", fontName="Serif", fontSize=11, leading=17, textColor=HexColor("#3D4A55"))
seclbl = ParagraphStyle("seclbl", fontName="Serif-Bold", fontSize=8.4, leading=11,
                        textColor=BRAND, spaceAfter=2)
sectitle = ParagraphStyle("sectitle", fontName="Serif-Bold", fontSize=17, leading=22,
                          textColor=INK, spaceAfter=9)
tocsec = ParagraphStyle("tocsec", fontName="Serif-Bold", fontSize=10, leading=14, textColor=INK)
tocnum = ParagraphStyle("tocnum", fontName="Serif-Bold", fontSize=10, leading=14, textColor=BRAND)
tocq   = ParagraphStyle("tocq", fontName="Serif", fontSize=9, leading=14, textColor=GREY)


def esc(t):
    """Escape for reportlab, but let the one inline markup tag we use survive.

    The Devanagari runs need <font name="SerifDeva">, because Noto Serif has no Devanagari
    coverage and would render them as blanks."""
    t = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return (t.replace('&lt;font name="SerifDeva"&gt;', '<font name="SerifDeva">')
             .replace("&lt;/font&gt;", "</font>"))


def code_block(text):
    rows = [[Paragraph(esc(line) or "&nbsp;", code)] for line in text.split("\n")]
    t = Table(rows, colWidths=[152 * mm])
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), CARD),
        ("LINEBEFORE", (0, 0), (0, -1), 1.6, BAR),
        ("LEFTPADDING", (0, 0), (-1, -1), 9),
        ("RIGHTPADDING", (0, 0), (-1, -1), 6),
        ("TOPPADDING", (0, 0), (-1, -1), 0.6),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 0.6),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
    ]))
    return t


def note_block(text):
    t = Table([[Paragraph(esc(text), note)]], colWidths=[152 * mm])
    t.setStyle(TableStyle([
        ("LINEBEFORE", (0, 0), (0, -1), 1.6, HexColor("#C9D4DD")),
        ("LEFTPADDING", (0, 0), (-1, -1), 10),
        ("RIGHTPADDING", (0, 0), (-1, -1), 2),
        ("TOPPADDING", (0, 0), (-1, -1), 3),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3),
    ]))
    return t


def furniture(canvas, doc):
    canvas.saveState()
    if doc.page > 1:
        canvas.setFont("Serif", 7.6)
        canvas.setFillColor(GREY)
        canvas.drawString(24 * mm, A4[1] - 17 * mm, TITLE)
        canvas.setStrokeColor(RULE); canvas.setLineWidth(0.5)
        canvas.line(24 * mm, A4[1] - 19.5 * mm, A4[0] - 24 * mm, A4[1] - 19.5 * mm)
        canvas.setFont("Serif", 7.4)
        canvas.drawString(24 * mm, 13 * mm, FOOT)
        canvas.drawRightString(A4[0] - 24 * mm, 13 * mm, str(doc.page))
    canvas.restoreState()


doc = BaseDocTemplate("/Users/priyamkeshri/Downloads/MAAN-Technical-Interview.pdf",
                      pagesize=A4, title=TITLE, author="Priyam Keshri",
                      leftMargin=24 * mm, rightMargin=24 * mm,
                      topMargin=26 * mm, bottomMargin=20 * mm)
doc.addPageTemplates([PageTemplate(id="main",
                                   frames=[Frame(doc.leftMargin, doc.bottomMargin,
                                                 doc.width, doc.height, id="f")],
                                   onPage=furniture)])

# ---------------------------------------------------------------- title page
BADGE = os.path.expanduser("~/Downloads/MAAN-logo/MAAN-logo-512.png")
story = []
if os.path.exists(BADGE):
    story += [Spacer(1, 34 * mm), Image(BADGE, 30 * mm, 30 * mm, mask="auto"), Spacer(1, 6 * mm)]
else:
    story += [Spacer(1, 62 * mm)]
story += [Paragraph("MAAN", h1),
          Spacer(1, 1 * mm),
          Paragraph("A Technical Interview", h2),
          Spacer(1, 7 * mm),
          Paragraph("An in-depth walkthrough of an Android application that measures damaged Indian "
                    "banknotes against the Reserve Bank of India (Note Refund) Rules, 2009, in "
                    "question-and-answer form — the architecture, the measurement pipeline, the "
                    "calibration decisions, the statutory rule it was found to be missing, and the "
                    "bugs that shaped them.", lead),
          Spacer(1, 12 * mm)]

nq = sum(len(qs) for _, qs in SECTIONS)
facts = [
    ("Name", '<font name="SerifDeva">मान</font> — value, measure; '
             'Measurement And Adjudication of Notes'),
    ("Scope", "Shared measurement core and Android application"),
    ("Denominations", "₹10 and ₹20 on rule 8(1); ₹50, ₹100, ₹200 and ₹500 on rule 8(2)"),
    ("Statutory basis", "RBI (Note Refund) Rules, 2009. Rule 8(2), ₹50 and above: >80% full value, "
                        "40–80% half, <40% rejected, with rule 8(2)(iv) for a note in two pieces. "
                        "Rule 8(1), below ₹50: one threshold and no half value. Rule 6(3) bars."),
    ("Questions", f"{nq} across {len(SECTIONS)} sections"),
    ("Test suite", "142 tests, 0 failures"),
]
rows = [[Paragraph(k, ParagraphStyle("k", fontName="Serif-Bold", fontSize=8.8, leading=12.5,
                                     textColor=BRAND)),
         Paragraph(v, ParagraphStyle("v", fontName="Serif", fontSize=8.8, leading=12.5,
                                     textColor=INK))] for k, v in facts]
t = Table(rows, colWidths=[34 * mm, 118 * mm])
t.setStyle(TableStyle([
    ("LINEABOVE", (0, 0), (-1, 0), 0.6, RULE),
    ("LINEBELOW", (0, -1), (-1, -1), 0.6, RULE),
    ("TOPPADDING", (0, 0), (-1, -1), 3.2),
    ("BOTTOMPADDING", (0, 0), (-1, -1), 3.2),
    ("LEFTPADDING", (0, 0), (-1, -1), 0),
    ("VALIGN", (0, 0), (-1, -1), "TOP"),
]))
story += [t, PageBreak()]

# ---------------------------------------------------------------- contents
story += [Paragraph("Contents", sectitle), Spacer(1, 3 * mm)]
toc_rows = []
for i, (name, qs) in enumerate(SECTIONS, 1):
    toc_rows.append([Paragraph(f"{i:02d}", tocnum),
                     Paragraph(name, tocsec),
                     Paragraph(f"{len(qs)} question{'s' if len(qs) != 1 else ''}", tocq)])
t = Table(toc_rows, colWidths=[12 * mm, 110 * mm, 30 * mm])
t.setStyle(TableStyle([
    ("TOPPADDING", (0, 0), (-1, -1), 4),
    ("BOTTOMPADDING", (0, 0), (-1, -1), 4),
    ("LEFTPADDING", (0, 0), (-1, -1), 0),
    ("VALIGN", (0, 0), (-1, -1), "TOP"),
    ("LINEBELOW", (0, 0), (-1, -2), 0.4, HexColor("#EDF1F4")),
]))
story += [t, PageBreak()]

# ---------------------------------------------------------------- body
for i, (name, qs) in enumerate(SECTIONS, 1):
    story.append(KeepTogether([
        Paragraph(f"SECTION {i:02d}", seclbl),
        Paragraph(name, sectitle),
    ]))
    for question, blocks in qs:
        flow = [Paragraph(esc(question), q)]
        for kind, text in blocks:
            if kind == "p":
                flow.append(Paragraph(esc(text), body))
            elif kind == "code":
                flow += [Spacer(1, 2), code_block(text), Spacer(1, 6)]
            elif kind == "note":
                flow += [Spacer(1, 2), note_block(text), Spacer(1, 7)]
        # keep the question with its first block so a heading never ends a page alone
        story.append(KeepTogether(flow[:2]))
        story += flow[2:]
    story.append(Spacer(1, 5 * mm))

doc.build(story)
print("questions:", nq, "sections:", len(SECTIONS))
