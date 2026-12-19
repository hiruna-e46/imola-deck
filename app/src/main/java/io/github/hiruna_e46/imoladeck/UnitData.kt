package io.github.hiruna_e46.imoladeck

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Music as the unit reports it: what's playing, which app is playing it, and the buttons to control it. */
data class NowPlaying(
    val title: String,
    val artist: String,
    val playing: Boolean,
    val art: Bitmap?,
    /** The app whose media session this is. */
    val pkg: String = "",
    val album: String = "",
    /** The song's length in ms, or 0 if its app doesn't say. */
    val durationMs: Long = 0L,
)

/**
 * What the head unit tells us about the car and the phone, read from what Discover found on this
 * unit (AC8257, Jancar firmware, Raise CAN box):
 *
 * - CarPlay: Settings.Global "phoneMode" is "carplay_wireless" while connected; the hotspot's
 *   IP_READY broadcast names the phone.
 * - Music: whichever app's media session is playing, Bluetooth music included (needs notification
 *   access). See [MusicPick] for which one wins.
 * - Speed: the CAN box's com.autoai.action.carinfo broadcast, about once a second.
 * - Headlights: the unit dims system screen_brightness (255 → 204) when the lights come on.
 * - Driver side: persist.jancar.right.drive.
 *
 * Everything degrades quietly: on another unit the values just stay at their defaults.
 */
// The only context kept here is the application context, which lives as long as the process does.
@SuppressLint("StaticFieldLeak")
object UnitData {
    var carplayConnected by mutableStateOf(false)
        private set
    var phoneName by mutableStateOf("iPhone")
        private set
    var music by mutableStateOf<NowPlaying?>(null)
        private set

    /** True while the headlights are on (the unit has dimmed the screen). */
    var headlights by mutableStateOf(false)
        private set

    /** Last speed from the CAN box (km/h), or -1 if none has arrived. */
    var speed by mutableIntStateOf(-1)
        private set

    /** True while the car counts as moving: Settings and the My car editor are closed. See [Motion] for the rules. */
    var moving by mutableStateOf(false)
        private set
    // "Since the unit came on" below means since this drive began (see [onNewDrive]), or since
    // Imola Deck started if that was later.

    /** True once a real speed reading has arrived since the unit came on. */
    var speedSeen by mutableStateOf(false)
        private set

    /** True once the setting that says whether the phone is connected (CarPlay's "phoneMode") has been there since the unit came on. */
    var phoneReported by mutableStateOf(false)
        private set

    /**
     * True once the screen level has been seen to step between the day level and a dimmed one
     * since the unit came on. A level that is simply low (set by hand, or at start-up) is not
     * taken for the headlights: only a change that arrives while Imola Deck is watching counts.
     */
    var lightsSeen by mutableStateOf(false)
        private set

    /** False if the unit's screen level could not be read, which is what the headlights are told from. */
    var lightsReadable by mutableStateOf(true)
        private set

    /** True while Android lets Imola Deck see what is playing (notification access). */
    var musicAccess by mutableStateOf(false)
        private set

    /**
     * False on a unit that Android marks as low on memory, on Android 8.1 to 10: those versions give
     * no app notification access there (NotificationManagerService.canUseManagedServices in pie and
     * android10, the same test inline in oreo-mr1; gone from Android 11), so the Music card cannot work.
     */
    var musicPossible by mutableStateOf(true)
        private set

    private val motion = Motion()

    /** Keep a paused song on Home for this long before the tile goes back to Radio. */
    private const val PAUSED_KEEP_MS = 5 * 60_000L

    /** A cover read from another app is scaled down to about this many pixels on its longer side. */
    private const val ART_MAX_PX = 512

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var started = false

    private lateinit var app: Context
    private var prefs: Prefs? = null
    private var startedAt = 0L

    /** A listed session: its controller, the callback registered on it, and what it last reported. */
    private class Watched(val controller: MediaController) {
        lateinit var callback: MediaController.Callback
        var state = PlaybackState.STATE_NONE

