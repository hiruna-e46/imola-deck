package io.github.hiruna_e46.imoladeck.diag

import kotlin.math.ceil

/** Summary of a set of frames. Times are milliseconds; NaN = not available on this API level. */
class FrameStats(
    val label: String,
    val frames: Int,
    val fpsInMotion: Float,
    val p50: Float,
    val p90: Float,
    val p99: Float,
    val max: Float,
    val jankPct: Float,
    val skippedVsyncs: Int,
    val uiP90: Float,
    val rtP90: Float,
    val swapP90: Float,
    val gpuP90: Float,
    val lateP90: Float,
    val jankByUi: Int,
    val jankByRt: Int,
    val jankByGpu: Int,
    val gpuOverFramePct: Float,
)

object FrameMath {

    /**
     * Two consecutive recorded frames closer than this many vsync periods are treated as one continuous
     * animation, for in-motion fps and skipped-vsync counting. Heuristic.
     */
    private const val MOTION_GAP_PERIODS = 8

    fun stats(label: String, f: FrameRecorder.Frames, pick: (i: Int) -> Boolean): FrameStats? {
        val idx = IntArray(f.n)
        var n = 0
        for (i in 0 until f.n) if (pick(i)) idx[n++] = i
        if (n == 0) return null
        val p = f.periodNs
        val tot = LongArray(n)
        val ui = LongArray(n)
        val rt = LongArray(n)
        val sw = LongArray(n)
        val late = LongArray(n)
        val hasGpu = f.gpu[idx[0]] >= 0
        val gp = LongArray(if (hasGpu) n else 0)
        var janky = 0
        var byUi = 0
        var byRt = 0
        var byGpu = 0
        var gpuOver = 0
        var motionNs = 0L
        var motionIntervals = 0
        var skipped = 0
        for (k in 0 until n) {
            val i = idx[k]
            tot[k] = f.total[i]
            ui[k] = f.ui[i]
            rt[k] = f.issue[i] + f.swap[i]
            sw[k] = f.swap[i]
            late[k] = f.late[i]
            val g = f.gpu[i]
            if (hasGpu) gp[k] = g
            if (g > p) gpuOver++
            // Platform rule (API 31+): TOTAL_DURATION < DEADLINE means no visible jank. Below 31: one vsync period.
            val budget = if (f.deadline[i] > 0) f.deadline[i] else p
            if (f.total[i] > budget) {
                janky++
                when {
                    g >= 0 && g > f.ui[i] && g > rt[k] -> byGpu++
                    f.ui[i] >= rt[k] -> byUi++
                    else -> byRt++
                }
            }
            // Gaps between successive intended vsyncs inside one animation = vsyncs that showed no new frame.
            if (k > 0 && idx[k - 1] == i - 1) {
                val gap = f.start[i] - f.start[i - 1]
                if (gap > 0 && gap < MOTION_GAP_PERIODS * p) {
                    motionNs += gap
                    motionIntervals++
                    val periods = ((gap + p / 2) / p).toInt()
                    if (periods > 1) skipped += periods - 1
                }
            }
        }
        return FrameStats(
            label = label,
            frames = n,
            fpsInMotion = if (motionNs > 0) motionIntervals * 1e9f / motionNs else Float.NaN,
            p50 = tot.pct(0.50), p90 = tot.pct(0.90), p99 = tot.pct(0.99), max = tot.pct(1.0),
            jankPct = 100f * janky / n,
            skippedVsyncs = skipped,
            uiP90 = ui.pct(0.90), rtP90 = rt.pct(0.90), swapP90 = sw.pct(0.90),
            gpuP90 = if (hasGpu) gp.pct(0.90) else Float.NaN,
            lateP90 = late.pct(0.90),
            jankByUi = byUi, jankByRt = byRt, jankByGpu = byGpu,
            gpuOverFramePct = if (hasGpu) 100f * gpuOver / n else Float.NaN,
        )
    }

    /** Live use: one row per screen (bench frames carry other tags and are excluded). */
    fun live(f: FrameRecorder.Frames): List<FrameStats> = Tags.LIVE.mapNotNull { t -> stats(Tags.label(t), f) { f.tags[it] == t } }

    /** Last benchmark run: one row per phase plus a combined row. */
    fun bench(f: FrameRecorder.Frames, fromIndex: Long): List<FrameStats> {
        fun mine(i: Int) = f.firstIndex + i >= fromIndex
        val rows = Tags.BENCH.mapNotNull { t -> stats(Tags.label(t), f) { mine(it) && f.tags[it] == t } }
        val all = stats("All test", f) { mine(it) && f.tags[it] in Tags.BENCH }
        return if (all != null) rows + all else rows
    }

    /** Nearest-rank percentile in ms. */
    private fun LongArray.pct(q: Double): Float {
        if (isEmpty()) return Float.NaN
        val s = copyOf().also { it.sort() }
        val r = (ceil(q * s.size).toInt()).coerceIn(1, s.size) - 1
        return s[r] / 1_000_000f
    }
}
