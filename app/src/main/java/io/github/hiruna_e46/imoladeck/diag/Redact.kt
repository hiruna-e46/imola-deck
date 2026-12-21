package io.github.hiruna_e46.imoladeck.diag

/**
 * Hides identifiers before anything reaches the Discover screen or a saved log:
 * the unit's serial number, its Android ID and other per-device secrets, the names and
 * passwords held in settings, every Bluetooth / Wi-Fi hardware address (the unit's own
 * and any phone's), and phone numbers and people's names in broadcasts.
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

    /**
     * Broadcast extras that hold a person's details: a caller's or a contact's number or name, a
     * paired phone's name (android.bluetooth.device.extra.NAME), a Wi-Fi network (its name, and
     * Android 9's networkInfo, wifiInfo and extraInfo, whose text holds it). A name of a package,
     * class, app, file, radio station, track or the like is not a person's and stays, and so do a
     * track's, a preset's or a channel's number and a headphone's state.
     */
    private val PERSON_EXTRA = Regex(
        "(?i)(" +
            "(?<!(package|pkg|class|app|component|action|file|process|iface|interface|station|ps|program|track|song|artist|" +
            "album|band|preset|channel|codec|model|product|service|profile)[._]?)name\$" +
            "|(incoming|outgoing|phone|caller|contact|tel|sender|recipient)[._]?number|^number\$" +
            "|(?<!head)phone|caller(?![._]?(package|pkg|uid))|contact|ssid|extra_?info\$|network_?info\$|wifi_?info\$" +
            ")",
    )

    /** A Wi-Fi network's name in the text Android 9 writes for a NetworkInfo or a WifiInfo. */
    private val NETWORK_NAME = Regex("(?i)(\\b(?:extra|b?ssid): )(\"[^\"]*\"|[^,\\]]*)")

    /**
     * A phone number written the international way ("+44 7700 900123"). Only with the plus: a run
     * of digits alone is far more often a build number, a version or a time.
     */
    private val PHONE_PLUS = Regex("(?<![0-9A-Za-z+])\\+\\d[\\d -]{6,}\\d(?!\\d)")

    /** A number written after a key that names one ("incoming_number=07700900123", "tel:07700…"). */
    private val PHONE_KEYED = Regex("(?i)((?:number|phone|caller|contact|tel)[0-9A-Za-z_.]*\\s*[=:]\\s*)\\+?\\d[\\d -]{6,}\\d(?!\\d)")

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

    /** True for a broadcast extra whose value is a person's: see [PERSON_EXTRA]. */
    fun isPersonExtra(key: String) = PERSON_EXTRA.containsMatchIn(key)

    /** A broadcast extra's value: hidden outright for identifier keys and a person's details, otherwise cleaned. */
    @Synchronized fun extra(key: String, v: String?): String? = when {
        v == null -> null
        v.isEmpty() -> v
        isSecretKey(key) || isPersonExtra(key) -> HIDDEN
        else -> text(v)
    }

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
        r = NETWORK_NAME.replace(r) { it.groupValues[1] + HIDDEN }
        r = PHONE_KEYED.replace(r) { it.groupValues[1] + HIDDEN }
        r = PHONE_PLUS.replace(r, HIDDEN)
        return r
    }

    /** One alias per address, however it was written: only its last twelve hex digits count. */
    @Synchronized
    private fun alias(found: String): String {
        val digits = found.replace("%3A", "", ignoreCase = true).filter { it.isLetterOrDigit() }.uppercase().takeLast(12)
        return aliases.getOrPut(digits) { "[device ${aliases.size + 1}]" }
    }

    /**
     * Forget the aliases. The app itself keeps them for as long as it runs, so a phone keeps its
     * label across recordings, clears and saved logs; the tests start each case afresh.
     */
    @Synchronized
    fun reset() = aliases.clear()
}
