package io.github.hiruna_e46.imoladeck.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import io.github.hiruna_e46.imoladeck.ui.theme.Alphas
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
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

/** How long a layer that has just appeared ignores touches. */
const val TAP_GUARD_MS = 300L

/** How long after the guard time a late-delivered early touch is still held back. */
private const val TAP_GUARD_LATE_MS = 1_000L

/**
 * Ignores touches for the first [TAP_GUARD_MS] after this appears, and any touch that began in that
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
        until = SystemClock.uptimeMillis() + TAP_GUARD_MS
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
                    val base = if (night) {
                        Brush.verticalGradient(0f to Color(0xFF030304), 0.5f to Color(0xFF0A0B0D), 1f to Color(0xFF020203))
                    } else {
                        Brush.verticalGradient(
                            0f to Color(0xFF060708),
                            0.2f to Color(0xFF111316),
                            0.5f to Color(0xFF1D2024),
                            0.76f to Color(0xFF121417),
                            1f to Color(0xFF040506),
                        )
                    }
                    val sides = Brush.horizontalGradient(
                        0f to Color(0x9E000000),
                        0.16f to Color.Transparent,
                        0.84f to Color.Transparent,
                        1f to Color(0x9E000000),
                    )
                    val w = size.width
                    val h = size.height
                    val k = if (night) 0.75f else 1f
                    onDrawBehind {
                        drawRect(base)
                        if (lighting) {
                            ellipseGlow(
                                Color(130, 138, 150).copy(alpha = if (night) 0.07f else 0.18f),
                                Offset(w * 0.5f, h * 0.55f),
                                w * 0.72f,
                                h * 0.42f,
                            )
                        }
                        if (!night) drawRect(sides)
                        if (lighting) dashLight(accent, if (night) 0.62f else 1f)
                    }
                },
        )
        content()
    }
}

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
    val line = 2.dp.toPx()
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

private val TAB_SHAPE: Shape = TabShape(14.dp, 3.dp)

/** A tile's title tab. [primary] is the red one (CarPlay, sheets); the rest are graphite. */
@Composable
fun TitleTab(
    label: String,
    icon: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 60.dp,
    fontSize: Int = 28,
    onClick: (() -> Unit)? = null,
    afterLabel: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalPrefs.current
    val night = Night.on
    val accent = p.accent
    val edge = when {
        primary -> accent.mix(Color.White, if (night) 0.10f else 0.35f)
        night -> Color(0xFF3E4248)
        else -> Color(0xFF6E737B)
    }
    val labelColor = if (primary) AccentFill.label(accent, night, Ink.strong) else Ink.text
    val sheen = primary && p.gloss && !night
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                val outline = TAB_SHAPE.createOutline(size, layoutDirection, this)
                val path = (outline as Outline.Generic).path
                val fill = tabFill(primary, accent)
                val sheenBrush = Brush.linearGradient(
                    0.12f to Color.Transparent,
                    0.24f to Color.White.copy(alpha = 0.14f),
                    0.40f to Color.Transparent,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.width * 0.40f),
                )
                val stroke = Stroke(1.dp.toPx())
                onDrawBehind {
                    drawPath(path, fill)
                    if (sheen) drawPath(path, sheenBrush)
                    // A 1 dp lit edge on the top and sides; the bottom meets the panel below.
                    clipRect(bottom = size.height - 0.5f) { drawPath(path, edge, style = stroke) }
                }
            }
            .then(if (onClick != null) Modifier.tap(label, onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph(icon, fontSize.dp, labelColor)
        BasicText(
            label,
            style = ts(fontSize, FontWeight(p.titleWeight), labelColor),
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

private val PANEL_SHAPE = RoundedCornerShape(4.dp)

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
            .then(if (elevated && solid) Modifier.shadow(14.dp, PANEL_SHAPE, clip = false) else Modifier)
            .drawWithCache {
                // 8 degrees off vertical, leaning slightly right.
                val start = Offset(size.width * 0.43f, 0f)
                val end = Offset(size.width * 0.57f, size.height)
                val k = if (night) 0.6f else 1f
                val frame = Brush.linearGradient(
                    0f to Color(163, 169, 178).copy(alpha = 0.55f * k),
                    0.16f to Color(94, 99, 107).copy(alpha = 0.28f * k),
                    0.45f to Color(46, 49, 54).copy(alpha = 0.18f * k),
                    0.70f to Color(46, 49, 54).copy(alpha = 0.14f * k),
                    1f to Color(84, 88, 95).copy(alpha = 0.32f * k),
                    start = start,
                    end = end,
                )
                val w = 1.dp.toPx()
                val corner = CornerRadius(4.dp.toPx() - w / 2)
                onDrawWithContent {
                    drawContent()
                    drawRoundRect(frame, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), corner, style = Stroke(w))
                }
            }
            .padding(1.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(3.dp))
                .drawWithCache {
                    val fill = when {
                        solid && night -> Brush.verticalGradient(
                            0f to Color(0xFF121316),
                            0.5f to Color(0xFF0A0B0D),
                            1f to Color(0xFF050506),
                        )

                        solid -> Brush.verticalGradient(
                            0f to Color(0xFF232529),
                            0.38f to Color(0xFF17191C),
                            0.74f to Color(0xFF0E0F11),
                            1f to Color(0xFF070809),
                        )

                        night -> Brush.verticalGradient(
                            0f to Color(18, 19, 22).copy(alpha = 0.62f),
                            0.5f to Color(10, 11, 13).copy(alpha = 0.58f),
                            1f to Color(5, 5, 6).copy(alpha = 0.66f),
                        )

                        else -> Brush.verticalGradient(
                            0f to Color(38, 41, 46).copy(alpha = 0.58f),
                            0.5f to Color(20, 22, 25).copy(alpha = 0.52f),
                            1f to Color(12, 13, 15).copy(alpha = 0.60f),
                        )
                    }
                    onDrawBehind {
                        drawRect(fill)
                        if (!night) {
                            ellipseGlow(
                                Color(0x13FFFFFF),
                                Offset(size.width * 0.5f, size.height * 0.42f),
                                size.width * 0.85f,
                                size.height * 0.55f,
                            )
                        }
                        drawLine(Color(0x0FFFFFFF), Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f)
                    }
                },
            content = content,
        )
    }
}

