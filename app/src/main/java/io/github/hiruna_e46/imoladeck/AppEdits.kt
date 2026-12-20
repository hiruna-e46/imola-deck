package io.github.hiruna_e46.imoladeck

/**
 * The driver's edits to All apps, made while parked: up to [MAX_PINS] apps pinned to the top in
 * the order they were pinned, apps hidden from the list (they stay in the editor, dimmed), and
 * apps renamed. Apps are named by their "package/class" key, which holds neither a line break nor
 * a tab, so plain lines keep the format readable in a settings backup.
 */
object AppEdits {
    const val MAX_PINS = 4

    fun lines(s: String): List<String> = s.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun joinLines(keys: List<String>): String = keys.distinct().joinToString("\n")

    fun names(s: String): Map<String, String> = s.split('\n').mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) null else line.substring(0, tab) to line.substring(tab + 1)
    }.filter { it.second.isNotBlank() }.toMap()

    /** A name as it is kept: one line, no tab, trimmed, at most 40 characters. */
    fun cleanName(name: String): String = name.replace(Regex("[\\t\\r\\n]+"), " ").trim().take(40)

    fun joinNames(names: Map<String, String>): String = names.entries.joinToString("\n") { "${it.key}\t${cleanName(it.value)}" }

    /** Pins after toggling [key]; null if it would be a fifth pin. */
    fun togglePin(pins: List<String>, key: String): List<String>? = when {
        key in pins -> pins - key
        pins.size >= MAX_PINS -> null
        else -> pins + key
    }

    // Read and change them through Prefs, so every change is saved at once.

    fun pins(p: Prefs): List<String> = lines(p.appPins)

    fun hidden(p: Prefs): Set<String> = lines(p.appHidden).toSet()

    fun names(p: Prefs): Map<String, String> = names(p.appNames)

    /** Pins that are still installed: an app that was removed gives its place back. */
    fun livePins(p: Prefs, apps: List<AppEntry>): List<String> {
        val keys = apps.mapTo(HashSet()) { it.key }
        return pins(p).filter { it in keys }
    }

    /** False when the pin was refused (four already). */
    fun togglePin(p: Prefs, apps: List<AppEntry>, key: String): Boolean {
        val next = togglePin(livePins(p, apps), key) ?: return false
        p.appPins = joinLines(next)
        return true
    }

    /** Hiding an app also unpins it: a pin is for the top of the list, which a hidden app isn't in. */
    fun toggleHidden(p: Prefs, key: String) {
        val hidden = hidden(p)
        if (key in hidden) {
            p.appHidden = joinLines((hidden - key).toList())
        } else {
            p.appHidden = joinLines((hidden + key).toList())
            if (key in pins(p)) p.appPins = joinLines(pins(p) - key)
        }
    }

    /** A blank name, or the app's own, removes the driver's name. */
    fun rename(p: Prefs, app: AppEntry, name: String) {
        val clean = cleanName(name)
        val all = names(p).toMutableMap()
        if (clean.isEmpty() || clean == app.original) all.remove(app.key) else all[app.key] = clean
        p.appNames = joinNames(all)
    }
}

/** The order All apps shows: pins, then one app for each driving role, then the rest. */
object AppOrder {
    /** Apps that make sense while driving come first, one per role, in this order. Nothing is locked. */
    val DRIVING_ROLES = listOf("carplay", "nav", "radio", "music", "bluetooth")

    class Arranged(val pinned: List<AppEntry>, val driving: List<AppEntry>, val rest: List<AppEntry>) {
        val all: List<AppEntry> get() = pinned + driving + rest
    }

    /**
     * [apps] in their usual order (by role, then name). Hidden apps are left out unless
     * [showHidden] (the editor), where they keep their place. [navPkg] is the chosen maps app,
     * blank for the best guess.
     */
    fun arrange(apps: List<AppEntry>, pins: List<String>, hidden: Set<String>, navPkg: String, showHidden: Boolean): Arranged {
        val byKey = apps.associateBy { it.key }
        val pinned = pins.mapNotNull { byKey[it] }.filter { showHidden || it.key !in hidden }
        val taken = pinned.mapTo(HashSet()) { it.key }
        val driving = DRIVING_ROLES.mapNotNull { role ->
            val pick = if (role == "nav" && navPkg.isNotBlank()) {
                apps.firstOrNull { it.pkg == navPkg } ?: apps.filter { it.role == role }.minByOrNull { it.rank }
            } else {
                apps.filter { it.role == role }.minByOrNull { it.rank }
            }
            pick?.takeIf { it.key !in taken }?.also { taken.add(it.key) }
        }.filter { showHidden || it.key !in hidden }
        val rest = apps.filter { it.key !in taken && (showHidden || it.key !in hidden) }
        return Arranged(pinned, driving, rest)
    }
}
