package io.github.hiruna_e46.imoladeck.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.ui.theme.AccentFill
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Alphas
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Elevations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalPrefs = staticCompositionLocalOf<Prefs> { error("Prefs not provided") }

/** Scales the UI so that 1 dp is one pixel of the 1024 x 600 design, on 1024x600 or 1280x720 screens alike. */
@Composable
fun DesignScale(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val scale = minOf(w / 1024f, h / 600f).coerceAtLeast(0.1f)
        val density = remember(scale) { Density(scale, 1f) }
        CompositionLocalProvider(LocalDensity provides density) {
            content()
        }
    }
}

/**
 * A touch target with no ripple, built as a Modifier.Node (cheaper than `composed {}`; see
 * developer.android.com "Custom modifiers"). The press shows after [Durations.durationPressDelay] ms
 * if the finger is still down, so a finger that starts a swipe never marks the target, and it snaps
 * off on release so nothing keeps animating while an app opens.
 *
 * The press is a dim to [Alphas.opacityPressed] (ModulateAlpha: no offscreen buffer, no scale), or,
 * with [pressFace], a face of that colour drawn behind the content at radius 4 (FlatKey: white 12%)
 * with no dim. [pressFaceHeight] draws the face that tall, centred, for a key drawn shorter than its
 * 76 dp touch area; left unspecified, the face fills the target.
 */
fun Modifier.tap(
    label: String? = null,
    role: Role = Role.Button,
    onLongClick: (() -> Unit)? = null,
    longLabel: String? = null,
    pressFace: Color? = null,
    pressFaceHeight: Dp = Dp.Unspecified,
    onClick: () -> Unit,
): Modifier = this then TapElement(label, role, onClick, onLongClick, longLabel, pressFace, pressFaceHeight)

private data class TapElement(
    val label: String?,
    val role: Role,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)?,
    val longLabel: String?,
    val pressFace: Color?,
    val pressFaceHeight: Dp,
) : ModifierNodeElement<TapNode>() {
    override fun create() = TapNode(label, role, onClick, onLongClick, longLabel, pressFace, pressFaceHeight)
    override fun update(node: TapNode) {
        val semanticsChanged = node.label != label || node.role != role ||
            (node.longAction == null) != (onLongClick == null) || node.longLabel != longLabel
        val faceChanged = node.face != pressFace || node.faceHeight != pressFaceHeight
        node.label = label
        node.role = role
        node.action = onClick
        node.longAction = onLongClick
        node.longLabel = longLabel
        node.face = pressFace
        node.faceHeight = pressFaceHeight
        if (semanticsChanged) node.invalidateSemantics()
        if (faceChanged) node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tap"
        properties["label"] = label
        properties["role"] = role
        properties["pressFace"] = pressFace
    }
}

private class TapNode(
    var label: String?,
    var role: Role,
    var action: () -> Unit,
    var longAction: (() -> Unit)?,
    var longLabel: String?,
    var face: Color?,
    var faceHeight: Dp,
) : DelegatingNode(),
    LayoutModifierNode,
    DrawModifierNode,
    SemanticsModifierNode {
    private var pressed by mutableFloatStateOf(0f)

    // Read while placing the layer, so a press changes only the layer's alpha. With a press face
    // the content keeps its full alpha: the face alone shows the press.
    private val layer: GraphicsLayerScope.() -> Unit = {
        alpha = if (face != null) 1f else 1f - (1f - Alphas.opacityPressed) * pressed
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

    init {
        delegate(
            SuspendingPointerInputModifierNode {
                detectTapGestures(
                    onPress = {
                        val show = this@TapNode.coroutineScope.launch {
                            delay(Durations.durationPressDelay.toLong())
                            pressed = 1f
                        }
                        tryAwaitRelease()
                        show.cancel()
                        pressed = 0f
                    },
                    // Without a long-press action, a long hold counts as a tap.
                    onLongPress = { (longAction ?: action).invoke() },
                    onTap = { action() },
                )
            },
        )
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) { p.placeWithLayer(0, 0, layerBlock = layer) }
    }

    override fun ContentDrawScope.draw() {
        val f = face
        // [pressed] is read here only with a face, so a plain dimmed target never redraws on a press.
        if (f != null && pressed > 0f) {
            val h = if (faceHeight.isSpecified) minOf(faceHeight.toPx(), size.height) else size.height
            drawRoundRect(
                f,
                topLeft = Offset(0f, (size.height - h) / 2f),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(Dims.radius4.toPx()),
                alpha = pressed,
            )
        }
        drawContent()
    }

    override fun SemanticsPropertyReceiver.applySemantics() {
        this.role = this@TapNode.role
        onClick(label = label, action = {
            action()
            true
        })
        longAction?.let { la ->
            onLongClick(label = longLabel, action = {
                la()
                true
            })
        }
        label?.let { contentDescription = it }
    }
}

