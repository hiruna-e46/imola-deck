package io.github.hiruna_e46.imoladeck.ui

import android.os.SystemClock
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.unitFolder
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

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
 * is 24 at Text size › Medium and nothing scrolls sideways: the keys wrap onto more lines, the marks sit in a
 * column of their own on the driver's side, and the log and the marks scroll down.
 *
 * The keys keep their places: Start turns into Stop in the same slot, and a key that can't be used
 * at the moment stays where it is, drawn as an outline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverOverlay(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    var confirmClear by remember { mutableStateOf(false) }
    BackHandler(onBack = onDismiss)
    // Registered after the one above, so Back closes the question first.
    BackHandler(enabled = confirmClear) { confirmClear = false }
    var access by remember { mutableStateOf(Discover.hasNotificationAccess(ctx)) }
    // Coming back from Android's settings: check the grant again now and then.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            access = Discover.hasNotificationAccess(ctx)
        }
    }
    // Each save's outcome also goes to the message band, once.
    val note = Discover.saveNote
    LaunchedEffect(note) {
        if (note != null) {
            st.say(note.text, if (note.ok) Glyphs.CHECK else Glyphs.INFO)
            Discover.saveNote = null
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) Discover.saveTo(ctx, uri) else Discover.notSaved()
    }
    val list = rememberLazyListState()
    // Read through derivedStateOf: the screen redraws when the log becomes empty or not, not at every line.
    val empty by remember { derivedStateOf { Discover.log.isEmpty() } }

    val small = text(TypeScale.body, Palette.inkMuted, tabular = true)
    val body = text(TypeScale.body, Palette.inkText, tabular = true)
    val mark = text(TypeScale.body, Palette.inkStrong, FontWeight.SemiBold, tabular = true)
    val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val recording = Discover.recording
    val busy = Discover.saving || Discover.scanning
    val canSave = !empty && !busy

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
                // The keys wrap onto another line when they don't fit; Close stays at the end of the first.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Dims.space24)) {
                        // The one main action: Start, then Stop in the same place.
                        if (recording) {
                            PrimaryButton("Stop recording", size = ButtonSize.Row, glyph = Glyphs.STOP) { Discover.stop() }
                        } else {
                            PrimaryButton(
                                "Start recording",
                                size = ButtonSize.Row,
                                glyph = Glyphs.NEXT,
                                enabled = !Discover.startPending,
                            ) { Discover.start(ctx) }
                        }
                        // One label whatever the scan's state, so the keys after it never move; the
                        // line under the keys says how the scan is going.
                        SecondaryButton(
                            "Scan apps",
                            size = ButtonSize.Row,
                            glyph = if (Discover.scanning) Glyphs.WAITING else Glyphs.REFRESH,
                            enabled = !recording && !Discover.scanning,
                        ) { Discover.scan(ctx) }
                        if (access) {
                            // Not a key: a state, centred in the row's touch height like the keys' faces.
                            Box(Modifier.heightIn(min = Dims.sizeTouch), contentAlignment = Alignment.Center) {
                                StatusTag(Status.Ok, "Notification access on")
                            }
                        } else {
                            // Leaves for Android's own page.
                            SecondaryButton("Allow notifications", size = ButtonSize.Row, glyph = Glyphs.OPEN, trailing = true) {
                                if (!Discover.openNotificationAccess(ctx)) st.say("This unit didn’t open it")
                            }
                        }
                        SecondaryButton("Save to USB…", size = ButtonSize.Row, glyph = Glyphs.FILES, enabled = canSave) {
                            try {
                                save.launch(Discover.fileName())
                            } catch (_: Exception) {
                                Discover.saveToDownloads(ctx, noPicker = true)
                            }
                        }
                        SecondaryButton("Save on unit", size = ButtonSize.Row, glyph = Glyphs.DISPLAY, enabled = canSave) {
                            Discover.saveToDownloads(ctx)
                        }
                        // Last: it throws the log away, so it asks first.
                        SecondaryButton(
                            "Clear",
                            size = ButtonSize.Row,
                            glyph = Glyphs.BIN,
                            enabled = !empty && !recording && !Discover.saving,
                        ) { confirmClear = true }
                    }
                    FlatKey(Glyphs.CLOSE, "Close", Modifier.padding(start = Dims.space24), fit = FlatKeyFit.Diag, onClick = onDismiss)
                }
                DiscoverStatus()
                // Shorter at Text size › Large, so the log keeps its room.
                BasicText(
                    if (p.largeText) {
                        "Tap a mark after each thing you try. Files go to ${unitFolder(ctx)}."
                    } else {
                        "Start, use the car (radio, reverse, lights, wheel keys) and tap a mark after each, then Stop and save. " +
                            "While recording, a copy is kept on the unit every 5 minutes. Files go to ${unitFolder(ctx)}."
                    },
                    style = small,
                )
                // The log, and beside it on the driver's side the marks, which wrap onto as many lines as they need.
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space18)) {
                    if (p.driverRight) {
                        DiscoverLog(list, small, body, mark, clock, Modifier.weight(1.2f))
                        DiscoverMarks(recording, Modifier.weight(1f))
                    } else {
                        DiscoverMarks(recording, Modifier.weight(1f))
                        DiscoverLog(list, small, body, mark, clock, Modifier.weight(1.2f))
                    }
                }
            }
        }
        if (confirmClear) {
            ConfirmSheet(
                "Clear the log?",
                "${Discover.log.size} lines. Files already saved stay.",
                "Clear",
                onDismiss = { confirmClear = false },
                glyph = Glyphs.BIN,
            ) {
                confirmClear = false
                Discover.clear()
            }
        }
    }
}

