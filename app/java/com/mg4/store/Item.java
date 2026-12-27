// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Un'app del catalogo e il suo stato sull'auto. */
public final class Item {
    public static final int INSTALL = 0, UPDATE = 1, INSTALLED = 2;

    public final String id, name, pkg;
    /**
     * Versione del catalogo da installare, file, note, dimensione e sha256. 0.4.7: se la versione del catalogo è tra le
     * sconsigliate, qui c'è la più nuova non sconsigliata dell'elenco «versioni» (vedi {@link #swapped}).
     */
    public final String version, file, notes;
    /** Icona nel catalogo (icone/<id>.png) e sua impronta, per la cache; vuote se non c'e'. */
    public final String icon, iconSha;
    /** Icona scaricata, oppure null (si usa il simbolo predefinito). */
    public android.graphics.Bitmap bmp;
    /**
     * 0.4.6 icone tema: versione chiara nel catalogo (icone/<id>-giorno.png, dal meta-data mg4.icona_giorno dell'APK) e
     * sua impronta; vuote se l'app non la dichiara. bmpDay = scaricata, oppure null (col tema chiaro si usa bmp).
     */
    public final String iconDay, iconDaySha;
    public android.graphics.Bitmap bmpDay;
    public final long size, code;
    /** 0.4.7: versioni sconsigliate (regole "1.4.6" / "<2.0.0"), mai mostrate. */
    public final List<String> sconsigliate = new ArrayList<>();
    /** 0.4.7: ultime versioni pubblicate (sconsigliate escluse, dalla più nuova), per «Altre versioni». */
    public final List<VersioniRegole.Versione> versioni = new ArrayList<>();
    /** 0.4.7: aggiornamento obbligatorio («obbligatoria» nel catalogo) e versione minima: niente «Salta». */
    public final boolean obbligatoria;
    public final String minima;
    /** 0.4.7: la versione del catalogo era sconsigliata e si usa la più nuova non sconsigliata dell'elenco. */
    public final boolean swapped;
    /** 0.4.7: versione del catalogo sconsigliata senza alternative: non si installa (se non installata non compare). */
    public final boolean blocked;
    /** 0.4.7: versione saltata con «Salta questa versione» che vale adesso ("" se nessuna). */
    public String skipped = "";
    /** App in prova: nella griglia e nel dettaglio compare l'etichetta BETA accanto al nome. */
    public final boolean beta;
    /**
     * 0.4.0: app ancora molto acerba: etichetta ALPHA (vale piu' di BETA) e conferma prima di installarla.
     * "Aggiorna tutto" non la installa mai la prima volta e non scavalca la conferma.
     */
    public final boolean alpha;
    public final int iconRes;
    /**
     * 0.4.5: profilo GitHub dell'autore (sezione nella griglia). Dal catalogo ("autore"); per i cataloghi vecchi il
     * proprietario del repository; le voci senza repository sono di Ernesto.
     */
    public final String author;
    /** 0.4.5: repository GitHub ("proprietario/nome", vuoto se non c'e'), licenza e certificato di firma dal catalogo. */
    public final String repo, license, cert;
    /** 0.4.5: avviso fisso del catalogo (gia' anche dentro le note, per gli Store vecchi). */
    public final String notice;

    /**
     * 0.4.2: edizioni della stessa versione con firme diverse (es. Task Manager "sistema" e "normale"). Vuoto per le
     * app con un solo APK. La prima e' quella principale (campi file/dimensione di sempre).
     */
    public final List<Edizione> edizioni = new ArrayList<>();
    /** File e peso da scaricare per questa auto: l'edizione con la stessa firma di quella installata, o la principale. */
    public String useFile;
    public long useSize;
    /** 0.4.4: sha256 del catalogo per il file da scaricare (principale o edizione scelta): si controlla prima di installare. */
    public String useSha = "";
    /** 0.4.4: sha256 dell'APK principale, dal catalogo. */
    public final String sha256;
    /** Edizione installata riconosciuta: "" (app non installata o senza edizioni), nome dell'edizione, "sconosciuta". */
    public String installedEdition = "";
    /** Edizione che si installerebbe ora ("" se nessuna: firma installata diversa da tutte le edizioni). */
    public String chosenEdition = "";

    public static final class Edizione {
        public final String name, file, sha256, cert;
        public final long size;

        Edizione(JSONObject o) {
            name = o.optString("nome");
            file = o.optString("file");
            sha256 = o.optString("sha256");
            cert = o.optString("certificato").toLowerCase(java.util.Locale.ROOT);
            size = o.optLong("dimensione");
        }
    }

    public String installedVersion;
    public int state;
    /** Durante l'installazione: testo del pulsante (percentuale, "Installazione..."), altrimenti null. */
    public String busy;

