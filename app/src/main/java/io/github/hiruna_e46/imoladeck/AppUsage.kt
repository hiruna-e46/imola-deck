package io.github.hiruna_e46.imoladeck

import java.text.Collator
import java.util.Locale

/**
 * "Your 5 most used" at the top of All apps: the apps opened most often from Imola Deck itself in
 * the last 30 days, ties going to the one opened most recently. Imola Deck counts its own launches
 * (no usage-access permission): each launch is one line, "package/class<TAB>epoch millis", newest
 * last, all in one entry of a file of its own ([Prefs.appLaunches]). That entry is the driver's own
 * usage, so it is kept out of the health log, the Unit report and every export.
 *
 * The clock. A head unit can start with a wrong date until it gets the time (often years behind),
 * and the time can be set back. So:
 * - a clock before [CLOCK_FLOOR] (before this feature existed) is known to be wrong: the newest
 *   launch on record stands in for "now", both for the ranking and for the new launch's time;
 * - a launch up to [FUTURE_SLACK_MS] ahead of the clock counts as made now (a small correction);
 *   one further ahead is not counted but is kept, so a clock that jumps back never wipes the
 *   history;
 * - a clock that jumps ahead by more than the window (a bad time from the network or GPS) does not
 *   wipe it either: the 30 days before the newest launch on record are kept, so the history is
 *   still there once the clock is put right.
 * Apart from that, the [MAX_LINES] cap drops the earliest recorded lines.
 *
 * Plain Kotlin with no Android classes, so it is tested on the JVM (AppUsageTest).
 */
object AppUsage {
    /** The window: the last 30 days. */
    const val WINDOW_MS = 30L * 24 * 60 * 60 * 1000

    /** A launch this far ahead of the clock still counts, as made now. */
    const val FUTURE_SLACK_MS = 24L * 60 * 60 * 1000

    /**
     * At most this many launches are kept; the earliest recorded go first. About 14 KB, written on
     * each launch: plenty to rank five apps, small enough to save quickly as the app opens.
     */
    const val MAX_LINES = 200

    /** How many apps "your 5 most used" holds. */
    const val TOP = 5

    /** 1 Dec 2026, 00:00 UTC. A clock reading earlier than this is wrong: nothing was counted before it. */
    const val CLOCK_FLOOR = 1_796_083_200_000L

    /**
     * Driving apps that fill the most used places nobody has earned yet, in this order: the phone
     * app (CarPlay or Android Auto), Radio, Music, Bluetooth, a maps app. The phone and Radio apps
     * are the ones chosen in Settings › Apps when they are still installed, as on Home.
     */
    val DRIVING_FALLBACK = listOf("carplay", "radio", "music", "bluetooth", "nav")

    /** One launch: the app's "package/class" key and when it was opened (epoch millis). */
    class Launch(val key: String, val at: Long)

    /** How often an app was opened in the window, and when last. */
    class Use(val count: Int, val last: Long)

    /** The launches in [raw], oldest first. A line without a key or with a bad time is skipped. */
    fun parse(raw: String): List<Launch> {
        if (raw.isEmpty()) return emptyList()
        val out = ArrayList<Launch>()
        for (line in raw.split('\n')) {
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) continue
            val at = line.substring(tab + 1).trim().toLongOrNull() ?: continue
            if (at > 0) out += Launch(line.substring(0, tab), at)
        }
        return out
    }

    /** "Now" for [launches]: the clock, unless it is before [CLOCK_FLOOR]; then the newest launch on record. */
    fun effectiveNow(launches: List<Launch>, now: Long): Long =
        if (now >= CLOCK_FLOOR) now else maxOf(CLOCK_FLOOR, launches.maxOfOrNull { it.at } ?: CLOCK_FLOOR)

    /**
     * [raw] with a launch of [key] added at [now] (see the class notes for a wrong clock), launches
     * older than the window dropped, and at most [MAX_LINES] kept. A key that holds a tab or a line
     * break is not an app's key: [raw] comes back unchanged.
     */
    fun record(raw: String, key: String, now: Long): String {
        if (key.isEmpty() || key.any { it == '\t' || it == '\n' || it == '\r' }) return raw
        val launches = parse(raw)
        val ref = effectiveNow(launches, now)
        // A clock that jumped ahead by more than the window would drop every launch: then the 30
        // days before the newest launch are kept instead, and count again once the clock is right.
        val newest = launches.maxOfOrNull { it.at }
        val from = if (newest != null && ref - newest > WINDOW_MS) newest - WINDOW_MS else ref - WINDOW_MS
        val kept = launches.filter { it.at >= from } + Launch(key, ref)
        return kept.takeLast(MAX_LINES).joinToString("\n") { "${it.key}\t${it.at}" }
    }

    /** Each app's launches in the 30 days up to [now], with its latest. */
    fun counts(raw: String, now: Long): Map<String, Use> {
        val launches = parse(raw)
        val ref = effectiveNow(launches, now)
        val from = ref - WINDOW_MS
        val out = HashMap<String, Use>()
        for (l in launches) {
            // Further ahead than a small correction: the clock was set back. Kept, not counted.
            if (l.at > ref + FUTURE_SLACK_MS) continue
            val at = minOf(l.at, ref)
            if (at < from) continue
            val was = out[l.key]
            out[l.key] = Use((was?.count ?: 0) + 1, maxOf(was?.last ?: Long.MIN_VALUE, at))
        }
        return out
    }

    /**
     * The most used five, most used first: the installed apps opened most often in the window, ties
     * by the most recent. Places left over go to [DRIVING_FALLBACK], in its order, skipping an app
     * already there or not installed. [chosen] maps a role ("carplay", "radio") to the package the
     * driver chose in Settings, blank for the best guess.
     */
    fun topFive(apps: List<AppEntry>, raw: String, now: Long, chosen: Map<String, String> = emptyMap()): List<AppEntry> {
        val use = counts(raw, now)
        val out = apps
            .mapNotNull { app -> use[app.key]?.let { app to it } }
            .sortedWith(
                compareByDescending<Pair<AppEntry, Use>> { it.second.count }
                    .thenByDescending { it.second.last }
                    .thenBy { it.first.key },
            )
            .take(TOP)
            .mapTo(ArrayList()) { it.first }
        val taken = out.mapTo(HashSet()) { it.key }
        for (role in DRIVING_FALLBACK) {
            if (out.size >= TOP) break
            val app = roleApp(apps, role, chosen[role].orEmpty()) ?: continue
            if (taken.add(app.key)) out += app
        }
        return out
    }

    /**
     * Every app A to Z by its name, in the order of [locale]'s alphabet: case and accents do not
     * split the order ("Écran" sorts with the Es, not after Z). Names that compare equal keep a
     * fixed order.
     */
    fun aToZ(apps: List<AppEntry>, locale: Locale = Locale.getDefault()): List<AppEntry> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
        return apps.sortedWith(compareBy<AppEntry, String>(collator) { it.label }.thenBy { it.label }.thenBy { it.key })
    }
}

/**
 * The app for a role: the one the driver chose ([chosenPkg]) while it is still installed, else the
 * best installed guess ([guessRole]). Null when there is neither.
 */
fun roleApp(apps: List<AppEntry>, role: String, chosenPkg: String = ""): AppEntry? {
    if (chosenPkg.isNotBlank()) apps.firstOrNull { it.pkg == chosenPkg }?.let { return it }
    return guessRole(apps, role)
}

/** Best installed app for a role ("carplay", "radio"…) by how well it matched; null if none. */
fun guessRole(apps: List<AppEntry>, role: String): AppEntry? = apps.filter { it.role == role }.minByOrNull { it.rank }
