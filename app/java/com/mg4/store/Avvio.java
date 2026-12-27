// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.os.UserManager;

/**
 * 0.4.7 (dopo il crash di MG4 Radio 0.1.7 all'accensione): niente SharedPreferences o file nella memoria cifrata prima
 * dello sblocco dell'utente. Lo Store non è directBootAware e non ascolta LOCKED_BOOT_COMPLETED, quindi Android non lo
 * avvia prima dello sblocco; per sicurezza ricevitori e controllo in background controllano lo stesso e, se l'utente
 * non è ancora sbloccato, non fanno niente (riproveranno dopo: BOOT_COMPLETED arriva dopo lo sblocco).
 */
final class Avvio {
    private Avvio() {
    }

    static boolean sbloccato(Context c) {
        try {
            UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
            return um == null || um.isUserUnlocked();
        } catch (Throwable e) {
            return true;
        }
    }
}
