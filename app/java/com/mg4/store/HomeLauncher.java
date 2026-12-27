// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.mg4.homerescue.HomeRescue;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.4.7: home durante il cambio di versione del launcher («mai un'auto senza home»). Prima di disinstallare si
 * riattiva la home originale MG con HomeRescue (codice nostro, gia' nello Store); dopo l'installazione il launcher torna
 * home predefinita con la stessa strada di HomeRescue (replacePreferredActivity, firma platform).
 */
final class HomeLauncher {
    private HomeLauncher() {
    }

    /** Riattiva la home MG e la rimette predefinita; ritorna la riga di HomeRescue. Da un thread di lavoro. */
    static String riattivaMg(Context c) {
        return HomeRescue.rescue(c, "cambio di versione del launcher");
    }

    static boolean mgAttiva(Context c) {
        return HomeRescue.mgHomeOk(c);
    }

    /** Home predefinita attuale (pacchetto), per i log. */
    static String attuale(Context c) {
        try {
            ResolveInfo ri = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null || ri.activityInfo == null ? "nessuna" : ri.activityInfo.packageName;
        } catch (Throwable e) {
            return "non leggibile";
        }
    }

    /** Rimette com.mg4.launcher come home predefinita. null se riuscito, altrimenti il motivo. */
    static String launcherPredefinito(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ComponentName target = null;
        List<ComponentName> set = new ArrayList<>();
        int best = 0;
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
                ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                set.add(cn);
                best = Math.max(best, ri.match);
                if (HomeRescue.LAUNCHER.equals(cn.getPackageName()) && target == null) target = cn;
            }
        } catch (Throwable e) {
            return "elenco delle home non leggibile";
        }
        if (target == null) return "launcher non trovato tra le home";
        try {
            IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_HOME);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            PackageManager.class.getMethod("replacePreferredActivity", IntentFilter.class, int.class, ComponentName[].class,
                    ComponentName.class).invoke(pm, f, best != 0 ? best : IntentFilter.MATCH_CATEGORY_EMPTY,
                    set.toArray(new ComponentName[0]), target);
        } catch (Throwable e) {
            Throwable t = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
            return "predefinita non cambiata (" + t.getClass().getSimpleName() + ")";
        }
        return HomeRescue.LAUNCHER.equals(attuale(c)) ? null : "predefinita ancora " + attuale(c);
    }

    /** Apre la home (dopo l'installazione), così il launcher parte subito. */
    static void apriHome(Context c) {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {
        }
    }
}