/** Swallows taps without any feedback, e.g. so a tap on a sheet doesn't reach the scrim behind it. */
fun Modifier.swallowTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }

/** How long after the guard time a late-delivered early touch is still held back. */
private const val TAP_GUARD_LATE_MS = 1_000L

/**
 * Ignores touches for the first [Durations.durationTapGuard] ms after this appears, and any touch that began in that
 * time until the finger lifts. A quick second tap meant for the screen before can then never land
 * on a control that has only just arrived under the finger. Put it on the layer's outer container.
 *
 * The clock starts when the modifier is attached (the layer is added to the screen), not at the
 * first touch, and each touch is judged by its own time stamp.
 */
fun Modifier.tapGuard(): Modifier = this then TapGuardElement

private object TapGuardElement : ModifierNodeElement<TapGuardNode>() {
    override fun create() = TapGuardNode()
    override fun update(node: TapGuardNode) {}
    override fun InspectorInfo.inspectableProperties() {
        name = "tapGuard"
    }

    override fun hashCode() = 0x7A96
    override fun equals(other: Any?) = other === this
}

private class TapGuardNode :
    Modifier.Node(),
    PointerInputModifierNode {
    private var until = 0L

    /** A touch that began inside the guard time is still down. */
    private var held = false

    override fun onAttach() {
        until = SystemClock.uptimeMillis() + Durations.durationTapGuard
        held = false
    }

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        // The first pass runs from the outside in, so consuming here keeps it from everything inside.
        if (pass != PointerEventPass.Initial) return
        // Judged by the clock first, so a unit that stamps its touches on some other clock can never
        // leave the guard on: after the guard time plus a second, nothing is held back any more.
        // In between, a touch made inside the guard time but delivered late still counts as early.
        val now = SystemClock.uptimeMillis()
        val early = now < until ||
            (now < until + TAP_GUARD_LATE_MS && pointerEvent.changes.any { it.uptimeMillis < until })
        if (!early && !held) return
        pointerEvent.changes.forEach { it.consume() }
        held = pointerEvent.changes.any { it.pressed }
    }

    override fun onCancelPointerInput() {
        held = false
    }
}

fun DrawScope.ellipseGlow(color: Color, center: Offset, rx: Float, ry: Float, stop: Float = 0.7f) {
    if (rx <= 0f || ry <= 0f) return
    scale(1f, ry / rx, pivot = center) {
        drawCircle(
            brush = Brush.radialGradient(0f to color, stop to color.copy(alpha = 0f), center = center, radius = rx),
            radius = rx,
            center = center,
        )
    }
}

