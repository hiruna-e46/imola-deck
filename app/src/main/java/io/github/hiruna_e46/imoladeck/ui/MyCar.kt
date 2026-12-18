package io.github.hiruna_e46.imoladeck.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.CarPhoto
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.UnitData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Longest line that still fits the tile at 24 sp without being cut off. */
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
    // The editor needs typing and photo picking, so it only opens when the car is stopped.
    val edit = {
        if (UnitData.moving) {
            Toast.makeText(ctx, "Stop the car to edit My car", Toast.LENGTH_SHORT).show()
        } else {
            st.screen = Screen.CAR
        }
    }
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
        Modifier.weight(1f).fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Glyph(Glyphs.CAR, 96.dp, Ink.muted, stroke = 1.2f)
        BasicText("Add your car", style = ts(26, FontWeight.SemiBold, Ink.text))
        BasicText("Your name, car details and a photo", style = ts(18, color = Ink.sec))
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
    Column(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CarLine(Glyphs.PROFILE, p.carLine1, if (editing) "Your name or handle" else null)
            CarLine(Glyphs.ENGINE, p.carLine2, if (editing) "Model · engine" else null)
        }
        CarPhotoView(
            photo,
            p.carCutout,
            zoom ?: (p.carZoom / 1000f),
            dx ?: (p.carDx / 1000f),
            dy ?: (p.carDy / 1000f),
            Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).then(adjust),
        )
    }
}

