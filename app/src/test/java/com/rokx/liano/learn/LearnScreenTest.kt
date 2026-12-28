package com.rokx.liano.learn

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "sl-rSI-w640dp-h360dp-land")
class LearnScreenTest {
    @get:Rule val compose = createAndroidComposeRule<LearnActivity>()

    @Test
    fun slovenianLearnerCanEnterPracticeAndStop() {
        compose.onNodeWithText("Izberi igrivo učenje").performScrollTo().performClick()
        compose.onNodeWithText("Začni od začetka").performScrollTo().performClick()
        compose.onNodeWithText("Poišči srednji C").assertExists()
        compose.onNodeWithText("Začni vajo").performClick()
        compose.onNodeWithText("Namig").performClick()
        compose.onNodeWithText("Ustavi").performClick()
        compose.onNodeWithText("Začni vajo").assertExists()
    }
}
