"""MAAN technical interview — sections 01-06."""

P, C, N = "p", "code", "note"

SECTIONS_A = [
 ("The Problem and the Domain", [
  ("Start at the top. What does this application actually do?", [
   (P, "It photographs a damaged Indian banknote against an adjudication scale drawn on the screen, "
       "measures how much of the note survives, and applies the Reserve Bank of India (Note Refund) "
       "Rules, 2009 to report what a bank should pay for it."),
   (P, "The operator picks which of the Reserve Bank's four categories the note falls into. Only one "
       "of those categories — mutilated — is decided by measuring area, and the app is careful to say "
       "so rather than measuring everything it is shown. A soiled note is worth full face value however "
       "filthy it is; an imperfect note is a bank's judgement call; a note under the special procedure "
       "must not be handled at all. Measuring is the exception, not the rule."),
   (P, "The output is a verdict, a payable amount, a damage percentage, and a JSON audit trail "
       "recording every number the verdict was derived from."),
  ]),
  ("What are the statutory thresholds, and where do they live in the code?", [
   (P, "There are two tables, and which applies is decided by the denomination alone. Rule 8(2), for "
       "₹50 and above: more than 80% of the note surviving pays full value; 40% to 80% pays half; "
       "below 40% pays nothing. Rule 8(1), below ₹50: more than 50% pays full value and nothing else "
       "pays at all. Both live in Denominations.kt, and the important detail is that the thresholds "
       "are stored as absolute square centimetres per denomination rather than computed as "
       "percentages:"),
   (C, '// Table 2 — ₹50 and above: full value, half value, rejected\n'
       'val R500 = Denomination("500", "₹500", 500, 15.0, 6.6, 99.00, 80, 40)\n'
       'val R200 = Denomination("200", "₹200", 200, 14.6, 6.6, 96.36, 78, 39)\n'
       'val R100_NEW = Denomination("100_new", "₹100 (new note)", 100, 14.2, 6.6, 93.72, 75, 38)\n\n'
       '// Table 1 — below ₹50: one threshold, and no half value at all\n'
       'val R20_NEW = Denomination("20_new", "₹20 (new note)", 20, 12.9, 6.3, 81.27, 41, null)\n'
       'val R10_NEW = Denomination("10_new", "₹10 (new note)", 10, 12.3, 6.3, 77.49, 39, null)'),
   (P, "The last two numbers are the full-value and half-value minima in cm², taken verbatim from the "
       "Reserve Bank's published table. They are not derived at runtime, and that is deliberate. Eighty "
       "per cent of a ₹500's 99.00 cm² is 79.2 cm², but the table says 80. If the app computed the "
       "threshold it would pay full value on a note the Reserve Bank would settle at half. The published "
       "table is the authority; the arithmetic is not."),
   (N, "This is the single most consequential decision in the rules layer. A recomputed threshold looks "
       "tidier and is wrong by 0.8 cm² on every ₹500 note."),
  ]),
  ("Why is the measurand the largest undivided piece rather than the total surviving paper?", [
   (P, "Because that is what the rules say, and the reason they say it is sound. If total area counted, "
       "you could tear a note into a dozen fragments, present all of them, and claim full value — or "
       "worse, split one note into two claims. Requiring a single undivided piece makes the note's "
       "physical integrity part of the test."),
   (C, "val kept = labels.components\n"
       "    .filter { it.area >= minPiecePx }\n"
       "    .sortedByDescending { it.area }\n"
       "val largest = kept.firstOrNull()"),
   (P, "Everything downstream reads largest. The other pieces are still measured and reported — they "
       "appear in the audit trail — but on the ordinary ladder they earn nothing. damagePercent counts "
       "them as loss, which is correct: for the purposes of valuing this note on that ladder, paper not "
       "attached to the largest piece is paper that is gone."),
   (P, "There is one statutory exception to this, rule 8(2)(iv), which the app now implements. Section "
       "09 covers it."),
  ]),
  ("Why does the app refuse to handle ₹2000 notes?", [
   (P, "They were withdrawn from circulation in May 2023. The denomination is still in the table, "
       "because a ₹2000 note is still a real object someone might present, but it carries a flag:"),
   (C, 'val R2000 = Denomination("2000", "₹2000", 2000, 16.6, 6.6, 109.56, 88, 44,\n'
       "                         inCirculation = false)\n\n"
       "val exchangeable: List<Denomination> = all.filter { it.inCirculation }"),
   (P, "The denomination picker is built from exchangeable, so a ₹2000 can never be selected, and a "
       "unit test asserts the flag directly rather than trusting the UI to keep filtering correctly."),
  ]),
  ("The app is called MAAN. Does the name carry any weight?", [
   (P, "<font name=\"SerifDeva\">मान</font> means value, or measure — and अंकित मूल्य, the Hindi "
       "on every banknote for face value, is built on the same word. As an acronym it expands to "
       "Measurement And Adjudication of Notes."),
   (P, "It was chosen short on purpose. The Reserve Bank's own tools run to four or five letters — "
       "MANI, DAKSH, UDGAM — and a four-letter acronym forces a four-word expansion, which fits on "
       "one line and on one arc of a seal. An earlier eight-letter candidate forced an eight-word "
       "expansion that had to be split across two."),
   (P, 'The pattern follows the Reserve Bank\'s own: DAKSH (<font name="SerifDeva">दक्ष</font>, '
       'efficient) for supervisory monitoring, UDGAM (<font name="SerifDeva">उद्गम</font>, origin) '
       'for unclaimed deposits. A word that means something, with an expansion that says what the '
       'system does.'),
  ]),
 ]),

 ("Architecture", [
  ("How is the codebase split, and why?", [
   (P, "Two modules. core is a plain JVM library holding the rules, the denomination table and the "
       "entire vision pipeline; app is the Android layer — camera, Compose UI, reports. core has no "
       "Android dependency at all."),
   (P, "The split is not cosmetic. It means the measurement and the statutory arithmetic can be tested "
       "on the JVM in milliseconds, with no emulator, no device, no instrumentation. 165 tests run in "
       "about ten seconds. If the rules lived in the Android module, testing a payout would mean booting "
       "a device, and a test that slow is a test that gets skipped."),
  ]),
  ("What is in the app module that could not be pushed down into core?", [
   (P, "CameraX and its lifecycle, the Compose screens, ML Kit text recognition, the report writer and "
       "its FileProvider. Everything that needs a Context or a camera."),
   (P, "One decision worth naming: the fork that decides which statutory rule values a note in two "
       "pieces originally lived inside a Composable. It was moved into core as TwoPieceFork so it could "
       "be tested without a camera. A decision that changes what a bank pays should not sit untested in "
       "UI code."),
  ]),
 ]),

 ("The Rules Engine", [
  ("Walk through adjudicate().", [
   (P, "It takes a denomination and a measured area, plus the two ends of the measurement's uncertainty "
       "band, and returns an Adjudication: verdict, payable rupees, percentage of the note, damage "
       "percentage, shortfall to the next tier, and two honesty flags."),
   (C, "val verdict = when {\n"
       "    measuredAreaCm2 >= full -> Verdict.FULL_VALUE\n"
       "    measuredAreaCm2 >= half -> Verdict.HALF_VALUE\n"
       "    else -> Verdict.REJECTED\n"
       "}"),
   (P, "The ladder itself is four lines. Everything else in the function exists to describe how much "
       "the four lines should be trusted."),
  ]),
  ("What is shortfallToNextTierCm2 for?", [
   (P, "It answers the question the operator will actually ask: how much more of this note would have "
       "had to survive to reach the next band. For a half-value note it is the gap to the full-value "
       "threshold; for a rejected note, the gap to half."),
   (P, "It is null when the note is already at full value, which forces the caller to handle the case "
       "rather than print a meaningless zero."),
  ]),
  ("Why do payouts come from the denomination rather than from a multiplier?", [
   (P, "Because half of ₹500 is ₹250, and integer arithmetic on rupees is exact. The payout is "
       "faceValue or faceValue / 2 or zero — never a percentage of an area applied to money. Area "
       "decides which band the note is in; the band decides the payout. The two are never multiplied "
       "together."),
   (N, "A payout that interpolates with area would be smooth, plausible, and entirely unlawful."),
  ]),
  ("How do you know the rules engine cannot pay the wrong amount?", [
   (P, "PayoutInvariantTest sweeps every exchangeable denomination across every possible measured area "
       "in 0.05 cm² steps and asserts three properties: the payout is never negative and never exceeds "
       "face value; it only ever rises as more of the note survives; and it is always exactly face "
       "value, half, or nothing."),
   (P, "These are properties, not examples. A new denomination added tomorrow is swept automatically."),
  ]),
  ("Below ₹50 the rules are different. Does the app handle that?", [
   (P, "It does, on a second ladder. Rule 8(1) governs denominations under ₹50 and works differently: "
       "there is no half value at all. The note is paid in full where the single largest undivided "
       "piece is more than 50% of its area, and the claim is otherwise refused — two outcomes where "
       "₹50 and above has three. The published threshold is the next complete square centimetre "
       "above half the area, exactly as Table 2's figures are rounded up."),
   (P, "The app could not simply gain two denominations. Running a ₹20 down the 80/40 ladder would "
       "report half value on a note the Rules say is worth ₹20 or nothing — a wrong payout carrying "
       "a plausible-looking number. So the absence of a half band is modelled directly:"),
   (C, 'val R10_NEW = Denomination("10_new", "₹10 (new note)", 10, 12.3, 6.3, 77.49, 39, null)\n'
       'val R20_NEW = Denomination("20_new", "₹20 (new note)", 20, 12.9, 6.3, 81.27, 41, null)\n\n'
       '    val paysHalfValue: Boolean get() = halfValueMinCm2 != null'),
   (P, "A null half threshold is not a missing figure — it is the statement that the note has no "
       "half value, and every "
       "consumer branches on it: the ladder, the shortfall figure, the result screen's rows, the "
       "camera's coverage bar, and rule 8(2)(iv), which is a provision of Table 2 and refuses these "
       "denominations outright."),
   (P, "The test that matters is not a boundary case but a sweep. For each Table 1 denomination it "
       "walks every area from zero past the note's own area in quarter-centimetre steps and asserts "
       "that half value never comes back and the payout is only ever face value or nothing. A change "
       "that quietly collapsed the two ladders together would pass any test that only checked a "
       "threshold; it cannot pass that."),
   (N, "₹1, ₹2 and ₹5 are also Table 1 and are not offered. They are legal tender but effectively "
       "absent from counters, and adding them is now a change to one file rather than a design "
       "question."),
  ]),
 ]),

 ("The Frame Is the Scale", [
  ("Explain the central idea.", [
   (P, "The rectangle on screen is not a guide or a viewfinder decoration. It is drawn at the note's "
       "real published dimensions, so it is the ruler. If a surviving piece covers 62% of the pixels "
       "inside that rectangle, it is 62% of the note's published area — 61.4 cm² of a ₹500's 99.00."),
   (P, "Camera distance, lens, focal length and zoom all cancel, because both sides of the ratio scale "
       "together. There is no calibration target, no reference card, no known object in shot. The scale "
       "travels with the app."),
   (N, "Everything the app claims about area rests on the operator aligning the note to that rectangle. "
       "The measurement is only ever as good as the alignment, and the app says so on the screen where "
       "the operator does it."),
  ]),
  ("What happens if the note is not aligned?", [
   (P, "The result is wrong in proportion to the misalignment, which is why the guidance is the first "
       "thing on the screen and why the app runs quality gates on the capture. A note photographed "
       "at an angle presents a smaller projected area and is under-measured; a note overflowing the "
       "rectangle is measured against a scale that does not contain it."),
   (P, "The gates catch the gross cases. They cannot catch a note that is neatly aligned to the wrong "
       "rectangle, which is why the denomination is never guessed."),
  ]),
  ("Why not detect the note's edges automatically and skip the rectangle?", [
   (P, "Because a damaged note has no reliable outline. That is the entire premise of the problem: "
       "pieces are missing, edges are torn, corners are gone. Detecting the note's boundary would mean "
       "detecting the thing whose absence is being measured."),
   (P, "The published dimensions are known and fixed. Anchoring to them is the one piece of ground "
       "truth available, so the app uses it."),
  ]),
 ]),

 ("The Measurement Pipeline", [
  ("Walk through the pipeline end to end.", [
   (P, "A still is captured and cropped to the frame. Then, per channel, a background plane is fitted "
       "across the image and subtracted, so uneven lighting stops looking like note. Otsu's method picks "
       "a threshold — but only when there is visible background to threshold against. Hysteresis "
       "thresholding grows confident note pixels into their uncertain neighbours. Morphological opening "
       "and closing clean the mask, small holes are filled, dark printing near edges is reclaimed. "
       "Finally 8-connected component labelling finds the pieces, and the largest is measured."),
   (P, "Every stage is classical and inspectable. Nothing is learned, and nothing is a black box."),
  ]),
  ("Why fit a background plane instead of using one background colour?", [
   (P, "Because a real desk is not evenly lit. A shadow falling across one corner made a single-colour "
       "model read the shadowed paper as background, under-measuring a genuine piece by 18.9 cm² — "
       "enough to move a ₹500 from full value to half."),
   (P, "Fitting a plane per colour channel models the gradient across the surface instead of assuming "
       "it away. It costs a few milliseconds and removed an entire class of lighting failure."),
  ]),
  ("Otsu is standard. Why did it need gating?", [
   (P, "Otsu's method assumes a bimodal histogram — two populations to separate. Given an image with "
       "only one population it will still return a threshold, confidently, and split the single "
       "population in half."),
   (P, "That is exactly what happened when an intact soiled note filled the frame. There was no "
       "background in shot, so Otsu found a boundary inside the note and reported half of it missing. "
       "The fix is a precondition: Otsu only runs when the segmenter can see background to threshold "
       "against."),
   (N, "The algorithm was not wrong. It was asked a question its assumptions did not cover, and it "
       "answered anyway."),
  ]),
  ("What does hysteresis thresholding buy over a single cut?", [
   (P, "A single threshold forces every pixel to be decided in isolation, which makes the edges of a "
       "note ragged and loses the faded margins. Hysteresis uses two levels: pixels above the high "
       "level are note, and pixels above the low level become note only if they connect to something "
       "already confident."),
   (P, "It is the difference between asking of each pixel is this note? and asking is this pixel part "
       "of something that is note? The second question is the one that matters when measuring area."),
  ]),
  ("Why fill small holes?", [
   (P, "Because a hole in the mask is area the note does not get paid for. Printing dark enough to "
       "read as background, a fold, a specular highlight — each punches a hole in an otherwise solid "
       "piece. None of them is missing paper."),
   (P, "The fill is bounded by size: a genuine tear stays a tear, while speckle and print artefacts "
       "close up. The bound is what keeps the operation honest."),
  ]),
  ("How are the pieces separated and counted?", [
   (P, "8-connected component labelling over the cleaned mask, with components below a minimum pixel "
       "area discarded as noise. What survives is the piece list, sorted by area."),
   (P, "The piece count matters beyond the largest piece. It is what tells the app that a note declared "
       "as one piece arrived as three — an early warning that fragments are touching and being measured "
       "as one — and it is what triggers the two-piece question in section 09."),
  ]),
 ]),

 ("Uncertainty and Honesty", [
  ("The app reports a verdict and a confidence in that verdict. How is the confidence derived?", [
   (P, "By measuring the same capture again with the segmentation thresholds nudged ±25%, and seeing "
       "whether the answer changes tier. That yields a low and a high area, and the pair is carried "
       "through adjudicate() alongside the measured value."),
   (C, "val certain = tierOf(denomination, areaLowCm2) == verdict &&\n"
       "    tierOf(denomination, areaHighCm2) == verdict"),
   (P, "verdictCertain is true only when both ends of the band land in the same band as the reading. "
       "The distinction that matters is not that a measurement is fuzzy — every measurement is — but "
       "that it is fuzzy across a statutory boundary, which is the only kind of fuzziness that changes "
       "what a person is paid."),
  ]),
  ("What is borderline, and how does it differ?", [
   (P, "borderline fires when the measurement sits within 2 cm² of a threshold, regardless of the band. "
       "It is a simpler, blunter signal: this note is close to a line, and ordinary alignment error "
       "could push it across."),
   (P, "The two flags answer different questions. borderline asks how near the edge is this? "
       "verdictCertain asks did my own uncertainty already cross it?"),
  ]),
  ("Why surface any of this to the operator rather than just giving an answer?", [
   (P, "Because the app is not the adjudicator. An authorised officer is, and the app's job is to give "
       "that officer a measurement plus an honest account of how much to trust it. A tool that reports "
       "₹250 with the same confidence whether the reading was 41 cm² or 79 cm² is lying by omission."),
   (N, "Every screen that shows a payout also carries the statement that final adjudication rests with "
       "the authorised officer. The number is evidence, not a decision."),
  ]),
 ]),
]
