// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import android.widget.ImageView;
import android.widget.TextView;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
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
 * 0.4.6: riquadro "Modalita' officina per tutte le app" (spento e attivo, con app che la seguono e non), griglia del
 * catalogo giorno e notte con le icone chiare, finestra delle novita' (corta di giorno, lunga di notte).
 * Screenshot 1920×720 in screenshots/ (officina-*.png, catalogo-*.png, novita-*.png).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w1920dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Novita046Test {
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

    /** App finta installata: pacchetto, nome e (se segue = true) il meta-data mg4.officina_comune = "1". */
    private static void installa(String pkg, String name, Boolean segue) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = pkg;
        pi.versionName = "1.0";
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = pkg;
        ai.nonLocalizedLabel = name;
        ai.flags = 0;
        if (segue != null) {
            Bundle b = new Bundle();
            // come lo salva Android da android:value="1" nel manifest: un NUMERO (Integer), non un testo
            b.putInt(OfficinaRegole.META, segue ? 1 : 0);
            ai.metaData = b;
        }
        pi.applicationInfo = ai;
        shadowOf(app().getPackageManager()).installPackage(pi);
    }

    private StoreActivity open(String fw, String theme, boolean dayIcons) throws Exception {
        SharedPreferences p = app().getSharedPreferences("store", 0);
        p.edit().putString("theme", theme).putString("lang", "it").commit();
        StoreActivity a = Robolectric.buildActivity(StoreActivity.class).setup().get();
        Thread.sleep(1500);
        shadowOf(Looper.getMainLooper()).idle();
        JSONObject cat = new JSONObject(new String(Files.readAllBytes(new File(ROOT, "apps.json").toPath()), StandardCharsets.UTF_8));
        List<Item> items = Item.parse(cat, fw, a.getPackageManager());
        for (Item it : items) {
            File png = new File(ROOT, "icone/" + it.id + ".png");
            if (png.exists()) it.bmp = BitmapFactory.decodeFile(png.getPath());
            File day = new File("src/test/resources/giorno/" + it.id + "-giorno.png");   // come le scrivera' l'azione
            if (dayIcons && day.exists() && !it.isThirdParty()) it.bmpDay = BitmapFactory.decodeFile(day.getPath());
        }
        set(a, "fw", fw);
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

    private static void collect(View v, List<View> out, Class<?> type) {
        if (type.isInstance(v)) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out, type);
    }

    private static boolean hasText(View root, String s) {
        List<View> tv = new ArrayList<>();
        collect(root, tv, TextView.class);
        for (View v : tv) if (((TextView) v).getText().toString().contains(s)) return true;
        return false;
    }

    @Test
    public void officina_spentaEAttiva() throws Exception {
        shadowOf(app()).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        installa("com.mg4.clima", "MG4 Clima", true);
        installa("com.mg4.energy", "MG4 Energia", true);
        installa("com.mg4.radio", "MG4 Radio", null);
        installa("com.drivehub.kamera", "MG4 360 Camera App", null);   // altro autore: non e' nell'elenco
        Settings.Global.putString(app().getContentResolver(), OfficinaRegole.CHIAVE, "0");

        StoreActivity a = open("SWI68", Theme.DAY, true);
        set(a, "settingsSection", 2);
        call(a, "showSettings");
        layout(a);
        View root = (View) get(a, "overlay");   // solo le impostazioni (la griglia resta dietro)
        assertTrue("titolo del riquadro", hasText(root, "Modalità officina (tutte le app MG4)"));
        assertTrue("scelta 7 giorni", hasText(root, "7 giorni"));
        assertTrue("Clima la segue", hasText(root, "MG4 Clima"));
        assertTrue("Radio non la segue ancora", hasText(root, "non la segue ancora"));
        assertFalse("app di altri autori fuori dall'elenco", hasText(root, "MG4 360 Camera App"));
        shot(a, "officina-giorno.png");

        // conferma e attivazione per 3 giorni
        Method conf = StoreActivity.class.getDeclaredMethod("confirmOfficina", int.class);
        conf.setAccessible(true);
        conf.invoke(a, 3);
        assertTrue("finestra di conferma", hasText(layout(a), "Attivare la modalità officina?"));
        call(a, "closeOverlay");
        long prima = System.currentTimeMillis();
        assertTrue(Officina.attiva(a, 3));
        long fine = Officina.fine(a);
        assertTrue("fine tra 3 giorni", Math.abs(fine - (prima + 3 * 86_400_000L)) < 60_000);
        assertTrue(Officina.attiva(a));
        Controlli.Esito e = Controlli.officina(a, new ArrayList<Item>());
        System.out.println("verifica.officina: " + e.mark() + " · " + e.detail);
        assertEquals(e.detail, Controlli.OK, e.state);
        assertTrue(e.detail.contains("com.mg4.clima") && e.detail.contains("com.mg4.radio") && e.detail.contains("attiva fino al"));
        a.finish();

        StoreActivity b = open("SWI68", Theme.NIGHT, true);
        set(b, "settingsSection", 2);
        call(b, "showSettings");
        View r2 = layout(b);
        assertTrue("Attiva fino a ...", hasText(r2, "Attiva fino a"));
        assertTrue("tasto Termina", hasText(r2, "Termina"));
        shot(b, "officina-notte.png");
        assertTrue(Officina.termina(b));
        assertFalse(Officina.attiva(b));
        assertEquals("0", Settings.Global.getString(app().getContentResolver(), OfficinaRegole.CHIAVE));

        // chiave scaduta: si rimette a 0
        Settings.Global.putString(app().getContentResolver(), OfficinaRegole.CHIAVE, String.valueOf(System.currentTimeMillis() - 1000));
        assertTrue(Officina.pulisciScaduta(b, "prova"));
        assertEquals("0", Settings.Global.getString(app().getContentResolver(), OfficinaRegole.CHIAVE));
        b.finish();
    }

    @Test
    public void officina_senzaPermesso() throws Exception {
        shadowOf(app()).denyPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        StoreActivity a = open("SWI68", Theme.DAY, false);
        assertFalse(Officina.puoScrivere(a));
        assertFalse(Officina.attiva(a, 1));
        set(a, "settingsSection", 2);
        call(a, "showSettings");
        assertTrue(hasText(layout(a), "non può cambiarla"));
        assertFalse("senza permesso niente Attiva", hasText(layout(a), "7 giorni"));
        Controlli.Esito e = Controlli.officina(a, new ArrayList<Item>());
        System.out.println("verifica.officina (senza permesso): " + e.mark() + " · " + e.detail);
        // 0.4.8: senza permesso non e' un errore (solo stato), ma si scrive nella verifica
        assertEquals(e.detail, Controlli.OK, e.state);
        assertTrue(e.detail.contains("permesso di scrivere no (solo stato)"));
        a.finish();
    }

    @Test
    public void catalogo_giornoENotte() throws Exception {
        for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
            StoreActivity a = open("SWI68", theme, true);
            View root = layout(a);
            List<View> imgs = new ArrayList<>();
            collect(root, imgs, ImageView.class);
            int chiare = 0, catalogo = 0;
            for (View v : imgs) {
                Object tag = v.getTag(R.id.tag_icon);
                if (tag == null) continue;
                if ((Integer) tag == IconaScelta.CATALOGO_GIORNO) chiare++;
                if ((Integer) tag == IconaScelta.CATALOGO) catalogo++;
            }
            System.out.println("icone " + theme + ": chiare " + chiare + " · catalogo " + catalogo);
            if (Theme.DAY.equals(theme)) assertTrue("di giorno le icone chiare del catalogo", chiare >= 5);
            else assertEquals("di notte nessuna icona chiara", 0, chiare);
            @SuppressWarnings("unchecked") List<Item> items = (List<Item>) get(a, "items");
            Controlli.Esito e = Controlli.icone(a, items, Theme.DAY.equals(theme));
            System.out.println("verifica.icone: " + e.mark() + " · " + e.detail);
            assertEquals(e.detail, Controlli.OK, e.state);
            shot(a, Theme.DAY.equals(theme) ? "catalogo-giorno.png" : "catalogo-notte.png");
            a.finish();
        }
        // lo Store stesso: icona chiara dal suo meta-data mg4.icona_giorno, scura da android:icon
        android.content.pm.PackageManager pm = app().getPackageManager();
        assertTrue("meta-data mg4.icona_giorno dello Store", Icons.hasDay(pm, "com.mg4.store"));
        assertNotNull(Icons.installed(pm, "com.mg4.store", true));
        assertNotNull(Icons.installed(pm, "com.mg4.store", false));
    }

    @Test
    public void novita_cortaELunga() throws Exception {
        for (String theme : new String[]{Theme.DAY, Theme.NIGHT}) {
            StoreActivity a = open("SWI68", theme, true);
            boolean day = Theme.DAY.equals(theme);
            String[] corta = {L.s(R.string.news_046_1), L.s(R.string.news_046_2), L.s(R.string.news_046_3)};
            List<String> l = new ArrayList<>();
            for (int i = 0; i < 6; i++) for (String s : corta) l.add(s);
            String[] voci = day ? corta : l.toArray(new String[0]);
            Method sn = StoreActivity.class.getDeclaredMethod("showNews", String.class, String[].class);
            sn.setAccessible(true);
            sn.invoke(a, L.f(R.string.news_title, "0.4.6"), voci);
            View root = layout(a);
            View news = (View) get(a, "newsView");
            assertNotNull(news);
            View card = ((ViewGroup) news).getChildAt(0);
            int[] pos = new int[2];
            card.getLocationInWindow(pos);
            System.out.println("novità " + theme + ": riquadro " + card.getWidth() + "×" + card.getHeight() + " a y=" + pos[1]);
            assertEquals("larghezza 1000", 1000, card.getWidth());
            assertTrue("almeno 30 sopra", pos[1] >= 30);
            assertTrue("almeno 30 sotto", pos[1] + card.getHeight() <= 720 - 30);
            assertTrue(hasText(root, "Novità della versione 0.4.6"));
            assertTrue(hasText(root, "OK"));
            shot(a, day ? "novita-giorno.png" : "novita-notte.png");
            call(a, "closeNews");
            assertNull(get(a, "newsView"));
            a.finish();
        }
        // prima installazione: niente finestra, versione segnata come vista
        SharedPreferences p = app().getSharedPreferences("store", 0);
        p.edit().putInt("novita_vista", 0).commit();
        StoreActivity a = open("SWI68", Theme.DAY, false);
        Method m = StoreActivity.class.getDeclaredMethod("maybeShowNews", String.class);
        m.setAccessible(true);
        m.invoke(a, "prova");
        assertNull("alla prima installazione non compare", get(a, "newsView"));
        assertEquals(BuildInfo.CODE, p.getInt("novita_vista", 0));
        Controlli.Esito e = Controlli.novita(p);
        System.out.println("verifica.novita: " + e.mark() + " · " + e.detail);
        assertEquals(e.detail, Controlli.OK, e.state);
        a.finish();
    }
}
