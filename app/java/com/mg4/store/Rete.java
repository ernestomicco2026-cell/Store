// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/**
 * 0.4.0: che rete sta usando l'auto. In Wi-Fi (o cavo) gli aggiornamenti partono subito; con la connessione dati
 * dell'auto (pochi MB) prima si chiede l'ok mostrando il peso. Il controllo del catalogo (pochi kB) si fa sempre.
 */
final class Rete {
    static final String WIFI = "wifi", DATI = "dati", NESSUNA = "nessuna";

    private Rete() {
    }

    /** "wifi", "dati" (anche per reti diverse dal Wi-Fi, nel dubbio si chiede) oppure "nessuna". */
    static String type(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null) return NESSUNA;
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                return WIFI;
            }
            return DATI;
        } catch (Throwable e) {
            return DATI;   // nel dubbio si chiede prima di scaricare
        }
    }

    /** Descrizione tecnica per il log e il Controllo funzioni (tipi di rete riconosciuti). */
    static String detail(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null) return "nessuna rete attiva";
            StringBuilder sb = new StringBuilder();
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) sb.append("wifi ");
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) sb.append("cavo ");
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) sb.append("cellulare ");
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) sb.append("bluetooth ");
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) sb.append("vpn ");
            if (sb.length() == 0) sb.append("altra ");
            sb.append(nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ? "· non a consumo" : "· a consumo");
            return sb.toString();
        } catch (Throwable e) {
            return "non leggibile · " + e.getClass().getSimpleName();
        }
    }

    /** Peso in MB per i testi (una cifra decimale, minimo 0,1). */
    static String mb(long bytes) {
        double v = Math.max(0.1, bytes / 1048576.0);
        return String.format(java.util.Locale.getDefault(), "%.1f", v);
    }
}
