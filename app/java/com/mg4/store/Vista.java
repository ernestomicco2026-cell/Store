// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

/**
 * 0.4.4: prima di disinstallare MG4 Vista (com.mg4.cam360) la telecamera originale deve tornare come prima.
 *
 * MG4 Vista, mentre e' sana, spegne il ricevitore della retromarcia dell'originale
 * (com.saicmotor.hmi.aroundview/.car.CarBroadcastReceiver). Se la si toglie cosi', il ricevitore resta spento e in R
 * non si apre nessuna telecamera. Percio':
 *  1. lo Store manda a MG4 Vista il broadcast esplicito (ordinato) com.mg4.cam360.action.LASCIA_PRESA
 *     (MG4 Vista 0.0.7 in poi): Vista riaccende il ricevitore e risponde con setResultCode(Activity.RESULT_OK);
 *     con setResultData puo' aggiungere una frase per il log;
 *  2. si aspetta la risposta al massimo 3 secondi;
 *  3. se Vista non risponde (versione vecchia) o il ricevitore e' ancora spento, lo Store lo rimette a
 *     COMPONENT_ENABLED_STATE_DEFAULT da solo (ha la firma platform e il permesso CHANGE_COMPONENT_ENABLED_STATE).
 * Solo dopo si disinstalla. Riga di log: store.disinstalla = «cam360 · presa lasciata da Vista / rimessa dallo Store / errore».
 */
final class Vista {
    static final String PKG = "com.mg4.cam360";
    static final String ACTION_LEAVE = "com.mg4.cam360.action.LASCIA_PRESA";
    static final String ORIG_PKG = "com.saicmotor.hmi.aroundview";
    static final String ORIG_RECEIVER = ORIG_PKG + ".car.CarBroadcastReceiver";
    static final long WAIT_MS = 3000;
    /** Esito dell'ultima disinstallazione di MG4 Vista (per verifica.presa). */
    static final String PREF_LAST = "vista_presa_ultima";

    interface Done {
        /** Chiamata una volta sola, sul thread principale, con la frase per il log. */
        void done(String esito);
    }

    private Vista() {
    }

    static boolean isVista(Item it) {
        return PKG.equals(it.pkg);
    }

    /** Stato del ricevitore dell'originale in parole (per i log), o null se l'originale non c'e'. Solo lettura. */
    static String receiverState(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            ComponentName cn = new ComponentName(ORIG_PKG, ORIG_RECEIVER);
            pm.getReceiverInfo(cn, PackageManager.MATCH_DISABLED_COMPONENTS);
            switch (pm.getComponentEnabledSetting(cn)) {
                case PackageManager.COMPONENT_ENABLED_STATE_DEFAULT: return "normale";
                case PackageManager.COMPONENT_ENABLED_STATE_ENABLED: return "acceso";
                case PackageManager.COMPONENT_ENABLED_STATE_DISABLED: return "spento";
                default: return "spento (" + pm.getComponentEnabledSetting(cn) + ")";
            }
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean receiverOff(Context c) {
        String s = receiverState(c);
        return s != null && s.startsWith("spento");
    }

    /** Rimette il ricevitore dell'originale com'era di fabbrica. Ritorna null se va, altrimenti l'errore. */
    static String restoreReceiver(Context c) {
        try {
            c.getPackageManager().setComponentEnabledSetting(new ComponentName(ORIG_PKG, ORIG_RECEIVER),
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
            return receiverOff(c) ? "ancora spento" : null;
        } catch (Throwable e) {
            return e.getClass().getSimpleName();
        }
    }

    /** Chiede a MG4 Vista di lasciare la presa, aspetta fino a 3 s, poi controlla e se serve rimedia. */
    static void leaveHold(Context ctx, final Done cb) {
        final Context app = ctx.getApplicationContext();
        final Handler h = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};
        final Runnable[] timeout = new Runnable[1];
        final java.util.function.BiConsumer<Boolean, String> finish = (answered, note) -> {
            if (finished[0]) return;
            finished[0] = true;
            h.removeCallbacks(timeout[0]);
            String esito;
            if (receiverState(app) == null) {
                esito = (answered ? "presa lasciata da Vista" : "Vista non ha risposto") + " · telecamera originale assente";
            } else if (answered && !receiverOff(app)) {
                esito = "presa lasciata da Vista";
            } else {
                String err = restoreReceiver(app);
                if (err == null) esito = answered ? "presa lasciata da Vista, ricevitore rimesso anche dallo Store"
                        : "rimessa dallo Store (Vista non ha risposto)";
                else esito = "errore · ricevitore non rimesso (" + err + ")";
            }
            if (note != null && !note.isEmpty()) esito += " · Vista: " + note.replaceAll("[\\r\\n]+", " ");
            String now = receiverState(app);
            if (now != null) esito += " · ricevitore: " + now;
            cb.done(esito);
        };
        timeout[0] = () -> finish.accept(false, null);
        try {
            Intent i = new Intent(ACTION_LEAVE).setPackage(PKG)
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND);
            BroadcastReceiver result = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    // senza nessun ricevitore in Vista (versione vecchia) arriva subito il codice iniziale CANCELED
                    finish.accept(getResultCode() == Activity.RESULT_OK, getResultData());
                }
            };
            app.sendOrderedBroadcast(i, null, result, h, Activity.RESULT_CANCELED, null, null);
            h.postDelayed(timeout[0], WAIT_MS);
        } catch (Throwable e) {
            finish.accept(false, null);   // invio non riuscito: si fa come con una Vista vecchia
        }
    }
}
