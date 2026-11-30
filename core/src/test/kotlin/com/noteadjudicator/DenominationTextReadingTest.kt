package com.noteadjudicator

import com.noteadjudicator.testing.assertEquals
import com.noteadjudicator.testing.assertNull
import com.noteadjudicator.vision.DenominationTextReading
import kotlin.test.Test

/**
 * The recogniser differs by platform — ML Kit on Android, Vision on iOS — but the rule that turns
 * what it saw into a denomination does not. These run on both, so the two apps cannot reach
 * different conclusions from the same printing.
 */
class DenominationTextReadingTest {

    @Test
    fun `a single clear sighting is enough`() {
        // One sighting, deliberately: on a Rs 200 the numeral appears horizontally only once.
        assertEquals(200, DenominationTextReading.decide(listOf("200")).faceValue)
    }

    @Test
    fun `a serial number is not a denomination`() {
        // The digits of "354473" contain "500" nowhere, but the point is that whole tokens are
        // matched: a substring rule would invent denominations out of serial numbers.
        val reading = DenominationTextReading.decide(listOf("2NR", "354473", "5001234"))
        assertNull(reading.faceValue)
    }

    @Test
    fun `a token mixing letters and digits is ignored`() {
        assertNull(DenominationTextReading.decide(listOf("A500")).faceValue)
        assertNull(DenominationTextReading.decide(listOf("500B")).faceValue)
    }

    @Test
    fun `punctuation around the numeral does not hide it`() {
        // The rupee sign is neither letter nor digit, so "Rs500" is rejected but "₹500" is read.
        assertEquals(500, DenominationTextReading.decide(listOf("₹500")).faceValue)
        assertNull(DenominationTextReading.decide(listOf("Rs500")).faceValue)
    }

    @Test
    fun `two face values seen equally often decide nothing`() {
        // A note does not have two values; seeing both means the reading is wrong, not the note.
        assertNull(DenominationTextReading.decide(listOf("100", "500")).faceValue)
    }

    @Test
    fun `the more frequently seen value wins`() {
        val reading = DenominationTextReading.decide(listOf("500", "100", "500"))
        assertEquals(500, reading.faceValue)
        assertEquals(2, reading.sightings[500])
        assertEquals(1, reading.sightings[100])
    }

    @Test
    fun `unreadable printing stays silent rather than guessing`() {
        assertNull(DenominationTextReading.decide(emptyList()).faceValue)
        assertNull(DenominationTextReading.decide(listOf("RESERVE", "BANK", "OF", "INDIA")).faceValue)
    }

    @Test
    fun `every face value in circulation can be read`() {
        for (value in listOf(50, 100, 200, 500, 2000)) {
            assertEquals("$value should be recognised", value, DenominationTextReading.decide(listOf("$value")).faceValue)
        }
    }

    @Test
    fun `elements seen counts every token whether a denomination or not`() {
        val reading = DenominationTextReading.decide(listOf("RESERVE", "BANK", "200"))
        assertEquals(3, reading.elementsSeen)
    }
}
