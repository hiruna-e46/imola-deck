package io.github.hiruna_e46.imoladeck.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.CrashLog
import io.github.hiruna_e46.imoladeck.diag.Bench
import io.github.hiruna_e46.imoladeck.diag.DeviceFacts
import io.github.hiruna_e46.imoladeck.diag.Diag
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.FrameMath
import io.github.hiruna_e46.imoladeck.diag.FrameStats
import io.github.hiruna_e46.imoladeck.diag.UnitCheck
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The names of a screen's frame figures, in the order [StatsBlock] draws them. */
private val FIGURES = listOf("frames", "fps", "p50", "p90", "p99", "max", "jank")

/**
 * The least width of each frame figure, name above value: wide enough for "100.0%" and five-digit
 * frame counts at 24, so the figures of one screen line up under those of the next. A figure grows
 * past it at Large text rather than cut its number. Drawing geometry of this one table, no token.
 */
private val FIGURE_W: List<Dp> = listOf(104.dp, 72.dp, 88.dp, 88.dp, 88.dp, 88.dp, 112.dp)

/**
 * Developer tools (Settings › System › Diagnostics): frame timing, the last crash and device facts,
 * sized to be read from a screenshot. The text keeps the 24 floor like every other screen and nothing
 * scrolls sideways: each screen's figures wrap onto more lines when the column is narrow, the keys
 * wrap onto a second line, and the columns scroll down.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsOverlay(onDismiss: () -> Unit) {
    val activity = LocalContext.current as? Activity
    var refresh by remember { mutableIntStateOf(0) }
    var live by remember { mutableStateOf<List<FrameStats>>(emptyList()) }
    var bench by remember { mutableStateOf<List<FrameStats>>(emptyList()) }
    var facts by remember { mutableStateOf<List<DeviceFacts.Group>>(emptyList()) }
    var header by remember { mutableStateOf("") }
    val runs = Bench.runs
    // A PackageManager call: once, as the screen opens.
    val version = remember(activity) { activity?.let { versionName(it) } ?: "?" }

    LaunchedEffect(refresh, runs) {
        val rec = Diag.recorder
        if (rec != null) {
            val f = withContext(Dispatchers.Default) { rec.snapshot() }
            live = withContext(Dispatchers.Default) { FrameMath.live(f) }
            val last = Bench.last
            bench = if (last != null) withContext(Dispatchers.Default) { FrameMath.bench(f, last.fromIndex) } else emptyList()
            header = "${f.refreshHz.toInt()} Hz · budget ${"%.1f".format(Locale.US, f.periodNs / 1e6)} ms · " +
                "${f.n} frames buffered · dropped reports ${f.dropped}" + if (!rec.isRecording) " · NOT RECORDING" else ""
        } else {
            header = "Recorder not attached"
        }
        if (activity != null) facts = DeviceFacts.collect(activity)
    }

    val small = diagSmallStyle()
    val body = diagBodyStyle()

    Box(Modifier.fillMaxSize().background(Palette.scrimDiagnostics).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Diagnostics",
            Glyphs.EQ,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = Dims.space8, vertical = Dims.space4),
            onTitleClick = onDismiss,
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = Dims.space14, vertical = Dims.space8)) {
                val stamp = SimpleDateFormat("d MMM HH:mm:ss", Locale.ENGLISH).format(Date())
                // Wraps rather than cuts: every figure in it is wanted in the screenshot.
                BasicText("Imola Deck $version · $stamp · $header", style = small)
                Spacer(Modifier.height(Dims.space6))
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space18)) {
                    // Left: frame timing, a block for each screen whose figures wrap to the column.
                    Column(Modifier.weight(1.3f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        SectionHeading("Real use (since launch, by screen)")
                        if (live.isEmpty()) BasicText("No frames yet", style = small)
                        live.forEach { StatsBlock(it, body, small) }
                        Spacer(Modifier.height(Dims.space8))
                        val last = Bench.last
                        SectionHeading(if (last != null) "Test (${last.rounds} rounds, ${last.wallMs / 1000} s)" else "Test: not run yet")
                        bench.forEach { StatsBlock(it, body, small) }
                        last?.notes?.forEach { BasicText("! $it", style = small) }
                        BasicText("ms · p90 split: UI thread / RenderThread (swap) / GPU / late start · jank by U R G", style = small)
                    }
                    // Right: the last crash, if any, then device facts.
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        val crash = remember(refresh) { CrashLog.last() }
                        if (crash != null) {
                            SectionHeading("Last crash")
                            BasicText(crash.lines().take(14).joinToString("\n"), style = small)
                            FlatKey(Glyphs.BIN, "Clear crash", fit = FlatKeyFit.Diag) {
                                CrashLog.clear()
                                refresh++
                            }
                            Spacer(Modifier.height(Dims.space6))
                        }
                        facts.forEach { g ->
                            SectionHeading(g.title)
                            g.rows.forEach { (k, v) ->
                                // The name wraps in its column rather than being cut.
                                Row(horizontalArrangement = Arrangement.spacedBy(Dims.space8)) {
                                    BasicText(k, style = small, modifier = Modifier.width(Dims.infoRowsFactLabelW))
                                    BasicText(v, style = body, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                BasicText("Test takes ~30 s. Don't touch the screen.", style = small, modifier = Modifier.padding(top = Dims.space6))
                // The keys wrap onto another line when they don't fit; Close stays at the end of the first.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
                        FlatKey(
                            if (Bench.running) Glyphs.WAITING else Glyphs.NEXT,
                            if (Bench.running) "Running…" else "Run test",
                            fit = FlatKeyFit.Diag,
                            enabled = !Bench.running,
                        ) { Diag.runBench() }
                        FlatKey(Glyphs.REFRESH, "Refresh", fit = FlatKeyFit.Diag) { refresh++ }
                        FlatKey(Glyphs.UNDO, "Reset live", fit = FlatKeyFit.Diag) {
                            Diag.recorder?.reset()
                            refresh++
                        }
                        FlatKey(Glyphs.CHEVRON, "Discover", fit = FlatKeyFit.Diag, trailing = true) { Discover.open = true }
                        FlatKey(Glyphs.CHEVRON, "Unit check", fit = FlatKeyFit.Diag, trailing = true) { UnitCheck.open = true }
                    }
                    FlatKey(Glyphs.CLOSE, "Close", Modifier.padding(start = Dims.space12), fit = FlatKeyFit.Diag, onClick = onDismiss)
                }
            }
        }
    }
}

/** The tables' labels and notes: body 24 in ink-muted, figures of one width. */
private fun diagSmallStyle() = text(TypeScale.body, Palette.inkMuted, tabular = true)

