// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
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

    /**
     * 0.4.5 verifica.tasti (regola comune X e ingranaggio): X, ingranaggio e aggiorna sono TASTI GRANDI 72×72 a 40 px
     * dall'alto, X a 40 dal bordo destro, ognuno 16 a sinistra del precedente, disegno giusto (X 54×40, gli altri
     * 40×40) colore sub; la X piccola e' un cerchio 64 con ic_close 30 colore text. Misure in px del disegno 1920×720.
     */
    static Esito tasti(Activity a, View x, View gear, View refresh, View small, Theme t, float s) {
        try {
            StringBuilder bad = new StringBuilder();
            View root = a.getWindow().getDecorView();
            int w = root.getWidth();
            int size = Math.round(72 * s), edge = Math.round(StoreActivity.EDGE_PX * s), gap = Math.round(16 * s);
            View[] v = {x, gear, refresh};
            String[] n = {"X", "ingranaggio", "aggiorna"};
            int[] res = {R.drawable.ic_close_x, R.drawable.ic_gear, R.drawable.ic_refresh};
            int[] iw = {54, 40, 40}, ih = {40, 40, 40};
            int expectRight = edge;
            for (int i = 0; i < v.length; i++) {
                if (v[i] == null || !v[i].isShown() || v[i].getWidth() == 0) {
                    bad.append(n[i]).append(" non visibile; ");
                    continue;
                }
                int[] pos = new int[2];
                v[i].getLocationOnScreen(pos);
                int right = w - pos[0] - v[i].getWidth();
                if (Math.abs(v[i].getWidth() - size) > 1 || Math.abs(v[i].getHeight() - size) > 1)
                    bad.append(n[i]).append(" misura ").append(v[i].getWidth()).append("×").append(v[i].getHeight()).append("; ");
                if (Math.abs(pos[1] - edge) > 1) bad.append(n[i]).append(" dall'alto ").append(pos[1]).append("; ");
                if (Math.abs(right - expectRight) > 1) bad.append(n[i]).append(" da destra ").append(right).append(" invece di ").append(expectRight).append("; ");
                expectRight += size + gap;
                Object tag = v[i].getTag(R.id.tag_button);
                if (!(tag instanceof Integer) || (Integer) tag != res[i]) bad.append(n[i]).append(" disegno sbagliato; ");
                View icon = ((android.view.ViewGroup) v[i]).getChildCount() > 0 ? ((android.view.ViewGroup) v[i]).getChildAt(0) : null;
                boolean spinning = i == 2 && icon instanceof android.widget.ProgressBar;   // aggiorna mentre ricarica
                if (icon == null) bad.append(n[i]).append(" senza disegno; ");
                else if (!spinning) {
                    if (Math.abs(icon.getWidth() - Math.round(iw[i] * s)) > 1 || Math.abs(icon.getHeight() - Math.round(ih[i] * s)) > 1)
                        bad.append(n[i]).append(" disegno ").append(icon.getWidth()).append("×").append(icon.getHeight()).append("; ");
                    Object col = icon.getTag(R.id.tag_color);
                    if (!(col instanceof Integer) || (Integer) col != t.sub) bad.append(n[i]).append(" colore non sub; ");
                }
            }
            // X piccola (schede, impostazioni, licenza): cerchio 64, ic_close 30 colore text
            if (small == null || small.getLayoutParams() == null || Math.abs(small.getLayoutParams().width - Math.round(64 * s)) > 1)
                bad.append("X piccola misura; ");
            else {
                View si = ((android.view.ViewGroup) small).getChildAt(0);
                Object st = small.getTag(R.id.tag_button), sc = si.getTag(R.id.tag_color);
                if (!(st instanceof Integer) || (Integer) st != R.drawable.ic_close) bad.append("X piccola disegno; ");
                if (Math.abs(si.getLayoutParams().width - Math.round(30 * s)) > 1) bad.append("X piccola icona; ");
                if (!(sc instanceof Integer) || (Integer) sc != t.text) bad.append("X piccola colore non text; ");
            }
            String d = "X, ingranaggio, aggiorna 72×72 a " + StoreActivity.EDGE_PX + " px, 16 tra uno e l'altro · X piccola 64";
            return bad.length() == 0 ? new Esito("verifica.tasti", R.string.chk_buttons, OK, d)
                    : new Esito("verifica.tasti", R.string.chk_buttons, FAIL, bad.toString().trim());
        } catch (Throwable e) {
            return new Esito("verifica.tasti", R.string.chk_buttons, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    /**
     * 0.4.5 verifica.terzi: sezioni per autore (solo conteggi), firma ricordata delle app di altri autori installate e
     * avvertenza di disinstallazione presente per MG4 360 Camera App. ✗ se un'app di altri autori non ha il
     * certificato nel catalogo o l'avvertenza manca.
     */
    static Esito terzi(SharedPreferences p, android.content.pm.PackageManager pm, List<Item> catalog) {
        try {
            List<Item> list = catalog == null ? new ArrayList<Item>() : catalog;
            String sections = Terzi.counts(list);
            StringBuilder d = new StringBuilder("sezioni: ").append(sections);
            boolean fail = false;
            int others = 0;
            for (Item it : list) {
                if (!it.isThirdParty()) continue;
                others++;
                d.append(" · ").append(it.id).append(" (").append(it.author).append(")");
                if (it.cert.length() != 64) {
                    d.append(" certificato MANCANTE nel catalogo");
                    fail = true;
                }
                String rem = it.pkg.isEmpty() ? null : p.getString(Terzi.sigKey(it.pkg), null);
                boolean installed = !it.pkg.isEmpty() && Item.info(pm, it.pkg) != null;
                d.append(installed ? (rem == null ? " installata, firma non ancora ricordata"
                        : rem.equals(it.cert) ? " firma ricordata uguale" : " firma ricordata DIVERSA") : " non installata");
                if (Terzi.warnBeforeUninstall(it)) {
                    boolean warn = !L.s(R.string.cam360_restore).isEmpty() && !L.s(R.string.uninstall_anyway).isEmpty()
                            && !L.s(R.string.open_app).isEmpty();
                    d.append(warn ? " · avvertenza di disinstallazione presente" : " · avvertenza di disinstallazione MANCANTE");
                    if (!warn) fail = true;
                }
            }
            if (others == 0) return new Esito("verifica.terzi", R.string.chk_third, NA, d + " · nessuna app di altri autori per questa auto");
            return new Esito("verifica.terzi", R.string.chk_third, fail ? FAIL : OK, d.toString());
        } catch (Throwable e) {
            return new Esito("verifica.terzi", R.string.chk_third, FAIL, "errore " + e.getClass().getSimpleName());
        }
    }

    /** 0.4.5 verifica.licenza: il testo della licenza nell'APK si apre (GNU GPL v3) e la voce Licenza c'e'. */
    static Esito licenza(Context c) {
        String txt = Licenza.read(c);
        boolean text = txt.contains("GNU GENERAL PUBLIC LICENSE") || txt.contains("GNU General Public License");
        boolean entry = !L.s(R.string.license_label).isEmpty() && !L.s(R.string.license_sub).isEmpty()
                && !L.s(R.string.license_read).isEmpty();
        String d = "testo nell'APK " + (text ? "ok (" + txt.length() + " caratteri)" : "NON leggibile") + " · voce Licenza "
                + (entry ? "presente" : "MANCANTE") + " · " + Licenza.SPDX;
        return new Esito("verifica.licenza", R.string.license_label, text && entry ? OK : FAIL, d);
    }

    /**
     * 0.4.7 verifica.salta: app con una versione saltata (pacchetto e versione) e chiave comune mg4_salta_<pacchetto>.
     * ✗ se una chiave comune non corrisponde alla versione saltata (scrittura non riuscita) o se un'app obbligatoria
     * risulta saltata.
     */
    static Esito salta(Context c, List<Item> catalog) {
        java.util.Map<String, String> all = Salta.tutte();
        StringBuilder sb = new StringBuilder();
        int diverse = 0, obblig = 0;
        for (java.util.Map.Entry<String, String> e : all.entrySet()) {
            String g = Salta.globale(c, e.getKey());
            if (!g.equals(e.getValue())) diverse++;
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(' ').append(e.getValue()).append(g.equals(e.getValue()) ? "" : " (chiave comune: "
                    + (g.isEmpty() ? "vuota" : g) + ")");
        }
        if (catalog != null) for (Item it : catalog) if (!it.skipped.isEmpty() && it.mandatory()) obblig++;
        boolean perm = Officina.puoScrivere(c);
        String d = (all.isEmpty() ? "nessuna app saltata" : all.size() + " saltate: " + sb) + " · permesso chiave comune "
                + (perm ? "sì" : "NO") + (obblig > 0 ? " · " + obblig + " obbligatorie saltate" : "");
        return new Esito("verifica.salta", R.string.chk_skip, (!perm && !all.isEmpty()) || diverse > 0 || obblig > 0
                ? FAIL : OK, d);
    }

    /**
     * 0.4.7 verifica.versioni: app con l'elenco «Altre versioni» caricato (quante versioni) e versioni sconsigliate
     * escluse. ✗ se nell'elenco mostrato c'è una versione sconsigliata o senza sha256/dimensione.
     */
    static Esito versioni(List<Item> catalog) {
        int app = 0, tot = 0, male = 0, sconsigliateRegole = 0;
        StringBuilder sb = new StringBuilder();
        if (catalog != null) for (Item it : catalog) {
            sconsigliateRegole += it.sconsigliate.size();
            if (it.versioni.isEmpty()) continue;
            app++;
            tot += it.versioni.size();
            for (VersioniRegole.Versione v : it.versioni) {
                if (VersioniRegole.sconsigliata(v.versione, it.sconsigliate) || v.sha256.length() != 64 || v.dimensione <= 0) male++;
            }
            if (sb.length() > 0) sb.append(", ");
            sb.append(it.id).append(' ').append(it.versioni.size()).append(it.swapped ? " (versione del catalogo sconsigliata: "
                    + it.version + ")" : "");
        }
        String d = app == 0 ? "nessun elenco nel catalogo (serve «Aggiorna store» con la 0.4.7)" : app + " app, " + tot
                + " versioni: " + sb;
        d += " · regole «sconsigliate»: " + sconsigliateRegole + " · versioni sconsigliate o senza sha256 mostrate: " + male;
        return new Esito("verifica.versioni", R.string.chk_versions, male == 0 ? OK : FAIL, d);
    }

    /**
     * 0.4.6 verifica.officina (0.4.8: regola officina comune): chiave letta, chi l'ha accesa, permesso di scrivere sì/no,
     * osservatore registrato, stato attuale, cosa fa lo Store, app MG4 che la seguono e quelle che non la seguono ancora
     * (solo nomi dei pacchetti). ✗ se la chiave contiene un'ora passata non pulita o se lo Store è aperto senza
     * osservatore. Senza permesso non è un errore: lo Store mostra solo lo stato.
     */
    static Esito officina(Context c, List<Item> catalog) {
        String raw = Officina.grezzo(c);
        long now = System.currentTimeMillis();
        boolean perm = Officina.puoScrivere(c);
        boolean dirty = OfficinaRegole.daPulire(raw, now);
        boolean on = OfficinaRegole.attiva(raw, now);
        StringBuilder segue = new StringBuilder(), no = new StringBuilder();
        for (Officina.App a : Officina.app(c, Officina.pacchettiDiErnesto(catalog))) {
            StringBuilder b = a.segue ? segue : no;
            if (b.length() > 0) b.append(", ");
            b.append(a.pkg);
        }
        String chi = Officina.da(c);
        String stato = on ? "attiva fino al " + Officina.dataLog(OfficinaRegole.leggi(raw)) + (chi.isEmpty() ? "" : " · accesa da " + chi)
                : dirty ? "ora passata NON pulita" : "spenta";
        String fa = on ? "aggiornamenti automatici e notifiche sospesi, novità rimandate, installazioni dallo Store ferme, "
                + "allarme alla scadenza" : "niente (regole normali)";
        String d = "chiave «" + raw + "» · " + stato + " · permesso di scrivere " + (perm ? "sì" : "no (solo stato)")
                + " · osservatore " + (Officina.osservatore ? "registrato" : "NON registrato") + " · lo Store: " + fa
                + " · la seguono: " + (segue.length() == 0 ? "nessuna" : segue) + " · non la seguono ancora: "
                + (no.length() == 0 ? "nessuna" : no);
        return new Esito("verifica.officina", R.string.chk_officina, !dirty && Officina.osservatore ? OK : FAIL, d);
    }

    /**
     * 0.4.6 verifica.icone: tema in uso, app MG4 installate con la variante giusta, quante senza meta-data, icone chiare
     * del catalogo e misure. ✗ se un'app con il meta-data mg4.icona_giorno resta nella variante sbagliata o se la sua
     * icona non si legge.
     */
    static Esito icone(Context c, List<Item> catalog, boolean day) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        int mg4Inst = 0, conMeta = 0, senzaMeta = 0, sbagliate = 0, catChiare = 0, catScaricate = 0;
        StringBuilder bad = new StringBuilder();
        for (Item it : catalog) {
            boolean mg4 = OfficinaRegole.appMg4(it.pkg, !it.isThirdParty());
            boolean inst = it.state != Item.INSTALL && !it.pkg.isEmpty();
            if (mg4 && !it.iconDay.isEmpty()) {
                catChiare++;
                if (it.bmpDay != null) catScaricate++;
            }
            if (!(inst && mg4)) continue;
            mg4Inst++;
            boolean meta = Icons.hasDay(pm, it.pkg);
            if (meta) conMeta++;
            else senzaMeta++;
            int scelta = IconaScelta.scegli(day, true, true, meta, it.bmpDay != null, it.bmp != null);
            boolean letta = Icons.installed(pm, it.pkg, scelta == IconaScelta.APP_GIORNO) != null;
            if (!IconaScelta.varianteGiusta(scelta, day, true, true, meta) || (meta && !letta)) {
                sbagliate++;
                if (bad.length() > 0) bad.append(", ");
                bad.append(it.pkg);
            }
        }
        String d = "tema " + (day ? "chiaro" : "scuro") + " · app MG4 installate: " + mg4Inst + " (con meta-data " + conMeta
                + ", senza " + senzaMeta + ") · variante sbagliata: " + sbagliate + (bad.length() > 0 ? " (" + bad + ")" : "")
                + " · catalogo con icona chiara: " + catChiare + " (scaricate " + catScaricate + ") · misure: griglia 80, scheda 64";
        return new Esito("verifica.icone", R.string.chk_icons, sbagliate == 0 ? OK : FAIL, d);
    }

    /**
     * 0.4.6 verifica.novita: mostrata / già vista / rimandata e motivo, lingua, numero di voci (dallo stato salvato
     * dall'ultima volta). ✗ se le novità di questa versione non hanno da 2 a 5 voci.
     */
    static Esito novita(SharedPreferences p) {
        int n = StoreActivity.newsFor(BuildInfo.VERSION).length;
        String stato = p.getString("novita_stato", "non ancora decisa");
        boolean vista = p.getInt("novita_vista", 0) >= BuildInfo.CODE;
        String d = (vista && stato.startsWith("mostrata") ? "già vista · " : "") + stato + " · voci per la "
                + BuildInfo.VERSION + ": " + n;
        return new Esito("verifica.novita", R.string.chk_news, n == 0 || (n >= 2 && n <= 5) ? OK : FAIL, d);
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

    /**
     * 0.4.8 verifica.tema (regola «tema dal launcher»): valore di «mg4_tema», uiMode del sistema, tema in uso, fonte,
     * osservatore registrato. ✗ se il tema in uso non è quello che dicono chiave, scelta e sistema, o se lo Store è aperto
     * senza osservatore sulla chiave.
     */
    private static Esito theme(Context c, Theme applied, SharedPreferences p) {
        String mode = p.getString("theme", Theme.AUTO);
        String key = Theme.chiave(c);
        boolean sysNight = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        TemaRegole.Scelta want = TemaRegole.scegli(key, mode, !sysNight);
        boolean ok = applied != null && applied.day == want.giorno && applied.fonte == want.fonte && Theme.osservatore;
        String d = "mg4_tema «" + key + "» · uiMode " + (sysNight ? "notte" : "giorno") + " · scelta dello Store " + mode
                + (want.fonte == TemaRegole.LAUNCHER ? " (nascosta, resta salvata)" : "") + " · in uso "
                + (applied == null ? "?" : (applied.day ? "giorno" : "notte") + " · fonte " + TemaRegole.nome(applied.fonte))
                + " · osservatore " + (Theme.osservatore ? "registrato" : "NON registrato")
                + (Theme.ultimoCambio.isEmpty() ? "" : " · ultimo cambio: " + Theme.ultimoCambio);
        return new Esito("verifica.tema", R.string.chk_theme, ok ? OK : FAIL, d);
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
