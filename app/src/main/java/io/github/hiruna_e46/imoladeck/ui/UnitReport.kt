package io.github.hiruna_e46.imoladeck.ui

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.SignalState
import io.github.hiruna_e46.imoladeck.Signals
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Redact
import kotlinx.coroutines.delay

/** Where the details go: written out, so it can be typed on a phone or a computer. No QR code, no link to tap. */
private const val FORM_ADDRESS = "github.com/hiruna-e46/imola-deck › Issues › New issue › My unit"

/**
 * Settings › System › Unit report: what someone needs to fill in the GitHub "My unit" form, with the
 * form's own labels in the form's order (.github/ISSUE_TEMPLATE/unit_report.yml), so each line goes
 * into the box of the same name, typed by hand or as a phone photo of this screen. What the app
 * can't know (the brand, the screen's size in inches, the car) is shown as a quiet "add …".
 *
 * Nothing here names the person or the unit: no serial number, Android ID, Bluetooth or Wi-Fi
 * address, no My car text or photo. Model, firmware and CAN box are the same on every unit of that
 * make and firmware; they still pass through [Redact.text] in case a firmware puts an address in them.
 *
 * Drawn over the whole screen by MainActivity, like This unit. It closes like the other sheets: tap
 * its title or outside it, or press Back. Settings closes it when the car starts moving.
 */
@Composable
fun UnitReportSheet() {
    val p = LocalPrefs.current
    val ctx = LocalContext.current
    // As on This unit: "Not on this unit" is never said in the first minute of a start.
    val settled by produceState(UnitData.runningMs() >= Signals.SETTLE_MS) {
        val left = Signals.SETTLE_MS - UnitData.runningMs()
        if (left > 0) {
            delay(left)
            value = true
        }
    }
    val facts = remember { UnitFacts.read(ctx) }
    val unitRhd = remember { UnitData.unitRightHandDrive() }
    val signals = listOf(
        "Speed" to UnitData.speedSignal(settled),
        "Headlights" to UnitData.lightsSignal(),
        "Phone connection" to UnitData.phoneSignal(settled),
        "Music" to when {
            UnitData.musicAccess -> SignalState.WORKING

            !UnitData.musicPossible -> SignalState.NOT_ON_UNIT

            // Without notification access nothing has been read yet; This unit offers Allow.
            else -> SignalState.NOT_SEEN_YET
        },
    )
    val side = if (p.driverRight) "Right-hand drive" else "Left-hand drive"
    val sideFrom = when (unitRhd) {
        null -> ", the unit doesn’t say"
        p.driverRight -> ", read from the unit"
        else -> ", set by you"
    }

    SheetFrame("Unit report", Glyphs.REPORT, 900, margin = 12.dp) {
        Column(Modifier.fillMaxWidth()) {
            // On a small screen or at Text size › Large the lines scroll and the address stays.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
                ReportLine("Imola Deck version") { Value(AnnotatedString(versionName(ctx))) }
                ReportLine("Car and driver side") { Value(withAdd(side + sideFrom, "add your car")) }
                ReportLine("Screen size and resolution") { Value(withAdd(facts.screen, "add the size in inches")) }
                ReportLine("Head unit") {
                    Value(withAdd("${socName()} · Android ${androidVersion()} (API ${Build.VERSION.SDK_INT})", "add the brand"))
                    if (facts.modelLine.isNotEmpty()) Detail(facts.modelLine)
                    facts.canBox?.let { Detail("CAN box $it") }
                }
                ReportLine("Car signals", note = "since the unit came on", last = true) {
                    SignalState.values().forEach { state ->
                        val names = signals.filter { it.second == state }.map { it.first }
                        if (names.isNotEmpty()) SignalGroup(state, names.joinToString(", "))
                    }
                }
            }
            SendTo()
        }
    }
}

