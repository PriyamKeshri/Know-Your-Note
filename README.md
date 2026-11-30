# Know Your Note

An Android app that photographs a damaged Indian banknote against a scale drawn on screen,
measures how much of it survives, and applies the Reserve Bank of India (Note Refund) Rules, 2009
to report what should be paid for it.

The rectangle on screen is drawn at the note's real published dimensions, so it *is* the scale.
A piece covering 62% of the rectangle is 62% of the note's area — camera distance, lens and zoom
cancel out, because both sides of the ratio scale together. There is no calibration card.

> **This is not an official Reserve Bank of India tool.** It produces an indicative measurement to
> speed up and document a decision. Final adjudication of a damaged note rests with the banks or
> Issue Office of RBI. The app does not establish that a note is genuine and does not detect
> forged or counterfeit notes.

## What it adjudicates

| Category | Handling |
|---|---|
| **Soiled** | Full face value. Nothing is measured. |
| **Mutilated** | Type I (a portion missing) and Type II (more than two pieces) are **measured by area**. Type III (mismatched) is valued as two claims at ₹50 and above, on the larger half alone below it. |
| **Imperfect** | Same tables as mutilated, but the decision is the bank's. |
| **Special procedure** | Brittle, burnt or stuck together. Not handled — referred to an officer. |

"Type I / II / III" is the app's shorthand; the Rules define the conditions in rule 2(g) and 2(h),
and every report carries the rule beside the shorthand.

## The rules it applies

The definitions, rule 8(2), Table 2 and rule 9 were checked against the published text of the
Rules as amended in 2018; Table 2's areas and thresholds match it line by line.

- **Rule 8(1)**, Table 1, below ₹50 — one threshold, no half value.
- **Rule 8(2)**, Table 2, ₹50 and above — full value above 80% of the note, half value from 40% to
  80%, nothing below 40%, always on the single largest undivided piece.
- **Rule 8(2)(iv)** — a note in two pieces of the same note, each at least 40%, is paid in full.
- **Rule 9** — mismatched notes: two separate claims at ₹50 and above, the larger half only below.
- **Rule 6(3)** — statutory bars, on the operator's declaration; the claim is rejected whatever
  the area measured.

## What it checks

The app refuses a figure in one case only: when it cannot establish that a banknote was
photographed at all — nothing large enough in the frame, an object that fills the frame but is not
the shape of the selected denomination, or no printing found anywhere.

Every other fault is published **beside** the figure, so the reader sees both the number and what
is wrong with it:

- **Note outside the rectangle** — adjudicated on the photograph as taken; the figure reads low by
  whatever lay outside, and is never reported as certain.
- **Pale surface** — unprinted paper is lost against a pale desk, so the figure reads low.
- **Pieces touching** — a note declared in more than two pieces that the camera sees as one sheet.
- **A taped join** — a line found running across the note where two pieces meet, which the mask
  never separated. The scan rejects the note's own printed border, and declines to run when the
  note overflows the frame.

Every capture writes the photograph and a JSON record of every number behind the result: the mask
source, the uncertainty band, the checks that ran, and what each of them found.

## Where it stands

- **Not yet validated against an officer's adjudication.** Every threshold is set from a small set
  of fixtures; treat figures accordingly.
- **Bent notes** are not detected. Two hand-written detectors were tried and failed; the contract
  for a learned one is in `core/…/ml/Flatness.kt`.
- **Piece counting** is not reliable — the colour mask can fragment a note into more pieces than it
  is in.
- **MobileSAM** was tried as the mask source and removed after it returned a partial mask on a real
  capture. What it did, and the test that must exist before a model is tried again, is recorded in
  `core/…/ml/NoteLocator.kt`.

`ml/` holds a dataset, training and export pipeline for learned masks and flatness. It is unused
until there are labelled captures; `python3 ml/dataset.py` states what is missing.

## Build

Needs JDK 17 and the Android SDK.

```bash
./gradlew :core:test           # 208 tests, no device needed
./gradlew :app:assembleDebug
```

## Layout

```
core/…/rules/     statutory engine
core/…/vision/    segmenter, join detector, shape check
core/…/ml/        contracts a learned model must satisfy
app/              Android UI, camera and report writer
ml/               dataset, training, evaluation, export
tools/            badge and document generators
```
