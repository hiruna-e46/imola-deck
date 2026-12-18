package io.github.hiruna_e46.imoladeck

/** Which media session the Music card follows. */
object MusicPick {
    /**
     * One media session as Android lists it. [titled] is true when it has a song title to show;
     * [since] is when it last started playing (see [startedAt]; larger is later).
     */
    data class Session(val pkg: String, val playing: Boolean, val titled: Boolean, val since: Long = 0L)

    /**
     * The index in [sessions] to follow, or -1 for none. Android lists sessions most recent first.
     *
     * A session can take the card when it is playing and has a title. While the session at
     * [current] (an index, or -1) is playing, or is paused with its song still on Home ([held]),
     * only a session that started playing after it takes over. So an app that always reports
     * "playing" (a radio, say) does not take the card the moment Bluetooth music is paused, and a
     * gap in the title between two songs does not hand the card to another app and back.
     *
     * Otherwise the session that started playing last wins, on a tie the one Android lists first.
     * When none can take the card it stays with [current], whatever state that is in: showing or
     * hiding it is then decided by its own state.
     *
     * Packages in [skip] are never picked.
     */
    fun choose(sessions: List<Session>, current: Int, skip: Set<String> = emptySet(), held: Boolean = false): Int {
        val cur = sessions.getOrNull(current)
        val keeps = cur != null && (cur.playing || held)
        val best = sessions.withIndex()
            .filter { (i, s) -> i != current && s.playing && s.titled && s.pkg !in skip }
            .filter { (_, s) -> !keeps || s.since > cur!!.since }
            .maxByOrNull { it.value.since }
        return best?.index ?: current
    }

    /**
     * When a session counts as having started playing: [now] at the moment it goes from not
     * playing to playing, else [previous]. A session that was already playing when the launcher
     * first got the list ([firstSnapshot]) gets 1, the earliest time there is, because nothing is
     * known about which of those started first; Android's order then decides between them.
     */
    fun startedAt(wasPlaying: Boolean, isPlaying: Boolean, previous: Long, now: Long, firstSnapshot: Boolean): Long =
        if (isPlaying && !wasPlaying) (if (firstSnapshot) 1L else now) else previous
}
