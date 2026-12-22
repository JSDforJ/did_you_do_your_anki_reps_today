package com.atai44.ankigate;

import static org.junit.Assert.assertEquals;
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

    @Test public void aBlockedProbeGivesUpAtTheCap() {
        long t0 = System.nanoTime();
        boolean answered = Sync.within(() -> {
            Thread.sleep(10_000);
            return true;
        }, 100);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertFalse("the probe is abandoned at the cap", answered);
        assertTrue("without waiting for it: " + ms + " ms", ms < 2_000);
    }

    @Test public void aProbeThatAnswersInTimeCounts() {
        assertTrue(Sync.within(() -> true, 1_000));
        assertFalse("an answer that isn't true doesn't count", Sync.within(() -> false, 1_000));
        assertFalse("a probe that throws doesn't count", Sync.within(() -> {
            throw new IllegalStateException("provider gone");
        }, 1_000));
    }

    @Test public void theSyncsEndIsRecordedOnlyWhenTheProbeSawItHeld() {
        assertEquals(NOW, Sync.endedAt(NOW, true, Sync.HELD_MS));
        assertEquals(NOW, Sync.endedAt(NOW, true, 5_000));
        assertEquals("a free probe may mean the sync hadn't started yet", NOW + Sync.CUSHION_MS, Sync.endedAt(NOW, true, 20));
        assertEquals("waiting out the cap is still a guess", NOW + Sync.CUSHION_MS, Sync.endedAt(NOW, false, Sync.CAP_MS));
    }
}
