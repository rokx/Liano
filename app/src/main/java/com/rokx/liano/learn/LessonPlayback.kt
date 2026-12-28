package com.rokx.liano.learn

import com.rokx.liano.R
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private suspend fun LearnSession.waitUntil(target: Long) {
    delay((target - now).coerceAtLeast(0))
}

internal fun LearnSession.demonstrate() {
    stop()
    feedback = resources.getString(R.string.demo_intro)
    demo = true
    val steps = phrase
    job = scope.launch {
        val zero = now + 150
        var beat = 0.0
        steps.forEachIndexed { index, step ->
            val start = zero + (beat * 60000 / bpm).roundToLong()
            waitUntil(start)
            position = index
            pressed = step.keys
            beat += step.beats
            val end = zero + (beat * 60000 / bpm).roundToLong()
            if (lesson.tap) {
                if (step.keys.isNotEmpty()) click()
                beatLabel = if (step.keys.isEmpty()) resources.getString(R.string.rest) else resources.getString(R.string.tap)
            } else {
                step.keys.forEach(piano::noteOn)
            }
            waitUntil(end - minOf(90, (end - start) / 5))
            step.keys.forEach(piano::noteOff)
            pressed = emptySet()
            waitUntil(end)
        }
        mutedUntil = now + if (source == Source.MIC) 450 else 0
        position = 0
        beatLabel = ""
        demo = false
        heard = true
        feedback = resources.getString(R.string.your_turn)
    }
}

internal fun LearnSession.scheduleHint() {
    idle?.cancel()
    if (attempt?.timed != false || !inGuide) return
    idle = scope.launch {
        delay(5000)
        if (attempt != null && !revealed) hint()
    }
}

internal fun LearnSession.startAttempt(pause: Boolean = false) {
    if (!canPlay) return
    stop()
    savePosition()
    if (!pause) feedback = ""
    if (pause || source == Source.MIC) demo = true
    job = scope.launch {
        if (pause) {
            delay(950)
        }
        if (source == Source.MIC) delay(450)
        demo = false
        val run = Attempt(phrase, bpm, useClock, lesson.needsRelease, lesson.tap, partial)
        val zero = now + if (useClock) (4 * run.beat).roundToLong() else 0L
        run.start(zero)
        attempt = run
        position = run.index
        scheduleHint()
        if (useClock) {
            metronome = scope.launch {
                var i = -4
                while (isActive && attempt === run && i * run.beat < run.offsets.last()) {
                    waitUntil(zero + (i * run.beat).roundToLong())
                    beatLabel = if (i < 0) resources.getString(R.string.get_ready, -i) else resources.getString(R.string.beat_count, i % 4 + 1)
                    click()
                    i++
                }
            }
        }
        while (isActive && attempt === run && (run.hold || run.timed)) {
            val time = now - history.latency(source)
            if (run.timed) {
                run.tick(time)
                refresh(run)
            } else {
                val remaining = run.releaseAt?.minus(time)
                beatLabel = when {
                    remaining == null -> ""
                    remaining <= 50 -> resources.getString(R.string.release_now)
                    remaining <= run.beat -> resources.getString(R.string.hold_two)
                    else -> resources.getString(R.string.hold_one)
                }
            }
            delay(20)
        }
    }
}

internal fun LearnSession.calibrate() {
    stop()
    calibrating = true
    taps.clear()
    lastCalibrationSlot = -1L
    feedback = resources.getString(R.string.calibration)
    job = scope.launch {
        calibrationOrigin = now + 1700
        for (i in -2..5) {
            waitUntil(calibrationOrigin + i * 750)
            beatLabel = if (i < 0) resources.getString(R.string.get_ready, -i) else resources.getString(R.string.tap_six, i + 1)
            click()
        }
        delay(400)
        feedback = if (taps.size >= 4) {
            val offset = taps.sorted()[taps.size / 2].toInt().coerceIn(-200, 200)
            history.calibrate(source, offset)
            resources.getString(R.string.timing_saved, offset)
        } else resources.getString(R.string.few_taps)
        calibrating = false
        beatLabel = ""
    }
}
