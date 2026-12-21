package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppRepo
import io.github.hiruna_e46.imoladeck.Prefs
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale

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
 * First run: two questions, one to a screen, asked once (MainActivity shows this screen at the first
 * start, and at the start of a drive until it has been answered). Each screen is a question and its
 * answers, nothing else to read: explaining every answer makes a busy screen for someone meeting the
 * launcher for the first time. Nothing is saved until Next or Done, so Skip set-up leaves the
 * starting answers alone.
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
            // The bar is wanted by default, but Android's switch for it may still be off.
            if (!BarService.running && !BarService.enabledInSettings(ctx)) add(Finish.BAR)
        }
    }
    // All three start on: Imola Deck needs the Home key and the Music card to work as built, and the
    // menu bar in other apps is on by default, as in Settings.
    val on = remember { mutableStateMapOf(Finish.HOME to true, Finish.MUSIC to true, Finish.BAR to true) }
    val steps = if (offer.isEmpty()) 2 else 3
    val finish = {
        p.firstRunDone = true
        st.screen = Screen.HOME
    }
    // Back steps back; on the first question it does nothing (Skip set-up is the way out).
    BackHandler(enabled = st.screen == Screen.SETUP && st.choosingRole == null && !st.quick) { if (step > 0) step-- }

    // No top strip here, only the menu bar above: the questions are centred under it.
    // Centred in the room above the footer; at Large text it scrolls instead of cutting anything
    // off, and the footer with Next stays where it is.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StepDots(steps, step)
            // Room between the dots, the question and the answers, so each reads as its own line (his canvas note, 20 Dec).
            Spacer(Modifier.height(Dims.space32))
            BasicText(
                when (step) {
                    0 -> "Which side is the steering wheel on?"
                    1 -> "Which phone do you plug in?"
                    else -> "Finish setting up"
                },
                style = text(TypeScale.display, Palette.inkStrong, FontWeight.Medium).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
            Spacer(Modifier.height(if (step == 2) FINISH_GAP else Dims.space60))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space20)) {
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
    }
    Row(Modifier.fillMaxWidth().height(Dims.sizeTouch), verticalAlignment = Alignment.CenterVertically) {
        // A flat key, not a button: it leaves the question rather than answering it. Pulled out by its
        // own padding, so its glyph lines up with the screen's margin.
        FlatKey(
            if (step == 0) Glyphs.NEXT else Glyphs.RETURN,
            if (step == 0) "Skip set-up" else "Back",
            Modifier.offset(x = -Dims.space20),
            size = FlatKeySize.Touch,
        ) { if (step == 0) finish() else step-- }
        Spacer(Modifier.weight(1f))
        PrimaryButton(if (step < steps - 1) "Next" else "Done", size = ButtonSize.Page) {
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
                    if (Finish.BAR in offer) {
                        val bar = on[Finish.BAR] == true
                        p.barWanted = bar
                        // On a unit that lets Imola Deck switch the bar on itself, no page is needed.
                        if (bar && !BarService.enableSelf(ctx)) pages.add(PAGE_BAR)
                    }
                    openPages(pages)
                }
            }
        }
    }
}

/**
 * The gap above the third screen's cards: 28, not the 60 of the questions, so the screen fits 600 at
 * Medium under the 48 menu bar: 48 + 10 + 32 + 46 + 28 + 330 + 76 + 28 = 598 (see Dims.sizeFinishCardMinH).
 */
private val FINISH_GAP = Dims.space28

/** The tick in the corner of the chosen answer. No token. */
private val ANSWER_TICK = 30.dp

/** The phone picture on the second question's answers. No token. */
private val PHONE_PICTURE = 100.dp

/** The dashboard picture on the first question's answers, 200 x 120 grid drawn at 160 x 96. No token. */
private val DASHBOARD_W = 160.dp
private val DASHBOARD_H = 96.dp

private val HAIRLINE = 1.dp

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
    val shape = RoundedCornerShape(Dims.radius4)
    Box(
        Modifier
            .weight(1f)
            // Grows if a title wraps (Large text), so the switch is never cut off.
            .heightIn(min = Dims.sizeFinishCardMinH)
            .clip(shape)
            .background(if (on) Palette.cardFillOn else Palette.cardFillOff)
            .border(HAIRLINE, if (on) Palette.cardBorderOn else Palette.cardBorder, shape)
            .tap("${f.title}, ${if (on) "on" else "off"}", role = Role.Switch) { onChange(!on) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = Dims.space16, vertical = Dims.space14),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dims.space8),
        ) {
            Glyph(f.icon, Dims.space64, if (on) Palette.inkSoft else Palette.inkSec, stroke = 1.4f)
            BasicText(
                f.title,
                style = text(TypeScale.title, if (on) Palette.inkBright else Palette.inkText).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
            // One sentence under the title: the title alone does not say what it does (his note, 20 Dec).
            BasicText(
                f.detail,
                style = text(TypeScale.body, Palette.inkSec).copy(textAlign = TextAlign.Center),
                maxLines = 3,
            )
            // The card says on or off itself (its title, read with the state), so the switch shows no word.
            Switch(on, f.title, showWord = false, onChange = onChange)
        }
    }
}

/** The chosen answer's fill, lighter at the top. */
private val AnswerChosen = Brush.verticalGradient(listOf(Palette.answerSelectedTop, Palette.answerSelectedBottom))

/**
 * One answer: the whole tile is the touch target. The chosen one is lighter, with an accent bar
 * along the bottom, a bolder label and a tick, so it is never told apart by colour alone.
 */
@Composable
private fun RowScope.Answer(label: String, selected: Boolean, onSelect: () -> Unit, picture: @Composable (Boolean) -> Unit) {
    val p = LocalPrefs.current
    val accent = p.accent
    val shape = RoundedCornerShape(Dims.radius4)
    Box(
        Modifier
            .weight(1f)
            // Grows if the label wraps (Large text).
            .heightIn(min = Dims.sizeAnswerCardH)
            .clip(shape)
            .then(if (selected) Modifier.background(AnswerChosen) else Modifier.background(Palette.cardFillOff))
            .drawBehind {
                if (selected) {
                    val bar = Dims.space4.toPx()
                    drawRect(accent, Offset(0f, size.height - bar), Size(size.width, bar))
                }
            }
            .border(HAIRLINE, if (selected) Palette.answerSelectedBorder else Palette.cardBorder, shape)
            .tap(if (selected) "$label, selected" else label, role = Role.RadioButton, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(vertical = Dims.space16),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dims.space22),
        ) {
            picture(selected)
            BasicText(
                label,
                style = text(
                    TypeScale.titleL,
                    if (selected) Palette.inkBright else Palette.inkText,
                    if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
        }
        if (selected) {
            Glyph(
                Glyphs.CHECK,
                ANSWER_TICK,
                Palette.inkBright,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = Dims.space16, end = Dims.space16),
                stroke = 2.4f,
            )
        }
    }
}

@Composable
private fun PhonePicture(glyph: String, selected: Boolean) {
    Glyph(glyph, PHONE_PICTURE, if (selected) Palette.inkSoft else Palette.inkSec, stroke = 1.4f)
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
    val line = if (selected) Palette.inkSoft else Palette.inkSec
    val strong = if (selected) Palette.inkBright else Palette.inkStrong
    val outline = PathCache[DASH_OUTLINE]
    val screen = PathCache[DASH_SCREEN]
    val spokes = PathCache[DASH_SPOKES]
    val arrow = PathCache[DASH_ARROW]
    Canvas(Modifier.size(DASHBOARD_W, DASHBOARD_H)) {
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
