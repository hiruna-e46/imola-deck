package io.github.hiruna_e46.imoladeck.ui

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import io.github.hiruna_e46.imoladeck.SignalState
import io.github.hiruna_e46.imoladeck.Signals
import io.github.hiruna_e46.imoladeck.UnitData
import io.github.hiruna_e46.imoladeck.diag.Redact
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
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
 * Drawn by MainActivity over the whole screen under the menu bar, like This unit. It closes like the
 * other sheets: tap its title or outside it, or press Back.
 */
@Composable
fun UnitReportSheet() {
    val st = LocalLauncher.current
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

    val version = remember { versionName(ctx) }

    Sheet("Unit report", Glyphs.REPORT, Dims.sizeSheetL, onClose = { st.sheet = null }, margin = Dims.space12) {
        Column(Modifier.fillMaxWidth()) {
            // On a small screen or at Text size › Large the lines scroll and the address stays.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Dims.sizeMargin)) {
                ReportLine("Imola Deck version") { Value(AnnotatedString(version)) }
                ReportLine("Car and driver side") { Value(withAdd(side + sideFrom, "add your car")) }
                ReportLine("Screen size and resolution") { Value(withAdd(facts.screen, "add the size in inches")) }
                ReportLine("Head unit") {
                    Value(withAdd("${socName()} · Android ${androidVersion()} (API ${Build.VERSION.SDK_INT})", "add the brand"))
                    if (facts.modelLine.isNotEmpty()) Detail(facts.modelLine)
                    facts.canBox?.let { Detail("CAN box $it") }
                }
                ReportLine("Car signals", note = "since the unit came on", last = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(Dims.space8)) {
                        SignalState.values().forEach { state ->
                            val names = signals.filter { it.second == state }.map { it.first }
                            if (names.isNotEmpty()) SignalGroup(state, names.joinToString(", "))
                        }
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
    withStyle(SpanStyle(color = Palette.inkSec, fontWeight = FontWeight.Normal)) { append(" · $add") }
}

private fun labelStyle() = text(TypeScale.body, Palette.inkSec)

private fun noteStyle() = text(TypeScale.body, Palette.inkFaint)

private fun valueStyle() = text(TypeScale.body, Palette.inkStrong, FontWeight.Medium)

private fun detailStyle() = text(TypeScale.body, Palette.inkSec)

private fun namesStyle() = text(TypeScale.body, Palette.inkStrong)

/** One of the form's fields: its label on the left, what to write on the right. */
@Composable
private fun ReportLine(label: String, note: String? = null, last: Boolean = false, value: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dims.infoRowsReportMinH)
            .drawBehind {
                if (!last) {
                    drawLine(Palette.lineDivider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                }
            }
            .padding(vertical = Dims.space9),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dims.space20),
    ) {
        Column(Modifier.width(Dims.infoRowsLabelW)) {
            BasicText(label, style = labelStyle())
            if (note != null) BasicText(note, style = noteStyle())
        }
        Column(Modifier.weight(1f)) { value() }
    }
}

@Composable
private fun Value(words: AnnotatedString) {
    BasicText(words, style = valueStyle())
}

@Composable
private fun Detail(words: String) {
    BasicText(words, style = detailStyle())
}

/** A tag with the same mark and word as This unit, then the signals in that state. */
@Composable
private fun SignalGroup(state: SignalState, names: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dims.space12)) {
        StatusTag(state.toStatus(), state.word())
        BasicText(names, style = namesStyle(), modifier = Modifier.weight(1f))
    }
}

/** Where to send it, written out, on a flat read-only card. */
@Composable
private fun SendTo() {
    InsetCard(Modifier.fillMaxWidth().padding(start = Dims.space16, end = Dims.space16, top = Dims.space8, bottom = Dims.space16)) {
        Column(
            Modifier.padding(start = Dims.space18, end = Dims.space16, top = Dims.space14, bottom = Dims.space14),
            verticalArrangement = Arrangement.spacedBy(Dims.space4),
        ) {
            BasicText("Send it with the My unit form on GitHub", style = labelStyle())
            BasicText(FORM_ADDRESS, style = addressStyle())
            BasicText(
                "Copy the lines by hand or attach a photo of this screen. Nothing here names you or this unit.",
                style = labelStyle(),
            )
        }
    }
}

private fun addressStyle() = text(TypeScale.body, Palette.inkBright, FontWeight.Medium)
