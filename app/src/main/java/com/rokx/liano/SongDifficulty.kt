package com.rokx.liano

import kotlin.math.abs
import kotlin.math.roundToInt

internal const val MIDDLE_C_MIDI_NOTE = 60

/** A practice estimate at the song's base tempo, independent of player speed. */
internal fun songDifficulty(notes: List<NoteBandView.SongNote>, bpm: Int): Int {
    val steps = notes.groupBy { it.startBeat }.toSortedMap()
    if (steps.isEmpty()) return 1

    // Count simultaneous presses once for timing, separately for chord difficulty.
    val gaps = steps.keys.zipWithNext { a, b -> b - a }
    val pressesPerSecond = if (gaps.isEmpty()) 0.0 else bpm / (60 * gaps.average())
    val pace = (pressesPerSecond - 0.6).coerceIn(0.0, 3.0)
    val rhythm = if (gaps.size < 2) 0.0 else {
        // Ignore rounding noise in regular beat sequences.
        val changes = gaps.zipWithNext().count { (a, b) -> abs(a - b) > 0.05f }
        changes.toDouble() / (gaps.size - 1)
    }

    val chords = steps.values.map { step -> step.mapNotNull { midiNoteNumberForName(it.name) }.distinct() }
    val extraKeys = chords.sumOf { (it.size - 1).coerceAtLeast(0) }
    val harmony = (extraKeys * 3.0 / steps.size).coerceAtMost(2.0)

    // Track each hand independently so a bass note and a melody don't imply a huge jump.
    val left = chords.map { chord -> chord.filter { it < MIDDLE_C_MIDI_NOTE } }.filter { it.isNotEmpty() }
    val right = chords.map { chord -> chord.filter { it >= MIDDLE_C_MIDI_NOTE } }.filter { it.isNotEmpty() }
    val coordination = if (left.isNotEmpty() && right.isNotEmpty()) 1.5 else 0.0
    val jumps = listOf(left, right).flatMap { hand ->
        hand.zipWithNext { a, b -> (abs(a.average() - b.average()) - 2).coerceIn(0.0, 6.0) }
    }
    val movement = if (jumps.isEmpty()) 0.0 else jumps.average() / 3
    val endurance = (steps.size / 80.0).coerceAtMost(0.5)

    return (1 + pace + rhythm + harmony + coordination + movement + endurance)
        .roundToInt().coerceIn(1, 10)
}
