// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;

import java.util.List;

/**
 * 0.3.3 (issue SWI132 #5): alla chiusura lo Store torna all'app da cui era stato aperto, come MG4 Clima.
 * MAI l'intent HOME: con il launcher MG4 non predefinito porterebbe alla home originale.
 * <ol>
 *   <li>davanti il task dell'app da cui e' stato aperto (di solito il launcher MG4), se c'e' ancora;</li>
 *   <li>altrimenti il task piu' recente che non sia lo Store;</li>
 *   <li>se non si trova niente: lo Store va dietro (moveTaskToBack) e si chiude, e Android mostra l'app di prima.</li>
 * </ol>
 * Solo nomi di pacchetto nei log (dati tecnici).
 */
final class Ritorno {
    /** App da cui e' stato aperto lo Store ("-" = non si sa) e come (referrer, notifica, riapertura). */
    private static volatile String from = "-", via = "-";

    private Ritorno() {
    }

    /** All'apertura (onCreate / onNewIntent): chi ha aperto lo Store, letto dal referrer di Android. */
    static void onOpen(Activity a, String how) {
        String pkg = null;
        try {
            Uri r = a.getReferrer();
            if (r != null && "android-app".equals(r.getScheme())) pkg = r.getHost();
        } catch (Throwable ignored) {
        }
        if (pkg == null || pkg.isEmpty() || pkg.equals(a.getPackageName())) {
            // aperto dallo Store stesso (riapertura dopo l'aggiornamento, notifica) o da adb: si tiene l'app di prima se nota
            via = how + (pkg == null || pkg.isEmpty() ? ", senza app di provenienza" : ", dallo Store");
            return;
        }
        from = pkg;
        via = how;
    }

    static String from() {
        return from;
    }

    static String via() {
        return via;
    }

    /** Riporta davanti l'app di prima. L'attivita' chiama finish() subito dopo. Restituisce il testo per il log. */
    static String back(Activity a) {
        String opened = from;
        String note = null;
        if (!"-".equals(opened)) {
            int task = taskOf(a, opened);
            if (task >= 0 && toFront(a, task)) return opened + " davanti (task " + task + ")";
            note = task < 0 ? "task di " + opened + " non trovato" : "task di " + opened + " non spostabile";
        }
        String[] other = new String[1];
        int task = otherTask(a, other);
        if (task >= 0 && toFront(a, task)) {
            return other[0] + " davanti (task più recente, " + task + ")" + (note != null ? " · " + note : "");
        }
        boolean moved;
        try {
            moved = a.moveTaskToBack(true);
        } catch (Throwable e) {
            moved = false;
        }
        return (moved ? "app di prima (moveTaskToBack + finish)" : "app di prima (solo finish)")
                + (note != null ? " · " + note : "");
    }

    /** Si puo' leggere l'elenco delle app aperte (serve per tornare a quella di prima)? -1 = no, altrimenti quante. */
    @SuppressWarnings("deprecation")
    static int tasksVisible(Activity a) {
        try {
            List<ActivityManager.RunningTaskInfo> tasks =
                    ((ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(30);
            if (tasks == null) return -1;
            int n = 0;
            for (ActivityManager.RunningTaskInfo t : tasks) if (t.id != a.getTaskId()) n++;
            return n;
        } catch (Throwable e) {
            return -1;
        }
    }

    private static boolean toFront(Context c, int task) {
        try {
            ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).moveTaskToFront(task, 0);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static int taskOf(Activity a, String pkg) {
        try {
            List<ActivityManager.RunningTaskInfo> tasks =
                    ((ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(30);
            int mine = a.getTaskId();
            for (ActivityManager.RunningTaskInfo t : tasks) {
                if (t.id == mine) continue;
                if ((t.baseActivity != null && pkg.equals(t.baseActivity.getPackageName()))
                        || (t.topActivity != null && pkg.equals(t.topActivity.getPackageName()))) return t.id;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** Task piu' recente che non sia lo Store. */
    @SuppressWarnings("deprecation")
    private static int otherTask(Activity a, String[] pkgOut) {
        try {
            List<ActivityManager.RunningTaskInfo> tasks =
                    ((ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(30);
            int mine = a.getTaskId();
            for (ActivityManager.RunningTaskInfo t : tasks) {
                if (t.id == mine || t.topActivity == null) continue;
                String p = t.topActivity.getPackageName();
                if (p.equals(a.getPackageName())) continue;
                pkgOut[0] = p;
                return t.id;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }
}
