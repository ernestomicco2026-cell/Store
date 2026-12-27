// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 0.4.7 «Salta questa versione» (issue Store #2). Per ogni pacchetto la versione saltata: quella versione (e le più
 * vecchie) non viene più proposta né installata, né da sola né da «Aggiorna tutto»; quando esce una versione più nuova
 * l'app torna aggiornabile. Le regole sono in {@link VersioniRegole}.
 * <p>
 * Dove sta: nelle preferenze dello Store ("salta_<pacchetto>") e, per le app che si aggiornano da sole, nella chiave
 * comune Settings.Global «mg4_salta_<pacchetto>» = versione saltata (testo); vuota con «Annulla salto» o quando l'app
 * arriva alla versione saltata o a una più nuova. Scriverla richiede WRITE_SECURE_SETTINGS (come l'officina comune).
 */
final class Salta {
    static final String CHIAVE = "mg4_salta_";
    private static final String PREF = "salta_";
    /** Pacchetto → versione saltata (copia in memoria, letta da {@link Item#refresh}). */
    private static final Map<String, String> CACHE = new HashMap<>();
    private static volatile Context app;

    private Salta() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("store", Context.MODE_PRIVATE);
    }

    /** Legge le versioni saltate (preferenze + chiavi comuni). Da chiamare prima di Item.parse/refresh. */
    static void load(Context c) {
        app = c.getApplicationContext();
        Map<String, String> m = new HashMap<>();
        try {
            for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
                if (e.getKey().startsWith(PREF) && e.getValue() instanceof String && !((String) e.getValue()).isEmpty()) {
                    m.put(e.getKey().substring(PREF.length()), (String) e.getValue());
                }
            }
        } catch (Throwable ignored) {
        }
        synchronized (CACHE) {
            CACHE.clear();
            CACHE.putAll(m);
        }
    }

    /** Versione saltata per il pacchetto, "" se nessuna. */
    static String versione(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "";
        synchronized (CACHE) {
            String v = CACHE.get(pkg);
            return v == null ? "" : v;
        }
    }

    /** Tutte (per verifica.salta), in ordine di pacchetto. */
    static Map<String, String> tutte() {
        synchronized (CACHE) {
            return new TreeMap<>(CACHE);
        }
    }

    /** Segna saltata la versione (e le più vecchie). */
    static boolean salta(Context c, String pkg, String versione, String app, String perche) {
        prefs(c).edit().putString(PREF + pkg, versione).apply();
        synchronized (CACHE) {
            CACHE.put(pkg, versione);
        }
        boolean g = scriviGlobale(c, pkg, versione);
        Diag.line("store.salta", app + " " + versione + " · saltata · " + perche
                + (g ? "" : " · chiave comune NON scritta (permesso mancante)"));
        return g;
    }

    /** «Annulla salto» o app arrivata alla versione saltata: niente più salto, chiave comune vuota. */
    static void annulla(Context c, String pkg, String app, String perche) {
        String v = versione(pkg);
        if (v.isEmpty()) return;
        prefs(c).edit().remove(PREF + pkg).apply();
        synchronized (CACHE) {
            CACHE.remove(pkg);
        }
        boolean g = scriviGlobale(c, pkg, "");
        Diag.line("store.salta", app + " " + v + " · annullata · " + perche
                + (g ? "" : " · chiave comune NON svuotata (permesso mancante)"));
    }

    /** Se l'app installata è arrivata alla versione saltata (o oltre), il salto non serve più. */
    static void pulisciSeAggiornata(String pkg, String installata, String app) {
        Context c = Salta.app;
        if (c == null) return;
        if (VersioniRegole.daPulire(installata, versione(pkg))) annulla(c, pkg, app, "installata la " + installata);
    }

    /** Valore della chiave comune (per verifica.salta), "" se vuota o non leggibile. */
    static String globale(Context c, String pkg) {
        try {
            String v = Settings.Global.getString(c.getContentResolver(), CHIAVE + pkg);
            return v == null ? "" : v;
        } catch (Throwable e) {
            return "";
        }
    }

    private static boolean scriviGlobale(Context c, String pkg, String valore) {
        if (!Officina.puoScrivere(c)) return false;
        try {
            return Settings.Global.putString(c.getContentResolver(), CHIAVE + pkg, valore);
        } catch (Throwable e) {
            return false;
        }
    }
}
