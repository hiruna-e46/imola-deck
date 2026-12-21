package io.github.hiruna_e46.imoladeck

import androidx.compose.ui.graphics.toArgb
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsTest {
    @Test
    fun theDefaultAccentIsDashRed() {
        assertEquals(Palette.accentDash.toArgb(), DEFAULT_ACCENT_ARGB)
    }

    @Test
    fun anOldStoreLosesTheRemovedSettingsOnly() {
        val keys = setOf("gloss", "nav_pkg", "app_pins", "app_hidden", "app_names", "accent", "car_line1", Prefs.KEY_APP_LAUNCHES)
        assertEquals(
            setOf("gloss", "nav_pkg", "app_pins", "app_hidden", "app_names"),
            PrefsCleanup.keysToRemove(0, keys),
        )
    }

    @Test
    fun aStoreWithoutThemHasNothingToRemoveButIsStillBroughtUpToDate() {
        assertEquals(emptySet<String>(), PrefsCleanup.keysToRemove(0, setOf("accent")))
    }

    @Test
    fun anUpToDateStoreIsLeftAlone() {
        assertNull(PrefsCleanup.keysToRemove(PrefsCleanup.VERSION, setOf("gloss", "app_pins")))
    }

    @Test
    fun aVersion3StoreLosesTheClockOffAndFullScreenSwitchesOnly() {
        val keys = setOf("clock_bar", "fullscreen", "clock24h", "bar_wanted", "accent")
        assertEquals(setOf("clock_bar", "fullscreen"), PrefsCleanup.keysToRemove(3, keys))
        assertEquals(emptySet<String>(), PrefsCleanup.keysToMove(3, keys))
    }

    @Test
    fun theLaunchHistoryKeyStartsWithAppLaunch() {
        assertTrue(Prefs.KEY_APP_LAUNCHES.startsWith("app_launch"))
    }

    @Test
    fun anOlderStoreMovesTheLaunchHistoryToItsOwnFile() {
        val keys = setOf("accent", "car_line1", Prefs.KEY_APP_LAUNCHES)
        assertEquals(setOf(Prefs.KEY_APP_LAUNCHES), PrefsCleanup.keysToMove(0, keys))
        assertEquals(setOf(Prefs.KEY_APP_LAUNCHES), PrefsCleanup.keysToMove(2, keys))
        assertNotNull(PrefsCleanup.keysToRemove(2, keys))
    }

    @Test
    fun aStoreWithoutHistoryOrUpToDateMovesNothing() {
        assertEquals(emptySet<String>(), PrefsCleanup.keysToMove(2, setOf("accent")))
        assertEquals(emptySet<String>(), PrefsCleanup.keysToMove(PrefsCleanup.VERSION, setOf(Prefs.KEY_APP_LAUNCHES)))
    }

    @Test
    fun theUsageFileIsNotTheSettingsFile() {
        assertNotEquals("imola_deck", Prefs.USAGE_FILE)
    }
}
