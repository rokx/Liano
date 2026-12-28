package com.rokx.liano.learn

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import com.rokx.liano.R
import com.rokx.liano.displayPitch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CourseTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun resources(language: String): Resources {
        val configuration = Configuration(app.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(language))
        return app.createConfigurationContext(configuration).resources
    }

    @Test
    fun languagesShareMusicAndProgressIds() {
        val sl = resources("sl")
        val en = resources("en")
        assertEquals("Učenje", sl.getString(R.string.learn))
        assertEquals("H4", displayPitch(sl, "B4"))
        assertEquals("B4", displayPitch(en, "B4"))
        val course = readCourse(en)
        val translated = readCourse(sl)
        assertEquals(24, course.map { it.id }.toSet().size)
        assertEquals((1..8).toSet(), course.map { it.stage }.toSet())
        assertEquals("boats", course[7].id)
        assertEquals(8f, course[7].challenge.sumOf { it.beats.toDouble() }.toFloat(), 0.001f)
        assertEquals(course.map { it.id }, translated.map { it.id })
        course.zip(translated).forEach { (english, local) ->
            assertEquals(english.guide, local.guide)
            assertEquals(english.challenge, local.challenge)
            assertNotEquals(english.title, local.title)
            assertNotEquals(english.playful, local.playful)
            assertNotEquals(english.focused, local.focused)
            assertNotEquals(english.hint, local.hint)
        }
    }

    @Test
    fun everyLessonAndReviewCanBeCompletedWithTouchEvents() {
        readCourse(resources("sl")).forEach { lesson ->
            for (phrase in listOf(lesson.guide, lesson.challenge, recallPhrase(lesson, 0))) {
                val run = Attempt(phrase, lesson.bpm, lesson.timed, lesson.needsRelease, lesson.tap, false)
                run.start(0)
                phrase.forEachIndexed { index, step ->
                    val time = run.offsets[index]
                    step.keys.forEach { run.press(it, time) }
                    val end = if (lesson.needsRelease) run.offsets[index + 1] else time + 80
                    step.keys.forEach { run.release(it, end) }
                }
                run.tick(run.offsets.last() + 500)
                assertTrue(lesson.id, run.finished)
                assertTrue(lesson.id, run.result().independent)
            }
        }
    }

    @Test
    fun reviewAndDrillRecommendationsUseEvidence() {
        val course = readCourse(resources("sl"))
        val first = course.first()
        val second = course[1]
        val data = mapOf(
            first.id to Record(tries = 2, best = 100, lastScore = 100, due = DAY, independent = 1),
            second.id to Record(tries = 1, best = 50, lastScore = 50, due = 2 * DAY)
        )
        assertEquals(first, dueLesson(course, data, DAY))
        assertEquals(second, weakestLesson(course, data))
        assertEquals(second, nextLesson(course, data))
        assertNull(weakestLesson(course, emptyMap()))
    }

    @Test
    fun historyIsLocalToEachPlayerAndRestoresChallenge() {
        val a = History(app.getSharedPreferences("learn_a", Context.MODE_PRIVATE))
        val b = History(app.getSharedPreferences("learn_b", Context.MODE_PRIVATE))
        a.playful = false
        a.reflect("perform", Focus.BALANCE)
        a.resumeAt("boats", Phase.CHALLENGE.name, 55)
        a.write("boats", Record(tries = 1, independent = 1))
        assertTrue(b.playful)
        assertNull(b.resumeId)
        assertEquals(0, b.read("boats").independent)
        val restored = History(app.getSharedPreferences("learn_a", Context.MODE_PRIVATE))
        assertEquals(Focus.BALANCE, restored.reflection("perform"))
        assertEquals("boats", restored.resumeId)
        assertEquals("CHALLENGE", restored.resumePhase)
        assertEquals(55, restored.resumeBpm)
        assertEquals(1, restored.read("boats").independent)
    }
}
