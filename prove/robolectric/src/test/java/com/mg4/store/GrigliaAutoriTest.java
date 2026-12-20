// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * 0.4.5: griglia dello Store divisa per autore (profilo GitHub), giorno e notte.
 * - SWI68: due sezioni, ernestomicco2026-cell in cima e jamakr4 sotto (MG4 360 Camera App);
 * - SWI69 e SWI132: l'app di jamakr4 non c'e', quindi la sua sezione non compare;
 * - screenshot 1920×720 per il README (screenshots/autori-giorno.png, autori-notte.png, impostazioni-*.png, terzi.png).
 * Il catalogo e' apps.json del repository piu' la voce di jamakr4 come la scrive tools/aggiorna.py.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w1920dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrigliaAutoriTest {
    private static final File ROOT = new File("../..").getAbsoluteFile();

    private static JSONObject catalogo() throws Exception {
        JSONObject cat = new JSONObject(new String(Files.readAllBytes(new File(ROOT, "apps.json").toPath()), StandardCharsets.UTF_8));
        JSONArray apps = cat.getJSONArray("apps");
        boolean present = false;
        for (int i = 0; i < apps.length(); i++) if ("jamakr4-360".equals(apps.getJSONObject(i).optString("id"))) present = true;
        if (!present) {   // prima della pubblicazione: la voce generata dalla prova di aggiorna.py con i dati veri
            JSONObject v = new JSONObject(new String(Files.readAllBytes(new File("src/test/resources/voce-jamakr4.json").toPath()),
                    StandardCharsets.UTF_8));
            apps.put(v);
        }
        return cat;
    }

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

    /** Apre lo Store con il tema scelto, poi gli da' il catalogo per quel software e ridisegna la griglia. */
    private StoreActivity open(String fw, String theme) throws Exception {
        SharedPreferences p = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("store", 0);
        p.edit().putString("theme", theme).putString("lang", "it").putBoolean("controllo_fatto_" + BuildInfo.VERSION, true)
                .commit();
        ActivityController<StoreActivity> c = Robolectric.buildActivity(StoreActivity.class).setup();
        StoreActivity a = c.get();
        Thread.sleep(1500);   // il caricamento vero in background finisce (fuori dall'auto: "non riconosciuta")
        shadowOf(Looper.getMainLooper()).idle();
        List<Item> items = Item.parse(catalogo(), fw, a.getPackageManager());
        for (Item it : items) {
            File png = new File(ROOT, "icone/" + it.id + ".png");
            if (!png.exists()) png = new File("src/test/resources/" + it.id + ".png");
            if (png.exists()) it.bmp = BitmapFactory.decodeFile(png.getPath());
        }
        set(a, "fw", fw);
        set(a, "items", items);
        set(a, "state", 1);   // S_READY
        set(a, "cachedAt", 0L);
        call(a, "showBody");
        return a;
    }

    private static View find(View v, String tag) {
        if (tag.equals(v.getTag())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = find(g.getChildAt(i), tag);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** Dispone la schermata a 1920×720 (come sull'auto) prima di misurare o fotografare. */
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
        File out = new File(ROOT, "screenshots/" + name);
        try (FileOutputStream os = new FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
        System.out.println("screenshot: " + out.getName());
    }

    private static int count(List<Item> l, String author) {
        int n = 0;
        for (Item it : l) if (author.equals(it.author)) n++;
        return n;
    }

    @Test
    public void swi68_dueAutori_giornoENotte() throws Exception {
        for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
            StoreActivity a = open("SWI68", theme);
            View root = layout(a);
            View eco = find(root, "intestazione:ernestomicco2026-cell"), jam = find(root, "intestazione:jamakr4");
            assertNotNull("sezione di Ernesto", eco);
            assertNotNull("sezione di jamakr4", jam);
            int[] pe = new int[2], pj = new int[2];
            eco.getLocationInWindow(pe);
            jam.getLocationInWindow(pj);
            assertTrue("Ernesto in cima", pe[1] < pj[1]);
            @SuppressWarnings("unchecked") List<Item> items = (List<Item>) get(a, "items");
            assertEquals(1, count(items, "jamakr4"));
            Item cam = null;
            for (Item it : items) if (it.isThirdParty()) cam = it;
            assertNotNull(cam);
            assertEquals("com.drivehub.kamera", cam.pkg);
            assertEquals(64, cam.cert.length());
            assertTrue(Terzi.warnBeforeUninstall(cam));
            // verifiche del Controllo funzioni sulla schermata vera
            Method sc = StoreActivity.class.getDeclaredMethod("smallClose", View.OnClickListener.class);
            sc.setAccessible(true);
            Controlli.Esito tasti = Controlli.tasti(a, (View) get(a, "closeBtn"), (View) get(a, "gearBtn"),
                    (View) get(a, "refreshBtn"), (View) sc.invoke(a, (View.OnClickListener) v -> { }), (Theme) get(a, "t"), 1f);
            System.out.println("verifica.tasti: " + tasti.mark() + " · " + tasti.detail);
            assertEquals(tasti.detail, Controlli.OK, tasti.state);
            Controlli.Esito terzi = Controlli.terzi(org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("store", 0),
                    a.getPackageManager(), items);
            System.out.println("verifica.terzi: " + terzi.mark() + " · " + terzi.detail);
            assertEquals(terzi.detail, Controlli.OK, terzi.state);
            Controlli.Esito lic = Controlli.licenza(a);
            System.out.println("verifica.licenza: " + lic.mark() + " · " + lic.detail);
            assertEquals(lic.detail, Controlli.OK, lic.state);
            // per il README: griglia fatta scorrere fino alla sezione di jamakr4 (si vedono le due sezioni e la riga)
            android.widget.ScrollView sv = (android.widget.ScrollView) get(a, "gridScroll");
            sv.scrollTo(0, Math.max(0, pj[1] - 330));
            shot(a, Theme.DAY.equals(theme) ? "autori-giorno.png" : "autori-notte.png");
            // scheda dell'app di jamakr4 e impostazioni (X piccola, voce Licenza)
            Method d = StoreActivity.class.getDeclaredMethod("showDetail", Item.class);
            d.setAccessible(true);
            d.invoke(a, cam);
            if (Theme.NIGHT.equals(theme)) shot(a, "terzi.png");
            set(a, "settingsSection", 2);
            call(a, "showSettings");
            shot(a, Theme.DAY.equals(theme) ? "impostazioni-giorno.png" : "impostazioni-notte.png");
            call(a, "closeOverlay");
            a.finish();
        }
    }

    @Test
    public void swi69_e_swi132_senzaSezioneDiJamakr4() throws Exception {
        for (String fw : new String[]{"SWI69", "SWI132"}) {
            for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
                StoreActivity a = open(fw, theme);
                View root = a.getWindow().getDecorView();
                assertNotNull(find(root, "intestazione:ernestomicco2026-cell"));
                assertNull(fw + ": la sezione di jamakr4 non deve comparire", find(root, "intestazione:jamakr4"));
                @SuppressWarnings("unchecked") List<Item> items = (List<Item>) get(a, "items");
                assertEquals(fw + ": l'app di jamakr4 non deve esserci", 0, count(items, "jamakr4"));
                a.finish();
            }
        }
    }

    @Test
    public void swi133_conJamakr4() throws Exception {
        List<Item> items = Item.parse(catalogo(), "SWI133",
                org.robolectric.RuntimeEnvironment.getApplication().getPackageManager());
        assertEquals(1, count(items, "jamakr4"));
        List<String> order = new ArrayList<>(Terzi.byAuthor(items).keySet());
        assertEquals("ernestomicco2026-cell", order.get(0));
        assertEquals("jamakr4", order.get(order.size() - 1));
        assertFalse(Terzi.counts(items).isEmpty());
    }
}
