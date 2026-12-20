package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEdits
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.AppOrder
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Bench

/** Which rows are pinned and which hidden, for the marks and the edit keys. */
@Immutable
class RowMarks(val pins: List<String>, val hidden: Set<String>)

@Composable
fun ColumnScope.AppsScreen() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val layout = AppsLayout.of(p.appsLayout)
    val editing = st.editingApps
    // All apps stays built after it is left: leaving it ends editing.
    LaunchedEffect(st.screen) {
        if (st.screen != Screen.APPS) {
            st.editingApps = false
            st.renaming = null
        }
    }
    // The List has its own header: the dial is the Home button. Cards and Grid keep the usual strip.
    if (layout == AppsLayout.LIST) {
        ListHeader { EditKey() }
    } else {
        TopStrip(Screen.APPS, title = if (editing) "Edit All apps" else "All apps", end = { EditKey() })
    }
    // Pins first, then one app for each driving role, then the rest (AppOrder). Hidden apps only show
    // in the editor, dimmed, where they keep their place.
    val marks = remember(st.apps, p.appPins, p.appHidden) { RowMarks(AppEdits.livePins(p, st.apps), AppEdits.hidden(p)) }
    val arranged = remember(st.apps, p.appNames, p.navPkg, marks, editing) {
        val names = AppEdits.names(p)
        AppOrder.arrange(st.apps.map { it.named(names[it.key]) }, marks.pins, marks.hidden, p.navPkg, showHidden = editing)
    }
    val open: (AppEntry) -> Unit = { app ->
        if (AppRepo.launch(ctx, app.pkg, app.cls)) {
            st.startOpening(app.key, app.label)
        } else {
            // Android refused: most likely the app was removed or updated a moment ago. Say so, and
            // read the list again so the row goes if the app has.
            st.say("${app.label} didn’t open. It may have been removed.")
            st.reloadAsked++
        }
    }
    val area = Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp)
    when {
        layout == AppsLayout.LIST -> AppsList(arranged.all, open, area, marks)

        // Cards and Grid have no room for the keys: while editing they show plain rows.
        editing -> EditList(arranged.all, marks, area)

        layout == AppsLayout.CARDS -> {
            // Up to five tall cards: the pins, then the driving apps. The rest go in the row below.
            val top = (arranged.pinned + arranged.driving).take(5)
            AppsCards(top, arranged.all - top.toSet(), open, area)
        }

        else -> AppsGrid(arranged.all, open, area)
    }
}

/**
 * Edit beside the All apps title, Done while editing. A flat key: it changes the list rather than
 * switching anything on. Parked only, like Settings: while moving it shows a lock and says why.
 */
@Composable
internal fun EditKey() {
    val st = LocalLauncher.current
    val moving = UnitData.moving
    val dim = moving && !st.editingApps
    val (icon, label) = when {
        st.editingApps -> Glyphs.CHECK to "Done"
        moving -> Glyphs.LOCK to "Edit"
        else -> Glyphs.PENCIL to "Edit"
    }
    Row(
        Modifier
            .height(84.dp)
            .tap(if (dim) "Edit, locked while driving" else label) {
                when {
                    st.editingApps -> st.editingApps = false
                    UnitData.moving -> st.say("Stop the car to edit All apps")
                    else -> st.editingApps = true
                }
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val ink = if (dim) Ink.hint else Ink.text
        Glyph(icon, 24.dp, ink, stroke = 2f)
        BasicText(label, style = ts(24, FontWeight.Medium, ink), maxLines = 1)
    }
}

/**
 * The three keys at the end of a row while editing: Pin, Hide, Rename, each 76 dp. A key that is
 * on is drawn bright with an accent bar under it, so its state is never colour alone.
 */
@Composable
internal fun EditKeys(app: AppEntry, pinned: Boolean, hidden: Boolean, pinsFull: Boolean) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        StateKey(Glyphs.PIN, if (pinned) "Unpin ${app.label}" else "Pin ${app.label}", on = pinned, dim = hidden || (pinsFull && !pinned)) {
            when {
                hidden -> st.say("Show ${app.label} first to pin it")
                !AppEdits.togglePin(p, st.apps, app.key) -> st.say("Up to ${AppEdits.MAX_PINS} pinned. Unpin one first.")
            }
        }
        StateKey(if (hidden) Glyphs.EYE_OFF else Glyphs.EYE, if (hidden) "Show ${app.label}" else "Hide ${app.label}", on = hidden) {
            AppEdits.toggleHidden(p, app.key)
        }
        StateKey(Glyphs.PENCIL, "Rename ${app.label}", on = false) { st.renaming = app }
    }
}

