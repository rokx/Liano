package com.rokx.liano.learn

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rokx.liano.MidiNoteExtractor
import com.rokx.liano.R
import com.rokx.liano.TestPianoSound
import com.rokx.liano.displayPitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class Page { WELCOME, HOME, COURSE, PROGRESS, SETUP, LESSON, RESULT, PLACEMENT }
internal enum class Phase { GUIDE, CHALLENGE, REVIEW, PLACEMENT, DRILL }

internal class LearnSession(
    val resources: android.content.res.Resources,
    val nickname: String,
    val course: List<Lesson>,
    val history: History,
    val scope: CoroutineScope,
    val piano: TestPianoSound,
    val click: () -> Unit,
    val silence: () -> Unit,
    val changeInput: () -> Unit
) {
    var setupReturn = Page.HOME
    var page by mutableStateOf(if (history.setupDone) Page.HOME else Page.WELCOME)
    var playful by mutableStateOf(history.playful)
    var deviceReady by mutableStateOf(true)
    var source by mutableStateOf(Source.TOUCH)
    var device by mutableStateOf("")
    var velocity by mutableStateOf(0)
    var pedal by mutableStateOf(false)
    var records by mutableStateOf(course.associate { it.id to history.read(it.id) })
    val due get() = dueLesson(course, records, System.currentTimeMillis())
    val suggestedDrill get() = weakestLesson(course, records)
    val resume get() = course.find { it.id == history.resumeId } ?: nextLesson(course, records)
    val placement = listOf("nearby", "pulse", "treble", "pairs", "triads", "flight")
    var recommendation by mutableStateOf<Lesson?>(null)
    var lesson by mutableStateOf(course.first())
    var phase by mutableStateOf(Phase.GUIDE)
    var bpm by mutableStateOf(60)
    var hand by mutableStateOf(Hand.BOTH)
    var from by mutableStateOf(0)
    var until by mutableStateOf(1)
    var shift by mutableStateOf(0)
    var repeat by mutableStateOf(false)
    var useClock by mutableStateOf(false)
    var feedback by mutableStateOf("")
    var message by mutableStateOf("")
    var position by mutableStateOf(0)
    var pressed by mutableStateOf(emptySet<Int>())
    var demo by mutableStateOf(false)
    var heard by mutableStateOf(false)
    var revealed by mutableStateOf(false)
    var card by mutableStateOf<ResultCard?>(null)
    var beatLabel by mutableStateOf("")
    var calibrating by mutableStateOf(false)
    var attempt by mutableStateOf<Attempt?>(null)
    var job: Job? = null
    var metronome: Job? = null
    var idle: Job? = null
    var lastCalibrationSlot = -1L
    var calibrationOrigin = 0L
    val taps = mutableListOf<Long>()
    var mutedUntil = 0L
    val now get() = SystemClock.elapsedRealtime()
    val record get() = records[lesson.id] ?: Record()
    val inGuide get() = phase == Phase.GUIDE || phase == Phase.DRILL
    val listening get() = lesson.skill == Skill.EAR && !inGuide
    val base get() = when (phase) {
        Phase.GUIDE -> lesson.guide
        Phase.REVIEW -> recallPhrase(lesson, record.reviews)
        else -> lesson.challenge
    }
    val phrase get() = base.subList(from, until).map { it.forHand(hand).transpose(shift) }
    val restricted get() = source == Source.MIC && (lesson.needsRelease || useClock || phrase.any { it.keys.size > 1 })
    val partial get() = hand != Hand.BOTH || from != 0 || until != base.size || shift != 0 ||
        (lesson.timed && !useClock) || phase == Phase.DRILL
    val canPlay get() = deviceReady && phrase.any { it.keys.isNotEmpty() } && !restricted
    val prompt get() = when {
        phase == Phase.REVIEW -> resources.getString(R.string.review_prompt)
        phase == Phase.DRILL -> resources.getString(R.string.drill_tip)
        playful -> lesson.playful
        else -> lesson.focused
    }
    val active get() = attempt != null || demo || calibrating

    fun style(kids: Boolean) {
        playful = kids
        history.playful = kids
    }

    fun select(input: Source) {
        interrupt()
        deviceReady = input == Source.TOUCH
        source = input
        velocity = 0
        pedal = false
        changeInput()
    }

    fun navigate(target: Page) {
        stop()
        feedback = ""
        if (target == Page.SETUP) setupReturn = page
        page = target
    }

    fun continueCourse() {
        val target = resume
        val saved = target.id == history.resumeId
        val next = if (saved && history.resumePhase == Phase.CHALLENGE.name) Phase.CHALLENGE else Phase.GUIDE
        val savedTempo = history.resumeBpm
        open(target, next)
        if (saved) {
            bpm = savedTempo.coerceIn(30, 150)
            savePosition()
        }
    }

    fun open(target: Lesson, next: Phase = Phase.GUIDE) {
        navigate(Page.LESSON)
        val same = lesson.id == target.id
        lesson = target
        phase = next
        if (!same || next == Phase.GUIDE || next == Phase.PLACEMENT) {
            bpm = (record.speed.takeIf { it > 0 } ?: lesson.bpm).coerceIn(30, 150)
        }
        useClock = lesson.timed
        repeat = false
        shift = 0
        hand = Hand.BOTH
        heard = false
        from = 0
        until = if (lesson.lab) minOf(8, base.size) else base.size
        card = null
        savePosition()
    }

    fun savePosition() {
        if (!lesson.lab && (phase == Phase.GUIDE || phase == Phase.CHALLENGE)) {
            history.resumeAt(lesson.id, phase.name, bpm)
        }
    }

    fun drill(index: Int, target: Lesson = lesson) {
        open(target, Phase.DRILL)
        from = (index - 1).coerceIn(0, base.lastIndex)
        until = minOf(base.size, from + 3)
        bpm = (bpm - 10).coerceAtLeast(30)
    }

    fun resetRange() {
        from = 0
        until = base.size
        hand = Hand.BOTH
        shift = 0
        useClock = lesson.timed
        heard = false
    }

    fun stop() {
        job?.cancel()
        metronome?.cancel()
        idle?.cancel()
        silence()
        pressed.forEach(piano::noteOff)
        pressed = emptySet()
        attempt = null
        position = 0
        message = ""
        beatLabel = ""
        demo = false
        revealed = false
        calibrating = false
    }

    fun interrupt() {
        if (active) feedback = resources.getString(R.string.paused)
        stop()
    }

    fun hint() {
        val run = attempt ?: return
        if (!revealed) run.hint()
        revealed = true
        feedback = lesson.hint
    }

    fun press(key: Int, time: Long = now) {
        if (demo || time < mutedUntil) return
        if (calibrating) {
            val offset = time - calibrationOrigin
            if (offset >= -300) {
                val slot = (offset + 375) / 750
                if (slot in 0..5 && slot > lastCalibrationSlot) {
                    lastCalibrationSlot = slot
                    taps.add(offset - slot * 750)
                    feedback = resources.getString(R.string.captured, taps.size)
                }
            }
            return
        }
        if (page == Page.SETUP) {
            feedback = resources.getString(R.string.pitch_heard, displayPitch(resources, MidiNoteExtractor.noteName(key)))
        } else if (attempt == null) return
        if (key in pressed) return
        pressed = pressed + key
        if (source == Source.TOUCH && (!lesson.tap || page == Page.SETUP)) piano.noteOn(key)
        val run = attempt ?: return
        feedback = ""
        run.press(key, time - history.latency(source))
        refresh(run)
    }

    fun release(key: Int, time: Long = now) {
        if (demo) return
        pressed = pressed - key
        if (source == Source.TOUCH) piano.noteOff(key)
        val run = attempt ?: return
        run.release(key, time - history.latency(source))
        refresh(run)
    }

    fun refresh(run: Attempt) {
        if (attempt !== run) return
        message = run.message?.let { cue ->
            val args = cue.arguments.map { if (it is Step) it.label(resources) else it }
            resources.getString(cue.resource, *args.toTypedArray())
        }.orEmpty()
        if (run.finished) {
            finish(run.result())
        } else if (position != run.index) {
            position = run.index
            revealed = false
            feedback = ""
            scheduleHint()
        }
    }

    private fun finish(result: ResultCard) {
        // Allow the last touch note to sound after the keyboard leaves composition.
        val ringing = pressed
        if (source == Source.TOUCH && ringing.isNotEmpty() && !lesson.tap) {
            pressed = emptySet()
            scope.launch {
                delay(240)
                (ringing - pressed).forEach(piano::noteOff)
            }
        }
        stop()
        card = result
        if (phase == Phase.PLACEMENT) {
            val next = placement.getOrNull(placement.indexOf(lesson.id) + 1)
            if (result.independent && next != null) {
                open(course.first { it.id == next }, Phase.PLACEMENT)
            } else {
                recommendation = if (result.independent) course.first { it.stage == 8 } else lesson
                navigate(Page.PLACEMENT)
            }
            return
        }
        if (result.played && !lesson.lab && !inGuide && !result.partial) {
            val updated = record.after(result, bpm, System.currentTimeMillis(), phase == Phase.REVIEW)
            history.write(lesson.id, updated)
            records = records + (lesson.id to updated)
            if (phase == Phase.CHALLENGE && result.independent) {
                course.getOrNull(course.indexOf(lesson) + 1)?.let {
                    history.resumeAt(it.id, Phase.GUIDE.name, it.bpm)
                }
            }
        }
        if (result.played && phase == Phase.GUIDE && !lesson.lab && !result.partial) history.resumeAt(lesson.id, Phase.CHALLENGE.name, bpm)
        if (result.played && repeat && phase != Phase.PLACEMENT) {
            feedback = resources.getString(R.string.loop_done, result.percent)
            startAttempt(pause = true)
            return
        }
        feedback = ""
        page = Page.RESULT
    }
}
