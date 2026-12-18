package io.github.hiruna_e46.imoladeck.bar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Boot
import io.github.hiruna_e46.imoladeck.MainActivity
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.DesignScale
import io.github.hiruna_e46.imoladeck.ui.LocalPrefs
import io.github.hiruna_e46.imoladeck.ui.QuickControls
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick controls over another app, opened from the bar. A see-through screen of its own, so the
 * app underneath keeps running and stays visible behind the sheet; leaving it (a touch outside,
 * Back, Home, or the bar's key again) closes it for good.
 */
class QuickActivity : ComponentActivity() {
    private var apps by mutableStateOf(AppRepo.last)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Boot.init(applicationContext)
        current = WeakReference(this)
        // Drawn edge to edge, so the dimming reaches under the bar.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (apps.isEmpty()) {
            // The launcher itself hasn't run since the unit started: find the unit's pages now.
            lifecycleScope.launch { apps = withContext(Dispatchers.IO) { AppRepo.load(applicationContext) } }
        }
        val barPx = BarService.barHeightPx(this)
        setContent {
            // Night mode can be changed from here, so it is worked out here too.
            LaunchedEffect(prefs.nightMode, UnitData.headlights) {
                Night.load(applicationContext)
                while (true) {
                    Night.update(prefs.nightMode, UnitData.headlights)
                    delay(30_000L)
                }
            }
            CompositionLocalProvider(LocalPrefs provides prefs) {
                DesignScale {
                    val top = with(LocalDensity.current) { barPx.toDp() } + 14.dp
                    QuickControls(
                        apps = apps,
                        top = top,
                        onClose = { finish() },
                        onSettings = {
                            try {
                                startActivity(
                                    Intent(this@QuickActivity, MainActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SETTINGS),
                                )
                            } catch (e: Exception) {
                                HealthLog.error("Quick controls: Settings", e)
                            }
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        showing = true
        BarService.refresh()
    }

    override fun onStop() {
        showing = false
        BarService.refresh()
        super.onStop()
        // Covered by something else (Home, another app): it doesn't wait around underneath.
        if (!isFinishing) finish()
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        showing = false
        BarService.refresh()
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        /** True while the sheet is on screen; the bar underlines its Quick controls key meanwhile. */
        @Volatile var showing = false
            private set
        private var current: WeakReference<QuickActivity>? = null

        fun close() {
            current?.get()?.finish()
        }
    }
}
