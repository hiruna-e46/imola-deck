package io.github.hiruna_e46.imoladeck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppEditsTest {
    private fun app(label: String, role: String? = null, rank: Int = Int.MAX_VALUE, pkg: String = label.lowercase()) =
        AppEntry(label, pkg, "$pkg.Main", null, null, role, rank)

    private val carplay = app("CPLink", "carplay", 0)
    private val radio = app("Radio", "radio", 100)
    private val music = app("Music", "music", 300)
    private val bt = app("Bluetooth", "bluetooth", 200)
    private val maps = app("Maps", "nav", 1100)
    private val files = app("Files")
    private val video = app("Video")
    private val apps = listOf(carplay, radio, bt, music, maps, files, video)

    private fun labels(list: List<AppEntry>) = list.map { it.label }

    @Test
    fun withNoEditsTheDrivingAppsComeFirstWithNavigationAfterThePhone() {
        val a = AppOrder.arrange(apps, emptyList(), emptySet(), "", showHidden = false)
        assertEquals(listOf("CPLink", "Maps", "Radio", "Music", "Bluetooth", "Files", "Video"), labels(a.all))
    }

    @Test
    fun pinsComeFirstInTheOrderTheyWerePinnedAndLeaveTheDrivingGroup() {
        val a = AppOrder.arrange(apps, listOf(video.key, radio.key), emptySet(), "", showHidden = false)
        assertEquals(listOf("Video", "Radio"), labels(a.pinned))
        assertEquals(listOf("CPLink", "Maps", "Music", "Bluetooth"), labels(a.driving))
        assertEquals(listOf("Files"), labels(a.rest))
    }

    @Test
    fun hiddenAppsLeaveTheListButKeepTheirPlaceInTheEditor() {
        val hidden = setOf(files.key, radio.key)
        assertEquals(
            listOf("CPLink", "Maps", "Music", "Bluetooth", "Video"),
            labels(AppOrder.arrange(apps, emptyList(), hidden, "", showHidden = false).all),
        )
        assertEquals(
            listOf("CPLink", "Maps", "Radio", "Music", "Bluetooth", "Files", "Video"),
            labels(AppOrder.arrange(apps, emptyList(), hidden, "", showHidden = true).all),
        )
    }

    @Test
    fun aChosenNavigationAppTakesTheNavigationPlace() {
        val a = AppOrder.arrange(apps, emptyList(), emptySet(), files.pkg, showHidden = false)
        assertEquals(listOf("CPLink", "Files", "Radio", "Music", "Bluetooth"), labels(a.driving))
        assertEquals(listOf("Maps", "Video"), labels(a.rest))
    }

    @Test
    fun aPinForAnAppThatIsGoneIsLeftOut() {
        val a = AppOrder.arrange(apps, listOf("gone/gone.Main", video.key), emptySet(), "", showHidden = false)
        assertEquals(listOf("Video"), labels(a.pinned))
    }

    @Test
    fun aFifthPinIsRefusedAndUnpinningFreesAPlace() {
        val four = listOf("a", "b", "c", "d")
        assertNull(AppEdits.togglePin(four, "e"))
        assertEquals(listOf("a", "c", "d"), AppEdits.togglePin(four, "b"))
        assertEquals(listOf("a", "b"), AppEdits.togglePin(listOf("a"), "b"))
    }

    @Test
    fun namesSurviveARoundTripAndStayOnOneLine() {
        val names = mapOf("a/a.Main" to "CarPlay", "b/b.Main" to "My\tradio\nnow")
        val back = AppEdits.names(AppEdits.joinNames(names))
        assertEquals("CarPlay", back["a/a.Main"])
        assertEquals("My radio now", back["b/b.Main"])
        assertEquals(40, AppEdits.cleanName("x".repeat(60)).length)
    }

    @Test
    fun aRenamedAppKeepsItsOwnName() {
        val renamed = carplay.named("CarPlay")
        assertEquals("CarPlay", renamed.label)
        assertEquals("CPLink", renamed.original)
        assertEquals(carplay.key, renamed.key)
        assertEquals(carplay, carplay.named(null))
    }
}
