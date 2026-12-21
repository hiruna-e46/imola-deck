package io.github.hiruna_e46.imoladeck

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUsageTest {
    private fun app(label: String, role: String? = null, rank: Int = Int.MAX_VALUE, pkg: String = label.lowercase().replace(" ", "")) =
        AppEntry(label, pkg, "$pkg.Main", null, null, role, rank)

    private val carplay = app("CPLink", "carplay", 0)
    private val otherPhone = app("Phone Link", "carplay", 3)
    private val radio = app("Radio", "radio", 100)
    private val fmPlus = app("FM Plus", "radio", 102)
    private val bt = app("Bluetooth", "bluetooth", 200)
    private val music = app("Music", "music", 300)
    private val maps = app("Maps", "nav", 1100)
    private val files = app("Files")
    private val video = app("Video")
    private val spotify = app("Spotify")
    private val waze = app("Waze")
    private val apps = listOf(carplay, otherPhone, radio, fmPlus, bt, music, maps, files, video, spotify, waze)

    private val day = 24L * 60 * 60 * 1000
    private val hour = 60L * 60 * 1000

    /** A time well after the clock floor: 20 Dec 2026, 12:00 UTC. */
    private val now = AppUsage.CLOCK_FLOOR + 19 * day + 12 * hour

    private fun labels(list: List<AppEntry>) = list.map { it.label }

    private fun history(vararg launches: Pair<AppEntry, Long>) = launches.joinToString("\n") { "${it.first.key}\t${it.second}" }

    private fun opened(app: AppEntry, times: Int, at: Long) = Array(times) { app to at }

    // ---- Ranking

    @Test
    fun theMostOpenedComeFirst() {
        val raw = history(
            *opened(video, 3, now - day),
            *opened(spotify, 5, now - 2 * day),
            *opened(files, 1, now - hour),
            *opened(waze, 4, now - 3 * day),
            *opened(music, 2, now - 4 * day),
            *opened(bt, 1, now - 5 * day),
        )
        assertEquals(listOf("Spotify", "Waze", "Video", "Music", "Files"), labels(AppUsage.topFive(apps, raw, now)))
    }

    @Test
    fun tiesGoToTheMostRecent() {
        val raw = history(
            video to now - 3 * day,
            files to now - day,
            spotify to now - 2 * day,
            video to now - 10 * day,
            files to now - 11 * day,
            spotify to now - 12 * day,
        )
        assertEquals(listOf("Files", "Spotify", "Video"), labels(AppUsage.topFive(apps, raw, now)).take(3))
    }

    @Test
    fun theRecordedOrderDoesNotMatterOnlyTheTimes() {
        val a = history(files to now - day, video to now - 2 * day)
        val b = history(video to now - 2 * day, files to now - day)
        assertEquals(labels(AppUsage.topFive(apps, a, now)), labels(AppUsage.topFive(apps, b, now)))
    }

    @Test
    fun atMostFiveAndEachOnce() {
        val raw = history(*apps.map { it to now - hour }.toTypedArray(), *apps.map { it to now - 2 * hour }.toTypedArray())
        val top = AppUsage.topFive(apps, raw, now)
        assertEquals(5, top.size)
        assertEquals(5, top.map { it.key }.toSet().size)
    }

    @Test
    fun appsThatAreNoLongerInstalledAreLeftOut() {
        val gone = app("Gone")
        val raw = history(*opened(gone, 9, now - hour), video to now - day)
        val top = AppUsage.topFive(apps, raw, now)
        assertTrue(top.none { it.key == gone.key })
        assertEquals("Video", top.first().label)
    }

    // ---- The 30-day window

    @Test
    fun aLaunchJustInsideThirtyDaysCountsAndOneJustOutsideDoesNot() {
        val raw = history(
            files to now - (29 * day + 23 * hour),
            video to now - (30 * day + hour),
            video to now - (30 * day + 2 * hour),
        )
        val use = AppUsage.counts(raw, now)
        assertEquals(1, use[files.key]?.count)
        assertNull(use[video.key])
    }

    @Test
    fun recordingDropsLaunchesOlderThanTheWindow() {
        val raw = history(video to now - 31 * day, files to now - 2 * day)
        val after = AppUsage.parse(AppUsage.record(raw, spotify.key, now))
        assertEquals(listOf(files.key, spotify.key), after.map { it.key })
        assertEquals(now, after.last().at)
    }

    @Test
    fun recordingKeepsAtMostFiveHundredLaunchesTheNewest() {
        var raw = ""
        for (i in 0 until AppUsage.MAX_LINES + 20) raw = AppUsage.record(raw, if (i < 20) video.key else files.key, now - 1000L + i)
        val kept = AppUsage.parse(raw)
        assertEquals(AppUsage.MAX_LINES, kept.size)
        assertTrue(kept.all { it.key == files.key })
        assertEquals(now - 1000L + AppUsage.MAX_LINES + 19, kept.last().at)
    }

    @Test
    fun badLinesAreSkipped() {
        val raw = "${video.key}\tnot a time\n\n\t123\n${files.key}\n${spotify.key}\t-5\n${music.key}\t${now - hour}"
        assertEquals(listOf(music.key), AppUsage.parse(raw).map { it.key })
        assertEquals(setOf(music.key), AppUsage.counts(raw, now).keys)
    }

    @Test
    fun aKeyWithATabOrLineBreakIsNotRecorded() {
        val raw = history(files to now - hour)
        assertEquals(raw, AppUsage.record(raw, "a\tb", now))
        assertEquals(raw, AppUsage.record(raw, "a\nb", now))
        assertEquals(raw, AppUsage.record(raw, "", now))
    }

    // ---- A wrong or jumping clock

    @Test
    fun aClockSetBackDoesNotWipeTheHistory() {
        // Launches made at the right time; then the clock goes back two months (still after the floor).
        val later = now + 100 * day
        val raw = history(*opened(video, 4, later - day), *opened(files, 2, later - 2 * day))
        val back = later - 60 * day
        val recorded = AppUsage.record(raw, spotify.key, back)
        // Nothing was dropped: the launches "in the future" stay.
        assertEquals(7, AppUsage.parse(recorded).size)
        // While the clock is wrong they are not counted (only the new one is)…
        assertEquals(setOf(spotify.key), AppUsage.counts(recorded, back).keys)
        // …and once it is right again they count as before.
        val use = AppUsage.counts(recorded, later)
        assertEquals(4, use[video.key]?.count)
        assertEquals(2, use[files.key]?.count)
    }

    @Test
    fun aClockThatJumpsAheadDoesNotWipeTheHistory() {
        // The clock jumps a year ahead (a bad network or GPS time), a launch is made, then it is put right.
        val raw = history(*opened(video, 4, now - day), *opened(files, 2, now - 2 * day), waze to now - 40 * day)
        val ahead = now + 365 * day
        val recorded = AppUsage.record(raw, spotify.key, ahead)
        // The last 30 days before the newest launch stay; the one already out of the window goes.
        assertEquals(7, AppUsage.parse(recorded).size)
        assertTrue(AppUsage.parse(recorded).none { it.key == waze.key })
        // Back to the right time: they count as before, and the launch stamped a year ahead does not.
        val use = AppUsage.counts(recorded, now)
        assertEquals(4, use[video.key]?.count)
        assertEquals(2, use[files.key]?.count)
        assertNull(use[spotify.key])
        // The next launch at the right time keeps them too.
        val next = AppUsage.counts(AppUsage.record(recorded, music.key, now + hour), now + hour)
        assertEquals(4, next[video.key]?.count)
        assertEquals(1, next[music.key]?.count)
    }

    @Test
    fun aLaunchAFewHoursAheadOfTheClockCountsAsNow() {
        // The clock was corrected back by three hours since these launches.
        val raw = history(video to now + 3 * hour, files to now - hour)
        val use = AppUsage.counts(raw, now)
        assertEquals(1, use[video.key]?.count)
        assertEquals(now, use[video.key]?.last)
        // Counted as now, it is the most recent of the two.
        assertEquals(listOf("Video", "Files"), labels(AppUsage.topFive(apps, raw, now)).take(2))
    }

    @Test
    fun aLaunchMoreThanADayAheadIsNotCounted() {
        val raw = history(video to now + 2 * day, files to now - hour)
        assertEquals(setOf(files.key), AppUsage.counts(raw, now).keys)
    }

    @Test
    fun aClockBeforeTheFloorUsesTheNewestLaunchAsNow() {
        // The unit started with its clock in 2015, before it got the time.
        val wrong = AppUsage.CLOCK_FLOOR - 4000 * day
        val newest = now - day
        val raw = history(*opened(video, 3, now - 5 * day), files to newest)
        assertEquals(newest, AppUsage.effectiveNow(AppUsage.parse(raw), wrong))
        // The history still ranks…
        assertEquals(listOf("Video", "Files"), labels(AppUsage.topFive(apps, raw, wrong)).take(2))
        // …and a launch now is stamped with the newest time on record, so it is kept and counts.
        val recorded = AppUsage.parse(AppUsage.record(raw, spotify.key, wrong))
        assertEquals(5, recorded.size)
        assertEquals(newest, recorded.last().at)
    }

    @Test
    fun aClockBeforeTheFloorWithNoHistoryUsesTheFloor() {
        val wrong = AppUsage.CLOCK_FLOOR - 4000 * day
        val recorded = AppUsage.parse(AppUsage.record("", files.key, wrong))
        assertEquals(AppUsage.CLOCK_FLOOR, recorded.single().at)
    }

    // ---- Filling the empty places with driving apps

    @Test
    fun withNoHistoryTheDrivingAppsFillTheFiveInOrder() {
        assertEquals(listOf("CPLink", "Radio", "Music", "Bluetooth", "Maps"), labels(AppUsage.topFive(apps, "", now)))
    }

    @Test
    fun theDrivingAppsFillOnlyThePlacesLeftAndNeverTwice() {
        val raw = history(*opened(spotify, 3, now - day), *opened(radio, 2, now - day))
        assertEquals(listOf("Spotify", "Radio", "CPLink", "Music", "Bluetooth"), labels(AppUsage.topFive(apps, raw, now)))
    }

    @Test
    fun theChosenPhoneAndRadioAppsFillTheirPlaces() {
        val chosen = mapOf("carplay" to otherPhone.pkg, "radio" to fmPlus.pkg)
        assertEquals(
            listOf("Phone Link", "FM Plus", "Music", "Bluetooth", "Maps"),
            labels(AppUsage.topFive(apps, "", now, chosen)),
        )
    }

    @Test
    fun aChosenAppThatIsGoneFallsBackToTheGuess() {
        val chosen = mapOf("carplay" to "com.gone", "radio" to "")
        assertEquals(listOf("CPLink", "Radio"), labels(AppUsage.topFive(apps, "", now, chosen)).take(2))
    }

    @Test
    fun aMissingDrivingAppLeavesItsPlaceToTheNext() {
        val few = listOf(radio, bt, files)
        assertEquals(listOf("Radio", "Bluetooth"), labels(AppUsage.topFive(few, "", now)))
    }

    @Test
    fun roleAppPrefersTheChosenPackage() {
        assertEquals(otherPhone, roleApp(apps, "carplay", otherPhone.pkg))
        assertEquals(carplay, roleApp(apps, "carplay"))
        assertEquals(carplay, roleApp(apps, "carplay", "com.gone"))
        assertNull(roleApp(listOf(files), "radio"))
    }

    // ---- A to Z

    @Test
    fun aToZIgnoresCaseAndKeepsAccentedLettersInPlace() {
        val list = listOf(app("zoom"), app("Écran"), app("apple"), app("Banana"), app("eBook"), app("Files"))
        assertEquals(
            listOf("apple", "Banana", "eBook", "Écran", "Files", "zoom"),
            labels(AppUsage.aToZ(list, Locale.ENGLISH)),
        )
    }

    @Test
    fun aToZStillHoldsEveryApp() {
        assertEquals(apps.map { it.key }.toSet(), AppUsage.aToZ(apps, Locale.ENGLISH).map { it.key }.toSet())
        assertEquals(apps.size, AppUsage.aToZ(apps, Locale.ENGLISH).size)
    }
}
