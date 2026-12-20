// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * 0.4.3: triangolo giallo di pericolo per la finestra ALPHA (punto esclamativo scuro).
 * Disegnato nel codice, senza file in res/: colori solo dalla palette MG4 (Theme.BETA e Theme.ON_LABEL).
 * Proporzioni come nella simulazione approvata: 64 x 58.
 */
final class Avviso extends Drawable {
    static final float RAPPORTO = 58f / 64f;   // altezza / larghezza

    private final Paint giallo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scuro = new Paint(Paint.ANTI_ALIAS_FLAG);

    Avviso() {
        giallo.setColor(Theme.BETA);
        giallo.setStyle(Paint.Style.FILL_AND_STROKE);
        giallo.setStrokeJoin(Paint.Join.ROUND);
        scuro.setColor(Theme.ON_LABEL);
        scuro.setStyle(Paint.Style.FILL);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float w = b.width(), h = b.height();
        float s = Math.min(w / 64f, h / 58f);
        float ox = b.left + (w - 64f * s) / 2f, oy = b.top + (h - 58f * s) / 2f;
        giallo.setStrokeWidth(5f * s);
        giallo.setPathEffect(new CornerPathEffect(3f * s));
        Path t = new Path();
        t.moveTo(ox + 32f * s, oy + 3f * s);
        t.lineTo(ox + 61f * s, oy + 54f * s);
        t.lineTo(ox + 3f * s, oy + 54f * s);
        t.close();
        c.drawPath(t, giallo);
        c.drawRoundRect(new RectF(ox + 29f * s, oy + 18f * s, ox + 35f * s, oy + 39f * s), 3f * s, 3f * s, scuro);
        c.drawCircle(ox + 32f * s, oy + 46f * s, 3.6f * s, scuro);
    }

    @Override public void setAlpha(int a) { giallo.setAlpha(a); scuro.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { giallo.setColorFilter(f); scuro.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /**
     * Per verifica.avviso: disegna il triangolo su una bitmap 64x58 e controlla tre punti
     * (giallo vicino alla base, scuro nella barretta, scuro nel punto). Ritorna null se va, altrimenti cosa manca.
     */
    static String prova() {
        Bitmap bm = Bitmap.createBitmap(64, 58, Bitmap.Config.ARGB_8888);
        try {
            Avviso a = new Avviso();
            a.setBounds(0, 0, 64, 58);
            a.draw(new Canvas(bm));
            if (bm.getPixel(32, 51) != Theme.BETA) return "giallo assente";
            if (bm.getPixel(32, 28) != Theme.ON_LABEL) return "barretta assente";
            if (bm.getPixel(32, 46) != Theme.ON_LABEL) return "punto assente";
            return null;
        } finally {
            bm.recycle();
        }
    }
}
