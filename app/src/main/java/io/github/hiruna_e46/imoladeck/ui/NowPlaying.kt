package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.NowPlaying
import io.github.hiruna_e46.imoladeck.Radios
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.launchApp
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.delay

/**
 * Now playing: Imola Deck's own screen for whatever is playing, opened by the Music card.
 *
 * It shows what the app that is playing reports and nothing more: a source that sends no cover gets
 * the note picture, and one that sends no length or position gets no progress line. When the
 * playing app has a screen of its own, the source line above the song is the key that opens it.
 *
 * The cover sits on the far side and the three keys nearest the driver, as on Home.
 */
@Composable
fun ColumnScope.NowPlayingScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val live = UnitData.music
    // The last song stays up through the short gap some apps leave between two songs. Kept by an
    // effect, not written while composing.
    var last by remember { mutableStateOf(live) }
    LaunchedEffect(live) { if (live != null) last = live }
    LaunchedEffect(live == null) {
        if (live == null) {
            delay(3_000)
            if (st.screen == Screen.NOW) st.screen = Screen.HOME
        }
    }
    val m = live ?: last
    val bluetooth = m?.pkg == BLUETOOTH_PKG
    val app = if (m == null || bluetooth) null else st.apps.firstOrNull { it.pkg == m.pkg }
    // The page's name is in the menu bar; the page starts a margin under it, as Home does.
    Spacer(Modifier.height(Dims.sizeMargin))
    if (m == null) return
    val cover: @Composable () -> Unit = { Cover(m) }
    val details: @Composable (Modifier) -> Unit = { mod ->
        Column(
            // As tall as the cover; with Large text, the whole height of the row, so nothing is cut off.
            mod.then(if (p.largeText) Modifier.fillMaxHeight() else Modifier.height(Dims.nowPlayingCover)),
            verticalArrangement = Arrangement.spacedBy(Dims.space14),
        ) {
            // The source line and the song text in one group: the source's touch height already
            // leaves the gap under its face.
            Column {
                // The source line, a touch area tall for every source so the page doesn't move when
                // it changes. For an app with a screen of its own, the line is the key that opens it.
                Box(Modifier.height(Dims.sizeTouch), contentAlignment = Alignment.CenterStart) {
                    if (app != null) {
                        FlatKey(
                            Glyphs.NOTE,
                            app.label,
                            fit = FlatKeyFit.FlushStart,
                            trailingGlyph = Glyphs.OPEN,
                            a11y = "Open ${app.label}",
                        ) { launchApp(ctx, p, app, true) }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dims.space12),
                        ) {
                            Glyph(if (bluetooth) Glyphs.BLUETOOTH else Glyphs.NOTE, Dims.space24, Palette.inkSec)
                            val source = if (bluetooth) Radios.bluetoothDevice?.let { "Bluetooth · $it" } ?: "Bluetooth" else "Music app"
                            BasicText(source, style = text(TypeScale.body, Palette.inkSec), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Dims.space6)) {
                    BasicText(
                        m.title,
                        style = text(TypeScale.display, Palette.inkStrong, FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (m.artist.isNotEmpty()) {
                        BasicText(
                            m.artist,
                            style = text(TypeScale.bodyL, Palette.inkText, FontWeight.Normal),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (m.album.isNotEmpty()) {
                        BasicText(
                            m.album,
                            style = text(TypeScale.body, Palette.inkSec),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Progress(m)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dims.space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val key = Modifier.size(Dims.mediaKeysNpW, Dims.mediaKeysNpH)
                MediaKey(Glyphs.PREV, "Previous track", key, Dims.mediaKeysGlyphNp, Palette.inkStrong) { UnitData.prev() }
                MediaKey(
                    if (m.playing) Glyphs.PAUSE else Glyphs.PLAY,
                    if (m.playing) "Pause" else "Play",
                    key,
                    Dims.mediaKeysGlyphPlay,
                    Palette.inkBright,
                ) { UnitData.playPause() }
                MediaKey(Glyphs.NEXT, "Next track", key, Dims.mediaKeysGlyphNp, Palette.inkStrong) { UnitData.next() }
            }
        }
    }
    // With Large text the details need every bit of height under the menu bar, so the row starts
    // right under the margin instead of 10 below it.
    Row(
        Modifier.weight(1f).fillMaxWidth().then(if (p.largeText) Modifier else Modifier.padding(top = Dims.space10)),
        horizontalArrangement = Arrangement.spacedBy(Dims.nowPlayingRowGap),
    ) {
        if (p.driverRight) {
            cover()
            details(Modifier.weight(1f))
        } else {
            details(Modifier.weight(1f))
            cover()
        }
    }
}

/** The note drawn when a source sends no cover. No token. */
private val COVER_NOTE = 120.dp

@Composable
private fun Cover(m: NowPlaying) {
    FramedPanel(Modifier.size(Dims.nowPlayingCover)) {
        val art = m.art
        if (art != null) {
            val img = remember(art) { art.asImageBitmap() }
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            // No cover from this source (Bluetooth sends none on Android 9): a quiet note instead.
            Box(Modifier.fillMaxSize().background(Palette.coverPlaceholder), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.NOTE, COVER_NOTE, Palette.dotStatusOff, stroke = 1.2f)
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
        Spacer(Modifier.height(Dims.progressEmptyH))
        return
    }
    val done = (at.coerceIn(0L, length).toFloat() / length).coerceIn(0f, 1f)
    // The played part in the driver's accent, as the design system's progress bar.
    val fill = LocalPrefs.current.accent
    val track = Palette.progressTrack
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "${timeText(at)} of ${timeText(length)}" },
        verticalArrangement = Arrangement.spacedBy(Dims.space8),
    ) {
        Box(
            Modifier.fillMaxWidth().height(Dims.progressH).drawBehind {
                val r = CornerRadius(Dims.radius3.toPx())
                drawRoundRect(track, cornerRadius = r)
                if (done > 0f) drawRoundRect(fill, size = Size(maxOf(size.width * done, size.height), size.height), cornerRadius = r)
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = text(TypeScale.body, Palette.inkSec, tabular = true)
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
    val ss = sec.toString().padStart(2, '0')
    return if (h > 0) "$h:${min.toString().padStart(2, '0')}:$ss" else "$min:$ss"
}