/** Text size › Small: all text at 88%. */
const val SMALL_TEXT = 0.88f

/** Where a title bar sits. Each has its own height and font size, both shorter with Text size › Small. */
enum class TitleKind(val height: Int, val font: Int) {
    /** The big Home tiles. */
    TILE(60, 28),
    SMALL_TILE(60, 26),

    /** Sheets and choosers. */
    SHEET(54, 24),

    /** App cards in All apps, tall and small. */
    CARD(52, 24),
    MINI(40, 19),
}

/** Title bar height and font size for [kind] at the current Text size. */
@Composable
fun titleSize(kind: TitleKind): Pair<Dp, Int> {
    // The font shrinks through TextScale (see ts()); the bar shrinks with it.
    val height = if (LocalPrefs.current.smallTitles) (kind.height * SMALL_TEXT).toInt() else kind.height
    return height.dp to kind.font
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
    val (h, f) = titleSize(kind)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TitleTab(label, icon, primary, height = h, fontSize = f, onClick = onTitleClick, afterLabel = afterLabel, trailing = trailing)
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

private fun chromeStops(): Array<Pair<Float, Color>> = if (Night.on) {
    arrayOf(
        0f to Color(0xFF8E939B),
        0.22f to Color(0xFF5A5F67),
        0.48f to Color(0xFF26282C),
        0.58f to Color(0xFF121316),
        0.8f to Color(0xFF4A4F57),
        1f to Color(0xFF7A7F87),
    )
} else {
    arrayOf(
        0f to Color(0xFFFAFBFC),
        0.22f to Color(0xFFA9AFB8),
        0.48f to Color(0xFF3A3E45),
        0.58f to Color(0xFF1A1C20),
        0.8f to Color(0xFF8E949D),
        1f to Color(0xFFEEF0F3),
    )
}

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
        Glyph(icon, glyph, Ink.bright, stroke = 1.5f, fill = fill)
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
    val litColor = if (night) accent.mix(Color.Black, 0.25f) else accent
    val offColor = if (night) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.32f)
    Box(
        Modifier
            .size(dia)
            .then(if (shadow) Modifier.shadow(16.dp, CircleShape, clip = false) else Modifier)
            .drawWithCache {
                val bezel = Brush.linearGradient(
                    *stops,
                    start = Offset(size.width * 0.25f, 0f),
                    end = Offset(size.width * 0.75f, size.height),
                )
                val well = Brush.radialGradient(
                    0f to Color(0xFF4A4F57),
                    0.38f to Color(0xFF23262B),
                    0.72f to Color(0xFF0D0E11),
                    1f to Color(0xFF050506),
                    center = Offset(size.width * 0.38f, size.height * 0.28f),
                    radius = size.width * 0.8f,
                )
                val u = inverseScale?.invoke() ?: 1f
                val ring = 5.dp.toPx() * u
                // The arc sits 11 dp in from the outer edge.
                val inset = 11.dp.toPx() * u
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val tl = Offset(inset, inset)
                val track = Stroke(2.dp.toPx() * u, cap = StrokeCap.Round)
                val litStroke = Stroke(2.5.dp.toPx() * u, cap = StrokeCap.Round)
                val shade = Brush.radialGradient(
                    0.80f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.55f),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.minDimension / 2f - ring,
                )
                onDrawBehind {
                    drawCircle(bezel)
                    drawCircle(well, radius = size.minDimension / 2f - ring)
                    drawCircle(shade, radius = size.minDimension / 2f - ring)
                    drawArc(Color.White.copy(alpha = 0.12f), 140f, 260f, false, tl, arcSize, style = track)
                    // [litLevel] blends the arc from grey to the accent (the All apps dial turning red).
                    val k = litLevel?.invoke() ?: if (lit) 1f else 0f
                    drawArc(lerp(offColor, litColor, k), 140f, 65f, false, tl, arcSize, style = litStroke)
                }
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
    }
}

