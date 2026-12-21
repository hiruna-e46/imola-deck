package io.github.hiruna_e46.imoladeck.ui

import android.annotation.SuppressLint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.CarPhoto
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Alphas
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Durations
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Longest line that still fits the tile at 24 without being cut off. */
private const val LINE1_MAX = 24
private const val LINE2_MAX = 26

fun Prefs.carIsEmpty(): Boolean = carLine1.isBlank() && carLine2.isBlank() && carPhotoRev == 0

/** The saved photo, decoded off the main thread and reloaded only when it changes. */
@Composable
fun rememberCarPhoto(): State<ImageBitmap?> {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val rev = p.carPhotoRev
    return produceState<ImageBitmap?>(null, rev) {
        value = if (rev == 0) null else CarPhoto.load(ctx)?.asImageBitmap()
    }
}

/** The My car tile on Home. Tap opens the car settings app (or the editor until it's set up); hold to edit. */
@Composable
fun RowScope.MyCarTile() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val empty = p.carIsEmpty()
    // The editor opens whenever it is asked for: nothing locks while the car moves.
    val edit = { st.screen = Screen.CAR }
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .tap(
                label = if (empty) "Add your car" else "My car",
                onLongClick = edit,
                longLabel = "Edit My car",
            ) {
                if (empty || !openRole(ctx, p.vehiclePkg, st.apps, "vehicle")) edit()
            },
    ) {
        TabbedPanel("My car", Glyphs.CAR, primary = false, modifier = Modifier.fillMaxSize(), kind = TitleKind.TILE) {
            if (empty) EmptyCar() else MyCarBody(editing = false)
        }
    }
}

@Composable
private fun ColumnScope.EmptyCar() {
    Column(
        Modifier.weight(1f).fillMaxWidth().padding(Dims.space20),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dims.space10, Alignment.CenterVertically),
    ) {
        Glyph(Glyphs.CAR, Dims.myCarTileEmptyGlyph, Palette.inkMuted, stroke = 1.2f)
        BasicText("Add your car", style = text(TypeScale.title, Palette.inkText, FontWeight.SemiBold), maxLines = 1)
        BasicText(
            "Your name, car details and a photo",
            style = text(TypeScale.body, Palette.inkSec).copy(textAlign = TextAlign.Center),
        )
    }
}

/**
 * The tile's content: two lines of text and the photo. In the editor, empty lines show a hint and
 * the photo can be dragged and pinched.
 */
// adjust goes on the photo alone, not on the whole body, so it is not called modifier.
@SuppressLint("ModifierParameter")
@Composable
private fun ColumnScope.MyCarBody(
    editing: Boolean,
    adjust: Modifier = Modifier,
    zoom: Float? = null,
    dx: Float? = null,
    dy: Float? = null,
) {
    val p = LocalPrefs.current
    val photo by rememberCarPhoto()
    Column(
        Modifier.weight(1f).fillMaxWidth().padding(start = Dims.space20, end = Dims.space20, top = Dims.space22, bottom = Dims.space20),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dims.space14)) {
            CarLine(Glyphs.PROFILE, p.carLine1, if (editing) "Your name or handle" else null)
            CarLine(Glyphs.ENGINE, p.carLine2, if (editing) "Model · engine" else null)
        }
        CarPhotoView(
            photo,
            p.carCutout,
            zoom ?: (p.carZoom / 1000f),
            dx ?: (p.carDx / 1000f),
            dy ?: (p.carDy / 1000f),
            Modifier.weight(1f).fillMaxWidth().padding(top = Dims.space8).then(adjust),
        )
    }
}

