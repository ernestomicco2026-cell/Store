// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;

import java.io.OutputStream;

/**
 * Installa un APK con PackageInstaller, come gli aggiornamenti del launcher: lo store e' firmato con la chiave
 * platform del sistema, quindi non serve nessuna conferma. Se il permesso mancasse, Android mostra la sua schermata.
 */
public final class Installer {
    public interface Result {
        void done(boolean ok, boolean needsConfirm, String message);
    }

    private static final String ACTION = "com.mg4.store.INSTALL_RESULT";

    private Installer() {}

    /** 0.4.4: chiave delle preferenze con l'esito dell'ultimo controllo dell'APK (per verifica.installa). */
    static final String PREF_LAST_CHECK = "apk_controllo_ultimo";

    /** SHA-256 in esadecimale minuscolo. */
    static String sha256Hex(byte[] data) throws java.security.NoSuchAlgorithmException {
        byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : d) sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        return sb.toString();
    }

    /**
     * 0.4.4: l'APK scaricato e' proprio quello del catalogo? Dimensione e sha256 devono essere uguali a quelli
     * dell'edizione scelta. Ritorna null se va bene, altrimenti il motivo (per il log). Senza sha256 o dimensione
     * nel catalogo non si installa: la chiave platform e' pubblica, la firma da sola non basta.
     */
    static String checkApk(byte[] apk, long size, String sha) {
        if (apk == null) return "file vuoto";
        if (sha == null || sha.length() != 64) return "sha256 mancante nel catalogo";
        if (size <= 0) return "dimensione mancante nel catalogo";
        if (apk.length != size) return "dimensione " + apk.length + " invece di " + size;
        try {
            String got = sha256Hex(apk);
            if (!got.equalsIgnoreCase(sha)) return "sha256 " + got.substring(0, 12) + "… invece di " + sha.substring(0, 12) + "…";
        } catch (Throwable e) {
            return "sha256 non calcolabile (" + e.getClass().getSimpleName() + ")";
        }
        return null;
    }

    /** Disinstalla un'app senza conferma di sistema (firma platform); il risultato arriva in cb. */
    public static void uninstall(final Context ctx, String pkg, final Result cb) {
        final Context app = ctx.getApplicationContext();
        final String action = ACTION + ".del." + pkg;
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (confirm != null) app.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    cb.done(false, true, null);
                    return;
                }
                try {
                    app.unregisterReceiver(this);
                } catch (Exception ignored) {
                }
                cb.done(st == PackageInstaller.STATUS_SUCCESS, false, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            }
        };
        app.registerReceiver(r, new IntentFilter(action));
        try {
            PendingIntent pend = PendingIntent.getBroadcast(app, pkg.hashCode(),
                    new Intent(action).setPackage(app.getPackageName()), PendingIntent.FLAG_UPDATE_CURRENT);
            app.getPackageManager().getPackageInstaller().uninstall(pkg, pend.getIntentSender());
        } catch (Exception e) {
            try {
                app.unregisterReceiver(r);
            } catch (Exception ignored) {
            }
            cb.done(false, false, e.toString());
        }
    }

    public static void install(final Context ctx, String pkg, byte[] apk, final Result cb) throws Exception {
        install(ctx, pkg, apk, false, cb);
    }

    /** 0.4.7: INSTALL_ALLOW_DOWNGRADE di Android 9 (PackageManager, nascosto). */
    static final int INSTALL_ALLOW_DOWNGRADE = 0x80;

    /**
     * 0.4.7: con downgrade = true chiede ad Android il permesso di tornare a una versione più vecchia tenendo i dati
     * (INSTALL_ALLOW_DOWNGRADE, e setRequestDowngrade sulle versioni di Android che lo hanno). Android lo concede solo su
     * alcuni sistemi: se rifiuta, l'esito contiene VERSION_DOWNGRADE e lo Store chiede se disinstallare.
     */
    public static void install(final Context ctx, String pkg, byte[] apk, boolean downgrade, final Result cb) throws Exception {
        final Context app = ctx.getApplicationContext();
        PackageInstaller pi = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (pkg != null && !pkg.isEmpty()) p.setAppPackageName(pkg);
        p.setSize(apk.length);
        // memoria interna esplicita: il firmware MG blocca le app non di sistema sull'archivio "automatico"
        p.setInstallLocation(PackageInfo.INSTALL_LOCATION_INTERNAL_ONLY);
        // come "adb install -r": INSTALL_REPLACE_EXISTING (0x2) + INSTALL_INTERNAL (0x10)
        try {
            java.lang.reflect.Field f = PackageInstaller.SessionParams.class.getField("installFlags");
            f.setInt(p, f.getInt(p) | 0x2 | 0x10 | (downgrade ? INSTALL_ALLOW_DOWNGRADE : 0));
        } catch (Throwable ignored) {
        }
        if (downgrade) {
            for (String m : new String[]{"setRequestDowngrade", "setAllowDowngrade"}) {
                try {
                    PackageInstaller.SessionParams.class.getMethod(m, boolean.class).invoke(p, true);
                    break;
                } catch (Throwable ignored) {
                }
            }
        }
        final int id = pi.createSession(p);
        final String action = ACTION + "." + id;
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (confirm != null) app.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    cb.done(false, true, null);
                    return;
                }
                try {
                    app.unregisterReceiver(this);
                } catch (Exception ignored) {
                }
                cb.done(st == PackageInstaller.STATUS_SUCCESS, false, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            }
        };
        app.registerReceiver(r, new IntentFilter(action));
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream os = s.openWrite("base.apk", 0, apk.length)) {
                os.write(apk);
                s.fsync(os);
            }
            PendingIntent pend = PendingIntent.getBroadcast(app, id, new Intent(action).setPackage(app.getPackageName()),
                    PendingIntent.FLAG_UPDATE_CURRENT);
            s.commit(pend.getIntentSender());
        } catch (Exception e) {
            try {
                app.unregisterReceiver(r);
            } catch (Exception ignored) {
            }
            try {
                pi.abandonSession(id);
            } catch (Exception ignored) {
            }
            throw e;
        }
    }
}
