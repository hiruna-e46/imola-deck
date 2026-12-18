package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs

/** The phone tile's name on Home, from the first-run question (Settings › Apps › Phone). */
fun phoneTitle(p: Prefs): String = when (p.phoneType) {
    "iphone" -> "Apple CarPlay"
    "android" -> "Android Auto"
    else -> "Phone"
}

/** The same, as it reads inside a sentence: "Open CarPlay at start-up". */
fun phoneShort(p: Prefs): String = when (p.phoneType) {
    "iphone" -> "CarPlay"
    "android" -> "Android Auto"
    else -> "the phone app"
}

fun phoneGlyph(p: Prefs): String = if (p.phoneType == "iphone") Glyphs.CARPLAY else Glyphs.PHONE

/**
 * First run: two questions, one to a screen, asked once and only while parked (MainActivity shows
 * and hides this screen). Each screen is a question and its answers, nothing else to read:
 * explaining every answer makes a busy screen for someone meeting the launcher for the first
 * time. Nothing is saved until Next or Done, so Skip set-up leaves the starting answers alone.
 */
@Composable
fun ColumnScope.FirstRunScreen() {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    var step by remember { mutableIntStateOf(0) }
    var right by remember { mutableStateOf(p.driverRight) }
    var phone by remember { mutableStateOf(p.phoneType) }
    val finish = {
        p.firstRunDone = true
        st.screen = Screen.HOME
    }
    // Back steps back; on the first question it does nothing (Skip set-up is the way out).
    BackHandler(enabled = st.screen == Screen.SETUP && !st.choosingCarplay) { if (step > 0) step = 0 }

    // No top strip here: there is nowhere else to go yet.
    Spacer(Modifier.height(84.dp))
    Column(
        Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.semantics { contentDescription = "Step ${step + 1} of 2" },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(2) { i ->
                Box(Modifier.size(10.dp).background(if (i == step) Ink.strong else Color.White.copy(alpha = 0.45f), CircleShape))
            }
        }
        Spacer(Modifier.height(20.dp))
        BasicText(
            if (step == 0) "Which side is the steering wheel on?" else "Which phone do you plug in?",
            style = ts(40, FontWeight.Medium, Ink.strong),
            maxLines = 1,
        )
        Spacer(Modifier.height(60.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (step == 0) {
                Answer("Left", !right, { right = false }) { Dashboard(wheelOnRight = false, selected = it) }
                Answer("Right", right, { right = true }) { Dashboard(wheelOnRight = true, selected = it) }
            } else {
                Answer("iPhone", phone == "iphone", { phone = "iphone" }) { PhonePicture(Glyphs.PHONE, it) }
                Answer("Android", phone == "android", { phone = "android" }) { PhonePicture(Glyphs.PHONE, it) }
                Answer("Both or not sure", phone == "both", { phone = "both" }) { PhonePicture(Glyphs.PHONES, it) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
        // A flat key, not a button: it leaves the question rather than answering it.
        val leave = if (step == 0) "Skip set-up" else "Back"
        Row(
            Modifier
                .offset(x = (-20).dp)
                .height(76.dp)
                .tap(leave) { if (step == 0) finish() else step = 0 }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step == 1) Glyph(Glyphs.RETURN, 22.dp, Ink.sec, stroke = 2.2f)
            BasicText(leave, style = ts(24, FontWeight.Medium), maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        SetupButton(if (step == 0) "Next" else "Done") {
            if (step == 0) {
                p.driverRight = right
                step = 1
            } else {
                p.phoneType = phone
                finish()
            }
        }
    }
}

/**
 * One answer: the whole tile is the touch target. The chosen one is lighter, with an accent bar
 * along the bottom, a bolder label and a tick, so it is never told apart by colour alone.
 */
@Composable
private fun RowScope.Answer(label: String, selected: Boolean, onSelect: () -> Unit, picture: @Composable (Boolean) -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .weight(1f)
            .height(216.dp)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.08f)))
                } else {
                    SolidColor(Color.White.copy(alpha = 0.04f))
                },
            )
            .drawBehind {
                if (selected) {
                    val bar = 4.dp.toPx()
                    drawRect(accent, Offset(0f, size.height - bar), Size(size.width, bar))
                }
            }
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.22f else 0.10f), shape)
            .tap(if (selected) "$label, selected" else label, role = Role.RadioButton, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            picture(selected)
            BasicText(
                label,
                style = ts(30, if (selected) FontWeight.SemiBold else FontWeight.Medium, if (selected) Ink.bright else Ink.text),
                maxLines = 1,
            )
        }
        if (selected) {
            Glyph(
                Glyphs.CHECK,
                30.dp,
                Ink.bright,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp),
                stroke = 2.4f,
            )
        }
    }
}

@Composable
private fun PhonePicture(glyph: String, selected: Boolean) {
    Glyph(glyph, 100.dp, if (selected) Ink.soft else Ink.sec, stroke = 1.4f)
}

private const val DASH_OUTLINE = "M8 66 Q100 48 192 66 V104 Q100 96 8 104 Z"
private const val DASH_SCREEN = "M86 64 H114 V82 H86 Z"
private const val DASH_SPOKES = "M22 86 H41 M51 86 H70 M46 91 V110"
private const val DASH_ARROW = "M150 24 H56 M72 12 L56 24 L72 36"

/**
 * A dashboard seen from the seats, with the wheel at one end and an arrow pointing to that end.
 * Drawn for the left; the right is the same picture mirrored. Drawn on a 200 x 120 grid.
 */
@Composable
private fun Dashboard(wheelOnRight: Boolean, selected: Boolean) {
    val line = if (selected) Ink.soft else Ink.sec
    val strong = if (selected) Ink.bright else Ink.strong
    val outline = PathCache[DASH_OUTLINE]
    val screen = PathCache[DASH_SCREEN]
    val spokes = PathCache[DASH_SPOKES]
    val arrow = PathCache[DASH_ARROW]
    Canvas(Modifier.size(160.dp, 96.dp)) {
        val k = size.width / 200f
        withTransform({
            if (wheelOnRight) scale(-1f, 1f, pivot = center)
            scale(k, k, pivot = Offset.Zero)
        }) {
            drawPath(outline, line, style = Stroke(3f))
            drawPath(screen, line, style = Stroke(3f))
            drawCircle(strong, 24f, Offset(46f, 86f), style = Stroke(5f))
            drawCircle(strong, 5f, Offset(46f, 86f), style = Stroke(4f))
            drawPath(spokes, strong, style = Stroke(4f))
            drawPath(arrow, strong, style = Stroke(5f))
        }
    }
}

/** The one filled button on the screen: it moves on. 64 dp tall in a 76 dp touch area. */
@Composable
private fun SetupButton(label: String, onClick: () -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val night = Night.on
    val shape = RoundedCornerShape(4.dp)
    val band = AccentFill.sheetButton(accent, night)
    val text = AccentFill.label(accent, night, if (night) Ink.strong else Color.White)
    Box(Modifier.height(76.dp).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .height(64.dp)
                .widthIn(min = 220.dp)
                .background(Brush.verticalGradient(listOf(band.top, band.bottom)), shape)
                .border(1.dp, accent.mix(Color.White, 0.3f).copy(alpha = 0.6f), shape)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = ts(26, FontWeight.SemiBold, text), maxLines = 1)
        }
    }
}
