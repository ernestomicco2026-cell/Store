// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.Manifest;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 0.4.6: modalità officina per tutte le app MG4 (richiesta dal gruppo Telegram). Lo Store scrive la chiave comune
 * Settings.Global «mg4_officina_fino» (regole in {@link OfficinaRegole}); ogni app che la segue (meta-data
 * «mg4.officina_comune» = «1») è in officina se è attiva la sua officina OPPURE quella comune. Le officine delle singole
 * app non toccano la chiave comune. Mentre è attiva lo Store sospende il controllo automatico degli aggiornamenti e le
 * sue notifiche (si può ancora aggiornare a mano). Scriverla richiede WRITE_SECURE_SETTINGS (firma platform).
 */
final class Officina {
    private Officina() {
    }

    /** Un'app MG4 installata e se segue l'officina comune. */
    static final class App implements Comparable<App> {
        final String pkg, name;
        final boolean segue;

        App(String pkg, String name, boolean segue) {
            this.pkg = pkg;
            this.name = name;
            this.segue = segue;
        }

        @Override
        public int compareTo(App o) {
            return name.compareToIgnoreCase(o.name);
        }
    }

    /** Valore grezzo della chiave ("" se manca o non leggibile). */
    static String grezzo(Context c) {
        try {
            String v = Settings.Global.getString(c.getContentResolver(), OfficinaRegole.CHIAVE);
            return v == null ? "" : v;
        } catch (Throwable e) {
            return "";
        }
    }

    static long fine(Context c) {
        return OfficinaRegole.leggi(grezzo(c));
    }

    static boolean attiva(Context c) {
        return OfficinaRegole.attiva(grezzo(c), System.currentTimeMillis());
    }

    /** Lo Store può scrivere la chiave: permesso nel manifest e concesso (firma platform). */
    static boolean puoScrivere(Context c) {
        try {
            return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean scrivi(Context c, String valore) {
        if (!puoScrivere(c)) return false;
        try {
            return Settings.Global.putString(c.getContentResolver(), OfficinaRegole.CHIAVE, valore);
        } catch (Throwable e) {
            return false;
        }
    }

    /** Attiva l'officina comune per 1, 3 o 7 giorni. */
    static boolean attiva(Context c, int giorni) {
        long fine = OfficinaRegole.fineDopo(System.currentTimeMillis(), giorni);
        boolean ok = scrivi(c, String.valueOf(fine));
        Diag.line("officina.comune", ok ? "attivata per " + giorni + (giorni == 1 ? " giorno" : " giorni") + " · fino a "
                + dataLog(fine) : "NON attivata (" + giorni + " giorni) · chiave non scritta");
        return ok;
    }

    /** Termina l'officina comune (scrive «0»). */
    static boolean termina(Context c) {
        boolean ok = scrivi(c, "0");
        Diag.line("officina.comune", ok ? "terminata a mano" : "NON terminata · chiave non scritta");
        return ok;
    }

    /**
     * Se la chiave contiene un'ora già passata la rimette a «0» (all'avvio dell'auto, all'apertura dello Store e nel
     * controllo in background). Ritorna true se l'ha pulita.
     */
    static boolean pulisciScaduta(Context c, String dove) {
        String v = grezzo(c);
        if (!OfficinaRegole.daPulire(v, System.currentTimeMillis())) return false;
        long era = OfficinaRegole.leggi(v);
        boolean ok = scrivi(c, "0");
        Diag.line("officina.comune", "scaduta" + (era > 0 ? " (era fino a " + dataLog(era) + ")" : " (valore non valido)")
                + " · " + dove + (ok ? " · chiave rimessa a 0" : " · chiave NON rimessa a 0 (permesso mancante)"));
        return ok;
    }

    /**
     * App MG4 installate (tranne lo Store), con «la segue» o «da attivare nell'app». catalogoDiErnesto = pacchetti delle
     * voci del catalogo con autore ernestomicco2026-cell.
     */
    static List<App> app(Context c, Set<String> catalogoDiErnesto) {
        List<App> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        List<PackageInfo> all;
        try {
            all = pm.getInstalledPackages(PackageManager.GET_META_DATA);
        } catch (Throwable e) {
            return out;
        }
        for (PackageInfo pi : all) {
            String pkg = pi.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            if (!OfficinaRegole.appMg4(pkg, catalogoDiErnesto != null && catalogoDiErnesto.contains(pkg))) continue;
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            Object meta = ai.metaData == null ? null : ai.metaData.get(OfficinaRegole.META);
            String name;
            try {
                name = String.valueOf(pm.getApplicationLabel(ai));
            } catch (Throwable e) {
                name = pkg;
            }
            out.add(new App(pkg, name, OfficinaRegole.segue(meta)));
        }
        Collections.sort(out);
        return out;
    }

    static Set<String> pacchettiDiErnesto(List<Item> catalogo) {
        Set<String> s = new HashSet<>();
        if (catalogo != null) for (Item it : catalogo) if (!it.pkg.isEmpty() && !it.isThirdParty()) s.add(it.pkg);
        return s;
    }

    /** Data e ora di fine nella lingua dello Store (per il riquadro), es. «sabato 27 dicembre, 14:05». */
    static String dataTesto(long fine, String lingua) {
        return new SimpleDateFormat("EEEE d MMMM, HH:mm", Locale.forLanguageTag(lingua)).format(new Date(fine));
    }

    /** Data per i log: sempre Locale.US. */
    static String dataLog(long fine) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(fine));
    }
}
