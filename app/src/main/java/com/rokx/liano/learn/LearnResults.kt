package com.rokx.liano.learn

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.rokx.liano.R

@Composable
internal fun Inputs(s: LearnSession) {
    Actions {
        Source.entries.forEach { input ->
            Action(stringResource(input.title), s.source == input) { s.select(input) }
        }
    }
}

@Composable
internal fun Setup(s: LearnSession) {
    Title(stringResource(R.string.style))
    Actions {
        Action(stringResource(R.string.playful), s.playful) { s.style(true) }
        Action(stringResource(R.string.focused), !s.playful) { s.style(false) }
    }
    val pedalText = if (s.pedal) stringResource(R.string.pedal_down) else stringResource(R.string.pedal_up)
    Panel {
        Kicker(stringResource(R.string.input_check))
        if (!s.calibrating) Inputs(s)
        Text(s.device)
        Text(if (s.calibrating) s.beatLabel else stringResource(R.string.test_note))
        if (s.source == Source.MIDI) {
            Text(stringResource(R.string.velocity, s.velocity, pedalText))
        }
        Text(s.feedback, color = Gold)
        if (!s.calibrating) Keys(s, listOf(60, 72), emptySet(), compact = true)
        else if (s.source == Source.TOUCH) TapPad { s.press(60) }
        if (s.source != Source.MIC && !s.calibrating) {
            Action(stringResource(R.string.calibrate, s.history.latency(s.source))) { s.calibrate() }
        }
    }
}

@Composable
internal fun Results(s: LearnSession, playSong: (String) -> Unit) {
    val result = s.card ?: return
    val pedalText = if (s.pedal) stringResource(R.string.pedal_down) else stringResource(R.string.pedal_up)
    val lesson = s.lesson
    val advanced = !s.inGuide && result.independent && !lesson.lab
    val next = s.course.getOrNull(s.course.indexOf(lesson) + 1)
    Kicker(lesson.title)
    Title(when {
        !result.played -> stringResource(R.string.no_input)
        lesson.lab -> stringResource(R.string.passage_done)
        s.inGuide -> stringResource(R.string.practice_done)
        advanced && s.playful -> stringResource(R.string.star)
        advanced -> stringResource(R.string.independent_done)
        else -> stringResource(R.string.try_more)
    })
    Panel {
        Text(when {
            result.timed -> stringResource(R.string.on_time, result.correct, result.total, result.extra)
            result.duration -> stringResource(R.string.held, result.correct, result.total)
            else -> stringResource(R.string.first_try, result.correct, result.total)
        })
        Text(stringResource(R.string.score_line, result.percent, result.hints, s.bpm), color = Fog)
        if (result.partial) Text(stringResource(R.string.only_practice))
        if (result.hints > 0) Text(stringResource(R.string.no_hints))
        if (s.source == Source.MIDI) Text(stringResource(R.string.last_velocity, s.velocity, pedalText))
        Actions {
            when {
                s.inGuide && !lesson.lab && result.played -> Action(stringResource(R.string.try_solo), true) { s.open(lesson, Phase.CHALLENGE) }
                result.partial && !lesson.lab -> Action(stringResource(R.string.full_challenge), true) { s.open(lesson, Phase.CHALLENGE) }
                advanced && next != null -> Action(stringResource(R.string.next_lesson), true) { s.open(next) }
            }
            Action(stringResource(R.string.again), !advanced && !s.inGuide) { s.navigate(Page.LESSON) }
            if (!lesson.lab) Action(stringResource(R.string.done)) { s.navigate(Page.HOME) }
        }
        if (result.percent < 100 || s.record.streak >= 2 && s.bpm < 150) {
            Actions {
                if (result.percent < 100) {
                    if (!result.partial && !s.inGuide && !lesson.lab) {
                        Action(stringResource(R.string.work_step, result.weakest + 1)) { s.drill(result.weakest) }
                    }
                    if (s.bpm > 30) Action(stringResource(R.string.slow_down)) {
                        s.bpm = (s.bpm - 10).coerceAtLeast(30)
                        s.navigate(Page.LESSON)
                    }
                }
                if (advanced && s.record.streak >= 2 && s.bpm < 150) Action(stringResource(R.string.faster)) {
                    s.bpm = (s.bpm + 5).coerceAtMost(150)
                    s.navigate(Page.LESSON)
                }
            }
        }
        lesson.song?.let { song -> Action(stringResource(R.string.full_song)) { playSong(song) } }
    }
    if (lesson.reflection.isNotEmpty()) {
        Panel {
            Kicker(stringResource(R.string.performance_review))
            Text(lesson.reflection)
            var focus by remember { mutableStateOf(s.history.reflection(lesson.id)) }
            Text(stringResource(R.string.focus_question))
            Actions {
                Focus.entries.forEach { label ->
                    Action(stringResource(label.label), focus == label) {
                        focus = label
                        s.history.reflect(lesson.id, label)
                    }
                }
            }
        }
    }
}