@Composable
private fun CarLine(icon: String, value: String, hint: String?) {
    if (value.isBlank() && hint == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
        Glyph(icon, Dims.myCarTileLineGlyph, Palette.inkSec)
        BasicText(
            value.ifBlank { hint ?: "" },
            style = text(TypeScale.body, if (value.isBlank()) Palette.inkMuted else Palette.inkText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CarPhotoView(photo: ImageBitmap?, cutout: Boolean, zoom: Float, dx: Float, dy: Float, modifier: Modifier) {
    val move = Modifier.graphicsLayer {
        scaleX = zoom
        scaleY = zoom
        translationX = dx * size.width
        translationY = dy * size.height
    }
    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        when {
            photo == null -> Glyph(
                Glyphs.CAR,
                Dims.myCarTilePhotoGlyph,
                Palette.inkMuted.copy(alpha = Alphas.myCarTilePhotoGlyphOpacity),
                stroke = 1.1f,
            )

            cutout -> Image(
                photo,
                contentDescription = "Your car",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().then(move),
            )

            else -> {
                // A photo with its background is shown in a frame rather than floating.
                val shape = RoundedCornerShape(Dims.radius6)
                Box(Modifier.fillMaxSize().clip(shape).border(HAIRLINE, Palette.fieldBorder, shape)) {
                    Image(
                        photo,
                        contentDescription = "Your car",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(move),
                    )
                }
            }
        }
    }
}

/**
 * Lays the content out at [size] and, if there is less height than that, scales it down from the
 * top-left corner to fit. The scale is in the layer, so nothing is measured twice or recomposed, and
 * touches inside arrive in the unscaled tile's own coordinates.
 */
private fun Modifier.scaledToFit(size: DpSize): Modifier = layout { m, c ->
    val w = size.width.roundToPx()
    val h = size.height.roundToPx()
    val placeable = m.measure(Constraints.fixed(w, h))
    val k = if (c.hasBoundedHeight && c.maxHeight < h) c.maxHeight / h.toFloat() else 1f
    layout(c.constrainWidth((w * k).roundToInt()), c.constrainHeight((h * k).roundToInt())) {
        placeable.placeWithLayer(0, 0) {
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** The 1 dp outline of the photo frame and the text field. */
private val HAIRLINE = 1.dp

/** The INFO glyph at the start of the tip. */
private val TIP_GLYPH = 22.dp

/**
 * Edit the My car tile: two lines of text and a photo, with a live preview of the real tile.
 * Everything saves as you go; "Undo changes" puts back what was there when the editor opened.
 */
@Composable
fun ColumnScope.CarEditor() {
    val st = LocalLauncher.current
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    // What was there when the editor opened, for Undo. The photo file is copied aside off the main
    // thread; the lock keeps a new photo, Remove and Undo from touching the files before that copy is
    // done, and from running over each other. Each of those runs to the end even if the editor closes
    // part way (NonCancellable), so the files and the settings never disagree.
    val start = remember { listOf(p.carLine1, p.carLine2, p.carPhotoRev, p.carCutout, p.carZoom, p.carDx, p.carDy) }
    val files = remember { Mutex() }
    LaunchedEffect(Unit) { files.withLock { withContext(Dispatchers.IO) { CarPhoto.snapshotForUndo(ctx) } } }
    var line1 by remember { mutableStateOf(TextFieldValue(p.carLine1, TextRange(p.carLine1.length))) }
    var line2 by remember { mutableStateOf(TextFieldValue(p.carLine2, TextRange(p.carLine2.length))) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var changed by remember { mutableStateOf(false) }

    // Photo position, live while dragging; saved shortly after the finger stops.
    var zoom by remember { mutableFloatStateOf(p.carZoom / 1000f) }
    var dx by remember { mutableFloatStateOf(p.carDx / 1000f) }
    var dy by remember { mutableFloatStateOf(p.carDy / 1000f) }
    LaunchedEffect(zoom, dx, dy) {
        delay(Durations.durationMedium2.toLong())
        val z = (zoom * 1000).toInt()
        val x = (dx * 1000).toInt()
        val y = (dy * 1000).toInt()
        if (z != p.carZoom || x != p.carDx || y != p.carDy) {
            p.carZoom = z
            p.carDx = x
            p.carDy = y
            changed = true
        }
    }

    val onPicked: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            busy = true
            error = null
            scope.launch {
                withContext(NonCancellable) {
                    val result = files.withLock { CarPhoto.import(ctx, uri) }
                    busy = false
                    if (result == null) {
                        error = "That file couldn’t be opened as a photo. Try a JPG or PNG."
                    } else {
                        p.carCutout = result.cutout
                        // Saved here too, not only by the wait above, in case the editor closes now.
                        p.carZoom = 1000
                        p.carDx = 0
                        p.carDy = 0
                        zoom = 1f
                        dx = 0f
                        dy = 0f
                        p.carPhotoRev = p.carPhotoRev + 1
                        changed = true
                    }
                }
            }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), onPicked)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onPicked)

    TopStrip("My car")
    // The page doesn't move for the on-screen keyboard (adjustNothing), so make room for it here;
    // the focused field then scrolls into view above the keyboard.
    Row(
        Modifier.weight(1f).fillMaxWidth().imePadding().padding(top = Dims.space10),
        horizontalArrangement = Arrangement.spacedBy(Dims.space24),
    ) {
        // Live preview: the real tile, laid out at Home's size and drawn smaller to fit, so the photo
        // is cropped exactly as on Home.
        val tile = homeTileSize()
        Box {
            TabbedPanel("My car", Glyphs.CAR, primary = false, modifier = Modifier.scaledToFit(tile), kind = TitleKind.TILE) {
                MyCarBody(
                    editing = true,
                    zoom = zoom,
                    dx = dx,
                    dy = dy,
                    adjust = Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(0.5f, 3f)
                            dx = (dx + pan.x / size.width).coerceIn(-0.6f, 0.6f)
                            dy = (dy + pan.y / size.height).coerceIn(-0.6f, 0.6f)
                        }
                    },
                )
            }
            // Outside the scaled tile, so it stays at full text size.
            if (busy) {
                BasicText(
                    "Preparing photo…",
                    style = text(TypeScale.body, Palette.inkSec),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Dims.space16),
                )
            }
        }
        FramedPanel(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = Dims.space26, end = Dims.space26, top = Dims.space10, bottom = Dims.space16),
                verticalArrangement = Arrangement.spacedBy(Dims.space6),
            ) {
                SectionHeading("Line 1")
                CarField(Glyphs.PROFILE, line1, LINE1_MAX, "Your name, handle or plate", onDone = { focus.clearFocus() }) {
                    line1 = it
                    p.carLine1 = it.text
                    changed = true
                }
                Spacer(Modifier.height(Dims.space8))
                SectionHeading("Line 2")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
                    Box(Modifier.weight(1f)) {
                        CarField(Glyphs.ENGINE, line2, LINE2_MAX, "Model · engine, e.g. 330i · M54", onDone = { focus.clearFocus() }) {
                            line2 = it
                            p.carLine2 = it.text
                            changed = true
                        }
                    }
                    // Most head-unit keyboards have no middle dot, so it gets its own key.
                    FlatKey("", "Dot", size = FlatKeySize.Page, dot = true, a11y = "Insert a dot") {
                        if (line2.text.length < LINE2_MAX) {
                            val sel = line2.selection
                            val ins = if (line2.text.isEmpty() || line2.text.endsWith(" ")) "· " else " · "
                            val next = line2.text.replaceRange(sel.start, sel.end, ins).take(LINE2_MAX)
                            line2 = TextFieldValue(next, TextRange((sel.start + ins.length).coerceAtMost(next.length)))
                            p.carLine2 = next
                            changed = true
                        }
                    }
                }
                Spacer(Modifier.height(Dims.space8))
                SectionHeading("Photo")
                // A secondary button picks the photo (Done is the one primary); the other ways and
                // Remove sit on the line below, so the row never runs out of room at Large text.
                SecondaryButton("Choose photo", size = ButtonSize.Page, glyph = Glyphs.GALLERY) {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
                    FlatKey(Glyphs.FILES, "From files or USB", size = FlatKeySize.Page) { filePicker.launch(arrayOf("image/*")) }
                    if (p.carPhotoRev != 0) {
                        FlatKey(Glyphs.BIN, "Remove", size = FlatKeySize.Page) {
                            scope.launch {
                                withContext(NonCancellable) {
                                    files.withLock { withContext(Dispatchers.IO) { CarPhoto.remove(ctx) } }
                                    p.carPhotoRev = 0
                                    changed = true
                                }
                            }
                        }
                    }
                }
                // A problem in the waiting amber, never red (and never the accent, which reads as a control).
                error?.let { BasicText(it, style = text(TypeScale.body, Palette.statusWait)) }
                val note = when {
                    p.carPhotoRev == 0 -> "No photo yet. The tile shows an outline of a car."
                    p.carCutout -> "Cut-out photo: shown without a background, with a shadow under it."
                    else -> "Photo with a background: shown in a frame. A cut-out looks best."
                }
                BasicText(note, style = text(TypeScale.body, Palette.inkSec))
                if (p.carPhotoRev != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
                        BasicText(
                            "Drag or pinch the photo in the preview to adjust it.",
                            style = text(TypeScale.body, Palette.inkSec),
                            modifier = Modifier.weight(1f),
                        )
                        FlatKey(Glyphs.UNDO, "Reset position", size = FlatKeySize.Page) {
                            zoom = 1f
                            dx = 0f
                            dy = 0f
                        }
                    }
                }
                Tip()
                Spacer(Modifier.height(Dims.space10))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
                    if (changed) {
                        FlatKey(Glyphs.UNDO, "Undo changes", size = FlatKeySize.Page) {
                            scope.launch {
                                withContext(NonCancellable) {
                                    files.withLock { withContext(Dispatchers.IO) { CarPhoto.restoreUndo(ctx) } }
                                    p.carLine1 = start[0] as String
                                    p.carLine2 = start[1] as String
                                    p.carCutout = start[3] as Boolean
                                    p.carZoom = start[4] as Int
                                    p.carDx = start[5] as Int
                                    p.carDy = start[6] as Int
                                    // A new number so the tile reloads the restored file.
                                    p.carPhotoRev = if (start[2] as Int == 0) 0 else p.carPhotoRev + 1
                                    line1 = TextFieldValue(p.carLine1, TextRange(p.carLine1.length))
                                    line2 = TextFieldValue(p.carLine2, TextRange(p.carLine2.length))
                                    zoom = p.carZoom / 1000f
                                    dx = p.carDx / 1000f
                                    dy = p.carDy / 1000f
                                    changed = false
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    PrimaryButton("Done", size = ButtonSize.Page, glyph = Glyphs.CHECK) {
                        focus.clearFocus()
                        st.screen = Screen.HOME
                    }
                }
            }
        }
    }
}

