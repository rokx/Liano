package com.rokx.liano.learn

import android.content.res.Resources
import com.rokx.liano.MidiNoteExtractor
import com.rokx.liano.R
import com.rokx.liano.displayPitch
import com.rokx.liano.midiNoteNumberForName
import org.json.JSONArray
import org.json.JSONObject

internal enum class Skill(val label: Int) {
    KEYS(R.string.keys), EAR(R.string.ear), PULSE(R.string.pulse), HOLD(R.string.duration),
    READING(R.string.reading), HANDS(R.string.hands), CHORDS(R.string.harmony), FLOW(R.string.fluency),
    STUDY(R.string.study)
}

internal enum class Source(val title: Int) { TOUCH(R.string.touch), MIC(R.string.mic), MIDI(R.string.usb_midi) }
internal enum class Hand(val title: Int) { BOTH(R.string.together), LEFT(R.string.left), RIGHT(R.string.right) }

internal data class Step(val keys: Set<Int>, val beats: Float = 1f, val left: Set<Int> = emptySet()) {
    fun label(resources: Resources): String = keys.sorted().joinToString(" + ") {
        displayPitch(resources, MidiNoteExtractor.noteName(it))
    }.ifEmpty { resources.getString(R.string.rest) }

    fun forHand(hand: Hand): Step = when (hand) {
        Hand.BOTH -> this
        Hand.LEFT -> copy(keys = left)
        Hand.RIGHT -> copy(keys = keys - left, left = emptySet())
    }

    fun transpose(offset: Int): Step = copy(
        keys = keys.map { it + offset }.toSet(),
        left = left.map { it + offset }.toSet()
    )
}

internal data class Lesson(
    val id: String,
    val stage: Int,
    val title: String,
    val skill: Skill,
    val playful: String,
    val focused: String,
    val hint: String,
    val bpm: Int,
    val guide: List<Step>,
    val challenge: List<Step>,
    val song: String? = null,
    val reflection: String = "",
    val prerequisite: String? = null
) {
    val timed get() = skill == Skill.PULSE || skill == Skill.FLOW
    val needsRelease get() = skill == Skill.HOLD
    val lab get() = id == "studio"
    val tap get() = skill == Skill.PULSE
    val twoHands get() = challenge.any { it.left.isNotEmpty() } && challenge.any { it.keys != it.left }
    val minutes get() = if (stage <= 2) 3 else if (stage <= 5) 5 else 8
}

internal val stages = listOf(
    R.string.stage_keys, R.string.stage_melody, R.string.stage_beat, R.string.stage_read,
    R.string.stage_hands, R.string.stage_chords, R.string.stage_flow, R.string.stage_study
)

// Lowercase pitches are assigned to the left hand. A dash occupies a silent beat.
internal fun parsePhrase(text: String): List<Step> = text.trim().split(Regex("\\s+")).map { token ->
    val names = token.substringBefore(':').split('+').filter { it != "-" }
    fun pitch(name: String) = requireNotNull(midiNoteNumberForName(name.uppercase())) { "Unknown pitch $name" }
    val beats = token.substringAfter(':', "1").toFloat()
    require(beats > 0)
    Step(names.map(::pitch).toSet(), beats, names.filter { it.first().isLowerCase() }.map(::pitch).toSet())
}

// Copy order in values*/course.xml: title, playful prompt, focused prompt, hint, optional reflection.
private val lessonText = mapOf(
    "find-c" to R.array.lesson_find_c,
    "nearby" to R.array.lesson_nearby,
    "steps" to R.array.lesson_steps,
    "repeat" to R.array.lesson_repeat,
    "copy" to R.array.lesson_copy,
    "pulse" to R.array.lesson_pulse,
    "hold" to R.array.lesson_hold,
    "boats" to R.array.lesson_boats,
    "skips" to R.array.lesson_skips,
    "rest" to R.array.lesson_rest,
    "treble" to R.array.lesson_treble,
    "bass" to R.array.lesson_bass,
    "cross" to R.array.lesson_cross,
    "pairs" to R.array.lesson_pairs,
    "anchor" to R.array.lesson_anchor,
    "thirds" to R.array.lesson_thirds,
    "triads" to R.array.lesson_triads,
    "inversions" to R.array.lesson_inversions,
    "subdivide" to R.array.lesson_subdivide,
    "flight" to R.array.lesson_flight,
    "reel" to R.array.lesson_reel,
    "g-major" to R.array.lesson_g_major,
    "transpose" to R.array.lesson_transpose,
    "perform" to R.array.lesson_perform
)

internal fun readCourse(resources: Resources): List<Lesson> {
    val assets = resources.assets
    val lessons = assets.open("lessons.json").bufferedReader().use { JSONArray(it.readText()) }
    return List(lessons.length()) { index ->
        val row = lessons.getJSONObject(index)
        val copy = resources.getStringArray(lessonText.getValue(row.getString("id")))
        val song = row.optString("song").ifEmpty { null }
        val excerpt = song?.let {
            val file = assets.open("songs/$it.json").bufferedReader().use { reader -> JSONObject(reader.readText()) }
            val from = row.optDouble("from", 0.0).toFloat()
            val until = row.getDouble("until").toFloat()
            if (file.has("timedNotes")) {
                val notes = file.getJSONArray("timedNotes")
                val events = List(notes.length()) { i ->
                    val note = notes.getJSONObject(i)
                    Attack(requireNotNull(midiNoteNumberForName(note.getString("name"))),
                        note.getDouble("startBeat").toFloat(), note.getDouble("lengthBeats").toFloat())
                }
                phraseFromAttacks(events.filter { note -> note.start >= from && note.start < until })
            } else {
                val notes = file.getJSONArray("notes")
                List(notes.length()) { i -> Step(setOf(requireNotNull(midiNoteNumberForName(notes.getString(i))))) }
                    .subList(from.toInt(), until.toInt())
            }
        }
        Lesson(
            row.getString("id"), row.getInt("stage"), copy[0],
            Skill.valueOf(row.getString("skill")), copy[1], copy[2],
            copy[3], row.getInt("bpm"), parsePhrase(row.getString("guide")),
            excerpt ?: parsePhrase(row.getString("challenge")), song, copy.getOrNull(4).orEmpty(),
            if (index == 0) null else lessons.getJSONObject(index - 1).getString("id")
        )
    }
}

internal data class Attack(val key: Int, val start: Float, val length: Float)

// Group simultaneous attacks. For imported polyphony the drill follows onsets, not pedal sustain.
internal fun phraseFromAttacks(events: List<Attack>): List<Step> {
    val groups = events.groupBy { it.start }.toSortedMap().entries.toList()
    return buildList {
        groups.forEachIndexed { i, (start, notes) ->
            val keys = notes.map { it.key }.toSet()
            val gap = groups.getOrNull(i + 1)?.key?.minus(start)
            val length = notes.maxOf { it.length }
            val duration = gap?.let { minOf(it, length) } ?: length
            add(Step(keys, duration, keys.filter { it < 60 }.toSet()))
            if (gap != null && gap - duration > 0.01f) add(Step(emptySet(), gap - duration))
        }
    }
}
