package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.TextScale

/**
 * What every way into the app needs before it shows anything. Android can start the process for
 * the launcher, for the bar in other apps or for the bar's Quick controls, in any order, so each
 * of them calls this first. Calling it again does nothing new.
 */
object Boot {
    private var started = false

    fun init(context: Context): Prefs {
        val app = context.applicationContext
        CrashLog.init(app)
        HealthLog.start(app)
        val prefs = Prefs.get(app)
        TextScale.prefs = prefs
        UnitData.start(app, prefs)
        // Night for the launcher, the bar and its Quick controls, whichever of them starts first.
        NightWatch.start(app, prefs)
        Radios.start(app)
        // The driver wants the bar and the unit has switched it off (some do at every ignition-off): put it back.
        BarService.ensure(app, prefs)
        if (!started) {
            started = true
            // Android can take the bar off its list a moment after the unit closed the app, which
            // may be after the check above: look once more when things have settled.
            Handler(Looper.getMainLooper()).postDelayed({ BarService.ensure(app, prefs) }, 6_000L)
        }
        return prefs
    }
}
