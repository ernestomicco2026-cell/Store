// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 0.4.5 regola comune: licenza GNU GPL-3.0 o successive. Il testo completo e' una copia di LICENSE dentro l'APK. */
final class Licenza {
    static final String SPDX = "GPL-3.0-or-later";
    /** Indirizzo del codice sorgente, mostrato solo come testo. */
    static final String SOURCE = "github.com/ernestomicco2026-cell/Store";

    private Licenza() {
    }

    /** Testo completo della licenza (assets/LICENSE), oppure "" se non si legge. */
    static String read(Context c) {
        try (InputStream in = c.getAssets().open("LICENSE")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Throwable e) {
            return "";
        }
    }
}
