// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

/**
 * 0.4.6: regole della modalità officina comune, senza Android (si provano con prove/logica/esegui.sh).
 * Contratto tra le app MG4 (0.4.8, regola officina comune: uguale in tutte le app, non cambiarlo):
 * - Settings.Global «mg4_officina_fino» = ora di fine in millisecondi UTC, scritta come testo. Vuota, «0», non numerica
 *   o già passata = officina spenta. Dalla 0.4.8 qualunque app MG4 può accenderla e spegnerla, non solo lo Store.
 * - Settings.Global «mg4_officina_da» = pacchetto dell'app che l'ha cambiata per ultima (accesa o terminata): mentre è
 *   attiva è chi l'ha accesa. Solo per i log e per il riquadro, facoltativa.
 * - meta-data «mg4.officina_comune» = 1 nel manifest di chi la segue.
 */
final class OfficinaRegole {
    /** Nome della chiave in Settings.Global (uguale in tutte le app). */
    static final String CHIAVE = "mg4_officina_fino";
    /** 0.4.8: pacchetto dell'app che l'ha accesa (o terminata per ultima). */
    static final String CHIAVE_DA = "mg4_officina_da";
    /** Meta-data del manifest con cui un'app dichiara di seguire l'officina comune (valore «1»). */
    static final String META = "mg4.officina_comune";
    /** Scelte offerte (come il launcher), in giorni. */
    static final int[] GIORNI = {1, 3, 7};
    static final long GIORNO_MS = 24L * 3600_000L;

    private OfficinaRegole() {
    }

    /** Ora di fine scritta nella chiave; 0 se vuota, «0», negativa o non è un numero. */
    static long leggi(String valore) {
        if (valore == null) return 0;
        String v = valore.trim();
        if (v.isEmpty()) return 0;
        try {
            long n = Long.parseLong(v);
            return n > 0 ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** true se l'officina comune è attiva adesso (ora di fine nel futuro). */
    static boolean attiva(String valore, long adesso) {
        long fine = leggi(valore);
        return fine > adesso;
    }

    /** true se la chiave contiene un'ora già passata (o un valore non valido diverso da vuoto/«0»): va rimessa a «0». */
    static boolean daPulire(String valore, long adesso) {
        if (valore == null) return false;
        String v = valore.trim();
        if (v.isEmpty() || v.equals("0")) return false;
        return leggi(v) <= adesso;
    }

    /** Ora di fine per una scelta di 1, 3 o 7 giorni a partire da adesso. Altri valori non sono ammessi. */
    static long fineDopo(long adesso, int giorni) {
        if (!ammessi(giorni)) throw new IllegalArgumentException("giorni non ammessi: " + giorni);
        return adesso + giorni * GIORNO_MS;
    }

    static boolean ammessi(int giorni) {
        for (int g : GIORNI) if (g == giorni) return true;
        return false;
    }

    /** Valore del meta-data mg4.officina_comune: vale «1» (testo), 1 (numero) o true. */
    static boolean segue(Object meta) {
        if (meta == null) return false;
        if (meta instanceof Boolean) return (Boolean) meta;
        if (meta instanceof Number) return ((Number) meta).intValue() == 1;
        return "1".equals(meta.toString().trim()) || "true".equalsIgnoreCase(meta.toString().trim());
    }

    /** 0.4.8: pacchetto letto da «mg4_officina_da» ("" se vuoto o non sembra un nome di pacchetto). */
    static String da(String valore) {
        if (valore == null) return "";
        String v = valore.trim();
        return v.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+") ? v : "";
    }

    /**
     * 0.4.8: riga del log «officina.stato» per un cambio visto da quest'app, oppure null se non è cambiato niente.
     * eraFine = fine che l'app conosceva (0 = spenta), nuovo = valore grezzo di adesso, da = valore di «mg4_officina_da».
     * Accesa (o spostata a un'altra fine): «accesa da <pacchetto> fino al <data>»; spenta prima della fine: «spenta
     * (Termina da <pacchetto>)»; spenta dopo la fine: «spenta (scaduta)». Date con Locale.US.
     */
    static String rigaCambio(long eraFine, String nuovo, String da, long adesso) {
        long fine = leggi(nuovo);
        boolean ora = fine > adesso;
        String chi = da(da);
        if (ora) {
            if (fine == eraFine) return null;
            return "accesa da " + (chi.isEmpty() ? "app sconosciuta" : chi) + " fino al " + dataLog(fine);
        }
        if (eraFine <= 0) return null;   // era già spenta
        if (eraFine <= adesso) return "spenta (scaduta)";
        return "spenta (Termina da " + (chi.isEmpty() ? "app sconosciuta" : chi) + ")";
    }

    /** Data per i log: sempre Locale.US. */
    static String dataLog(long ms) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date(ms));
    }

    /**
     * 0.4.8: testo «Attiva fino al <giorno> alle <ora>» già composto da L.f; in italiano «al 1/8/11» diventa «all'1/8/11».
     */
    static String elisione(String testo) {
        if (testo == null) return "";
        return testo.replaceAll("\\bal (1|8|11) ", "all'$1 ");
    }

    /** App MG4 = pacchetti com.mg4.* e it.mg4.*, più quelle del catalogo con autore ernestomicco2026-cell. */
    static boolean appMg4(String pkg, boolean delCatalogoDiErnesto) {
        if (pkg == null || pkg.isEmpty()) return false;
        return pkg.startsWith("com.mg4.") || pkg.startsWith("it.mg4.") || delCatalogoDiErnesto;
    }
}
