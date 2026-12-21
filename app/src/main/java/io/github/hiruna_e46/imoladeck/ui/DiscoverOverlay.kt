package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MARKS = listOf(
    "Radio tuned", "Station changed", "Reverse on", "Reverse off", "Lights on", "Lights off",
    "Steering key", "Phone call", "Music playing", "Other",
)

/**
 * The log's time and kind columns: "14:05:33" and "SETTING" at 24. The time column grows at Large
 * text (every time is as wide as the next, so the rows still line up). Geometry of this one log, no token.
 */
private val TIME_COL = 110.dp
private val KIND_COL = 110.dp

/**
 * The Discover screen (Settings › System › Diagnostics › Discover). It stays on top of every screen
 * while open, so after doing something in another app the log is right there on return. Its text
 * keeps the 24 floor and nothing scrolls sideways: the keys wrap onto more lines, the marks sit in a
 * column of their own on the driver's side, and the log and the marks scroll down.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverOverlay(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPrefs.current
    BackHandler(onBack = onDismiss)
    var access by remember { mutableStateOf(Discover.hasNotificationAccess(ctx)) }
    // Coming back from Android's settings: check the grant again now and then.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1500)
            access = Discover.hasNotificationAccess(ctx)
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) Discover.saveTo(ctx, uri)
    }
    val list = rememberLazyListState()
    val rev = Discover.rev
    LaunchedEffect(rev) { if (Discover.log.isNotEmpty()) list.scrollToItem(Discover.log.size - 1) }

    val small = text(TypeScale.body, Palette.inkMuted, tabular = true)
    val body = text(TypeScale.body, Palette.inkText, tabular = true)
    val mark = text(TypeScale.body, Palette.inkStrong, FontWeight.SemiBold, tabular = true)
    val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val idle = !Discover.recording && !Discover.saving && !Discover.scanning

    Box(Modifier.fillMaxSize().background(Palette.scrimTools).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Discover",
            Glyphs.EQ,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = Dims.space8, vertical = Dims.space4),
            onTitleClick = onDismiss,
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = Dims.space14, vertical = Dims.space8),
                verticalArrangement = Arrangement.spacedBy(Dims.space6),
            ) {
                BasicText(
                    "1 Scan  ·  2 Start  ·  3 Use the car (radio, reverse, lights, wheel keys), tapping a mark after each  ·  4 Stop and save to USB",
                    style = small,
                )
                // The keys wrap onto another line when they don't fit; Close stays at the end of the first.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Dims.space10)) {
                        when {
                            Discover.scanning -> FlatKey(Glyphs.WAITING, "Scanning…", fit = FlatKeyFit.Diag, enabled = false) {}

                            Discover.recording -> FlatKey(Glyphs.STOP, "Stop", fit = FlatKeyFit.Diag) { Discover.stop() }

                            else -> {
                                FlatKey(Glyphs.NEXT, "Scan", fit = FlatKeyFit.Diag) { Discover.scan(ctx) }
                                FlatKey(Glyphs.NEXT, "Start", fit = FlatKeyFit.Diag) { Discover.start(ctx) }
                            }
                        }
                        // Leaves for Android's own page.
                        FlatKey(
                            Glyphs.OPEN,
                            if (access) "Notification access: on" else "Allow notification access",
                            fit = FlatKeyFit.Diag,
                            trailing = true,
                            enabled = !access,
                        ) {
                            Discover.openNotificationAccess(ctx)
                        }
                        FlatKey(Glyphs.FILES, "Save to USB…", fit = FlatKeyFit.Diag, enabled = idle) {
                            try {
                                save.launch(Discover.fileName())
                            } catch (_: Exception) {
                                Discover.saveToDownloads(ctx)
                            }
                        }
                        FlatKey(Glyphs.CHECK, "Save on unit", fit = FlatKeyFit.Diag, enabled = idle) {
                            Discover.saveToDownloads(ctx)
                        }
                        FlatKey(Glyphs.BIN, "Clear", fit = FlatKeyFit.Diag) { Discover.clear() }
                    }
                    FlatKey(Glyphs.CLOSE, "Close", Modifier.padding(start = Dims.space10), fit = FlatKeyFit.Diag, onClick = onDismiss)
                }
                BasicText(
                    (if (Discover.recording) "● Recording · " else "") + Discover.status + " · ${Discover.log.size} lines",
                    style = statusStyle(Discover.recording),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The log, and beside it on the driver's side the marks, which wrap onto as many lines as they need.
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space18)) {
                    if (p.driverRight) {
                        DiscoverLog(list, small, body, mark, clock, Modifier.weight(1.2f))
                        DiscoverMarks(Modifier.weight(1f))
                    } else {
                        DiscoverMarks(Modifier.weight(1f))
                        DiscoverLog(list, small, body, mark, clock, Modifier.weight(1.2f))
                    }
                }
            }
        }
    }
}

/** The marks to tap after doing something in the car, as many to a line as fit; the column scrolls down. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverMarks(modifier: Modifier) {
    FlowRow(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dims.space8),
    ) {
        MARKS.forEach { m -> FlatKey(Glyphs.PIN, m, fit = FlatKeyFit.Diag, enabled = Discover.recording) { Discover.mark(m) } }
    }
}

/** The log, newest at the bottom: time and kind in their columns, the line itself wrapping beside them. */
@Composable
private fun DiscoverLog(
    list: LazyListState,
    small: TextStyle,
    body: TextStyle,
    mark: TextStyle,
    clock: SimpleDateFormat,
    modifier: Modifier,
) {
    LazyColumn(state = list, modifier = modifier.fillMaxHeight()) {
        itemsIndexed(Discover.log, key = { i, e -> "$i-${e.t}" }) { _, e ->
            Row(Modifier.padding(vertical = 1.dp)) {
                BasicText(clock.format(Date(e.t)), style = small, modifier = Modifier.widthIn(min = TIME_COL), maxLines = 1)
                BasicText(
                    e.kind,
                    style = small.copy(color = kindColor(e.kind)),
                    modifier = Modifier.width(KIND_COL),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    e.text + if (e.count > 1) "  ×${e.count}" else "",
                    style = if (e.kind == "MARK") mark else body,
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Recording is a state, not a fault: the waiting amber, never red.
private fun statusStyle(recording: Boolean) = text(TypeScale.body, if (recording) Palette.statusWait else Palette.inkSec, FontWeight.Medium)

private fun kindColor(k: String) = when (k) {
    "MARK" -> Palette.logMark
    "BCAST", "STICKY" -> Palette.logBroadcast
    "PROP", "SETTING" -> Palette.logProp
    "MEDIA", "NOTIF" -> Palette.logMedia
    "KEY" -> Palette.logKey
    "ERROR" -> Palette.logError
    else -> Palette.inkMuted
}
