package io.github.hiruna_e46.imoladeck

import androidx.compose.ui.graphics.toArgb
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import org.junit.Assert.assertEquals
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
    fun theLaunchHistoryKeyIsOneTheHealthLogLeavesOut() {
        assertTrue(Prefs.KEY_APP_LAUNCHES.startsWith("app_launch"))
    }
}
