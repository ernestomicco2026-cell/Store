// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 0.4.6: all'avvio dell'auto, se la chiave dell'officina comune contiene un'ora già passata, la rimette a «0». */
public final class OfficinaAvvio extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (i == null || !Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        if (!Avvio.sbloccato(c)) return;   // 0.4.7: niente preferenze prima dello sblocco
        try {
            Diag.init(c);
            if (!Officina.pulisciScaduta(c, "avvio dell'auto") && Officina.attiva(c)) {
                Diag.line("officina.comune", "attiva all'avvio · fino a " + Officina.dataLog(Officina.fine(c)));
            }
        } catch (Throwable ignored) {
        }
    }
}
