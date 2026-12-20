package io.github.hiruna_e46.imoladeck.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * Width of each column of the frame tables: screen, frames, fps, p50, p90, p99, max, jank. Wide
 * enough for "100.0%" and five-digit frame counts at 24 (text floor 20 Dec); the table scrolls
 * sideways when the column it sits in is narrower. Drawing geometry of this one table, no token.
 */
private val COLS: List<Dp> = listOf(160.dp, 104.dp, 72.dp, 88.dp, 88.dp, 88.dp, 88.dp, 112.dp)

/**
 * Developer tools (Settings › System › Diagnostics): frame timing, the last crash and device facts,
 * sized to be read from a screenshot. The text keeps the 24 floor like every other screen: the
 * tables scroll sideways and the columns scroll down rather than cut a number.
 */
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
                    // Left: frame timing. The table is wider than the column: it scrolls sideways.
                    Column(Modifier.weight(1.3f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        SectionHeading("Real use (since launch, by screen)")
                        Column(Modifier.horizontalScroll(rememberScrollState())) {
                            StatsHeader(small)
                            if (live.isEmpty()) BasicText("No frames yet", style = small)
                            live.forEach { StatsRow(it, body, small) }
                        }
                        Spacer(Modifier.height(Dims.space8))
                        val last = Bench.last
                        SectionHeading(if (last != null) "Test (${last.rounds} rounds, ${last.wallMs / 1000} s)" else "Test: not run yet")
                        if (bench.isNotEmpty()) {
                            Column(Modifier.horizontalScroll(rememberScrollState())) {
                                StatsHeader(small)
                                bench.forEach { StatsRow(it, body, small) }
                            }
                        }
                        last?.notes?.forEach { BasicText("! $it", style = small) }
                        BasicText("ms · p90 split: UI thread / RenderThread (swap) / GPU / late start · jank by U R G", style = small)
                    }
                    // Right: the last crash, if any, then device facts.
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        val crash = remember(refresh) { CrashLog.last() }
                        if (crash != null) {
                            SectionHeading("Last crash")
                            BasicText(crash.lines().take(14).joinToString("\n"), style = small)
                            FlatKey(Glyphs.CLOSE, "Clear crash", fit = FlatKeyFit.Diag) {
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
                // The keys scroll sideways when they don't fit (Text size › Large); Close stays in reach.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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

@Composable
private fun StatsHeader(style: TextStyle) = Cells(listOf("", "frames", "fps", "p50", "p90", "p99", "max", "jank"), style)

@Composable
private fun StatsRow(s: FrameStats, body: TextStyle, small: TextStyle) {
    Cells(listOf(s.label, s.frames.toString(), n0(s.fpsInMotion), n1(s.p50), n1(s.p90), n1(s.p99), n0(s.max), "${n1(s.jankPct)}%"), body)
    // Inside the sideways scroll, so the whole line shows: no "…".
    BasicText(
        "   ${n1(s.uiP90)} / ${n1(s.rtP90)} (${n1(s.swapP90)}) / ${n1(s.gpuP90)} / ${n1(s.lateP90)}" +
            " · U${s.jankByUi} R${s.jankByRt} G${s.jankByGpu} · GPU>frame ${n0(s.gpuOverFramePct)}% · skipped ${s.skippedVsyncs}",
        style = small,
        maxLines = 1,
    )
}

/** One table row: the first cell (the screen) reads from the start, the figures line up at the end. */
@Composable
private fun Cells(texts: List<String>, style: TextStyle) {
    Row {
        texts.forEachIndexed { i, t ->
            BasicText(
                t,
                style = if (i == 0) style else style.copy(textAlign = TextAlign.End),
                modifier = Modifier.width(COLS[i]),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun n1(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.1f", v)
private fun n0(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.0f", v)
