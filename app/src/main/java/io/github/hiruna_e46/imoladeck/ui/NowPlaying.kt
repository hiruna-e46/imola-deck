package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.NowPlaying
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.launchApp
import kotlinx.coroutines.delay

/**
 * Now playing: Imola Deck's own screen for whatever is playing, opened by the Music card.
 *
 * It shows what the app that is playing reports and nothing more: a source that sends no cover gets
 * the note picture, and one that sends no length or position gets no progress line. Bluetooth music
 * has no screen of its own to open; any other app gets an "Open app" key in the strip.
 *
 * The cover sits on the far side and the three keys nearest the driver, as on Home.
 */
@Composable
fun ColumnScope.NowPlayingScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val live = UnitData.music
    // The last song stays up through the short gap some apps leave between two songs.
    var last by remember { mutableStateOf(live) }
    if (live != null) last = live
    LaunchedEffect(live == null) {
        if (live == null) {
            delay(3_000)
            if (st.screen == Screen.NOW) st.screen = Screen.HOME
        }
    }
    val m = last
    val bluetooth = m?.pkg == BLUETOOTH_PKG
    val app = if (m == null || bluetooth) null else st.apps.firstOrNull { it.pkg == m.pkg }
    TopStrip(
        Screen.NOW,
        title = "Now playing",
        titleSize = 28,
        quickKey = false,
        end = {
            if (app != null) {
                Row(
                    Modifier.height(84.dp).tap("Open ${app.label}") { launchApp(ctx, p, app, true) }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BasicText("Open app", style = ts(24, FontWeight.Medium, Ink.strong), maxLines = 1)
                    Glyph(Glyphs.OPEN, 22.dp, Ink.sec, stroke = 2.2f)
                }
            }
        },
    )
    if (m == null) return
    val cover: @Composable () -> Unit = { Cover(m) }
    val details: @Composable (Modifier) -> Unit = { mod ->
        Column(mod.height(if (p.largeText) 440.dp else COVER), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Glyph(if (bluetooth) Glyphs.BLUETOOTH else Glyphs.NOTE, 24.dp, Ink.sec)
                val source = when {
                    bluetooth -> Radios.bluetoothDevice?.let { "Bluetooth · $it" } ?: "Bluetooth"
                    else -> app?.label ?: "Music app"
                }
                BasicText(source, style = ts(22, color = Ink.sec), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    m.title,
                    style = ts(40, FontWeight.SemiBold, Ink.strong).copy(lineHeight = (TextScale.scaled(40) * 1.15f).sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (m.artist.isNotEmpty()) BasicText(m.artist, style = ts(30), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (m.album.isNotEmpty()) {
                    BasicText(
                        m.album,
                        style = ts(24, color = Ink.sec),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Progress(m)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PlayKey(Glyphs.PREV, "Previous track", 48.dp, Ink.strong) { UnitData.prev() }
                PlayKey(if (m.playing) Glyphs.PAUSE else Glyphs.PLAY, if (m.playing) "Pause" else "Play", 72.dp, Ink.bright) {
                    UnitData.playPause()
                }
                PlayKey(Glyphs.NEXT, "Next track", 48.dp, Ink.strong) { UnitData.next() }
            }
        }
    }
    Row(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
        if (p.driverRight) {
            cover()
            details(Modifier.weight(1f))
        } else {
            details(Modifier.weight(1f))
            cover()
        }
    }
}

private val COVER = 412.dp

@Composable
private fun Cover(m: NowPlaying) {
    FramedPanel(Modifier.size(COVER)) {
        val art = m.art
        if (art != null) {
            val img = remember(art) { art.asImageBitmap() }
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            // No cover from this source (Bluetooth sends none on Android 9): a quiet note instead.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.NOTE, 120.dp, Color.White.copy(alpha = 0.28f), stroke = 1.2f)
            }
        }
    }
}

/** The progress line and its two times. Shown only when the source says both where the song is and how long it is. */
@Composable
private fun Progress(m: NowPlaying) {
    // Worked out again each second from what the app last reported; nothing is asked of the app.
    val position by produceState(UnitData.positionMs(), m.title, m.playing, m.durationMs) {
        while (true) {
            value = UnitData.positionMs()
            delay(1_000)
        }
    }
    val at = position
    val length = m.durationMs
    if (at == null || length <= 0L) {
        // Keeps the keys where they are whether or not there is a line above them.
        Spacer(Modifier.height(38.dp))
        return
    }
    val done = (at.coerceIn(0L, length).toFloat() / length).coerceIn(0f, 1f)
    val fill = Ink.strong
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "${timeText(at)} of ${timeText(length)}" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(6.dp).drawBehind {
                val r = CornerRadius(size.height / 2f)
                drawRoundRect(Color.White.copy(alpha = 0.14f), cornerRadius = r)
                if (done > 0f) drawRoundRect(fill, size = Size(maxOf(size.width * done, size.height), size.height), cornerRadius = r)
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = ts(20, color = Ink.sec).copy(fontFeatureSettings = "tnum")
            BasicText(timeText(at.coerceAtMost(length)), style = style, maxLines = 1)
            BasicText(timeText(length), style = style, maxLines = 1)
        }
    }
}

/** 1:42, or 1:02:03 from an hour up. */
internal fun timeText(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    val h = s / 3600
    val min = s % 3600 / 60
    val sec = s % 60
    return if (h >
        0
    ) {
        "$h:${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    } else {
        "$min:${sec.toString().padStart(2, '0')}"
    }
}

@Composable
private fun PlayKey(icon: String, label: String, glyph: Dp, color: Color, onClick: () -> Unit) {
    Box(Modifier.size(112.dp, 96.dp).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, glyph, color, fill = true)
    }
}