/**
 * The line under the keys: while recording, how long it has run, then what happened last. Its own
 * composable, so the line count it shows redraws this line alone as the log grows.
 */
@Composable
private fun DiscoverStatus() {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
    ) {
        if (Discover.recording) RecordingTag()
        // The outcome of a save shows on its own, so the file name has the room.
        val lines = if (Discover.statusIsSave) "" else " · ${Discover.log.size} lines"
        BasicText(
            Discover.status + lines,
            style = statusStyle(),
            // Two lines only for a save's outcome, which names the file.
            maxLines = if (Discover.statusIsSave) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "Recording · 4:05", counting up once a second. Recording is a state, not a fault: the waiting amber, never red. */
@Composable
private fun RecordingTag() {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val s = ((now - Discover.recordingSince) / 1000).coerceAtLeast(0)
    StatusTag(Status.Wait, String.format(Locale.US, "Recording · %d:%02d", s / 60, s % 60))
}

/** The marks to tap after doing something in the car, as many to a line as fit; the column scrolls down. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverMarks(recording: Boolean, modifier: Modifier) {
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
        SectionHeading("Marks", note = if (recording) null else "while recording")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space24)) {
            MARKS.forEach { m ->
                SecondaryButton(m, size = ButtonSize.Row, glyph = Glyphs.PIN, enabled = recording) { Discover.mark(m) }
            }
        }
    }
}

/**
 * The log, newest at the bottom: time and kind in their columns, the line itself wrapping beside them.
 * It follows new lines only while it is scrolled to the end; scrolled up, it stays where it was put.
 */
@Composable
private fun DiscoverLog(
    list: LazyListState,
    small: TextStyle,
    body: TextStyle,
    mark: TextStyle,
    clock: SimpleDateFormat,
    modifier: Modifier,
) {
    LaunchedEffect(list) {
        // The newest line when the list last looked. If the row at the bottom of the screen is that
        // one (or a later one), the list was at the end and moves on to the new last line.
        var newest = -1L
        snapshotFlow { Discover.rev }.collect {
            val last = Discover.log.lastOrNull()
            if (last != null) {
                val shown = list.layoutInfo.visibleItemsInfo.lastOrNull()?.key as? Long
                if (shown == null || shown >= newest) list.scrollToItem(Discover.log.lastIndex)
            }
            newest = last?.seq ?: -1L
        }
    }
    LazyColumn(state = list, modifier = modifier.fillMaxHeight()) {
        items(Discover.log, key = { it.seq }) { e ->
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

private fun statusStyle() = text(TypeScale.body, Palette.inkSec, FontWeight.Medium)

private fun kindColor(k: String) = when (k) {
    "MARK" -> Palette.logMark
    "BCAST", "STICKY" -> Palette.logBroadcast
    "PROP", "SETTING" -> Palette.logProp
    "MEDIA", "NOTIF" -> Palette.logMedia
    "KEY" -> Palette.logKey
    "ERROR" -> Palette.logError
    else -> Palette.inkMuted
}
