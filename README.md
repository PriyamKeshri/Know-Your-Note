<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/banner-dark.png">
    <source media="(prefers-color-scheme: light)" srcset=".github/assets/banner-light.png">
    <img alt="Know Your Note. Measures a damaged banknote and applies the RBI (Note Refund) Rules, 2009." src=".github/assets/banner-light.png" width="100%">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/PriyamKeshri/Know-Your-Note/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/PriyamKeshri/Know-Your-Note?label=release&color=2F4FA8"></a>
  <img alt="Android 8.0 or later" src="https://img.shields.io/badge/Android-8.0%2B-3A5CC4?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0-5B6577?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-5B6577?logo=jetpackcompose&logoColor=white">
  <img alt="Works offline" src="https://img.shields.io/badge/works-offline-5B6577">
</p>

<p align="center">
  <a href="#screenshots"><b>Screenshots</b></a> ·
  <a href="#how-it-works"><b>How it works</b></a> ·
  <a href="#photographing-a-note"><b>Photographing a note</b></a> ·
  <a href="#the-rules-it-applies"><b>Rules</b></a> ·
  <a href="#what-it-checks"><b>Checks</b></a> ·
  <a href="#install"><b>Install</b></a> ·
  <a href="#build"><b>Build</b></a>
</p>

An Android app that photographs a damaged Indian banknote against a scale drawn on screen,
measures how much of it survives, and applies the Reserve Bank of India (Note Refund) Rules, 2009
to report what should be paid for it.

> [!IMPORTANT]
> **This is not an official Reserve Bank of India tool.** It produces an indicative measurement to
> speed up and document a decision. Final adjudication of a damaged note rests with the banks or
> Issue Office of RBI. The app does not establish that a note is genuine and does not detect
> forged or counterfeit notes.

## Screenshots

| Choose the category | Steps before photographing | Select the denomination | How the value is decided |
|:-:|:-:|:-:|:-:|
| <picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshots/home-dark.png"><img src=".github/assets/screenshots/home-light.png" width="170" alt="Home screen listing the soiled, mutilated and imperfect categories"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshots/steps-dark.png"><img src=".github/assets/screenshots/steps-light.png" width="170" alt="Mutilated banknote screen with the steps before photographing and the three types"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshots/denomination-dark.png"><img src=".github/assets/screenshots/denomination-light.png" width="170" alt="Denomination picker"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshots/value-dark.png"><img src=".github/assets/screenshots/value-light.png" width="170" alt="Value bands for notes of 50 rupees and above and below 50 rupees"></picture> |

## How it works

The rectangle on screen is drawn at the note's real published dimensions, so it *is* the scale.
A piece covering 62% of the rectangle is 62% of the note's area — camera distance, lens and zoom
cancel out, because both sides of the ratio scale together. There is no calibration card.

```mermaid
flowchart LR
    A["Photograph the note<br/>inside the rectangle"] --> B["Measure each piece<br/>against the rectangle"]
    B --> C{"A banknote<br/>in the frame?"}
    C -- "No" --> N["No banknote<br/>in the frame"]
    C -- "Yes" --> D["Apply the Rules"]
    D --> E["Figure, with every<br/>fault beside it"]
```

## Photographing a note

1. Place the note flat on a plain, evenly lit surface that is distinctly darker than the note.
   A pale surface understates the area measured.
2. Align the surviving edges of the note with the rectangle on the screen. The rectangle serves as
   the scale.
3. Separate the pieces within the rectangle. Pieces that touch or overlap are measured as one.

> [!TIP]
> In poor light, switch on the device torch. Avoid glare on the note.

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

| Rule | Covers | Effect |
|---|---|---|
| **8(1)**,&nbsp;Table&nbsp;1 | Below ₹50 | One threshold, no half value. |
| **8(2)**,&nbsp;Table&nbsp;2 | ₹50 and above | Full value above 80% of the note, half value from 40% to 80%, nothing below 40%, always on the single largest undivided piece. |
| **8(2)(iv)** | A note in two pieces | A note in two pieces of the same note, each at least 40%, is paid in full. |
| **9** | Mismatched notes | Two separate claims at ₹50 and above, the larger half only below. |
| **6(3)** | Statutory bars | On the operator's declaration, the claim is rejected whatever the area measured. |

> [!NOTE]
> The definitions, rule 8(2), Table 2 and rule 9 were checked against the published text of the
> Rules as amended in 2018; Table 2's areas and thresholds match it line by line.

## What it checks

The app refuses a figure in one case only: when it cannot establish that a banknote was
photographed at all — nothing large enough in the frame, an object that fills the frame but is not
the shape of the selected denomination, or no printing found anywhere.

Every other fault is published **beside** the figure, so the reader sees both the number and what
is wrong with it:

| Fault | What it means |
|---|---|
| **Note outside the rectangle** | Adjudicated on the photograph as taken; the figure reads low by whatever lay outside, and is never reported as certain. |
| **Pale surface** | Unprinted paper is lost against a pale desk, so the figure reads low. |
| **Pieces touching** | A note declared in more than two pieces that the camera sees as one sheet. |
| **A taped join** | A line found running across the note where two pieces meet, which the mask never separated. The scan rejects the note's own printed border, and declines to run when the note overflows the frame. |

The app also reads the printed value on the note and flags it if it differs from the denomination
selected.

Every capture writes the photograph and a JSON record of every number behind the result: the mask
source, the uncertainty band, the checks that ran, and what each of them found.

## Where it stands

> [!WARNING]
> **Not yet validated against an officer's adjudication.** Every threshold is set from a small set
> of fixtures; treat figures accordingly.

- **Bent notes** are not detected. Two hand-written detectors were tried and failed; the contract
  for a learned one is in `core/…/ml/Flatness.kt`.
- **Piece counting** is not reliable — the colour mask can fragment a note into more pieces than it
  is in.
- **MobileSAM** was tried as the mask source and removed after it returned a partial mask on a real
  capture. What it did, and the test that must exist before a model is tried again, is recorded in
  `core/…/ml/NoteLocator.kt`.

`ml/` holds a dataset, training and export pipeline for learned masks and flatness. It is unused
until there are labelled captures; `python3 ml/dataset.py` states what is missing.

## Install

<a href="https://github.com/PriyamKeshri/Know-Your-Note/releases/latest"><img alt="Download the APK" src="https://img.shields.io/badge/Download-APK-2F4FA8?style=for-the-badge&logo=android&logoColor=white"></a>

- Android 8.0 or later, 64-bit ARM.
- Download the APK from the [latest release](https://github.com/PriyamKeshri/Know-Your-Note/releases/latest)
  and allow installs from this source when prompted.
- The release build is debug-signed for testing, not signed for store distribution.
- The app asks for the camera and has no internet permission.

## Build

Needs JDK 17 and the Android SDK.

```bash
./gradlew :core:test           # 208 tests, no device needed
./gradlew :app:assembleDebug
```

Built with Kotlin, Jetpack Compose and Material 3, CameraX, and ML Kit's on-device text recognition.

## Layout

```
core/…/rules/     statutory engine
core/…/vision/    segmenter, join detector, shape check
core/…/ml/        contracts a learned model must satisfy
app/              Android UI, camera and report writer
ml/               dataset, training, evaluation, export
tools/            badge, banner and document generators
```

---

<p align="center">
  <sub>Developed by Priyam Keshri · Not an official Reserve Bank of India tool</sub>
</p>
