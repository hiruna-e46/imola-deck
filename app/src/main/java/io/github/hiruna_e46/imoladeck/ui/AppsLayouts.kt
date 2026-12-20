package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEdits
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Night
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The three ways All apps can show the apps. List is the default. */
enum class AppsLayout(val key: String, val label: String) {
    LIST("list", "List"),
    CARDS("cards", "Cards"),
    GRID("grid", "Grid"),
    ;

    companion object {
        fun of(key: String): AppsLayout = values().firstOrNull { it.key == key } ?: LIST
    }
}

// ---------------------------------------------------------------------------------------------
// The layout thumbnails, shown in Settings › Apps.

/** The three layout pictures in a row: List, Cards, Grid. The current one is ringed and ticked. */
@Composable
fun LayoutThumbs(selected: AppsLayout, w: Dp = 132.dp, h: Dp = 88.dp, onPick: (AppsLayout) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        AppsLayout.values().forEach { l -> LayoutThumb(l, l == selected, w, h) { onPick(l) } }
    }
}

@Composable
private fun LayoutThumb(layout: AppsLayout, on: Boolean, w: Dp, h: Dp, onClick: () -> Unit) {
    val accent = LocalPrefs.current.accent
    // The List's dial is on the driver's side, so its picture is too.
    val dialRight = LocalPrefs.current.driverRight
    val night = Night.on
    Column(
        Modifier.tap(if (on) "${layout.label}, selected" else layout.label, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(w, h)
                .drawWithCache {
                    val sx = size.width / 132f
                    val sy = size.height / 88f
                    val red = accent.mix(Color.Black, if (night) 0.35f else 0.2f)
                    val g = Color.White.copy(alpha = if (night) 0.10f else 0.16f)
                    val gs = Color.White.copy(alpha = if (night) 0.18f else 0.28f)
                    val bg = if (night) {
                        Brush.verticalGradient(listOf(Color(0xFF141518), Color(0xFF0A0B0D)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF1D1F23), Color(0xFF0E0F11)))
                    }
                    val r6 = CornerRadius(6.dp.toPx())
                    val r2 = CornerRadius(2.dp.toPx())
                    val ringColor = if (on) Ink.strong else Color(0xFF6E737B)
                    fun DrawScope.cell(x: Float, y: Float, cw: Float, ch: Float, c: Color) =
                        drawRoundRect(c, Offset(x * sx, y * sy), Size(cw * sx, ch * sy), r2)
                    val knob = Brush.radialGradient(
                        listOf(Color(0xFF6A6F77), Color(0xFF1A1C20)),
                        center = Offset(20f * sx, 39f * sy),
                        radius = 15f * sx,
                    )
                    onDrawBehind {
                        if (on) {
                            val o = 6.dp.toPx()
                            drawRoundRect(ringColor, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(r6.x + o))
                            val i = 3.dp.toPx()
                            drawRoundRect(
                                Color(0xFF08090B),
                                Offset(-i, -i),
                                Size(size.width + i * 2, size.height + i * 2),
                                CornerRadius(r6.x + i),
                            )
                        } else {
                            val i = 1.dp.toPx()
                            drawRoundRect(ringColor, Offset(-i, -i), Size(size.width + i * 2, size.height + i * 2), CornerRadius(r6.x + i))
                        }
                        drawRoundRect(bg, cornerRadius = r6)
                        when (layout) {
                            AppsLayout.CARDS -> {
                                val cw = (112f - 15f) / 4f
                                for (k in 0 until 4) {
                                    val x = 10f + k * (cw + 5f)
                                    cell(x, 10f, cw, 40f, if (k == 0) red else g)
                                    cell(x, 10f, cw, 5f, if (k == 0) red.mix(Color.White, 0.2f) else gs)
                                }
                                val sw = (112f - 20f) / 5f
                                for (k in 0 until 5) cell(10f + k * (sw + 5f), 56f, sw, 20f, g)
                            }

                            AppsLayout.GRID -> {
                                val cw = (108f - 15f) / 4f
                                val ch = (68f - 5f) / 2f
                                for (k in 0 until 8) {
                                    cell(
                                        12f + (k % 4) * (cw + 5f),
                                        10f + (k / 4) * (ch + 5f),
                                        cw,
                                        ch,
                                        if (k ==
                                            0
                                        ) {
                                            red
                                        } else {
                                            g
                                        },
                                    )
                                }
                            }

                            AppsLayout.LIST -> scale(if (dialRight) -1f else 1f, 1f) {
                                drawCircle(Color(0xFFA9AFB8), radius = 17f * sx, center = Offset(24f * sx, 43f * sy))
                                drawCircle(knob, radius = 15f * sx, center = Offset(24f * sx, 43f * sy))
                                listOf(6f, 2f, 0f, 2f, 6f).forEachIndexed { k, o ->
                                    val x = 48f + o
                                    cell(x, 9f + k * 15f, 132f - 9f - x, 11f, if (k == 0) red else g)
                                }
                            }
                        }
                    }
                },
        ) {
            if (on) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-8).dp)
                        .size(28.dp)
                        .background(Ink.strong, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Glyphs.CHECK, 18.dp, Color(0xFF101114), stroke = 3f) }
            }
        }
        BasicText(
            layout.label,
            style = ts(18, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) Ink.strong else Ink.sec),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// List (the default): a list on a gentle arc beside a chrome dial, like iDrive's menus. The dial is
