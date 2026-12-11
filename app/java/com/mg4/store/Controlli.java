package com.mg4.store;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 0.3.3: controllo automatico delle funzioni di questa versione. Ogni punto ha esito ✓, ✗ oppure "non disponibile su
 * questa auto" (che non conta come errore) e scrive la sua riga nel log ("controllo.&lt;punto&gt;").
 * Parte da solo una volta per versione (al primo avvio dopo l'installazione o l'aggiornamento) e a mano da
 * Impostazioni → Controllo funzioni. Non cambia niente sull'auto: solo letture.
 */
final class Controlli {
    static final int OK = 0, FAIL = 1, NA = 2;
    /** Dimensione massima dei pezzi della WebView (0.3.3: 8 MB, prima 40 MB). */
    static final long WEBVIEW_PIECE_MAX = 8_000_000L;
    /** Spazio minimo libero tra la X e il bordo basso, dove il launcher riconosce lo swipe (px a densita' 1). */
    static final int BOTTOM_FREE_PX = 200;

    static final class Esito {
        final String key;
        final int label, state;
        final String detail;

        Esito(String key, int label, int state, String detail) {
            this.key = key;
            this.label = label;
            this.state = state;
            this.detail = detail;
        }

        String mark() {
            return state == OK ? "✓" : state == FAIL ? "✗" : "–";
        }
    }

    private Controlli() {
    }

    /** Si fa in automatico solo una volta per versione. */
    static boolean due(SharedPreferences p) {
        return p.getInt("check_done_code", 0) != BuildInfo.CODE;
    }

    static void markDone(SharedPreferences p) {
        p.edit().putInt("check_done_code", BuildInfo.CODE).apply();
    }

    /** Parte da fare sul thread principale: la X (misura e posizione reali sullo schermo) e il tema applicato. */
    static List<Esito> onScreen(Activity a, View x, Theme applied, SharedPreferences p) {
        List<Esito> out = new ArrayList<>();
        out.add(close(a, x));
        out.add(back(a));
        out.add(theme(a, applied, p));
        return out;
    }

    /** Parte da fare in background (rete): pezzi della WebView e invio dei log. */
    static List<Esito> inBackground(Context c, Api api, List<Item> catalog) {
        List<Esito> out = new ArrayList<>();
        out.add(webview(c, api));
        out.add(alpha(catalog));
        out.add(avviso());
        out.add(rete(c));
        out.add(log(c));
        out.add(edizioni(catalog));
        out.add(coda(c));
        out.add(installa(c));
        out.add(presa(c));
        return out;
    }

    /**
     * 0.4.2 verifica.edizioni: per le app con piu' edizioni (oggi il Task Manager) il catalogo ha i certificati,
     * l'edizione installata e' riconosciuta e quella giusta e' disponibile. ✗ solo se manca qualcosa nel NOSTRO
     * catalogo; un'app con una firma diversa da tutte e' "non disponibile" (non e' un errore dello Store).
     */
    private static Esito edizioni(List<Item> catalog) {
        Item tm = null;
        if (catalog != null) for (Item it : catalog) if (it.edizioni.size() > 1) tm = it;
        if (tm == null) return new Esito("verifica.edizioni", R.string.chk_editions, NA, "nessuna app con più edizioni nel catalogo");
        String names = "";
        for (Item.Edizione e : tm.edizioni) names += (names.isEmpty() ? "" : "/") + e.name;
        if (!tm.hasEditions()) {
            return new Esito("verifica.edizioni", R.string.chk_editions, FAIL, tm.id + " · edizioni " + names
                    + " senza certificato nel catalogo");
        }
        String d = tm.id + " " + tm.version + " · edizioni " + names + " · installata: "
                + (tm.installedEdition.isEmpty() ? "nessuna" : tm.installedEdition) + " · scelta: "
                + (tm.chosenEdition.isEmpty() ? "nessuna" : tm.chosenEdition);
        if ("sconosciuta".equals(tm.installedEdition)) {
            return new Esito("verifica.edizioni", R.string.chk_editions, NA, d + " · firma non dello Store");
        }
        return new Esito("verifica.edizioni", R.string.chk_editions, OK, d);
    }

