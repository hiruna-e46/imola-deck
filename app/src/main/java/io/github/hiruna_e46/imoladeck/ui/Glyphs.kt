package io.github.hiruna_e46.imoladeck.ui

/**
 * Glyphs as SVG path data on a 24x24 grid. [Glyph] draws them: most as a 1.8 round stroke, the
 * solid shapes in [FILLED] filled.
 */
object Glyphs {
    const val CARPLAY = "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z M10 9l5 3-5 3z"
    const val RADIO = "M4 9h16v11H4z M8 9l9-5 M6 14.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0 M14 13h3 M14 16h3"
    const val NOTE = "M9 18V6l11-2v12 M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M14 16a3 3 0 1 0 6 0a3 3 0 1 0-6 0"
    const val APPS = "M4 4h6v6H4z M14 4h6v6h-6z M4 14h6v6H4z M14 14h6v6h-6z"

    /** A gear with eight squared teeth. */
    const val GEAR = "M10.19 5.24L10.42 2.53A9.6 9.6 0 0 1 13.58 2.53L13.81 5.24A7 7 0 0 1 15.50 5.94L17.57 4.18A9.6 9.6 0 0 1 19.82 6.43L18.06 8.50A7 7 0 0 1 18.76 10.19L21.47 10.42A9.6 9.6 0 0 1 21.47 13.58L18.76 13.81A7 7 0 0 1 18.06 15.50L19.82 17.57A9.6 9.6 0 0 1 17.57 19.82L15.50 18.06A7 7 0 0 1 13.81 18.76L13.58 21.47A9.6 9.6 0 0 1 10.42 21.47L10.19 18.76A7 7 0 0 1 8.50 18.06L6.43 19.82A9.6 9.6 0 0 1 4.18 17.57L5.94 15.50A7 7 0 0 1 5.24 13.81L2.53 13.58A9.6 9.6 0 0 1 2.53 10.42L5.24 10.19A7 7 0 0 1 5.94 8.50L4.18 6.43A9.6 9.6 0 0 1 6.43 4.18L8.50 5.94A7.0 7.0 0 0 1 10.19 5.24z M9.0 12a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0z"
    const val VIDEO = "M3 6h13v12H3z M16 10l5-3v10l-5-3z"
    const val BLUETOOTH = "M7 7l10 10-5 4V3l5 4L7 17"
    const val EQ = "M5 20V11 M5 7V4 M12 20v-5 M12 11V4 M19 20v-3 M19 13V4 M3 9h4 M10 13h4 M17 15h4"
    const val FILES = "M3 6h6l2 2h10v11H3z"
    const val GALLERY = "M3 5h18v14H3z M3 16l5-5 4 4 3-3 6 6 M15 9a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0"
    const val CAR = "M5 16l1.5-5a2 2 0 0 1 1.9-1.4h7.2a2 2 0 0 1 1.9 1.4L19 16 M4 16h16v3H4z M7 19v2 M17 19v2"
    const val WHEEL = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M3.5 11h17 M12 14v7 M9 14h6"
    const val STORE = "M5 8h14l-1 12H6z M9 8V6a3 3 0 0 1 6 0v2"
    const val PHONE = "M8 3h8a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z M11 18h2"
    const val PROFILE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M12 7.5a3 3 0 1 0 0 6a3 3 0 1 0 0-6z M6.5 18.2a6.5 6.5 0 0 1 11 0"
    const val LOCK = "M6 11h12v9H6z M8.5 11V8a3.5 3.5 0 0 1 7 0v3"
    const val CLOSE = "M6 6l12 12 M18 6L6 18"
    const val UNDO = "M9 7L4.5 11.5L9 16 M4.5 11.5h10a5 5 0 0 1 0 10h-3"

    /** A bin with its lid: clear or delete (Discover's Clear, Clear crash, My car's Remove photo). */
    const val BIN = "M4 7h16 M9.5 7V4.5h5V7 M6.5 7l1 12.5h9L17.5 7 M10 11v5.5 M14 11v5.5"

    /** Read again: a circular arrow, for Refresh in Diagnostics and Read again in Unit check. */
    const val REFRESH = "M20 12a8 8 0 1 1-2.34-5.66L20 9 M20 4v5h-5"
    const val INFO = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M12 11v6 M12 7.6v0.4"
    const val CHECK = "M5 12.5l4.5 4.5L19 7.5"
    const val ENGINE = "M4 10h3l2-3h6v3h3v8h-3l-2 2H9l-2-3H4z M18 12h2v4h-2"
    const val HOME = "M12 3l9 8h-3v9h-5v-6h-2v6H6v-9H3z"
    const val CHEVRON = "M9 6l6 6-6 6"
    const val PREV = "M6 5h2v14H6z M20 5v14L9 12z"
    const val PLAY = "M7 5l12 7-12 7z"
    const val PAUSE = "M7 5h3.5v14H7z M13.5 5H17v14h-3.5z"
    const val NEXT = "M16 5h2v14h-2z M4 5v14l11-7z"

