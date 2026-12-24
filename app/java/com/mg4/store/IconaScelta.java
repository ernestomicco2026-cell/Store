// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.6 regola comune delle icone tema, senza Android (si prova con prove/logica/esegui.sh): quale icona mostrare per
 * un'app nella griglia e nella scheda.
 * - App MG4 installate: col tema chiaro l'icona del meta-data mg4.icona_giorno, col tema scuro android:icon; senza
 *   meta-data android:icon com'è.
 * - App del catalogo non installate (e app di altri autori, anche installate): l'immagine del catalogo; col tema chiaro
 *   la versione chiara del catalogo (campo icona_giorno) se c'è, per le app MG4; altrimenti quella di sempre.
 * - Se non c'è niente: il simbolo predefinito.
 */
final class IconaScelta {
    static final int SIMBOLO = 0, APP_GIORNO = 1, APP_ICONA = 2, CATALOGO_GIORNO = 3, CATALOGO = 4;

    private IconaScelta() {
    }

    /**
     * @param giorno      tema chiaro in uso
     * @param installata  l'app è installata sull'auto
     * @param mg4         app MG4 (com.mg4.*, it.mg4.* o di ernestomicco2026-cell nel catalogo)
     * @param metaGiorno  l'app installata ha il meta-data mg4.icona_giorno (leggibile)
     * @param catGiorno   il catalogo ha la versione chiara già scaricata
     * @param cat         il catalogo ha l'icona di sempre già scaricata
     */
    static int scegli(boolean giorno, boolean installata, boolean mg4, boolean metaGiorno, boolean catGiorno, boolean cat) {
        if (installata && mg4) return giorno && metaGiorno ? APP_GIORNO : APP_ICONA;
        if (giorno && mg4 && catGiorno) return CATALOGO_GIORNO;
        if (cat) return CATALOGO;
        return SIMBOLO;
    }

    /** true se la scelta è nella variante giusta per il tema (per verifica.icone): ✗ se un'app con meta-data è sbagliata. */
    static boolean varianteGiusta(int scelta, boolean giorno, boolean installata, boolean mg4, boolean metaGiorno) {
        if (installata && mg4 && metaGiorno) return scelta == (giorno ? APP_GIORNO : APP_ICONA);
        return true;
    }

    static String nome(int scelta) {
        switch (scelta) {
            case APP_GIORNO: return "app chiara";
            case APP_ICONA: return "app android:icon";
            case CATALOGO_GIORNO: return "catalogo chiara";
            case CATALOGO: return "catalogo";
            default: return "simbolo";
        }
    }
}
