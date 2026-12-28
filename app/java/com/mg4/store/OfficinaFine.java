// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 0.4.8: allarme alla scadenza dell'officina comune (programmato da {@link Officina#programmaFine}). Rimette la chiave
 * a «0» se è scaduta e fa ripartire subito il controllo degli aggiornamenti rimandati (regola normale: notifica, in
 * Wi-Fi da soli solo a mano come sempre). Se nel frattempo qualcuno l'ha allungata, riprogramma l'allarme.
 */
public final class OfficinaFine extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!Avvio.sbloccato(c)) return;   // niente preferenze prima dello sblocco: ci pensa il controllo all'accensione
        try {
            Diag.init(c);
            Officina.pulisciScaduta(c, "allarme alla scadenza");
            if (Officina.attiva(c)) {
                Officina.programmaFine(c);   // allungata da un'altra app
            } else {
                UpdateJob.subito(c);
            }
        } catch (Throwable ignored) {
        }
    }
}
