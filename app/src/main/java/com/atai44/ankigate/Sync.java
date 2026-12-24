package com.atai44.ankigate;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Asking AnkiDroid to sync with AnkiWeb, within the limits it puts on that. */
final class Sync {
    static final String ACTION = "com.ichi2.anki.DO_SYNC";
    /** AnkiDroid refuses a sync request this soon after its last sync attempt, and says so in a notification of its own. */
    static final long REFUSED_MS = 2 * 60_000L;
    /** On top of that, so a request never lands a moment too early. */
    static final long MARGIN_MS = 5_000L;
    /** How long AnkiDroid gets to open its deck screen and start the sync. */
    static final long START_MS = 3_000L;
    /** How long the review screen waits for the sync before carrying on with the card it has. */
    static final long CAP_MS = 30_000L;
    /** A probe that took at least this long was held by a sync, so the sync ended when it answered. */
    static final long HELD_MS = 500L;
    /** A sync whose end we only guess (it hadn't started when probed, or was still running) may run this long. */
    static final long CUSHION_MS = 60_000L;
    /** An after-sync isn't waited for at all; allow it this long to finish before the next request. */
    static final long AFTER_CUSHION_MS = 2 * 60_000L;
    /** How long AnkiDroid's deck screen may take to come up for an after-sync (cold start). */
    private static final long POPUP_MS = 30_000L;
    private static volatile long popupUntil;

    /** True if AnkiDroid will accept a sync request now, given when we last asked (0 = never). */
    static boolean due(long lastSync, long now) { return now - lastSync >= REFUSED_MS + MARGIN_MS; }

    /** When AnkiDroid's sync ended, as far as we know: now if a sync held the probe, otherwise a cushion ahead. */
    static long endedAt(long now, boolean answered, long tookMs) {
        return answered && tookMs >= HELD_MS ? now : now + CUSHION_MS;
    }

    /** True if the setting is on, AnkiDroid will accept a sync request, and the phone is online. */
    static boolean wanted(Context context) {
        Prefs prefs = new Prefs(context);
        return prefs.sync() && due(prefs.lastSync(), System.currentTimeMillis()) && online(context);
    }

    /** Asks AnkiDroid to sync and waits up to CAP_MS for its collection to be free again; false if it wasn't asked, or is still busy. */
    static boolean syncAndWait(Context context) {
        if (!wanted(context) || !ask(context)) return false;
        popupUntil = SystemClock.elapsedRealtime() + START_MS + CAP_MS + POPUP_MS;
        try { Thread.sleep(START_MS); } catch (InterruptedException ignored) { }
        // AnkiDroid's provider blocks while a sync holds the collection, so this probe answers when the sync is over.
        // A CancellationSignal cannot end that wait: AnkiDroid's provider ignores it, so the wait runs on its own thread.
        long t0 = SystemClock.elapsedRealtime();
        boolean answered = within(() -> {
            try { return new Anki(context).answers(); } catch (RuntimeException e) { return false; }
        }, CAP_MS);
        long took = SystemClock.elapsedRealtime() - t0;
        new Prefs(context).setLastSync(endedAt(System.currentTimeMillis(), answered, took));
        popupUntil = 0;   // AnkiDroid's deck screen closes as soon as the sync is handed to its background worker
        return answered;
    }

    /** True while AnkiDroid's deck screen may be up for a sync we asked for. */
    static boolean popup() { return SystemClock.elapsedRealtime() < popupUntil; }

    /** The watcher saw an app other than AnkiDroid in front: whatever we asked AnkiDroid for is over. */
    static void popupGone() { if (popupUntil != 0) popupUntil = 0; }

    /** Asks AnkiDroid to sync without waiting; does nothing if AnkiDroid would refuse or the phone is offline. */
    static void after(Context context) {
        if (!wanted(context) || !ask(context)) return;
        new Prefs(context).setLastSync(System.currentTimeMillis() + AFTER_CUSHION_MS);
        popupUntil = SystemClock.elapsedRealtime() + POPUP_MS;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, "Syncing with AnkiWeb…", Toast.LENGTH_SHORT).show());
    }

    /** Runs {@code work} on its own daemon thread and waits up to {@code timeoutMs} for a true answer; false if none comes. */
    static boolean within(Callable<Boolean> work, long timeoutMs) {
        ExecutorService one = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "anki-sync-probe");
            t.setDaemon(true);
            return t;
        });
        try {
            return Boolean.TRUE.equals(one.submit(work).get(timeoutMs, TimeUnit.MILLISECONDS));
        } catch (TimeoutException | ExecutionException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            one.shutdownNow();
        }
    }

    /** Fires the selected Anki app's sync intent; false if it has no app to take it. */
    private static boolean ask(Context context) {
        String pkg = new Prefs(context).ankiPackage();
        String[] actions = pkg.equals(Anki.PACKAGE)
                ? new String[] {ACTION}
                : new String[] {pkg + ".DO_SYNC", ACTION};
        for (String action : actions) {
            try {
                context.startActivity(new Intent(action).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (RuntimeException ignored) { }
        }
        return false;
    }

    private static boolean online(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        Network network = cm == null ? null : cm.getActiveNetwork();
        NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
