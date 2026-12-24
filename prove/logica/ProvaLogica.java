// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.6: prove senza Android delle regole nuove (officina comune, icone tema, finestra delle novità).
 * Uso: prove/logica/esegui.sh   (finisce con "prova_logica: N casi, 0 errori")
 */
public final class ProvaLogica {
    private static int casi, errori;

    private static void controlla(String nome, boolean ok, String det) {
        casi++;
        if (!ok) errori++;
        System.out.println((ok ? "  ✓ " : "  ✗ ") + nome + (det.isEmpty() ? "" : " · " + det));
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

        System.out.println("prova_logica: " + casi + " casi, " + errori + " errori");
        System.exit(errori == 0 ? 0 : 1);
    }
}