@Composable
private fun Tip() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = Dims.space6)
            .background(Palette.tipFill, RoundedCornerShape(Dims.radius6))
            .padding(Dims.space14),
        horizontalArrangement = Arrangement.spacedBy(Dims.space12),
    ) {
        Glyph(Glyphs.INFO, TIP_GLYPH, Palette.inkSec)
        BasicText(
            "For the best look, use a cut-out of your car. On an iPhone, open the photo, touch and hold the car, " +
                "then tap Share and save it. Copy it to a USB stick, or to this unit, and choose it here.",
            style = text(TypeScale.body, Palette.inkSec),
        )
    }
}

/**
 * One line of the My car editor (the design system's TextField): a 64 tall field with its glyph,
 * the hint while empty, and a count of what is left. The border turns accent-tint while typing.
 */
@Composable
internal fun CarField(icon: String, value: TextFieldValue, max: Int, hint: String, onDone: () -> Unit, onChange: (TextFieldValue) -> Unit) {
    val tint = AccentPalette.accentTint(LocalPrefs.current.accent, Night.on)
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) Typing.active = false } }
    val shape = RoundedCornerShape(Dims.radius6)
    BasicTextField(
        value = value,
        onValueChange = { v -> if (v.text.codePointCount(0, v.text.length) <= max) onChange(v) },
        singleLine = true,
        textStyle = text(TypeScale.body, Palette.inkStrong),
        cursorBrush = SolidColor(tint),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            focused = it.isFocused
            Typing.active = it.isFocused
        },
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(Dims.sizeButtonLarge)
                    .background(Palette.surfaceField, shape)
                    .border(HAIRLINE, if (focused) tint else Palette.fieldBorder, shape)
                    .padding(horizontal = Dims.space16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dims.space12),
            ) {
                Glyph(icon, Dims.myCarTileLineGlyph, Palette.inkSec)
                Box(Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        BasicText(
                            hint,
                            style = text(TypeScale.body, Palette.inkMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                BasicText(
                    "${value.text.codePointCount(0, value.text.length)}/$max",
                    style = text(TypeScale.body, Palette.inkMuted, tabular = true),
                    maxLines = 1,
                )
            }
        },
    )
}
