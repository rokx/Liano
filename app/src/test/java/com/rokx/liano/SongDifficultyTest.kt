package com.rokx.liano

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongDifficultyTest {
    private fun melody(vararg names: String) = names.mapIndexed { i, name ->
        NoteBandView.SongNote(name, i.toFloat(), 1f, 0)
    }

    private val scale = melody("C4", "D4", "E4", "F4", "G4")

    @Test
    fun fasterTempoAndShorterGapsIncreaseDifficulty() {
        val slow = songDifficulty(scale, 60)
        val fast = songDifficulty(scale, 120)
        assertTrue(fast > slow)
        assertEquals(fast, songDifficulty(scale.map { it.copy(startBeat = it.startBeat / 2) }, 60))
    }

    @Test
    fun jumpsAndRhythmChangesIncreaseDifficulty() {
        val easy = songDifficulty(scale, 60)
        val jumps = melody("C4", "C5", "D4", "B4", "C4")
        assertTrue(songDifficulty(jumps, 60) > easy)
        val uneven = scale.mapIndexed { i, n -> n.copy(startBeat = n.startBeat + (i % 2) * 0.5f) }
        assertTrue(songDifficulty(uneven, 60) > easy)
    }

    @Test
    fun simultaneousNotesAndTwoHandsAddDifficultyRegardlessOfOrder() {
        val chords = scale + scale.map { it.copy(name = "C5") }
        val both = scale + scale.map { it.copy(name = "C3") }
        assertTrue(songDifficulty(chords, 60) > songDifficulty(scale, 60))
        assertTrue(songDifficulty(both, 60) > songDifficulty(chords, 60))
        assertEquals(songDifficulty(both, 60), songDifficulty(both.reversed(), 60))
    }

    @Test
    fun scoresStayWithinScale() {
        assertEquals(1, songDifficulty(emptyList(), 60))
        assertEquals(1, songDifficulty(melody("C4"), 150))
        val dense = List(80) { i ->
            val names = if (i % 2 == 0) listOf("C3", "C4") else listOf("B3", "C5")
            names.map { NoteBandView.SongNote(it, i / 4f, 0.25f, 0) }
        }.flatten()
        assertEquals(10, songDifficulty(dense, 150))
    }

    @Test
    fun midiNoteNamesRoundTrip() {
        for (number in 0..127) {
            assertEquals(number, midiNoteNumberForName(MidiNoteExtractor.noteName(number)))
        }
    }
}
