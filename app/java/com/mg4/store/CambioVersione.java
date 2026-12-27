// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.7 «Installa questa versione»: ordine dei passi, senza Android (si prova con prove/logica/esegui.sh con passi
 * finti; nello Store i passi veri sono in StoreActivity). Due fasi:
 * <ol>
 *   <li>fase 1: (versione più vecchia: auto in P) → APK scaricato e controllato (sha256) → installazione tenendo i dati
 *       (con permesso di tornare indietro). Se Android rifiuta il ritorno indietro: serve disinstallare (si chiede
 *       conferma all'utente).</li>
 *   <li>fase 2, dopo «Continua»: di nuovo auto in P e APK controllato → per il launcher home originale MG riattivata
 *       e controllata PRIMA di disinstallare → disinstalla → installa → per il launcher di nuovo home predefinita.
 *       Se l'installazione non riesce, la home MG resta attiva.</li>
 * </ol>
 * Dopo un'installazione riuscita di una versione più vecchia dell'ultima, le versioni più nuove si segnano saltate.
 */
final class CambioVersione {
    /** Esiti. */
    static final int FATTO = 0, SERVE_DISINSTALLARE = 1, ERRORE = 2, ERRORE_HOME_MG = 3;
    /** Esiti dell'installazione con i dati. */
    static final int INST_OK = 0, INST_RIFIUTATA = 1, INST_ERRORE = 2;

    /** I passi veri (Android) o finti (prove). Ogni metodo ritorna null se va bene, altrimenti il motivo. */
    interface Passi {
        String marcia();

        String scaricaEControlla();

        int installaConDati();

        String riattivaHomeMg();

        boolean homeMgAttiva();

        String disinstalla();

        String installa();

        String homeLauncher();

        void salta(String versione);

        void log(String passo, String esito);
    }

    /** Cosa si vuole fare. */
    static final class Richiesta {
        final String app, scelta, installata, piuNuova;
        final boolean launcher, store;

        Richiesta(String app, String scelta, String installata, String piuNuova, boolean launcher, boolean store) {
            this.app = app;
            this.scelta = scelta;
            this.installata = installata;
            this.piuNuova = piuNuova;
            this.launcher = launcher;
            this.store = store;
        }

        /** Si torna indietro rispetto alla versione installata. */
        boolean indietro() {
            return installata != null && VersioniRegole.confronta(scelta, installata) < 0;
        }
    }

    /** Ultimo motivo di errore (per il messaggio e il log). */
    String motivo = "";

    int fase1(Passi p, Richiesta r) {
        motivo = "";
        if (r.indietro()) {
            String m = p.marcia();
            p.log("marcia", m == null ? "P" : m);
            if (m != null) return errore(m);
        }
        String a = p.scaricaEControlla();
        p.log("apk", a == null ? "scaricato e uguale al catalogo" : a);
        if (a != null) return errore(a);
        int i = p.installaConDati();
        p.log("installa con i dati", i == INST_OK ? "riuscita" : i == INST_RIFIUTATA ? "rifiutata da Android" : "errore");
        if (i == INST_OK) return fatto(p, r);
        if (i == INST_RIFIUTATA && r.indietro()) {
            if (r.store) return errore("lo Store non può disinstallarsi da solo per tornare indietro");
            return SERVE_DISINSTALLARE;
        }
        return errore("installazione non riuscita");
    }

    int fase2(Passi p, Richiesta r) {
        motivo = "";
        if (r.store) return errore("lo Store non può disinstallarsi da solo per tornare indietro");
        String m = p.marcia();
        p.log("marcia", m == null ? "P" : m);
        if (m != null) return errore(m);
        String a = p.scaricaEControlla();   // l'APK deve essere pronto e controllato PRIMA di disinstallare
        p.log("apk", a == null ? "scaricato e uguale al catalogo" : a);
        if (a != null) return errore(a);
        if (r.launcher) {
            String h = p.riattivaHomeMg();
            boolean ok = p.homeMgAttiva();
            p.log("home MG", (h == null ? "riattivata" : h) + " · attiva: " + (ok ? "sì" : "NO"));
            if (!ok) {
                motivo = "home originale MG non attiva: il launcher non si toglie";
                return ERRORE_HOME_MG;
            }
        }
        String d = p.disinstalla();
        p.log("disinstalla", d == null ? "riuscita" : d);
        if (d != null) return errore(d);
        String i = p.installa();
        p.log("installa", i == null ? "riuscita" : i);
        if (i != null) {
            if (r.launcher) p.log("home MG", "resta attiva: " + (p.homeMgAttiva() ? "sì" : "NO"));
            return errore(i);
        }
        if (r.launcher) {
            String h = p.homeLauncher();
            p.log("home launcher", h == null ? "rimessa predefinita" : h);
        }
        return fatto(p, r);
    }

    private int fatto(Passi p, Richiesta r) {
        if (r.piuNuova != null && VersioniRegole.confronta(r.scelta, r.piuNuova) < 0) {
            p.salta(r.piuNuova);   // così l'app non si riaggiorna subito; «Annulla salto» la riporta all'aggiornamento
            p.log("salta", r.piuNuova + " e le più vecchie");
        }
        return FATTO;
    }

    private int errore(String m) {
        motivo = m;
        return ERRORE;
    }
}
