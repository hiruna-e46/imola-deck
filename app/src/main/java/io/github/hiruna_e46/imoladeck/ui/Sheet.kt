package io.github.hiruna_e46.imoladeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

/**
 * A sheet: a dimmed scrim over the whole screen and a centred solid TabbedPanel, [width] wide
 * (`Dims.sizeSheetConfirm` / `sizeSheetM` / `sizeSheetL` / `sizeSheetChooser` / `sizeSheetBarSetup`).
 * A tap on the scrim or on the title tab calls [onClose]; the sheet ignores taps for its first
 * 300 ms (tapGuard), so a second tap meant for the screen before never lands on it.
 *
 * Height: [height], or [heightFraction] of the screen (a sheet with a list in it, which must have
 * one of the two), or left out, as tall as its content. [margin] keeps room clear above and below.
 */
@Composable
fun Sheet(
    title: String,
    glyph: String,
    width: Dp,
    onClose: () -> Unit,
    height: Dp? = null,
    heightFraction: Float? = null,
    margin: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val fits = height == null && heightFraction == null
    val sized = when {
        height != null -> Modifier.height(height)
        heightFraction != null -> Modifier.fillMaxHeight(heightFraction)
        else -> Modifier.height(IntrinsicSize.Min)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.scrimSheet)
            .tapGuard()
            .tap("Close", onClick = onClose)
            .padding(vertical = margin),
        contentAlignment = Alignment.Center,
    ) {
        TabbedPanel(
            title,
            glyph,
            primary = false,
            solid = true,
            modifier = Modifier.width(width).then(sized).swallowTaps(),
            panelModifier = if (fits) Modifier.wrapContentHeight() else Modifier,
            onTitleClick = onClose,
            content = content,
        )
    }
}

/**
 * A question with one answer: [body] above a Cancel key and a PrimaryButton named [action].
 * Cancel and a tap outside call [onDismiss]; the button calls [onConfirm].
 */
@Composable
fun ConfirmSheet(
    title: String,
    body: String,
    action: String,
    onDismiss: () -> Unit,
    glyph: String = Glyphs.SLIDERS,
    onConfirm: () -> Unit,
) {
    Sheet(title, glyph, Dims.sizeSheetConfirm, onClose = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(Dims.space24), verticalArrangement = Arrangement.spacedBy(Dims.space24)) {
            BasicText(body, style = sheetTextStyle())
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dims.space16, Alignment.End),
            ) {
                FlatKey(Glyphs.CLOSE, "Cancel", size = FlatKeySize.Sheet, fit = FlatKeyFit.Paired, onClick = onDismiss)
                PrimaryButton(action, size = ButtonSize.Sheet, onClick = onConfirm)
            }
        }
    }
}

/** A sheet's running text: body 24/30 in ink-text. */
fun sheetTextStyle() = text(TypeScale.body, Palette.inkText)
