package com.rokx.liano.learn

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.rokx.liano.PianoKeyboardView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "sl-rSI-w640dp-h360dp-land-mdpi")
class TouchJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<LearnActivity>()

    private fun hitC() {
        compose.waitForIdle()
        compose.runOnIdle {
            fun findKeyboard(view: View): PianoKeyboardView? {
                if (view is PianoKeyboardView) return view
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) findKeyboard(view.getChildAt(i))?.let { return it }
                }
                return null
            }
            val keyboard = requireNotNull(findKeyboard(compose.activity.window.decorView))
            assertTrue(keyboard.width > 0 && keyboard.height > 0)
            val time = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(time, time, action, keyboard.width / 16f, keyboard.height * 0.8f, 0)
                keyboard.dispatchTouchEvent(event)
                event.recycle()
            }
        }
    }

    @Test
    fun firstStarRequiresGuidedAndIndependentKeyPresses() {
        compose.onNodeWithText("Izberi igrivo učenje").performScrollTo().performClick()
        compose.onNodeWithText("Začni od začetka").performScrollTo().performClick()
        compose.onNodeWithText("Začni vajo").performClick()
        hitC()
        compose.onNodeWithText("Poskusi samostojno").performClick()
        compose.onNodeWithText("Začni izziv").performClick()
        hitC()
        compose.onNodeWithText("Zvezdica je tvoja!", substring = true).assertExists()
        compose.onNodeWithText("Naslednja lekcija").performClick()
        compose.onNodeWithText("Spoznaj D in E").assertExists()
    }
}