@Composable
private fun StateKey(icon: String, label: String, on: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    val accent = LocalPrefs.current.accent
    Box(Modifier.size(76.dp).tap(label, role = Role.Switch, onClick = onClick), contentAlignment = Alignment.Center) {
        Glyph(icon, 30.dp, if (on) Ink.bright else Ink.muted, stroke = 1.9f, modifier = Modifier.alpha(if (dim) 0.45f else 1f))
        if (on) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .size(36.dp, 3.dp)
                    .background(accent, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** A row's "Opening…": a short turning arc and the word, until the app is in front. */
@Composable
internal fun OpeningMark() {
    val accent = LocalPrefs.current.accent
    val spin = rememberInfiniteTransition(label = "opening")
    val angle = spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Read while drawing, so only the arc redraws as it turns.
        Canvas(Modifier.size(26.dp)) {
            val w = 2.5.dp.toPx()
            val inset = w / 2
            val box = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(w))
            drawArc(accent, angle.value - 90f, 90f, false, Offset(inset, inset), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        BasicText("Opening…", style = ts(22, FontWeight.Medium, Ink.strong), maxLines = 1)
    }
}

/** Cards and Grid while editing: plain rows with the same keys as the List. */
@Composable
private fun EditList(apps: List<AppEntry>, marks: RowMarks, modifier: Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(apps, key = { it.key }) { app ->
            val hidden = app.key in marks.hidden
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF2E3136), Color(0xFF1E2024), Color(0x001E2024))),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Row(
                    Modifier.weight(1f).alpha(if (hidden) 0.45f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    AppFace(app, 64.dp)
                    BasicText(app.label, style = ts(28, FontWeight.Medium, Ink.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                EditKeys(app, pinned = app.key in marks.pins, hidden = hidden, pinsFull = marks.pins.size >= AppEdits.MAX_PINS)
            }
        }
    }
}

/**
 * Rename, from the editor. At the top of the screen, because the unit's keyboard comes up below.
 * A blank name, or "Use … again", gives the app back its own name.
 */
@Composable
fun RenameSheet(app: AppEntry) {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    var text by remember(app.key) { mutableStateOf(TextFieldValue(app.label, TextRange(app.label.length))) }
    val save = {
        AppEdits.rename(p, app, text.text)
        st.renaming = null
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).tapGuard().tap("Close") { st.renaming = null }.padding(top = 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        TabbedPanel(
            "Rename ${app.original}",
            Glyphs.PENCIL,
            primary = false,
            solid = true,
            modifier = Modifier.width(640.dp).height(IntrinsicSize.Min).swallowTaps(),
            panelModifier = Modifier.wrapContentHeight(),
            onTitleClick = { st.renaming = null },
        ) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CarField(Glyphs.PENCIL, text, 40, app.original, onDone = save) { text = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (app.label != app.original) {
                        Row(
                            Modifier
                                .height(76.dp)
                                .tap("Use ${app.original} again") {
                                    AppEdits.rename(p, app, app.original)
                                    st.renaming = null
                                }
                                .padding(end = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Glyph(Glyphs.UNDO, 22.dp, Ink.sec, stroke = 2.2f)
                            BasicText("Use “${app.original}” again", style = ts(22, FontWeight.Medium), maxLines = 1)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    SheetButton("Save", primary = true, onClick = save)
                }
            }
        }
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
            // The CarPlay face is in the accent colour, so its symbol turns dark on a light accent.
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