/** What the sheet reads from Android once, as it opens. */
private class UnitFacts(val modelLine: String, val canBox: String?, val screen: String) {
    companion object {
        fun read(ctx: Context): UnitFacts {
            val model = Build.MODEL.orEmpty().trim()
            val firmware = Build.DISPLAY.orEmpty().trim()
            val modelLine = listOfNotNull(
                model.takeIf { it.isNotEmpty() }?.let { "Model $it" },
                firmware.takeIf { it.isNotEmpty() }?.let { "Firmware $it" },
            ).joinToString(" · ")
            return UnitFacts(
                Redact.text(modelLine),
                UnitData.canBoxVersion()?.trim()?.takeIf { it.isNotEmpty() }?.let { Redact.text(it) },
                screenSize(ctx),
            )
        }

        /** The whole panel in pixels, the bars included, longer side first as the form's example has it. */
        private fun screenSize(ctx: Context): String {
            val wm = ctx.getSystemService(WindowManager::class.java) ?: return "?"
            val pt = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(pt)
            return "${maxOf(pt.x, pt.y)} × ${minOf(pt.x, pt.y)}"
        }
    }
}

@Composable
private fun withAdd(value: String, add: String): AnnotatedString = buildAnnotatedString {
    append(value)
    withStyle(SpanStyle(color = Ink.sec, fontWeight = FontWeight.Normal)) { append(" · $add") }
}

/** One of the form's fields: its label on the left, what to write on the right. */
@Composable
private fun ReportLine(label: String, note: String? = null, last: Boolean = false, value: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .drawBehind {
                if (!last) {
                    drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                }
            }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.width(250.dp)) {
            BasicText(label, style = ts(20, color = Ink.sec).copy(lineHeight = (TextScale.scaled(20) + 6f).sp))
            if (note != null) BasicText(note, style = ts(20, color = Ink.faint).copy(lineHeight = (TextScale.scaled(20) + 6f).sp))
        }
        Column(Modifier.weight(1f)) { value() }
    }
}

@Composable
private fun Value(text: AnnotatedString) {
    BasicText(text, style = ts(24, FontWeight.Medium, Ink.strong).copy(lineHeight = (TextScale.scaled(24) + 6f).sp))
}

@Composable
private fun Detail(text: String) {
    BasicText(text, style = ts(20, color = Ink.sec).copy(lineHeight = (TextScale.scaled(20) + 6f).sp))
}

/** The same marks and words as This unit, so a state is never told by colour alone. */
@Composable
private fun SignalGroup(state: SignalState, names: String) {
    val (mark, word) = when (state) {
        SignalState.WORKING -> Glyphs.CHECK to "Working:"
        SignalState.NOT_SEEN_YET -> Glyphs.WAITING to "Not seen yet:"
        SignalState.NOT_ON_UNIT -> Glyphs.DASH to "Not on this unit:"
    }
    val color = if (state == SignalState.WORKING) Ink.strong else Ink.sec
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(mark, 24.dp, color, modifier = Modifier.padding(top = 4.dp), stroke = if (state == SignalState.NOT_SEEN_YET) 2f else 2.4f)
        BasicText(
            buildAnnotatedString {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(word) }
                append("  $names")
            },
            style = ts(24, color = Ink.strong).copy(lineHeight = (TextScale.scaled(24) + 8f).sp),
        )
    }
}

/** Where to send it, written out. */
@Composable
private fun SendTo() {
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
            .background(Color.White.copy(alpha = 0.045f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            "Send it with the My unit form on GitHub",
            style = ts(20, color = Ink.sec).copy(lineHeight = (TextScale.scaled(20) + 6f).sp),
        )
        BasicText(FORM_ADDRESS, style = ts(24, FontWeight.Medium, Ink.bright).copy(lineHeight = (TextScale.scaled(24) + 6f).sp))
        BasicText(
            "Copy the lines by hand or attach a photo of this screen. Nothing here names you or this unit.",
            style = ts(20, color = Ink.sec).copy(lineHeight = (TextScale.scaled(20) + 6f).sp),
        )
    }
}
