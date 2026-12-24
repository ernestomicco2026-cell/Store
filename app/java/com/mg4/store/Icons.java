// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Icone delle app: scaricate dal catalogo una volta sola e tenute in cache (si rinnovano quando cambia l'impronta).
 * 0.4.6 icone tema: anche la versione chiara del catalogo (file <id>@giorno-<sha>.png, la scura <id>@notte-<sha>.png:
 * nomi che non si pestano i piedi, es. "launcher" e "launcher-swi68"); per le app MG4 installate l'icona viene
 * dall'app stessa (meta-data mg4.icona_giorno col tema chiaro, android:icon col tema scuro), vedi {@link IconaScelta}.
 */
final class Icons {
    private Icons() {}

    static final String META_GIORNO = "mg4.icona_giorno";

    /**
     * Carica le icone mancanti, prima quelle del tema in uso; ritorna true se ne ha caricata almeno una. Da chiamare
     * fuori dal thread principale.
     */
    static boolean load(Context c, Api api, List<Item> items, boolean day) {
        File dir = new File(c.getFilesDir(), "icone");
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        cleanOldNames(dir);
        boolean any = false;
        for (int pass = 0; pass < 2; pass++) {
            boolean wantDay = pass == 0 ? day : !day;
            for (Item it : items) any |= wantDay ? loadDay(dir, api, it) : loadNight(dir, api, it);
        }
        return any;
    }

    private static boolean loadNight(File dir, Api api, Item it) {
        if (it.bmp != null || it.icon.isEmpty()) return false;
        Bitmap b = fetch(dir, api, it.id + "@notte-", it.iconSha, it.icon);
        if (b == null) return false;
        it.bmp = b;
        return true;
    }

    private static boolean loadDay(File dir, Api api, Item it) {
        if (it.bmpDay != null || it.iconDay.isEmpty() || it.isThirdParty()) return false;   // altri autori: come sono
        Bitmap b = fetch(dir, api, it.id + "@giorno-", it.iconDaySha, it.iconDay);
        if (b == null) return false;
        it.bmpDay = b;
        return true;
    }

    /** Scarica (se non è in cache) e decodifica; toglie solo i file vecchi della stessa app e dello stesso tema. */
    private static Bitmap fetch(File dir, Api api, final String prefix, String sha, String path) {
        File f = new File(dir, prefix + sha + ".png");
        try {
            if (!f.isFile()) {
                byte[] png = api.download(path, null);
                File[] old = dir.listFiles((d, n) -> n.startsWith(prefix));
                if (old != null) for (File o : old) o.delete();
                try (FileOutputStream os = new FileOutputStream(f)) {
                    os.write(png);
                }
            }
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b == null) f.delete();
            return b;
        } catch (Exception ignored) {
            return null;   // senza icona si usa il simbolo predefinito
        }
    }

    /** I file della 0.4.5 e prima (<id>-<sha>.png) si tolgono: con i nomi nuovi non si riusano. */
    private static void cleanOldNames(File dir) {
        File[] old = dir.listFiles((d, n) -> n.endsWith(".png") && !n.contains("@"));
        if (old != null) for (File o : old) o.delete();
    }

    // ---------------------------------------------------------------- 0.4.6: icone delle app MG4 installate

    /** Icona di un'app installata per tema: chiave pacchetto + data di aggiornamento + tema. */
    private static final Map<String, Drawable> CACHE = new HashMap<>();
    /** Pacchetto → ha il meta-data mg4.icona_giorno leggibile (per IconaScelta e verifica.icone). */
    private static final Map<String, Boolean> HAS_DAY = new HashMap<>();

    /** Le icone si rileggono quando un'app viene installata o aggiornata (chiave con lastUpdateTime). */
    private static String key(PackageInfo pi, boolean day) {
        return pi.packageName + "|" + pi.lastUpdateTime + "|" + (day ? "g" : "n");
    }

    /**
     * Icona dell'app installata per il tema: col tema chiaro quella del meta-data mg4.icona_giorno (getApplicationInfo con
     * GET_META_DATA, poi getResourcesForApplication), altrimenti android:icon. null se l'app non è installata.
     */
    static Drawable installed(PackageManager pm, String pkg, boolean day) {
        if (pkg == null || pkg.isEmpty()) return null;
        PackageInfo pi;
        try {
            pi = pm.getPackageInfo(pkg, PackageManager.GET_META_DATA);
        } catch (Throwable e) {
            return null;
        }
        String k = key(pi, day);
        synchronized (CACHE) {
            Drawable d = CACHE.get(k);
            if (d != null) return d.getConstantState() != null ? d.getConstantState().newDrawable() : d;
        }
        ApplicationInfo ai = pi.applicationInfo;
        Drawable d = null;
        int dayRes = dayRes(ai);
        synchronized (CACHE) {
            HAS_DAY.put(pkg, dayRes != 0 && dayDrawable(pm, ai, dayRes) != null);
        }
        if (day && dayRes != 0) d = dayDrawable(pm, ai, dayRes);
        if (d == null) {
            try {
                Resources r = pm.getResourcesForApplication(ai);
                if (ai.icon != 0) d = r.getDrawable(ai.icon, null);
            } catch (Throwable ignored) {
            }
        }
        if (d == null) {
            try {
                d = pm.getApplicationIcon(ai);
            } catch (Throwable ignored) {
            }
        }
        if (d != null) synchronized (CACHE) {
            CACHE.put(k, d);
        }
        return d;
    }

    /** true se l'app installata ha il meta-data mg4.icona_giorno e l'icona si legge. */
    static boolean hasDay(PackageManager pm, String pkg) {
        synchronized (CACHE) {
            Boolean b = HAS_DAY.get(pkg);
            if (b != null) return b;
        }
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA);
            int r = dayRes(ai);
            boolean ok = r != 0 && dayDrawable(pm, ai, r) != null;
            synchronized (CACHE) {
                HAS_DAY.put(pkg, ok);
            }
            return ok;
        } catch (Throwable e) {
            return false;
        }
    }

    private static int dayRes(ApplicationInfo ai) {
        if (ai == null || ai.metaData == null) return 0;
        return ai.metaData.getInt(META_GIORNO, 0);
    }

    private static Drawable dayDrawable(PackageManager pm, ApplicationInfo ai, int res) {
        try {
            return pm.getResourcesForApplication(ai).getDrawable(res, null);
        } catch (Throwable e) {
            return null;   // meta-data presente ma risorsa non leggibile: si usa android:icon, senza errori
        }
    }
}
