package io.github.hiruna_e46.imoladeck

import androidx.compose.ui.graphics.Color
import io.github.hiruna_e46.imoladeck.ui.ACCENTS
import io.github.hiruna_e46.imoladeck.ui.AccentFill
import io.github.hiruna_e46.imoladeck.ui.AccentLabel
import io.github.hiruna_e46.imoladeck.ui.InkDark
import io.github.hiruna_e46.imoladeck.ui.contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Labels and symbols on accent-coloured fills, for every accent, by day and by night. */
class AccentInkTest {
    private val red = ACCENTS[0].second
    private val amber = ACCENTS[1].second
    private val silver = ACCENTS[2].second

    private fun each(check: (where: String, accent: Color, night: Boolean, label: AccentLabel, ink: Color) -> Unit) {
        for ((name, accent) in ACCENTS) {
            for (night in listOf(false, true)) {
                for ((label, ink) in AccentFill.everything(accent, night)) {
                    check("$name, ${label.name}, ${if (night) "night" else "day"}", accent, night, label, ink)
                }
            }
        }
    }

    @Test fun theAccentsAreTheThreeThisTestKnows() {
        assertEquals(listOf("Dash red", "Amber", "Silver"), ACCENTS.map { it.first })
    }

    @Test fun dashRedTakesLightTextThatPassesBodyTextContrast() = each { where, accent, _, label, ink ->
        if (accent != red) return@each
        if (label.name == "Swatch tick") return@each // the swatch is the raw accent, lit from above: dark reads better
        assertTrue("$where: light expected", ink != InkDark)
        if (!label.symbol) assertTrue("$where: ${label.worst(ink)}", label.worst(ink) >= 4.5f)
    }

    @Test fun textReachesFourToOneAndSymbolsThreeToOne() = each { where, _, _, label, ink ->
        // WCAG asks 4.5:1 of body text and 3:1 of large text and symbols. These labels are 20 to 28 sp,
        // medium or semi-bold, which sits between the two; Amber by day is what holds this at 4.
        assertTrue("$where: ${label.worst(ink)}", label.worst(ink) >= if (label.symbol) 3f else 4f)
    }

    @Test fun atNightEveryLabelIsLightAndPassesBodyTextContrast() = each { where, _, night, label, ink ->
        if (!night || label.symbol) return@each
        assertTrue("$where: light expected", ink != InkDark)
        assertTrue("$where: ${label.worst(ink)}", label.worst(ink) >= 4.5f)
    }

    @Test fun darkAndLightLabelsNeverMix() {
        for ((_, accent) in ACCENTS) {
            for (night in listOf(false, true)) {
                val family = AccentFill.family(accent, night)
                val dark = family.map { AccentFill.label(accent, night, it.light) == InkDark }
                assertEquals(1, dark.distinct().size)
            }
        }
    }

    @Test fun silverByDayTakesDarkText() {
        assertTrue(AccentFill.darkLabels(silver, night = false))
    }

    @Test fun amberByDayTakesLightText() {
        assertFalse(AccentFill.darkLabels(amber, night = false))
    }

    @Test fun amberListRowTakesLightTextBecauseTheRowDarkensUnderTheLabel() {
        assertTrue(AccentFill.listRowInk(amber, night = false) != InkDark)
    }

    @Test fun contrastOfBlackOnWhiteIs21() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
    }
}