fun clockText(now: Long, h24: Boolean): String = SimpleDateFormat(if (h24) "HH:mm" else "h:mm", Locale.ENGLISH).format(Date(now))

fun dateText(now: Long): String = SimpleDateFormat("MMMM d, yyyy", Locale.ENGLISH).format(Date(now))

/**
 * The 84 dp top strip. On Home: the time and date. On other screens: the screen title. Quick
 * controls and Home sit on the driver's side (right by default, for right-hand drive).
 */
@Composable
fun TopStrip(
    /** The screen this strip belongs to. Its keys go by this, not by the screen that is showing. */
    screen: Screen,
    title: String? = null,
    titleSize: Int = 30,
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
                BasicText(title, style = ts(titleSize, FontWeight.Medium, Ink.text), maxLines = 1)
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
    Row(Modifier.fillMaxWidth().height(84.dp), verticalAlignment = Alignment.CenterVertically) {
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

@Composable
fun ClockAndDate(h24: Boolean) {
    val now by rememberNow()
    val night = Night.on
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BasicText(
            clockText(now, h24),
            // Tabular digits keep the clock the same width as the minutes change, so nothing shifts.
            style = ts(28, FontWeight.Medium, Ink.strong).copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Box(
            Modifier.size(1.dp, 26.dp).background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White.copy(alpha = if (night) 0.18f else 0.30f),
                    1f to Color.Transparent,
                ),
            ),
        )
        BasicText(dateText(now), style = ts(28, FontWeight.Normal, Ink.sec), maxLines = 1)
    }
}

@Composable
fun StripKey(icon: String, label: String, fill: Boolean = false, current: Boolean = false, onClick: () -> Unit) {
    val accent = LocalPrefs.current.accent
    val color = if (current) accent.mix(Color.White, 0.35f) else Ink.strong
    Box(Modifier.size(84.dp).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, 32.dp, color, fill = fill)
    }
}
