"""MAAN technical interview — sections 07-12."""

P, C, N = "p", "code", "note"

SECTIONS_B = [
 ("Identifying the Denomination", [
  ("Why is the denomination never inferred silently?", [
   (P, "Because face value multiplies straight into the payout. A perfect measurement on the wrong "
       "denomination is a wrong payment with no symptom — the area is right, the percentage is right, "
       "the rupee figure is wrong."),
   (P, "An early colour-based classifier confused a ₹200 for a ₹500. The measurement was excellent. "
       "The answer was out by ₹300."),
  ]),
  ("So what does the app do instead?", [
   (P, "It reads the printed value off the note in the viewfinder with ML Kit text recognition, and "
       "offers that as the selection. The operator confirms or overrides. The report records which of "
       "the two happened."),
   (P, "Reading the printed number is a far stronger signal than colour: it is the denomination stated "
       "by the note itself, not inferred from a hue that fades, dirties and shifts under the counter "
       "lighting of any given branch."),
  ]),
  ("What is ColourCrossCheck for, if colour is not trusted?", [
   (P, "It is not used to choose the denomination. It is used to object to one. If the operator picks "
       "₹500 and the note in frame looks nothing like a ₹500, the app says so rather than measuring "
       "obediently."),
   (P, "Colour is a poor classifier and a decent contradiction detector. Those are different jobs and "
       "the app uses it only for the second."),
  ]),
  ("ML Kit brings dependencies. Does that cost anything?", [
   (P, "It does, and it is worth stating plainly. The app declares exactly one permission of its own, "
       "CAMERA. But the built APK also requests INTERNET and ACCESS_NETWORK_STATE, which arrive through "
       "ML Kit's bundled Google datatransport telemetry stack."),
   (P, "No image is affected: the text recognition model is the bundled on-device variant, so the "
       "photograph never leaves the phone. But an offline measurement tool that ships with network "
       "access will attract a question at review, and the answer should be ready rather than "
       "improvised."),
  ]),
 ]),

 ("Quality Gates and Calibration", [
  ("What do the quality gates check?", [
   (P, "Whether the note overflows the frame, whether there is enough contrast between paper and "
       "surface to segment at all, and whether the detected edge is stable. Each maps to something the "
       "operator can physically do — move back, change the mat, hold steadier — rather than to an error "
       "code."),
  ]),
  ("Tell me about the guard that never fired.", [
   (P, "The frame-overflow gate had a threshold set by reasoning rather than measurement. When the "
       "captures that had actually failed were plotted against it, every one of them sat below the "
       "threshold. The guard had never fired, and could not have."),
   (P, "Recalibrating against the real distribution put the boundary in the empty gap between good and "
       "bad captures, with roughly a fivefold margin on each side. OverflowCalibrationTest pins it "
       "there."),
   (N, "A guard nobody has seen fire is not a guard. It is a comment with a runtime cost."),
  ]),
  ("Was there a fix you built and then removed?", [
   (P, "Yes, and it is the more useful story. Dark printing near a torn edge can be read as background, "
       "so a reclamation step was written to recover it. It was plausible, it was tested, and when the "
       "measurements were compared with the step enabled and disabled, they were identical in every "
       "case."),
   (P, "The rule declined to reclaim ink abutting outside surface, which is precisely the reported "
       "case. It was reverted rather than shipped as unproven complexity."),
   (N, "A fix that cannot be shown to change any measurement is not a fix, however reasonable its "
       "premise."),
  ]),
  ("What does the audit trail contain?", [
   (P, "The cropped photograph, and a JSON record of every number behind the verdict: measured area, "
       "uncertainty band, piece areas, thresholds used, the denomination and who chose it, the declared "
       "damage type, the capture dimensions, and which statutory rule was applied."),
   (P, "Where an exception rule was applied, the record also carries what the ordinary ladder would have "
       "paid, so an auditor can see both figures rather than having to reconstruct the alternative."),
  ]),
 ]),

 ("Two Notes, or One?", [
  ("A mismatched note used to be refused. What changed?", [
   (P, "The reasoning behind the refusal was that a mismatched note's surviving area is a meaningless "
       "number — you could hold 100% of a rectangle of paper and be looking at two halves of two "
       "different notes."),
   (P, "That is true of the assembly, but not of the halves. Each half is a claim against a whole note "
       "of its own, so each is adjudicated against the full denomination. Two halves surviving at 40–80% "
       "each therefore pay half value twice, coming to full face value between them — and the other "
       "halves of those two notes can still be presented separately without anyone being paid twice."),
   (C, "fun adjudicate(\n"
       "    denomination: Denomination,\n"
       "    halves: List<HalfMeasurement>,\n"
       "): MismatchedAdjudication"),
   (P, "The total is deliberately not capped at one note's face value. A cap would be right if this "
       "were one note; it is not."),
  ]),
  ("Then what stops a runaway figure?", [
   (P, "exceedsOneNote. Two halves cannot physically cover more than one note's area, so if the "
       "measured halves sum past that, the pieces overlapped or ran outside the frame. It is reported "
       "rather than silently corrected, because the fault is in the photograph and only the operator "
       "can fix it."),
  ]),
  ("The app cannot read serial numbers. How is it entitled to treat halves as two notes?", [
   (P, "It is not, on its own. It asks. The operator confirms that the halves carry different serial "
       "numbers before the camera opens, and every result carries the statement that the valuation "
       "rests on that confirmation and that the app does not read serial numbers."),
   (P, "The report records serialNumbersReadByApp: false. The provenance of the claim travels with the "
       "figure."),
  ]),
  ("Describe the rule 8(2)(iv) gap and how it was found.", [
   (P, "It was found by reading the Note Refund Rules while sourcing material for something else "
       "entirely. Rule 8(2)(iv) reads:"),
   (N, "if the claim of mutilated notes of rupees fifty and above denominations consist of a note "
       "composed of two pieces of the same note and the two pieces, individually have an area equal to "
       "or more than 40 percent of the total area of the note in that denomination, then the claim may "
       "be refunded for full value of the note"),
   (P, "The app implemented only the largest-undivided-piece ladder. So a ₹500 torn cleanly in half — "
       "the commonest damage there is — measured 50% on its largest piece, landed in the 40–80% band, "
       "and paid ₹250. The rules say ₹500. The app was underpaying at the counter in the most ordinary "
       "case imaginable."),
   (C, "val threshold = denomination.halfValueMinCm2.toDouble()\n"
       "val eligible = ordered.size == 2 && denomination.faceValue >= MIN_FACE_VALUE\n"
       "val qualifies = eligible && ordered.all { it.areaCm2 >= threshold }"),
   (P, "The 40% test uses the published halfValueMinCm2 rather than a freshly computed 40%, for the "
       "same reason the ladder does: 40% of 99.00 is 39.6, and the table says 40. A test pins that "
       "distinction."),
  ]),
  ("How does the operator's answer route the note?", [
   (P, "A note that comes out of the segmenter in exactly two pieces sits on a fork the photograph "
       "cannot resolve. Same note, and rule 8(2)(iv) may pay it in full. Two different notes, and it is "
       "a mismatched note where each half is its own claim. Only the serial numbers separate those, so "
       "the app asks once, after measurement, and records the answer."),
   (P, "The decision itself lives in core as TwoPieceFork.applies, tested apart from the camera, "
       "because it selects which statutory rule values the note."),
  ]),
  ("Could this rule ever reduce a payout?", [
   (P, "No, and that is asserted rather than assumed. Where the rule does not apply — a piece under "
       "40%, three pieces, a single piece, a denomination below ₹50 — the result carries the ordinary "
       "ladder's verdict unchanged. A sweep over roughly 1,700 piece combinations asserts that the "
       "payout is always greater than or equal to what the largest piece alone would have earned."),
   (N, "It is an exception that raises a payout. If it can ever lower one, it is wrong."),
  ]),
 ]),

 ("Testing", [
  ("What is in the suite?", [
   (P, "165 tests across 29 classes, in three kinds. Pure-rules tests sweep every denomination across "
       "every possible area and assert properties rather than examples. Synthetic fixture tests build "
       "images with known answers and check the vision pipeline recovers them. A small number of real "
       "photographs guard the calibration that only real data can justify."),
  ]),
  ("Give an example of a test that would catch a plausible regression.", [
   (P, "TwoPieceNoteRulesTest asserts not only that a note torn in half pays full value, but that the "
       "ordinary ladder would have paid half on the same input. If someone were to collapse rule "
       "8(2)(iv) back into the ladder, a test that only checked the ladder would still pass. This one "
       "fails."),
   (P, "Testing that two code paths disagree, where the whole point is that they disagree, is worth "
       "more than testing either path alone."),
  ]),
  ("How is the vision pipeline tested without a device?", [
   (P, "Fixtures are generated: an image with a known note-shaped region of known area on a known "
       "background, run through the real pipeline, with the measured area compared against the "
       "constructed answer. The worst error across the fixture set is 0.09 cm²."),
   (P, "That number is a floor on accuracy, not a claim about real notes. A synthetic fixture has "
       "perfect lighting and a perfect edge."),
  ]),
  ("What is not tested?", [
   (P, "The end-to-end camera path. The rules, the fork and the payout arithmetic are covered, and the "
       "app installs and runs, but the two-piece confirmation has never been exercised from a real "
       "photograph of a genuinely torn note — the emulator cannot stage one."),
   (P, "Saying so is more useful than a coverage percentage that implies otherwise."),
  ]),
 ]),

 ("The Android Layer", [
  ("How is the UI organised?", [
   (P, "Jetpack Compose throughout, Material 3, with the four category screens, a camera screen and a "
       "result sheet. State is hoisted so that the figure on screen and the figure written to the "
       "report cannot drift apart — the seam position for a joined note, for instance, is held above "
       "the sheet rather than inside it."),
  ]),
  ("The result screen says the app does not detect counterfeits. Why put that there?", [
   (P, "Because that is where the misconception forms. It does not form when the app is opened; it "
       "forms at the moment the screen says FULL VALUE, Payable ₹500, and a tired person at a counter "
       "slides from the app measured this note to the app approved this note. The line states that the "
       "figure is an area measurement, that it does not establish genuineness, and that it does not "
       "detect forged or counterfeit notes (FICN)."),
   (P, "It appears on every verdict, in plain text rather than as a warning card. Nothing is wrong with "
       "any particular note, and styling a standing qualification as an alert on every result would "
       "train the operator to skip the alerts that do vary."),
  ]),
  ("What does the theme layer get wrong that is worth mentioning?", [
   (P, "It set primary but never primaryContainer, so anything built from the container roles fell "
       "back to Material's lavender baseline. The first version of the trivia dialog rendered a purple "
       "badge in a green app. The scheme now sets the container roles explicitly."),
   (P, "A latent defect of that kind is invisible until something uses the role, and then it looks like "
       "carelessness rather than an omission."),
  ]),
  ("There is a trivia feature. What is it doing in an adjudication tool?", [
   (P, "A lightbulb on the home screen offers 22 facts drawn from the Note Refund Rules and the Master "
       "Direction on incentives and penalties — what a branch owes, what refusing an exchange costs, "
       "how a mismatched note is identified."),
   (P, "Every fact was checked against the source text rather than a summary, and each carries its "
       "clause reference in code for whoever revises them against a later amendment. The facts are not "
       "shown with citations on screen: the reader wants the fact, not a footnote."),
  ]),
 ]),

 ("Limits and What Comes Next", [
  ("What is the most important thing this app has not done?", [
   (P, "It has never been checked against an officer's own adjudication. There is no validation set. "
       "Every accuracy figure quoted here is internal consistency — fixtures with known answers, "
       "properties that hold across sweeps, a pipeline that agrees with itself."),
   (N, "Detection working says nothing about whether a note that is 60% intact measures 60%. That is "
       "the gap, and it is the next work."),
  ]),
  ("What known failure remains?", [
   (P, "A capture measured a ₹500 with an obvious bite out of it as 96.1% intact. A real asymmetry was "
       "found and fixed in the camera configuration — one of three resolution selectors had no target "
       "size — but it was never confirmed as the cause, because the original image files could not be "
       "fed back through the pipeline."),
   (P, "It is listed as undiagnosed rather than fixed. The distinction matters."),
  ]),
  ("What else is unimplemented?", [
   (P, "The slogan rule. A note carrying extrinsic words or visible representations conveying a "
       "political or religious message is rejected outright under rule 6(3)(iii), regardless of how "
       "much of it survives. The app has no path for that: it measures area and area alone."),
   (P, "It is stated as a fact in the trivia list, which is not the same as enforcing it."),
  ]),
  ("If this were to go into a branch tomorrow, what would stop you?", [
   (P, "Three things, in order. No validation against real adjudications. An undiagnosed measurement "
       "failure on a note with obvious damage. A debug-signed build that is not distributable."),
   (P, "None of those is a feature. All three are evidence, which is the correct shape for what remains "
       "in a tool that decides what a person is paid."),
  ]),
 ]),
]