    /** Stop: a filled square, for Discover's Stop key. */
    const val STOP = "M6.5 6.5h11v11h-11z"
    const val MUSIC = "M9 18V6l11-2v12 M9 18a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0z M20 16a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0z"
    const val DISPLAY = "M3 5h18v12H3z M8 21h8 M12 17v4"
    const val HOME_OUTLINE = "M4 11l8-7 8 7v9h-5v-6h-6v6H4z"
    const val POWER = "M12 3v8 M7 6.5a8 8 0 1 0 10 0"
    const val SLIDERS = "M5 6h14 M5 12h14 M5 18h14 M9 4v4 M15 10v4 M11 16v4"
    const val QUICK = "M8 4.5h8a3.5 3.5 0 0 1 0 7H8a3.5 3.5 0 0 1 0-7z M8 12.5h8a3.5 3.5 0 0 1 0 7H8a3.5 3.5 0 0 1 0-7z M15.5 6.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z M8.5 14.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z"
    const val WIFI = "M2.5 9a14 14 0 0 1 19 0 M5.5 12.3a9.5 9.5 0 0 1 13 0 M8.6 15.6a5 5 0 0 1 6.8 0 M12 19h0.01"
    const val HOTSPOT = "M12 12h0.01 M8.5 15.5a5 5 0 0 1 0-7 M15.5 8.5a5 5 0 0 1 0 7 M5.6 18.4a9 9 0 0 1 0-12.8 M18.4 5.6a9 9 0 0 1 0 12.8"
    const val SOUND = "M4 9h4l5-4v14l-5-4H4z M16.5 8.5a5 5 0 0 1 0 7 M19 6a8.5 8.5 0 0 1 0 12"

    /** Leaves Imola Deck for one of the unit's own pages. */
    const val OPEN = "M14 4h6v6 M20 4l-9 9 M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"
    const val MOON = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"
    const val CARD = "M3 6h18v12H3z M7 10h4 M7 14h10"

    /** A page with a folded corner and two lines: the Unit report. */
    const val REPORT = "M6 3h9l4 4v14H6z M14 3v5h5 M9 12h7 M9 16h7"
    const val CLOCK = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M12 7v5l3 2"
    const val GLOBE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M3 12h18 M12 3c2.5 2.5 3.8 5.5 3.8 9s-1.3 6.5-3.8 9c-2.5-2.5-3.8-5.5-3.8-9S9.5 5.5 12 3z"
    const val PERSON = "M12 3.5a1.8 1.8 0 1 0 0 3.6a1.8 1.8 0 1 0 0-3.6z M5 9l7 1.5L19 9 M12 10.5V15 M12 15l-3 6 M12 15l3 6"
    const val CAMERA = "M3 7h4l2-3h6l2 3h4v12H3z M12 10a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z"

    /** Back, as the bar in other apps and the first run draw it. */
    const val RETURN = "M10 6l-6 6 6 6 M4 12h11a5 5 0 0 1 0 10h-3"
    const val PHONES = "M5 6h7a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z M16 3h4a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-4"

    /** This unit's headlights line, and the marks for "not seen yet" and "not on this unit". */
    const val HEADLIGHT = "M10 5a7 7 0 0 0 0 14h1V5z M15 7.5h5.5 M15 12h5.5 M15 16.5h5.5"
    const val WAITING = "M12 4a8 8 0 1 0 8 8 M12 7.5V12l3 2"
    const val DASH = "M6 12h12"

    /** The Navigation role's face in All apps. */
    const val MAP = "M9 4L3 6.5v13.5l6-2.5 6 2.5 6-2.5V4l-6 2.5z M9 4v13.5 M15 6.5V20"

    /** Discover's mark keys. */
    const val PIN = "M9 3.5h6 M10 3.5v5.5l-3.5 4h11L14 9V3.5 M12 13v7.5"

    /** Unit check's "Show bar here" and "Hide bar here". */
    const val EYE = "M2.5 12s3.5-6.5 9.5-6.5 9.5 6.5 9.5 6.5-3.5 6.5-9.5 6.5S2.5 12 2.5 12z M12 9.3a2.7 2.7 0 1 0 0 5.4a2.7 2.7 0 1 0 0-5.4z"
    const val EYE_OFF = "$EYE M4 4l16 16"

    /**
     * The glyphs a key (FlatKey, SecondaryButton, PrimaryButton) draws filled rather than stroked.
     * Only STOP: NEXT stays an outline on keys such as Skip set-up and Run test; the media keys fill
     * PREV, PLAY, PAUSE and NEXT themselves.
     */
    val FILLED: Set<String> = setOf(STOP)
}
