package com.atai44.ankigate;

/** Asking AnkiDroid to sync with AnkiWeb, within the limits it puts on that. */
final class Sync {
    /** AnkiDroid refuses a sync request this soon after its last sync attempt, and says so in a notification of its own. */
    static final long REFUSED_MS = 2 * 60_000L;
    /** On top of that, so a request never lands a moment too early. */
    static final long MARGIN_MS = 5_000L;

    /** True if AnkiDroid will accept a sync request now, given when we last asked (0 = never). */
    static boolean due(long lastSync, long now) { return now - lastSync >= REFUSED_MS + MARGIN_MS; }
}
