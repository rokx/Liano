package com.rokx.liano.learn

import com.rokx.liano.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal data class ResultCard(
    val total: Int,
    val correct: Int,
    val extra: Int,
    val hints: Int,
    val weakest: Int,
    val timed: Boolean,
    val duration: Boolean,
    val partial: Boolean,
    val played: Boolean = true
) {
    val percent: Int get() = (100f * correct / (total + extra).coerceAtLeast(1)).roundToInt()
    val passed get() = percent >= when {
        timed -> 80
        total < 8 -> 100
        else -> 90
    }
    val independent get() = played && passed && !partial && hints == 0
}

internal data class Cue(val resource: Int, val arguments: List<Any> = emptyList())

/** One attempt. All times use the same monotonic clock in milliseconds. */
internal class Attempt(
    val phrase: List<Step>,
    val bpm: Int,
    val timed: Boolean,
    val hold: Boolean,
    val tap: Boolean,
    val partial: Boolean,
    private val chordWindow: Long = 135
) {
    val beat = 60000.0 / bpm
    val offsets = phrase.runningFold(0.0) { sum, step -> sum + step.beats * beat }.map { it.roundToLong() }
    val tolerance = minOf(180L, (beat / 4).roundToLong())
    private val down = mutableSetOf<Int>()
    private val group = mutableSetOf<Int>()
    private val mistakes = IntArray(phrase.size)
    private var started = 0L
    private var played = false
    private var extra = 0
    private var correct = 0
    private var hints = 0
    var index = 0
        private set
    var releaseAt: Long? = null
        private set
    var message: Cue? = null
        private set
    var origin = 0L
        private set
    val current get() = phrase.getOrNull(index)
    val finished get() = index >= phrase.size
    val targets = phrase.count { it.keys.isNotEmpty() }

    init {
        require(targets > 0 && bpm > 0)
        if (!timed) skipRests()
    }

    fun start(clock: Long) {
        origin = clock
    }

    fun hint() { hints++ }

    private fun skipRests() {
        while (current?.keys?.isEmpty() == true) index++
    }

    private fun mistake(text: Cue) {
        mistakes[index]++
        message = text
        group.clear()
        releaseAt = null
    }

    private fun advance() {
        if (mistakes[index] == 0) correct++
        message = if (mistakes[index] == 0) Cue(R.string.good) else Cue(R.string.found)
        releaseAt = null
        group.clear()
        index++
        if (!timed) skipRests()
    }

    fun tick(now: Long) {
        if (!timed) return
        while (!finished && now > origin + offsets[index] + tolerance) {
            if (current!!.keys.isNotEmpty()) mistake(Cue(R.string.missed))
            index++
            group.clear()
        }
    }

    fun press(key: Int, now: Long) {
        if (finished || !down.add(key)) return
        tick(now)
        if (timed && now < origin - tolerance) return
        played = true
        // Every press outside a target window is an extra, including taps during rests.
        if (finished || (timed && (current!!.keys.isEmpty() || now < origin + offsets[index] - tolerance))) {
            extra++
            message = Cue(R.string.early)
            return
        }
        val step = current ?: return
        if (!tap && key !in step.keys) {
            val nearest = step.keys.minBy { abs(it - key) }
            val higher = key < nearest
            val distance = abs(nearest - key)
            val cue = if (distance == 12) {
                Cue(if (higher) R.string.octave_right else R.string.octave_left)
            } else {
                Cue(if (higher) R.string.move_right else R.string.move_left, listOf(step))
            }
            mistake(cue)
            return
        }
        if (group.isEmpty()) started = now
        if (now - started > chordWindow) {
            mistake(Cue(R.string.lift_chord))
            return
        }
        group += key
        if (!tap && !group.containsAll(step.keys)) {
            message = Cue(R.string.press_together, listOf(step.keys.size))
            return
        }
        if (hold) {
            releaseAt = now + (step.beats * beat).roundToLong()
            message = Cue(R.string.holding)
        } else {
            advance()
        }
    }

    fun release(key: Int, now: Long) {
        if (!down.remove(key) || finished || key !in group) return
        val due = releaseAt
        when {
            due == null -> mistake(Cue(R.string.lift_chord))
            abs(now - due) <= beat * 0.35 -> advance()
            now < due -> mistake(Cue(R.string.hold_longer))
            else -> mistake(Cue(R.string.lift_sooner))
        }
    }

    fun result(): ResultCard {
        check(finished)
        val weakest = mistakes.indices.filter { phrase[it].keys.isNotEmpty() }.maxBy { mistakes[it] }
        return ResultCard(targets, correct, extra, hints, weakest, timed, hold, partial, played)
    }
}

/** Ignore isolated pitch frames. A repeated note needs a stable intervening release. */
internal class PitchGate {
    private var sounding: Int? = null
    private var candidate: Int? = null
    private var frames = 0

    fun frame(pitch: Int?, on: (Int) -> Unit, off: (Int) -> Unit) {
        if (candidate != pitch) {
            candidate = pitch
            frames = 0
        }
        frames++
        if (frames < 3 || sounding == pitch) return
        sounding?.let(off)
        sounding = pitch
        pitch?.let(on)
    }
}
