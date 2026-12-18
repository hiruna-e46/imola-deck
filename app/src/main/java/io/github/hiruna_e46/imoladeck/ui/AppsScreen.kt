package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.SELF_SETTINGS
import io.github.hiruna_e46.imoladeck.diag.Bench

/** Apps that make sense while driving come first, one per role, in this order. Nothing is locked. */
private val DRIVING_ROLES = listOf("carplay", "radio", "music", "bluetooth")

@Composable
fun ColumnScope.AppsScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val layout = AppsLayout.of(p.appsLayout)
    // The List has its own header: the dial is the Home button. Cards and Grid keep the usual strip.
    if (layout == AppsLayout.LIST) ListHeader() else TopStrip(Screen.APPS, title = "All apps")
    val (driving, rest) = remember(st.apps) {
        // One app per driving role (the best match), in the order above.
        val firsts = DRIVING_ROLES.mapNotNull { role -> st.apps.filter { it.role == role }.minByOrNull { it.rank } }
        firsts to st.apps.filter { it !in firsts }
    }
    val all = remember(driving, rest) { driving + rest }
    val open: (AppEntry) -> Unit = { app ->
        if (app.pkg == SELF_SETTINGS) st.screen = Screen.SETTINGS else AppRepo.launch(ctx, app.pkg, app.cls)
    }
    val area = Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp)
    when (layout) {
        AppsLayout.LIST -> AppsList(all, open, area)
        AppsLayout.CARDS -> AppsCards(driving, rest, open, area)
        AppsLayout.GRID -> AppsGrid(all, open, area)
    }
}

/** Lets the frame-timing bench scroll whichever layout is showing. */
@Composable
internal fun BenchScroll(state: ScrollableState) {
    LaunchedEffect(state) {
        Bench.grid.collect { cmd ->
            val used = state.animateScrollBy(cmd.px, tween(cmd.ms, easing = LinearEasing))
            cmd.done.complete(used)
        }
    }
}

@Composable
private fun AppsGrid(apps: List<AppEntry>, open: (AppEntry) -> Unit, modifier: Modifier) {
    val grid = rememberLazyGridState()
    BenchScroll(grid)
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(4),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(apps, key = { it.key }) { app -> AppCell(app) { open(app) } }
    }
}

private val CELL_SHAPE = RoundedCornerShape(4.dp)

/** A flat cell (no elevation shadow: a grid full of them is costly to draw on this GPU). */
@Composable
private fun AppCell(app: AppEntry, onClick: () -> Unit) {
    val night = Night.on
    Box(
        Modifier
            .fillMaxWidth()
            .height(142.dp)
            .background(
                if (night) {
                    Brush.verticalGradient(listOf(Color(0xFF121316), Color(0xFF0A0B0D)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF1D1F23), Color(0xFF111215)))
                },
                CELL_SHAPE,
            )
            .border(1.dp, Color(if (night) 0xFF1E2024 else 0xFF2C2F34), CELL_SHAPE)
            .tap(app.label, onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            AppFace(app, 64.dp)
            BasicText(
                app.label,
                style = ts(22, FontWeight.Medium, Ink.text).copy(textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One icon style for every app: a dark steel face with a 1 dp grey rim and a silver symbol. Apps we
 * recognise get our own symbol; the CarPlay app alone is in the accent colour. Other apps show their
 * own icon, a little smaller, on the same face.
 */
@Composable
fun AppFace(app: AppEntry, dim: Dp) {
    val accent = LocalPrefs.current.accent
    val face = app.face
    val red = app.role == "carplay"
    Box(
        Modifier
            .size(dim)
            .drawWithCache {
                val r = CornerRadius(dim.toPx() * 14f / 64f)
                val fill = if (red) {
                    Brush.verticalGradient(
                        0f to AccentFill.faceTop(accent),
                        AccentFill.FACE_FLAT to AccentFill.faceFlat(accent),
                        1f to AccentFill.faceFlat(accent),
                    )
                } else {
                    Brush.radialGradient(
                        0f to Color(0xFF4A4F57),
                        0.38f to Color(0xFF23262B),
                        0.72f to Color(0xFF0D0E11),
                        1f to Color(0xFF050506),
                        center = Offset(size.width * 0.38f, size.height * 0.28f),
                        radius = size.width * 0.8f,
                    )
                }
                val rim = Stroke(1.dp.toPx())
                val half = 0.5.dp.toPx()
                onDrawBehind {
                    drawRoundRect(fill, cornerRadius = r)
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(r.x, half * 2), Offset(size.width - r.x, half * 2), 1.dp.toPx())
                    drawRoundRect(
                        Color(0xFF6E737B),
                        topLeft = Offset(-half, -half),
                        size = Size(size.width + half * 2, size.height + half * 2),
                        cornerRadius = CornerRadius(r.x + half),
                        style = rim,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (face != null) {
            // The CarPlay face is in the accent colour, so its symbol turns dark on Amber and Silver.
            Glyph(face.glyph, dim * (34f / 64f), if (red) AccentFill.faceInk(accent) else FaceInk)
        } else {
            val icon = app.icon
            if (icon != null) {
                Image(icon, contentDescription = null, modifier = Modifier.size(dim * 0.66f))
            } else {
                Glyph(Glyphs.APPS, dim * (34f / 64f), FaceInk)
            }
        }
    }
}