    private Item(JSONObject o) {
        id = o.optString("id");
        name = o.optString("nome", id);
        pkg = o.optString("pacchetto");
        // 0.4.7: sconsigliate, obbligatorio, ultime versioni
        JSONArray sc = o.optJSONArray("sconsigliate");
        for (int i = 0; sc != null && i < sc.length(); i++) sconsigliate.add(sc.optString(i));
        obbligatoria = o.optBoolean("obbligatoria", false);
        minima = o.optString("minima");
        List<VersioniRegole.Versione> tutte = new ArrayList<>();
        JSONArray vs = o.optJSONArray("versioni");
        for (int i = 0; vs != null && i < vs.length(); i++) {
            JSONObject v = vs.optJSONObject(i);
            if (v != null) tutte.add(new VersioniRegole.Versione(v.optString("versione"), v.optString("file"),
                    v.optLong("dimensione"), v.optString("sha256"), v.optString("note")));
        }
        versioni.addAll(VersioniRegole.mostrabili(tutte, sconsigliate));
        String ver = o.optString("versione");
        if (VersioniRegole.sconsigliata(ver, sconsigliate)) {   // la versione del catalogo e' sconsigliata
            VersioniRegole.Versione alt = VersioniRegole.piuNuova(versioni);
            swapped = alt != null;
            blocked = alt == null;
            version = alt != null ? alt.versione : ver;
            file = alt != null ? alt.file : o.optString("file");
            notes = alt != null ? alt.note : o.optString("note");
            size = alt != null ? alt.dimensione : o.optLong("dimensione");
            sha256 = alt != null ? alt.sha256 : o.optString("sha256").toLowerCase(java.util.Locale.ROOT);
            code = -1;   // il codice di versione del catalogo e' quello della sconsigliata: si confrontano i numeri
        } else {
            swapped = false;
            blocked = false;
            version = ver;
            file = o.optString("file");
            notes = o.optString("note");
            size = o.optLong("dimensione");
            sha256 = o.optString("sha256").toLowerCase(java.util.Locale.ROOT);
            code = o.optLong("codice_versione", -1);
        }
        iconRes = icon(id);
        icon = o.optString("icona");
        iconSha = o.optString("icona_sha");
        iconDay = o.optString("icona_giorno");
        iconDaySha = o.optString("icona_giorno_sha");
        beta = o.optBoolean("beta", false);
        alpha = o.optBoolean("alpha", false);
        repo = o.optString("repo");
        String a = o.optString("autore");
        if (a.isEmpty()) a = repo.contains("/") ? repo.substring(0, repo.indexOf('/')) : Terzi.ERNESTO;
        author = a;
        license = o.optString("licenza");
        notice = o.optString("avviso");
        cert = o.optString("certificato").toLowerCase(java.util.Locale.ROOT);
        JSONArray ed = o.optJSONArray("edizioni");
        for (int i = 0; ed != null && i < ed.length(); i++) {
            JSONObject e = ed.optJSONObject(i);
            if (e != null && !e.optString("file").isEmpty()) edizioni.add(new Edizione(e));
        }
        useFile = file;
        useSize = size;
        useSha = sha256;
    }

    /** true se l'app ha piu' edizioni e i loro certificati sono nel catalogo (altrimenti si fa come prima). */
    public boolean hasEditions() {
        if (edizioni.size() < 2) return false;
        for (Edizione e : edizioni) if (e.cert.length() != 64) return false;
        return true;
    }

    /**
     * L'app installata ha una firma diversa da tutte le edizioni dello Store: aggiornarla fallirebbe
     * (UPDATE_INCOMPATIBLE). Si chiede di disinstallarla e reinstallarla dallo Store.
     */
    public boolean editionMismatch() {
        return state == UPDATE && hasEditions() && chosenEdition.isEmpty();
    }

    /** 0.4.0: per il Controllo funzioni (un'app finta letta come se arrivasse dal catalogo). */
    static Item fromJson(JSONObject o) {
        return new Item(o);
    }

