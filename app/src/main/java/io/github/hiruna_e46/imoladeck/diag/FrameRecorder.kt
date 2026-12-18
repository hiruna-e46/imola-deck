package io.github.hiruna_e46.imoladeck.diag

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import io.github.hiruna_e46.imoladeck.ui.Screen

/** What was on screen (live use) or which benchmark phase was running when a frame was drawn. */
object Tags {
    const val HOME = 0
    const val APPS = 1
    const val SETTINGS = 2
    const val B_SETTLE = 10
    const val B_SETTINGS = 11
    const val B_SCREENS = 12
    const val B_GRID = 13

    val LIVE = listOf(HOME, APPS, SETTINGS)
    val BENCH = listOf(B_SETTINGS, B_SCREENS, B_GRID)

    fun of(s: Screen): Int = when (s) {
        Screen.HOME -> HOME
        Screen.APPS -> APPS
        Screen.SETTINGS, Screen.CAR, Screen.SETUP, Screen.NOW -> SETTINGS
    }

    fun label(t: Int): String = when (t) {
        HOME -> "Home"
        APPS -> "All apps"
        SETTINGS -> "Settings"
        B_SETTINGS -> "Home⇄Settings"
        B_SCREENS -> "Home⇄Apps"
        B_GRID -> "Grid scroll"
        else -> "Other"
    }
}

/**
 * Per-frame timing from the platform FrameMetrics API, kept in a fixed ring buffer.
 * The listener runs on its own HandlerThread (never the UI thread) and allocates nothing per frame,
 * so it does not disturb what it measures. All durations are nanoseconds.
 */
class FrameRecorder(private val window: Window, val refreshHz: Float) : Window.OnFrameMetricsAvailableListener {

    /** One vsync period: the frame budget when DEADLINE is unavailable (below API 31). */
    val periodNs: Long = (1_000_000_000.0 / refreshHz.coerceIn(20f, 240f)).toLong()

    /** Stamped on every frame. Written from the UI thread, read on the metrics thread. */
    @Volatile var tag: Int = Tags.HOME

    private val thread = HandlerThread("imoladeck-frames").apply { start() }
    private val handler = Handler(thread.looper)
    private val lock = Any()
    private var attached = false
    private var stopped = false

    private val start = LongArray(CAP) // INTENDED_VSYNC_TIMESTAMP (System.nanoTime base)
    private val total = LongArray(CAP) // TOTAL_DURATION
    private val ui = LongArray(CAP) // UI thread: unknown delay + input + animation + layout + draw + sync
    private val issue = LongArray(CAP) // RenderThread: COMMAND_ISSUE_DURATION
    private val swap = LongArray(CAP) // RenderThread: SWAP_BUFFERS_DURATION
    private val gpu = LongArray(CAP) // GPU_DURATION, -1 below API 31
    private val deadline = LongArray(CAP) // DEADLINE, -1 below API 31
    private val late = LongArray(CAP) // VSYNC_TIMESTAMP - INTENDED_VSYNC_TIMESTAMP
    private val tags = IntArray(CAP)
    private var written = 0L
    private var dropped = 0L

    val isRecording: Boolean get() = attached

    /** Call on the UI thread after setContent (e.g. from decorView.post), as JankStats does. */
    fun start() {
        if (attached || stopped) return
        try {
            window.addOnFrameMetricsAvailableListener(this, handler)
            attached = true
        } catch (e: RuntimeException) {
            // IllegalStateException if the window is not hardware accelerated: nothing to record.
        }
    }

    /** Final: the thread is gone afterwards. Create a new recorder to record again. */
    fun stop() {
        stopped = true
        if (attached) {
            try {
                window.removeOnFrameMetricsAvailableListener(this)
            } catch (_: RuntimeException) {
            }
            attached = false
        }
        thread.quitSafely()
    }

    override fun onFrameMetricsAvailable(window: Window?, m: FrameMetrics?, dropCountSinceLastInvocation: Int) {
        if (m == null) return
        // First frame of a new window layout: slow by design, exempt from jank stats (FrameMetrics docs).
        if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
        val uiNs = m.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION) +
            m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION) +
            m.getMetric(FrameMetrics.ANIMATION_DURATION) +
            m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) +
            m.getMetric(FrameMetrics.DRAW_DURATION) +
            m.getMetric(FrameMetrics.SYNC_DURATION)
        val api31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val g = if (api31) m.getMetric(FrameMetrics.GPU_DURATION) else -1L
        val d = if (api31) m.getMetric(FrameMetrics.DEADLINE) else -1L
        val intended = m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        val lateNs = (m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) - intended).coerceAtLeast(0L)
        val t = tag
        synchronized(lock) {
            val i = (written % CAP).toInt()
            start[i] = intended
            total[i] = m.getMetric(FrameMetrics.TOTAL_DURATION)
            ui[i] = uiNs
            issue[i] = m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION)
            swap[i] = m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)
            gpu[i] = g
            deadline[i] = d
            late[i] = lateNs
            tags[i] = t
            written++
            dropped += dropCountSinceLastInvocation
        }
    }

    /** Absolute index of the next frame to be written; the benchmark uses it to find its own frames. */
    fun writtenCount(): Long = synchronized(lock) { written }

    fun reset() = synchronized(lock) {
        written = 0L
        dropped = 0L
    }

    /** An immutable copy of the buffered frames, oldest first. Call off the main thread if you like. */
    fun snapshot(): Frames = synchronized(lock) {
        val n = minOf(written, CAP.toLong()).toInt()
        val first = written - n
        fun at(k: Int) = ((first + k) % CAP).toInt()
        Frames(
            firstIndex = first, n = n,
            start = LongArray(n) { start[at(it)] },
            total = LongArray(n) { total[at(it)] },
            ui = LongArray(n) { ui[at(it)] },
            issue = LongArray(n) { issue[at(it)] },
            swap = LongArray(n) { swap[at(it)] },
            gpu = LongArray(n) { gpu[at(it)] },
            deadline = LongArray(n) { deadline[at(it)] },
            late = LongArray(n) { late[at(it)] },
            tags = IntArray(n) { tags[at(it)] },
            dropped = dropped, periodNs = periodNs, refreshHz = refreshHz,
        )
    }

    class Frames(
        val firstIndex: Long,
        val n: Int,
        val start: LongArray,
        val total: LongArray,
        val ui: LongArray,
        val issue: LongArray,
        val swap: LongArray,
        val gpu: LongArray,
        val deadline: LongArray,
        val late: LongArray,
        val tags: IntArray,
        val dropped: Long,
        val periodNs: Long,
        val refreshHz: Float,
    )

    companion object {
        /** ~2.3 min of continuous 60 fps animation; idle time records nothing, so this covers much more real use. */
        const val CAP = 8192
    }
}
