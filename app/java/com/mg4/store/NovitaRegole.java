// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.6 regola comune della finestra delle novità, senza Android (si prova con prove/logica/esegui.sh).
 * Compare solo la prima volta che lo Store si apre dopo un aggiornamento (non alla prima installazione), una volta per
 * versione; mai sopra telecamera, chiamata o un'altra finestra davanti, e non durante l'officina comune: si rimanda.
 */
final class NovitaRegole {
    static final int MOSTRA = 0, GIA_VISTA = 1, PRIMA_INSTALLAZIONE = 2, RIMANDA = 3;

    private NovitaRegole() {
    }

    /**
     * @param codice        codice della versione in uso
     * @param vista         ultimo codice per cui le novità sono state viste (0 = mai)
     * @param aggiornata    l'app è stata aggiornata (data di aggiornamento diversa da quella di installazione)
     * @param motivoRinvio  "" se si può mostrare adesso, altrimenti il motivo (chiamata, finestra, officina)
     */
    static int decidi(int codice, int vista, boolean aggiornata, String motivoRinvio) {
        if (vista >= codice) return GIA_VISTA;
        if (!aggiornata) return PRIMA_INSTALLAZIONE;
        if (motivoRinvio != null && !motivoRinvio.isEmpty()) return RIMANDA;
        return MOSTRA;
    }
}