private fun DrawScope.drawGlyph(path: Path, color: Color, stroke: Float, fill: Boolean) {
    val s = size.minDimension / 24f
    scale(s, s, pivot = Offset.Zero) {
        if (fill) {
            drawPath(path, color)
        } else {
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Glyph(
    d: String,
    box: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    stroke: Float = 1.8f,
    fill: Boolean = false,
    glow: Color? = null,
) {
    val path = PathCache[d]
    Box(
        modifier
            .size(box)
            .drawWithCache {
                // A soft radial glow instead of a live blur, which is costly on this unit's GPU.
                val r = size.minDimension * 0.75f
                val glowBrush = glow?.let {
                    Brush.radialGradient(
                        listOf(it, it.copy(alpha = 0f)),
                        center = Offset(
                            size.width / 2f,
                            size.height / 2f,
                        ),
                        radius = r,
                    )
                }
                onDrawBehind {
                    if (glowBrush != null) drawCircle(glowBrush, radius = r)
                    drawGlyph(path, color, stroke, fill)
                }
            },
    )
}

/** Parsed vector paths, shared by every glyph that draws the same string. Main thread only. */
object PathCache {
    private val paths = HashMap<String, Path>()
    operator fun get(d: String): Path = paths.getOrPut(d) { PathParser().parsePathString(d).toPath() }
}

/**
 * The background: a dark vertical base, a soft centre glow, a dim red dash light along the bottom
 * edge (like the E46's instrument lighting), and darker sides. All of it is static, so it is rendered once into a texture
 * (Offscreen) and then drawn as a single image each frame.
 */
@Composable
fun Backdrop(lighting: Boolean, content: @Composable BoxScope.() -> Unit) {
    val night = Night.on
    val accent = LocalPrefs.current.accent
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    // By night the base is a plain three-step fall; by day it brightens towards the middle.
                    val base = if (night) {
                        Brush.verticalGradient(0f to Palette.backdropTop, 0.5f to Palette.backdropMid, 1f to Palette.backdropBottom)
                    } else {
                        Brush.verticalGradient(
                            0f to Palette.backdropTop,
                            0.2f to Palette.backdropUpper,
                            0.5f to Palette.backdropMid,
                            0.76f to Palette.backdropLower,
                            1f to Palette.backdropBottom,
                        )
                    }
                    val sides = Brush.horizontalGradient(
                        0f to Palette.backdropSideShade,
                        0.16f to Color.Transparent,
                        0.84f to Color.Transparent,
                        1f to Palette.backdropSideShade,
                    )
                    val w = size.width
                    val h = size.height
                    onDrawBehind {
                        drawRect(base)
                        if (lighting) ellipseGlow(Palette.backdropGlow, Offset(w * 0.5f, h * 0.55f), w * 0.72f, h * 0.42f)
                        if (!night) drawRect(sides)
                        if (lighting) dashLight(accent, if (night) DASH_LIGHT_NIGHT else 1f)
                    }
                },
        )
        content()
    }
}

/** How bright the dash light is at night, against the day's. */
private const val DASH_LIGHT_NIGHT = 0.62f

/**
 * The dash light: a soft glow rising from the middle of the bottom edge and a 2 dp line along it,
 * brightest in the centre. [k] dims it at night.
 */
fun DrawScope.dashLight(color: Color, k: Float) {
    val w = size.width
    val h = size.height
    val c = Offset(w * 0.5f, h)
    // An ellipse 62% wide and 24% tall on the bottom edge: alpha .16 at the centre, .05 at 55%, 0 at the rim.
    val rx = w * 0.62f
    val ry = h * 0.24f
    scale(1f, ry / rx, pivot = c) {
        drawCircle(
            Brush.radialGradient(
                0f to color.copy(alpha = 0.16f * k),
                0.55f to color.copy(alpha = 0.05f * k),
                1f to color.copy(alpha = 0f),
                center = c,
                radius = rx,
            ),
            radius = rx,
            center = c,
        )
    }
    val line = Dims.space2.toPx()
    val hot = color.mix(Color.White, 0.30f)
    drawRect(
        Brush.horizontalGradient(
            0.08f to color.copy(alpha = 0f),
            0.34f to color.copy(alpha = 0.5f * k),
            0.5f to hot.copy(alpha = 0.7f * k),
            0.66f to color.copy(alpha = 0.5f * k),
            0.92f to color.copy(alpha = 0f),
        ),
        topLeft = Offset(0f, h - line),
        size = Size(w, line),
    )
}

/** A 1 dp line: a tab's lit edge, a panel's frame, the clock's divider. */
private val HAIRLINE = 1.dp

/** Title-tab outline: a small rounded corner top-left and a 45° cut at the top-right. */
private class TabShape(private val cut: Dp, private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }
        val r = with(density) { radius.toPx() }
        return Outline.Generic(
            Path().apply {
                moveTo(0f, r)
                cubicTo(0f, r * 0.45f, r * 0.45f, 0f, r, 0f)
                lineTo(size.width - c, 0f)
                lineTo(size.width, c)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            },
        )
    }
}

private val TAB_SHAPE: Shape = TabShape(Dims.radiusTabCut, Dims.radius3)

