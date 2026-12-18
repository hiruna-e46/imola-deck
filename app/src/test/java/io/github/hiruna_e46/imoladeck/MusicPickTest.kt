package io.github.hiruna_e46.imoladeck

import io.github.hiruna_e46.imoladeck.MusicPick.Session
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicPickTest {
    private val bt = "com.android.bluetooth"
    private fun playing(pkg: String, since: Long = 1, titled: Boolean = true) = Session(pkg, playing = true, titled = titled, since = since)
    private fun idle(pkg: String, titled: Boolean = true) = Session(pkg, playing = false, titled = titled)

    @Test fun nothingListedMeansNoCard() {
        assertEquals(-1, MusicPick.choose(emptyList(), -1))
    }

    @Test fun bluetoothAloneIsFollowedOnceItPlays() {
        assertEquals(-1, MusicPick.choose(listOf(idle(bt)), -1))
        assertEquals(0, MusicPick.choose(listOf(playing(bt)), -1))
    }

    @Test fun theFollowedSessionIsKeptWhileItIsPausedStoppedOrBuffering() {
        // Playing, then stopped, then paused: the card must still be on this session for its 5 minutes.
        assertEquals(0, MusicPick.choose(listOf(idle(bt)), 0))
        assertEquals(1, MusicPick.choose(listOf(idle("other.player"), idle(bt)), 1))
    }

    @Test fun whicheverAppIsPlayingWins() {
        assertEquals(1, MusicPick.choose(listOf(idle(bt), playing("com.spotify.music")), 0))
    }

    @Test fun ofTwoPlayingTheOneThatStartedLastWins() {
        // An app that always says it is playing (a radio, say) must not hold the card over Bluetooth.
        assertEquals(1, MusicPick.choose(listOf(playing("radio.app", since = 1), playing(bt, since = 500)), 0))
        assertEquals(0, MusicPick.choose(listOf(playing("radio.app", since = 900), playing(bt, since = 500)), 1))
    }

    @Test fun onATieTheFollowedSessionStaysElseAndroidsOrderDecides() {
        assertEquals(1, MusicPick.choose(listOf(playing("a"), playing("b")), 1))
        assertEquals(0, MusicPick.choose(listOf(playing("a"), playing("b")), -1))
    }

    @Test fun aPausedSongStillOnHomeIsNotTakenByAnAppThatWasAlreadyPlaying() {
        val radio = playing("radio.app", since = 1)
        val paused = Session(bt, playing = false, titled = true, since = 500)
        assertEquals(1, MusicPick.choose(listOf(radio, paused), 1, held = true))
        // Once the pause has run out the app that is still playing takes the card.
        assertEquals(0, MusicPick.choose(listOf(radio, paused), 1, held = false))
    }

    @Test fun aPausedSongStillOnHomeGivesWayToAnAppStartedAfterIt() {
        val paused = Session(bt, playing = false, titled = true, since = 500)
        assertEquals(0, MusicPick.choose(listOf(playing("com.spotify.music", since = 900), paused), 1, held = true))
    }

    @Test fun aGapInTheTitleDoesNotHandTheCardToAnOlderSession() {
        val betweenSongs = playing(bt, since = 500, titled = false)
        assertEquals(1, MusicPick.choose(listOf(playing("radio.app", since = 1), betweenSongs), 1))
        assertEquals(0, MusicPick.choose(listOf(playing("com.spotify.music", since = 900), betweenSongs), 1))
    }

    @Test fun startedAtIsSetOnlyWhenPlayingBegins() {
        assertEquals(700L, MusicPick.startedAt(wasPlaying = false, isPlaying = true, previous = 0, now = 700, firstSnapshot = false))
        assertEquals(300L, MusicPick.startedAt(wasPlaying = true, isPlaying = true, previous = 300, now = 700, firstSnapshot = false))
        assertEquals(300L, MusicPick.startedAt(wasPlaying = true, isPlaying = false, previous = 300, now = 700, firstSnapshot = false))
        assertEquals(0L, MusicPick.startedAt(wasPlaying = false, isPlaying = false, previous = 0, now = 700, firstSnapshot = true))
    }

    @Test fun aSessionAlreadyPlayingInTheFirstListCountsAsEarliest() {
        assertEquals(1L, MusicPick.startedAt(wasPlaying = false, isPlaying = true, previous = 0, now = 700, firstSnapshot = true))
        // One that joins later already playing started now, so it beats those.
        val joined = MusicPick.startedAt(wasPlaying = false, isPlaying = true, previous = 0, now = 700, firstSnapshot = false)
        assertEquals(1, MusicPick.choose(listOf(playing(bt, since = 1), playing("local.player", since = joined)), 0))
    }

    @Test fun aPlayingSessionWithNoTitleDoesNotTakeTheCard() {
        assertEquals(1, MusicPick.choose(listOf(playing("radio.app", since = 900, titled = false), playing(bt, since = 5)), -1))
        assertEquals(1, MusicPick.choose(listOf(playing("radio.app", titled = false), idle(bt)), 1))
        assertEquals(-1, MusicPick.choose(listOf(playing("radio.app", titled = false)), -1))
    }

    @Test fun skippedPackagesAreNeverPicked() {
        assertEquals(-1, MusicPick.choose(listOf(playing("self")), -1, setOf("self")))
        assertEquals(1, MusicPick.choose(listOf(playing("self", since = 900), playing(bt)), -1, setOf("self")))
    }

    @Test fun whenTheFollowedSessionLeavesTheListNothingIsFollowed() {
        // The caller passes -1 when its session is no longer listed.
        assertEquals(-1, MusicPick.choose(listOf(idle("other.player")), -1))
    }
}