@Composable
private fun CarLine(icon: String, text: String, hint: String?) {
    if (text.isBlank() && hint == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(icon, 24.dp, Ink.sec)
        BasicText(
            text.ifBlank { hint ?: "" },
            style = ts(24, color = if (text.isBlank()) Ink.muted else Ink.text),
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
            photo == null -> Glyph(Glyphs.CAR, 110.dp, Ink.muted.copy(alpha = 0.6f), stroke = 1.1f)

            cutout -> Image(
                photo,
                contentDescription = "Your car",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().then(move),
            )

            else -> {
                // A photo with its background is shown in a frame rather than floating.
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.fillMaxSize().clip(shape).border(1.dp, Color(0xFF4A4F57), shape)) {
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

    // What was there when the editor opened, for Undo.
    val start = remember {
        CarPhoto.snapshotForUndo(ctx)
        listOf(p.carLine1, p.carLine2, p.carPhotoRev, p.carCutout, p.carZoom, p.carDx, p.carDy)
    }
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
        delay(300)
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
                val result = CarPhoto.import(ctx, uri)
                busy = false
                if (result == null) {
                    error = "That file couldn't be opened as a photo. Try a JPG or PNG."
                } else {
                    p.carCutout = result.cutout
                    zoom = 1f
                    dx = 0f
                    dy = 0f
                    p.carPhotoRev = p.carPhotoRev + 1
                    changed = true
                }
            }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), onPicked)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onPicked)

    TopStrip(Screen.CAR, title = "My car")
    // The page doesn't move for the on-screen keyboard (adjustNothing), so make room for it here;
    // the focused field then scrolls into view above the keyboard.
    Row(Modifier.weight(1f).fillMaxWidth().imePadding().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        // Live preview: the real tile at its real size.
        TabbedPanel("My car", Glyphs.CAR, primary = false, modifier = Modifier.width(353.dp).fillMaxHeight(), kind = TitleKind.TILE) {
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
            if (busy) {
                BasicText(
                    "Preparing photo…",
                    style = ts(20, color = Ink.text),
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                )
            }
        }
        FramedPanel(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(
                    rememberScrollState(),
                ).padding(start = 26.dp, end = 26.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Heading("Line 1")
                CarField(Glyphs.PROFILE, line1, LINE1_MAX, "Your name, handle or plate", onDone = { focus.clearFocus() }) {
                    line1 = it
                    p.carLine1 = it.text
                    changed = true
                }
                Spacer(Modifier.height(8.dp))
                Heading("Line 2")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) {
                        CarField(Glyphs.ENGINE, line2, LINE2_MAX, "Model · engine, e.g. 330i · M54", onDone = { focus.clearFocus() }) {
                            line2 = it
                            p.carLine2 = it.text
                            changed = true
                        }
                    }
                    // Most head-unit keyboards have no middle dot, so it gets its own key.
                    EditorButton("·", label = "Insert a dot") {
                        if (line2.text.length < LINE2_MAX) {
                            val sel = line2.selection
                            val ins = if (line2.text.isEmpty() || line2.text.endsWith(" ")) "· " else " · "
                            val text = line2.text.replaceRange(sel.start, sel.end, ins).take(LINE2_MAX)
                            line2 = TextFieldValue(text, TextRange((sel.start + ins.length).coerceAtMost(text.length)))
                            p.carLine2 = text
                            changed = true
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Heading("Photo")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditorButton("Choose photo", icon = Glyphs.GALLERY, primary = true) {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    EditorButton("From files or USB", icon = Glyphs.FILES) { filePicker.launch(arrayOf("image/*")) }
                    if (p.carPhotoRev != 0) {
                        EditorButton("Remove", icon = Glyphs.CLOSE) {
                            CarPhoto.remove(ctx)
                            p.carPhotoRev = 0
                            changed = true
                        }
                    }
                }
                error?.let { BasicText(it, style = ts(18, color = LocalPrefs.current.accent.mix(Color.White, 0.35f))) }
                val note = when {
                    p.carPhotoRev == 0 -> "No photo yet. The tile shows an outline of a car."
                    p.carCutout -> "Cut-out photo: shown without a background, with a shadow under it."
                    else -> "Photo with a background: shown in a frame. A cut-out looks best."
                }
                BasicText(note, style = ts(18, color = Ink.sec))
                if (p.carPhotoRev != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BasicText(
                            "Drag or pinch the photo in the preview to adjust it.",
                            style = ts(18, color = Ink.sec),
                            modifier = Modifier.weight(1f),
                        )
                        EditorButton("Reset position") {
                            zoom = 1f
                            dx = 0f
                            dy = 0f
                        }
                    }
                }
                Tip()
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (changed) {
                        EditorButton("Undo changes", icon = Glyphs.UNDO) {
                            CarPhoto.restoreUndo(ctx)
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
                    Spacer(Modifier.weight(1f))
                    EditorButton("Done", primary = true) {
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
            .padding(top = 6.dp)
            .background(Color(0x0FFFFFFF), RoundedCornerShape(6.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(Glyphs.INFO, 22.dp, Ink.sec)
        BasicText(
            "For the best look, use a cut-out of your car. On an iPhone, open the photo, touch and hold the car, " +
                "then tap Share and save it. Copy it to a USB stick, or to this unit, and choose it here.",
            style = ts(18, color = Ink.sec),
        )
    }
}

@Composable
internal fun CarField(icon: String, value: TextFieldValue, max: Int, hint: String, onDone: () -> Unit, onChange: (TextFieldValue) -> Unit) {
    val accent = LocalPrefs.current.accent
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) Typing.active = false } }
    val shape = RoundedCornerShape(6.dp)
    BasicTextField(
        value = value,
        onValueChange = { v -> if (v.text.codePointCount(0, v.text.length) <= max) onChange(v) },
        singleLine = true,
        textStyle = ts(24, color = Ink.strong),
        cursorBrush = SolidColor(accent.mix(Color.White, 0.35f)),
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
                    .height(64.dp)
                    .background(Color(0xFF111215), shape)
                    .border(1.dp, if (focused) accent.mix(Color.White, 0.35f) else Color(0xFF4A4F57), shape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Glyph(icon, 24.dp, Ink.sec)
                Box(Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        BasicText(
                            hint,
                            style = ts(22, color = Ink.muted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                BasicText("${value.text.codePointCount(0, value.text.length)}/$max", style = ts(16, color = Ink.muted))
            }
        },
    )
}

@Composable
private fun EditorButton(text: String, icon: String? = null, primary: Boolean = false, label: String = text, onClick: () -> Unit) {
    val accent = LocalPrefs.current.accent
    val shape = RoundedCornerShape(6.dp)
    val band = AccentFill.editorButton(accent, Night.on)
    val ink = if (primary) AccentFill.label(accent, Night.on, Ink.strong) else Ink.text
    Row(
        Modifier
            .height(64.dp)
            .background(
                if (primary) {
                    Brush.verticalGradient(listOf(band.top, band.bottom))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF34373D), Color(0xFF23262A), Color(0xFF1A1C20)))
                },
                shape,
            )
            .border(1.dp, if (primary) accent.mix(Color.White, 0.3f) else Color(0xFF5A5F67), shape)
            .tap(label, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Glyph(icon, 24.dp, ink)
        BasicText(text, style = ts(if (text.length == 1) 30 else 20, FontWeight.Medium, ink), maxLines = 1)
    }
}
