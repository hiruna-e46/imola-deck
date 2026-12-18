package io.github.hiruna_e46.imoladeck.diag

import android.app.Activity
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.github.hiruna_e46.imoladeck.ui.LauncherState
import io.github.hiruna_e46.imoladeck.ui.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Owns the frame recorder for MainActivity and runs the benchmark in the activity's scope. */
object Diag {
    /** Whether the Diagnostics overlay is open. Kept here so it survives the bench switching screens. */
    var open by mutableStateOf(false)

    @Volatile var recorder: FrameRecorder? = null
        private set
    private var scope: CoroutineScope? = null
    private var launcher: LauncherState? = null

    fun attach(activity: ComponentActivity, state: LauncherState) {
        detach()
        val rec = FrameRecorder(activity.window, refreshRate(activity))
        recorder = rec
        scope = activity.lifecycleScope
        launcher = state
        activity.window.decorView.post { rec.start() }
    }

    fun detach() {
        recorder?.stop()
        recorder = null
        scope = null
        launcher = null
    }

    fun onScreen(s: Screen) {
        if (!Bench.running) recorder?.tag = Tags.of(s)
    }

    fun runBench() {
        val rec = recorder ?: return
        val st = launcher ?: return
        val sc = scope ?: return
        if (Bench.running) return
        sc.launch { Bench.run(st, rec) }
    }

    private fun refreshRate(a: Activity): Float = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) a.display?.refreshRate ?: 60f else legacyRefresh(a)
    } catch (_: Exception) {
        60f
    }

    @Suppress("DEPRECATION")
    private fun legacyRefresh(a: Activity): Float = a.windowManager.defaultDisplay.refreshRate
}
