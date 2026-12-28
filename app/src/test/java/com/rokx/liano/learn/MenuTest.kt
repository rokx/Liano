package com.rokx.liano.learn

import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Button
import com.rokx.liano.ButtonGrid
import com.rokx.liano.MainActivity
import com.rokx.liano.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "sl-rSI-w640dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MenuTest {
    @Test
    fun menuOpensLearnWithTheActivePlayer() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val songs = activity.findViewById<ButtonGrid>(R.id.sheetButtonContainer)
            assertEquals(16, songs.childCount)
            assertTrue((songs.getChildAt(6) as Button).text.contains("Papirnate ladjice"))
            val learn = activity.findViewById<Button>(R.id.learnButton)
            assertEquals("Učenje", learn.text.toString())
            val coordinates = IntArray(2)
            learn.getLocationInWindow(coordinates)
            val color = bitmap.getPixel(coordinates[0] + 12, coordinates[1] + learn.height / 2)
            assertTrue(android.graphics.Color.green(color) > 180)
            assertTrue(learn.performClick())
            val intent = shadowOf(activity).nextStartedActivity
            assertEquals(LearnActivity::class.java.name, intent.component?.className)
            assertEquals("default", intent.getStringExtra("player"))
        }
    }
}
