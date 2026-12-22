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
    /** A sync we don't wait for may take this long, so its record is pushed this far ahead. */
    static final long CUSHION_MS = 60_000L;
    private static final long POPUP_MS = 10_000L;
    private static volatile long popupUntil;

    /** True if AnkiDroid will accept a sync request now, given when we last asked (0 = never). */
    static boolean due(long lastSync, long now) { return now - lastSync >= REFUSED_MS + MARGIN_MS; }

    /** True if the setting is on, AnkiDroid will accept a sync request, and the phone is online. */
    static boolean wanted(Context context) {
        Prefs prefs = new Prefs(context);
        return prefs.sync() && due(prefs.lastSync(), System.currentTimeMillis()) && online(context);
    }

    /** Asks AnkiDroid to sync and waits until its collection is free again. False if it wasn't asked, or is still busy after CAP_MS. */
    static boolean syncAndWait(Context context) {
        if (!wanted(context) || !ask(context)) return false;
        popupUntil = SystemClock.elapsedRealtime() + START_MS + CAP_MS + POPUP_MS;
        try { Thread.sleep(START_MS); } catch (InterruptedException ignored) { }
        // AnkiDroid's provider blocks while a sync holds the collection: this returns when the sync is over.
        boolean free = new Anki(context).answers(CAP_MS);
        new Prefs(context).setLastSync(System.currentTimeMillis() + (free ? 0 : CUSHION_MS));
        return free;
    }

    /** True while AnkiDroid's deck screen may be up because we asked it to sync. */
    static boolean popup() { return SystemClock.elapsedRealtime() < popupUntil; }

    /** Asks AnkiDroid to sync without waiting; does nothing if AnkiDroid would refuse or the phone is offline. */
    static void after(Context context) {
        if (!wanted(context) || !ask(context)) return;
        new Prefs(context).setLastSync(System.currentTimeMillis() + CUSHION_MS);
        popupUntil = SystemClock.elapsedRealtime() + POPUP_MS;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, "Syncing with AnkiWeb…", Toast.LENGTH_SHORT).show());
    }

    /** Fires AnkiDroid's sync intent; false if it has no app to take it. */
    private static boolean ask(Context context) {
        try {
            context.startActivity(new Intent(ACTION).setPackage(Anki.PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean online(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        Network network = cm == null ? null : cm.getActiveNetwork();
        NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
