// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.6: prove senza Android delle regole nuove (officina comune, icone tema, finestra delle novità).
 * 0.4.7: salto delle versioni, versioni sconsigliate, «Altre versioni», marcia P, ordine dei passi del cambio di
 * versione (anche per il launcher, con passi finti).
 * Uso: prove/logica/esegui.sh   (finisce con "prova_logica: N casi, 0 errori")
 */
public final class ProvaLogica {
    private static int casi, errori;

    private static void controlla(String nome, boolean ok, String det) {
        casi++;
        if (!ok) errori++;
        System.out.println((ok ? "  ✓ " : "  ✗ ") + nome + (det.isEmpty() ? "" : " · " + det));
    }

    /** Passi finti del cambio di versione: registrano l'ordine. */
    private static final class Finti implements CambioVersione.Passi {
        final java.util.List<String> passi = new java.util.ArrayList<>();
        String marcia, apk, installa, disinstalla;
        int installaConDati = CambioVersione.INST_OK;
        boolean homeOk = true, homeMgAttiva;

        public String marcia() { passi.add("marcia"); return marcia; }
        public String scaricaEControlla() { passi.add("apk"); return apk; }
        public int installaConDati() { passi.add("installaConDati"); return installaConDati; }
        public String riattivaHomeMg() { passi.add("homeMg"); homeMgAttiva = homeOk; return homeOk ? null : "non riattivata"; }
        public boolean homeMgAttiva() { return homeMgAttiva; }
        public String disinstalla() { passi.add("disinstalla"); return disinstalla; }
        public String installa() { passi.add("installa"); return installa; }
        public String homeLauncher() { passi.add("homeLauncher"); return null; }
        public void salta(String v) { passi.add("salta:" + v); }
        public void log(String p, String e) { }
    }

