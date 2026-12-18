package io.github.hiruna_e46.imoladeck

/** What a unit's region says about the car, for a first guess the driver then confirms. */
object Region {
    /**
     * Countries and territories that drive on the left, where cars are right-hand drive
     * (ISO 3166-1 alpha-2 codes). The US Virgin Islands drive on the left in left-hand-drive cars,
     * so they are not listed. A unit's region is often not the car's, so this is only a first guess.
     */
    private val LEFT_HAND_TRAFFIC = setOf(
        // Europe
        "GB", "IE", "MT", "CY", "IM", "JE", "GG",
        // Asia
        "JP", "IN", "LK", "PK", "BD", "NP", "BT", "MV", "TH", "MY", "SG", "BN", "ID", "TL", "HK", "MO",
        // Oceania
        "AU", "NZ", "PG", "FJ", "SB", "WS", "TO", "TV", "KI", "NR", "CK", "NU", "NF", "CX", "CC", "TK", "PN",
        // Africa
        "ZA", "NA", "BW", "ZW", "ZM", "MZ", "MW", "TZ", "KE", "UG", "LS", "SZ", "MU", "SC",
        // Americas and the Atlantic
        "JM", "BS", "BB", "TT", "GY", "SR", "AG", "DM", "GD", "KN", "LC", "VC", "BM", "KY", "VG", "AI", "MS", "TC", "FK", "SH",
    )

    /** True for right-hand drive, false for left-hand drive, null if [country] is empty or not a two-letter code. */
    fun rightHandDrive(country: String): Boolean? {
        val c = country.trim().uppercase()
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return null
        return c in LEFT_HAND_TRAFFIC
    }
}
