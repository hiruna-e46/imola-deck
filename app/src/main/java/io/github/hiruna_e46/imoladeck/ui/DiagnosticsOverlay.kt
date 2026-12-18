package io.github.hiruna_e46.imoladeck.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.CrashLog
import io.github.hiruna_e46.imoladeck.diag.Bench
import io.github.hiruna_e46.imoladeck.diag.DeviceFacts
import io.github.hiruna_e46.imoladeck.diag.Diag
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.FrameMath
import io.github.hiruna_e46.imoladeck.diag.FrameStats
import io.github.hiruna_e46.imoladeck.diag.UnitCheck
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One screen, sized to be read from a single screenshot. */
@Composable
fun DiagnosticsOverlay(onDismiss: () -> Unit) {
    val activity = LocalContext.current as? Activity
    var refresh by remember { mutableIntStateOf(0) }
    var live by remember { mutableStateOf<List<FrameStats>>(emptyList()) }
    var bench by remember { mutableStateOf<List<FrameStats>>(emptyList()) }
    var facts by remember { mutableStateOf<List<DeviceFacts.Group>>(emptyList()) }
    var header by remember { mutableStateOf("") }
    val runs = Bench.runs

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

    val small = ts(14, color = Ink.muted).copy(fontFeatureSettings = "tnum", lineHeight = 17.sp)
    val body = ts(15, color = Ink.text).copy(fontFeatureSettings = "tnum", lineHeight = 18.sp)

    Box(Modifier.fillMaxSize().background(Color(0xE6000000)).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Diagnostics",
            Glyphs.EQ,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            onTitleClick = onDismiss,
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
                val stamp = SimpleDateFormat("d MMM HH:mm:ss", Locale.ENGLISH).format(Date())
                BasicText(
                    "Imola Deck ${activity?.let {
                        versionOf(it)
                    } ?: "?"} · $stamp · $header",
                    style = small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    // Left: frame timing.
                    Column(Modifier.weight(1.3f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        DiagHeading("Real use (since launch, by screen)")
                        StatsHeader(small)
                        if (live.isEmpty()) BasicText("No frames yet", style = small)
                        live.forEach { StatsRow(it, body, small) }
                        Spacer(Modifier.height(8.dp))
                        val last = Bench.last
                        DiagHeading(if (last != null) "Test (${last.rounds} rounds, ${last.wallMs / 1000} s)" else "Test: not run yet")
                        if (bench.isNotEmpty()) {
                            StatsHeader(small)
                            bench.forEach { StatsRow(it, body, small) }
                        }
                        last?.notes?.forEach { BasicText("! $it", style = small) }
                        BasicText("ms · p90 split: UI thread / RenderThread (swap) / GPU / late start · jank by U R G", style = small)
                    }
                    // Right: the last crash, if any, then device facts.
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        val crash = remember(refresh) { CrashLog.last() }
                        if (crash != null) {
                            DiagHeading("Last crash")
                            BasicText(crash.lines().take(14).joinToString("\n"), style = small)
                            DiagButton("Clear crash") {
                                CrashLog.clear()
                                refresh++
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        facts.forEach { g ->
                            DiagHeading(g.title)
                            g.rows.forEach { (k, v) ->
                                Row {
                                    BasicText(k, style = small, modifier = Modifier.width(112.dp), maxLines = 1)
                                    BasicText(v, style = body)
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DiagButton(if (Bench.running) "Running…" else "Run test", enabled = !Bench.running) { Diag.runBench() }
                    DiagButton("Refresh") { refresh++ }
                    DiagButton("Reset live") {
                        Diag.recorder?.reset()
                        refresh++
                    }
                    DiagButton("Discover") { Discover.open = true }
                    DiagButton("Unit check") { UnitCheck.open = true }
                    BasicText("Test takes ~30 s. Don't touch the screen.", style = small, modifier = Modifier.weight(1f))
                    DiagButton("Close", onClick = onDismiss)
                }
            }
        }
    }
}

private val COLS: List<Dp> = listOf(100.dp, 52.dp, 44.dp, 48.dp, 48.dp, 52.dp, 52.dp, 52.dp)

@Composable
private fun StatsHeader(style: TextStyle) = Cells(listOf("", "frames", "fps", "p50", "p90", "p99", "max", "jank"), style)

@Composable
private fun StatsRow(s: FrameStats, body: TextStyle, small: TextStyle) {
    Cells(listOf(s.label, s.frames.toString(), n0(s.fpsInMotion), n1(s.p50), n1(s.p90), n1(s.p99), n0(s.max), "${n1(s.jankPct)}%"), body)
    BasicText(
        "   ${n1(s.uiP90)} / ${n1(s.rtP90)} (${n1(s.swapP90)}) / ${n1(s.gpuP90)} / ${n1(s.lateP90)}" +
            " · U${s.jankByUi} R${s.jankByRt} G${s.jankByGpu} · GPU>frame ${n0(s.gpuOverFramePct)}% · skipped ${s.skippedVsyncs}",
        style = small,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Cells(texts: List<String>, style: TextStyle) {
    Row {
        texts.forEachIndexed { i, t -> BasicText(t, style = style, modifier = Modifier.width(COLS[i]), maxLines = 1) }
    }
}

@Composable
private fun DiagHeading(title: String) {
    BasicText(title.uppercase(), style = ts(13, FontWeight.Medium, Ink.muted), modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
}

@Composable
internal fun DiagButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .height(52.dp)
            .widthIn(min = 112.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF34373D), Color(0xFF1A1C20))), shape)
            .border(1.dp, Color(0xFF4A4E56), shape)
            .then(if (enabled) Modifier.tap(label, onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = ts(18, color = if (enabled) Ink.text else Ink.muted))
    }
}

private fun versionOf(a: Activity): String = try {
    a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?"
} catch (_: Exception) {
    "?"
}

private fun n1(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.1f", v)
private fun n0(v: Float) = if (v.isNaN()) "–" else String.format(Locale.US, "%.0f", v)
