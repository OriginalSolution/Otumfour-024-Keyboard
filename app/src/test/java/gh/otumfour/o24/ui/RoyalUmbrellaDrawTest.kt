package gh.otumfour.o24.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import gh.otumfour.o24.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoyalUmbrellaDrawTest {
    @Test
    fun splashDrawsOnANarrowPhoneAndAFoldWithoutClippingTheCloth() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        draw(activity, 720, 1600, "splash-narrow.png", 0.9f)
        draw(activity, 1080, 2400, "splash-phone.png", 0.9f)
        draw(activity, 1080, 2400, "splash-turn.png", 2.6f)
        draw(activity, 1812, 2176, "splash-fold.png", 0.9f)
        draw(activity, 1600, 720, "splash-landscape.png", 0.9f)
    }

    @Test
    fun theFiveSecondClockStartsWhenTheUmbrellaIsFirstDrawn() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = RoyalUmbrellaView(activity).apply { durationMs = SplashTiming.FULL_MS }
        assertFalse(view.splashClockRunning)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1080, 2400)
        assertFalse(view.splashClockRunning)
        view.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1080, 2400, android.graphics.Bitmap.Config.ARGB_8888)))
        assertTrue(view.splashClockRunning)
    }

    @Test
    fun splashSettingDefaultsOnAndCanBeTurnedOff() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(SettingsStore.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val store = SettingsStore(context)
        assertTrue(store.get().splashAnimation)
        store.update { it.copy(splashAnimation = false) }
        assertFalse(SettingsStore(context).get().splashAnimation)
    }

    @Test
    fun turningTheSplashOffOpensHomeImmediately() {
        val context = RuntimeEnvironment.getApplication()
        SettingsStore(context).update { it.copy(splashAnimation = false) }
        val activity = Robolectric.buildActivity(SplashActivity::class.java).create().get()
        assertTrue(activity.isFinishing)
        val next = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, next.component?.className)
    }

    private fun draw(activity: Activity, width: Int, height: Int, name: String, seconds: Float) {
        val view = RoyalUmbrellaView(activity).apply {
            reduceMotion = true
            durationMs = SplashTiming.STILL_MS
            previewSeconds = seconds
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File("/tmp", name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val background = Color.parseColor(O24Color.BG)
        val corner = bitmap.getPixel(2, 2)
        assertEquals(background, corner)
        var ink = 0
        val step = 12
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                if (bitmap.getPixel(x, y) != background) ink++
                x += step
            }
            y += step
        }
        assertTrue("$name drew $ink samples", ink > 40)
        bitmap.recycle()
    }
}