/** The tables' figures and values: body 24 in ink-text, figures of one width. */
private fun diagBodyStyle() = text(TypeScale.body, Palette.inkText, tabular = true)

/**
 * One screen's frame timing: its name, then its figures (name above value, lined up at the end)
 * wrapping onto as many lines as the column needs, then the p90 split, which wraps too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsBlock(s: FrameStats, body: TextStyle, small: TextStyle) {
    val values = listOf(s.frames.toString(), n0(s.fpsInMotion), n1(s.p50), n1(s.p90), n1(s.p99), n0(s.max), "${n1(s.jankPct)}%")
    Column(Modifier.fillMaxWidth().padding(top = Dims.space6)) {
        BasicText(s.label, style = body)
        FlowRow(Modifier.fillMaxWidth()) {
            values.forEachIndexed { i, v ->
                Column(Modifier.widthIn(min = FIGURE_W[i]), horizontalAlignment = Alignment.End) {
                    BasicText(FIGURES[i], style = small)
                    BasicText(v, style = body)
                }
            }
        }
        BasicText(
            "${n1(s.uiP90)} / ${n1(s.rtP90)} (${n1(s.swapP90)}) / ${n1(s.gpuP90)} / ${n1(s.lateP90)}" +
                " · U${s.jankByUi} R${s.jankByRt} G${s.jankByGpu} · GPU>frame ${n0(s.gpuOverFramePct)}% · skipped ${s.skippedVsyncs}",
            style = small,
        )
    }
}

private fun n1(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.1f", v)
private fun n0(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.0f", v)
