// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 0.4.6: all'avvio dell'auto, se la chiave dell'officina comune contiene un'ora già passata, la rimette a «0».
 * 0.4.8: se è attiva, una riga al giorno nel log e l'allarme alla scadenza.
 */
public final class OfficinaAvvio extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (i == null || !Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        if (!Avvio.sbloccato(c)) return;   // 0.4.7: niente preferenze prima dello sblocco
        try {
            Diag.init(c);
            Officina.pulisciScaduta(c, "avvio dell'auto");
            Officina.notaCambio(c, "avvio dell'auto");
            Officina.rigaDelGiorno(c, "avvio dell'auto");
            Officina.programmaFine(c);   // 0.4.8: allarme alla scadenza (gli allarmi non sopravvivono al riavvio)
        } catch (Throwable ignored) {
        }
    }
}
