// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.8, regola comune «tema dal launcher» (senza Android: si prova con prove/logica/esegui.sh).
 * I 4 launcher scrivono Settings.Global «mg4_tema» = «giorno» o «notte» a ogni cambio di tema e «» quando smettono di
 * decidere (officina, home MG tornata predefinita, launcher tolto). Il launcher «c'è» quando la chiave vale «giorno» o
 * «notte»: allora decide lui e la scelta del tema dello Store si nasconde (resta salvata). Con la chiave vuota o con un
 * altro valore vale la scelta dello Store (Giorno / Notte) o, in «Come il launcher», il tema del sistema (uiMode).
 */
final class TemaRegole {
    static final String CHIAVE = "mg4_tema";
    static final String GIORNO = "giorno", NOTTE = "notte";
    /** Da dove viene il tema in uso (per i log e per la riga in Aspetto e lingua). */
    static final int LAUNCHER = 1, SISTEMA = 2, SCELTA_APP = 3;

    private TemaRegole() {
    }

    /** Risultato: tema di giorno sì/no e fonte. */
    static final class Scelta {
        final boolean giorno;
        final int fonte;

        Scelta(boolean giorno, int fonte) {
            this.giorno = giorno;
            this.fonte = fonte;
        }
    }

    /** true se il valore della chiave dice che c'è MG4 Launcher («giorno» o «notte», maiuscole e spazi ammessi). */
    static boolean launcher(String chiave) {
        String v = chiave == null ? "" : chiave.trim().toLowerCase(java.util.Locale.ROOT);
        return GIORNO.equals(v) || NOTTE.equals(v);
    }

    /**
     * chiave = valore di «mg4_tema»; sceltaApp = scelta salvata dello Store («auto», «day», «night»); sistemaGiorno = il
     * tema del sistema (uiMode) è quello chiaro.
     */
    static Scelta scegli(String chiave, String sceltaApp, boolean sistemaGiorno) {
        if (launcher(chiave)) return new Scelta(GIORNO.equals(chiave.trim().toLowerCase(java.util.Locale.ROOT)), LAUNCHER);
        if ("day".equals(sceltaApp)) return new Scelta(true, SCELTA_APP);
        if ("night".equals(sceltaApp)) return new Scelta(false, SCELTA_APP);
        return new Scelta(sistemaGiorno, SISTEMA);
    }

    /** Nome della fonte per i log: launcher, sistema, scelta dell'app. */
    static String nome(int fonte) {
        return fonte == LAUNCHER ? "launcher" : fonte == SCELTA_APP ? "scelta dell'app" : "sistema";
    }
}
