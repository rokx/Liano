package com.rokx.liano.learn

import android.content.SharedPreferences
import com.rokx.liano.R

internal const val DAY = 86_400_000L

internal data class Record(
    val tries: Int = 0,
    val best: Int = 0,
    val independent: Int = 0,
    val due: Long = 0,
    val reviews: Int = 0,
    val lastHints: Int = 0,
    val speed: Int = 0,
    val weakIndex: Int = 0,
    val streak: Int = 0,
    val lastScore: Int = 0
) {
    val status get() = when {
        reviews > 0 -> R.string.retained
        independent > 0 -> R.string.independent
        tries > 0 -> R.string.practiced
        else -> R.string.unseen
    }

    fun after(card: ResultCard, bpm: Int, now: Long, review: Boolean): Record {
        val retained = review && independent > 0 && due in 1..now && card.independent
        val interval = when {
            !card.independent -> DAY
            !retained -> DAY
            reviews == 0 -> 3 * DAY
            else -> 7 * DAY
        }
        val next = if (card.independent && due > now) due else now + interval
        return copy(
            tries = tries + 1,
            best = maxOf(best, card.percent),
            independent = independent + if (card.independent) 1 else 0,
            due = next,
            reviews = reviews + if (retained) 1 else 0,
            lastHints = card.hints,
            speed = bpm,
            weakIndex = card.weakest,
            streak = if (card.independent && speed == bpm) streak + 1 else if (card.independent) 1 else 0,
            lastScore = card.percent
        )
    }
}

internal enum class Focus(val label: Int) {
    BALANCE(R.string.balance), PULSE(R.string.even), PEDAL(R.string.pedal), PHRASING(R.string.phrasing)
}

internal class History(private val store: SharedPreferences) {
    fun read(id: String) = Record(
        store.getInt("$id.tries", 0), store.getInt("$id.best", 0), store.getInt("$id.solo", 0),
        store.getLong("$id.due", 0), store.getInt("$id.reviews", 0), store.getInt("$id.hints", 0),
        store.getInt("$id.speed", 0), store.getInt("$id.weak", 0), store.getInt("$id.streak", 0),
        store.getInt("$id.last", 0)
    )

    fun write(id: String, record: Record) {
        store.edit().putInt("$id.tries", record.tries).putInt("$id.best", record.best)
            .putInt("$id.solo", record.independent).putLong("$id.due", record.due)
            .putInt("$id.reviews", record.reviews).putInt("$id.hints", record.lastHints)
            .putInt("$id.speed", record.speed).putInt("$id.weak", record.weakIndex)
            .putInt("$id.streak", record.streak).putInt("$id.last", record.lastScore).apply()
    }

    var playful: Boolean
        get() = store.getBoolean("playful", true)
        set(value) = store.edit().putBoolean("playful", value).apply()

    val setupDone get() = store.contains("playful")
    val resumeId get() = store.getString("lesson", null)
    val resumePhase get() = store.getString("phase", "GUIDE")
    val resumeBpm get() = store.getInt("tempo", 60)
    fun resumeAt(id: String, phase: String, tempo: Int) {
        store.edit().putString("lesson", id).putString("phase", phase).putInt("tempo", tempo).apply()
    }

    fun latency(source: Source) = store.getInt("latency.$source", 0)
    fun calibrate(source: Source, ms: Int) = store.edit().putInt("latency.$source", ms).apply()
    fun reflection(id: String) = store.getString("reflection.$id", null)?.let { name ->
        Focus.entries.firstOrNull { it.name == name }
    }
    fun reflect(id: String, focus: Focus) = store.edit().putString("reflection.$id", focus.name).apply()
}

internal fun nextLesson(course: List<Lesson>, records: Map<String, Record>): Lesson =
    course.firstOrNull { (records[it.id]?.independent ?: 0) == 0 } ?: course.last()

internal fun dueLesson(course: List<Lesson>, records: Map<String, Record>, now: Long): Lesson? =
    course.filter { (records[it.id]?.due ?: 0) in 1..now }
        .minByOrNull { records.getValue(it.id).due }

// Vary prompts on recall. Preserve the musical task, including repeats and held notes.
internal fun recallPhrase(lesson: Lesson, variant: Int): List<Step> {
    val steps = lesson.challenge
    if (lesson.skill == Skill.READING) return steps.shuffled(kotlin.random.Random(lesson.id.hashCode() + variant))
    if (lesson.id == "find-c") return parsePhrase("C4 C4")
    if (lesson.tap) return if (lesson.id == "pulse") List(6) { Step(setOf(60)) }
        else steps.reversed().dropWhile { it.keys.isEmpty() }
    if (lesson.id == "repeat") return parsePhrase("D4 D4 E4 C4 C4")
    val split = (1 + variant % (steps.size - 1).coerceAtLeast(1))
    return steps.drop(split) + steps.take(split)
}

// Exclude unattempted lessons. Recent struggles take priority over an old personal best.
internal fun weakestLesson(course: List<Lesson>, records: Map<String, Record>): Lesson? =
    course.filter {
        val record = records[it.id]
        record != null && record.tries > 0 && (record.lastScore < 90 || record.lastHints > 0)
    }.minByOrNull {
        val record = records.getValue(it.id)
        record.lastScore - minOf(3, record.lastHints) * 5
    }