        /** The last playback report as it came, for the position on Now playing. */
        var playback: PlaybackState? = null
        var metadata: MediaMetadata? = null
        var titled = false

        /** When it last went from not playing to playing. See [MusicPick.startedAt]. */
        var playingSince = 0L

        /** When it was last known to be playing (0 if never): the pause clock runs from here. */
        var lastPlayingAt = 0L

        fun note(ps: PlaybackState?, firstSnapshot: Boolean = false) {
            val next = ps?.state ?: PlaybackState.STATE_NONE
            val now = SystemClock.elapsedRealtime()
            val was = state == PlaybackState.STATE_PLAYING
            val isNow = next == PlaybackState.STATE_PLAYING
            playingSince = MusicPick.startedAt(was, isNow, playingSince, now, firstSnapshot)
            if (was || isNow) lastPlayingAt = now
            state = next
            playback = ps
        }

        fun note(md: MediaMetadata?) {
            metadata = md
            titled = !md?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
        }

        /** Paused, and playing less than [PAUSED_KEEP_MS] ago: its song stays on Home. */
        fun pausedRecently(now: Long) = state == PlaybackState.STATE_PAUSED &&
            lastPlayingAt != 0L && now - lastPlayingAt < PAUSED_KEEP_MS
    }

    /** Every listed session, so any of them can take over the card when it starts playing. */
    private val watched = HashMap<MediaSession.Token, Watched>()

    /** The session the Music card follows. */
    private var followed: Watched? = null

    /** The app the card last followed: a change of app starts the cover afresh. */
    private var followedPkg: String? = null

    /** The listed sessions in Android's order, most recent first. */
    private var order: List<MediaSession.Token> = emptyList()

    /** False until Android has handed over its list of sessions once. */
    private var sessionsSeen = false
    private var accessNoted = false
    private var artKey: String? = null
    private var art: Bitmap? = null

    fun start(context: Context, prefs: Prefs) {
        if (started) return
        started = true
        app = context.applicationContext
        this.prefs = prefs
        startedAt = SystemClock.elapsedRealtime()
        musicPossible = try {
            !(
                android.os.Build.VERSION.SDK_INT in 27..29 &&
                    app.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true
                )
        } catch (_: Exception) {
            true
        }
        seedDriverSide(prefs)
        watchPhoneMode(prefs)
        watchBrightness(prefs)
        watchBroadcasts()
        watchSessions()
        main.post(tick)
    }

    /** Re-checks media sessions (after notification access is granted, say). */
    fun refresh() {
        if (started) watchSessions()
    }

    fun prev() = followed?.controller?.transportControls?.skipToPrevious()
    fun next() = followed?.controller?.transportControls?.skipToNext()
    fun playPause() {
        val w = followed ?: return
        if (w.state == PlaybackState.STATE_PLAYING) w.controller.transportControls.pause() else w.controller.transportControls.play()
    }

    /**
     * Where the followed song is now, in ms, or null if its app doesn't say. Worked out from the
     * last report and the time since (Android's own rule for a playing session); nothing is read
     * from the other app.
     */
    fun positionMs(): Long? {
        val ps = followed?.playback ?: return null
        val at = ps.position
        if (at < 0L) return null
        if (ps.state != PlaybackState.STATE_PLAYING || ps.lastPositionUpdateTime <= 0L) return at
        val since = SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime
        return if (since < 0L) at else at + (since * ps.playbackSpeed).toLong()
    }

