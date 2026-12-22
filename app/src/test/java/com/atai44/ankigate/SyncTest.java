package com.atai44.ankigate;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class SyncTest {
    private static final long NOW = 1_700_000_000_000L;

    @Test public void syncingIsOffUntilTurnedOn() {
        assertFalse(Prefs.SYNC_DEFAULT);
    }

    @Test public void ankiDroidRefusesASyncForTwoMinutesAfterTheLastOne() {
        assertTrue("never synced", Sync.due(0, NOW));
        assertTrue("two minutes and the margin ago", Sync.due(NOW - Sync.REFUSED_MS - Sync.MARGIN_MS, NOW));
        assertFalse("two minutes ago", Sync.due(NOW - Sync.REFUSED_MS, NOW));
        assertFalse("a moment ago", Sync.due(NOW - 1_000, NOW));
    }

    @Test public void aSyncThatMayStillBeRunningIsNotDueAgain() {
        assertFalse("its record is a minute in the future", Sync.due(NOW + 60_000, NOW));
    }
}
