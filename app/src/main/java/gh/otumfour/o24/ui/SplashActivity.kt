package gh.otumfour.o24.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import gh.otumfour.o24.data.SettingsStore

/** Cold launch of the setup app. The keyboard does not show this. */
class SplashActivity : AppCompatActivity() {
    private var opened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        prepareEdgeToEdge()
        val enabled = SettingsStore(this).get().splashAnimation
        val reduceMotion = reduceMotion()
        val hold = SplashTiming.holdMs(enabled, reduceMotion)
        if (hold == 0L) {
            openHome()
            return
        }
        val umbrella = RoyalUmbrellaView(this).apply {
            durationMs = hold
            this.reduceMotion = reduceMotion
            contentDescription = getString(gh.otumfour.o24.R.string.brand_name)
            onFinished = { openHome() }
            setOnClickListener { openHome() }
        }
        setContentView(umbrella)
        umbrella.applySystemBarInsets()
    }

    private fun reduceMotion(): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE)
        }.getOrDefault(1f)
        return scale == 0f
    }

    private fun openHome() {
        if (opened || isFinishing) return
        opened = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        finish()
        overridePendingTransition(0, 0)
    }
}
