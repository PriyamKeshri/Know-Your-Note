package com.noteadjudicator.ui

/**
 * Facts drawn from two Reserve Bank sources:
 *
 *  - the Reserve Bank of India (Note Refund) Rules, 2009, as amended by the Reserve Bank of India
 *    (Note Refund) Amendment Rules, 2018 — the rules this app measures against; and
 *  - the Master Direction on Incentives for Currency Distribution and Exchange and Penalties /
 *    Penal Provisions for Bank Branches and Currency Chests
 *    (DCM (CC) No. G-3/03.06.001/2026-27, April 01, 2026, updated as on May 27, 2026).
 *
 * Every entry has been checked against the text of its source rather than against a summary of it.
 * Nothing here is inferred, rounded or paraphrased into something the source does not say: an app
 * that puts rupee figures and statutory thresholds in front of branch staff has no business being
 * approximately right.
 *
 * [TriviaFact.source] is deliberately not shown on screen — the reader wants the fact, not a
 * citation — but it is kept here so that whoever revises these against a later Master Direction or
 * amendment can find the clause each one came from without re-reading both documents.
 */
data class TriviaFact(val text: String, val source: String)

object Trivia {

    val facts: List<TriviaFact> = listOf(

        // ---- The rules this app measures against -------------------------------------------

        TriviaFact(
            "A note of ₹50 or above presented as two pieces of the same note may be refunded at " +
                "full value — not half — provided each piece measures 40% or more of its area.",
            "Note Refund Rules 2009, rule 8(2)(iv)",
        ),
        TriviaFact(
            "A note carrying extrinsic words or visible representations conveying a political or " +
                "religious message is rejected outright, and is not eligible under any other law. " +
                "How much of the note survives does not enter into it.",
            "Note Refund Rules 2009, rule 6(3)(iii)",
        ),
        TriviaFact(
            "A note deliberately cut, torn, defaced or altered so as to enable a false claim is " +
                "rejected — and the rule applies whether or not the person presenting it caused " +
                "the damage.",
            "Note Refund Rules 2009, rule 6(3)(ii)",
        ),
        TriviaFact(
            "Below ₹50 there is no half value: the note is paid in full if the single largest " +
                "undivided piece exceeds 50% of its area, and is otherwise rejected — two " +
                "outcomes, where ₹50 and above has three.",
            "Note Refund Rules 2009, rule 8(1)",
        ),
        TriviaFact(
            "Every area threshold in the Note Refund Rules is applied after rounding the area of " +
                "the denomination off to the next complete square centimetre.",
            "Note Refund Rules 2009, rule 8",
        ),
        TriviaFact(
            "An imperfect note is payable at full or half value on the same tables as a mutilated " +
                "note, provided the printed matter has not become totally illegible and the " +
                "Prescribed Officer is satisfied that the note is genuine.",
            "Note Refund Rules 2009, rule 7",
        ),
        TriviaFact(
            "Adjudication is performed by a Prescribed Officer: an officer of the Issue Department " +
                "of the Reserve Bank, or an officer of an agent of the Bank authorised by " +
                "arrangement to receive mutilated notes for adjudication.",
            "Note Refund Rules 2009, rule 2(j)",
        ),
        TriviaFact(
            "A mismatched note is identified on the basis of number, signature and the other " +
                "security features — it is a mutilated note formed by joining a half note of one " +
                "note to a half note of another.",
            "Note Refund Rules 2009, rule 2(h)",
        ),

        // ---- What a branch is obliged to do ------------------------------------------------

        TriviaFact(
            "Extremely brittle notes, and those badly burnt, charred or inseparably stuck " +
                "together, are not accepted at a branch at all. They go to the Reserve Bank's " +
                "Issue Department, for examination under a Special Procedure.",
            "Note Refund Rules 2009, Memorandum of Procedure, para 2",
        ),
        TriviaFact(
            "Small Finance Banks, in their first two years of business, and Payment Banks may " +
                "exchange mutilated and imperfect notes at their option. For every other branch " +
                "it is an obligation.",
            "Incentives and Penalties MD, Chapter III, §1.1, footnote 3",
        ),

        // ---- What it costs a branch to get it wrong ----------------------------------------

        TriviaFact(
            "A branch that refuses to exchange a soiled, mutilated or imperfect note is liable to " +
                "a ₹10,000 penalty. Beyond five such deficiencies in a calendar year it rises to " +
                "₹5 lakh, placed in the public domain.",
            "Incentives and Penalties MD, Chapter III, §1.1(c)",
        ),
        TriviaFact(
            "Adjudicating a mutilated note earns the bank ₹2 per piece; exchanging soiled notes " +
                "of ₹50 and below earns ₹2 per packet.",
            "Incentives and Penalties MD, Chapter II, §1.2",
        ),
        TriviaFact(
            "Refusing to issue coins while holding stock, and refusing notes of ₹50 and below " +
                "tendered for exchange or deposit, are deficiencies in service in their own " +
                "right — each carrying the same ₹10,000 penalty.",
            "Incentives and Penalties MD, Chapter III, §1.1(a) and (b)",
        ),
        TriviaFact(
            "A counterfeit note dispensed from an ATM or paid out over the counter attracts a " +
                "penalty of ₹10,000 per instance — as does wilfully failing to impound one " +
                "detected at the bank.",
            "Incentives and Penalties MD, Chapter III, §1.2",
        ),
        TriviaFact(
            "An ATM left without cash for more than ten hours in a month attracts a flat penalty " +
                "of ₹10,000 per ATM, applicable to White Label ATM Operators as well as to banks.",
            "Incentives and Penalties MD, Chapter III, §2.1",
        ),

        // ---- What it pays a branch to do it -------------------------------------------------

        TriviaFact(
            "Coin distribution earns ₹65 per bag, with a further ₹10 per bag for distribution in " +
                "rural and semi-urban areas on a Concurrent Auditor's certificate to that effect.",
            "Incentives and Penalties MD, Chapter II, §1.3",
        ),
        TriviaFact(
            "A bag of coins is defined precisely for incentive purposes: 5,000 pieces of 50 paise, " +
                "2,500 pieces of ₹1, ₹2 or ₹5, or 2,000 pieces of ₹10 or ₹20.",
            "Incentives and Penalties MD, Chapter II, footnote 1",
        ),

        // ---- Currency chest operations -------------------------------------------------------

        TriviaFact(
            "Deliberately cut notes and built-up notes detected in a Soiled Note Remittance attract " +
                "a penalty of ₹50 per piece, irrespective of the denomination, in addition to the " +
                "loss.",
            "Incentives and Penalties MD, Chapter III, §3.4",
        ),
        TriviaFact(
            "A shortage in a Soiled Note Remittance is penalised at ₹50 per piece for denominations " +
                "up to ₹50, and at the full value of the denomination per piece for ₹100 and above " +
                "— in each case on top of the loss itself.",
            "Incentives and Penalties MD, Chapter III, §3.1",
        ),
        TriviaFact(
            "For counterfeits detected in a remittance of ₹100 and above, the penalty is graded by " +
                "Counterfeit notes Per Million: 100% of notional value below a CPM of 5, 150% from " +
                "5 up to 20, and 200% at 20 and above.",
            "Incentives and Penalties MD, Chapter III, §3.2",
        ),
        TriviaFact(
            "A Currency Chest is a storehouse where banknotes and rupee coins are stocked on behalf " +
                "of the Reserve Bank, for distribution to bank branches in its area of operation.",
            "Incentives and Penalties MD, Chapter I, §4.2",
        ),
        TriviaFact(
            "The Clean Note Policy is the Reserve Bank's policy to ensure the availability of good " +
                "quality banknotes to members of the public. The exchange facilities at every " +
                "branch exist to serve it.",
            "Incentives and Penalties MD, Chapter I, §4.1",
        ),
    )

    /**
     * The facts are browsed as a ring, wrapping at both ends, so neither arrow is ever a dead end
     * that the reader has to notice and back out of.
     */
    fun next(currentIndex: Int): Int =
        if (facts.isEmpty()) 0 else (currentIndex + 1) % facts.size

    fun previous(currentIndex: Int): Int =
        if (facts.isEmpty()) 0 else (currentIndex - 1 + facts.size) % facts.size
}
