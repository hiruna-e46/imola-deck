package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.ui.theme.AccentFill
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Alphas
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Easings
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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

/** The pictures are drawn on a 132 x 88 grid of their own, scaled to the size they are shown at. */
private const val THUMB_W = 132f
private const val THUMB_H = 88f

/**
 * The three layout pictures in a row: List, Cards, Grid. The current one is ringed and ticked.
 * Settings passes [Dims.sizeLayoutThumbW] x [Dims.sizeLayoutThumbH].
 */
@Composable
fun LayoutThumbs(selected: AppsLayout, w: Dp, h: Dp, onPick: (AppsLayout) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dims.space22)) {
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
        verticalArrangement = Arrangement.spacedBy(Dims.space10),
    ) {
        Box(
            Modifier
                .size(w, h)
                .drawWithCache {
                    val sx = size.width / THUMB_W
                    val sy = size.height / THUMB_H
                    val red = AccentPalette.layoutThumbsAccent(accent, night)
                    val redTop = AccentPalette.layoutThumbsAccentLit(accent, night)
                    val g = Palette.thumbCell
                    val gs = Palette.thumbCellTop
                    val bg = Brush.verticalGradient(listOf(Palette.surfaceThumbTop, Palette.surfaceThumbBottom))
                    val r6 = CornerRadius(Dims.radius6.toPx())
                    val r2 = CornerRadius(Dims.radius2.toPx())
                    val ringColor = if (on) Palette.inkStrong else Palette.appfaceRim
                    fun DrawScope.cell(x: Float, y: Float, cw: Float, ch: Float, c: Color) =
                        drawRoundRect(c, Offset(x * sx, y * sy), Size(cw * sx, ch * sy), r2)
                    val knob = Brush.radialGradient(
                        listOf(Palette.surfaceThumbKnob, Palette.buttonRaisedBottom),
                        center = Offset(20f * sx, 39f * sy),
                        radius = 15f * sx,
                    )
                    onDrawBehind {
                        if (on) {
                            val o = Dims.space6.toPx()
                            drawRoundRect(ringColor, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(r6.x + o))
                            val i = Dims.space3.toPx()
                            drawRoundRect(
                                Palette.swatchGap,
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
                                    cell(x, 10f, cw, 5f, if (k == 0) redTop else gs)
                                }
                                val sw = (112f - 20f) / 5f
                                for (k in 0 until 5) cell(10f + k * (sw + 5f), 56f, sw, 20f, g)
                            }

                            AppsLayout.GRID -> {
                                val cw = (108f - 15f) / 4f
                                val ch = (68f - 5f) / 2f
                                for (k in 0 until 8) {
                                    val c = if (k == 0) red else g
                                    cell(12f + (k % 4) * (cw + 5f), 10f + (k / 4) * (ch + 5f), cw, ch, c)
                                }
                            }

                            AppsLayout.LIST -> scale(if (dialRight) -1f else 1f, 1f) {
                                drawCircle(Palette.surfaceThumbKnobRim, radius = 17f * sx, center = Offset(24f * sx, 43f * sy))
                                drawCircle(knob, radius = 15f * sx, center = Offset(24f * sx, 43f * sy))
                                listOf(6f, 2f, 0f, 2f, 6f).forEachIndexed { k, o ->
                                    val x = 48f + o
                                    cell(x, 9f + k * 15f, THUMB_W - 9f - x, 11f, if (k == 0) red else g)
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
                        .offset(x = Dims.space8, y = -Dims.space8)
                        .size(Dims.sizeLayoutThumbBadge)
                        .background(Palette.inkStrong, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Glyphs.CHECK, Dims.space18, Palette.inkOnLightBadge, stroke = 3f) }
            }
        }
        BasicText(
            layout.label,
            style = text(TypeScale.body, if (on) Palette.inkStrong else Palette.inkSec, if (on) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// List (the default): a list on a gentle arc beside a chrome dial, like iDrive's menus. The dial is
// the Home button, so it sits on the driver's side: at the right edge for right-hand drive, with the
// rows keeping their icon and name on the left and bending round it at their right end. Left-hand
// drive is the mirror: dial on the left, rows bending at their left end. "Most used" heads the
// five, "All apps" heads every app A to Z (the five included).

/** The radius of the arc the rows' ends follow (geometry of the List, no token). */
private val ARC_R = 900.dp

/**
 * How far a row's end stands back from the dial: the ends follow an arc of radius [r], so the row
 * level with the dial reaches closest to it. Read in draw and layer blocks only, so scrolling never
 * recomposes. [key] is the row's key in the list.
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
private const val ENTER_MS = Durations.durationLongEnter
private const val EXIT_MS = Durations.durationLongExit

/**
 * How far the exit has run back (1 = settled, 0 = on Home) when Home becomes the screen and starts
 * its 260 ms fade: 0.6 of EXIT_MS is 270 ms before the dial lands.
 */
private const val HOME_AT = 0.6f

/** The dial and Home's All apps ring, in dp: ring diameters and symbol sizes. */
private val DIAL = Dims.sizeRingDial.value

/** The grid symbol on the dial (Home's ring shows it at [HOME_RING_GLYPH]); the Home symbol is [Dims.ringGlyphDial]. */
private const val DIAL_GLYPH = 44f
private val HOME_RING = Dims.sizeRingTile.value
private val HOME_RING_GLYPH = Dims.ringGlyphTile.value

/** The dial's scale around it, drawn on a 200-wide column for a dial on the left (geometry, no token). */
private val SCALE_FADE_HALF = 94.dp
private val SCALE_ARC_R = 82.dp
private val SCALE_TICK_IN = 92.dp
private val SCALE_TICK_OUT = 98.dp

/** How far the scale's red mark sweeps, in degrees, and its own length. */
private const val SCALE_SWEEP = 140f
private const val SCALE_MARK = 22f

/** How far the dial has travelled from Home's ring (0) to its place in the List (1). */
private fun dialTravel(t: Float): Float = part(t, 0f, 0.55f)

/** The dial's scale on its way: Home's ring size at 0, its own at 1. */
private fun dialScale(d: Float): Float = HOME_RING / DIAL + (1f - HOME_RING / DIAL) * d

/** Eases 0..1 slices of the List's entrance: [from] to [from]+[len] of the whole move. */
private fun part(t: Float, from: Float, len: Float): Float = Easings.easingEnter.transform(((t - from) / len).coerceIn(0f, 1f))

/**
 * The List's own header: the title on the far side, where every other screen's TopStrip puts it
 * (left for right-hand drive), in the same style. The dial below it, on the driver's side, is the
 * Home button. The clock and the date are in the menu bar above.
 */
@Composable
fun ListHeader() {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    Row(Modifier.fillMaxWidth().height(Dims.sizeStrip), verticalAlignment = Alignment.CenterVertically) {
        if (!p.driverRight) Spacer(Modifier.weight(1f))
        // The title fades in with the List's entrance. In the exit it is gone before Home starts to
        // fade in at HOME_AT, so it never crosses the Home tab title drawn in the same place.
        BasicText(
            "All apps",
            style = text(TypeScale.titleL, Palette.inkText, FontWeight.Medium),
            modifier = Modifier.graphicsLayer {
                alpha = if (st.closingList) part(st.listMotion, HOME_AT, 0.3f) else part(st.listMotion, 0.35f, 0.3f)
            },
            maxLines = 1,
        )
    }
}

/**
 * Keys of the List's items. The five most used are also in the A to Z list, and a lazy list needs
 * every key once (a repeated key crashes it), so each group has its own prefix.
 */
private const val KEY_MOST = "h:most"
private const val KEY_AZ = "h:az"

private fun topKey(app: AppEntry) = "top:${app.key}"

private fun azKey(app: AppEntry) = "az:${app.key}"

@Composable
internal fun AppsList(top: List<AppEntry>, az: List<AppEntry>, open: OpenApp, modifier: Modifier) {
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
    // Home's All apps ring hides only once the dial can be drawn on it (see SmallTile in Home.kt).
    DisposableEffect(Unit) { onDispose { st.listDialPlaced = false } }

    // Entrance from Home: the dial glides over from Home's All apps ring, its grid turns into Home and
    // the arc turns red; Home goes in one fade; the title and scale fade in; rows slide in solid from
    // the edge away from the dial, one by one. The whole entrance takes ENTER_MS and the exit EXIT_MS;
    // every part is a share of that, so changing the two times keeps the choreography.
    LaunchedEffect(st.screen) {
        if (st.screen == Screen.APPS && st.listMorph && st.listMotion < 1f) {
            val spec = tween<Float>(((1f - st.listMotion) * ENTER_MS).toInt(), easing = Easings.easingLinear)
            animate(st.listMotion, 1f, animationSpec = spec) { v, _ -> st.listMotion = v }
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
        animate(st.listMotion, 0f, animationSpec = tween((st.listMotion * EXIT_MS).toInt(), easing = Easings.easingLinear)) { v, _ ->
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
        val listTop = Dims.space4
        val cyDp = maxHeight / 2
        val cy = with(density) { (cyDp - listTop).toPx() }
        val r = with(density) { ARC_R.toPx() }
        val dialRight = p.driverRight
        val dialSide = if (dialRight) Alignment.TopEnd else Alignment.TopStart

        // The scale around the dial: a faint arc with ticks every 10° and a short red mark. It is
        // drawn for a dial on the left and flipped for one on the right, so it always faces the list.
        // Everything but the mark's place is built once (per size, night and accent): scrolling only
        // redraws.
        Spacer(
            Modifier
                .align(dialSide)
                .width(Dims.listDialColumnW)
                .fillMaxHeight()
                .graphicsLayer {
                    alpha = part(st.listMotion, 0.35f, 0.3f)
                    if (dialRight) scaleX = -1f
                }
                .drawWithCache {
                    val c = Offset((Dims.listDialColumnW / 2).toPx(), cyDp.toPx())
                    val tick = Palette.scaleTick
                    val fade = Brush.verticalGradient(
                        0f to tick.copy(alpha = 0f),
                        0.3f to tick,
                        0.7f to tick,
                        1f to tick.copy(alpha = 0f),
                        startY = c.y - SCALE_FADE_HALF.toPx(),
                        endY = c.y + SCALE_FADE_HALF.toPx(),
                    )
                    val r82 = SCALE_ARC_R.toPx()
                    val arcTopLeft = Offset(c.x - r82, c.y - r82)
                    val arcSize = Size(r82 * 2, r82 * 2)
                    val lineW = Dims.ringGlyphStroke.toPx()
                    val thin = Stroke(lineW, cap = StrokeCap.Round)
                    val r0 = SCALE_TICK_IN.toPx()
                    val r1 = SCALE_TICK_OUT.toPx()
                    val ticks = (-70..70 step 10).map { deg ->
                        val a = Math.toRadians(deg.toDouble())
                        val cx = cos(a).toFloat()
                        val sy = sin(a).toFloat()
                        Offset(c.x + cx * r0, c.y + sy * r0) to Offset(c.x + cx * r1, c.y + sy * r1)
                    }
                    val mark = AccentPalette.accentLit(accent, night)
                    val glow = accent.copy(alpha = Alphas.listDialMarkGlowOpacity)
                    val glowStroke = Stroke(Dims.space6.toPx(), cap = StrokeCap.Round)
                    val markStroke = Stroke(Dims.ringSweepStroke.toPx(), cap = StrokeCap.Round)
                    onDrawBehind {
                        drawArc(fade, -75f, 150f, false, arcTopLeft, arcSize, style = thin)
                        for ((a, b) in ticks) drawLine(fade, a, b, lineW, cap = StrokeCap.Round)
                        // The red mark travels round the scale as the list scrolls: top at the start, bottom at the end.
                        val from = -SCALE_SWEEP / 2 + scrolledState.value * (SCALE_SWEEP - SCALE_MARK)
                        // A soft glow under the mark by day; none at night.
                        if (!night) drawArc(glow, from, SCALE_MARK, false, arcTopLeft, arcSize, style = glowStroke)
                        drawArc(mark, from, SCALE_MARK, false, arcTopLeft, arcSize, style = markStroke)
                    }
                },
        )

        // The dial: the Home button. It starts where Home's All apps ring was and glides into place.
        Box(
            Modifier
                .align(dialSide)
                .width(Dims.listDialColumnW)
                .offset(y = cyDp - Dims.sizeRingDial / 2)
                // Only while All apps is on screen: a hidden page is parked off screen, and its position
                // then would send the dial to the wrong place.
                .onGloballyPositioned {
                    if (st.screen == Screen.APPS) {
                        dialCentre = it.boundsInRoot().center
                        st.listDialPlaced = true
                    }
                }
                .graphicsLayer {
                    val d = dialTravel(st.listMotion)
                    val from = st.ringOnHome
                    val to = dialCentre
                    // Move only while the List is showing or playing its exit. A hidden dial that moved
                    // would sit, invisible, over Home's All apps ring and take its taps. (This is the
                    // dial's flight, nothing to do with the car moving.)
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
            Box(Modifier.size(Dims.sizeRingDial).tap("Home") { if (st.screen == Screen.APPS) st.goHome(listLayout = true) }) {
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
                    Dims.sizeRingDial,
                    lit = true,
                    litLevel = { part(st.listMotion, 0.2f, 0.35f) },
                    inverseScale = { 1f / dialScale(dialTravel(st.listMotion)) },
                ) {
                    Glyph(
                        Glyphs.APPS,
                        DIAL_GLYPH.dp,
                        Palette.inkBright,
                        stroke = Dims.ringGlyphStroke.value,
                        modifier = Modifier.graphicsLayer {
                            glyphScale()
                            alpha = gridAlpha()
                        },
                    )
                    Glyph(
                        Glyphs.HOME,
                        Dims.ringGlyphDial,
                        Palette.inkBright,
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
                .padding(
                    start = if (dialRight) Dims.space14 else Dims.space236,
                    end = if (dialRight) Dims.space236 else Dims.space14,
                    top = listTop,
                )
                // The list fades out at the bottom, as it scrolls under the edge of the screen. The mask
                // is built once per size.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val mask = Brush.verticalGradient(0.86f to Palette.listDialMask, 1f to Color.Transparent)
                    onDrawWithContent {
                        drawContent()
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                },
            verticalArrangement = Arrangement.spacedBy(Dims.space10),
            contentPadding = PaddingValues(bottom = Dims.space40),
        ) {
            // Each item's place in the list, headings included, for the rows' entrance.
            val azFrom = if (top.isEmpty()) 1 else top.size + 2
            if (top.isNotEmpty()) {
                item(key = KEY_MOST) {
                    ListHeading("Most used", "your 5 most opened", KEY_MOST, state, cy, r, 0, dialRight)
                }
                itemsIndexed(top, key = { _, a -> topKey(a) }) { i, app ->
                    val key = topKey(app)
                    // The phone app keeps its accent row wherever it ranks among the five.
                    ListRow(app, key, phone = app.role == "carplay", state, cy, r, 1 + i, dialRight) {
                        // No app opens from a row that is leaving with the exit.
                        if (!st.closingList) open(app, key)
                    }
                }
            }
            item(key = KEY_AZ) {
                ListHeading("All apps", "A to Z", KEY_AZ, state, cy, r, azFrom - 1, dialRight)
            }
            itemsIndexed(az, key = { _, a -> azKey(a) }) { i, app ->
                val key = azKey(app)
                ListRow(app, key, phone = false, state, cy, r, azFrom + i, dialRight) {
                    if (!st.closingList) open(app, key)
                }
            }
        }

        // A thin scroll track along the edge away from the dial.
        if (scrolls) {
            Box(
                Modifier
                    .align(if (dialRight) Alignment.TopStart else Alignment.TopEnd)
                    .padding(top = listTop)
                    .width(Dims.listDialTrackW)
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
                        drawRoundRect(Palette.scrollTrack, cornerRadius = cr)
                        drawRoundRect(Palette.scrollThumb, Offset(0f, y), Size(size.width, size.height * frac), cr)
                    },
            )
        }
    }
}

/**
 * A row's share of the List's entrance (ENTER_MS, 500 ms): the first row starts about 115 ms in, the
 * rest follow about 27 ms apart, and each takes about 205 ms. The exit is the same in reverse.
 */
private fun rowEntrance(t: Float, index: Int): Float = part(t, 0.227f + index.coerceIn(0, 6) * 0.0545f, 0.409f)

/**
 * The slide of the List's entrance and exit for the item at [index], from beyond the edge away from
 * the dial. Counted from the first item on screen, so a list left scrolled still comes in one by one.
 */
private fun GraphicsLayerScope.entranceSlide(st: LauncherState, state: LazyListState, index: Int, dialRight: Boolean) {
    val e = rowEntrance(st.listMotion, index - state.firstVisibleItemIndex)
    if (e < 1f) translationX = (1f - e) * size.width * 1.06f * (if (dialRight) -1f else 1f)
}

/**
 * "Most used" / "All apps" over their rows, in line with the rows' faces: inset like the faces, and
 * following the arc when the dial is on the left. Slides in and out with the rows.
 */
@Composable
private fun ListHeading(
    title: String,
    note: String,
    key: String,
    state: LazyListState,
    cy: Float,
    r: Float,
    index: Int,
    dialRight: Boolean,
) {
    val st = LocalLauncher.current
    SectionHeading(
        title,
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                entranceSlide(st, state, index, dialRight)
                if (!dialRight) translationX += state.arcShift(key, cy, r)
            }
            .padding(start = Dims.space18),
        note = note,
    )
}

@Composable
private fun ListRow(
    app: AppEntry,
    key: String,
    phone: Boolean,
    state: LazyListState,
    cy: Float,
    r: Float,
    index: Int,
    dialRight: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    val accent = p.accent
    val night = Night.on
    Row(
        Modifier
            .fillMaxWidth()
            .height(Dims.sizeRowList)
            // Rows come in solid: nothing see-through for the unit's graphics chip to blend while they move.
            .graphicsLayer { entranceSlide(st, state, index, dialRight) }
            .drawWithCache {
                val end = size.width
                val fill = if (phone) {
                    val mid = AccentPalette.accentRowMid(accent, night)
                    Brush.horizontalGradient(
                        0f to AccentPalette.accentRowStart(accent, night),
                        AccentFill.LIST_ROW_MID to mid,
                        1f to mid.copy(alpha = 0f),
                        endX = end,
                    )
                } else {
                    Brush.horizontalGradient(
                        0f to Palette.rowNeutralStart,
                        0.55f to Palette.rowNeutralMid,
                        1f to Palette.rowNeutralEnd,
                        endX = end,
                    )
                }
                val edgeColor = if (phone) AccentPalette.accentEdge(accent, night) else Palette.rowEdge
                val edge = Brush.horizontalGradient(0f to edgeColor, 0.6f to edgeColor, 1f to edgeColor.copy(alpha = 0f), endX = end)
                val cr = CornerRadius(Dims.radius8.toPx())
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
            .tap(app.label, onClick = onClick)
            .padding(end = Dims.space26),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space16),
    ) {
        Row(
            Modifier
                .weight(1f)
                // The icon and name follow the row's left end, which only moves when the dial is on the left.
                .graphicsLayer { if (!dialRight) translationX = state.arcShift(key, cy, r) }
                .padding(start = Dims.space18, end = Dims.space28),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dims.space22),
        ) {
            AppFace(app, Dims.sizeAppface)
            val ink = if (phone) AccentFill.listRowInk(accent, night) else Palette.inkText
            BasicText(
                app.label,
                style = text(TypeScale.title, ink),
                modifier = if (ink == Palette.inkDark) Modifier.widthIn(max = Dims.listRowPhoneLabelMaxW) else Modifier,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The end of the row follows its right end, which only moves when the dial is on the right:
        // "Opening…" while the app comes up, otherwise the arrow.
        Box(
            Modifier.graphicsLayer { if (dialRight) translationX = -state.arcShift(key, cy, r) },
            contentAlignment = Alignment.Center,
        ) {
            if (st.showsOpening(key)) {
                OpeningIndicator()
            } else {
                Glyph(Glyphs.CHEVRON, Dims.listRowChevron, Palette.inkMuted.copy(alpha = Alphas.listRowChevronOpacity), stroke = 2f)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Cards: the five most used as tall cards; every other app, A to Z, as small cards in a sideways
// row below.

/** Cards geometry, no token: the tall row's height when there is no small row, the small row's height and a small card's width. */
private val CARDS_TALL_H = 256.dp
private val CARDS_MINI_ROW_H = 158.dp
private val CARDS_MINI_W = 205.dp

/** An app's own icon on a Cards ring, as a share of the ring's symbol size. Apps.kt decodes icons for the largest. */
internal const val RING_ICON_SCALE = 1.15f

@Composable
internal fun AppsCards(top: List<AppEntry>, rest: List<AppEntry>, open: OpenApp, modifier: Modifier) {
    val row = rememberLazyListState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dims.space12)) {
        if (top.isNotEmpty()) {
            // The tall cards take the height the small row leaves.
            val tall = if (rest.isNotEmpty()) Modifier.weight(1f) else Modifier.height(CARDS_TALL_H)
            Row(Modifier.fillMaxWidth().then(tall), horizontalArrangement = Arrangement.spacedBy(Dims.space14)) {
                top.forEach { app ->
                    // The phone app keeps its accent card wherever it ranks.
                    val phone = app.role == "carplay"
                    TabbedPanel(
                        app.label,
                        app.face?.glyph ?: Glyphs.APPS,
                        primary = phone,
                        modifier = Modifier.weight(1f).fillMaxHeight().tap(app.label) { open(app, app.key) },
                        kind = TitleKind.CARD,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AppRing(app, Dims.sizeRingCard, Dims.ringGlyphCard, lit = phone)
                        }
                    }
                }
            }
        }
        if (rest.isNotEmpty()) {
            LazyRow(
                state = row,
                modifier = Modifier.fillMaxWidth().height(CARDS_MINI_ROW_H),
                horizontalArrangement = Arrangement.spacedBy(Dims.space14),
            ) {
                // The five are not in this row, so each app's own key is unique here.
                items(rest, key = { it.key }) { app ->
                    // No drop shadows here: a sideways row of them is costly to draw while it scrolls.
                    TabbedPanel(
                        app.label,
                        app.face?.glyph ?: Glyphs.APPS,
                        primary = false,
                        modifier = Modifier.width(CARDS_MINI_W).fillMaxHeight().tap(app.label) { open(app, app.key) },
                        kind = TitleKind.MINI,
                        elevated = false,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AppRing(app, Dims.sizeRingMini, Dims.ringGlyphMini, lit = false, shadow = false)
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
                Image(icon, contentDescription = null, modifier = Modifier.size(glyph * RING_ICON_SCALE))
            } else {
                Glyph(Glyphs.APPS, glyph, Palette.inkBright, stroke = Dims.ringGlyphStroke.value)
            }
        }
    }
}