/**
 * A title tab. [primary] is the accent one (the phone tile, the phone app's card); the rest are
 * graphite. Every [kind] takes the same 32/38 title in its own bar height. By day a primary tab
 * carries a diagonal sheen; at night it has none.
 */
@Composable
fun TitleTab(
    label: String,
    icon: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    kind: TitleKind = TitleKind.TILE,
    onClick: (() -> Unit)? = null,
    afterLabel: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalPrefs.current
    val night = Night.on
    val accent = p.accent
    val edge = if (primary) AccentPalette.accentEdge(accent, night) else Palette.tabNeutralEdge
    val labelColor = if (primary) AccentFill.label(accent, night, Palette.inkStrong) else Palette.inkText
    val sheen = primary && !night
    Row(
        modifier
            .fillMaxWidth()
            .height(kind.height)
            .drawWithCache {
                val outline = TAB_SHAPE.createOutline(size, layoutDirection, this)
                val path = (outline as Outline.Generic).path
                val fill = tabFill(primary, accent)
                val sheenBrush = Brush.linearGradient(
                    0.12f to Color.Transparent,
                    0.24f to Palette.tabGloss,
                    0.40f to Color.Transparent,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.width * 0.40f),
                )
                val stroke = Stroke(HAIRLINE.toPx())
                onDrawBehind {
                    drawPath(path, fill)
                    if (sheen) drawPath(path, sheenBrush)
                    // A 1 dp lit edge on the top and sides; the bottom meets the panel below.
                    clipRect(bottom = size.height - 0.5f) { drawPath(path, edge, style = stroke) }
                }
            }
            .then(if (onClick != null) Modifier.tap(label, onClick = onClick) else Modifier)
            .padding(start = Dims.space14, end = Dims.space18),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space10),
    ) {
        Glyph(icon, kind.glyph, labelColor)
        BasicText(
            label,
            style = text(TypeScale.title, labelColor, FontWeight(p.titleWeight)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (trailing != null && afterLabel == null) Modifier.weight(1f) else Modifier,
        )
        // [afterLabel] sits right after the title (a status chip, say); [trailing] stays at the far end.
        if (afterLabel != null) {
            afterLabel()
            if (trailing != null) Spacer(Modifier.weight(1f))
        }
        trailing?.invoke()
    }
}

private val PANEL_SHAPE = RoundedCornerShape(Dims.radius4)
private val PANEL_INNER_SHAPE = RoundedCornerShape(Dims.radius3)

/**
 * A content panel: a 1 dp frame lit at the top, darkest mid-way down the sides and a little brighter
 * again along the bottom edge, around a dark graphite fill.
 */
@Composable
fun FramedPanel(
    modifier: Modifier = Modifier,
    elevated: Boolean = true,
    solid: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val night = Night.on
    // Panels are partly see-through, so the background and its dash light show through; a sheet
    // or chooser ([solid]) stays opaque so what's behind it doesn't compete with its contents.
    // A drop shadow would show through a see-through fill, so only solid panels have one.
    Box(
        modifier
            .then(if (elevated && solid) Modifier.shadow(Elevations.shadowPanel, PANEL_SHAPE, clip = false) else Modifier)
            .drawWithCache {
                // 8 degrees off vertical, leaning slightly right. The frame tokens carry their night values.
                val frame = Brush.linearGradient(
                    0f to Palette.panelFrame0,
                    0.16f to Palette.panelFrame1,
                    0.45f to Palette.panelFrame2,
                    0.70f to Palette.panelFrame3,
                    1f to Palette.panelFrame4,
                    start = Offset(size.width * 0.43f, 0f),
                    end = Offset(size.width * 0.57f, size.height),
                )
                val w = HAIRLINE.toPx()
                val corner = CornerRadius(Dims.radius4.toPx() - w / 2)
                val stroke = Stroke(w)
                onDrawWithContent {
                    drawContent()
                    drawRoundRect(frame, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), corner, style = stroke)
                }
            }
            .padding(HAIRLINE),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(PANEL_INNER_SHAPE)
                .drawWithCache {
                    val fill = if (solid) {
                        Brush.verticalGradient(
                            0f to Palette.panelSolid0,
                            0.38f to Palette.panelSolid1,
                            0.74f to Palette.panelSolid2,
                            1f to Palette.panelSolid3,
                        )
                    } else {
                        Brush.verticalGradient(0f to Palette.panelFill0, 0.5f to Palette.panelFill1, 1f to Palette.panelFill2)
                    }
                    onDrawBehind {
                        drawRect(fill)
                        // The day's soft inner glow (panel-glow is clear at night, so nothing is drawn then).
                        if (!night) {
                            ellipseGlow(
                                Palette.panelGlow,
                                Offset(size.width * 0.5f, size.height * 0.42f),
                                size.width * 0.85f,
                                size.height * 0.55f,
                            )
                        }
                        drawLine(Palette.linePanelTop, Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f)
                    }
                },
            content = content,
        )
    }
}

