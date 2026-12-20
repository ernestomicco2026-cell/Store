// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/**
 * Colori dello store: gli stessi del launcher (giorno e notte), senza colore d'accento.
 * In "Come il launcher" (predefinito) segue il giorno/notte del sistema, che il launcher scrive con
 * UiModeManager.setNightMode: cosi' Store, launcher e Clima cambiano insieme.
 */
public final class Theme {
    public static final String AUTO = "auto", DAY = "day", NIGHT = "night";

    /**
     * 0.4.0, colori della palette MG4 del launcher SWI68 (nessun colore nuovo): WARM = arancio di avviso "caldo" di
     * ui/Theme.java (etichetta ALPHA), DANGER = rosso di ui/Confirm.java (Disinstalla). Uguali di giorno e di notte.
     */
    public static final int WARM = 0xFFFF7A3D, DANGER = 0xFFE5484D;
    /** Etichetta BETA (gialla, dalla 0.3.2) e testo scuro sulle etichette. */
    public static final int BETA = 0xFFF5B335, ON_LABEL = 0xFF0B0C0F;

    public final boolean day;
    public final int bg, panel, text, sub, chip, iconBg, ok, onText, shade, track, menu;

    private Theme(boolean day) {
        this.day = day;
        if (day) {
            bg = 0xFFE6E8EB; panel = 0xFFFFFFFF; text = 0xFF111318; sub = 0xFF555C66; chip = 0xFFF1F3F5;
            iconBg = 0xFFE3E8F0; ok = 0xFF1E9E5A; shade = 0x66000000; track = 0xFFE1E4E8; menu = 0xFFF6F7F9;
        } else {
            bg = 0xFF0A0B0D; panel = 0xFF15171B; text = 0xFFF2F3F5; sub = 0xFF9BA1A9; chip = 0xFF1E2126;
            iconBg = 0xFF1F2A3A; ok = 0xFF34C77B; shade = 0xB3000000; track = 0xFF262A30; menu = 0xFF111317;
        }
        onText = day ? 0xFFFFFFFF : 0xFF111318;
    }

    public static Theme resolve(Context c, SharedPreferences p) {
        String mode = p.getString("theme", AUTO);
        if (DAY.equals(mode)) return new Theme(true);
        if (NIGHT.equals(mode)) return new Theme(false);
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return new Theme(night == Configuration.UI_MODE_NIGHT_NO);
    }
}
