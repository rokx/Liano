package com.rokx.liano.learn

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rokx.liano.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class LessonAssetsTest {
    @Test
    fun slovenianLessonsAreAccessibleInInstalledApp() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(app.resources.configuration)
        config.setLocale(Locale.forLanguageTag("sl-SI"))
        val resources = app.createConfigurationContext(config).resources
        assertEquals("Učenje", resources.getString(R.string.learn))
        val course = readCourse(resources)
        assertEquals("Zaigraj Papirnate ladjice", course[7].title)
        assertEquals(24, course.size)
    }
}