/** Text size › Small: display and title-l at 88% (see text() in Theme.kt). Nothing else shrinks. */
const val SMALL_TEXT = 0.88f

/**
 * Where a title tab sits: its bar [height] and its [glyph]. The title is 32/38 in every kind, and
 * neither the bar nor the title shrinks at Text size › Small (Large grows the title inside the bar).
 * The glyphs keep the sizes the tabs have always drawn; the system has no token for them.
 */
enum class TitleKind(val height: Dp, val glyph: Dp) {
    /** The big Home tiles. */
    TILE(Dims.sizeTabTile, 28.dp),
    SMALL_TILE(Dims.sizeTabTile, 26.dp),

    /** Sheets and choosers. */
    SHEET(Dims.sizeTabSheet, 24.dp),

    /** App cards in All apps, tall and small. */
    CARD(Dims.sizeTabCard, 24.dp),
    MINI(Dims.sizeTabMini, 24.dp),
}

/**
 * A titled panel: a title tab, an 8 dp gap and a framed panel. [onTitleClick] makes the title a
 * button (closing a sheet, say); [trailing] sits at its end.
 */
@Composable
fun TabbedPanel(
    label: String,
    icon: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    kind: TitleKind = TitleKind.SHEET,
    elevated: Boolean = true,
    solid: Boolean = false,
    panelModifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
    afterLabel: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dims.space8)) {
        TitleTab(label, icon, primary, kind = kind, onClick = onTitleClick, afterLabel = afterLabel, trailing = trailing)
        FramedPanel(Modifier.weight(1f).fillMaxWidth().then(panelModifier), elevated = elevated, solid = solid, content = content)
    }
}

/** A Home tile: a [TabbedPanel] that opens as one touch target, so the dim covers title and panel together. */
@Composable
fun Tile(
    label: String,
    icon: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    kind: TitleKind = TitleKind.TILE,
    onOpen: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    TabbedPanel(label, icon, primary, modifier.tap(label, onClick = onOpen), kind = kind, content = content)
}

/** The chrome bezel's stops, lit from the top left. The tokens carry the night values. */
private fun chromeStops(): Array<Pair<Float, Color>> = arrayOf(
    0f to Palette.chromeBezel0,
    0.22f to Palette.chromeBezel1,
    0.48f to Palette.chromeBezel2,
    0.58f to Palette.chromeBezel3,
    0.8f to Palette.chromeBezel4,
    1f to Palette.chromeBezel5,
)

// Ring geometry (one component's drawing, no tokens): the bezel is 5 dp wide and the gauge runs
// 11 dp in from the outer edge: a 260° track from 140° (lower left) round the top, its first 65° lit.
private val RING_BEZEL = 5.dp
private val RING_ARC_INSET = 11.dp
private const val ARC_START = 140f
private const val ARC_TRACK = 260f
private const val ARC_LIT = 65f

// The well is recessed like an app face: well-2 at the top to well-1 at the bottom, a shade over
// its top 30%, a 2 dp shadowed edge inside the top and a 1 dp lit lip inside the bottom. The edge
// and the lip are arcs 140° long centred on the top (270°) and the bottom (90°).
private val WELL_EDGE = 2.dp
private val WELL_LIP = 1.dp
private const val WELL_SHADE_STOP = 0.30f
private const val WELL_EDGE_START = 200f
private const val WELL_LIP_START = 20f
private const val WELL_ARC_SWEEP = 140f

