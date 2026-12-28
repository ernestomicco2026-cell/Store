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
 * 0.4.6: modalità officina per tutte le app MG4 (richiesta dal gruppo Telegram). 0.4.8, regola «officina comune»: c'è
 * solo l'officina comune, che qualunque app MG4 può accendere e spegnere (contratto in {@link OfficinaRegole}: chiavi
 * Settings.Global «mg4_officina_fino» e «mg4_officina_da», meta-data «mg4.officina_comune» = 1). Lo Store non ha mai
 * avuto un'officina propria, quindi non c'è niente da passare dalla vecchia officina.
 * Mentre è attiva lo Store non installa e non propone niente: niente controllo automatico degli aggiornamenti, niente
 * notifiche, niente finestra delle novità, «Aggiorna tutto» e i tasti Installa/Aggiorna fermi (si rimanda alla fine).
 * Alla fine (scadenza o «Termina» da un'app qualunque) torna tutto da solo: osservatore sulla chiave con lo Store
 * aperto, controllo all'accensione e un allarme alla scadenza che fa ripartire il controllo degli aggiornamenti.
 * Scriverla richiede WRITE_SECURE_SETTINGS (firma platform).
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

    /** 0.4.8: pacchetto di chi l'ha accesa (o terminata per ultima), "" se non scritto. */
    static String da(Context c) {
        try {
            return OfficinaRegole.da(Settings.Global.getString(c.getContentResolver(), OfficinaRegole.CHIAVE_DA));
        } catch (Throwable e) {
            return "";
        }
    }

    /** Nome dell'app che l'ha accesa (etichetta installata), il pacchetto se non è installata, "" se non si sa. */
    static String daNome(Context c) {
        String pkg = da(c);
        if (pkg.isEmpty()) return "";
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Throwable e) {
            return pkg;
        }
    }

    private static void scriviDa(Context c) {
        try {
            Settings.Global.putString(c.getContentResolver(), OfficinaRegole.CHIAVE_DA, c.getPackageName());
        } catch (Throwable ignored) {
        }
    }

    /** Attiva l'officina comune per 1, 3 o 7 giorni. */
    static boolean attiva(Context c, int giorni) {
        long fine = OfficinaRegole.fineDopo(System.currentTimeMillis(), giorni);
        notaCambio(c, "prima di Attiva");   // stato di partenza conosciuto, cosi' la riga del cambio non si perde
        scriviDa(c);   // prima chi, poi la fine: chi osserva la fine trova già il pacchetto giusto
        boolean ok = scrivi(c, String.valueOf(fine));
        if (ok) {
            notaCambio(c, "Attiva nello Store (" + giorni + (giorni == 1 ? " giorno)" : " giorni)"));
            programmaFine(c);
        } else {
            Diag.line("officina.stato", "NON accesa (" + giorni + " giorni) · chiave non scritta (manca il permesso)");
        }
        return ok;
    }

    /** Termina l'officina comune (scrive «0»). */
    static boolean termina(Context c) {
        notaCambio(c, "prima di Termina");
        scriviDa(c);
        boolean ok = scrivi(c, "0");
        if (ok) {
            notaCambio(c, "Termina nello Store");
            programmaFine(c);
        } else {
            Diag.line("officina.stato", "NON spenta · chiave non scritta (manca il permesso)");
        }
        return ok;
    }

    /** Fine che lo Store conosceva (0 = spenta, -1 = non ancora letta in questo processo). */
    private static long conosciuta = -1;
    /** Valore scaduto che lo Store non è riuscito a rimettere a «0» (per non ripetere la riga). */
    private static String nonPulita = "";
    /** 0.4.8: osservatore sulle chiavi registrato (Store aperto), per verifica.officina. */
    static volatile boolean osservatore;

    /**
     * 0.4.8: riga «officina.stato» quando l'officina cambia rispetto a quella che lo Store conosceva (una riga per cambio:
     * accesa da / spenta per Termina da / spenta perché scaduta). La prima lettura nel processo non scrive niente.
     */
    static synchronized void notaCambio(Context c, String dove) {
        String raw = grezzo(c);
        long now = System.currentTimeMillis();
        if (conosciuta < 0) {
            conosciuta = OfficinaRegole.attiva(raw, now) ? OfficinaRegole.leggi(raw) : 0;
            return;
        }
        String riga = OfficinaRegole.rigaCambio(conosciuta, raw, Settings.Global.getString(c.getContentResolver(),
                OfficinaRegole.CHIAVE_DA), now);
        conosciuta = OfficinaRegole.attiva(raw, now) ? OfficinaRegole.leggi(raw) : 0;
        if (riga != null) Diag.line("officina.stato", riga + " · " + dove);
    }

    /** 0.4.8: mentre è attiva, al massimo una riga al giorno («attiva da ... fino al ...»). */
    static void rigaDelGiorno(Context c, String dove) {
        if (!attiva(c)) return;
        android.content.SharedPreferences p = c.getSharedPreferences("store", Context.MODE_PRIVATE);
        String oggi = Diag.today();
        if (oggi.equals(p.getString("officina_riga_giorno", ""))) return;
        p.edit().putString("officina_riga_giorno", oggi).apply();
        String chi = da(c);
        Diag.line("officina.stato", "attiva" + (chi.isEmpty() ? "" : " da " + chi) + " fino al " + dataLog(fine(c))
                + " · " + dove + " · Store: aggiornamenti e avvisi fermi");
    }

    /**
     * 0.4.8: allarme alla fine dell'officina ({@link OfficinaFine}): pulisce la chiave e fa ripartire il controllo degli
     * aggiornamenti senza aspettare il giro dopo. Se l'officina è spenta l'allarme si toglie.
     */
    static void programmaFine(Context c) {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(c, 4801,
                    new android.content.Intent(c, OfficinaFine.class), android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            if (am == null) return;
            if (attiva(c)) am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, fine(c) + 2000, pi);
            else am.cancel(pi);
        } catch (Throwable ignored) {
        }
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
        synchronized (Officina.class) {
            conosciuta = 0;
            // senza permesso la chiave resta com'e': la riga si scrive una volta sola per lo stesso valore
            if (!ok && v.equals(nonPulita)) return false;
            nonPulita = ok ? "" : v;
        }
        Diag.line("officina.stato", "spenta (scaduta" + (era > 0 ? ", era fino al " + dataLog(era) : ", valore non valido")
                + ") · " + dove + (ok ? " · chiave rimessa a 0" : " · chiave NON rimessa a 0 (permesso mancante)"));
        return ok;
    }

    /**
     * App MG4 installate (tranne lo Store), con «la segue» o (0.4.8) «non la segue ancora». catalogoDiErnesto = pacchetti delle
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

    /** 0.4.8: giorno di fine nella lingua dello Store (per il riquadro), es. «27 dicembre». */
    static String giornoTesto(long fine, String lingua) {
        return new SimpleDateFormat("d MMMM", Locale.forLanguageTag(lingua)).format(new Date(fine));
    }

    /** 0.4.8: ora di fine, es. «14:05». */
    static String oraTesto(long fine) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(fine));
    }

    /** Data per i log: sempre Locale.US. */
    static String dataLog(long fine) {
        return OfficinaRegole.dataLog(fine);
    }
}
