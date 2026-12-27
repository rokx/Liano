package com.rokx.liano

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ResponsiveLayoutTest {
    @Test
    fun menuAndPracticeFitResizedWindows() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.Theme_Liano)
            val root = LayoutInflater.from(context).inflate(R.layout.activity_main, null)
            val menu = root.findViewById<View>(R.id.sheetSelectionContainer)
            val play = root.findViewById<View>(R.id.playContainer)
            val songs = root.findViewById<ButtonGrid>(R.id.sheetButtonContainer)
            repeat(6) { songs.addView(Button(context).apply { text = "Steps and Skips" }) }
            fun px(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()
            fun exact(size: Int) = View.MeasureSpec.makeMeasureSpec(px(size), View.MeasureSpec.EXACTLY)
            for ((width, height) in listOf(568 to 320, 1024 to 768, 360 to 640)) {
                menu.visibility = View.VISIBLE
                play.visibility = View.GONE
                root.measure(exact(width), exact(height))
                root.layout(0, 0, px(width), px(height))
                val actions = root.findViewById<ButtonGrid>(R.id.menuActions)
                val updates = root.findViewById<Button>(R.id.checkUpdatesButton)
                assertTrue(updates.width > 0 && updates.right <= actions.width)
                assertTrue(updates.height > 0 && updates.bottom <= actions.height)
                for (i in 0 until songs.childCount) {
                    val button = songs.getChildAt(i)
                    assertTrue(button.width > 0 && button.left >= 0 && button.right <= songs.width)
                    assertTrue(button.height > 0 && button.bottom <= songs.height)
                }
                menu.visibility = View.GONE
                play.visibility = View.VISIBLE
                root.measure(exact(width), exact(height))
                root.layout(0, 0, px(width), px(height))
                assertTrue(root.findViewById<View>(R.id.noteBand).height >= px(128))
                val last = root.findViewById<View>(R.id.testKeyboardToggleButton)
                val strip = last.parent.parent as HorizontalScrollView
                strip.isSmoothScrollingEnabled = false
                strip.fullScroll(View.FOCUS_RIGHT)
                assertTrue(last.right <= strip.scrollX + strip.width)
            }
        }
    }
}
