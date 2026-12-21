package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.ui.theme.AccentFill
import io.github.hiruna_e46.imoladeck.ui.theme.AccentPalette
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

// ---- AppFace ----

/** The shadowed top edge inside the face. */
private val RECESS_EDGE = 2.dp

/** The lit bottom lip inside the face, and the outline outside it. */
private val RECESS_LIP = 1.dp
private val OUTLINE = 1.dp

/** How far the phone face's top is darkened toward appface-phone-shade, and its bottom lit toward the face top. */
private const val PHONE_TOP_SHADE = 0.25f
private const val PHONE_BOTTOM_LIGHT = 0.70f

/** The neutral face: well-2 at the top to well-1 at the bottom. One brush for every face. */
private val NeutralFill = Brush.verticalGradient(listOf(Palette.well2, Palette.well1))

/** The recess shade over the top 30% of every face. */
private val RecessShade = Brush.verticalGradient(0f to Palette.appfaceRecessShade, 0.30f to Color.Transparent)

/**
 * The phone face's fill for one accent, kept for the next face. A brush without fixed ends sizes
 * itself to each face, so every face on a screen shares one (and one shader at one size). The
 * accent changes only in Settings. Main thread only, like [PathCache].
 */
private object PhoneFill {
    private var accent = Color.Unspecified
    private var brush: Brush = NeutralFill

    operator fun get(a: Color): Brush {
        if (a != accent) {
            val flat = AccentPalette.accentFaceFlat(a, night = false)
            val top = AccentPalette.accentFaceTop(a, night = false)
            brush = Brush.verticalGradient(
                0f to lerp(flat, Palette.appfacePhoneShade, PHONE_TOP_SHADE),
                AccentFill.FACE_FLAT to flat,
                1f to lerp(flat, top, PHONE_BOTTOM_LIGHT),
            )
            accent = a
        }
        return brush
    }
}

/**
 * One icon style for every app: a rounded square recessed into the panel, lit from above (a fill
 * from well-2 to well-1, a shade over the top 30%, a shadowed top edge, a lit bottom lip and a
 * muted outline) with a light symbol. Apps we recognise get our own symbol; the phone app alone
 * (role "carplay") has an accent face with an accent outline. Other apps show their own icon,
 * a little smaller, on the same face. Drawn with lines and gradients, no clip, path, blur or layer.
 */
@Composable
fun AppFace(app: AppEntry, dim: Dp) {
    val accent = LocalPrefs.current.accent
    val night = Night.on
    val face = app.face
    val phone = app.role == "carplay"
    val fill = if (phone) PhoneFill[accent] else NeutralFill
    val outline = if (phone) AccentPalette.appfaceOutlineAccent(accent, night) else Palette.appfaceOutline
    Box(
        Modifier
            .size(dim)
            .drawWithCache {
                val r = CornerRadius(size.width * Dims.radiusAppfaceFraction)
                val edge = RECESS_EDGE.toPx()
                val lip = RECESS_LIP.toPx()
                val ow = OUTLINE.toPx()
                val rim = Stroke(ow)
                val half = ow / 2f
                onDrawBehind {
                    drawRoundRect(fill, cornerRadius = r)
                    drawRoundRect(RecessShade, cornerRadius = r)
                    drawLine(Palette.appfaceRecessEdge, Offset(r.x, edge / 2f), Offset(size.width - r.x, edge / 2f), edge)
                    drawLine(
                        Palette.appfaceRecessLip,
                        Offset(r.x, size.height - lip / 2f),
                        Offset(size.width - r.x, size.height - lip / 2f),
                        lip,
                    )
                    // Outside the face: centred half a stroke beyond its edge.
                    drawRoundRect(
                        outline,
                        topLeft = Offset(-half, -half),
                        size = Size(size.width + ow, size.height + ow),
                        cornerRadius = CornerRadius(r.x + half),
                        style = rim,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val symbol = dim * (Dims.appfaceSymbol / Dims.sizeAppface)
        if (face != null) {
            // The phone face is in the accent colour, so its symbol turns dark on a light accent.
            Glyph(face.glyph, symbol, if (phone) AccentFill.faceInk(accent) else Palette.inkFace)
        } else {
            val icon = app.icon
            if (icon != null) {
                Image(icon, contentDescription = null, modifier = Modifier.size(dim * (Dims.appfaceIcon / Dims.sizeAppface)))
            } else {
                Glyph(Glyphs.APPS, symbol, Palette.inkFace)
            }
        }
    }
}

// ---- AppChooser ----

/** Which app chooser: the Home tile's role chooser (640 x 470, with an intro) or the Settings › Apps picker (560 x 96%). */
enum class ChooserKind { Role, Picker }

/** The picker's share of the screen's height. */
private const val PICKER_HEIGHT = 0.96f

/**
 * One app chooser for both jobs: a sheet listing [apps], each row an AppFace, the app's name and a
 * chevron, no dividers. [intro] is a line of explanation above the list. A tap on a row calls
 * [onPick]; a tap outside or on the title calls [onDismiss]. [kind] sets the size.
 */
@Composable
fun AppChooser(
    title: String,
    glyph: String,
    apps: List<AppEntry>,
    kind: ChooserKind,
    intro: String? = null,
    onDismiss: () -> Unit,
    onPick: (AppEntry) -> Unit,
) {
    val role = kind == ChooserKind.Role
    Sheet(
        title,
        glyph,
        width = if (role) Dims.sizeSheetChooser else Dims.sizeAppChooserPickerW,
        onClose = onDismiss,
        height = if (role) Dims.sizeAppChooserRoleH else null,
        heightFraction = if (role) null else PICKER_HEIGHT,
    ) {
        if (intro != null) {
            BasicText(
                intro,
                style = text(TypeScale.body, Palette.inkSec),
                modifier = Modifier.padding(start = Dims.space22, end = Dims.space22, top = Dims.space18, bottom = Dims.space10),
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(apps, key = { it.key }) { app -> ChooserRow(app) { onPick(app) } }
        }
    }
}

@Composable
private fun ChooserRow(app: AppEntry, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dims.sizeTouch)
            .tap(app.label, onClick = onClick)
            .padding(horizontal = Dims.space22),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space18),
    ) {
        AppFace(app, Dims.sizeAppfaceS)
        BasicText(
            app.label,
            style = text(TypeScale.title, Palette.inkText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Glyph(Glyphs.CHEVRON, Dims.appChooserChevron, Palette.inkMuted, stroke = 2f)
    }
}
