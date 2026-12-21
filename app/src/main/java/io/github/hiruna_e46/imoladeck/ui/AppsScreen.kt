package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppUsage
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.diag.Bench
import io.github.hiruna_e46.imoladeck.launchApp
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Easings
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

/**
 * What one visit to All apps reads of the launch history: taken when All apps comes on screen and
 * kept until it is left, so the most used five never reorder under the driver's finger. A launch
 * made during the visit is saved at once and shows in the order at the next visit.
 */
@Immutable
private class UsageSnapshot(val launches: String, val now: Long, val chosen: Map<String, String>)

/**
 * Opens an app from a row, cell or card. [rowKey] names the row that was tapped, so only that row
 * says "Opening…" (an app in the most used five is also in the A to Z list).
 */
internal typealias OpenApp = (app: AppEntry, rowKey: String) -> Unit

/**
 * All apps: "your 5 most used" (the apps opened most often from Imola Deck in the last 30 days,
 * filled with the driving apps until there are five), then every app A to Z. No editing: nothing to
 * pin, hide or rename. List shows both groups under their headings (the five are in the A to Z list
 * too); Cards shows the five as the tall cards and the rest A to Z below; Grid shows the five in its
 * first cells, then the rest A to Z.
 */
@Composable
fun ColumnScope.AppsScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val layout = AppsLayout.of(p.appsLayout)
    // The List has its own header: the dial is the Home button. Cards and Grid keep the usual strip.
    if (layout == AppsLayout.LIST) ListHeader() else TopStrip(Screen.APPS, title = "All apps")

    // A visit starts each time All apps comes on screen. The screen stays built after it is left
    // (MainActivity), and it is first built while it is showing, so the first visit needs no count.
    var visit by remember { mutableIntStateOf(0) }
    var here by remember { mutableStateOf(true) }
    LaunchedEffect(st.screen) {
        if (st.screen != Screen.APPS) {
            here = false
        } else if (!here) {
            here = true
            visit++
        }
    }
    val usage = remember(visit) {
        UsageSnapshot(p.appLaunches, System.currentTimeMillis(), mapOf("carplay" to p.carplayPkg, "radio" to p.radioPkg))
    }
    val top = remember(st.apps, usage) { AppUsage.topFive(st.apps, usage.launches, usage.now, usage.chosen) }
    val az = remember(st.apps) { AppUsage.aToZ(st.apps) }
    // A to Z without the five, for Cards and Grid, which show each app once.
    val rest = remember(top, az) {
        val five = top.mapTo(HashSet()) { it.key }
        az.filter { it.key !in five }
    }

    val open: OpenApp = { app, rowKey ->
        if (launchApp(ctx, p, app)) {
            st.startOpening(rowKey, app.label)
        } else {
            // Android refused: most likely the app was removed or updated a moment ago. Say so, and
            // read the list again so the row goes if the app has.
            st.say("${app.label} didn’t open. It may have been removed.")
            st.reloadAsked++
        }
    }
    val area = Modifier.weight(1f).fillMaxWidth().padding(top = Dims.space2)
    // Grid: the five first, then the rest A to Z.
    val all = remember(top, rest) { top + rest }
    when (layout) {
        AppsLayout.LIST -> AppsList(top, az, open, area)
        AppsLayout.CARDS -> AppsCards(top, rest, open, area)
        AppsLayout.GRID -> AppsGrid(all, open, area)
    }
}

/** Lets the frame-timing bench scroll whichever layout is showing. */
@Composable
internal fun BenchScroll(state: ScrollableState) {
    LaunchedEffect(state) {
        Bench.grid.collect { cmd ->
            val used = state.animateScrollBy(cmd.px, tween(cmd.ms, easing = Easings.easingLinear))
            cmd.done.complete(used)
        }
    }
}

/** Four cells to a row. The five most used fill the first five cells (owner to confirm, plan R8). */
private const val GRID_COLUMNS = 4

@Composable
private fun AppsGrid(apps: List<AppEntry>, open: OpenApp, modifier: Modifier) {
    val grid = rememberLazyGridState()
    BenchScroll(grid)
    // One fill and one border for every cell, made again only when night mode changes.
    val night = Night.on
    val look = remember(night) { CellLook(Brush.verticalGradient(listOf(Palette.surfaceCellTop, Palette.surfaceCellBottom))) }
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(GRID_COLUMNS),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
        verticalArrangement = Arrangement.spacedBy(Dims.space12),
    ) {
        // Each app is in the grid once, so its own key is unique.
        items(apps, key = { it.key }) { app -> AppCell(app, look) { open(app, app.key) } }
    }
}

@Immutable
private class CellLook(val fill: Brush)

private val CELL_SHAPE = RoundedCornerShape(Dims.radius4)

/** A flat cell (no elevation shadow: a grid full of them is costly to draw on this GPU). */
@Composable
private fun AppCell(app: AppEntry, look: CellLook, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(Dims.appCellH)
            .background(look.fill, CELL_SHAPE)
            .border(1.dp, Palette.surfaceCellBorder, CELL_SHAPE)
            .tap(app.label, onClick = onClick),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = Dims.space10),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dims.space10, Alignment.CenterVertically),
        ) {
            AppFace(app, Dims.sizeAppface)
            BasicText(
                app.label,
                style = cellLabelStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** An app's name in a Grid cell: primary text, centred. */
private fun cellLabelStyle() = text(TypeScale.title, Palette.inkText).copy(textAlign = TextAlign.Center)