// the Home button, so it sits on the driver's side: at the right edge for right-hand drive, with the
// rows keeping their icon and name on the left and bending round it at their right end. Left-hand
// drive is the mirror: dial on the left, rows bending at their left end.

private val ARC_R = 900.dp

/**
 * How far a row's end stands back from the dial: the ends follow an arc of radius [r], so the row
 * level with the dial reaches closest to it. Read in draw and layer blocks only, so scrolling never
 * recomposes.
 */
private fun LazyListState.arcShift(key: Any, cy: Float, r: Float): Float {
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
    val dy = info.offset + info.size / 2f - cy
    return if (abs(dy) >= r) r else r - sqrt(r * r - dy * dy)
}

/**
 * How long the List's entrance from Home and its exit back to Home take: Material's duration
 * tokens Long2 (500 ms) and Long1 (450 ms). They were 1100 and 1000 ms, at or past Material's
 * longest token (ExtraLong4, 1000 ms), and felt too slow on the unit (20 Dec 2026).
 */
private const val ENTER_MS = 500
private const val EXIT_MS = 450

/**
 * How far the exit has run back (1 = settled, 0 = on Home) when Home becomes the screen and starts
 * its 260 ms fade: 0.6 of EXIT_MS is 270 ms before the dial lands.
 */
private const val HOME_AT = 0.6f

/** The dial and Home's All apps ring, in dp: ring diameters and symbol sizes. */
private const val DIAL = 128f
private const val DIAL_GLYPH = 44f
private const val HOME_RING = 104f
private const val HOME_RING_GLYPH = 40f

/** How far the dial has travelled from Home's ring (0) to its place in the List (1). */
private fun dialTravel(t: Float): Float = part(t, 0f, 0.55f)

/** The dial's scale on its way: Home's ring size at 0, its own at 1. */
private fun dialScale(d: Float): Float = HOME_RING / DIAL + (1f - HOME_RING / DIAL) * d

/** Eases 0..1 slices of the List's entrance: [from] to [from]+[len] of the whole move. */
private fun part(t: Float, from: Float, len: Float): Float = FastOutSlowInEasing.transform(((t - from) / len).coerceIn(0f, 1f))

/** The List's own header: time and date on one side, the title on the other. The dial below is Home. */
@Composable
fun ListHeader(end: @Composable () -> Unit) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    // The title and the Edit key next to it fade in with the List's entrance.
    val title: @Composable () -> Unit = {
        Row(
            Modifier.graphicsLayer { alpha = part(st.listMotion, 0.35f, 0.3f) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (p.driverRight) end()
            BasicText(if (st.editingApps) "Edit All apps" else "All apps", style = ts(30, FontWeight.Medium, Ink.text), maxLines = 1)
            if (!p.driverRight) end()
        }
    }
    val clock: @Composable () -> Unit = { if (p.clockInBar) ClockAndDate(p.clock24) }
    Row(Modifier.fillMaxWidth().height(84.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.driverRight) {
            clock()
            Spacer(Modifier.weight(1f))
            title()
        } else {
            title()
            Spacer(Modifier.weight(1f))
            clock()
        }
    }
}

