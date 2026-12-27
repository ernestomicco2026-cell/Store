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
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 0.4.7: scheda con «Salta questa versione» (giorno), scheda con la versione saltata e «Annulla salto» (notte), elenco
 * «Altre versioni», conferma prima di disinstallare il launcher, chiave comune mg4_salta_<pacchetto> scritta e svuotata,
 * aggiornamento obbligatorio senza «Salta». Screenshot 1920×720 in screenshots/.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w1920dp-h720dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Versioni047Test {
    private static final File ROOT = new File("../..").getAbsoluteFile();
    private static final String SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private static Application app() {
        return RuntimeEnvironment.getApplication();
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

    private static void installa(String pkg, String name, String ver, int code) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = pkg;
        pi.versionName = ver;
        pi.versionCode = code;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = pkg;
        ai.nonLocalizedLabel = name;
        pi.applicationInfo = ai;
        shadowOf(app().getPackageManager()).installPackage(pi);
    }

    /** Voce del catalogo con 5 versioni (una sconsigliata, da non mostrare). */
    private static Item voce(String id, String pkg, String nome, String ver, int code, boolean obbligatoria, String... vers) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", id).put("nome", nome).put("pacchetto", pkg).put("versione", ver).put("codice_versione", code)
                .put("file", "apk/" + id + "/x-" + ver + ".apk").put("dimensione", 330000).put("sha256", SHA)
                .put("note", "Novità della " + ver + ": correzioni e miglioramenti.").put("repo", "ernestomicco2026-cell/" + id)
                .put("autore", "ernestomicco2026-cell");
        if (obbligatoria) o.put("obbligatoria", true);
        JSONArray vs = new JSONArray();
        for (String v : vers) vs.put(new JSONObject().put("versione", v).put("file", "apk/" + id + "/versioni/x-" + v + ".apk")
                .put("dimensione", 320000).put("sha256", SHA).put("note", "Note della versione " + v + ": tasti più grandi, avvio più rapido e correzioni."));
        o.put("versioni", vs);
        o.put("sconsigliate", new JSONArray().put("0.3.1"));
        Item it = Item.fromJson(o);
        it.refresh(app().getPackageManager());
        return it;
    }

    private StoreActivity open(String theme) throws Exception {
        SharedPreferences p = app().getSharedPreferences("store", 0);
        p.edit().putString("theme", theme).putString("lang", "it").commit();
        StoreActivity a = Robolectric.buildActivity(StoreActivity.class).setup().get();
        Thread.sleep(800);
        shadowOf(Looper.getMainLooper()).idle();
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

    private static void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    private static TextView find(View root, String s) {
        List<TextView> l = new ArrayList<>();
        collect(root, l);
        for (TextView t : l) if (t.getText().toString().equals(s)) return t;
        for (TextView t : l) if (t.getText().toString().contains(s)) return t;
        return null;
    }

    private static void detail(StoreActivity a, Item it) throws Exception {
        Method m = StoreActivity.class.getDeclaredMethod("showDetail", Item.class);
        m.setAccessible(true);
        m.invoke(a, it);
    }

    private static void icon(Item it) {
        File png = new File(ROOT, "icone/" + it.id + ".png");
        if (png.exists()) it.bmp = BitmapFactory.decodeFile(png.getPath());
    }

    @Test
    public void saltaEAnnulla_giornoENotte() throws Exception {
        shadowOf(app()).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS);
        installa("com.mg4.browser", "MG4 Browser", "0.3.3", 33);
        StoreActivity a = open(Theme.DAY);
        Item it = voce("browser", "com.mg4.browser", "MG4 Browser", "0.3.4", 34, false, "0.3.4", "0.3.3", "0.3.2", "0.3.1", "0.3.0", "0.2.0");
        icon(it);
        set(a, "items", new ArrayList<>(Collections.singletonList(it)));
        assertEquals("aggiornamento disponibile", Item.UPDATE, it.state);
        assertEquals("5 versioni, la sconsigliata 0.3.1 fuori", 5, it.versioni.size());
        for (VersioniRegole.Versione v : it.versioni) assertFalse("0.3.1".equals(v.versione));
        detail(a, it);
        View ov = (View) get(a, "overlay");
        layout(a);
        assertNotNull("tasto «Salta questa versione»", find(ov, "Salta questa versione"));
        assertNotNull("tasto «Altre versioni»", find(ov, "Altre versioni"));
        shot(a, "salta-giorno.png");

        find(ov, "Salta questa versione").performClick();
        assertEquals("chiave comune scritta", "0.3.4", Settings.Global.getString(app().getContentResolver(), "mg4_salta_com.mg4.browser"));
        assertEquals("non più aggiornabile (anche per «Aggiorna tutto»)", Item.INSTALLED, it.state);
        assertEquals("0.3.4", it.skipped);
        Controlli.Esito e = Controlli.salta(a, Collections.singletonList(it));
        System.out.println("verifica.salta: " + e.mark() + " · " + e.detail);
        assertEquals(e.detail, Controlli.OK, e.state);
        a.finish();

        StoreActivity b = open(Theme.NIGHT);
        Item it2 = voce("browser", "com.mg4.browser", "MG4 Browser", "0.3.4", 34, false, "0.3.4", "0.3.3", "0.3.2", "0.3.1", "0.3.0");
        icon(it2);
        set(b, "items", new ArrayList<>(Collections.singletonList(it2)));
        assertEquals("salto ricordato", "0.3.4", it2.skipped);
        detail(b, it2);
        View ov2 = (View) get(b, "overlay");
        layout(b);
        assertNotNull(find(ov2, "Versione 0.3.4 saltata"));
        assertNotNull(find(ov2, "Annulla salto"));
        shot(b, "salta-notte.png");

        // esce la 0.3.5: l'app torna aggiornabile anche con la 0.3.4 saltata
        Item nuova = voce("browser", "com.mg4.browser", "MG4 Browser", "0.3.5", 35, false, "0.3.5", "0.3.4");
        assertEquals(Item.UPDATE, nuova.state);
        assertEquals("", nuova.skipped);

        find(ov2, "Annulla salto").performClick();
        assertEquals("chiave comune svuotata", "", Settings.Global.getString(app().getContentResolver(), "mg4_salta_com.mg4.browser"));
        assertEquals(Item.UPDATE, it2.state);

        // aggiornamento obbligatorio: niente «Salta»
        Item obb = voce("browser", "com.mg4.browser", "MG4 Browser", "0.3.4", 34, true, "0.3.4", "0.3.3");
        detail(b, obb);
        layout(b);
        assertNull("obbligatorio: niente «Salta questa versione»", find((View) get(b, "overlay"), "Salta questa versione"));
        b.finish();
    }

    @Test
    public void altreVersioni_eConfermaLauncher() throws Exception {
        installa("com.mg4.launcher", "MG4 Launcher", "2.0.1", 201);
        StoreActivity a = open(Theme.DAY);
        Item it = voce("launcher-swi68", "com.mg4.launcher", "MG4 Launcher", "2.0.1", 201, false, "2.0.1", "2.0.0");
        icon(it);
        set(a, "items", new ArrayList<>(Collections.singletonList(it)));
        Method sv = StoreActivity.class.getDeclaredMethod("showVersions", Item.class);
        sv.setAccessible(true);
        sv.invoke(a, it);
        View ov = (View) get(a, "overlay");
        layout(a);
        assertNotNull(find(ov, "installata"));
        assertNotNull("«Installa questa versione» per la 2.0.0", find(ov, "Installa questa versione"));
        shot(a, "versioni-giorno.png");
        a.finish();

        StoreActivity b = open(Theme.NIGHT);
        set(b, "items", new ArrayList<>(Collections.singletonList(it)));
        VersioniRegole.Versione v = it.versioni.get(1);
        Method rq = StoreActivity.class.getDeclaredMethod("richiesta", Item.class, VersioniRegole.Versione.class);
        rq.setAccessible(true);
        CambioVersione.Richiesta r = (CambioVersione.Richiesta) rq.invoke(b, it, v);
        assertTrue("launcher riconosciuto", r.launcher);
        assertTrue("2.0.0 è più vecchia", r.indietro());
        Method cu = StoreActivity.class.getDeclaredMethod("confirmUninstallForVersion", Item.class, VersioniRegole.Versione.class,
                CambioVersione.Richiesta.class);
        cu.setAccessible(true);
        cu.invoke(b, it, v, r);
        View ov2 = (View) get(b, "overlay");
        layout(b);
        assertNotNull(find(ov2, "Tornare alla versione 2.0.0?"));
        assertNotNull("avviso più forte per il launcher", find(ov2, "home originale MG"));
        assertNotNull(find(ov2, "Annulla"));
        assertNotNull(find(ov2, "Continua"));
        shot(b, "versione-launcher-notte.png");
        b.finish();
    }

    @Test
    public void controlli_shaEVersioni() throws Exception {
        assertNotNull("sha256 che non torna = niente installazione", Installer.checkApk(new byte[]{1, 2, 3}, 3, SHA));
        assertNull(Installer.checkApk(new byte[]{1, 2, 3}, 3, Installer.sha256Hex(new byte[]{1, 2, 3})));
        installa("com.mg4.radio", "MG4 Radio", "0.1.6", 16);
        Item r = voce("radio", "com.mg4.radio", "MG4 Radio", "0.1.7", 17, false, "0.1.7", "0.1.6", "0.1.5");
        Item r2 = Item.fromJson(new JSONObject("{\"id\":\"radio\",\"pacchetto\":\"com.mg4.radio\",\"versione\":\"0.1.7\","
                + "\"codice_versione\":17,\"file\":\"apk/radio/MG4Radio-0.1.7.apk\",\"dimensione\":1,\"sha256\":\"" + SHA + "\","
                + "\"sconsigliate\":[\"0.1.7\"],\"versioni\":[{\"versione\":\"0.1.6\",\"file\":\"apk/radio/versioni/MG4Radio-0.1.6.apk\","
                + "\"dimensione\":2,\"sha256\":\"" + SHA + "\",\"note\":\"\"}]}"));
        r2.refresh(app().getPackageManager());
        assertTrue("0.1.7 sconsigliata: si usa la 0.1.6", r2.swapped && "0.1.6".equals(r2.version));
        assertEquals("0.1.6 installata: niente aggiornamento", Item.INSTALLED, r2.state);
        Controlli.Esito e = Controlli.versioni(java.util.Arrays.asList(r, r2));
        System.out.println("verifica.versioni: " + e.mark() + " · " + e.detail);
        assertEquals(e.detail, Controlli.OK, e.state);
    }
}
