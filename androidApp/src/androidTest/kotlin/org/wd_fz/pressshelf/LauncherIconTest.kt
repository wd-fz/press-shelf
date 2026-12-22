package org.wd_fz.pressshelf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.VectorDrawable
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherIconTest {
    private fun Drawable.render(side: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, side, side)
        draw(Canvas(bitmap))
        return bitmap
    }

    @Test
    fun installedLauncherUsesVectorLayersAndAReadableThemedSilhouette() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = app.getDrawable(app.applicationInfo.icon) as AdaptiveIconDrawable
        val background = checkNotNull(icon.background)
        val foreground = checkNotNull(icon.foreground)
        assertTrue(background is VectorDrawable)
        assertTrue(foreground is VectorDrawable)
        val tile = icon.render(48)
        assertEquals(255, Color.alpha(tile.getPixel(24, 24)))
        val backdrop = background.render(108)
        assertEquals(255, Color.alpha(backdrop.getPixel(0, 0)))
        val book = foreground.render(108)
        assertEquals(0, Color.alpha(book.getPixel(10, 10)))
        assertEquals(255, Color.alpha(book.getPixel(38, 49)))
        val ribbon = book.getPixel(66, 44)
        assertTrue(Color.red(ribbon) > Color.green(ribbon) && Color.green(ribbon) > Color.blue(ribbon))
        if (Build.VERSION.SDK_INT >= 33) {
            val monochrome = checkNotNull(icon.monochrome)
            assertTrue(monochrome is VectorDrawable)
            val mask = monochrome.render(108)
            assertEquals(255, Color.alpha(mask.getPixel(38, 49)))
            assertEquals(255, Color.alpha(mask.getPixel(66, 61)))
            assertEquals(0, Color.alpha(mask.getPixel(54, 49)))
            assertEquals(0, Color.alpha(mask.getPixel(66, 44)))
        }
    }
}
