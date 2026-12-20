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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Night
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.bar.BarService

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
 *
 * A third screen follows only if something is still to be switched on: the Home key opening Imola
 * Deck, notification access for the Music card, and the bar in other apps. One card each, side by
 * side, with a switch. Nothing leaves Imola Deck until Done; then Android's own page opens for each
 * switch that is on and needs one, one at a time: the next opens when Imola Deck is back in front.
 */
@Composable
fun ColumnScope.FirstRunScreen(openPages: (List<String>) -> Unit) {
    val p = LocalPrefs.current
    val st = LocalLauncher.current
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var right by remember { mutableStateOf(p.driverRight) }
    var phone by remember { mutableStateOf(p.phoneType) }
    // What step 3 offers: only what isn't on yet. Read once, when the questions open.
    val offer = remember {
        buildList {
            if (!AppRepo.isDefaultHome(ctx)) add(Finish.HOME)
            if (UnitData.musicPossible && !UnitData.musicAccess) add(Finish.MUSIC)
            if (!p.barWanted && !BarService.running) add(Finish.BAR)
        }
    }
    // The Home key and the Music card start on: Imola Deck needs both to work as built. The bar
    // starts off, as it does in Settings.
    val on = remember { mutableStateMapOf(Finish.HOME to true, Finish.MUSIC to true, Finish.BAR to false) }
    val steps = if (offer.isEmpty()) 2 else 3
    val finish = {
        p.firstRunDone = true
        st.screen = Screen.HOME
    }
    // Back steps back; on the first question it does nothing (Skip set-up is the way out).
    BackHandler(enabled = st.screen == Screen.SETUP && st.choosingRole == null) { if (step > 0) step-- }

    // No top strip here: there is nowhere else to go yet. The third screen starts higher, for its cards.
    Spacer(Modifier.height(if (step == 2) 28.dp else 84.dp))
    Column(
        Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.semantics { contentDescription = "Step ${step + 1} of $steps" },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(steps) { i ->
                Box(Modifier.size(10.dp).background(if (i == step) Ink.strong else Color.White.copy(alpha = 0.45f), CircleShape))
            }
        }
        // Room between the dots, the question and the answers, so each reads as its own line (his canvas note, 20 Dec).
        Spacer(Modifier.height(32.dp))
        BasicText(
            when (step) {
                0 -> "Which side is the steering wheel on?"
                1 -> "Which phone do you plug in?"
                else -> "Finish setting up"
            },
            style = ts(40, FontWeight.Medium, Ink.strong),
            maxLines = 1,
        )
        Spacer(Modifier.height(if (step == 2) 56.dp else 60.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            when (step) {
                0 -> {
                    Answer("Left", !right, { right = false }) { Dashboard(wheelOnRight = false, selected = it) }
                    Answer("Right", right, { right = true }) { Dashboard(wheelOnRight = true, selected = it) }
                }

                1 -> {
                    Answer("iPhone", phone == "iphone", { phone = "iphone" }) { PhonePicture(Glyphs.PHONE, it) }
                    Answer("Android", phone == "android", { phone = "android" }) { PhonePicture(Glyphs.PHONE, it) }
                    Answer("Both or not sure", phone == "both", { phone = "both" }) { PhonePicture(Glyphs.PHONES, it) }
                }

                else -> offer.forEach { f -> FinishCard(f, on[f] == true) { on[f] = it } }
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
                .tap(leave) { if (step == 0) finish() else step-- }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step > 0) Glyph(Glyphs.RETURN, 22.dp, Ink.sec, stroke = 2.2f)
            BasicText(leave, style = ts(24, FontWeight.Medium), maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        SetupButton(if (step < steps - 1) "Next" else "Done") {
            when (step) {
                0 -> {
                    p.driverRight = right
                    step = 1
                }

                1 -> {
                    p.phoneType = phone
                    if (steps == 3) step = 2 else finish()
                }

                else -> {
                    finish()
                    val pages = mutableListOf<String>()
                    if (Finish.HOME in offer && on[Finish.HOME] == true) pages.add(PAGE_HOME)
                    if (Finish.MUSIC in offer && on[Finish.MUSIC] == true) pages.add(PAGE_MUSIC)
                    if (Finish.BAR in offer && on[Finish.BAR] == true) {
                        p.barWanted = true
                        // On a unit that lets Imola Deck switch the bar on itself, no page is needed.
                        if (!BarService.enableSelf(ctx)) pages.add(PAGE_BAR)
                    }
                    openPages(pages)
                }
            }
        }
    }
}

/** Android's own pages the first run can open, one at a time (see MainActivity.nextSetupPage). */
const val PAGE_HOME = "home"
const val PAGE_MUSIC = "music"
const val PAGE_BAR = "bar"

/** What the third first-run screen can switch on. */
private enum class Finish(val title: String, val detail: String, val icon: String) {
    HOME("Open with the Home key", "Makes the unit’s Home key bring you back here.", Glyphs.HOME_OUTLINE),
    MUSIC("Show what’s playing", "Shows the song from any music app on Home.", Glyphs.NOTE),
    BAR("Menu bar in other apps", "Back, Home and the clock, over other apps.", Glyphs.CARD),
}

/**
 * One thing to switch on: its picture, its name, one sentence on what it does and a switch at the bottom. The whole card is the
 * touch target, so the switch doesn't have to be hit exactly.
 */
@Composable
private fun RowScope.FinishCard(f: Finish, on: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .weight(1f)
            // Grows if a title wraps (Large text), so the switch is never cut off.
            .heightIn(min = 296.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (on) 0.07f else 0.04f))
            .border(1.dp, Color.White.copy(alpha = if (on) 0.18f else 0.10f), shape)
            .tap("${f.title}, ${if (on) "on" else "off"}", role = Role.Switch) { onChange(!on) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph(f.icon, 64.dp, if (on) Ink.soft else Ink.sec, stroke = 1.4f)
            BasicText(
                f.title,
                style = ts(26, FontWeight.Medium, if (on) Ink.bright else Ink.text).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
            // One sentence under the title: the title alone does not say what it does (his note, 20 Dec).
            BasicText(
                f.detail,
                style = ts(20, color = Ink.sec).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
            Toggle(on, onChange)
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