    /** 0.4.2 verifica.coda: esito dell'ultimo "Aggiorna tutto" (completata / in pausa / fallita per la rete). */
    /**
     * 0.4.4 verifica.installa: prima di installare lo Store confronta dimensione e sha256 dell'APK con il catalogo.
     * Prova interna (un APK finto giusto deve passare, uno con un byte cambiato o una dimensione diversa no) piu'
     * l'esito dell'ultima installazione vera: «sha256 controllato all'ultima installazione: sì/no».
     */
    private static Esito installa(Context c) {
        try {
            byte[] prova = "MG4 Store 0.4.4 prova APK".getBytes("UTF-8");
            String sha = Installer.sha256Hex(prova);
            boolean giusto = Installer.checkApk(prova, prova.length, sha) == null;
            byte[] cambiato = prova.clone();
            cambiato[0] ^= 1;
            boolean rifiutaSha = Installer.checkApk(cambiato, cambiato.length, sha) != null;
            boolean rifiutaPeso = Installer.checkApk(prova, prova.length + 1, sha) != null;
            boolean rifiutaVuoto = Installer.checkApk(prova, prova.length, "") != null;
            boolean interna = giusto && rifiutaSha && rifiutaPeso && rifiutaVuoto;
            String last = c.getSharedPreferences("store", Context.MODE_PRIVATE).getString(Installer.PREF_LAST_CHECK, "");
            String detail = "prova interna " + (interna ? "ok" : "SBAGLIATA") + " · sha256 controllato all'ultima installazione: "
                    + (last.isEmpty() ? "nessuna installazione ancora con questa versione" : last.startsWith("sì") ? last : "sì · " + last);
            if (!interna) return new Esito("verifica.installa", R.string.chk_install, FAIL, detail);
            return new Esito("verifica.installa", R.string.chk_install, last.isEmpty() ? NA : OK, detail);
        } catch (Throwable e) {
            return new Esito("verifica.installa", R.string.chk_install, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    /**
     * 0.4.4 verifica.presa: per togliere MG4 Vista senza lasciare spenta la retromarcia dell'originale servono il
     * permesso di cambiare lo stato dei componenti e il ricevitore dell'originale. Solo letture, piu' l'esito
     * dell'ultima disinstallazione di MG4 Vista.
     */
    private static Esito presa(Context c) {
        try {
            String last = c.getSharedPreferences("store", Context.MODE_PRIVATE).getString(Vista.PREF_LAST, "");
            String rec = Vista.receiverState(c);
            if (rec == null) return new Esito("verifica.presa", R.string.chk_cam_hold, NA,
                    "telecamera originale non presente su questa auto");
            boolean perm = c.checkSelfPermission("android.permission.CHANGE_COMPONENT_ENABLED_STATE")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
            String detail = "permesso " + (perm ? "sì" : "NO") + " · ricevitore retromarcia dell'originale: " + rec
                    + " · ultima disinstallazione di MG4 Vista: " + (last.isEmpty() ? "nessuna" : last);
            return new Esito("verifica.presa", R.string.chk_cam_hold, perm ? OK : FAIL, detail);
        } catch (Throwable e) {
            return new Esito("verifica.presa", R.string.chk_cam_hold, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    private static Esito coda(Context c) {
        String last = c.getSharedPreferences("store", Context.MODE_PRIVATE).getString("coda_ultima", "");
        if (last.isEmpty()) return new Esito("verifica.coda", R.string.chk_queue, NA, "nessun Aggiorna tutto ancora");
        if (last.startsWith("completata")) return new Esito("verifica.coda", R.string.chk_queue, OK, "ultima: " + last);
        // pausa o fallita per la rete: non e' un errore dello Store
        return new Esito("verifica.coda", R.string.chk_queue, NA, "ultima: " + last);
    }

    static void write(List<Esito> list) {
        for (Esito e : list) {
            Diag.line(e.key.contains(".") ? e.key : "controllo." + e.key, (e.state == OK ? "✓" : e.state == FAIL ? "✗" : "non disponibile su questa auto")
                    + (e.detail.isEmpty() ? "" : " · " + e.detail));
        }
    }

    static String summary(List<Esito> list) {
        int ok = 0, ko = 0, na = 0;
        for (Esito e : list) {
            if (e.state == OK) ok++;
            else if (e.state == FAIL) ko++;
            else na++;
        }
        return ok + " ✓ · " + ko + " ✗ · " + na + " non disponibili";
    }

    // ---------------------------------------------------------------- punti

    /** X: c'e', e' visibile, ha la misura di MG4 Clima ed e' lontana dal bordo basso (swipe del launcher libero). */
    private static Esito close(Activity a, View x) {
        if (x == null || !x.isShown() || x.getWidth() == 0) {
            return new Esito("x", R.string.chk_close, FAIL, "tasto X non visibile");
        }
        int[] pos = new int[2];
        x.getLocationOnScreen(pos);
        View root = a.getWindow().getDecorView();
        int w = root.getWidth(), h = root.getHeight();
        int right = w - pos[0] - x.getWidth(), bottomFree = h - pos[1] - x.getHeight();
        String d = "misura " + x.getWidth() + "×" + x.getHeight() + " px · dal bordo destro " + right + " px · dall'alto "
                + pos[1] + " px · libero sotto " + bottomFree + " px (schermo " + w + "×" + h + ")";
        boolean inside = pos[0] >= 0 && pos[1] >= 0 && right >= 0;
        boolean square = Math.abs(x.getWidth() - x.getHeight()) <= 1;
        return new Esito("x", R.string.chk_close, inside && square && bottomFree >= BOTTOM_FREE_PX ? OK : FAIL, d);
    }

    /** Ritorno all'app di prima: si deve poter leggere l'elenco delle app aperte (senza, solo finish()). */
    private static Esito back(Activity a) {
        int n = Ritorno.tasksVisible(a);
        String d = "aperto da " + Ritorno.from() + " (" + Ritorno.via() + ")";
        if (n < 0) return new Esito("ritorno", R.string.chk_return, FAIL, "elenco delle app aperte non leggibile · " + d);
        // sull'auto c'e' sempre almeno la home: zero altre app vuol dire che l'elenco non si vede (permesso REAL_GET_TASKS)
        if (n == 0) return new Esito("ritorno", R.string.chk_return, FAIL, "nessuna altra app visibile · " + d);
        return new Esito("ritorno", R.string.chk_return, OK, n + " altre app aperte · " + d);
    }

    /** Tema: quello applicato e' quello giusto per la scelta fatta (Come il launcher = giorno/notte del sistema). */
    private static Esito theme(Context c, Theme applied, SharedPreferences p) {
        String mode = p.getString("theme", Theme.AUTO);
        boolean sysNight = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean wantDay = Theme.DAY.equals(mode) || (!Theme.NIGHT.equals(mode) && !sysNight);
        boolean ok = applied != null && applied.day == wantDay;
        String d = "scelta " + mode + " · sistema " + (sysNight ? "notte" : "giorno") + " · in uso "
                + (applied == null ? "?" : applied.day ? "giorno" : "notte");
        return new Esito("tema", R.string.chk_theme, ok ? OK : FAIL, d);
    }

    /** Elenco della WebView per MG4 Browser: tutti i pezzi da 8 MB al massimo, somme e nomi coerenti. Solo l'elenco (2 KB). */
    private static Esito webview(Context c, Api api) {
        if (!Firmware.isMg4()) return new Esito("webview", R.string.chk_webview, NA, "non è un'auto MG4");
        if (!Api.online(c)) return new Esito("webview", R.string.chk_webview, NA, "auto senza rete");
        JSONObject m;
        try {
            m = api.json("extra/webview/webview.json");
        } catch (Api.Fail f) {
            return new Esito("webview", R.string.chk_webview, f.offline() ? NA : FAIL, "elenco non scaricato · " + Api.code(f));
        } catch (Throwable e) {
            return new Esito("webview", R.string.chk_webview, FAIL, "elenco non leggibile · " + e.getClass().getSimpleName());
        }
        try {
            long total = m.getLong("dimensione"), sum = 0, biggest = 0;
            JSONArray parts = m.getJSONArray("parti");
            Set<String> names = new HashSet<>();
            boolean shaOk = true;
            for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.getJSONObject(i);
                long size = p.getLong("dimensione");
                sum += size;
                biggest = Math.max(biggest, size);
                names.add(p.getString("file"));
                shaOk &= p.getString("sha256").matches("[0-9a-f]{64}");
            }
            boolean ok = parts.length() > 0 && sum == total && names.size() == parts.length() && shaOk
                    && biggest <= WEBVIEW_PIECE_MAX;
            String d = parts.length() + " pezzi · il più grande " + biggest + " byte · totale " + sum + "/" + total
                    + (biggest > WEBVIEW_PIECE_MAX ? " · elenco ancora con pezzi oltre 8 MB" : "");
            return new Esito("webview", R.string.chk_webview, ok ? OK : FAIL, d);
        } catch (Throwable e) {
            return new Esito("webview", R.string.chk_webview, FAIL, "elenco non valido · " + e.getClass().getSimpleName());
        }
    }

    /**
     * 0.4.3 verifica.avviso: la finestra ALPHA ha il riquadro di pericolo (titolo e testo) e il triangolo giallo si
     * disegna davvero (prova su una bitmap: giallo BETA, barretta e punto scuri).
     */
    private static Esito avviso() {
        try {
            boolean texts = !L.s(R.string.alpha_warn_title).isEmpty() && !L.s(R.string.alpha_warn_text).isEmpty();
            String tri = Avviso.prova();
            boolean ok = texts && tri == null;
            return new Esito("verifica.avviso", R.string.chk_alpha_warn, ok ? OK : FAIL, "testi "
                    + (texts ? "presenti" : "MANCANTI") + " · triangolo " + (tri == null ? "disegnato" : tri));
        } catch (Throwable e) {
            return new Esito("verifica.avviso", R.string.chk_alpha_warn, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    /**
     * 0.4.0 verifica.alpha: il campo "alpha" del catalogo si legge (app di prova finta), l'etichetta e' ALPHA anche
     * con beta, e la finestra di conferma ha i suoi testi. Conta le app ALPHA del catalogo di adesso.
     */
    private static Esito alpha(List<Item> catalog) {
        try {
            Item a = Item.fromJson(new JSONObject("{\"id\":\"prova\",\"versione\":\"0\",\"alpha\":true,\"beta\":true}"));
            Item n = Item.fromJson(new JSONObject("{\"id\":\"prova\",\"versione\":\"0\",\"beta\":true}"));
            boolean texts = !L.s(R.string.alpha_title).isEmpty() && !L.s(R.string.alpha_text).isEmpty()
                    && !L.s(R.string.alpha_accept).isEmpty() && !L.s(R.string.cancel).isEmpty();
            int count = 0;
            if (catalog != null) for (Item it : catalog) if (it.alpha) count++;
            boolean ok = a.alpha && !n.alpha && texts;
            return new Esito("verifica.alpha", R.string.chk_alpha, ok ? OK : FAIL, "campo alpha letto " + (a.alpha ? "sì" : "NO")
                    + " · conferma " + (texts ? "presente" : "SENZA TESTI") + " · app ALPHA nel catalogo: " + count);
        } catch (Throwable e) {
            return new Esito("verifica.alpha", R.string.chk_alpha, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    /** 0.4.0 verifica.rete: Wi-Fi o dati riconosciuti (decide se chiedere prima di scaricare). */
    private static Esito rete(Context c) {
        String type = Rete.type(c);
        String d = type + " · " + Rete.detail(c) + " · chiedi con i dati: "
                + (c.getSharedPreferences("store", Context.MODE_PRIVATE).getBoolean("data_ask", true) ? "sì" : "no");
        if (Rete.NESSUNA.equals(type)) return new Esito("verifica.rete", R.string.chk_net, NA, d);
        return new Esito("verifica.rete", R.string.chk_net, OK, d);
    }

    /** 0.4.0 verifica.log: chiave e indirizzo del ponte nell'APK, ed esito dell'ultimo invio (accettato o rifiutato). */
    private static Esito log(Context c) {
        if (!LogSend.configured()) {
            return new Esito("verifica.log", R.string.chk_log, FAIL, "chiave o indirizzo del ponte mancanti in questo APK");
        }
        String last = LogSend.lastResult(c);
        if (last.isEmpty()) return new Esito("verifica.log", R.string.chk_log, NA, "ponte configurato · nessun invio ancora");
        return new Esito("verifica.log", R.string.chk_log, last.startsWith("accettato") ? OK : FAIL, "ultimo invio: " + last);
    }
}
