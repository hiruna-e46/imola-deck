package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.diag.Discover
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MARKS = listOf(
    "Radio tuned", "Station changed", "Reverse on", "Reverse off", "Lights on", "Lights off",
    "Steering key", "Phone call", "Music playing", "Other",
)

/**
 * The Discover screen (Settings › System › Diagnostics › Discover). It stays on top of every screen
 * while open, so after doing something in another app the log is right there on return.
 */
@Composable
fun DiscoverOverlay(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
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

    val small = ts(14, color = Ink.muted).copy(fontFeatureSettings = "tnum", lineHeight = 17.sp)
    val body = ts(15, color = Ink.text).copy(fontFeatureSettings = "tnum", lineHeight = 18.sp)
    val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Box(Modifier.fillMaxSize().background(Color(0xF2000000)).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Discover",
            Glyphs.EQ,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            onTitleClick = onDismiss,
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    "1 Scan  ·  2 Start  ·  3 Use the car (radio, reverse, lights, wheel keys), tapping a mark after each  ·  4 Stop and save to USB",
                    style = small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        Discover.scanning -> DiagButton("Scanning…", enabled = false) {}

                        Discover.recording -> DiagButton("Stop") { Discover.stop() }

                        else -> {
                            DiagButton("Scan") { Discover.scan(ctx) }
                            DiagButton("Start") { Discover.start(ctx) }
                        }
                    }
                    DiagButton(if (access) "Notification access: on" else "Allow notification access", enabled = !access) {
                        Discover.openNotificationAccess(ctx)
                    }
                    DiagButton("Save to USB…", enabled = !Discover.recording && !Discover.saving && !Discover.scanning) {
                        try {
                            save.launch(Discover.fileName())
                        } catch (_: Exception) {
                            Discover.saveToDownloads(ctx)
                        }
                    }
                    DiagButton("Save on unit", enabled = !Discover.recording && !Discover.saving && !Discover.scanning) {
                        Discover.saveToDownloads(ctx)
                    }
                    DiagButton("Clear") { Discover.clear() }
                    Spacer(Modifier.weight(1f))
                    DiagButton("Close", onClick = onDismiss)
                }
                BasicText(
                    (if (Discover.recording) "● Recording · " else "") + Discover.status + " · ${Discover.log.size} lines",
                    style = ts(15, FontWeight.Medium, if (Discover.recording) Color(0xFFF0726B) else Ink.sec),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MARKS.forEach { m -> DiagButton(m, enabled = Discover.recording) { Discover.mark(m) } }
                }
                // The log, newest at the bottom.
                LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(Discover.log, key = { i, e -> "$i-${e.t}" }) { _, e ->
                        Row(Modifier.padding(vertical = 1.dp)) {
                            BasicText(clock.format(Date(e.t)), style = small, modifier = Modifier.width(70.dp))
                            BasicText(
                                e.kind,
                                style = small.copy(color = kindColor(e.kind)),
                                modifier = Modifier.width(72.dp),
                                maxLines = 1,
                            )
                            BasicText(
                                e.text + if (e.count > 1) "  ×${e.count}" else "",
                                style = if (e.kind == "MARK") body.copy(color = Ink.strong, fontWeight = FontWeight.SemiBold) else body,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun kindColor(k: String) = when (k) {
    "MARK" -> Color(0xFFF0726B)
    "BCAST", "STICKY" -> Color(0xFF8FB8FF)
    "PROP", "SETTING" -> Color(0xFFF2C46B)
    "MEDIA", "NOTIF" -> Color(0xFF8FD6A0)
    "KEY" -> Color(0xFFD6A0E8)
    "ERROR" -> Color(0xFFFF8A80)
    else -> Ink.muted
}