@Composable
internal fun AppsList(apps: List<AppEntry>, open: (AppEntry) -> Unit, modifier: Modifier, marks: RowMarks) {
    val state = rememberLazyListState()
    BenchScroll(state)
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val accent = p.accent
    val night = Night.on
    val scrolls by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    // How far down the list is, 0..1, for the dial's red mark (read while drawing, so only the scale redraws).
    val scrolledState = remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val visible = info.visibleItemsInfo
            when {
                !state.canScrollBackward -> 0f

                !state.canScrollForward -> 1f

                visible.isEmpty() -> 0f

                else -> {
                    val firstSize = visible.first().size.coerceAtLeast(1)
                    val pos = state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / firstSize.toFloat()
                    val max = (info.totalItemsCount - visible.size).coerceAtLeast(1)
                    (pos / max).coerceIn(0f, 1f)
                }
            }
        }
    }
    var dialCentre by remember { mutableStateOf<Offset?>(null) }

    // Entrance from Home: the dial glides over from Home's All apps ring, its grid turns into Home and
    // the arc turns red; Home goes in one fade; the title and scale fade in; rows slide in solid from
    // the edge away from the dial, one by one. The whole entrance takes ENTER_MS and the exit EXIT_MS;
    // every part is a share of that, so changing the two times keeps the choreography.
    LaunchedEffect(st.screen) {
        if (st.screen == Screen.APPS && st.listMorph && st.listMotion < 1f) {
            animate(st.listMotion, 1f, animationSpec = tween(((1f - st.listMotion) * ENTER_MS).toInt(), easing = LinearEasing)) { v, _ ->
                st.listMotion =
                    v
            }
            st.listMorph = false
        } else if (st.screen == Screen.APPS) {
            st.listMotion = 1f
        }
    }
    // Exit: the same in reverse. Home fades in under the dial for the last stretch.
    LaunchedEffect(st.closingList) {
        if (!st.closingList) return@LaunchedEffect
        st.listMorph = true
        // Home starts its fade while the rows are still leaving, early enough to be fully in (260 ms)
        // before the dial lands; the List page stays opaque until the end of the exit (see
        // ScreenLayer), and Home's own All apps ring stays out of sight until the dial is on it. The
        // switch goes by how far the exit has run, not by the clock.
        val toHome = {
            if (st.screen == Screen.APPS) {
                st.listMorph = false
                st.screen = Screen.HOME
            }
        }
        animate(st.listMotion, 0f, animationSpec = tween((st.listMotion * EXIT_MS).toInt(), easing = LinearEasing)) { v, _ ->
            st.listMotion = v
            if (v <= HOME_AT) toHome()
        }
        toHome()
        // Also when the screen was switched away mid-exit (Home key), where toHome() does nothing.
        st.listMorph = false
        st.closingList = false
        // Leave the List where the exit ended (rows gone, dial on Home's ring). Snapping it back to
        // settled here would flash the rows over Home while the page is still fading out. Opening the
        // List again sets the start, and a hidden dial is never moved on screen (see below).
    }

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val listTop = 4.dp
        val cyDp = maxHeight / 2
        val cy = with(density) { (cyDp - listTop).toPx() }
        val r = with(density) { ARC_R.toPx() }
        val dialRight = p.driverRight
        val dialSide = if (dialRight) Alignment.TopEnd else Alignment.TopStart

        // The scale around the dial: a faint arc with ticks every 10° and a short red mark. It is
        // drawn for a dial on the left and flipped for one on the right, so it always faces the list.
        Canvas(
            Modifier.align(dialSide).width(200.dp).fillMaxHeight().graphicsLayer {
                alpha = part(st.listMotion, 0.35f, 0.3f)
                if (dialRight) scaleX = -1f
            },
        ) {
            val scrolled = scrolledState.value
            val c = Offset(100.dp.toPx(), cyDp.toPx())
            val fade = Brush.verticalGradient(
                0f to Color(0xFFC9CED6).copy(alpha = 0f),
                0.3f to Color(0xFFC9CED6).copy(alpha = if (night) 0.18f else 0.28f),
                0.7f to Color(0xFFC9CED6).copy(alpha = if (night) 0.18f else 0.28f),
                1f to Color(0xFFC9CED6).copy(alpha = 0f),
                startY = c.y - 94.dp.toPx(),
                endY = c.y + 94.dp.toPx(),
            )
            val r82 = 82.dp.toPx()
            val thin = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(fade, -75f, 150f, false, Offset(c.x - r82, c.y - r82), Size(r82 * 2, r82 * 2), style = thin)
            val r0 = 92.dp.toPx()
            val r1 = 98.dp.toPx()
            for (deg in -70..70 step 10) {
                val a = Math.toRadians(deg.toDouble())
                val cx = cos(a).toFloat()
                val sy = sin(a).toFloat()
                drawLine(
                    fade,
                    Offset(c.x + cx * r0, c.y + sy * r0),
                    Offset(c.x + cx * r1, c.y + sy * r1),
                    1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val mark = if (night) accent.mix(Color.Black, 0.25f) else accent
            // The red mark travels round the scale as the list scrolls: top at the start, bottom at the end.
            val from = -70f + scrolled * (140f - 22f)
            if (!night) {
                drawArc(
                    accent.copy(alpha = 0.25f),
                    from,
                    22f,
                    false,
                    Offset(c.x - r82, c.y - r82),
                    Size(r82 * 2, r82 * 2),
                    style = Stroke(6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            drawArc(
                mark,
                from,
                22f,
                false,
                Offset(c.x - r82, c.y - r82),
                Size(r82 * 2, r82 * 2),
                style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // The dial: the Home button. It starts where Home's All apps ring was and glides into place.
        Box(
            Modifier
                .align(dialSide)
                .width(200.dp)
                .offset(y = cyDp - 64.dp)
                // Only while All apps is on screen: a hidden page is parked off screen, and its position
                // then would send the dial to the wrong place.
                .onGloballyPositioned { if (st.screen == Screen.APPS) dialCentre = it.boundsInRoot().center }
                .graphicsLayer {
                    val d = dialTravel(st.listMotion)
                    val from = st.ringOnHome
                    val to = dialCentre
                    // Move only while the List is showing or playing its exit. A hidden dial that moved
                    // would sit, invisible, over Home's All apps ring and take its taps.
                    val moving = st.screen == Screen.APPS || st.closingList
                    if (moving && from != null && to != null && d < 1f) {
                        translationX = (from.x - to.x) * (1f - d)
                        translationY = (from.y - to.y) * (1f - d)
                        val k = dialScale(d)
                        scaleX = k
                        scaleY = k
                    } else if (moving && from != null && d < 1f) {
                        // The first frame after the List is built (first opening, or the first after
                        // the layout was changed back to List): the dial's own place is not known yet,
                        // so it would be drawn settled in the List for one frame before it jumps to
                        // Home's ring. Home's ring is still showing there, so leave the dial out.
                        alpha = 0f
                    } else if (!moving) {
                        // Exit finished but the page is still fading out: without this the dial snaps back
                        // to its List spot and shows as a faint ring over Home's All apps tab for a moment.
                        // Home's own ring is already in place under where it landed.
                        alpha = 0f
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.size(128.dp).tap("Home") { if (st.screen == Screen.APPS) st.goHome(listLayout = true) }) {
                val gridAlpha = { 1f - part(st.listMotion, 0.15f, 0.3f) }
                // On Home's ring the dial must look exactly like the ring it replaces: same bezel and
                // stroke widths, same arc inset and a 40 dp symbol, not a 128 dp dial scaled down.
                val glyphScale: GraphicsLayerScope.() -> Unit = {
                    val d = dialTravel(st.listMotion)
                    val g = (HOME_RING_GLYPH + (DIAL_GLYPH - HOME_RING_GLYPH) * d) / (DIAL_GLYPH * dialScale(d))
                    scaleX = g
                    scaleY = g
                }
                ChromeRingBox(
                    DIAL.dp,
                    lit = true,
                    litLevel = { part(st.listMotion, 0.2f, 0.35f) },
                    inverseScale = { 1f / dialScale(dialTravel(st.listMotion)) },
                ) {
                    Glyph(
                        Glyphs.APPS,
                        DIAL_GLYPH.dp,
                        Ink.bright,
                        stroke = 1.5f,
                        modifier = Modifier.graphicsLayer {
                            glyphScale()
                            alpha = gridAlpha()
                        },
                    )
                    Glyph(
                        Glyphs.HOME,
                        46.dp,
                        Ink.bright,
                        fill = true,
                        modifier = Modifier.graphicsLayer {
                            glyphScale()
                            alpha = 1f - gridAlpha()
                        },
                    )
                }
            }
        }

        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (dialRight) 14.dp else 236.dp, end = if (dialRight) 236.dp else 14.dp, top = listTop)
                // The list fades out at the bottom, as it scrolls under the edge of the screen.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0.86f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            // No app opens from a row that is leaving with the exit.
            itemsIndexed(apps, key = { _, a -> a.key }) { i, app ->
                ListRow(app, state, cy, r, i, dialRight, marks) { if (!st.closingList) open(app) }
            }
        }

        // A thin scroll track along the edge away from the dial.
        if (scrolls) {
            Box(
                Modifier
                    .align(if (dialRight) Alignment.TopStart else Alignment.TopEnd)
                    .padding(top = listTop)
                    .width(3.dp)
                    .fillMaxHeight()
                    .drawBehind {
                        val info = state.layoutInfo
                        val total = info.totalItemsCount.coerceAtLeast(1)
                        val shown = info.visibleItemsInfo.size.coerceAtLeast(1)
                        val first = state.firstVisibleItemIndex +
                            (info.visibleItemsInfo.firstOrNull()?.let { -it.offset.toFloat() / it.size.coerceAtLeast(1) } ?: 0f)
                        val frac = (shown.toFloat() / total).coerceIn(0.15f, 1f)
                        val y = (first / total).coerceIn(0f, 1f - frac) * size.height
                        val cr = CornerRadius(size.width / 2)
                        drawRoundRect(Color.White.copy(alpha = 0.08f), cornerRadius = cr)
                        drawRoundRect(
                            Color.White.copy(alpha = if (night) 0.22f else 0.35f),
                            Offset(0f, y),
                            Size(size.width, size.height * frac),
                            cr,
                        )
                    },
            )
        }
    }
}

private val ROW_RADIUS = 8.dp

/**
 * A row's share of the List's entrance (ENTER_MS, 500 ms): the first row starts about 115 ms in, the
 * rest follow about 27 ms apart, and each takes about 205 ms. The exit is the same in reverse.
 */
private fun rowEntrance(t: Float, index: Int): Float = part(t, 0.227f + index.coerceIn(0, 6) * 0.0545f, 0.409f)

@Composable
private fun ListRow(
    app: AppEntry,
    state: LazyListState,
    cy: Float,
    r: Float,
    index: Int,
    dialRight: Boolean,
    marks: RowMarks,
    onClick: () -> Unit,
) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    val accent = p.accent
    val night = Night.on
    val first = app.role == "carplay"
    val key = app.key
    val editing = st.editingApps
    val hidden = key in marks.hidden
    Row(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .graphicsLayer {
                // Rows come in solid from beyond the edge away from the dial: nothing see-through
                // for the unit's graphics chip to blend while they move.
                // Counted from the first row on screen, so a list left scrolled still comes in row by row.
                val e = rowEntrance(st.listMotion, index - state.firstVisibleItemIndex)
                if (e < 1f) translationX = (1f - e) * size.width * 1.06f * (if (dialRight) -1f else 1f)
            }
            .drawWithCache {
                val end = size.width
                val fill = if (first) {
                    Brush.horizontalGradient(
                        0f to AccentFill.listRowStart(accent, night),
                        AccentFill.LIST_ROW_MID to AccentFill.listRowMid(accent, night),
                        1f to accent.mix(Color.Black, 0.6f).copy(alpha = 0f),
                        endX = end,
                    )
                } else {
                    Brush.horizontalGradient(
                        0f to Color(if (night) 0xFF1E2024 else 0xFF2E3136),
                        0.55f to Color(if (night) 0xFF141518 else 0xFF1E2024),
                        1f to Color(0x001E2024),
                        endX = end,
                    )
                }
                val edgeColor = if (first) {
                    accent.mix(Color.White, if (night) 0.10f else 0.35f)
                } else {
                    Color.White.copy(alpha = if (night) 0.06f else 0.10f)
                }
                val edge = Brush.horizontalGradient(0f to edgeColor, 0.6f to edgeColor, 1f to edgeColor.copy(alpha = 0f), endX = end)
                val cr = CornerRadius((ROW_RADIUS).toPx())
                onDrawBehind {
                    val o = state.arcShift(key, cy, r)
                    // Dial on the right: the row starts at the left edge and stops short of the dial.
                    // Dial on the left: the row starts short of the dial and runs to the right edge.
                    translate(left = if (dialRight) 0f else o) {
                        drawRoundRect(fill, size = Size(end - o, size.height), cornerRadius = cr)
                        drawLine(edge, Offset(cr.x, 0.5f), Offset(end - o, 0.5f), 1f)
                    }
                }
            }
            // While editing, a row opens nothing: only its keys do something.
            .then(if (editing) Modifier else Modifier.tap(app.label, onClick = onClick))
            .padding(end = if (editing) 8.dp else 26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                // The icon and name follow the row's left end, which only moves when the dial is on the left.
                .graphicsLayer {
                    if (!dialRight) translationX = state.arcShift(key, cy, r)
                    // A hidden app stays in the editor, dimmed, so it can be brought back there.
                    if (hidden) alpha = 0.45f
                }
                .padding(start = 18.dp, end = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            AppFace(app, 64.dp)
            val ink = if (first) AccentFill.listRowInk(accent, night) else Ink.text
            BasicText(
                app.label,
                style = ts(28, FontWeight.Medium, ink),
                // A dark label only reads on the solid part of the row, so it stops before the fade.
                modifier = if (ink == InkDark) Modifier.widthIn(max = 300.dp) else Modifier,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The end of the row follows its right end, which only moves when the dial is on the right:
        // the edit keys while editing, "Opening…" while the app comes up, otherwise the arrow.
        Row(
            Modifier.graphicsLayer { if (dialRight) translationX = -state.arcShift(key, cy, r) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                editing -> EditKeys(app, pinned = key in marks.pins, hidden = hidden, pinsFull = marks.pins.size >= AppEdits.MAX_PINS)

                st.showsOpening(key) -> OpeningMark()

                else -> {
                    if (key in marks.pins) Glyph(Glyphs.PIN, 22.dp, Ink.muted.copy(alpha = 0.55f), stroke = 1.9f)
                    Glyph(Glyphs.CHEVRON, 26.dp, Ink.muted.copy(alpha = 0.8f), stroke = 2f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Cards: tall cards for the driving apps; small cards for the rest in a sideways row below.

@Composable
internal fun AppsCards(driving: List<AppEntry>, rest: List<AppEntry>, open: (AppEntry) -> Unit, modifier: Modifier) {
    val row = rememberLazyListState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (driving.isNotEmpty()) {
            // The tall cards take the height the small row leaves.
            val tall = if (rest.isNotEmpty()) Modifier.weight(1f) else Modifier.height(256.dp)
            Row(Modifier.fillMaxWidth().then(tall), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                driving.forEach { app ->
                    val first = app.role == "carplay"
                    TabbedPanel(
                        app.label,
                        app.face?.glyph ?: Glyphs.APPS,
                        primary = first,
                        modifier = Modifier.weight(1f).fillMaxHeight().tap(app.label) { open(app) },
                        kind = TitleKind.CARD,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AppRing(app, 116.dp, 46.dp, lit = first)
                        }
                    }
                }
            }
        }
        if (rest.isNotEmpty()) {
            LazyRow(
                state = row,
                modifier = Modifier.fillMaxWidth().height(158.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(rest, key = { it.key }) { app ->
                    // No drop shadows here: a sideways row of them is costly to draw while it scrolls.
                    TabbedPanel(
                        app.label,
                        app.face?.glyph ?: Glyphs.APPS,
                        primary = false,
                        modifier = Modifier.width(205.dp).fillMaxHeight().tap(app.label) { open(app) },
                        kind = TitleKind.MINI,
                        elevated = false,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AppRing(app, 70.dp, 28.dp, lit = false, shadow = false)
                        }
                    }
                }
            }
        }
    }
}

/** An app in a chrome ring: our symbol if we know the app, otherwise its own icon. */
@Composable
private fun AppRing(app: AppEntry, dia: Dp, glyph: Dp, lit: Boolean, shadow: Boolean = true) {
    val face = app.face
    if (face != null) {
        ChromeRing(face.glyph, dia, glyph, lit, shadow)
    } else {
        ChromeRingBox(dia, lit, shadow) {
            val icon = app.icon
            if (icon != null) {
                Image(icon, contentDescription = null, modifier = Modifier.size(glyph * 1.15f))
            } else {
                Glyph(Glyphs.APPS, glyph, Ink.bright, stroke = 1.5f)
            }
        }
    }
}
