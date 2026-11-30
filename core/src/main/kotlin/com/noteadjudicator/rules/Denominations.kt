package com.noteadjudicator.rules

/**
 * One row of the adjudication table in the RBI (Note Refund) Rules, 2009
 * (as amended for the Mahatma Gandhi New Series).
 *
 * Which of the two published tables a denomination belongs to decides how it is adjudicated, and
 * the tables are not the same shape.
 *
 * Table 2 (rule 8(2), fifty rupees and above) gives two thresholds: 80% of the area for full value
 * and 40% for half. Table 1 (rule 8(1), below fifty rupees) gives ONE — "the next complete higher
 * square centimetre after half of the area" — because below ₹50 there is no half value at all. The
 * note is paid in full or the claim is rejected.
 *
 * [halfValueMinCm2] is therefore null for those denominations rather than zero or a copy of the
 * full threshold. A null forces every caller to decide what to do about a quantity that does not
 * exist; a zero would quietly flow through the arithmetic and print a band the Rules do not have.
 *
 * Both thresholds are stored verbatim from the printed tables rather than recomputed, so the app
 * always agrees with the published figures; a unit test asserts the arithmetic still matches.
 */
data class Denomination(
    val id: String,
    val label: String,
    val faceValue: Int,
    val lengthCm: Double,
    val widthCm: Double,
    val areaCm2: Double,
    val fullValueMinCm2: Int,
    val halfValueMinCm2: Int?,
    /**
     * False for a denomination withdrawn from circulation. The row is kept because the published
     * adjudication figures are still the record, but the app does not offer it for measurement.
     */
    val inCirculation: Boolean = true,
) {
    /** Long side divided by short side, e.g. 2.273 for the Rs 500 note. */
    val aspectRatio: Double get() = lengthCm / widthCm

    /**
     * True where the Rules provide a half-value band at all — rule 8(2), fifty rupees and above.
     * Below that, rule 8(1) gives two outcomes and this is false.
     */
    val paysHalfValue: Boolean get() = halfValueMinCm2 != null
}

object Denominations {

    // ---- Table 1, rule 8(1): below fifty rupees. One threshold, no half value. ----
    // ₹1, ₹2 and ₹5 notes are also in Table 1 and remain legal tender, but are effectively coinage
    // now; they are left out until the issue department asks for them.
    val R10_OLD = Denomination("10_old", "₹10 (old note)", 10, 13.7, 6.3, 86.31, 44, null)
    val R10_NEW = Denomination("10_new", "₹10 (new note)", 10, 12.3, 6.3, 77.49, 39, null)
    val R20_OLD = Denomination("20_old", "₹20 (old note)", 20, 14.7, 6.3, 92.61, 47, null)
    val R20_NEW = Denomination("20_new", "₹20 (new note)", 20, 12.9, 6.3, 81.27, 41, null)

    // ---- Table 2, rule 8(2): fifty rupees and above. Full value, half value, rejected. ----
    val R50_OLD = Denomination("50_old", "₹50 (old note)", 50, 14.7, 7.3, 107.31, 86, 43)
    val R50_NEW = Denomination("50_new", "₹50 (new note)", 50, 13.5, 6.6, 89.10, 72, 36)
    val R100_OLD = Denomination("100_old", "₹100 (old note)", 100, 15.7, 7.3, 114.61, 92, 46)
    val R100_NEW = Denomination("100_new", "₹100 (new note)", 100, 14.2, 6.6, 93.72, 75, 38)
    val R200 = Denomination("200", "₹200", 200, 14.6, 6.6, 96.36, 78, 39)
    val R500 = Denomination("500", "₹500", 500, 15.0, 6.6, 99.00, 80, 40)
    /**
     * Withdrawn from circulation in May 2023. Kept here so the published figures are not lost, but
     * excluded from [exchangeable] so it can never be picked at a counter.
     */
    val R2000 = Denomination("2000", "₹2000", 2000, 16.6, 6.6, 109.56, 88, 44, inCirculation = false)

    /** Everything in the published table, including withdrawn denominations. */
    val all: List<Denomination> = listOf(
        R10_OLD, R10_NEW, R20_OLD, R20_NEW,
        R50_OLD, R50_NEW, R100_OLD, R100_NEW, R200, R500, R2000,
    )

    /** What the app will actually let an operator adjudicate. */
    val exchangeable: List<Denomination> = all.filter { it.inCirculation }

    /** The three the app is aimed at; these lead the picker. */
    val primary: List<Denomination> = listOf(R100_NEW, R200, R500)

    fun byId(id: String): Denomination? = all.firstOrNull { it.id == id }
}
