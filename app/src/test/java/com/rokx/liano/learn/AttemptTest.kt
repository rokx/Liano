package com.rokx.liano.learn

import org.junit.Assert.*
import org.junit.Test

class AttemptTest {
    private fun run(text: String, timed: Boolean = false, hold: Boolean = false, tap: Boolean = false) =
        Attempt(parsePhrase(text), 60, timed, hold, tap, false).apply { start(1_000) }

    @Test
    fun repeatedKeyRequiresReleaseButDoesNotNeedLongDebounce() {
        val run = run("C4 C4")
        run.press(60, 1000)
        run.press(60, 1040)
        assertFalse(run.finished)
        run.release(60, 1070)
        run.press(60, 1140)
        assertTrue(run.result().independent)
    }

    @Test
    fun correctedNoteAndHintArePracticeEvidenceOnly() {
        val run = run("C4 D4")
        run.press(61, 1100)
        run.release(61, 1150)
        run.press(60, 1200)
        run.hint()
        run.press(62, 1300)
        assertEquals(50, run.result().percent)
        assertEquals(1, run.result().hints)
        assertFalse(run.result().independent)
    }

    @Test
    fun chordNeedsOverlapAndSimultaneousAttacks() {
        val run = run("c3+E4")
        run.press(48, 1000)
        run.release(48, 1030)
        run.press(64, 1060)
        assertFalse(run.finished)
        run.press(48, 1350)
        assertFalse(run.finished)
        run.release(64, 1360)
        run.release(48, 1370)
        run.press(48, 1500)
        run.press(64, 1540)
        assertTrue(run.finished)
        assertFalse(run.result().independent)
    }

    @Test
    fun timedPassageRequiresInputAndCountsSilentBeats() {
        val run = run("C4 - C4", timed = true, tap = true)
        run.press(67, 400)
        run.release(67, 500)
        run.press(67, 1010)
        run.release(67, 1110)
        run.press(67, 2000)
        run.release(67, 2120)
        run.tick(3300)
        assertEquals(1, run.result().correct)
        assertEquals(1, run.result().extra)
        assertFalse(run.result().independent)
        val silent = run("C4 C4", timed = true)
        silent.tick(4000)
        assertEquals(0, silent.result().correct)
        assertFalse(silent.result().independent)
        assertFalse(silent.result().played)
    }

    @Test
    fun holdIsScoredOnRelease() {
        val run = run("E4:2", hold = true)
        run.press(64, 1000)
        run.release(64, 1500)
        assertFalse(run.finished)
        run.press(64, 1800)
        assertEquals(3800L, run.releaseAt)
        run.release(64, 3800)
        assertTrue(run.finished)
        assertFalse(run.result().independent)
    }

    @Test
    fun microphoneIgnoresBriefNoiseAndHeldNotes() {
        val gate = PitchGate()
        val on = mutableListOf<Int>()
        val off = mutableListOf<Int>()
        listOf(62, 60, 60, 60, 60, null, 60, 60, 60, null, null, null, 60, 60, 60).forEach {
            gate.frame(it, { key -> on += key }, { key -> off += key })
        }
        assertEquals(listOf(60, 60), on)
        assertEquals(listOf(60), off)
    }

    @Test
    fun reviewMustBeIndependentAndDue() {
        val pass = ResultCard(4, 4, 0, 0, 0, false, false, false)
        val earned = Record().after(pass, 60, DAY, false)
        assertEquals(2 * DAY, earned.due)
        assertEquals(0, earned.after(pass, 60, DAY, true).reviews)
        val retained = earned.after(pass, 60, 2 * DAY, true)
        assertEquals(1, retained.reviews)
        assertEquals(5 * DAY, retained.due)
        assertEquals(12 * DAY, retained.after(pass, 60, 5 * DAY, true).due)
        assertFalse(pass.copy(partial = true).independent)
        assertFalse(pass.copy(hints = 1).independent)
    }

    @Test
    fun attacksPreserveSilenceAndHandSeparation() {
        val steps = phraseFromAttacks(listOf(Attack(48, 0f, 1f), Attack(60, 0f, 1f), Attack(61, 2f, 1f)))
        assertEquals(3, steps.size)
        assertEquals(setOf(48), steps.first().forHand(Hand.LEFT).keys)
        assertEquals(setOf(60), steps.first().forHand(Hand.RIGHT).keys)
        assertTrue(steps[1].keys.isEmpty())
        assertEquals(setOf(63), steps.last().transpose(2).keys)
    }
}