    /** Elenco delle app adatte a questa auto (software e requisiti), con lo stato di installazione. */
    public static List<Item> parse(JSONObject cat, String fw, PackageManager pm) {
        List<Item> out = new ArrayList<>();
        JSONArray a = cat.optJSONArray("apps");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !fits(o, fw, pm)) continue;
            Item it = new Item(o);
            it.refresh(pm);
            if (it.blocked && it.state == INSTALL) continue;   // 0.4.7: solo versioni sconsigliate e non installata
            out.add(it);
        }
        return out;
    }

    private static boolean fits(JSONObject o, String fw, PackageManager pm) {
        JSONArray per = o.optJSONArray("per");
        if (per != null && per.length() > 0 && !fw.isEmpty()) {
            boolean ok = false;
            for (int i = 0; i < per.length(); i++) if (fw.equalsIgnoreCase(per.optString(i))) ok = true;
            if (!ok) return false;
        }
        JSONObject req = o.optJSONObject("richiede");
        if (req != null) {
            PackageInfo pi = info(pm, req.optString("pacchetto"));
            if (pi == null) return false;
            String v = pi.versionName == null ? "" : pi.versionName;
            String starts = req.optString("versione_inizia");
            String has = req.optString("versione_contiene");
            if (!starts.isEmpty() && !v.startsWith(starts)) return false;
            if (!has.isEmpty() && !v.contains(has)) return false;
        }
        return true;
    }

    /** Ricalcola lo stato confrontando con l'app installata. */
    public void refresh(PackageManager pm) {
        PackageInfo pi = pkg.isEmpty() ? null : info(pm, pkg);
        installedVersion = pi == null ? null : pi.versionName;
        chooseEdition(pm, pi);
        if (pi == null) state = INSTALL;
        else if (version.equals(pi.versionName) || (code >= 0 && (long) pi.versionCode > code)) state = INSTALLED;
        else if (code >= 0 && (long) pi.versionCode < code) state = UPDATE;
        else if (swapped && pi.versionName != null)   // 0.4.7: versione sostitutiva (senza codice): si confrontano i numeri
            state = VersioniRegole.confronta(pi.versionName, version) < 0 ? UPDATE : INSTALLED;
        else state = INSTALL;   // stesso numero ma versione diversa (es. Radio Fix sul servizio originale)
        if (blocked && pi != null) state = INSTALLED;   // 0.4.7: niente da installare (solo versioni sconsigliate)
        // 0.4.7 «Salta questa versione»: la versione saltata (o una piu' vecchia) non si propone ne' si installa
        skipped = "";
        if (pi != null) Salta.pulisciSeAggiornata(pkg, installedVersion, id);
        if (state == UPDATE) {
            String s = Salta.versione(pkg);
            if (VersioniRegole.saltata(version, s, mandatory())) {
                skipped = s;
                state = INSTALLED;
            }
        }
    }

    /** 0.4.7: aggiornamento obbligatorio (campo «obbligatoria» o installata sotto la «minima»): non si salta. */
    public boolean mandatory() {
        return VersioniRegole.obbligatorio(obbligatoria, minima, installedVersion);
    }

    /** 0.4.7: «Salta questa versione» si può offrire (aggiornamento disponibile, non obbligatorio). */
    public boolean canSkip() {
        return state == UPDATE && !mandatory() && !pkg.isEmpty() && busy == null;
    }

    /**
     * 0.4.2: sceglie l'edizione. Non installata: la principale (di sistema per il Task Manager). Installata: quella
     * con lo stesso certificato. Nessuna uguale: nessuna (installedEdition "sconosciuta"). Se il certificato non si
     * legge, si fa come prima (principale).
     */
    private void chooseEdition(PackageManager pm, PackageInfo pi) {
        useFile = file;
        useSize = size;
        useSha = sha256;
        installedEdition = "";
        chosenEdition = edizioni.isEmpty() ? "" : edizioni.get(0).name;
        if (!hasEditions() || pi == null) return;
        String cert = certSha256(pm, pkg);
        if (cert == null) return;   // firma non leggibile: come nella versione pubblicata
        for (Edizione e : edizioni) {
            if (e.cert.equals(cert)) {
                installedEdition = e.name;
                chosenEdition = e.name;
                useFile = e.file;
                useSize = e.size;
                useSha = e.sha256.toLowerCase(java.util.Locale.ROOT);
                return;
            }
        }
        installedEdition = "sconosciuta";
        chosenEdition = "";
    }

    /** Impronta SHA-256 del certificato di firma dell'app installata (esadecimale minuscolo), o null. */
    @SuppressWarnings("deprecation")
    static String certSha256(PackageManager pm, String pkg) {
        try {
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
            if (pi.signatures == null || pi.signatures.length == 0) return null;
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(pi.signatures[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(java.util.Locale.ROOT, "%02x", b));
            return sb.toString();
        } catch (Throwable e) {
            return null;
        }
    }

    /** 0.4.5: app di un altro autore (non delle app di ernestomicco2026-cell): bordo sottile, firma ricordata, scheda con licenza. */
    public boolean isThirdParty() {
        return !Terzi.ERNESTO.equalsIgnoreCase(author);
    }

    /** E' lo Store stesso? Si aggiorna per ultimo e compare solo quando c'e' una versione nuova. */
    public boolean isSelf() {
        return "store".equals(id);
    }

    static PackageInfo info(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, 0);
        } catch (Throwable e) {
            return null;
        }
    }

    private static int icon(String id) {
        if (id.startsWith("launcher")) return R.drawable.ic_grid;
        if (id.startsWith("clima")) return R.drawable.ic_fan;
        if (id.startsWith("voice")) return R.drawable.ic_mic;
        if (id.endsWith("remover")) return R.drawable.ic_undo;
        if (id.startsWith("radio")) return R.drawable.ic_radio;
        if (id.startsWith("taskmanager")) return R.drawable.ic_list;
        if (id.equals("store")) return R.drawable.ic_launcher;
        return R.drawable.ic_app;
    }
}