    /** For the Unit check: what each media session reports, without song names. Main thread only. */
    fun musicFacts(): List<Pair<String, String>> = buildList {
        add("Notification access" to if (sessionsListener != null) "given" else "not given")
        add("Sessions listed" to order.size.toString())
        order.mapNotNull { watched[it] }.forEach { w ->
            val md = w.metadata
            val ps = w.playback
            val has = listOfNotNull(
                "title".takeIf { w.titled },
                "artist".takeIf { !md?.getString(MediaMetadata.METADATA_KEY_ARTIST).isNullOrBlank() },
                "album".takeIf { !md?.getString(MediaMetadata.METADATA_KEY_ALBUM).isNullOrBlank() },
                "length".takeIf { (md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) > 0L },
                "position".takeIf { (ps?.position ?: -1L) >= 0L && (ps?.lastPositionUpdateTime ?: 0L) > 0L },
                "cover picture".takeIf {
                    md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null ||
                        md?.getBitmap(MediaMetadata.METADATA_KEY_ART) != null
                },
                "cover link".takeIf {
                    !(
                        md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                            ?: md?.getString(MediaMetadata.METADATA_KEY_ART_URI)
                        ).isNullOrBlank()
                },
            )
            val mark = if (w === followed) " (followed by the Music card)" else ""
            add(
                w.controller.packageName.orEmpty() + mark to
                    "state ${w.state}, actions ${ps?.actions ?: 0}, sends: " + has.joinToString(", ").ifEmpty { "nothing" },
            )
        }
    }

    // --- This unit: where each signal stands -------------------------------------------------

    /** How long the unit has been on: since this drive began, or since Imola Deck started if that was later. In ms. */
    fun runningMs(): Long = if (started) SystemClock.elapsedRealtime() - startedAt else 0L

    /**
     * A new drive (MainActivity decides what counts as one): "seen since the unit came on" starts
     * afresh, and the drive is counted. Imola Deck's process can live through many drives on a unit
     * that only sleeps, and can restart several times within one, so neither is counted by process.
     */
    fun onNewDrive() {
        if (!started) return
        val p = prefs ?: return
        startedAt = SystemClock.elapsedRealtime()
        if (p.signalStarts < 100) p.signalStarts = p.signalStarts + 1
        speedSeen = false
        lightsSeen = false
        phoneReported = phoneModeNow() != null
    }

    private fun phoneModeNow(): String? = try {
        Settings.Global.getString(app.contentResolver, "phoneMode")
    } catch (_: Exception) {
        null
    }

    /** [settled]: this start is at least [Signals.SETTLE_MS] old. These read Compose state, so a screen showing them follows changes. */
    fun speedSignal(settled: Boolean): SignalState =
        Signals.sentByUnit(speedSeen, prefs?.seenSpeed == true, settled, prefs?.signalStarts ?: 0)

    fun phoneSignal(settled: Boolean): SignalState =
        Signals.sentByUnit(phoneReported, prefs?.seenPhone == true, settled, prefs?.signalStarts ?: 0)

    fun lightsSignal(): SignalState = Signals.needsDriver(lightsSeen, lightsReadable)

    /** For the Unit check: what the This unit sheet says, and what it goes by. Main thread only. */
    fun signalFacts(): List<Pair<String, String>> {
        val p = prefs
        val settled = runningMs() >= Signals.SETTLE_MS
        fun word(s: SignalState) = when (s) {
            SignalState.WORKING -> "Working"
            SignalState.NOT_SEEN_YET -> "Not seen yet"
            SignalState.NOT_ON_UNIT -> "Not on this unit"
        }
        fun before(seen: Boolean?) = if (seen == true) "seen on this install before" else "never seen on this install"
        return listOf(
            "Speed" to
                word(speedSignal(settled)) + " (" + before(p?.seenSpeed) + ", last value " + (if (speed >= 0) "$speed km/h" else "none") +
                ")",
            "Headlights" to
                word(lightsSignal()) + " (" + before(p?.seenLights) + ", screen level " +
                (if (lightsReadable) "readable" else "not readable") +
                ", day level ${p?.dayBrightness})",
            "Phone connection" to
                word(phoneSignal(settled)) + " (" + before(p?.seenPhone) + ", phoneMode setting " +
                (if (phoneModeNow() != null) "present right now" else "absent right now") +
                ")",
            "Music" to when {
                musicAccess -> "Working (notification access given)"
                !musicPossible -> "Not on this unit (Android marks the unit as low on memory, so it gives no notification access)"
                else -> "Needs notification access"
            },
            "Drives counted" to "${p?.signalStarts ?: 0}",
            "On for" to "${runningMs() / 1000} s",
        )
    }

