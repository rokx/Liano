package com.rokx.liano.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rokx.liano.MidiNoteExtractor
import com.rokx.liano.NoteBandView
import com.rokx.liano.PianoKeyboardView
import com.rokx.liano.R

@Composable
internal fun ColumnScope.LessonScreen(s: LearnSession, compact: Boolean, read: (String) -> Unit) {
    val steps = s.phrase
    val current = steps.getOrNull(s.position)
    val mask = s.listening && !s.revealed
    val hideNames = s.lesson.skill == Skill.READING && !s.inGuide && !s.revealed
    val stage = when (s.phase) {
        Phase.GUIDE -> stringResource(R.string.guide)
        Phase.CHALLENGE -> stringResource(R.string.challenge)
        Phase.REVIEW -> stringResource(R.string.review)
        Phase.PLACEMENT -> stringResource(R.string.placement)
        Phase.DRILL -> stringResource(R.string.drill)
    }
    val startLabel = when {
        s.lesson.tap -> stringResource(R.string.start_count)
        s.useClock -> stringResource(R.string.count_in)
        s.inGuide -> stringResource(R.string.start_practice)
        else -> stringResource(R.string.start_challenge)
    }
    val practice = s.attempt != null
    if (!s.active) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker("$stage  ·  ${s.bpm} BPM  ·  ${s.device}")
            Text(s.prompt, fontSize = 18.sp, lineHeight = 24.sp)
            if (s.feedback.isNotEmpty()) Text(s.feedback, color = Mint)
            if (s.restricted) {
                Text(stringResource(R.string.restricted), color = Gold)
            }
            if (s.listening) Text(stringResource(R.string.by_memory))
            else if (!s.lesson.tap) Score(steps, 0, compact)
            if (!mask && !hideNames) Sequence(steps, s.lesson.tap, -1)
            if (s.phase == Phase.GUIDE) {
                Actions {
                    Action(stringResource(R.string.tip)) { s.feedback = s.lesson.hint }
                    if (!s.lesson.lab) Action(stringResource(R.string.skip)) {
                        s.open(s.lesson, Phase.CHALLENGE)
                    }
                }
            }
            Inputs(s)
            if (s.phase != Phase.PLACEMENT) Options(s)
        }
        Actions {
            if (s.restricted || !s.deviceReady) Action(stringResource(R.string.use_touch), true) { s.select(Source.TOUCH) }
            Action(stringResource(R.string.listen), s.listening && !s.heard, steps.any { it.keys.isNotEmpty() }) { s.demonstrate() }
            Action(startLabel, true, s.canPlay && (!s.listening || s.heard)) { s.startAttempt() }
            Action(stringResource(R.string.read_aloud)) { read(s.prompt) }
        }
        return
    }

    val target = when {
        current == null -> ""
        mask -> stringResource(R.string.memory)
        current.keys.isEmpty() -> stringResource(R.string.rest)
        s.lesson.tap -> stringResource(R.string.tap)
        hideNames -> stringResource(R.string.read_staff)
        else -> current.label(LocalContext.current.resources)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${s.position + 1}/${steps.size}   $target   ${s.beatLabel}",
                color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            val note = s.feedback.ifBlank { s.message.ifBlank { stage } }
            Text(note, color = Fog, maxLines = if (compact) 2 else 4)
        }
        if (practice && s.phase != Phase.PLACEMENT && !s.lesson.tap) Action(stringResource(R.string.hint)) { s.hint() }
    }
    if (!mask && !s.lesson.tap) {
        Box(Modifier.weight(1f).fillMaxWidth()) { Score(steps, s.position, compact, fill = true) }
    } else {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (s.lesson.tap) Sequence(steps, true, s.position) else Title(stringResource(R.string.shape))
        }
    }
    if (s.lesson.tap) {
        if (s.source == Source.TOUCH && !s.demo) TapPad { s.press(60); s.release(60) }
        else Kicker(if (s.demo) stringResource(R.string.listen) else stringResource(R.string.tap_midi))
    } else {
        val suggested = if (s.revealed || (s.inGuide && !s.demo)) current?.keys.orEmpty() else emptySet()
        Keys(s, steps.flatMap { it.keys }, suggested, compact)
    }
}