/**
 * A round icon well in a thin chrome bezel, with a gauge-style arc: a faint 260° track open at the
 * bottom and its first stretch lit, in the accent colour when [lit], otherwise a soft white.
 */
@Composable
fun ChromeRing(
    icon: String,
    dia: Dp,
    glyph: Dp,
    lit: Boolean,
    shadow: Boolean = true,
    fill: Boolean = false,
    litLevel: (() -> Float)? = null,
) {
    ChromeRingBox(dia, lit, shadow, litLevel) {
        Glyph(icon, glyph, Palette.inkBright, stroke = Dims.ringGlyphStroke.value, fill = fill)
    }
}

/** [ChromeRing] with any content in the well (an app's own icon, say). */
@Composable
fun ChromeRingBox(
    dia: Dp,
    lit: Boolean,
    shadow: Boolean = true,
    litLevel: (() -> Float)? = null,
    /**
     * For a ring drawn inside a scaled layer: 1 / that scale, so the bezel, the arc's inset and the
     * strokes come out the same width on screen as on an unscaled ring of the smaller size. The All
     * apps dial uses it while it shrinks onto Home's ring, so the two match when one replaces the other.
     */
    inverseScale: (() -> Float)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val accent = LocalPrefs.current.accent
    val night = Night.on
    val stops = chromeStops()
    val litColor = AccentPalette.accentLit(accent, night)
    val offColor = Palette.ringOff
    Box(
        Modifier
            .size(dia)
            .then(if (shadow) Modifier.shadow(Elevations.shadowRing, CircleShape, clip = false) else Modifier)
            .drawWithCache {
                // Built from the size alone. The dial's scale is read while drawing (below), so its
                // morph doesn't build every brush again on each frame.
                val bezel = Brush.linearGradient(
                    *stops,
                    start = Offset(size.width * 0.25f, 0f),
                    end = Offset(size.width * 0.75f, size.height),
                )
                val bezelW = RING_BEZEL.toPx()
                // Both fills run over the well itself, inside the bezel.
                val wellTop = bezelW
                val wellBottom = size.height - bezelW
                val well = Brush.verticalGradient(listOf(Palette.well2, Palette.well1), startY = wellTop, endY = wellBottom)
                val shade = Brush.verticalGradient(
                    0f to Palette.appfaceRecessShade,
                    WELL_SHADE_STOP to Color.Transparent,
                    startY = wellTop,
                    endY = wellBottom,
                )
                val insetW = RING_ARC_INSET.toPx()
                val edge = Stroke(WELL_EDGE.toPx(), cap = StrokeCap.Round)
                val lip = Stroke(WELL_LIP.toPx(), cap = StrokeCap.Round)
                val track = Stroke(Dims.ringTrackStroke.toPx(), cap = StrokeCap.Round)
                val sweep = Stroke(Dims.ringSweepStroke.toPx(), cap = StrokeCap.Round)
                onDrawBehind {
                    // Only the dial has a scale, and only while it moves: then its widths are made per frame.
                    val u = inverseScale?.invoke() ?: 1f
                    val half = size.minDimension / 2f
                    val wellR = half - bezelW * u
                    drawCircle(bezel)
                    drawCircle(well, radius = wellR)
                    drawCircle(shade, radius = wellR)
                    ringArc(Palette.appfaceRecessEdge, WELL_EDGE_START, WELL_ARC_SWEEP, wellR, edge.scaled(u))
                    ringArc(Palette.appfaceRecessLip, WELL_LIP_START, WELL_ARC_SWEEP, wellR, lip.scaled(u))
                    val arcR = half - insetW * u
                    ringArc(Palette.ringTrack, ARC_START, ARC_TRACK, arcR, track.scaled(u), inside = false)
                    // [litLevel] blends the arc from grey to the accent (the All apps dial turning red).
                    val k = litLevel?.invoke() ?: if (lit) 1f else 0f
                    ringArc(lerp(offColor, litColor, k), ARC_START, ARC_LIT, arcR, sweep.scaled(u), inside = false)
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** [this] stroke at [u] times its width (a new one only when [u] is not 1). */
private fun Stroke.scaled(u: Float): Stroke = if (u == 1f) this else Stroke(width * u, cap = cap)

/**
 * An arc round the centre, [sweep] degrees from [start] (0 at three o'clock, clockwise). With
 * [inside], [radius] is the circle the stroke lies just within; otherwise the stroke is centred on it.
 */
private fun DrawScope.ringArc(color: Color, start: Float, sweep: Float, radius: Float, stroke: Stroke, inside: Boolean = true) {
    val r = if (inside) radius - stroke.width / 2f else radius
    drawArc(color, start, sweep, false, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f), style = stroke)
}

/**
 * Bumped when the wall clock may have jumped: the screen coming on after a sleep (a waiting
 * coroutine doesn't count the time asleep) or the time or time zone being set. Each bump starts
 * [rememberNow]'s minute again, so the strip shows the right time at once. Main thread only.
 */
object WallClock {
    var changes by mutableIntStateOf(0)
        private set

    fun changed() {
        changes++
    }
}

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis(), WallClock.changes) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
    }
}