    // --- Driver side -----------------------------------------------------------------------

    /** The first time Imola Deck runs on a unit, take the driver side from the unit's own setting. */
    private fun seedDriverSide(prefs: Prefs) {
        if (prefs.driverSeeded) return
        val v = sysProp("persist.jancar.right.drive")
        if (v == "1") {
            prefs.driverRight = true
        } else if (v == "0") {
            prefs.driverRight = false
        } // The unit doesn't say: go by its region. The first-run question confirms it either way.
        else {
            Region.rightHandDrive(java.util.Locale.getDefault().country)?.let { prefs.driverRight = it }
        }
        prefs.driverSeeded = true
    }

    /** True if the unit says it's set up for right-hand drive; null if it doesn't say. */
    fun unitRightHandDrive(): Boolean? = when (sysProp("persist.jancar.right.drive")) {
        "1" -> true
        "0" -> false
        else -> null
    }

    /**
     * The CAN box's version, as Jancar firmware reports it (on his unit "BMW-RZ-01-0001-N12"); null
     * on a unit that doesn't say. It names the box's model and firmware, which can include the car's
     * make, but not the car itself or the unit.
     */
    fun canBoxVersion(): String? = sysProp("persist.jancar.canversion")

    /**
     * For About: which of the signals Imola Deck knows how to read have actually turned up on this
     * unit since it started. Nothing is assumed from the make of the unit or the car.
     */
    fun detected(): String {
        val phoneMode = try {
            Settings.Global.getString(app.contentResolver, "phoneMode")
        } catch (_: Exception) {
            null
        }
        val signals = listOf(
            "speed" to (speed >= 0),
            "CarPlay status" to (phoneMode != null),
            "driver side" to (unitRightHandDrive() != null),
            "music" to (music != null),
        )
        val seen = signals.filter { it.second }.map { it.first }
        val missing = signals.filter { !it.second }.map { it.first }
        return listOfNotNull(
            if (seen.isNotEmpty()) "Seen: " + seen.joinToString(", ") else null,
            if (missing.isNotEmpty()) "Not seen yet: " + missing.joinToString(", ") else null,
        ).joinToString(" · ")
    }

    @SuppressLint("PrivateApi")
    private fun sysProp(key: String): String? = try {
        val c = Class.forName("android.os.SystemProperties")
        (c.getMethod("get", String::class.java).invoke(null, key) as? String)?.takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
        null
    }

    // --- CarPlay ---------------------------------------------------------------------------

