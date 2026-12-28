// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * 0.4.8: tema dal launcher (chiave «mg4_tema» seguita dal vivo, riga «Il tema segue MG4 Launcher», scelta dello Store
 * che resta salvata) e officina comune accesa da un'altra app (chi l'ha accesa, striscia sopra la griglia, installazioni
 * ferme, Termina dallo Store). Screenshot 1920×720 in screenshots/ (tema-launcher-*.png, officina-*-048.png).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w1920dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Novita048Test {
    private static final File ROOT = new File("../..").getAbsoluteFile();

    private static Object get(Object o, String name) throws Exception {
        Field f = StoreActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void set(Object o, String name, Object v) throws Exception {
        Field f = StoreActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(o, v);
    }

    private static void call(Object o, String name) throws Exception {
        Method m = StoreActivity.class.getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(o);
    }

    private static Application app() {
        return RuntimeEnvironment.getApplication();
    }

    private static void installa(String pkg, String name, boolean segue) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = pkg;
        pi.versionName = "1.0";
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = pkg;
        ai.nonLocalizedLabel = name;
        if (segue) {
            Bundle b = new Bundle();
            b.putInt(OfficinaRegole.META, 1);
            ai.metaData = b;
        }
        pi.applicationInfo = ai;
        shadowOf(app().getPackageManager()).installPackage(pi);
    }

    /** Scrive una chiave di Settings.Global e avvisa gli osservatori (come fa Android quando la scrive un'altra app). */
    private static void scrivi(String chiave, String valore) {
        Settings.Global.putString(app().getContentResolver(), chiave, valore);
        app().getContentResolver().notifyChange(Settings.Global.getUriFor(chiave), null);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private StoreActivity open(String theme) throws Exception {
        SharedPreferences p = app().getSharedPreferences("store", 0);
        p.edit().putString("theme", theme).putString("lang", "it").commit();
        StoreActivity a = Robolectric.buildActivity(StoreActivity.class).setup().get();
        Thread.sleep(1500);
        shadowOf(Looper.getMainLooper()).idle();
        JSONObject cat = new JSONObject(new String(Files.readAllBytes(new File(ROOT, "apps.json").toPath()), StandardCharsets.UTF_8));
        List<Item> items = Item.parse(cat, "SWI68", a.getPackageManager());
        for (Item it : items) {
            File png = new File(ROOT, "icone/" + it.id + ".png");
            if (png.exists()) it.bmp = BitmapFactory.decodeFile(png.getPath());
            File day = new File(ROOT, "icone/" + it.id + "-giorno.png");
            if (day.exists()) it.bmpDay = BitmapFactory.decodeFile(day.getPath());
        }
        set(a, "fw", "SWI68");
        set(a, "items", items);
        set(a, "state", 1);
        set(a, "cachedAt", 0L);
        call(a, "showBody");
        return a;
    }

    private static View layout(StoreActivity a) {
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1920, 720);
        return root;
    }

    private static void shot(StoreActivity a, String name) throws Exception {
        View root = layout(a);
        Bitmap b = Bitmap.createBitmap(1920, 720, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try (FileOutputStream os = new FileOutputStream(new File(ROOT, "screenshots/" + name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
        System.out.println("screenshot: " + name);
    }

    private static void collect(View v, List<View> out) {
        if (v instanceof TextView) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    private static boolean hasText(View root, String s) {
        List<View> tv = new ArrayList<>();
        collect(root, tv);
        for (View v : tv) if (((TextView) v).getText().toString().contains(s)) return true;
        return false;
    }

    private static Theme tema(StoreActivity a) throws Exception {
        return (Theme) get(a, "t");
    }

    @Test
    public void tema_seguitoDalLauncher() throws Exception {
        scrivi(TemaRegole.CHIAVE, "");
        StoreActivity a = open(Theme.NIGHT);   // scelta salvata dello Store: Notte
        assertFalse(tema(a).day);
        assertEquals(TemaRegole.SCELTA_APP, tema(a).fonte);
        assertTrue("osservatore registrato", Theme.osservatore);

        // il launcher passa a giorno: lo Store cambia da solo, senza riaprirsi (stessa Activity)
        scrivi(TemaRegole.CHIAVE, "giorno");
        assertTrue("giorno dal launcher", tema(a).day);
        assertEquals(TemaRegole.LAUNCHER, tema(a).fonte);
        assertFalse("nessuna nuova Activity", a.isFinishing());
        System.out.println("tema.cambio: " + Theme.ultimoCambio);
        assertTrue(Theme.ultimoCambio.startsWith("giorno · fonte launcher · "));
        long ms = Long.parseLong(Theme.ultimoCambio.replaceAll(".* · (\\d+) ms dopo.*", "$1"));
        assertTrue("entro 1 secondo: " + ms, ms < 1000);
        shot(a, "tema-launcher-catalogo-giorno.png");

        set(a, "settingsSection", 1);
        call(a, "showSettings");
        View ov = (View) get(a, "overlay");
        layout(a);
        assertTrue("riga del tema dal launcher", hasText(ov, "Il tema segue MG4 Launcher"));
        assertFalse("scelta del tema nascosta", hasText(ov, "Come il launcher"));
        shot(a, "tema-launcher-giorno.png");
        Controlli.Esito e = invokeTheme(a);
        System.out.println("verifica.tema: " + e.mark() + " · " + e.detail);
        assertEquals(e.detail, Controlli.OK, e.state);

        // il launcher passa a notte con le impostazioni aperte: restano aperte, ridisegnate
        scrivi(TemaRegole.CHIAVE, "notte");
        assertFalse(tema(a).day);
        assertTrue("impostazioni ancora aperte", (Boolean) get(a, "settingsOpen"));
        layout(a);
        assertTrue(hasText((View) get(a, "overlay"), "Il tema segue MG4 Launcher"));
        shot(a, "tema-launcher-notte.png");

        // il launcher smette di decidere («»): torna la scelta salvata dello Store (Notte), che non si era cancellata
        scrivi(TemaRegole.CHIAVE, "");
        assertEquals(TemaRegole.SCELTA_APP, tema(a).fonte);
        assertFalse(tema(a).day);
        assertEquals("night", app().getSharedPreferences("store", 0).getString("theme", ""));
        layout(a);
        assertTrue("torna la scelta del tema", hasText((View) get(a, "overlay"), "Come il launcher"));
        // valore strano = come vuota
        scrivi(TemaRegole.CHIAVE, "sera");
        assertEquals(TemaRegole.SCELTA_APP, tema(a).fonte);
        a.finish();
    }

    private static Controlli.Esito invokeTheme(StoreActivity a) throws Exception {
        Method m = Controlli.class.getDeclaredMethod("theme", android.content.Context.class, Theme.class, SharedPreferences.class);
        m.setAccessible(true);
        return (Controlli.Esito) m.invoke(null, a, tema(a), app().getSharedPreferences("store", 0));
    }

    @Test
    public void officina_accesaDaUnAltraApp() throws Exception {
        shadowOf(app()).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        installa("com.mg4.clima", "MG4 Clima", true);
        installa("com.mg4.radio", "MG4 Radio", false);
        scrivi(OfficinaRegole.CHIAVE, "0");
        for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
            StoreActivity a = open(theme);
            boolean day = Theme.DAY.equals(theme);
            if (day) {
                // MG4 Clima accende l'officina mentre lo Store e' aperto
                scrivi(OfficinaRegole.CHIAVE_DA, "com.mg4.clima");
                scrivi(OfficinaRegole.CHIAVE, String.valueOf(System.currentTimeMillis() + 3 * 86_400_000L));
            }
            assertTrue(Officina.attiva(a));
            View root = layout(a);
            assertTrue("striscia dell'officina", hasText(root, "Lo Store non installa e non propone aggiornamenti."));
            assertTrue("chi l'ha accesa", hasText(root, "Accesa da MG4 Clima"));
            assertFalse("niente Aggiorna tutto", hasText(root, "Aggiorna tutto"));
            shot(a, day ? "officina-striscia-giorno.png" : "officina-striscia-notte.png");

            set(a, "settingsSection", 2);
            call(a, "showSettings");
            View ov = (View) get(a, "overlay");
            layout(a);
            assertTrue(hasText(ov, "Modalità officina (tutte le app MG4)"));
            assertTrue(hasText(ov, "Attiva fino al"));
            assertTrue(hasText(ov, "Accesa da MG4 Clima"));
            assertTrue(hasText(ov, "Termina"));
            assertTrue(hasText(ov, "non la segue ancora"));
            shot(a, day ? "officina-048-giorno.png" : "officina-048-notte.png");
            call(a, "closeOverlay");

            // in officina lo Store non installa: Aggiorna tutto non parte
            call(a, "updateAll");
            assertFalse((Boolean) get(a, "installing"));
            assertEquals("Modalità officina attiva: per installare, termina l'officina.", ShadowToast.getTextOfLatestToast());
            Controlli.Esito e = Controlli.officina(a, new ArrayList<Item>());
            System.out.println("verifica.officina: " + e.mark() + " · " + e.detail);
            assertEquals(e.detail, Controlli.OK, e.state);
            assertTrue(e.detail.contains("accesa da com.mg4.clima") && e.detail.contains("osservatore registrato"));
            if (!day) {
                // Termina dallo Store: «0» e mg4_officina_da = lo Store; la striscia sparisce
                assertTrue(Officina.termina(a));
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals("0", Settings.Global.getString(app().getContentResolver(), OfficinaRegole.CHIAVE));
                assertEquals("com.mg4.store", Settings.Global.getString(app().getContentResolver(), OfficinaRegole.CHIAVE_DA));
                call(a, "showBody");
                assertFalse(hasText(layout(a), "Lo Store non installa"));
            }
            a.finish();
        }
    }

    @Test
    public void officina_confermaConElenco() throws Exception {
        shadowOf(app()).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        scrivi(OfficinaRegole.CHIAVE, "0");
        for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
            StoreActivity a = open(theme);
            Method conf = StoreActivity.class.getDeclaredMethod("confirmOfficina", int.class);
            conf.setAccessible(true);
            conf.invoke(a, 3);
            View root = layout(a);
            assertTrue(hasText(root, "Attivare la modalità officina?"));
            assertTrue(hasText(root, "La telecamera 360 originale resta sempre disponibile."));
            assertTrue(hasText(root, "Finisce da sola, o prima con «Termina»."));
            shot(a, Theme.DAY.equals(theme) ? "officina-conferma-giorno.png" : "officina-conferma-notte.png");
            a.finish();
        }
    }
}
