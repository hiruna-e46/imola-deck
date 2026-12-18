package io.github.hiruna_e46.imoladeck.diag

/**
 * Hides identifiers before anything reaches the Discover screen or a saved log:
 * the unit's serial number, its Android ID and other per-device secrets, the names and
 * passwords held in settings, and every Bluetooth / Wi-Fi hardware address (the unit's own
 * and any phone's).
 *
 * Addresses are swapped for stable aliases ("[device 1]", "[device 2]"…), so a log still
 * shows which lines are about the same phone without saying which phone it is.
 */
object Redact {
    const val HIDDEN = "[hidden]"

    private const val HEX = "[0-9A-Fa-f]"

    /**
     * AA:BB:CC:DD:EE:FF or AA-BB-…. A longer run of pairs (a certificate fingerprint) is left
     * alone. A label in front ("mac:AA:BB:…") or a colon after ("…:FF: connected") does not shield
     * the address; a label that is itself two hex letters ("bd:AA:BB:…") makes seven pairs, and
     * seven are hidden whole.
     */
    private val MAC = Regex(
        "(?<![0-9A-Za-z])(?<!(?<![0-9A-Za-z])$HEX{2}[:\\-])" +
            "$HEX{2}([:\\-])$HEX{2}(?:\\1$HEX{2}){4,5}" +
            "(?!$HEX)(?![:\\-]$HEX{2}(?![0-9A-Za-z]))",
    )

    /** An address written straight after a word, with nothing between ("addrAA:BB:…"). */
    private val MAC_GLUED = Regex("(?<=[G-Zg-z])$HEX{2}([:\\-])$HEX{2}(?:\\1$HEX{2}){4}(?!$HEX)(?![:\\-]$HEX{2}(?![0-9A-Za-z]))")

    /** The same, URL-encoded (AA%3ABB%3A…), as in Bluetooth cover-art URIs. */
    private val MAC_URL = Regex("(?i)(?<![0-9a-f])[0-9a-f]{2}(?:%3A[0-9a-f]{2}){5}(?![0-9a-f])")

    /**
     * An address written without separators (AABBCCDDEEFF) or in three dotted groups
     * (AABB.CCDD.EEFF). Twelve digits with no letter among them are left alone: they are far more
     * often a date or a build number, and the last group of a UUID (…-8000-00805f9b34fb) is not an
     * address either.
     */
    private val MAC_BARE = Regex("(?<![0-9A-Za-z])(?<!$HEX{4}-)(?=[0-9]*[A-Fa-f])$HEX{12}(?![0-9A-Za-z])")
    private val MAC_DOTTED = Regex("(?<![0-9A-Za-z.])(?=[0-9.]*[A-Fa-f])$HEX{4}\\.$HEX{4}\\.$HEX{4}(?![0-9A-Za-z.])")

    /** Keys whose value is always an identifier or a password, whatever it looks like. */
    private val ID_KEY = Regex(
        "(?i)(serial|android_id|stable_secret|imei|imsi|iccid|meid|mac_?addr|bt_?addr|bd_?addr|" +
            "bluetooth_address|wifi_?mac|wlan_?mac|[._]mac(\$|[._])|ethaddr|device_?id|advertising_id|" +
            "passw|pwd|psk|secret|token)",
    )

    /**
     * Keys whose value is a name someone chose: the unit's Bluetooth name, a Wi-Fi network. Hidden
     * where the key is shown, but not learned as a value to hide everywhere: on many units the
     * name is the model, and a log with the model blanked out is of little use.
     */
    private val NAME_KEY = Regex("(?i)(bluetooth_name|device_name|ssid)")

    /**
     * A wider net for properties nobody has looked at yet (a unit maker's own): anything whose name
     * hints at an identifier, a name or a key. Too wide for Android's standard keys, where it would
     * hide "ro.product.name" and the like.
     */
    private val RISKY_KEY =
        Regex("(?i)(uuid|serial|imei|mac|addr|token|passw|pwd|psk|pin|ssid|name|secret|key|licen[cs]e|[._]sn\$|[._]id\$)")

    private val aliases = LinkedHashMap<String, String>()
    private val known = LinkedHashSet<String>()

    /** Values to hide wherever they appear (serial, Android ID…). Short values are ignored. */
    @Synchronized
    fun learn(vararg values: String?) {
        values.filterNotNull().map { it.trim() }.filter { it.length >= 6 }.forEach { known.add(it) }
    }

    /** Learns the identifier values from a key/value table (system properties, settings). */
    @Synchronized fun learnFrom(table: Map<String, String?>) {
        table.forEach { (k, v) -> if (ID_KEY.containsMatchIn(k)) learn(v) }
    }

    fun isSecretKey(key: String) = ID_KEY.containsMatchIn(key) || NAME_KEY.containsMatchIn(key)

    /** True for a key the wider net catches; see [RISKY_KEY]. Every secret key is also risky. */
    fun isRiskyKey(key: String) = RISKY_KEY.containsMatchIn(key) || isSecretKey(key)

    /** A value for a key: hidden outright for identifier keys, otherwise cleaned. */
    @Synchronized fun value(key: String, v: String?): String? = when {
        v == null -> null
        v.isEmpty() -> v
        isSecretKey(key) -> HIDDEN
        else -> text(v)
    }

    @Synchronized
    fun text(s: String): String {
        var r = s
        for (v in known) if (r.contains(v)) r = r.replace(v, HIDDEN)
        for (shape in listOf(MAC, MAC_GLUED, MAC_URL, MAC_DOTTED, MAC_BARE)) r = shape.replace(r) { alias(it.value) }
        return r
    }

    /** One alias per address, however it was written: only its last twelve hex digits count. */
    @Synchronized
    private fun alias(found: String): String {
        val digits = found.replace("%3A", "", ignoreCase = true).filter { it.isLetterOrDigit() }.uppercase().takeLast(12)
        return aliases.getOrPut(digits) { "[device ${aliases.size + 1}]" }
    }

    /** Forget the aliases (a new recording starts numbering from 1 again). */
    @Synchronized
    fun reset() = aliases.clear()
}