    private fun watchPhoneMode(prefs: Prefs) {
        val uri = Settings.Global.getUriFor("phoneMode")
        val read = {
            val mode = phoneModeNow()
            // The setting is there: this unit says whether the phone is connected.
            if (mode != null) {
                phoneReported = true
                if (!prefs.seenPhone) prefs.seenPhone = true
            }
            carplayConnected = mode?.contains("carplay", ignoreCase = true) == true
            updateMusic()
        }
        app.contentResolver.registerContentObserver(
            uri,
            false,
            object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = read()
            },
        )
        read()
    }

    // --- Headlights ------------------------------------------------------------------------

    private fun watchBrightness(prefs: Prefs) {
        val uri = Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)
        val read = { changed: Boolean ->
            val b = try {
                Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            } catch (_: Exception) {
                -1
            }
            lightsReadable = b >= 0
            if (b >= 0) {
                // The unit's day level is the highest we've seen; it dims below that with the lights on.
                if (b > prefs.dayBrightness || prefs.dayBrightness == 0) prefs.dayBrightness = b
                val was = headlights
                headlights = b < prefs.dayBrightness - 8
                // The signal counts as seen when the level steps across while we are watching, in
                // either direction; not when it is merely found low at start-up.
                if (changed && headlights != was) {
                    lightsSeen = true
                    if (!prefs.seenLights) prefs.seenLights = true
                }
            }
        }
        app.contentResolver.registerContentObserver(
            uri,
            false,
            object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = read(true)
            },
        )
        read(false)
    }

    // --- Broadcasts: speed and the phone's name ----------------------------------------------

    private fun watchBroadcasts() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    "com.autoai.action.carinfo" -> {
                        @Suppress("DEPRECATION")
                        val raw = i.extras?.get("driving_speed") ?: return
                        val v = ((raw as? Number)?.toFloat() ?: raw.toString().toFloatOrNull() ?: return).roundToInt()
                        speed = v
                        // "No reading" values (negative or absurd, see Motion) don't count as a signal.
                        if (v in 0..Motion.MAX_KMH) {
                            speedSeen = true
                            if (prefs?.seenSpeed == false) prefs?.seenSpeed = true
                        }
                        noteMoving(motion.onSpeed(v, SystemClock.elapsedRealtime()))
                    }

                    "android.net.wifi.WIFI_HOTSPOT_CLIENTS_IP_READY" -> {
                        i.getStringExtra("deviceName")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }?.let { phoneName = it }
                    }
                }
            }
        }
        val f = IntentFilter().apply {
            addAction("com.autoai.action.carinfo")
            addAction("android.net.wifi.WIFI_HOTSPOT_CLIENTS_IP_READY")
        }
        ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_EXPORTED)
    }

    /**
     * Each change goes into the health log, so a log of a drive shows when Settings was locked.
     * Only the two words: no speed and no place.
     */
    private fun noteMoving(now: Boolean) {
        if (now == moving) return
        moving = now
        HealthLog.add("DRIVE", if (now) "Moving: Settings rows and the My car editor are locked" else "Stopped: unlocked")
    }

    /** Once a second: let a stale speed reading lapse, and drop a long-paused song. */
    private val tick = object : Runnable {
        override fun run() {
            if (moving && !motion.onTick(SystemClock.elapsedRealtime())) {
                if (motion.lostSignal) HealthLog.add("ERROR", "Speed readings stopped while moving; treating the car as parked")
                noteMoving(false)
            }
            // The pause has run out: the card goes, or moves to an app that is still playing.
            if (music?.playing == false && followed?.pausedRecently(SystemClock.elapsedRealtime()) != true) repick()
            main.postDelayed(this, 1000L)
        }
    }

    // --- Music ------------------------------------------------------------------------------

    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null

    private fun watchSessions() {
        val msm = app.getSystemService(MediaSessionManager::class.java) ?: return
        val cn = ComponentName(app, NotificationAccess::class.java)
        try {
            if (sessionsListener == null) {
                val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> onSessions(list ?: emptyList()) }
                msm.addOnActiveSessionsChangedListener(l, cn, main)
                sessionsListener = l
            }
            onSessions(msm.getActiveSessions(cn))
            musicAccess = true
        } catch (e: SecurityException) {
            musicAccess = false
            // No notification access (not given yet, or taken away): no Music card. The listener is
            // let go so that it is added afresh once access is given. Noted once, not on every
            // return to the launcher.
            sessionsListener?.let { l ->
                try {
                    msm.removeOnActiveSessionsChangedListener(l)
                } catch (_: Exception) {}
            }
            sessionsListener = null
            dropSessions()
            if (!accessNoted) {
                accessNoted = true
                HealthLog.add("LIFE", "Music card: no notification access yet")
            }
        }
    }

    /** Android's list of sessions changed: watch the new ones, let go of the ones that left. */
    private fun onSessions(list: List<MediaController>) {
        val first = !sessionsSeen
        sessionsSeen = true
        val tokens = list.map { it.sessionToken }
        watched.keys.filter { it !in tokens }.forEach { t ->
            watched.remove(t)?.let { w -> w.controller.unregisterCallback(w.callback) }
        }
        for (c in list) {
            val t = c.sessionToken
            if (t in watched) continue
            val w = Watched(c)
            w.callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    w.note(state)
                    repick()
                }
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    w.note(metadata)
                    repick()
                }
                override fun onSessionDestroyed() {
                    if (watched[t] === w) watched.remove(t)
                    repick()
                }
            }
            // Registered before the first read, so a change in between still arrives as a callback.
            c.registerCallback(w.callback, main)
            w.note(c.playbackState, firstSnapshot = first)
            w.note(c.metadata)
            watched[t] = w
        }
        order = tokens
        repick()
    }

    /** Lets go of every session, as when notification access is taken away. */
    private fun dropSessions() {
        watched.values.forEach { w -> w.controller.unregisterCallback(w.callback) }
        watched.clear()
        order = emptyList()
        sessionsSeen = false
        repick()
    }

    /** Chooses the session to follow (see [MusicPick]) from what each one last reported, and shows it. */
    private fun repick() {
        val live = order.mapNotNull { watched[it] }
        val cur = followed
        val i = MusicPick.choose(
            live.map { w ->
                MusicPick.Session(
                    pkg = w.controller.packageName.orEmpty(),
                    playing = w.state == PlaybackState.STATE_PLAYING,
                    titled = w.titled,
                    since = w.playingSince,
                )
            },
            current = if (cur == null) -1 else live.indexOf(cur),
            skip = setOf(app.packageName),
            held = cur?.pausedRecently(SystemClock.elapsedRealtime()) == true,
        )
        val next = live.getOrNull(i)
        val pkg = next?.controller?.packageName
        if (next != null && pkg != followedPkg) {
            // Another app's song: its cover starts afresh.
            followedPkg = pkg
            artKey = null
            art = null
            HealthLog.add("LIFE", "Music card follows $pkg")
        }
        followed = next
        updateMusic()
    }

    /** Shows what the followed session last reported. Reads nothing from the session itself. */
    private fun updateMusic() {
        val w = followed
        val md = w?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val artist = (
            md?.getString(
                MediaMetadata.METADATA_KEY_ARTIST,
            ) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            )?.trim().orEmpty()
        val playing = w?.state == PlaybackState.STATE_PLAYING
        // While CarPlay is connected the phone's audio goes through CarPlay, which has no metadata here.
        val show = w != null && title.isNotEmpty() && !carplayConnected &&
            (playing || w.pausedRecently(SystemClock.elapsedRealtime()))
        if (!show) {
            music = null
            return
        }
        loadArt(md)
        val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
        val duration = (md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        music = NowPlaying(title, artist, playing, art, w?.controller?.packageName.orEmpty(), album, duration)
    }

    /** Cover art: the bitmap in the metadata if any, else the Bluetooth cover-art provider, read off the main thread. */
    private fun loadArt(md: MediaMetadata?) {
        val bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val uri = (md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI) ?: md?.getString(MediaMetadata.METADATA_KEY_ART_URI))
            ?.takeIf { it.startsWith("content://") }
        val key = bmp?.let { "bmp:${it.hashCode()}" } ?: uri ?: (md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "")
        if (key == artKey) return
        artKey = key
        if (bmp != null) {
            art = bmp
            return
        }
        art = null
        if (uri == null) return
        io.execute {
            val loaded = try {
                decodeCover(Uri.parse(uri))
            } catch (e: Exception) {
                HealthLog.error("Music card: cover art", e)
                null
            } catch (e: OutOfMemoryError) {
                HealthLog.error("Music card: cover art", e)
                null
            }
            main.post {
                if (artKey == key && loaded != null) {
                    art = loaded
                    music = music?.copy(art = loaded)
                }
            }
        }
    }

    /**
     * Reads a cover from another app, scaled down while decoding so that a very large picture
     * cannot use up the unit's memory: the longer side comes out under [ART_MAX_PX] * 2.
     */
    private fun decodeCover(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longer = maxOf(bounds.outWidth, bounds.outHeight)
        if (longer <= 0) return null
        var sample = 1
        while (longer / (sample * 2) >= ART_MAX_PX) sample *= 2
        val o = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = sample
        }
        return app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    }
}
