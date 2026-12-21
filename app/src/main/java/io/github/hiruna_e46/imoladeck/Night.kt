package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether the night look is active right now. Read by the UI, so changes repaint the screen. */
object Night {
    var on by mutableStateOf(false)

    /**
     * Time zone id to the zone's reference place (latitude, longitude), read from res/raw/tz_places.txt.
     * The unit's time zone says roughly where the car is, with no location permission and nothing online.
     */
    @Volatile
    private var places: Map<String, Pair<Double, Double>> = emptyMap()

    /** Reads the place table once, off the main thread. Until it is in, [placeFor] uses its fallback. */
    suspend fun load(context: Context) {
        if (places.isNotEmpty()) return
        val read = withContext(Dispatchers.IO) {
            runCatching {
                context.resources.openRawResource(R.raw.tz_places).bufferedReader().useLines { lines ->
                    val table = HashMap<String, Pair<Double, Double>>(700)
                    for (line in lines) {
                        val cols = line.split('\t')
                        if (cols.size < 3) continue
                        val lat = cols[1].toDoubleOrNull() ?: continue
                        val lon = cols[2].toDoubleOrNull() ?: continue
                        table[cols[0]] = lat to lon
                    }
                    table
                }
            }.getOrNull()
        }
        if (!read.isNullOrEmpty()) places = read
    }

    /** "auto" (Sunset) follows sunset and sunrise; "lights" follows the headlights; "on" and "off" force it. */
    fun update(mode: String, headlights: Boolean, now: Calendar = Calendar.getInstance()) {
        on = when (mode) {
            "on" -> true
            "off" -> false
            "lights" -> headlights
            else -> isDark(now)
        }
    }

    fun isDark(now: Calendar): Boolean {
        val tz = now.timeZone
        val (lat, lon) = placeFor(tz)
        return Sun.isDark(
            dayOfYear = now.get(Calendar.DAY_OF_YEAR),
            minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
            offsetMinutes = tz.getOffset(now.timeInMillis) / 60_000.0,
            lat = lat,
            lon = lon,
        )
    }

    /**
     * The place to work out sunset for. A zone that is not in the table (a bare "GMT+02:00", for example) gets
     * the equator on the meridian its standard time is built around, which gives about 6 to 6.
     */
    private fun placeFor(tz: TimeZone): Pair<Double, Double> = places[tz.id] ?: (0.0 to tz.rawOffset / 3_600_000.0 * 15.0)
}

/**
 * Keeps [Night] current for the whole process. The launcher, the menu bar and its Quick controls
 * all read Night.on, and the bar has to turn to its night inks at sunset even while the launcher is
 * hidden behind another app or was never opened (audit Q16). [Boot.init] starts it, whichever of
 * them starts first; from then on it looks again every 30 s on the main thread, for as long as the
 * process lives.
 */
object NightWatch {
    private const val TICK_MS = 30_000L
    private val main = Handler(Looper.getMainLooper())
    private var prefs: Prefs? = null

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, TICK_MS)
        }
    }

    /** Starts the 30 s look once per process (later calls do nothing). Call on the main thread. */
    fun start(context: Context, prefs: Prefs) {
        if (this.prefs != null) return
        this.prefs = prefs
        val app = context.applicationContext
        main.post(tick)
        // The sunset table is read off the main thread once; until it is in, Night uses its fallback.
        MainScope().launch {
            Night.load(app)
            refresh()
        }
    }

    /**
     * Works night out again now: the night setting or the headlights changed, the clock or the time
     * zone changed, or the screen came on. Cheap (sun maths only); call on the main thread.
     */
    fun refresh() {
        val p = prefs ?: return
        Night.update(p.nightMode, UnitData.headlights)
    }
}