@Composable
private fun Sequence(steps: List<Step>, tap: Boolean, position: Int) {
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { index, step ->
            val selected = position == index
            val name = if (tap && step.keys.isNotEmpty()) stringResource(R.string.tap) else step.label(LocalContext.current.resources)
            val duration = if (step.beats == 1f) "" else " ×${step.beats.toString().removeSuffix(".0")}"
            val color = if (selected) Gold else Fog
            Text(name + duration, color = Navy, modifier = Modifier.background(color, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
    LaunchedEffect(position) {
        if (position >= 0) scroll.scrollTo(scroll.maxValue * position / steps.lastIndex.coerceAtLeast(1))
    }
}

@Composable
private fun Score(steps: List<Step>, index: Int, compact: Boolean, fill: Boolean = false) {
    val notes = remember(steps) {
        steps.flatMapIndexed { i, step ->
            step.keys.map { key -> NoteBandView.SongNote(MidiNoteExtractor.noteName(key), i.toFloat(), step.beats, 0) }
        }
    }
    val size = if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if (compact) 108.dp else 156.dp)
    AndroidView(factory = { NoteBandView(it) }, modifier = size.background(Color(0xFFF9FBFF)), update = { view ->
        if (view.tag != steps) {
            view.tag = steps
            view.setSongNotes(notes, false)
            view.studyRests = steps.mapIndexedNotNull { i, step -> if (step.keys.isEmpty()) i else null }
        }
        view.showStudyStep(index)
    })
}

@Composable
internal fun Keys(s: LearnSession, pitches: List<Int>, suggested: Set<Int>, compact: Boolean) {
    val low = pitches.minOrNull() ?: 60
    val high = pitches.maxOrNull() ?: 71
    val first = (low / 12 * 12).coerceIn(0, 120)
    val last = maxOf(first + 12, high + if (high % 12 in listOf(1, 3, 6, 8, 10)) 1 else 0).coerceAtMost(127)
    AndroidView(
        factory = { context -> PianoKeyboardView(context) },
        modifier = Modifier.fillMaxWidth().height(if (compact) 92.dp else 155.dp),
        update = { keyboard ->
            keyboard.labelAllWhiteKeys = s.inGuide || s.revealed
            keyboard.setNoteRange(first, last)
            keyboard.setSuggestedNotes(suggested)
            keyboard.setPressedNotes(if (s.demo && s.listening) emptySet() else s.pressed)
            val touch = s.source == Source.TOUCH && !s.demo
            keyboard.onNotePressed = if (touch) ({ key -> s.press(key) }) else null
            keyboard.onNoteReleased = if (touch) ({ key -> s.release(key) }) else null
        }
    )
}

@Composable
private fun Options(s: LearnSession) {
    Panel {
        Kicker(stringResource(R.string.practice_opts))
        Actions {
            Action("− 5", enabled = s.bpm > 30) { s.bpm = (s.bpm - 5).coerceAtLeast(30); s.savePosition() }
            Text("${s.bpm} BPM")
            Action("+ 5", enabled = s.bpm < 150) { s.bpm = (s.bpm + 5).coerceAtMost(150); s.savePosition() }
            if (!s.lesson.tap && !s.lesson.needsRelease) Action(stringResource(R.string.timed), s.useClock) { s.useClock = !s.useClock }
            Action(stringResource(R.string.repeat_loop), s.repeat) { s.repeat = !s.repeat }
        }
        if (s.lesson.twoHands) Actions {
            Hand.entries.forEach { side -> Action(stringResource(side.title), s.hand == side) { s.hand = side; s.heard = false } }
        }
        if (s.base.size > 1) {
            Text(stringResource(R.string.step_range, s.from + 1, s.until, s.base.size))
            Actions {
                Action(stringResource(R.string.start_minus), enabled = s.from > 0) { s.from--; s.heard = false }
                Action(stringResource(R.string.start_plus), enabled = s.from + 1 < s.until) { s.from++; s.heard = false }
                Action(stringResource(R.string.end_minus), enabled = s.until > s.from + 1) { s.until--; s.heard = false }
                Action(stringResource(R.string.end_plus), enabled = s.until < s.base.size) { s.until++; s.heard = false }
                Action(stringResource(R.string.full_phrase)) { s.resetRange() }
            }
        }
        if (s.lesson.stage == 8) {
            val keys = s.phrase.flatMap { it.keys }
            Actions {
                Action("− 1", enabled = (keys.minOrNull() ?: 0) > 0 && s.shift > -12) { s.shift--; s.heard = false }
                Text(stringResource(R.string.transpose, s.shift))
                Action("+ 1", enabled = (keys.maxOrNull() ?: 127) < 127 && s.shift < 12) { s.shift++; s.heard = false }
            }
        }
        if (s.partial) Text(stringResource(R.string.practice_warning), color = Gold)
        if (s.phrase.none { it.keys.isNotEmpty() }) Text(stringResource(R.string.range_error))
    }
}

@Composable
internal fun TapPad(tap: () -> Unit) {
    val onTap by rememberUpdatedState(tap)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 70.dp).background(Mint, RoundedCornerShape(24.dp))
            .semantics {
                role = Role.Button
                onClick { onTap(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = { onTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        Text(stringResource(R.string.tap), color = Navy, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
