package com.noteadjudicator

import com.noteadjudicator.rules.Denominations
import com.noteadjudicator.rules.Handling
import com.noteadjudicator.rules.MutilatedType
import com.noteadjudicator.rules.NoteHandling
import com.noteadjudicator.rules.soiledNoteValue
import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertFalse
import com.noteadjudicator.testing.assertTrue
import kotlin.test.Test

class NoteCategoryTest {

    @Test
    fun `a soiled note is worth its face value whatever its condition`() {
        assertEquals(Handling.FULL_VALUE, NoteHandling.forSoiled())
        for (d in Denominations.all) {
            assertEquals("soiled ${d.id}", d.faceValue, soiledNoteValue(d))
        }
    }

    @Test
    fun `only a missing portion or several pieces is measured by area`() {
        assertEquals(Handling.MEASURE_BY_AREA, NoteHandling.forMutilated(MutilatedType.PORTION_MISSING))
        assertEquals(
            Handling.MEASURE_BY_AREA,
            NoteHandling.forMutilated(MutilatedType.MORE_THAN_TWO_PIECES),
        )
    }

    @Test
    fun `a mismatched note is measured as two separate notes`() {
        // Halves of two different notes, so there is no single note here to take the largest piece
        // of. Each half is adjudicated in its own right instead.
        val handling = NoteHandling.forMutilated(MutilatedType.MISMATCHED)
        assertEquals(Handling.MEASURE_AS_TWO_NOTES, handling)
        assertTrue(NoteHandling.opensCamera(handling))
        assertTrue(NoteHandling.measuresEachPieceSeparately(handling))
    }

    @Test
    fun `only a mismatched note is measured piece by piece`() {
        // Every other route treats the frame as holding one note, where only the largest
        // undivided piece counts. Letting that rule leak would pay out on fragments.
        for (type in listOf(MutilatedType.PORTION_MISSING, MutilatedType.MORE_THAN_TWO_PIECES)) {
            assertFalse(
                "${'$'}{type.id} must be measured as one note",
                NoteHandling.measuresEachPieceSeparately(NoteHandling.forMutilated(type)),
            )
        }
    }

    @Test
    fun `imperfect notes are referred rather than measured`() {
        assertEquals(Handling.REFER_TO_OFFICER, NoteHandling.forImperfect())
        assertFalse(NoteHandling.opensCamera(NoteHandling.forImperfect()))
    }

    @Test
    fun `a note under the special procedure is never handled`() {
        // Brittle, burnt or stuck-together notes disintegrate if flattened against a scale.
        val handling = NoteHandling.forSpecialProcedure()
        assertEquals(Handling.DO_NOT_HANDLE, handling)
        assertFalse("the camera must never open on a note that cannot be handled",
            NoteHandling.opensCamera(handling))
    }

    @Test
    fun `the camera opens for exactly one handling`() {
        val opens = Handling.entries.filter { NoteHandling.opensCamera(it) }
        assertEquals(listOf(Handling.MEASURE_BY_AREA, Handling.MEASURE_AS_TWO_NOTES), opens)
        assertTrue(NoteHandling.opensCamera(Handling.MEASURE_BY_AREA))
    }

    @Test
    fun `a denomination withdrawn from circulation is never offered`() {
        assertFalse("Rs 2000 was withdrawn in May 2023", Denominations.R2000.inCirculation)
        assertFalse(
            "a withdrawn note must not be selectable at a counter",
            Denominations.exchangeable.contains(Denominations.R2000),
        )
        // Its published figures stay on record even so.
        assertTrue(Denominations.all.contains(Denominations.R2000))
        assertTrue(Denominations.exchangeable.all { it.inCirculation })
        assertEquals(Denominations.all.size - 1, Denominations.exchangeable.size)
    }

    @Test
    fun `every mutilated type carries a label for the audit trail`() {
        // The label goes into the record and has to carry two things at once.
        //
        // "Type I", "Type II" and "Type III" are this app's own shorthand and appear nowhere in
        // the Reserve Bank of India (Note Refund) Rules, 2009. They are kept because they are what
        // the operators using this app already say, and a screen that renames the categories out
        // from under them costs more than the imprecision does.
        //
        // But a record that says only "Type II" sends an auditor looking for a provision that does
        // not exist, so the rule travels with it. The screen and the record then name the same
        // thing, and the statute is still findable from either.
        for (t in MutilatedType.entries) {
            assertTrue("${t.id} has no label", t.label.isNotBlank())
            assertTrue(
                "${t.id} label must carry the shorthand the operator saw",
                t.label.startsWith("Type "),
            )
            assertTrue("${t.id} label must cite the rule it answers to", "rule 2(" in t.label)
        }
        assertEquals(
            "Type II — more than two pieces (rule 2(g))",
            MutilatedType.MORE_THAN_TWO_PIECES.label,
        )
    }
}