    public static void main(String[] a) {
        long adesso = 1_800_000_000_000L;
        System.out.println("prova_logica (0.4.6)");

        // officina comune: lettura della chiave
        controlla("chiave vuota = spenta", !OfficinaRegole.attiva("", adesso) && OfficinaRegole.leggi("") == 0, "");
        controlla("chiave assente (null) = spenta", !OfficinaRegole.attiva(null, adesso), "");
        controlla("chiave «0» = spenta", !OfficinaRegole.attiva("0", adesso), "");
        controlla("chiave non valida = spenta", !OfficinaRegole.attiva("domani", adesso), "");
        controlla("ora passata = spenta", !OfficinaRegole.attiva(String.valueOf(adesso - 1), adesso), "");
        controlla("ora uguale ad adesso = spenta", !OfficinaRegole.attiva(String.valueOf(adesso), adesso), "");
        controlla("ora futura = attiva", OfficinaRegole.attiva(" " + (adesso + 60_000) + " ", adesso), "");

        // scelta 1/3/7 giorni
        controlla("1 giorno", OfficinaRegole.fineDopo(adesso, 1) == adesso + 86_400_000L, "");
        controlla("3 giorni", OfficinaRegole.fineDopo(adesso, 3) == adesso + 3 * 86_400_000L, "");
        controlla("7 giorni", OfficinaRegole.fineDopo(adesso, 7) == adesso + 7 * 86_400_000L, "");
        boolean rifiutato = false;
        try {
            OfficinaRegole.fineDopo(adesso, 2);
        } catch (IllegalArgumentException e) {
            rifiutato = true;
        }
        controlla("2 giorni non ammessi", rifiutato, "");

        // pulizia della chiave scaduta
        controlla("da pulire: ora passata", OfficinaRegole.daPulire(String.valueOf(adesso - 5), adesso), "");
        controlla("da pulire: valore non valido", OfficinaRegole.daPulire("xyz", adesso), "");
        controlla("non da pulire: vuota", !OfficinaRegole.daPulire("", adesso) && !OfficinaRegole.daPulire(null, adesso), "");
        controlla("non da pulire: «0»", !OfficinaRegole.daPulire("0", adesso), "");
        controlla("non da pulire: futura", !OfficinaRegole.daPulire(String.valueOf(adesso + 5), adesso), "");

        // meta-data e app MG4
        controlla("meta-data «1»/1/true = la segue", OfficinaRegole.segue("1") && OfficinaRegole.segue(1)
                && OfficinaRegole.segue(Boolean.TRUE), "");
        controlla("meta-data assente o «0» = non la conosce", !OfficinaRegole.segue(null) && !OfficinaRegole.segue("0")
                && !OfficinaRegole.segue(0), "");
        controlla("app MG4 per pacchetto o catalogo", OfficinaRegole.appMg4("com.mg4.clima", false)
                && OfficinaRegole.appMg4("it.mg4.x", false) && OfficinaRegole.appMg4("org.altro", true)
                && !OfficinaRegole.appMg4("com.drivehub.kamera", false), "");

        // icone tema
        int s;
        s = IconaScelta.scegli(true, true, true, true, true, true);
        controlla("installata MG4 con meta-data, tema chiaro → chiara dell'app", s == IconaScelta.APP_GIORNO, IconaScelta.nome(s));
        s = IconaScelta.scegli(false, true, true, true, true, true);
        controlla("installata MG4 con meta-data, tema scuro → android:icon", s == IconaScelta.APP_ICONA, IconaScelta.nome(s));
        s = IconaScelta.scegli(true, true, true, false, true, true);
        controlla("installata MG4 senza meta-data, tema chiaro → android:icon com'è", s == IconaScelta.APP_ICONA, IconaScelta.nome(s));
        s = IconaScelta.scegli(true, false, true, false, true, true);
        controlla("non installata, catalogo con chiara, tema chiaro → chiara del catalogo", s == IconaScelta.CATALOGO_GIORNO, IconaScelta.nome(s));
        s = IconaScelta.scegli(false, false, true, false, true, true);
        controlla("non installata, tema scuro → catalogo di sempre", s == IconaScelta.CATALOGO, IconaScelta.nome(s));
        s = IconaScelta.scegli(true, false, true, false, false, true);
        controlla("non installata senza chiara, tema chiaro → catalogo di sempre", s == IconaScelta.CATALOGO, IconaScelta.nome(s));
        s = IconaScelta.scegli(true, true, false, false, true, true);
        controlla("altro autore installato, tema chiaro → catalogo di sempre", s == IconaScelta.CATALOGO, IconaScelta.nome(s));
        s = IconaScelta.scegli(true, false, false, false, false, false);
        controlla("niente icone → simbolo", s == IconaScelta.SIMBOLO, IconaScelta.nome(s));
        controlla("variante sbagliata riconosciuta", !IconaScelta.varianteGiusta(IconaScelta.APP_ICONA, true, true, true, true)
                && IconaScelta.varianteGiusta(IconaScelta.APP_ICONA, true, true, true, false), "");

        // finestra delle novità
        controlla("novità: dopo un aggiornamento → mostra", NovitaRegole.decidi(15, 14, true, "") == NovitaRegole.MOSTRA, "");
        controlla("novità: prima installazione → no", NovitaRegole.decidi(15, 0, false, "") == NovitaRegole.PRIMA_INSTALLAZIONE, "");
        controlla("novità: già vista → no", NovitaRegole.decidi(15, 15, true, "") == NovitaRegole.GIA_VISTA, "");
        controlla("novità: chiamata → rimanda", NovitaRegole.decidi(15, 14, true, "chiamata") == NovitaRegole.RIMANDA, "");


        // ---------------------------------------------------------------- 0.4.7
        System.out.println("prova_logica (0.4.7)");
        controlla("confronto: 0.10.0 dopo 0.9.0", VersioniRegole.confronta("0.10.0", "0.9.0") > 0, "");
        controlla("confronto: 1.0.0 dopo 1.0.0-beta.22", VersioniRegole.confronta("1.0.0", "1.0.0-beta.22") > 0, "");
        controlla("confronto: beta.10 dopo beta.9", VersioniRegole.confronta("1.0.0-beta.10", "1.0.0-beta.9") > 0, "");
        controlla("confronto: uguali", VersioniRegole.confronta("2.0.1", "v2.0.1") == 0, "");

        // salto
        controlla("salto: stessa versione = saltata", VersioniRegole.saltata("0.3.6", "0.3.6", false), "");
        controlla("salto: versione più nuova = torna aggiornabile", !VersioniRegole.saltata("0.3.7", "0.3.6", false), "");
        controlla("salto: obbligatoria = non si salta", !VersioniRegole.saltata("0.3.6", "0.3.6", true), "");
        controlla("salto: annullato (vuoto) = aggiornabile", !VersioniRegole.saltata("0.3.6", "", false), "");
        controlla("obbligatorio: campo obbligatoria", VersioniRegole.obbligatorio(true, "", "0.1.0"), "");
        controlla("obbligatorio: sotto la minima", VersioniRegole.obbligatorio(false, "0.3.0", "0.2.9")
                && !VersioniRegole.obbligatorio(false, "0.3.0", "0.3.0"), "");
        controlla("chiave da svuotare quando installata = saltata o più nuova", VersioniRegole.daPulire("0.3.6", "0.3.6")
                && VersioniRegole.daPulire("0.3.7", "0.3.6") && !VersioniRegole.daPulire("0.3.5", "0.3.6"), "");
        // «Aggiorna tutto»: le app saltate restano fuori dalla coda (stessa regola di Item.refresh)
        String[][] app = {{"browser", "0.3.6", "0.3.6", "no"}, {"radio", "0.1.8", "0.1.7", "no"},
                {"energy", "0.2.7", "0.2.7", "sì"}, {"clima", "2.0.2", "", "no"}};
        StringBuilder coda = new StringBuilder();
        for (String[] x : app) if (!VersioniRegole.saltata(x[1], x[2], "sì".equals(x[3]))) coda.append(x[0]).append(' ');
        controlla("«Aggiorna tutto» salta le app saltate", coda.toString().trim().equals("radio energy clima"), coda.toString());

        // sconsigliate e «Altre versioni»
        java.util.List<String> sc68 = java.util.Arrays.asList("<2.0.0", "1.4.6");
        controlla("sconsigliate: <2.0.0 e 1.4.6", VersioniRegole.sconsigliata("1.4.5", sc68) && VersioniRegole.sconsigliata("1.4.6", sc68)
                && !VersioniRegole.sconsigliata("2.0.0", sc68), "");
        String sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        java.util.List<VersioniRegole.Versione> vv = new java.util.ArrayList<>();
        for (String v : new String[]{"0.1.1", "0.1.2", "0.1.3", "0.1.4", "0.1.5", "0.1.6", "0.1.7"})
            vv.add(new VersioniRegole.Versione(v, "apk/radio/versioni/MG4Radio-" + v + ".apk", 100, sha, ""));
        vv.add(new VersioniRegole.Versione("0.1.0", "apk/radio/versioni/x.apk", 100, "corto", ""));
        java.util.List<VersioniRegole.Versione> m = VersioniRegole.mostrabili(vv, java.util.Collections.singletonList("0.1.7"));
        StringBuilder ms = new StringBuilder();
        for (VersioniRegole.Versione v : m) ms.append(v.versione).append(' ');
        controlla("ultime 5, sconsigliata 0.1.7 esclusa", ms.toString().trim().equals("0.1.6 0.1.5 0.1.4 0.1.3 0.1.2"), ms.toString());
        controlla("senza sha256 valido = non mostrata", m.size() == 5, "");

        // marcia
        controlla("marcia: CarService P", MarciaRegole.decidi(4, MarciaRegole.ASSENTE, 0f) == MarciaRegole.P, "");
        controlla("marcia: CarService D", MarciaRegole.decidi(8, MarciaRegole.ASSENTE, 0f) == MarciaRegole.NON_P, "");
        controlla("marcia: SAIC P", MarciaRegole.decidi(MarciaRegole.ASSENTE, 1, Float.NaN) == MarciaRegole.P, "");
        controlla("marcia: P ma 5 km/h = non P", MarciaRegole.decidi(4, MarciaRegole.ASSENTE, 5f) == MarciaRegole.NON_P, "");
        controlla("marcia: niente da leggere = sconosciuta", MarciaRegole.decidi(MarciaRegole.ASSENTE, MarciaRegole.ASSENTE,
                Float.NaN) == MarciaRegole.SCONOSCIUTA, "");

        // ordine dei passi (passi finti)
        Finti f = new Finti();
        f.installaConDati = CambioVersione.INST_RIFIUTATA;
        CambioVersione cv = new CambioVersione();
        CambioVersione.Richiesta lr = new CambioVersione.Richiesta("launcher-swi68", "2.0.0", "2.0.1", "2.0.1", true, false);
        int e1 = cv.fase1(f, lr);
        controlla("launcher fase 1: rifiuto del ritorno con i dati → serve disinstallare", e1 == CambioVersione.SERVE_DISINSTALLARE,
                f.passi.toString());
        f.passi.clear();
        int e2 = cv.fase2(f, lr);
        String ord = String.join(">", f.passi);
        controlla("launcher fase 2: home MG attiva PRIMA di disinstallare", e2 == CambioVersione.FATTO
                && ord.indexOf("homeMg") < ord.indexOf("disinstalla") && ord.indexOf("marcia") < ord.indexOf("disinstalla")
                && ord.indexOf("apk") < ord.indexOf("disinstalla") && ord.endsWith("homeLauncher>salta:2.0.1"), ord);
        Finti g = new Finti();
        g.installa = "INSTALL_FAILED_INTERNAL_ERROR";
        int e3 = new CambioVersione().fase2(g, lr);
        String ord3 = String.join(">", g.passi);
        controlla("launcher: installazione fallita → home MG resta, niente home launcher né salto", e3 == CambioVersione.ERRORE
                && !ord3.contains("homeLauncher") && !ord3.contains("salta") && g.homeMgAttiva, ord3);
        Finti h = new Finti();
        h.homeOk = false;
        int e4 = new CambioVersione().fase2(h, lr);
        controlla("launcher: home MG non attiva → il launcher NON si toglie", e4 == CambioVersione.ERRORE_HOME_MG
                && !String.join(">", h.passi).contains("disinstalla"), String.join(">", h.passi));
        Finti k = new Finti();
        k.apk = "sha256 diverso";
        int e5 = new CambioVersione().fase2(k, lr);
        controlla("sha256 che non torna → niente disinstallazione né installazione", e5 == CambioVersione.ERRORE
                && !String.join(">", k.passi).contains("disinstalla") && !String.join(">", k.passi).contains("installa"), String.join(">", k.passi));
        Finti q = new Finti();
        q.marcia = "non in P";
        int e6 = new CambioVersione().fase1(q, lr);
        controlla("versione più vecchia non in P → non parte niente", e6 == CambioVersione.ERRORE
                && String.join(">", q.passi).equals("marcia"), String.join(">", q.passi));
        Finti w = new Finti();
        CambioVersione.Richiesta br = new CambioVersione.Richiesta("browser", "0.3.3", "0.3.4", "0.3.4", false, false);
        int e7 = new CambioVersione().fase1(w, br);
        controlla("ritorno con i dati riuscito → salto della 0.3.4", e7 == CambioVersione.FATTO
                && String.join(">", w.passi).endsWith("salta:0.3.4") && !String.join(">", w.passi).contains("disinstalla"),
                String.join(">", w.passi));
        Finti st = new Finti();
        st.installaConDati = CambioVersione.INST_RIFIUTATA;
        CambioVersione.Richiesta sr = new CambioVersione.Richiesta("store", "0.4.6", "0.4.7", "0.4.7", false, true);
        controlla("Store: senza ritorno con i dati non si disinstalla", new CambioVersione().fase1(st, sr) == CambioVersione.ERRORE
                && new CambioVersione().fase2(st, sr) == CambioVersione.ERRORE, "");

        // 0.4.8: officina comune di tutte le app (chi l'ha accesa, righe del log) e tema dal launcher
        long fine = adesso + 3 * 86_400_000L;
        controlla("mg4_officina_da: pacchetto valido", OfficinaRegole.da(" com.mg4.clima ").equals("com.mg4.clima"), "");
        controlla("mg4_officina_da: vuota o strana = sconosciuta", OfficinaRegole.da("").isEmpty() && OfficinaRegole.da(null).isEmpty()
                && OfficinaRegole.da("ciao mondo").isEmpty() && OfficinaRegole.da("1abc.x").isEmpty(), "");
        String r1 = OfficinaRegole.rigaCambio(0, String.valueOf(fine), "com.mg4.clima", adesso);
        controlla("log: accesa da un'altra app", r1 != null && r1.startsWith("accesa da com.mg4.clima fino al "), r1);
        controlla("log: nessun cambio, nessuna riga", OfficinaRegole.rigaCambio(fine, String.valueOf(fine), "com.mg4.clima", adesso) == null, "");
        String r2 = OfficinaRegole.rigaCambio(fine, "0", "com.mg4.radio", adesso);
        controlla("log: Termina da un'altra app", "spenta (Termina da com.mg4.radio)".equals(r2), r2);
        String r3 = OfficinaRegole.rigaCambio(adesso - 10, "0", "com.mg4.radio", adesso);
        controlla("log: scaduta", "spenta (scaduta)".equals(r3), r3);
        controlla("log: spenta e resta spenta", OfficinaRegole.rigaCambio(0, "", "", adesso) == null
                && OfficinaRegole.rigaCambio(0, "0", "com.mg4.store", adesso) == null, "");
        String r4 = OfficinaRegole.rigaCambio(fine, String.valueOf(fine + 86_400_000L), "", adesso);
        controlla("log: allungata da un'app sconosciuta", r4 != null && r4.startsWith("accesa da app sconosciuta"), r4);
        controlla("data del log in Locale.US", OfficinaRegole.dataLog(0).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"),
                OfficinaRegole.dataLog(0));
        controlla("italiano: «al 1/8/11» → «all'1/8/11»", "Attiva fino all'8 dicembre alle 10:00".equals(
                OfficinaRegole.elisione("Attiva fino al 8 dicembre alle 10:00"))
                && "Attiva fino al 18 dicembre alle 10:00".equals(OfficinaRegole.elisione("Attiva fino al 18 dicembre alle 10:00"))
                && OfficinaRegole.elisione("Attiva fino al 11 marzo alle 9:00").contains("all'11 "), "");
        TemaRegole.Scelta s1 = TemaRegole.scegli("giorno", "night", false);
        controlla("tema: launcher «giorno» vince sulla scelta dell'app", s1.giorno && s1.fonte == TemaRegole.LAUNCHER, "");
        TemaRegole.Scelta s2 = TemaRegole.scegli(" NOTTE ", "day", true);
        controlla("tema: launcher «notte» (maiuscole e spazi)", !s2.giorno && s2.fonte == TemaRegole.LAUNCHER, "");
        TemaRegole.Scelta s3 = TemaRegole.scegli("", "auto", false);
        controlla("tema: chiave vuota → sistema", !s3.giorno && s3.fonte == TemaRegole.SISTEMA, "");
        TemaRegole.Scelta s4 = TemaRegole.scegli("sera", "auto", true);
        controlla("tema: valore strano → sistema", s4.giorno && s4.fonte == TemaRegole.SISTEMA, "");
        TemaRegole.Scelta s5 = TemaRegole.scegli(null, "night", true);
        controlla("tema: launcher assente → scelta dell'app", !s5.giorno && s5.fonte == TemaRegole.SCELTA_APP, "");
        TemaRegole.Scelta s6 = TemaRegole.scegli("", "day", false);
        controlla("tema: launcher tolto («») → torna la scelta dell'app", s6.giorno && s6.fonte == TemaRegole.SCELTA_APP, "");
        controlla("tema: nomi delle fonti per il log", "launcher".equals(TemaRegole.nome(TemaRegole.LAUNCHER))
                && "sistema".equals(TemaRegole.nome(TemaRegole.SISTEMA)) && "scelta dell'app".equals(TemaRegole.nome(TemaRegole.SCELTA_APP)), "");

        System.out.println("prova_logica: " + casi + " casi, " + errori + " errori");
        System.exit(errori == 0 ? 0 : 1);
    }
}
