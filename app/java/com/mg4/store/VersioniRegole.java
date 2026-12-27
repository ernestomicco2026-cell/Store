// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.4.7: regole senza Android (si provano con prove/logica/esegui.sh) per «Salta questa versione», le versioni
 * sconsigliate, gli aggiornamenti obbligatori e la scelta della versione da installare.
 */
final class VersioniRegole {
    private VersioniRegole() {
    }

    /**
     * Confronto tra versioni: numeri confrontati come numeri ("0.10.0" dopo "0.9.0"); a parità di numeri la versione
     * senza suffisso viene dopo quella con suffisso ("1.0.0" dopo "1.0.0-beta.22"). Negativo se a viene prima di b.
     */
    static int confronta(String a, String b) {
        String[] pa = split(a), pb = split(b);
        int n = Math.max(pa[0].length() == 0 ? 0 : pa[0].split("\\.").length, pb[0].length() == 0 ? 0 : pb[0].split("\\.").length);
        String[] na = pa[0].isEmpty() ? new String[0] : pa[0].split("\\."), nb = pb[0].isEmpty() ? new String[0] : pb[0].split("\\.");
        for (int i = 0; i < n; i++) {
            long x = i < na.length ? num(na[i]) : 0, y = i < nb.length ? num(nb[i]) : 0;
            if (x != y) return x < y ? -1 : 1;
        }
        // stessi numeri: senza suffisso = versione finale, viene dopo
        if (pa[1].isEmpty() != pb[1].isEmpty()) return pa[1].isEmpty() ? 1 : -1;
        return confrontaSuffisso(pa[1], pb[1]);
    }

    /** [numeri "1.2.3", suffisso "beta.22"] */
    private static String[] split(String v) {
        v = v == null ? "" : v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int i = 0;
        while (i < v.length() && (Character.isDigit(v.charAt(i)) || v.charAt(i) == '.')) i++;
        String nums = v.substring(0, i);
        while (nums.endsWith(".")) nums = nums.substring(0, nums.length() - 1);
        String rest = v.substring(i);
        while (rest.startsWith("-") || rest.startsWith("+") || rest.startsWith(".")) rest = rest.substring(1);
        return new String[]{nums, rest};
    }

    private static long num(String s) {
        try {
            return s.isEmpty() ? 0 : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** "beta.9" prima di "beta.10": pezzi numerici confrontati come numeri. */
    private static int confrontaSuffisso(String a, String b) {
        String[] ta = a.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)"), tb = b.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        for (int i = 0; i < Math.min(ta.length, tb.length); i++) {
            boolean da = !ta[i].isEmpty() && Character.isDigit(ta[i].charAt(0)), db = !tb[i].isEmpty() && Character.isDigit(tb[i].charAt(0));
            int c = da && db ? Long.compare(num(ta[i]), num(tb[i])) : ta[i].compareTo(tb[i]);
            if (c != 0) return c < 0 ? -1 : 1;
        }
        return Integer.compare(ta.length, tb.length);
    }

    /** Regole del catalogo: "1.4.6" = quella esatta, "<2.0.0" = tutte quelle prima della 2.0.0. */
    static boolean sconsigliata(String versione, List<String> regole) {
        if (regole == null || versione == null) return false;
        for (String r : regole) {
            if (r == null) continue;
            r = r.trim();
            if (r.startsWith("<")) {
                if (confronta(versione, r.substring(1).trim()) < 0) return true;
            } else if (r.equals(versione.trim())) return true;
        }
        return false;
    }

    /**
     * Aggiornamento obbligatorio (niente «Salta questa versione»): la voce del catalogo è marcata «obbligatoria» o la
     * versione installata è sotto la «minima».
     */
    static boolean obbligatorio(boolean obbligatoria, String minima, String installata) {
        if (obbligatoria) return true;
        return minima != null && !minima.isEmpty() && installata != null && confronta(installata, minima) < 0;
    }

    /**
     * La versione del catalogo è saltata: c'è una versione saltata, l'aggiornamento non è obbligatorio e quella del
     * catalogo non è più nuova di quella saltata. Quando esce una versione più nuova, l'app torna aggiornabile.
     */
    static boolean saltata(String catalogo, String saltata, boolean obbligatorio) {
        if (saltata == null || saltata.isEmpty() || obbligatorio || catalogo == null) return false;
        return confronta(catalogo, saltata) <= 0;
    }

    /** La chiave si svuota quando l'app installata arriva alla versione saltata o a una più nuova. */
    static boolean daPulire(String installata, String saltata) {
        if (saltata == null || saltata.isEmpty() || installata == null) return false;
        return confronta(installata, saltata) >= 0;
    }

    /** Una versione dell'elenco «Altre versioni». */
    static final class Versione {
        final String versione, file, sha256, note;
        final long dimensione;

        Versione(String versione, String file, long dimensione, String sha256, String note) {
            this.versione = versione;
            this.file = file;
            this.dimensione = dimensione;
            this.sha256 = sha256 == null ? "" : sha256.toLowerCase(java.util.Locale.ROOT);
            this.note = note == null ? "" : note;
        }
    }

    /**
     * Versioni da mostrare: niente sconsigliate, niente senza sha256 o dimensione (non si potrebbero controllare), dalla
     * più nuova, al massimo 5.
     */
    static List<Versione> mostrabili(List<Versione> tutte, List<String> sconsigliate) {
        List<Versione> out = new ArrayList<>();
        if (tutte == null) return out;
        for (Versione v : tutte) {
            if (v == null || v.versione == null || v.file == null || v.file.isEmpty()) continue;
            if (sconsigliata(v.versione, sconsigliate)) continue;
            if (v.sha256.length() != 64 || v.dimensione <= 0) continue;
            out.add(v);
        }
        out.sort((x, y) -> confronta(y.versione, x.versione));
        while (out.size() > 5) out.remove(out.size() - 1);
        return out;
    }

    /** Versione più nuova dell'elenco (dopo i filtri), o null. */
    static Versione piuNuova(List<Versione> mostrabili) {
        return mostrabili == null || mostrabili.isEmpty() ? null : mostrabili.get(0);
    }
}