/** The date as the strip and the menu bar both write it, US style: December 20, 2026. */
const val DATE_PATTERN = "MMMM d, yyyy"

fun clockText(now: Long, h24: Boolean): String = SimpleDateFormat(if (h24) "HH:mm" else "h:mm", Locale.ENGLISH).format(Date(now))

fun dateText(now: Long): String = SimpleDateFormat(DATE_PATTERN, Locale.ENGLISH).format(Date(now))

/**
 * The 84 dp top strip. On Home: the time and date. On other screens: the screen title (title-l on
 * every screen). Quick controls and Home sit on the driver's side (right by default, for right-hand
 * drive).
 */
@Composable
fun TopStrip(
    /** The screen this strip belongs to. Its keys go by this, not by the screen that is showing. */
    screen: Screen,
    title: String? = null,
    // TODO(WP4): remove. Every strip title is title-l now; kept only while Settings still passes it.
    @Suppress("UNUSED_PARAMETER") titleSize: Int = 0,
    afterTitle: (@Composable () -> Unit)? = null,
    /** False leaves the Quick controls key out (Now playing has its own key there). */
    quickKey: Boolean = true,
    end: (@Composable () -> Unit)? = null,
) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    val driverRight = p.driverRight
    val info: @Composable () -> Unit = {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    title,
                    style = text(TypeScale.titleL, Palette.inkText, FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                afterTitle?.invoke()
            }
        } else if (p.clockInBar) {
            ClockAndDate(p.clock24)
        }
    }
    // Home has only Quick controls (you're already home), which is also the way into Settings;
    // Settings has only Home; other pages have both. A screen stays drawn while it fades out, so
    // its keys must not change when another screen takes over.
    val keys: @Composable () -> Unit = {
        end?.invoke()
        if (quickKey && screen != Screen.SETTINGS) StripKey(Glyphs.QUICK, "Quick controls") { st.quick = true }
        if (screen != Screen.HOME) StripKey(Glyphs.HOME, "Home", fill = true) { st.screen = Screen.HOME }
    }
    Row(Modifier.fillMaxWidth().height(Dims.sizeStrip), verticalAlignment = Alignment.CenterVertically) {
        if (driverRight) {
            info()
            Spacer(Modifier.weight(1f))
            keys()
        } else {
            keys()
            Spacer(Modifier.weight(1f))
            info()
        }
    }
}

/** The time (title, tabular figures, so nothing shifts as the minutes change), a faint divider and the date. */
@Composable
fun ClockAndDate(h24: Boolean) {
    val now by rememberNow()
    val divider = Palette.clockDivider
    val fade = remember(divider) { Brush.verticalGradient(listOf(Color.Transparent, divider, Color.Transparent)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space16)) {
        BasicText(clockText(now, h24), style = text(TypeScale.title, Palette.inkStrong, FontWeight.Medium, tabular = true), maxLines = 1)
        Box(Modifier.size(HAIRLINE, Dims.topStripDividerH).background(fade))
        BasicText(dateText(now), style = text(TypeScale.body, Palette.inkSec), maxLines = 1)
    }
}

/** An 84 x 84 icon key in the top strip: Quick controls, Home. */
@Composable
fun StripKey(icon: String, label: String, fill: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(Dims.sizeStrip).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, Dims.space32, Palette.inkStrong, fill = fill)
    }
}
