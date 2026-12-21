package io.github.hiruna_e46.imoladeck.diag

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hiruna_e46.imoladeck.ui.LauncherState
import io.github.hiruna_e46.imoladeck.ui.Screen
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A scripted, repeatable workload: switch Home <-> Settings and Home <-> All apps, then scroll
 * All apps in whichever layout is chosen. Frames are tagged per phase so each gets its own row of numbers.
 * AppsScreen.kt collects [grid] while it is on screen.
 */
object Bench {
    class ScrollCmd(val px: Float, val ms: Int) {
        /** Pixels actually scrolled. */
        val done = CompletableDeferred<Float>()
    }

    val grid = MutableSharedFlow<ScrollCmd>(extraBufferCapacity = 1)

    var running by mutableStateOf(false)
        private set
    var phase by mutableStateOf("")
        private set

    /** Bumped when a run finishes, so the overlay refreshes its numbers. */
    var runs by mutableIntStateOf(0)
        private set
    var last: Result? = null
        private set

    class Result(val fromIndex: Long, val wallMs: Long, val rounds: Int, val notes: List<String>)

    /** The run in progress, so [stop] can end it. */
    private var job: Job? = null

    /** Ends the run in progress, if any; its figures so far are kept, with a note that it was stopped. */
    fun stop() {
        job?.cancel()
    }

    /** Forgets the last run (after the live figures it was counted in are reset). Not during a run. */
    fun forget() {
        if (running) return
        last = null
        runs++
    }

    suspend fun run(st: LauncherState, rec: FrameRecorder, rounds: Int = 8) {
        if (running) return
        running = true
        job = currentCoroutineContext()[Job]
        val from = rec.writtenCount()
        val t0 = SystemClock.elapsedRealtime()
        val notes = mutableListOf<String>()
        try {
            // Settle: leave Settings and let the fade finish.
            rec.tag = Tags.B_SETTLE
            phase = "Starting"
            st.screen = Screen.HOME
            delay(1200)

            rec.tag = Tags.B_SETTINGS
            phase = "Home⇄Settings"
            repeat(rounds / 2) {
                st.screen = Screen.SETTINGS
                delay(700)
                st.screen = Screen.HOME
                delay(700)
            }

            rec.tag = Tags.B_SCREENS
            phase = "Home⇄Apps"
            repeat(4) {
                st.screen = Screen.APPS
                delay(800)
                st.screen = Screen.HOME
                delay(800)
            }

            rec.tag = Tags.B_SETTLE
            phase = "Opening All apps"
            st.screen = Screen.APPS
            delay(1000)

            rec.tag = Tags.B_GRID
            phase = "Grid scroll"
            var moved = 0f
            repeat(3) {
                moved += abs(scroll(1500f, 900))
                delay(150)
                moved += abs(scroll(-1500f, 900))
                delay(150)
            }
            if (moved < 1f) notes += "Grid did not scroll (too few apps?)"
        } catch (e: CancellationException) {
            notes += "Stopped before the end"
            throw e
        } finally {
            job = null
            rec.tag = Tags.SETTINGS
            st.screen = Screen.SETTINGS
            last = Result(from, SystemClock.elapsedRealtime() - t0, rounds, notes)
            phase = ""
            running = false
            runs++
        }
    }

    private suspend fun scroll(px: Float, ms: Int): Float {
        val c = ScrollCmd(px, ms)
        grid.emit(c)
        return withTimeoutOrNull(ms + 3000L) { c.done.await() } ?: 0f
    }
}
