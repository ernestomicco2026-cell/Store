// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Store MG4: griglia delle app adatte all'auto, con Installa / Aggiorna / Installata.
 * L'auto si registra da sola al Worker (nessun codice da digitare).
 */
public final class StoreActivity extends Activity {
    private static final int S_LOADING = 0, S_READY = 1, S_NOT_MG4 = 2, S_BLOCKED = 3, S_OFFLINE = 4, S_ERROR = 5;

    /** Schermo intero come nel launcher: niente barre di sistema (riappaiono con uno scorrimento e si richiudono). */
    private static final int IMMERSIVE = View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private SharedPreferences prefs;
    private Theme t;
    private Api api;
    private String fw = "";
    private int state = S_LOADING;
    private List<Item> items = new ArrayList<>();
    private boolean installing;
    /** Codice breve dell'ultimo errore (es. RETE-1, HTTP 502), mostrato in piccolo sotto il messaggio. */
    private String lastError = "";
    /** Se > 0 la griglia mostra l'ultimo catalogo salvato (rete o server assenti): ora del salvataggio. */
    private long cachedAt;
    /** Il catalogo salvato e' mostrato perche' l'auto non ha rete (true) o perche' il server non risponde (false). */
    private boolean cachedOffline;
    /** Aggiornamento del catalogo in corso con la griglia gia' visibile (indicatore piccolo in alto). */
    private boolean refreshing;
    /** Una richiesta del catalogo e' gia' in corso (si evitano doppioni, es. Riprova premuto due volte). */
    private boolean loading;
    private FrameLayout refreshBtn;
    /** 0.3.3: X per chiudere, in alto a destra come in MG4 Clima. */
    private FrameLayout closeBtn;
    /** 0.4.5: ingranaggio (TASTO GRANDE accanto alla X). */
    private FrameLayout gearBtn;
    /** 0.4.5 regola comune: tasti grandi a 40 px dal bordo in alto e da quello a destra (disegno 1920×720). */
    static final int EDGE_PX = 40;
    private ScrollView gridScroll;
    private int gridScrollY;
    /** Pulsanti visibili di ogni app: la percentuale si aggiorna li', senza ridisegnare tutta la schermata. */
    private final Map<Item, List<TextView>> buttons = new HashMap<>();
    private android.net.ConnectivityManager.NetworkCallback netCallback;

    private FrameLayout root;
    private FrameLayout body;
    private FrameLayout overlay;
    private TextView subtitle;
    private Item detail;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("store", MODE_PRIVATE);
        Diag.init(this);
        Diag.installCrashHandler(this);
        api = new Api(this);
        Salta.load(this);   // 0.4.7: versioni saltate, prima di leggere il catalogo
        L.init(this, prefs.getString("lang", L.AUTO));
        Ritorno.onOpen(this, "apertura");
        Diag.line("store.avvio", "versione " + BuildInfo.VERSION + " (" + BuildInfo.CODE + ") · aperto da " + Ritorno.from()
                + " (" + Ritorno.via() + ")");
        UpdateJob.schedule(this);
        UpdateJob.clear(this);
        Officina.pulisciScaduta(this, "apertura dello Store");   // 0.4.6
        Officina.notaCambio(this, "apertura dello Store");   // 0.4.8
        Officina.rigaDelGiorno(this, "apertura dello Store");
        Officina.programmaFine(this);
        build();
        temaInUso = t.day;
        fonteInUso = t.fonte;
        watchKeys();   // 0.4.8: officina e tema seguiti dal vivo
        scheduleOfficinaRefresh();
        load();
        watchNetwork();
        if (prefs.getBoolean("crash_pending", false)) {   // l'ultima volta lo Store si e' chiuso per un errore
            prefs.edit().remove("crash_pending").apply();
            LogSend.auto(this, LogSend.CRASH);
        } else {
            LogSend.flushLater(this);
        }
        // controllo automatico delle funzioni: una volta per versione, quando la schermata e' gia' disegnata
        if (Controlli.due(prefs)) main.postDelayed(() -> runChecks(true), 4000);
    }

    /** Il controllo automatico non e' partito perche' lo Store non era davanti: si riprova al prossimo onResume. */
    private boolean autoCheckWaiting;

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        Ritorno.onOpen(this, "riapertura");
        Diag.line("store.avvio", "di nuovo davanti · aperto da " + Ritorno.from() + " (" + Ritorno.via() + ")");
    }

    /** true quando la chiusura l'ha fatta lo Store (X o indietro): per non scriverla due volte nel log. */
    private boolean closing;

    /**
     * 0.3.3 (issue SWI132 #5): chiusura dalla X o dal tasto indietro. Torna all'app da cui era stato aperto lo Store
     * (di solito il launcher), mai con l'intent HOME. Riga di log "store.chiusura" con da dove si torna.
     */
    private void close(String how) {
        if (closing) return;
        closing = true;
        String opened = Ritorno.from(), via = Ritorno.via();
        String back = Ritorno.back(this);
        if (installing) {   // download o installazione in corso: chiudere li interromperebbe, lo Store resta dietro
            Diag.line("store.chiusura", how + " · aperto da " + opened + " (" + via + ") · tornato a " + back
                    + " · installazione in corso: lo Store resta aperto dietro");
            if (back.startsWith("app di prima")) moveTaskToBack(true);
            return;
        }
        Diag.line("store.chiusura", how + " · aperto da " + opened + " (" + via + ") · tornato a " + back);
        finish();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // lo Store va dietro senza la X: swipe del launcher dal bordo basso, tasto Home o un'altra app davanti
        if (!closing && !isChangingConfigurations()) {
            Diag.line("store.chiusura", "in secondo piano senza la X (swipe del launcher, Home o un'altra app)");
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        closing = false;
    }

    /** Quando torna la rete, se si stava mostrando un errore o il catalogo salvato, riprova da solo. */
    private void watchNetwork() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            netCallback = new android.net.ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(android.net.Network n) {
                    // Runnable esplicito: il D8 di build-tools 34 va in errore con una lambda dentro questa classe anonima
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            boolean stale = state == S_OFFLINE || state == S_ERROR || cachedAt > 0;
                            if (stale && !installing) load();
                            // 0.4.2: riprende "Aggiorna tutto" (dopo l'eventuale ricarica del catalogo)
                            if (paused != null && !stale) resumeQueue();   // se si ricarica, riparte a fine caricamento
                        }
                    }, 2000);
                }
            };
            cm.registerDefaultNetworkCallback(netCallback);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // se il launcher ha cambiato giorno/notte mentre lo Store era in secondo piano, si ridisegna subito
        themeCheck("ritorno davanti", 0);
        Officina.pulisciScaduta(this, "ritorno davanti");   // 0.4.8: prima la pulizia, poi la riga del cambio
        Officina.notaCambio(this, "ritorno davanti");
        scheduleOfficinaRefresh();
        goFullscreen();
        if (state == S_READY && !installing) {
            for (Item it : items) it.refresh(getPackageManager());
            showBody();
        }
        if (autoCheckWaiting) main.postDelayed(() -> runChecks(true), 3000);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            goFullscreen();
            main.postDelayed(() -> maybeShowNews("finestra davanti"), 1200);   // 0.4.6
        }
    }

    private void goFullscreen() {
        View d = getWindow().getDecorView();
        if (d.getSystemUiVisibility() != IMMERSIVE) d.setSystemUiVisibility(IMMERSIVE);
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        L.init(this, prefs.getString("lang", L.AUTO));
        build();
        themeLog("cambio del sistema", 0);
    }

    // ---------------------------------------------------------------- 0.4.8: officina e tema seguiti dal vivo

    private android.database.ContentObserver keysObserver;
    /** Tema e fonte dell'ultima riga tema.cambio (per scriverla solo quando cambia). */
    private boolean temaInUso;
    private int fonteInUso;

    /**
     * Osservatore su «mg4_tema» (tema dal launcher: si cambia entro un secondo, senza riaprire lo Store e senza lampi:
     * si ridisegnano le viste, la finestra resta) e su «mg4_officina_fino» / «mg4_officina_da» (riquadro, griglia e log
     * aggiornati subito, anche quando a cambiarla è un'altra app). Si toglie in onDestroy.
     */
    private void watchKeys() {
        try {
            final android.net.Uri tema = Settings.Global.getUriFor(TemaRegole.CHIAVE);
            final android.net.Uri fine = Settings.Global.getUriFor(OfficinaRegole.CHIAVE);
            final android.net.Uri da = Settings.Global.getUriFor(OfficinaRegole.CHIAVE_DA);
            keysObserver = new android.database.ContentObserver(main) {
                @Override
                public void onChange(boolean self, android.net.Uri uri) {
                    if (isFinishing()) return;
                    // uri null (alcune versioni di Android): si ricontrollano tutte e due
                    if (uri == null || tema.equals(uri)) {
                        themeCheck("chiave mg4_tema", android.os.SystemClock.uptimeMillis());
                    }
                    if (uri == null || fine.equals(uri) || da.equals(uri)) {
                        officinaChanged();
                    }
                }
            };
            android.content.ContentResolver cr = getContentResolver();
            cr.registerContentObserver(tema, false, keysObserver);
            cr.registerContentObserver(fine, false, keysObserver);
            cr.registerContentObserver(da, false, keysObserver);
            Theme.osservatore = true;
            Officina.osservatore = true;
        } catch (Throwable e) {
            Diag.line("store.osservatore", "non registrato · " + e.getClass().getSimpleName());
        }
    }

    private void unwatchKeys() {
        try {
            if (keysObserver != null) getContentResolver().unregisterContentObserver(keysObserver);
        } catch (Throwable ignored) {
        }
        keysObserver = null;
        Theme.osservatore = false;
        Officina.osservatore = false;
    }

    /** Se il tema da usare non è quello disegnato, ridisegna (since = momento del cambio della chiave, 0 = non noto). */
    private void themeCheck(String why, long since) {
        if (t == null) return;
        Theme nt = Theme.resolve(this, prefs);
        if (nt.day != t.day) build();
        else if (nt.fonte != t.fonte) {   // stesso colore ma fonte diversa (launcher arrivato o andato via)
            t = nt;
            if (settingsOpen && settingsSection == SEC_LOOK) showSettings();
        }
        themeLog(why, since);
    }

    /** Riga «tema.cambio = giorno|notte · fonte ... · ms dopo il cambio della chiave», solo quando cambia qualcosa. */
    private void themeLog(String why, long since) {
        if (t == null || (t.day == temaInUso && t.fonte == fonteInUso)) return;
        temaInUso = t.day;
        fonteInUso = t.fonte;
        String riga = (t.day ? "giorno" : "notte") + " · fonte " + TemaRegole.nome(t.fonte)
                + (since > 0 ? " · " + (android.os.SystemClock.uptimeMillis() - since) + " ms dopo il cambio della chiave"
                : " · " + why);
        Theme.ultimoCambio = riga;
        Diag.line("tema.cambio", riga);
    }

    private final Runnable officinaEnd = () -> {
        Officina.pulisciScaduta(this, "fine con lo Store aperto");
        officinaChanged();
    };

    /**
     * Con lo Store aperto, alla fine dell'officina le schermate si aggiornano da sole anche se la chiave non si puo'
     * riscrivere (senza permesso l'allarme non la rimette a «0» e l'osservatore non scatta).
     */
    private void scheduleOfficinaRefresh() {
        main.removeCallbacks(officinaEnd);
        if (Officina.attiva(this)) main.postDelayed(officinaEnd, Math.max(1000, Officina.fine(this) - System.currentTimeMillis() + 1500));
    }

    /** L'officina comune è cambiata (da qui o da un'altra app): log, allarme e schermate aggiornate. */
    private void officinaChanged() {
        Officina.notaCambio(this, "vista dallo Store aperto");
        Officina.programmaFine(this);
        scheduleOfficinaRefresh();
        if (Officina.attiva(this)) UpdateJob.clear(this);
        if (state == S_READY && !installing) showBody();
        if (settingsOpen && settingsSection == SEC_SYSTEM) showSettings();
        else if (detail != null && overlay.getVisibility() == View.VISIBLE) showDetail(detail);
        if (!Officina.attiva(this)) {
            if (paused != null) resumeQueue();   // «Aggiorna tutto» rimasto in pausa riparte con la regola normale
            main.postDelayed(() -> maybeShowNews("fine dell'officina"), 1500);
        }
    }

    @Override
    public void onBackPressed() {
        if (newsView != null) closeNews();   // 0.4.6
        else if (overlay.getVisibility() == View.VISIBLE) closeOverlay();
        else close("tasto indietro");
    }

    @Override
    protected void onDestroy() {
        try {
            if (netCallback != null) {
                ((android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE))
                        .unregisterNetworkCallback(netCallback);
            }
        } catch (Throwable ignored) {
        }
        unwatchKeys();   // 0.4.8
        main.removeCallbacksAndMessages(null);   // niente controllo o ridisegno dopo la chiusura
        net.shutdownNow();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- dati

    private void load() {
        if (loading) return;
        loading = true;
        // con la griglia gia' visibile non la si cancella: indicatore piccolo al posto del pulsante di aggiornamento
        boolean quiet = state == S_READY && !items.isEmpty();
        if (quiet) {
            refreshing = true;
            updateRefreshButton();
        } else {
            state = S_LOADING;
            lastError = "";
            showBody();
        }
        net.execute(() -> {
            fw = Firmware.kind(this);
            int st;
            String err = "";
            List<Item> list = new ArrayList<>();
            boolean noNet = false;
            if (!Firmware.isMg4()) {
                st = S_NOT_MG4;
            } else if (!Api.online(this)) {
                st = S_OFFLINE;
                err = "RETE-0";
                noNet = true;
            } else {
                try {
                    api.register(fw);
                    JSONObject cat = api.catalog();
                    list = Item.parse(cat, fw, getPackageManager());
                    saveCatalog(cat);
                    st = S_READY;
                } catch (Api.Fail f) {
                    err = Api.code(f);
                    if (f.code == 403 && f.getMessage() != null && f.getMessage().contains("supportato")) st = S_NOT_MG4;
                    else if (f.code == 403) st = S_BLOCKED;
                    else st = S_ERROR;
                } catch (Throwable e) {
                    err = "APP-1";
                    st = S_ERROR;
                }
            }
            // rete o server assenti: si mostra l'ultimo catalogo salvato, con la striscia "offline"
            long cached = 0;
            if (st == S_OFFLINE || st == S_ERROR) {
                JSONObject c = readCatalog();
                if (c != null) {
                    list = Item.parse(c, fw, getPackageManager());
                    cached = prefs.getLong("cat_time", 0);
                    if (cached <= 0) cached = 1;
                    st = S_READY;
                }
            }
            final int fst = st;
            final List<Item> fl = list;
            final String ferr = err;
            final long fc = cached;
            final boolean fnoNet = noNet;
            int upd = 0;
            for (Item it : list) if (it.state == Item.UPDATE) upd++;
            Diag.line("store.catalogo", (st == S_READY ? (cached > 0 ? "salvato (" + err + ")" : "ok") + " · " + list.size()
                    + " app · " + upd + " da aggiornare" : st == S_NOT_MG4 ? "auto non riconosciuta" : st == S_BLOCKED
                    ? "auto non abilitata · " + err : st == S_OFFLINE ? "senza rete · " + err : "errore · " + err)
                    + " · software " + Firmware.logModel(this));
            if (st == S_READY) Diag.line("store.autori", Terzi.counts(list));   // 0.4.5: solo conteggi
            main.post(() -> {
                state = fst;
                items = fl;
                forgetAlpha(fl);
                if (paused != null && fst == S_READY) main.postDelayed(this::resumeQueue, 1500);   // 0.4.2
                lastError = ferr;
                cachedAt = fc;
                cachedOffline = fnoNet;
                refreshing = false;
                loading = false;
                updateRefreshButton();
                showBody();
            });
            final boolean dayNow = t != null ? t.day : Theme.resolve(this, prefs).day;   // 0.4.6: prima il tema in uso
            if (!fl.isEmpty() && Icons.load(this, api, fl, dayNow)) main.post(this::refreshViews);
        });
    }

    /** 0.4.0: la scelta ALPHA si dimentica quando l'app non c'e' piu' sull'auto (anche se tolta fuori dallo Store). */
    private void forgetAlpha(List<Item> list) {
        SharedPreferences.Editor e = null;
        for (Item it : list) {
            if (it.state == Item.INSTALL && prefs.contains(alphaKey(it))) {
                if (e == null) e = prefs.edit();
                e.remove(alphaKey(it));
            }
        }
        if (e != null) e.apply();
    }

    private void saveCatalog(JSONObject cat) {
        try (FileOutputStream os = new FileOutputStream(new File(getFilesDir(), "catalogo.json"))) {
            os.write(cat.toString().getBytes(StandardCharsets.UTF_8));
            prefs.edit().putLong("cat_time", System.currentTimeMillis()).apply();
        } catch (Throwable ignored) {
        }
    }

    private JSONObject readCatalog() {
        try {
            File f = new File(getFilesDir(), "catalogo.json");
            if (!f.isFile()) return null;
            byte[] b = new byte[(int) f.length()];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            }
            return new JSONObject(new String(b, StandardCharsets.UTF_8));
        } catch (Throwable e) {
            return null;
        }
    }

    private void act(final Item it) {
        if (it.state == Item.INSTALLED) {
            Intent i = it.pkg.isEmpty() ? null : getPackageManager().getLaunchIntentForPackage(it.pkg);
            if (i != null) startActivity(i);
            return;
        }
        if (installing) return;
        if (blockedByOfficina("installazione di " + it.id)) return;   // 0.4.8
        if (cachedAt > 0) {
            toast(L.s(cachedOffline ? R.string.offline : R.string.error));
            return;
        }
        it.refresh(getPackageManager());
        if (it.editionMismatch()) {   // 0.4.2: firma installata diversa da tutte le edizioni: aggiornare fallirebbe
            logEdition(it);
            toast(L.s(R.string.edition_unknown));
            return;
        }
        if (!thirdPartySigOk(it)) return;   // 0.4.5: app di altri autori, firma diversa da quella ricordata
        // 0.4.0: prima la conferma ALPHA (se serve), poi con i dati dell'auto la domanda con il peso
        confirmAlpha(it, () -> confirmData(it.useSize, it.id, () -> {
            if (installing) return;
            it.refresh(getPackageManager());
            if (it.state == Item.INSTALLED) {   // nel frattempo e' gia' stata installata
                refreshViews();
                return;
            }
            installing = true;
            installOne(it, false, (ok, code) -> installing = false);
        }));
    }

    /** 0.4.2: riga di log sull'edizione (solo per le app con piu' edizioni). */
    private void logEdition(Item it) {
        if (!it.hasEditions()) return;
        String inst = it.installedEdition.isEmpty() ? "non installata" : it.installedEdition;
        Diag.line("store.edizione", it.id + " · installata: " + inst + " · scelta: "
                + (it.chosenEdition.isEmpty() ? "nessuna (firma diversa da tutte: disinstallare e reinstallare dallo Store)"
                : it.chosenEdition + " (" + it.useFile.substring(it.useFile.lastIndexOf('/') + 1) + ")"));
    }

    /**
     * 0.4.5: app di un altro autore: la firma del catalogo deve essere quella ricordata alla prima installazione.
     * Se no, niente installazione (APP-4), riga di log e messaggio. Per le app di Ernesto e' sempre true.
     */
    private boolean thirdPartySigOk(Item it) {
        String bad = Terzi.checkSignature(prefs, getPackageManager(), it);
        if (bad == null) return true;
        Diag.line("store.firma", it.id + " " + it.version + " · NON accettata · APP-4 · " + bad);
        toast(L.s(R.string.sig_changed));
        return false;
    }

    /** 0.4.2: dopo un rifiuto per firma la stessa versione non si ritenta da sola ("Aggiorna tutto"). */
    private static String sigKey(Item it) {
        return "firma_ko_" + it.id;
    }

    private boolean sigRefused(Item it) {
        return it.version.equals(prefs.getString(sigKey(it), null));
    }

    /** Aggiorna, una dopo l'altra, tutte le app con una versione nuova; lo Store per ultimo (si riavvia). */
    private void updateAll() {
        if (installing) return;
        if (blockedByOfficina("Aggiorna tutto")) return;   // 0.4.8
        if (cachedAt > 0) {
            toast(L.s(cachedOffline ? R.string.offline : R.string.error));
            return;
        }
        final List<Item> queue = new ArrayList<>();
        Item self = null;
        long bytes = 0;
        int skipped = 0;
        paused = null;   // un "Aggiorna tutto" nuovo sostituisce una coda rimasta in pausa
        for (Item it : Terzi.sortedByAuthor(items)) {   // 0.4.5: per autore come la griglia (lo Store resta per ultimo)
            if (it.state != Item.UPDATE) continue;
            // 0.4.5: app di altri autori con una firma diversa da quella ricordata: non si aggiorna
            String badSig = Terzi.checkSignature(prefs, getPackageManager(), it);
            if (badSig != null) {
                Diag.line("store.firma", it.id + " " + it.version + " · NON accettata · APP-4 · " + badSig + " · saltata da Aggiorna tutto");
                continue;
            }
            // 0.4.0: un'app ALPHA si aggiorna da qui solo se la conferma e' gia' stata accettata
            if (it.alpha && !prefs.getBoolean(alphaKey(it), false)) {
                skipped++;
                continue;
            }
            // 0.4.2: firma installata diversa da tutte le edizioni, o gia' rifiutata per firma: non si ritenta
            if (it.editionMismatch() || sigRefused(it)) {
                logEdition(it);
                if (sigRefused(it)) Diag.line("store.edizione", it.id + " " + it.version
                        + " · già rifiutata per firma: non ritentata da Aggiorna tutto");
                continue;
            }
            bytes += Math.max(0, it.useSize);
            if (it.isSelf()) self = it;
            else queue.add(it);
        }
        if (self != null) queue.add(self);
        if (skipped > 0) Diag.line("store.alpha", "aggiorna tutto · " + skipped + " ALPHA non accettate saltate");
        if (queue.isEmpty()) {
            if (skipped > 0) toast(L.s(R.string.alpha_note));
            return;
        }
        // un solo ok con il peso totale, se si e' con i dati dell'auto
        confirmData(bytes, "aggiorna tutto (" + queue.size() + " app)", () -> {
            if (installing) return;
            installing = true;
            queueResumes = 0;
            queueFailed = 0;
            for (Item it : queue) it.busy = "…";
            refreshViews();
            Diag.line("store.coda", "inizio · " + queue.size() + " app · " + ids(queue));
            next(queue);
        });
    }

    /**
     * 0.4.2: coda di "Aggiorna tutto" rimasta in pausa perche' e' caduta la rete (app ancora da fare, la prima e'
     * quella interrotta), oppure null. Riparte da sola una volta sola, quando torna la rete.
     */
    private List<String> paused;
    private int queueResumes, queueFailed;

    private static String ids(List<Item> q) {
        StringBuilder sb = new StringBuilder();
        for (Item it : q) sb.append(sb.length() == 0 ? "" : ", ").append(it.id);
        return sb.toString();
    }

    private static boolean netFail(String code) {
        return code != null && code.startsWith("RETE-");
    }

    private void next(final List<Item> queue) {
        if (queue.isEmpty()) {
            installing = false;
            refreshViews();
            String r = queueFailed == 0 ? "completata" : "completata con " + queueFailed + " non riuscite";
            Diag.line("store.coda", r);
            prefs.edit().putString("coda_ultima", r + " · " + Diag.today()).apply();
            return;
        }
        final Item it = queue.get(0);
        installOne(it, true, (ok, code) -> {
            if (!ok && netFail(code)) {   // rete caduta: la coda va in pausa, le app rimaste non sono fallite
                if (queueResumes >= 1) {
                    installing = false;
                    for (Item x : queue) x.busy = null;
                    refreshViews();
                    Diag.line("store.coda", "fallita · rete caduta di nuovo dopo la ripresa · rimaste " + queue.size()
                            + ": " + ids(queue));
                    prefs.edit().putString("coda_ultima", "fallita per la rete · " + Diag.today()).apply();
                    toast(L.s(R.string.failed) + " · " + code);
                    LogSend.auto(this, LogSend.INSTALL);
                    return;
                }
                paused = new ArrayList<>();
                for (Item x : queue) paused.add(x.id);
                installing = false;
                for (Item x : queue) x.busy = null;
                refreshViews();
                Diag.line("store.coda", "pausa · " + code + " · rimaste " + queue.size() + ": " + ids(queue));
                prefs.edit().putString("coda_ultima", "in pausa · " + Diag.today()).apply();
                toast(L.s(R.string.net_lost));
                return;
            }
            if (!ok) queueFailed++;
            queue.remove(0);
            next(queue);
        });
    }

    /** 0.4.2: torna la rete e c'e' una coda in pausa: riparte una volta sola, da dove era (regola Wi-Fi/dati com'e'). */
    private void resumeQueue() {
        final List<String> ids = paused;
        if (ids == null || installing || isFinishing()) return;
        if (!Api.online(this) || state != S_READY || cachedAt > 0) return;   // si aspetta la rete o il catalogo
        if (Officina.attiva(this)) return;   // 0.4.8: in officina la coda resta in pausa fino alla fine
        paused = null;
        // le app rimaste, prese dal catalogo di adesso (puo' essere stato ricaricato), nell'ordine di prima
        final List<Item> q = new ArrayList<>();
        for (String id : ids) {
            for (Item it : items) {
                if (it.id.equals(id)) {
                    it.refresh(getPackageManager());
                    if (it.state == Item.UPDATE && !it.editionMismatch()) q.add(it);
                }
            }
        }
        if (q.isEmpty()) {
            Diag.line("store.coda", "ripresa non necessaria · nessuna app rimasta da aggiornare");
            prefs.edit().putString("coda_ultima", "completata · " + Diag.today()).apply();
            return;
        }
        queueResumes++;
        long bytes = 0;
        for (Item it : q) bytes += Math.max(0, it.useSize);
        Diag.line("store.coda", "ripresa · rete " + Rete.type(this) + " · rimaste " + q.size() + ": " + ids(q));
        confirmData(bytes, "ripresa di aggiorna tutto (" + q.size() + " app)", () -> {
            if (installing) return;
            installing = true;
            for (Item it : q) it.busy = "…";
            refreshViews();
            next(q);
        });
    }

    /** Un'operazione (installazione o disinstallazione) si chiude una volta sola: risultato o tempo scaduto. */
    private static final class Op {
        boolean done;
    }

    private interface Done {
        void done(boolean ok, String code);
    }

    /**
     * Scarica e installa un'app; alla fine chiama 'then' sul thread principale (una volta sola).
     * inQueue = dentro "Aggiorna tutto": se cade la rete l'app non e' fallita, resta in coda (0.4.2).
     */
    private void installOne(final Item it, final boolean inQueue, final Done then) {
        logEdition(it);
        String badSig = Terzi.checkSignature(prefs, getPackageManager(), it);   // 0.4.5 (anche per la coda ripresa)
        if (badSig != null) {
            Diag.line("store.firma", it.id + " " + it.version + " · NON accettata · APP-4 · " + badSig);
            end(new Op(), it, inQueue, false, "APP-4", then);
            return;
        }
        setBusy(it, "0%");
        refreshViews();
        if (it.isSelf()) {
            // lo Store si sta aggiornando da solo: dopo l'installazione SelfUpdated lo riapre
            prefs.edit().putBoolean("relaunch", true).commit();
        }
        final Op op = new Op();
        net.execute(() -> {
            byte[] apk;
            try {
                final int[] last = {-1};
                apk = api.download(it.useFile, (done, total) -> {
                    if (total <= 0) return;
                    int pct = (int) Math.min(99, done * 100 / total);
                    if (pct == last[0]) return;
                    last[0] = pct;
                    main.post(() -> setBusy(it, pct + "%"));
                });
            } catch (Api.Fail f) {
                main.post(() -> end(op, it, inQueue, false, Api.code(f), then));
                return;
            } catch (Throwable e) {
                main.post(() -> end(op, it, inQueue, false, "APP-2", then));
                return;
            }
            // 0.4.4: prima di installare, l'APK deve essere identico a quello del catalogo (dimensione e sha256)
            final String bad = Installer.checkApk(apk, it.useSize, it.useSha);
            prefs.edit().putString(Installer.PREF_LAST_CHECK, (bad == null ? "sì · " : "rifiutato APP-3 · ")
                    + it.id + " " + it.version).apply();
            if (bad != null) {
                Diag.line("store.controllo_apk", it.id + " " + it.version + " · NON uguale al catalogo · " + bad);
                main.post(() -> end(op, it, inQueue, false, "APP-3", then));
                return;
            }
            Diag.line("store.controllo_apk", it.id + " " + it.version + " · uguale al catalogo (" + apk.length
                    + " byte, sha256 " + it.useSha.substring(0, 12) + "…)");
            main.post(() -> setBusy(it, L.s(R.string.installing)));
            try {
                Installer.install(this, it.pkg, apk, (ok, confirm, msg) -> main.post(() -> {
                    if (confirm) {
                        toast(L.s(R.string.confirm_needed));
                        return;   // il risultato vero arriva dopo la conferma
                    }
                    end(op, it, inQueue, ok, installCode(msg), then);
                }));
            } catch (Throwable e) {
                main.post(() -> end(op, it, inQueue, false, "INST-1", then));
                return;
            }
            // sicurezza: se Android non risponde entro 3 minuti l'operazione si chiude, cosi' lo Store non resta bloccato
            main.postDelayed(() -> end(op, it, inQueue, false, "TEMPO", then), 180_000);
        });
    }

    private void end(Op op, Item it, boolean inQueue, boolean ok, String code, Done then) {
        if (op.done) return;
        op.done = true;
        if (!ok && it.isSelf()) prefs.edit().remove("relaunch").apply();   // niente riapertura se non si e' aggiornato
        it.busy = null;
        it.refresh(getPackageManager());
        boolean sig = !ok && code != null && (code.contains("UPDATE_INCOMPATIBLE") || code.contains("CERTIFICATE")
                || code.contains("SIGNATURE"));
        if (sig) prefs.edit().putString(sigKey(it), it.version).apply();   // 0.4.2: non si ritenta da sola
        if (ok) prefs.edit().remove(sigKey(it)).apply();
        if (ok && it.isThirdParty()) {   // 0.4.5: alla prima installazione si ricorda la firma
            String c = Terzi.remember(prefs, getPackageManager(), it);
            Diag.line("store.firma", it.id + " " + it.version + " · " + it.author + " · firma "
                    + (c == null ? "non leggibile" : "ricordata " + c.substring(0, 12) + "…"));
        }
        if (!ok && inQueue && netFail(code)) {
            // 0.4.2: dentro "Aggiorna tutto" la rete caduta non e' un fallimento dell'app: resta in coda
            Diag.line("store.installa", it.id + " " + it.version + " · interrotta · " + code + " " + netWhy(code)
                    + " · resta in coda");
        } else {
            boolean app3 = "APP-3".equals(code), app4 = "APP-4".equals(code);
            Diag.line("store.installa", it.id + " " + it.version + " · " + (ok ? "riuscita" : "NON riuscita · " + code
                    + (netFail(code) ? " " + netWhy(code) : "") + (sig ? " (firma diversa da quella installata)" : "")
                    + (app3 ? " sha256/dimensione diversi" : "") + (app4 ? " firma diversa da quella ricordata" : "")));
            if (!ok) LogSend.auto(this, LogSend.INSTALL);
            if (!ok) toast(app3 ? L.s(R.string.apk_mismatch) : app4 ? L.s(R.string.sig_changed)
                    : L.s(sig ? R.string.edition_unknown : R.string.failed)
                    + (sig || code == null || code.isEmpty() ? "" : " · " + code));
        }
        refreshViews();
        then.done(ok, code);
    }

    /** 0.4.2: motivo vero dei codici di rete, per i log (vedi Api.netCode). */
    private static String netWhy(String code) {
        switch (code) {
            case "RETE-0": return "(nessuna rete sull'auto)";
            case "RETE-1": return "(indirizzo del server non trovato: rete assente o DNS)";
            case "RETE-2": return "(tempo scaduto: rete lenta o caduta)";
            case "RETE-3": return "(connessione sicura interrotta: rete caduta durante lo scaricamento)";
            case "RETE-4": return "(server non raggiungibile)";
            default: return "(altro errore di rete)";
        }
    }

    /** Codice breve dal messaggio di Android (es. INSTALL_FAILED_INSUFFICIENT_STORAGE -> INSUFFICIENT_STORAGE). */
    private static String installCode(String msg) {
        if (msg == null) return "INST-2";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("INSTALL_FAILED_([A-Z_]+)").matcher(msg);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("DELETE_FAILED_([A-Z_]+)").matcher(msg);
        if (m.find()) return m.group(1);
        return "INST-2";
    }

    /** Cambia solo il testo dei pulsanti dell'app (percentuale), senza ridisegnare la schermata. */
    private void setBusy(Item it, String text) {
        it.busy = text;
        List<TextView> l = buttons.get(it);
        if (l == null) return;
        for (TextView b : l) {
            b.setText(text);
            b.setTextColor(t.text);
            b.setBackground(pressable(t.chip, 12));
        }
    }

    // ---------------------------------------------------------------- interfaccia

    private void build() {
        t = Theme.resolve(this, prefs);
        Window w = getWindow();
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        w.getDecorView().setOnSystemUiVisibilityChangeListener(vis -> {
            // se una barra riappare (scorrimento dal bordo), dopo un attimo si richiude
            if ((vis & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) main.postDelayed(this::goFullscreen, 2500);
        });
        goFullscreen();

        root = new FrameLayout(this);
        root.setBackgroundColor(t.bg);

        // 0.4.5 regola comune: X per chiudere 72×72 a 40 px dal bordo in alto e da quello a destra (disegno 1920×720,
        // densita' 1 sull'auto), riquadro CHIP con angoli 22 e icona SUB; ingranaggio e aggiorna uguali, a sinistra
        // della X con 16 di spazio. L'intestazione si allinea ai tasti.
        float s = designScale();
        int xSize = Math.round(72 * s), xEdge = Math.round(EDGE_PX * s), xGap = Math.round(16 * s);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), Math.max(dp(20), xEdge + xSize / 2 - dp(26)), dp(22), 0);

        // intestazione: titolo e sottotitolo al centro, pulsanti a destra
        FrameLayout head = new FrameLayout(this);
        head.setPadding(dp(6), 0, dp(6), 0);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = text(L.s(R.string.app_name), 26, t.text, true);
        title.setGravity(Gravity.CENTER);
        titles.addView(title);
        subtitle = text("", 14, t.sub, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(4), 0, 0);
        titles.addView(subtitle);
        head.addView(titles, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        head.setMinimumHeight(dp(52));
        col.addView(head);

        body = new FrameLayout(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 0, 1);
        bp.topMargin = dp(16);
        col.addView(body, bp);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        closeBtn = bigButton(R.drawable.ic_close_x, 54, 40, v -> close("tasto X"));
        closeBtn.setContentDescription(L.s(R.string.close));
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(xSize, xSize, Gravity.TOP | Gravity.END);
        xp.topMargin = xEdge;
        xp.rightMargin = xEdge;
        root.addView(closeBtn, xp);
        gearBtn = bigButton(R.drawable.ic_gear, 40, 40, v -> showSettings());
        gearBtn.setContentDescription(L.s(R.string.settings));   // 0.3.3: per l'accessibilita' e per MG4 Collaudo
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(xSize, xSize, Gravity.TOP | Gravity.END);
        gp.topMargin = xEdge;
        gp.rightMargin = xEdge + xSize + xGap;
        root.addView(gearBtn, gp);
        refreshBtn = bigButton(0, 40, 40, v -> { if (!installing) load(); });
        refreshBtn.setContentDescription(L.s(R.string.retry));
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(xSize, xSize, Gravity.TOP | Gravity.END);
        rp.topMargin = xEdge;
        rp.rightMargin = xEdge + 2 * (xSize + xGap);
        root.addView(refreshBtn, rp);

        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(t.shade);
        overlay.setVisibility(View.GONE);
        overlay.setOnClickListener(v -> closeOverlay());
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
        updateRefreshButton();
        showBody();
        if (settingsOpen) showSettings();
        else if (detail != null) showDetail(detail);
        if (newsView != null) {   // 0.4.6: cambio di tema o lingua con le novita' aperte: si ridisegnano sopra
            newsView = null;
            int[] ids = newsFor(BuildInfo.VERSION);
            if (newsItems != null && ids.length == newsItems.length) {   // novita' vere: di nuovo nella lingua scelta
                for (int i = 0; i < ids.length; i++) newsItems[i] = L.s(ids[i]);
                newsTitle = L.f(R.string.news_title, BuildInfo.VERSION);
            }
            showNews(newsTitle, newsItems);
        }
    }

    private void showBody() {
        if (body == null) return;
        if (gridScroll != null && gridScroll.getParent() != null) gridScrollY = gridScroll.getScrollY();
        gridScroll = null;
        buttons.clear();
        body.removeAllViews();
        // lo Store compare nella griglia solo quando c'e' una sua versione nuova, ed e' il primo
        List<Item> shown = new ArrayList<>();
        int updates = 0;
        for (Item it : items) {
            if (it.isSelf() && it.state == Item.INSTALLED && it.busy == null) continue;
            if (it.isSelf()) shown.add(0, it);
            else shown.add(it);
            if (it.state == Item.UPDATE) updates++;
        }
        int apps = 0;
        for (Item it : items) if (!it.isSelf()) apps++;
        String fwName = fw.isEmpty() ? L.s(R.string.unknown_fw) : fw;
        String sub = state == S_READY ? fwName + " · " + L.f(R.string.apps_count, apps)
                + (updates > 0 && !Officina.attiva(this) ? " · " + L.f(R.string.updates_count, updates) : "") : "";   // 0.4.8
        subtitle.setText(sub);
        subtitle.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);

        switch (state) {
            case S_LOADING:
                body.addView(loadingView(), center());
                return;
            case S_NOT_MG4:
                body.addView(message(R.drawable.ic_alert, L.s(R.string.not_mg4), L.s(R.string.not_mg4_sub), false, null), center());
                return;
            case S_BLOCKED:
                body.addView(message(R.drawable.ic_alert, L.s(R.string.blocked), null, true, lastError), center());
                return;
            case S_OFFLINE:
                body.addView(message(R.drawable.ic_wifi_off, L.s(R.string.offline), L.s(R.string.offline_sub), true, lastError), center());
                return;
            case S_ERROR:
                body.addView(message(R.drawable.ic_alert, L.s(R.string.error), L.s(R.string.error_sub), true, lastError), center());
                return;
            default:
                break;
        }
        if (items.isEmpty()) {
            body.addView(message(R.drawable.ic_info, L.s(R.string.empty), null, true, fw.isEmpty() ? null : fw), center());
            return;
        }

        int widthDp = getResources().getConfiguration().screenWidthDp - 56;
        int cols = Math.max(2, Math.min(5, widthDp / 260));   // riquadri grandi, leggibili alla guida
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(0, 0, 0, dp(20));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        if (cachedAt > 0) content.addView(offlineBar());
        else if (Officina.attiva(this)) content.addView(officinaBar());   // 0.4.8: in officina niente proposte
        else if (updates > 0) content.addView(updateBar(updates));
        // 0.4.5: una sezione per autore (profilo GitHub): in cima ernestomicco2026-cell, poi gli altri in ordine
        // alfabetico, separati da una riga. Le sezioni senza app per questo modello d'auto non ci sono.
        boolean first = true;
        for (java.util.Map.Entry<String, List<Item>> sec : Terzi.byAuthor(shown).entrySet()) {
            if (!first) {
                View line = new View(this);
                line.setBackgroundColor(t.track);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(1));
                lp.setMargins(dp(6), dp(22), dp(6), dp(4));
                content.addView(line, lp);
            }
            boolean mine = Terzi.ERNESTO.equals(sec.getKey());
            int n = 0;
            for (Item it : sec.getValue()) if (!it.isSelf()) n++;
            content.addView(sectionHead(sec.getKey(), mine ? L.f(R.string.sec_eco_sub, n) : L.s(R.string.sec_other_sub)));
            GridLayout g = new GridLayout(this);
            g.setColumnCount(cols);
            g.setUseDefaultMargins(false);
            g.setTag("sezione:" + sec.getKey());
            for (Item it : sec.getValue()) {
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
                lp.width = 0;
                lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                g.addView(card(it), lp);
            }
            // riga incompleta: celle vuote, cosi' i riquadri hanno la stessa larghezza in tutte le sezioni
            for (int k = sec.getValue().size(); k % cols != 0; k++) {
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
                lp.width = 0;
                lp.height = 1;
                lp.setMargins(dp(6), 0, dp(6), 0);
                g.addView(new View(this), lp);
            }
            content.addView(g, new LinearLayout.LayoutParams(-1, -2));
            first = false;
        }
        sv.addView(content, new FrameLayout.LayoutParams(-1, -2));
        body.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        gridScroll = sv;
        final int y = gridScrollY;
        if (y > 0) sv.post(() -> sv.scrollTo(0, y));   // la griglia resta dov'era
    }

    /** 0.4.5: titolo di una sezione della griglia: profilo GitHub e, sotto in piccolo, che cos'e'. */
    private View sectionHead(String author, String sub) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(8), dp(14), dp(8), dp(4));
        h.addView(text(author, 20, t.text, true));
        TextView s = text(sub, 14, t.sub, false);
        s.setPadding(0, dp(4), 0, 0);
        h.addView(s);
        h.setTag("intestazione:" + author);
        return h;
    }

    /** Striscia sopra la griglia quando si mostra l'ultimo catalogo salvato. */
    private View offlineBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(12), dp(12));
        bar.setBackground(rounded(t.panel, 18));
        ImageView iv = new ImageView(this);
        iv.setImageResource(cachedOffline ? R.drawable.ic_wifi_off : R.drawable.ic_alert);
        iv.setColorFilter(t.sub, PorterDuff.Mode.SRC_IN);
        bar.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(14), 0, dp(14), 0);
        String when = cachedAt > 1 ? DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(cachedAt)) : "";
        tx.addView(text(L.s(cachedOffline ? R.string.offline : R.string.error), 16, t.text, true));
        String line = when.isEmpty() ? "" : L.f(R.string.cached_at, when);
        if (!lastError.isEmpty()) line += (line.isEmpty() ? "" : " · ") + L.f(R.string.error_code, lastError);
        if (!line.isEmpty()) {
            TextView l2 = text(line, 13, t.sub, false);
            l2.setPadding(0, dp(4), 0, 0);
            tx.addView(l2);
        }
        bar.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(L.s(R.string.retry), 15, t.onText, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setBackground(pressable(t.text, 12));
        b.setOnClickListener(v -> load());
        bar.addView(b, new LinearLayout.LayoutParams(-2, dp(44)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        bar.setLayoutParams(lp);
        return bar;
    }

    /** Pulsante di aggiornamento in alto: icona, oppure indicatore che gira mentre si ricarica il catalogo. */
    private void updateRefreshButton() {
        if (refreshBtn == null) return;
        refreshBtn.removeAllViews();
        int d = Math.round(40 * designScale());   // 0.4.5: disegno 40×40 colore sub, come l'ingranaggio
        if (refreshing) {
            refreshBtn.addView(spinner(), new FrameLayout.LayoutParams(d, d, Gravity.CENTER));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_refresh);
            iv.setColorFilter(t.sub, PorterDuff.Mode.SRC_IN);
            iv.setTag(R.id.tag_color, t.sub);
            refreshBtn.addView(iv, new FrameLayout.LayoutParams(d, d, Gravity.CENTER));
        }
        refreshBtn.setTag(R.id.tag_button, R.drawable.ic_refresh);
    }

    private ProgressBar spinner() {
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminate(true);
        pb.setIndeterminateTintList(ColorStateList.valueOf(t.text));
        return pb;
    }

    /** Caricamento: indicatore che gira e testo, cosi' si vede che l'app sta lavorando. */
    private View loadingView() {
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setGravity(Gravity.CENTER_HORIZONTAL);
        m.addView(spinner(), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView a = text(L.s(R.string.loading), 19, t.text, true);
        a.setGravity(Gravity.CENTER);
        a.setPadding(0, dp(18), 0, 0);
        m.addView(a);
        return m;
    }

    private View updateBar(int n) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(12), dp(12));
        bar.setBackground(rounded(t.panel, 18));
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_refresh);
        iv.setColorFilter(t.text, PorterDuff.Mode.SRC_IN);
        bar.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        // 0.4.5: sotto il numero, l'elenco delle app da aggiornare diviso per autore come la griglia
        LinearLayout txc = new LinearLayout(this);
        txc.setOrientation(LinearLayout.VERTICAL);
        txc.setPadding(dp(14), 0, dp(14), 0);
        txc.addView(text(L.f(R.string.updates_available, n), 16, t.text, true));
        List<Item> upd = new ArrayList<>();
        for (Item it : items) if (it.state == Item.UPDATE) upd.add(it);
        TextView list = text(Terzi.updatesText(upd), 13, t.sub, false);
        list.setPadding(0, dp(4), 0, 0);
        list.setMaxLines(2);
        list.setEllipsize(TextUtils.TruncateAt.END);
        txc.addView(list);
        bar.addView(txc, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(L.s(R.string.update_all), 15, installing ? t.sub : t.onText, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setBackground(pressable(installing ? t.chip : t.text, 12));
        b.setOnClickListener(v -> updateAll());
        bar.addView(b, new LinearLayout.LayoutParams(-2, dp(44)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        bar.setLayoutParams(lp);
        return bar;
    }

    private void refreshViews() {
        showBody();
        if (detail != null && overlay.getVisibility() == View.VISIBLE) showDetail(detail);
    }

    private View card(final Item it) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(22), dp(22), dp(22));
        c.setBackground(it.isThirdParty() ? framed(t.panel, 20) : pressable(t.panel, 20));   // 0.4.5: bordo sottile
        c.setOnClickListener(v -> showDetail(it));

        c.addView(iconBox(it, 80), new LinearLayout.LayoutParams(dp(80), dp(80)));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = dp(16);
        c.addView(nameRow(it, 20), np);
        if (it.isThirdParty()) {   // 0.4.5: sotto il nome, in piccolo, "di jamakr4"
            TextView by = text(L.f(R.string.by_author, it.author), 14, t.sub, false);
            by.setSingleLine(true);
            by.setEllipsize(TextUtils.TruncateAt.END);
            by.setPadding(0, dp(3), 0, 0);
            c.addView(by);
        }
        TextView ver = text(it.version, 15, t.sub, false);
        ver.setPadding(0, dp(4), 0, 0);
        ver.setSingleLine(true);
        ver.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(ver);
        LinearLayout.LayoutParams btp = new LinearLayout.LayoutParams(-1, dp(52));
        btp.topMargin = dp(18);
        c.addView(actionRow(it, 52), btp);
        return c;
    }

    /** Pulsante principale (Installa / Aggiorna / Apri) e, se l'app c'e' sull'auto, il cestino per disinstallarla. */
    private View actionRow(final Item it, int hDp) {
        LinearLayout row = new LinearLayout(this);
        row.addView(actionButton(it), new LinearLayout.LayoutParams(0, -1, 1));
        boolean onCar = it.state == Item.INSTALLED || it.state == Item.UPDATE;
        if (onCar && it.busy == null && !it.isSelf() && !it.pkg.isEmpty()) {
            FrameLayout del = new FrameLayout(this);
            del.setBackground(pressable(t.chip, 12));
            del.setOnClickListener(v -> askUninstall(it));
            del.setContentDescription(L.s(R.string.uninstall));
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_trash);
            iv.setColorFilter(t.sub, PorterDuff.Mode.SRC_IN);
            del.addView(iv, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(hDp), -1);
            lp.leftMargin = dp(10);
            row.addView(del, lp);
        }
        return row;
    }

    /** Conferma prima di togliere un'app: un tocco sbagliato durante la guida non deve cancellarla. */
    private void askUninstall(final Item it) {
        if (installing) return;
        if (Terzi.warnBeforeUninstall(it)) {   // 0.4.5: MG4 360 Camera App di jamakr4
            askUninstallCam(it);
            return;
        }
        detail = null;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();
        p.addView(text(L.f(R.string.uninstall_confirm, it.name), 21, t.text, true));
        TextView sub = text(L.s(R.string.uninstall_sub), 15, t.sub, false);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, dp(10), 0, 0);
        p.addView(sub);
        LinearLayout row = new LinearLayout(this);
        TextView no = text(L.s(R.string.cancel), 15, t.text, true);
        no.setGravity(Gravity.CENTER);
        no.setBackground(pressable(t.chip, 12));
        no.setOnClickListener(v -> closeOverlay());
        row.addView(no, new LinearLayout.LayoutParams(0, dp(52), 1));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        TextView yes = text(L.s(R.string.uninstall), 15, t.onText, true);
        yes.setGravity(Gravity.CENTER);
        yes.setBackground(pressable(t.text, 12));
        yes.setOnClickListener(v -> {
            closeOverlay();
            uninstall(it);
        });
        row.addView(yes, new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(24);
        p.addView(row, rp);
        openOverlay(p, 0.45f, -1);
    }

    /**
     * 0.4.5: prima di togliere MG4 360 Camera App (com.drivehub.kamera) l'avvertenza di usare Parking → Restore OEM
     * camera dentro l'app, con «Apri l'app» (la apre per farlo) e «Disinstalla comunque». Lo Store non tocca la
     * telecamera originale e non accende ne' spegne ricevitori: avvisa e basta.
     */
    private void askUninstallCam(final Item it) {
        detail = null;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();
        p.addView(text(L.f(R.string.uninstall_confirm, it.name), 21, t.text, true));
        TextView body = text(L.s(R.string.cam360_restore), 16, t.sub, false);   // voce normale, senza triangolo
        body.setLineSpacing(0, 1.25f);
        body.setPadding(0, dp(12), 0, 0);
        p.addView(body);
        Diag.line("store.disinstalla", it.id + " · avvertenza Restore OEM camera mostrata");
        p.addView(twoButtons(L.s(R.string.open_app), true, v -> {
            closeOverlay();
            Diag.line("store.disinstalla", it.id + " · avvertenza: Apri l'app");
            Intent i = getPackageManager().getLaunchIntentForPackage(it.pkg);
            if (i != null) startActivity(i);
        }, L.s(R.string.uninstall_anyway), Theme.DANGER, 0xFFFFFFFF, v -> {
            closeOverlay();
            Diag.line("store.disinstalla", it.id + " · avvertenza: Disinstalla comunque");
            uninstall(it);
        }));
        openOverlay(p, 0.5f, -1);
    }

    private void uninstall(final Item it) {
        if (installing) return;
        installing = true;
        it.busy = L.s(R.string.uninstalling);
        refreshViews();
        final Op op = new Op();
        final Runnable unlock = () -> installing = false;
        final Runnable remove = () -> {
            Installer.uninstall(this, it.pkg, (ok, confirm, msg) -> main.post(() -> {
                if (confirm) {
                    toast(L.s(R.string.confirm_needed));
                    return;   // il risultato vero arriva dopo la conferma
                }
                endUninstall(op, it, ok, installCode(msg), unlock);
            }));
            main.postDelayed(() -> endUninstall(op, it, false, "TEMPO", unlock), 90_000);
        };
        if (!Vista.isVista(it)) {
            remove.run();
            return;
        }
        // 0.4.4: MG4 Vista tiene spento il ricevitore della retromarcia dell'originale: prima si rimette a posto
        Vista.leaveHold(this, esito -> {
            Diag.line("store.disinstalla", "cam360 · " + esito);
            prefs.edit().putString(Vista.PREF_LAST, esito + " · Vista " + it.installedVersion).apply();
            if (esito.startsWith("errore")) LogSend.auto(this, LogSend.INSTALL);
            remove.run();
        });
    }

    private void endUninstall(Op op, Item it, boolean ok, String code, Runnable then) {
        if (op.done) return;
        op.done = true;
        it.busy = null;
        it.refresh(getPackageManager());
        Diag.line("store.disinstalla", it.id + " · " + (ok ? "riuscita" : "NON riuscita · " + code));
        if (ok) prefs.edit().remove(alphaKey(it)).apply();   // 0.4.0: la scelta ALPHA si dimentica
        if (ok) Terzi.forget(prefs, it);   // 0.4.5: firma delle app di altri autori dimenticata
        if (!ok) toast(L.s(R.string.uninstall_failed) + " · " + code);
        refreshViews();
        then.run();
    }

    private TextView actionButton(final Item it) {
        String label;
        boolean filled;
        if (it.busy != null) {
            label = it.busy;
            filled = false;
        } else if (it.state == Item.INSTALLED) {
            boolean canOpen = !it.pkg.isEmpty() && getPackageManager().getLaunchIntentForPackage(it.pkg) != null;
            label = canOpen ? L.s(R.string.open) : L.s(R.string.installed);
            filled = false;
        } else {
            label = it.state == Item.UPDATE ? L.s(R.string.update) : L.s(R.string.install);
            // con il catalogo salvato (senza rete) o in officina (0.4.8) non si installa: pulsante grigio
            filled = cachedAt == 0 && !Officina.attiva(this);
        }
        TextView b = text(label, 15, filled ? t.onText : (it.busy != null ? t.text : t.sub), true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(pressable(filled ? t.text : t.chip, 12));
        b.setOnClickListener(v -> act(it));
        List<TextView> l = buttons.get(it);
        if (l == null) buttons.put(it, l = new ArrayList<>());
        l.add(b);
        return b;
    }

    private void showDetail(final Item it) {
        detail = it;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(iconBox(it, 64), new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(16), 0, 0, 0);
        tt.addView(nameRow(it, 21));
        String line = L.f(R.string.version, it.version);
        if (it.useSize > 0) line += " · " + L.f(R.string.size_mb, String.format(Locale.ROOT, "%.1f", it.useSize / 1048576.0));
        tt.addView(text(line, 14, t.sub, false));
        if (it.installedVersion != null && it.state != Item.INSTALLED) {
            tt.addView(text(L.f(R.string.installed_ver, it.installedVersion), 14, t.sub, false));
        }
        top.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(smallClose(v -> closeOverlay()));   // 0.4.5: TASTO PICCOLO della regola comune
        p.addView(top);

        if (it.isThirdParty()) {   // 0.4.5: autore, licenza, codice sorgente e una voce "Da sapere" (8 lingue)
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(0, dp(12), 0, 0);
            info.addView(infoLine(L.s(R.string.author_label), it.author));
            if (!it.license.isEmpty()) info.addView(infoLine(L.s(R.string.license_label), it.license));
            String src = Terzi.repoText(it);
            if (!src.isEmpty()) {
                TextView link = infoLine(L.s(R.string.source_label), src);
                final Intent web = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://" + src));
                if (web.resolveActivity(getPackageManager()) != null) link.setOnClickListener(v -> startActivity(web));
                info.addView(link);
            }
            p.addView(info);
            TextView kh = text(L.s(R.string.notes_label), 16, t.text, true);
            kh.setPadding(0, dp(16), 0, dp(4));
            p.addView(kh);
            String know = L.f(R.string.third_notice, it.author, it.license.isEmpty() ? "?" : it.license)
                    + (Terzi.warnBeforeUninstall(it) ? " " + L.s(R.string.cam360_only) + " " + L.s(R.string.cam360_restore) : "");
            TextView kt = text(know, 15, t.sub, false);
            kt.setLineSpacing(0, 1.25f);
            p.addView(kt);
        }

        if (it.alpha) {   // 0.4.0: riga di avviso piccola sopra le note
            LinearLayout an = new LinearLayout(this);
            an.setGravity(Gravity.CENTER_VERTICAL);
            an.addView(label("ALPHA", 12, Theme.WARM));
            TextView at = text(L.s(R.string.alpha_note), 14, t.text, false);
            at.setPadding(dp(10), 0, 0, 0);
            an.addView(at, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
            ap.topMargin = dp(16);
            p.addView(an, ap);
        }
        TextView h = text(L.s(R.string.whats_new), 15, t.text, true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(it.alpha ? 10 : 20);
        p.addView(h, hp);
        ScrollView sv = new ScrollView(this);
        // 0.4.5: per le app di altri autori l'avviso e' gia' nel riquadro (tradotto): non si ripete nelle note
        String nt = it.isThirdParty() && !it.notice.isEmpty() ? it.notes.replace(it.notice, "").trim() : it.notes;
        TextView notes = text(nt.isEmpty() ? L.s(R.string.no_notes) : nt, 15, t.sub, false);
        notes.setLineSpacing(0, 1.25f);
        sv.addView(notes);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = dp(6);
        p.addView(sv, sp);

        View vr = versionRow(it);   // 0.4.7: «Salta questa versione» / «Annulla salto» / «Altre versioni»
        if (vr != null) {
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
            vp.topMargin = dp(14);
            p.addView(vr, vp);
        }
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(52));
        bp.topMargin = dp(vr != null ? 12 : 16);
        p.addView(actionRow(it, 52), bp);
        openOverlay(p, 0.55f, 0.82f);
    }

    // ---------------------------------------------------------------- 0.4.7: salta questa versione, altre versioni

    /** Riga sopra i pulsanti della scheda, o null se non serve. */
    private View versionRow(final Item it) {
        boolean skip = it.canSkip() && onCarOrTest();
        boolean skipped = !it.skipped.isEmpty();
        boolean others = !it.versioni.isEmpty() && it.busy == null && !it.isThirdParty();
        if (!skip && !skipped && !others) return null;
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        if (skipped) {
            TextView st = oneLine(text(L.f(R.string.skipped_line, it.skipped), 15, t.text, true));
            r.addView(st, new LinearLayout.LayoutParams(-2, -2));
            View g = new View(this);
            r.addView(g, new LinearLayout.LayoutParams(dp(14), 1));
            r.addView(smallButton(L.s(R.string.skip_undo), v -> {
                Salta.annulla(this, it.pkg, it.id, "annullata a mano");
                it.refresh(getPackageManager());
                refreshViews();
                showDetail(it);
            }));
        } else if (skip) {
            r.addView(smallButton(L.s(R.string.skip_version), v -> {
                Salta.salta(this, it.pkg, it.version, it.id, "a mano");
                it.refresh(getPackageManager());
                refreshViews();
                showDetail(it);
            }));
        }
        r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (others) r.addView(smallButton(L.s(R.string.other_versions), v -> showVersions(it)));
        return r;
    }

    /** Sull'auto (o nelle prove): fuori dall'auto lo Store mostra solo il catalogo. */
    private boolean onCarOrTest() {
        return Firmware.isMg4() || "robolectric".equals(android.os.Build.FINGERPRINT);
    }

    /** Tasto secondario della scheda (fondo chip), alto 48. */
    private TextView smallButton(String label, View.OnClickListener l) {
        TextView b = text(label, 15, t.text, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setPadding(dp(20), 0, dp(20), 0);
        b.setBackground(pressable(t.chip, 12));
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(48)));
        return b;
    }

    /** «Altre versioni»: le ultime 5 (sconsigliate escluse), con note e dimensione e «Installa questa versione». */
    void showVersions(final Item it) {
        detail = it;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(iconBox(it, 48), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(14), 0, 0, 0);
        tt.addView(text(L.s(R.string.other_versions) + " · " + it.name, 21, t.text, true));
        tt.addView(text(it.installedVersion == null ? L.s(R.string.not_installed_yet)
                : L.f(R.string.installed_ver, it.installedVersion), 14, t.sub, false));
        top.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(smallClose(v -> showDetail(it)));
        p.addView(top);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (final VersioniRegole.Versione v : it.versioni) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(20), dp(14), dp(20), dp(14));
            row.setBackground(rounded(t.chip, 16));
            LinearLayout h = new LinearLayout(this);
            h.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout hl = new LinearLayout(this);
            hl.setOrientation(LinearLayout.VERTICAL);
            boolean inst = v.versione.equals(it.installedVersion);
            hl.addView(text(L.f(R.string.version, v.versione) + (inst ? " · " + L.s(R.string.installed_tag) : ""), 17, t.text, true));
            hl.addView(text(L.f(R.string.size_mb, String.format(Locale.ROOT, "%.1f", v.dimensione / 1048576.0)), 13, t.sub, false));
            h.addView(hl, new LinearLayout.LayoutParams(0, -2, 1));
            if (!inst) {
                TextView go = smallButton(L.s(R.string.install_this), x -> askVersion(it, v));
                go.setBackground(pressable(t.panel, 12));
                h.addView(go);
            }
            row.addView(h);
            if (!v.note.isEmpty()) {
                TextView n = text(v.note, 14, t.sub, false);
                n.setMaxLines(3);
                n.setEllipsize(TextUtils.TruncateAt.END);
                n.setLineSpacing(0, 1.2f);
                n.setPadding(0, dp(6), 0, 0);
                row.addView(n);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = dp(10);
            list.addView(row, rp);
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = dp(8);
        p.addView(sv, sp);
        openOverlay(p, 0.55f, 0.86f);
    }

    /** Prima di installare una versione scelta: controlli veloci, poi la domanda sui dati e la fase 1. */
    private void askVersion(final Item it, final VersioniRegole.Versione v) {
        if (installing) return;
        if (blockedByOfficina("versione " + v.versione + " di " + it.id)) return;   // 0.4.8
        if (cachedAt > 0) {
            toast(L.s(cachedOffline ? R.string.offline : R.string.error));
            return;
        }
        if (!onCarOrTest() || it.pkg.isEmpty()) return;
        final CambioVersione.Richiesta r = richiesta(it, v);
        Diag.line("store.versione", it.id + " " + (r.installata == null ? "non installata" : r.installata) + " → " + v.versione
                + " · scelta" + (r.indietro() ? " (più vecchia: serve l'auto in P)" : ""));
        closeOverlay();
        confirmData(v.dimensione, it.id, () -> runVersion(it, v, r, 1));
    }

    private CambioVersione.Richiesta richiesta(Item it, VersioniRegole.Versione v) {
        VersioniRegole.Versione nuova = VersioniRegole.piuNuova(it.versioni);
        String latest = it.version;
        if (nuova != null && VersioniRegole.confronta(nuova.versione, latest) > 0) latest = nuova.versione;
        return new CambioVersione.Richiesta(it.id, v.versione, it.installedVersion, latest,
                com.mg4.homerescue.HomeRescue.LAUNCHER.equals(it.pkg), it.isSelf());
    }

    /** Esegue una fase del cambio di versione su un thread di lavoro. */
    private void runVersion(final Item it, final VersioniRegole.Versione v, final CambioVersione.Richiesta r, final int fase) {
        if (installing) return;
        installing = true;
        setBusy(it, "…");
        refreshViews();
        final VersionePassi passi = new VersionePassi(it, v, r);
        net.execute(() -> {
            CambioVersione cv = new CambioVersione();
            int e;
            try {
                e = fase == 1 ? cv.fase1(passi, r) : cv.fase2(passi, r);
            } catch (Throwable t) {
                e = CambioVersione.ERRORE;
                cv.motivo = t.getClass().getSimpleName();
            }
            final int esito = e;
            final String motivo = cv.motivo;
            main.post(() -> afterVersion(it, v, r, fase, esito, motivo, passi));
        });
    }

    private void afterVersion(Item it, VersioniRegole.Versione v, CambioVersione.Richiesta r, int fase, int esito,
                              String motivo, VersionePassi passi) {
        installing = false;
        it.busy = null;
        it.refresh(getPackageManager());
        String da = r.installata == null ? "non installata" : r.installata;
        String fine = esito == CambioVersione.FATTO ? "riuscita" : esito == CambioVersione.SERVE_DISINSTALLARE
                ? "serve disinstallare (Android non permette di tornare indietro con i dati)" : "NON riuscita · " + motivo;
        Diag.line("store.versione", it.id + " " + da + " → " + v.versione + " · fase " + fase + " · " + fine
                + " · con i dati: " + (fase == 1 && esito == CambioVersione.FATTO ? "sì" : "no")
                + (r.launcher ? " · home: " + HomeLauncher.attuale(this) : ""));
        refreshViews();
        if (esito == CambioVersione.SERVE_DISINSTALLARE) {
            confirmUninstallForVersion(it, v, r);
            return;
        }
        if (esito == CambioVersione.FATTO) {
            toast(L.f(R.string.ver_done, v.versione));
        } else if (esito == CambioVersione.ERRORE_HOME_MG) {
            toast(L.s(R.string.ver_home_fail));
        } else if (passi.marciaStato == MarciaRegole.NON_P) {
            toast(L.s(R.string.ver_park_only));
        } else if (passi.marciaStato == MarciaRegole.SCONOSCIUTA) {
            toast(L.s(R.string.ver_park_unknown));
        } else if (passi.apkRifiutato) {
            toast(L.s(R.string.apk_mismatch));
        } else if (r.store && esito == CambioVersione.ERRORE && fase == 1 && r.indietro()) {
            toast(L.s(R.string.ver_store_no));
        } else if (r.launcher && passi.disinstallato) {
            toast(L.s(R.string.ver_failed_mg));
        } else {
            toast(L.f(R.string.ver_failed, v.versione));
        }
        if (esito != CambioVersione.FATTO) LogSend.auto(this, LogSend.INSTALL);
    }

    /** Android non permette di tornare indietro tenendo i dati: conferma chiara prima di disinstallare. */
    void confirmUninstallForVersion(final Item it, final VersioniRegole.Versione v, final CambioVersione.Richiesta r) {
        detail = it;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();
        p.addView(text(L.f(R.string.ver_uninstall_title, v.versione), 21, t.text, true));
        TextView sub = text(L.f(r.launcher ? R.string.ver_launcher_text : R.string.ver_uninstall_text, v.versione), 15,
                t.sub, false);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, dp(10), 0, 0);
        p.addView(sub);
        pendingLine = it.id + " → " + v.versione + " · conferma per disinstallare chiusa senza scegliere";
        p.addView(twoButtons(L.s(R.string.cancel), true, x -> {
            pendingLine = null;
            Diag.line("store.versione", it.id + " → " + v.versione + " · disinstallazione annullata");
            closeOverlay();
        }, L.s(R.string.continue_btn), Theme.DANGER, t.onText, x -> {
            pendingLine = null;
            closeOverlay();
            runVersion(it, v, r, 2);
        }));
        openOverlay(p, 0.5f, -1);
    }

    /** I passi veri del cambio di versione (Android), chiamati da {@link CambioVersione} su un thread di lavoro. */
    private final class VersionePassi implements CambioVersione.Passi {
        final Item it;
        final VersioniRegole.Versione v;
        final CambioVersione.Richiesta r;
        byte[] apk;
        int marciaStato = MarciaRegole.P;
        boolean apkRifiutato, disinstallato;

        VersionePassi(Item it, VersioniRegole.Versione v, CambioVersione.Richiesta r) {
            this.it = it;
            this.v = v;
            this.r = r;
        }

        @Override
        public String marcia() {
            Marcia.Lettura l = Marcia.leggi(StoreActivity.this);
            marciaStato = l.stato;
            return l.stato == MarciaRegole.P ? null : l.dettaglio;
        }

        @Override
        public String scaricaEControlla() {
            if (apk != null) return null;   // gia' scaricato e controllato nella fase 1
            byte[] b;
            try {
                final int[] last = {-1};
                b = api.download(v.file, (done, total) -> {
                    if (total <= 0) return;
                    int pct = (int) Math.min(99, done * 100 / total);
                    if (pct == last[0]) return;
                    last[0] = pct;
                    main.post(() -> setBusy(it, pct + "%"));
                });
            } catch (Api.Fail f) {
                return "scaricamento non riuscito " + Api.code(f);
            } catch (Throwable e) {
                return "scaricamento non riuscito APP-2";
            }
            String bad = Installer.checkApk(b, v.dimensione, v.sha256);
            prefs.edit().putString(Installer.PREF_LAST_CHECK, (bad == null ? "sì · " : "rifiutato APP-3 · ")
                    + it.id + " " + v.versione).apply();
            if (bad != null) {
                apkRifiutato = true;
                return "APK NON uguale al catalogo (APP-3) · " + bad;
            }
            apk = b;
            return null;
        }

        private String installaBloccante(boolean downgrade) {
            final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            final String[] res = {null};
            final boolean[] ok = {false};
            main.post(() -> setBusy(it, L.s(R.string.installing)));
            try {
                Installer.install(StoreActivity.this, it.pkg, apk, downgrade, (o, confirm, msg) -> {
                    if (confirm) return;   // il risultato vero arriva dopo la conferma
                    ok[0] = o;
                    res[0] = msg;
                    done.countDown();
                });
                if (!done.await(180, java.util.concurrent.TimeUnit.SECONDS)) return "TEMPO";
            } catch (Throwable e) {
                return "INST-1 " + e.getClass().getSimpleName();
            }
            return ok[0] ? null : (res[0] == null ? "INST-2" : res[0]);
        }

        @Override
        public int installaConDati() {
            if (r.store) {   // lo Store si sostituisce: il salto va scritto prima (il processo si chiude)
                prefs.edit().putBoolean("relaunch", true).commit();
                if (r.piuNuova != null && VersioniRegole.confronta(r.scelta, r.piuNuova) < 0)
                    Salta.salta(StoreActivity.this, it.pkg, r.piuNuova, it.id, "scelta la versione " + r.scelta);
            }
            String e = installaBloccante(r.indietro());
            if (e == null) return CambioVersione.INST_OK;
            if (r.store) {
                prefs.edit().remove("relaunch").apply();
                Salta.annulla(StoreActivity.this, it.pkg, it.id, "versione " + r.scelta + " non installata");
            }
            log("motivo di Android", installCode(e) + (e.contains("DOWNGRADE") ? " (ritorno indietro non permesso)" : ""));
            return e.contains("DOWNGRADE") ? CambioVersione.INST_RIFIUTATA : CambioVersione.INST_ERRORE;
        }

        @Override
        public String riattivaHomeMg() {
            String line = HomeLauncher.riattivaMg(StoreActivity.this);
            return HomeLauncher.mgAttiva(StoreActivity.this) ? null : line;
        }

        @Override
        public boolean homeMgAttiva() {
            return HomeLauncher.mgAttiva(StoreActivity.this);
        }

        @Override
        public String disinstalla() {
            final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            final boolean[] ok = {false};
            final String[] msg = {null};
            main.post(() -> setBusy(it, L.s(R.string.uninstalling)));
            Installer.uninstall(StoreActivity.this, it.pkg, (o, confirm, m) -> {
                if (confirm) return;
                ok[0] = o;
                msg[0] = m;
                done.countDown();
            });
            try {
                if (!done.await(120, java.util.concurrent.TimeUnit.SECONDS)) return "TEMPO";
            } catch (InterruptedException e) {
                return "interrotta";
            }
            if (ok[0]) disinstallato = true;
            return ok[0] ? null : installCode(msg[0]);
        }

        @Override
        public String installa() {
            String e = installaBloccante(false);
            return e == null ? null : installCode(e);
        }

        @Override
        public String homeLauncher() {
            return HomeLauncher.launcherPredefinito(StoreActivity.this);
        }

        @Override
        public void salta(String versione) {
            Salta.salta(StoreActivity.this, it.pkg, versione, it.id, "scelta la versione " + r.scelta);
        }

        @Override
        public void log(String passo, String esito) {
            Diag.line("store.versione", it.id + " " + (r.installata == null ? "non installata" : r.installata) + " → "
                    + r.scelta + " · " + passo + ": " + esito + (r.launcher ? " · home: " + HomeLauncher.attuale(StoreActivity.this) : ""));
        }
    }

    // ---------------------------------------------------------------- 0.4.0: impostazioni sul modello comune

    private static final int SEC_UPDATES = 0, SEC_LOOK = 1, SEC_SYSTEM = 2;
    /** 0.4.5: pagina della licenza, dentro Sistema (nel menu resta evidenziato Sistema). */
    private static final int SEC_LICENSE = 3;
    /** Sezione aperta nelle impostazioni (resta la stessa riaprendole). */
    private int settingsSection = SEC_UPDATES;
    /** Impostazioni aperte (per ridisegnarle dopo un cambio di lingua o tema). */
    private boolean settingsOpen;

    /**
     * Impostazioni come nel launcher: a sinistra il menu con le sezioni (nome + una riga di spiegazione) e la versione
     * in fondo; a destra le voci in riquadri, interruttori a destra, scelte come bottoni; X per chiudere nello stesso
     * punto della schermata principale; Disinstalla in rosso in fondo a Sistema. Tutto dentro 1920×720.
     */
    private void showSettings() {
        detail = null;
        settingsOpen = true;
        overlay.removeAllViews();
        float s = designScale();
        int xEdge = Math.round(EDGE_PX * s);

        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(t.bg);
        screen.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setBackground(rounded(t.panel, 28));
        card.setClipToOutline(true);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -1);
        clp.setMargins(dp(20), dp(20), dp(20), dp(20));
        screen.addView(card, clp);

        // menu delle sezioni
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackgroundColor(t.menu);
        menu.setPadding(dp(24), dp(24), dp(24), dp(20));
        TextView title = text(L.s(R.string.settings), 30, t.text, true);
        title.setPadding(dp(12), 0, dp(12), dp(18));
        menu.addView(title);
        int[] icons = {R.drawable.ic_download, R.drawable.ic_palette, R.drawable.ic_gear};
        int[] names = {R.string.sec_updates, R.string.sec_look, R.string.sec_system};
        int[] subs = {R.string.sec_updates_sub, R.string.sec_look_sub, R.string.sec_system_sub};
        LinearLayout items = new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            boolean on = i == settingsSection || (settingsSection == SEC_LICENSE && i == SEC_SYSTEM);
            FrameLayout item = new FrameLayout(this);
            item.setBackground(pressable(on ? t.chip : t.menu, 20));
            item.setContentDescription(L.s(names[i]));
            item.setOnClickListener(v -> {
                if (settingsSection == idx) return;
                settingsSection = idx;
                Diag.line("store.impostazioni", "sezione " + idx);
                showSettings();
            });
            if (on) {
                View bar = new View(this);
                bar.setBackground(rounded(t.text, 3));
                item.addView(bar, new FrameLayout.LayoutParams(dp(5), dp(56), Gravity.CENTER_VERTICAL | Gravity.START));
            }
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(20), 0, dp(20), 0);
            FrameLayout box = new FrameLayout(this);
            box.setBackground(rounded(on ? t.text : t.chip, 14));
            ImageView ic = new ImageView(this);
            ic.setImageResource(icons[i]);
            ic.setColorFilter(on ? t.panel : t.text, PorterDuff.Mode.SRC_IN);
            box.addView(ic, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
            r.addView(box, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(oneLine(text(L.s(names[i]), 23, t.text, on)));
            TextView st = oneLine(text(L.s(subs[i]), 15, t.sub, false));
            st.setPadding(0, dp(3), 0, 0);
            tx.addView(st);
            LinearLayout.LayoutParams txp = new LinearLayout.LayoutParams(0, -2, 1);
            txp.leftMargin = dp(16);
            r.addView(tx, txp);
            item.addView(r, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, dp(96));
            ip.bottomMargin = dp(8);
            items.addView(item, ip);
        }
        menu.addView(items, new LinearLayout.LayoutParams(-1, 0, 1));
        // versione in fondo al menu
        LinearLayout ver = new LinearLayout(this);
        ver.setGravity(Gravity.CENTER_VERTICAL);
        ver.setPadding(dp(18), dp(14), dp(14), dp(14));
        ver.setMinimumHeight(dp(70));
        ver.setBackground(rounded(t.chip, 20));
        ImageView vi = new ImageView(this);
        vi.setImageResource(R.drawable.ic_check);
        vi.setColorFilter(t.ok, PorterDuff.Mode.SRC_IN);
        ver.addView(vi, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout vt = new LinearLayout(this);
        vt.setOrientation(LinearLayout.VERTICAL);
        vt.addView(oneLine(text("MG4 Store " + BuildInfo.VERSION, 18, t.text, true)));
        TextView vs = oneLine(text(fw.isEmpty() ? L.s(R.string.unknown_fw) : fw, 14, t.sub, false));
        vs.setPadding(0, dp(4), 0, 0);
        vt.addView(vs);
        LinearLayout.LayoutParams vtp = new LinearLayout.LayoutParams(0, -2, 1);
        vtp.leftMargin = dp(14);
        ver.addView(vt, vtp);
        LinearLayout.LayoutParams verp = new LinearLayout.LayoutParams(-1, -2);
        verp.topMargin = dp(8);
        menu.addView(ver, verp);
        card.addView(menu, new LinearLayout.LayoutParams(dp(440), -1));
        View sep = new View(this);
        sep.setBackgroundColor(t.track);
        card.addView(sep, new LinearLayout.LayoutParams(dp(1), -1));

        // contenuto della sezione: titolo (a sinistra della X) e riquadri che scorrono
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(44), dp(34), dp(44), 0);
        // 0.4.5 regola comune: intestazione con il titolo e, a destra del titolo, la X piccola (cerchio 64)
        LinearLayout headRow = new LinearLayout(this);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView head = oneLine(text(L.s(settingsSection == SEC_LICENSE ? R.string.license_label : names[settingsSection]),
                28, t.text, true));
        headRow.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        FrameLayout settingsClose = smallClose(v -> {
            if (settingsSection == SEC_LICENSE) {   // dalla licenza si torna a Sistema
                settingsSection = SEC_SYSTEM;
                showSettings();
            } else closeOverlay();
        });
        headRow.addView(settingsClose);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Math.max(0, xEdge - dp(20) - dp(34));
        content.addView(headRow, hp);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(0, dp(18), 0, dp(30));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        card.addView(content, new LinearLayout.LayoutParams(0, -1, 1));

        checkBox = null;
        if (settingsSection == SEC_LICENSE) {
            licenseContent(col);
        } else if (settingsSection == SEC_UPDATES) {
            LinearLayout c1 = settingsCard();
            c1.addView(settingsRow(L.s(R.string.data_ask), L.s(R.string.data_ask_sub),
                    toggle(prefs.getBoolean("data_ask", true), on -> {
                        prefs.edit().putBoolean("data_ask", on).apply();
                        Diag.line("aggiornamento.rete", "chiedi con i dati: " + (on ? "acceso" : "spento") + " a mano");
                    }), true));
            col.addView(c1, new LinearLayout.LayoutParams(-1, -2));
        } else if (settingsSection == SEC_LOOK) {
            col.addView(settingsLabel(L.s(R.string.theme)));
            LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(-1, -2);
            trp.topMargin = dp(12);
            if (t.fonte == TemaRegole.LAUNCHER) {
                // 0.4.8 tema dal launcher: la scelta si nasconde (resta salvata) e al suo posto c'e' una riga sola
                LinearLayout c0 = settingsCard();
                c0.addView(settingsRow(L.s(R.string.theme_launcher), null, null, true));
                c0.setTag("tema-dal-launcher");
                col.addView(c0, trp);
            } else {
                String th = prefs.getString("theme", Theme.AUTO);
                String[][] themes = {{Theme.AUTO, L.s(R.string.theme_auto)}, {Theme.DAY, L.s(R.string.theme_day)},
                        {Theme.NIGHT, L.s(R.string.theme_night)}};
                LinearLayout tr = new LinearLayout(this);
                for (final String[] o : themes) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(60));
                    lp.rightMargin = dp(10);
                    tr.addView(choice(o[1], o[0].equals(th), v -> {
                        prefs.edit().putString("theme", o[0]).apply();
                        Diag.line("store.tema", "scelta " + o[0]);
                        build();
                        themeLog("scelta nello Store", 0);
                        showSettings();
                    }), lp);
                }
                col.addView(tr, trp);
            }
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-2, -2);
            lp2.topMargin = dp(30);
            col.addView(settingsLabel(L.s(R.string.language)), lp2);
            String lang = prefs.getString("lang", L.AUTO);
            GridLayout lg = new GridLayout(this);
            lg.setColumnCount(5);
            List<String[]> langs = new ArrayList<>();
            langs.add(new String[]{L.AUTO, L.s(R.string.lang_auto)});
            for (int i = 0; i < L.CODES.length; i++) langs.add(new String[]{L.CODES[i], L.NAMES[i]});
            for (final String[] o : langs) {
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
                lp.width = 0;
                lp.height = dp(60);
                lp.setMargins(0, dp(5), dp(10), dp(5));
                lg.addView(choice(o[1], o[0].equals(lang), v -> {
                    prefs.edit().putString("lang", o[0]).apply();
                    L.init(this, o[0]);
                    build();
                    showSettings();
                }), lp);
            }
            LinearLayout.LayoutParams lgp = new LinearLayout.LayoutParams(-1, -2);
            lgp.topMargin = dp(7);
            col.addView(lg, lgp);
        } else {
            officinaCard(col);   // 0.4.6: modalita' officina per tutte le app
            LinearLayout c1 = settingsCard();
            c1.addView(settingsRow(L.s(R.string.log_auto), L.s(R.string.log_auto_sub),
                    toggle(LogSend.autoEnabled(this), on -> {
                        prefs.edit().putBoolean("send_logs", on).apply();
                        Diag.line("log.invio", "automatico " + (on ? "acceso" : "spento") + " a mano");
                        if (!on) LogSend.clearQueue(this);
                    }), false));
            c1.addView(settingsRow(L.s(R.string.send_log), L.s(R.string.send_log_sub),
                    rowButton(L.s(R.string.send_log), t.panel, t.text, v -> sendLog()), false));
            LinearLayout checkRow = settingsRow(L.s(R.string.check_run), L.s(R.string.check_sub),
                    rowButton(L.s(R.string.check_run), t.panel, t.text, v -> runChecks(false)), true);
            c1.addView(checkRow);
            checkBox = new LinearLayout(this);
            checkBox.setOrientation(LinearLayout.VERTICAL);
            checkBox.setPadding(dp(28), 0, dp(28), dp(14));
            c1.addView(checkBox);
            LinearLayout.LayoutParams c1p = new LinearLayout.LayoutParams(-1, -2);
            c1p.topMargin = dp(20);
            col.addView(c1, c1p);
            // 0.4.5: Licenza (GNU GPL-3.0 o successive), sopra Disinstalla
            LinearLayout cl = settingsCard();
            cl.addView(settingsRow(L.s(R.string.license_label), L.s(R.string.license_sub),
                    rowButton(L.s(R.string.license_label), t.panel, t.text, v -> {
                        Diag.line("store.impostazioni", "licenza aperta");
                        settingsSection = SEC_LICENSE;
                        showSettings();
                    }), true));
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(-1, -2);
            clp2.topMargin = dp(20);
            col.addView(cl, clp2);
            // Disinstalla in rosso, in fondo a Sistema
            LinearLayout c2 = settingsCard();
            c2.addView(settingsRow(L.s(R.string.uninstall_store), L.s(R.string.uninstall_store_sub),
                    rowButton(L.s(R.string.uninstall), Theme.DANGER, 0xFFFFFFFF, v -> askUninstallSelf()), true));
            LinearLayout.LayoutParams c2p = new LinearLayout.LayoutParams(-1, -2);
            c2p.topMargin = dp(20);
            col.addView(c2, c2p);
        }

        overlay.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        overlay.setVisibility(View.VISIBLE);
        showChecks();   // dopo l'aggancio alla finestra
    }

    /**
     * 0.4.5 regola comune: pagina Licenza (senza internet). Copyright, software libero GNU GPL-3.0 o successive,
     * nessuna garanzia, indirizzo del codice sorgente (solo testo), tasto per il testo completo (assets/LICENSE,
     * in inglese come l'originale) e parti di terzi.
     */
    private void licenseContent(LinearLayout col) {
        LinearLayout c = settingsCard();
        c.setPadding(dp(28), dp(24), dp(28), dp(24));
        c.addView(text(L.f(R.string.license_copyright, L.s(R.string.app_name)), 19, t.text, true));
        TextView free = text(L.s(R.string.license_free), 16, t.sub, false);
        free.setLineSpacing(0, 1.25f);
        free.setPadding(0, dp(12), 0, 0);
        c.addView(free);
        TextView nw = text(L.s(R.string.license_nowarranty), 16, t.sub, false);
        nw.setPadding(0, dp(8), 0, 0);
        c.addView(nw);
        TextView src = text(L.s(R.string.source_label) + ": " + Licenza.SOURCE, 16, t.text, false);
        src.setPadding(0, dp(12), 0, 0);
        c.addView(src);
        TextView read = rowButton(L.s(R.string.license_read), t.panel, t.text, v -> showLicenseText());
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, dp(60));
        rp.topMargin = dp(18);
        c.addView(read, rp);
        col.addView(c, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(26);
        col.addView(settingsLabel(L.s(R.string.license_third_head)), lp);
        LinearLayout c3 = settingsCard();
        c3.setPadding(dp(28), dp(20), dp(28), dp(20));
        TextView tp = text(L.s(R.string.license_no_third), 16, t.sub, false);
        tp.setLineSpacing(0, 1.25f);
        c3.addView(tp);
        TextView mk = text(L.s(R.string.license_marks), 16, t.sub, false);
        mk.setPadding(0, dp(8), 0, 0);
        c3.addView(mk);
        LinearLayout.LayoutParams c3p = new LinearLayout.LayoutParams(-1, -2);
        c3p.topMargin = dp(12);
        col.addView(c3, c3p);
    }

    /** 0.4.5: testo completo della licenza (assets/LICENSE), schermata scorrevole con la X piccola. */
    private void showLicenseText() {
        String txt = Licenza.read(this);
        Diag.line("store.licenza", "testo completo " + (txt.isEmpty() ? "NON leggibile" : "aperto · " + txt.length() + " caratteri"));
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(t.bg);
        screen.setClickable(true);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(t.panel, 28));
        card.setPadding(dp(44), dp(24), dp(36), 0);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -1);
        clp.setMargins(dp(20), dp(20), dp(20), dp(20));
        screen.addView(card, clp);
        LinearLayout headRow = new LinearLayout(this);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        headRow.addView(oneLine(text("GNU General Public License v3", 26, t.text, true)), new LinearLayout.LayoutParams(0, -2, 1));
        headRow.addView(smallClose(v -> showSettings()));
        card.addView(headRow);
        ScrollView sv = new ScrollView(this);
        sv.setPadding(0, dp(14), 0, dp(24));
        sv.setClipToPadding(false);
        TextView body = text(txt.isEmpty() ? Licenza.SPDX : txt, 15, t.sub, false);
        body.setTypeface(Typeface.MONOSPACE);
        body.setLineSpacing(0, 1.15f);
        sv.addView(body);
        card.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        overlay.removeAllViews();
        overlay.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        overlay.setVisibility(View.VISIBLE);
    }

    private LinearLayout settingsCard() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(rounded(t.chip, 22));
        l.setClipToOutline(true);
        return l;
    }

    private TextView settingsLabel(String s) {
        TextView tv = text(s.toUpperCase(Locale.getDefault()), 15, t.sub, true);
        tv.setLetterSpacing(0.08f);
        return tv;
    }

    /** Riga: titolo + spiegazione a sinistra, comando a destra; separatore sotto se non e' l'ultima. */
    private LinearLayout settingsRow(String title, String sub, View right, boolean last) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(96));
        r.setPadding(dp(28), dp(14), dp(28), dp(14));
        if (!last) {
            android.graphics.drawable.LayerDrawable bg = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{new android.graphics.drawable.ColorDrawable(t.track),
                            new android.graphics.drawable.ColorDrawable(t.chip)});
            bg.setLayerInset(1, 0, 0, 0, dp(1));
            r.setBackground(bg);
        }
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(title, 22, t.text, false));
        if (sub != null && !sub.isEmpty()) {   // 0.4.8: riga senza sottotitolo (tema dal launcher)
            TextView st = text(sub, 16, t.sub, false);
            st.setLineSpacing(0, 1.15f);
            st.setPadding(0, dp(6), 0, 0);
            tx.addView(st);
        }
        LinearLayout.LayoutParams txp = new LinearLayout.LayoutParams(0, -2, 1);
        txp.rightMargin = dp(20);
        r.addView(tx, txp);
        if (right != null) r.addView(right);
        return r;
    }

    private TextView rowButton(String label, int bg, int fg, View.OnClickListener l) {
        TextView b = text(label, 18, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);   // 0.4.5: come setSingleLine, ma disegnato anche negli screenshot Robolectric
        b.setPadding(dp(26), 0, dp(26), 0);
        b.setBackground(pressable(bg, 16));
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(60)));
        return b;
    }

    /** Scelta a bottoni (tema, lingua): selezionata = colori invertiti, come nel launcher. */
    private TextView choice(String label, boolean on, View.OnClickListener l) {
        TextView b = text(label, 18, on ? t.panel : t.text, true);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);   // 0.4.6: come setSingleLine, ma disegnato anche negli screenshot Robolectric
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setBackground(on ? rounded(t.text, 16) : pressable(t.chip, 16));
        b.setOnClickListener(l);
        return b;
    }

    private TextView oneLine(TextView v) {
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    private interface OnToggle {
        void changed(boolean on);
    }

    private View toggle(boolean on, OnToggle l) {
        Toggle tg = new Toggle(this, on, l);
        tg.setLayoutParams(new LinearLayout.LayoutParams(dp(76), dp(44)));
        return tg;
    }

    /** Interruttore disegnato come nel launcher: acceso = colore del testo, spento = binario. */
    private final class Toggle extends View {
        private boolean on;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();

        Toggle(Context c, boolean on, OnToggle l) {
            super(c);
            this.on = on;
            setClickable(true);
            setOnClickListener(v -> {
                this.on = !this.on;
                invalidate();
                l.changed(this.on);
            });
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight(), pad = h * 4f / 44f, d = h - 2 * pad;
            r.set(0, 0, w, h);
            p.setColor(on ? t.text : t.track);
            cv.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(on ? t.panel : t.sub);
            cv.drawCircle(on ? w - pad - d / 2 : pad + d / 2, h / 2, d / 2, p);
        }
    }

    // ---------------------------------------------------------------- 0.4.6: modalita' officina per tutte le app

    /** Scelta in giorni nel riquadro dell'officina comune (come il launcher: 1, 3 o 7, predefinita 3). */
    private int officinaDays = 3;

    /** 0.4.8: «Attiva fino al <giorno> alle <ora>» nella lingua dello Store (in italiano «all'1/8/11»). */
    private String officinaUntil(long fine) {
        String lang = L.resolve(prefs.getString("lang", L.AUTO));
        String s = L.f(R.string.officina_until, Officina.giornoTesto(fine, lang), Officina.oraTesto(fine));
        return "it".equals(lang) ? OfficinaRegole.elisione(s) : s;
    }

    /**
     * Riquadro «Modalità officina (tutte le app MG4)» in Impostazioni → Sistema (0.4.8, regola officina comune, uguale in
     * tutte le app). Spenta: riga di spiegazione, scelta 1/3/7 giorni e Attiva (con conferma). Attiva: «Attiva fino al
     * <giorno> alle <ora>», chi l'ha accesa e Termina. Senza il permesso di scrivere la chiave solo lo stato, mai un errore
     * in rosso. Sotto, le app MG4 installate e se seguono l'officina comune.
     */
    private void officinaCard(LinearLayout col) {
        LinearLayout c = settingsCard();
        c.setTag("officina");
        String title = L.s(R.string.officina_all);
        boolean perm = Officina.puoScrivere(this);
        if (Officina.attiva(this)) {
            String sub = officinaUntil(Officina.fine(this));
            String chi = Officina.daNome(this);
            if (!chi.isEmpty()) sub += "\n" + L.f(R.string.officina_by, chi);
            c.addView(settingsRow(title, sub, perm ? rowButton(L.s(R.string.officina_end), t.panel, t.text, v -> {
                if (!Officina.termina(this)) toast(L.s(R.string.officina_no_perm));
                showSettings();
            }) : null, false));
        } else if (!perm) {
            c.addView(settingsRow(title, L.s(R.string.officina_off) + "\n" + L.s(R.string.officina_no_perm), null, false));
        } else {
            LinearLayout r = settingsRow(title, L.s(R.string.officina_all_sub), null, true);
            c.addView(r);
            LinearLayout ch = new LinearLayout(this);
            ch.setGravity(Gravity.CENTER_VERTICAL);
            ch.setPadding(dp(28), 0, dp(28), dp(20));
            int[] names = {R.string.officina_1d, R.string.officina_3d, R.string.officina_7d};
            for (int i = 0; i < OfficinaRegole.GIORNI.length; i++) {
                final int d = OfficinaRegole.GIORNI[i];
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(60));
                lp.rightMargin = dp(10);
                TextView b = choice(L.s(names[i]), officinaDays == d, v -> {
                    officinaDays = d;
                    showSettings();
                });
                if (officinaDays != d) b.setBackground(pressable(t.panel, 16));   // sul fondo chip del riquadro
                ch.addView(b, lp);
            }
            ch.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            TextView go = rowButton(L.s(R.string.officina_activate), t.text, t.panel, v -> confirmOfficina(officinaDays));
            ch.addView(go);
            LinearLayout sepBox = new LinearLayout(this);   // riga sottile sotto le scelte, come tra le voci
            sepBox.setOrientation(LinearLayout.VERTICAL);
            sepBox.addView(ch);
            View line = new View(this);
            line.setBackgroundColor(t.track);
            sepBox.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
            c.addView(sepBox);
        }
        // elenco delle app MG4 installate e se seguono l'officina comune
        List<Officina.App> apps = Officina.app(this, Officina.pacchettiDiErnesto(items));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(28), dp(16), dp(28), dp(18));
        list.addView(text(L.s(R.string.officina_apps), 16, t.sub, true));
        if (apps.isEmpty()) {
            TextView none = text(L.s(R.string.officina_no_apps), 16, t.sub, false);
            none.setPadding(0, dp(10), 0, 0);
            list.addView(none);
        }
        for (Officina.App a : apps) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(10), 0, 0);
            TextView n = oneLine(text(a.name, 18, t.text, false));
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            View dot = new View(this);
            dot.setBackground(rounded(a.segue ? t.ok : t.sub, 4));
            LinearLayout.LayoutParams dp8 = new LinearLayout.LayoutParams(dp(8), dp(8));
            dp8.rightMargin = dp(10);
            r.addView(dot, dp8);
            r.addView(oneLine(text(L.s(a.segue ? R.string.officina_follows : R.string.officina_not_yet), 16,
                    a.segue ? t.text : t.sub, false)));
            list.addView(r);
        }
        c.addView(list);
        col.addView(c, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Conferma prima di attivare (modello Confirm del launcher): elenco breve di cosa succede e fino a quando. */
    private void confirmOfficina(final int days) {
        settingsOpen = false;
        overlay.removeAllViews();
        long until = OfficinaRegole.fineDopo(System.currentTimeMillis(), days);
        LinearLayout p = sheet();
        p.addView(text(L.s(R.string.officina_confirm_title), 21, t.text, true));
        int[] what = {R.string.officina_what_1, R.string.officina_what_2, R.string.officina_what_3};
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(6), 0, 0);
        String[] lines = new String[what.length + 1];
        for (int i = 0; i < what.length; i++) lines[i] = L.s(what[i]);
        lines[what.length] = officinaUntil(until) + ". " + L.s(R.string.officina_what_end);
        for (String ln : lines) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.TOP);
            View dot = new View(this);
            dot.setBackground(rounded(t.sub, 3));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(6), dp(6));
            dl.topMargin = dp(9);
            dl.rightMargin = dp(12);
            r.addView(dot, dl);
            TextView tv = text(ln, 15, t.sub, false);
            tv.setLineSpacing(0, 1.2f);
            r.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = dp(8);
            list.addView(r, rl);
        }
        p.addView(list);
        p.addView(twoButtons(L.s(R.string.cancel), true, v -> showSettings(),
                L.s(R.string.officina_activate), t.chip, t.text, v -> {
                    if (!Officina.attiva(this, days)) toast(L.s(R.string.officina_no_perm));
                    UpdateJob.clear(this);
                    showSettings();
                }));
        openOverlay(p, 0.5f, -1);
    }

    /**
     * 0.4.8: striscia sopra la griglia durante l'officina comune, al posto di «Aggiorna tutto»: fino a quando, chi l'ha
     * accesa e che lo Store non installa e non propone niente; Termina se lo Store puo' scrivere la chiave.
     */
    private View officinaBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(12), dp(12));
        bar.setBackground(rounded(t.panel, 18));
        bar.setTag("officina-striscia");
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_info);
        iv.setColorFilter(t.text, PorterDuff.Mode.SRC_IN);
        bar.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(14), 0, dp(14), 0);
        String head = L.s(R.string.officina_all) + " · " + officinaUntil(Officina.fine(this));
        tx.addView(text(head, 16, t.text, true));
        String chi = Officina.daNome(this);
        TextView l2 = text(L.s(R.string.officina_store_paused) + (chi.isEmpty() ? "" : " " + L.f(R.string.officina_by, chi)
                + "."), 13, t.sub, false);
        l2.setPadding(0, dp(4), 0, 0);
        l2.setMaxLines(2);
        l2.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(l2);
        bar.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        if (Officina.puoScrivere(this)) {
            TextView b = text(L.s(R.string.officina_end), 15, t.onText, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(22), 0, dp(22), 0);
            b.setBackground(pressable(t.text, 12));
            b.setOnClickListener(v -> {
                if (!Officina.termina(this)) toast(L.s(R.string.officina_no_perm));
                showBody();
            });
            bar.addView(b, new LinearLayout.LayoutParams(-2, dp(44)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        bar.setLayoutParams(lp);
        return bar;
    }

    /** 0.4.8: in officina lo Store non installa: true (e un messaggio breve) se l'azione va fermata. */
    private boolean blockedByOfficina(String what) {
        if (!Officina.attiva(this)) return false;
        Diag.line("officina.stato", "Store: fermato «" + what + "» (officina attiva)");
        toast(L.s(R.string.officina_blocked));
        return true;
    }

    // ---------------------------------------------------------------- 0.4.6: finestra delle novita'

    /** Finestra delle novita' aperta (sopra tutto), oppure null; titolo e voci per ridisegnarla dopo un cambio di tema. */
    private FrameLayout newsView;
    private String newsTitle;
    private String[] newsItems;
    /** Ultimo motivo di rinvio scritto nel log (per non ripeterlo a ogni tentativo). */
    private String newsLastWait = "";

    /** Voci delle novita' per versione (2-5, brevi, nella lingua dello Store); vuoto = nessuna finestra. */
    static int[] newsFor(String version) {
        if ("0.4.6".equals(version)) return new int[]{R.string.news_046_1, R.string.news_046_2, R.string.news_046_3};
        if ("0.4.7".equals(version)) return new int[]{R.string.news_047_1, R.string.news_047_2};
        if ("0.4.8".equals(version)) return new int[]{R.string.news_048_1, R.string.news_048_2};
        return new int[0];
    }

    /**
     * Finestra delle novita' (regola comune, modello Confirm.notice() del launcher): solo la prima volta che lo Store
     * si apre dopo un aggiornamento, una volta per versione; mai sopra una chiamata, un'altra finestra (telecamera,
     * conferme) o durante l'officina comune: si rimanda al prossimo tentativo.
     */
    private void maybeShowNews(String when) {
        if (isFinishing() || newsView != null || root == null) return;
        int seen = prefs.getInt("novita_vista", 0);
        boolean updated = false;
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            updated = pi.lastUpdateTime > pi.firstInstallTime;
        } catch (Throwable ignored) {
        }
        int[] ids = newsFor(BuildInfo.VERSION);
        String wait = newsWaitReason();
        int d = NovitaRegole.decidi(BuildInfo.CODE, seen, updated, wait);
        if (d == NovitaRegole.GIA_VISTA) return;
        if (d == NovitaRegole.PRIMA_INSTALLAZIONE || ids.length == 0) {
            prefs.edit().putInt("novita_vista", BuildInfo.CODE).putString("novita_stato",
                    ids.length == 0 ? "nessuna novità per questa versione" : "prima installazione: non mostrata").apply();
            return;
        }
        if (d == NovitaRegole.RIMANDA) {
            if (!wait.equals(newsLastWait)) {
                newsLastWait = wait;
                Diag.line("store.novita", "rimandata · " + wait);
                prefs.edit().putString("novita_stato", "rimandata (" + wait + ")").apply();
            }
            return;
        }
        String lang = L.resolve(prefs.getString("lang", L.AUTO));
        String[] items = new String[ids.length];
        for (int i = 0; i < ids.length; i++) items[i] = L.s(ids[i]);
        showNews(L.f(R.string.news_title, BuildInfo.VERSION), items);
        String st = "mostrata · " + lang + " · " + ids.length + " voci · " + when;
        Diag.line("store.novita", st);
        prefs.edit().putInt("novita_vista", BuildInfo.CODE).putString("novita_stato", st).apply();
    }

    /** "" se le novita' si possono mostrare adesso, altrimenti il motivo del rinvio. */
    private String newsWaitReason() {
        try {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
            int m = am == null ? 0 : am.getMode();
            if (m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION
                    || m == android.media.AudioManager.MODE_RINGTONE) return "chiamata";
        } catch (Throwable ignored) {
        }
        if (!hasWindowFocus()) return "lo Store non e' davanti (telecamera o un'altra app)";
        if (overlay != null && overlay.getVisibility() == View.VISIBLE) return "un'altra finestra dello Store e' aperta";
        if (Officina.attiva(this)) return "officina comune attiva";
        return "";
    }

    /**
     * Riquadro delle novita': schermo scurito (nero 40% di giorno, 70% di notte, tocchi dietro bloccati), riquadro
     * largo 1000 al centro (fondo panel, angoli 28, margini 44/36/30), titolo 32 text, elenco con punti tondi da 8,
     * testo 20 text, interlinea 1,1, 12 tra le voci, che scorre se e' lungo; un solo tasto OK in basso a destra (alto 60).
     */
    void showNews(String title, String[] items) {
        newsTitle = title;
        newsItems = items;
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(t.day ? 0x66000000 : 0xB3000000);
        dim.setClickable(true);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(t.panel, 28));
        card.setPadding(dp(44), dp(36), dp(44), dp(30));
        card.setClickable(true);
        card.addView(text(title, 32, t.text, true));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String it : items) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.TOP);
            View dot = new View(this);
            dot.setBackground(rounded(t.text, 4));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(8), dp(8));
            dl.topMargin = dp(10);
            dl.rightMargin = dp(16);
            r.addView(dot, dl);
            TextView tv = text(it, 20, t.text, false);
            tv.setLineSpacing(0, 1.1f);
            r.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = dp(12);
            list.addView(r, rl);
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(-1, -2);
        svp.topMargin = dp(12);
        card.addView(sv, svp);
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        TextView ok = text(L.s(R.string.ok), 20, t.panel, true);
        ok.setGravity(Gravity.CENTER);
        ok.setMaxLines(1);
        ok.setPadding(dp(28), 0, dp(28), 0);
        ok.setBackground(pressable(t.text, 16));
        ok.setOnClickListener(v -> closeNews());
        btns.addView(ok, new LinearLayout.LayoutParams(-2, dp(60)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(26);
        card.addView(btns, bp);
        // altezza secondo il contenuto, ma mai oltre lo schermo (almeno 30 sopra e sotto): l'elenco scorre dentro
        NewsFrame fit = new NewsFrame(this, card, dp(30));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(1000), -2, Gravity.CENTER);
        lp.topMargin = dp(30);
        lp.bottomMargin = dp(30);
        dim.addView(fit, lp);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        newsView = dim;
    }

    private void closeNews() {
        if (newsView != null && newsView.getParent() != null) ((ViewGroup) newsView.getParent()).removeView(newsView);
        newsView = null;
    }

    /** Contenitore che lascia al riquadro la sua altezza naturale, ma al massimo lo schermo meno i margini. */
    private static final class NewsFrame extends FrameLayout {
        private final int margin;

        NewsFrame(Context c, View card, int margin) {
            super(c);
            this.margin = margin;
            addView(card, new FrameLayout.LayoutParams(-1, -2));
        }

        @Override
        protected void onMeasure(int w, int h) {
            int max = getResources().getDisplayMetrics().heightPixels - 2 * margin;
            LinearLayout card = (LinearLayout) getChildAt(0);
            View sv = card.getChildAt(1);   // elenco che scorre
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) sv.getLayoutParams();
            // prima l'altezza naturale (elenco intero)
            p.height = -2;
            p.weight = 0;
            card.measure(w, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (card.getMeasuredHeight() > max) {   // troppo alto: l'elenco prende lo spazio che resta e scorre
                p.height = 0;
                p.weight = 1;
                card.measure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(card.getMeasuredWidth(), card.getMeasuredHeight());
        }
    }

    /** Disinstallare lo Store stesso (in fondo a Sistema), con conferma. Le app installate restano. */
    private void askUninstallSelf() {
        if (installing) return;
        settingsOpen = false;
        overlay.removeAllViews();
        LinearLayout p = sheet();
        p.addView(text(L.f(R.string.uninstall_confirm, L.s(R.string.app_name)), 21, t.text, true));
        TextView sub = text(L.s(R.string.uninstall_store_sub), 15, t.sub, false);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, dp(10), 0, 0);
        p.addView(sub);
        p.addView(twoButtons(L.s(R.string.cancel), true, v -> showSettings(),
                L.s(R.string.uninstall), Theme.DANGER, 0xFFFFFFFF, v -> {
                    closeOverlay();
                    Diag.line("store.disinstalla", "store · richiesta dalle impostazioni");
                    installing = true;
                    // se la conferma di Android viene annullata non arriva nessun risultato: dopo 90 s si sblocca
                    main.postDelayed(() -> installing = false, 90_000);
                    Installer.uninstall(this, getPackageName(), (ok, confirm, msg) -> main.post(() -> {
                        if (confirm) {
                            toast(L.s(R.string.confirm_needed));
                            return;
                        }
                        installing = false;
                        Diag.line("store.disinstalla", "store · NON riuscita · " + installCode(msg));
                        toast(L.s(R.string.uninstall_failed) + " · " + installCode(msg));
                    }));
                }));
        openOverlay(p, 0.45f, -1);
    }

    /**
     * Due pulsanti affiancati per le finestre di conferma. Il primo (di solito "Annulla") e' evidenziato se
     * firstMain e' true; il secondo ha i colori dati.
     */
    private View twoButtons(String a, boolean firstMain, View.OnClickListener la, String b, int bBg, int bFg,
                            View.OnClickListener lb) {
        LinearLayout row = new LinearLayout(this);
        TextView no = text(a, 15, firstMain ? t.onText : t.text, true);
        no.setGravity(Gravity.CENTER);
        no.setBackground(pressable(firstMain ? t.text : t.chip, 12));
        no.setOnClickListener(la);
        row.addView(no, new LinearLayout.LayoutParams(0, dp(52), 1));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        TextView yes = text(b, 15, bFg, true);
        yes.setGravity(Gravity.CENTER);
        yes.setMaxLines(1);   // 0.4.7: come setSingleLine, ma disegnato anche negli screenshot Robolectric
        yes.setEllipsize(TextUtils.TruncateAt.END);
        yes.setPadding(dp(10), 0, dp(10), 0);
        yes.setBackground(pressable(bBg, 12));
        yes.setOnClickListener(lb);
        row.addView(yes, new LinearLayout.LayoutParams(0, dp(52), 1));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(24);
        row.setLayoutParams(rp);
        return row;
    }

    // ---------------------------------------------------------------- 0.4.0: ALPHA e connessione dati

    /** Finestra ALPHA o dati aperta: riga di log se si chiude senza scegliere (indietro o tocco fuori). */
    private String pendingLine;

    private static String alphaKey(Item it) {
        return "alpha_ok_" + it.id;
    }

    /**
     * Conferma per le app ALPHA: sempre alla prima installazione; per un'app gia' installata (passata ad ALPHA) al
     * primo aggiornamento; poi la scelta si ricorda per l'app e si dimentica se l'app viene disinstallata.
     */
    private void confirmAlpha(final Item it, final Runnable go) {
        if (!it.alpha || (it.state == Item.UPDATE && prefs.getBoolean(alphaKey(it), false))) {
            go.run();
            return;
        }
        Diag.line("store.alpha", it.id + " · mostrata");
        detail = null;
        settingsOpen = false;
        overlay.removeAllViews();
        pendingLine = "store.alpha|" + it.id + " · annullata";
        LinearLayout p = sheet();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("ALPHA", 13, Theme.WARM));
        TextView tt = text(L.s(R.string.alpha_title), 21, t.text, true);
        tt.setPadding(dp(12), 0, 0, 0);
        head.addView(tt);
        p.addView(head);
        TextView name = text(it.name + " " + it.version, 15, t.text, true);
        name.setPadding(0, dp(12), 0, 0);
        p.addView(name);
        p.addView(alphaWarning());
        TextView sub = text(L.s(R.string.alpha_text), 15, t.sub, false);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, dp(12), 0, 0);
        p.addView(sub);
        p.addView(twoButtons(L.s(R.string.cancel), true, v -> closeOverlay(),
                L.s(R.string.alpha_accept), t.chip, t.text, v -> {
                    pendingLine = null;
                    Diag.line("store.alpha", it.id + " · accettata");
                    prefs.edit().putBoolean(alphaKey(it), true).apply();
                    closeOverlay();
                    go.run();
                }));
        openOverlay(p, 0.5f, -1);
    }

    /**
     * 0.4.3: riquadro con il triangolo giallo (Avviso) e la frase "app ancora in sviluppo, puo' essere pericolosa".
     * Bordo e fondo nel giallo BETA della palette (fondo al 10%), testi nei colori del tema.
     */
    private View alphaWarning() {
        return warningBox(L.s(R.string.alpha_warn_title), L.s(R.string.alpha_warn_text));
    }

    /** Riquadro giallo con il triangolo (0.4.3), usato anche per l'avvertenza delle app di altri autori (0.4.5). */
    private View warningBox(String title, String body) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = rounded((Theme.BETA & 0x00FFFFFF) | 0x1A000000, 14);
        bg.setStroke(dp(2), Theme.BETA);
        box.setBackground(bg);
        View tri = new View(this);
        tri.setBackground(new Avviso());
        box.addView(tri, new LinearLayout.LayoutParams(dp(44), Math.round(dp(44) * Avviso.RAPPORTO)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), 0, 0, 0);
        col.addView(text(title, 16, t.text, true));
        TextView ws = text(body, 14, t.sub, false);
        ws.setLineSpacing(0, 1.25f);
        ws.setPadding(0, dp(5), 0, 0);
        col.addView(ws);
        box.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        box.setLayoutParams(lp);
        return box;
    }

    /**
     * In Wi-Fi si scarica subito; con la connessione dati dell'auto (se "chiedi prima" e' acceso) si chiede l'ok con il
     * peso in MB. what = per il log (id dell'app o "aggiorna tutto").
     */
    private void confirmData(final long bytes, final String what, final Runnable go) {
        final String type = Rete.type(this);
        final String mb = Rete.mb(bytes);
        boolean ask = Rete.DATI.equals(type) && prefs.getBoolean("data_ask", true);
        if (!ask) {
            Diag.line("aggiornamento.rete", type + " · non chiesto · " + what + " · " + mb + " MB");
            go.run();
            return;
        }
        Diag.line("aggiornamento.rete", "dati · chiesto · " + what + " · " + mb + " MB");
        detail = null;
        settingsOpen = false;
        overlay.removeAllViews();
        pendingLine = "aggiornamento.rete|dati · rifiutato · " + what + " · " + mb + " MB";
        LinearLayout p = sheet();
        p.addView(text(L.s(R.string.data_title), 21, t.text, true));
        TextView sub = text(L.f(R.string.data_text, mb), 15, t.sub, false);
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, dp(10), 0, 0);
        p.addView(sub);
        p.addView(twoButtons(L.s(R.string.cancel), true, v -> closeOverlay(),
                L.f(R.string.data_download, mb), t.chip, t.text, v -> {
                    pendingLine = null;
                    Diag.line("aggiornamento.rete", "dati · accettato · " + what + " · " + mb + " MB");
                    closeOverlay();
                    go.run();
                }));
        openOverlay(p, 0.5f, -1);
    }

    // ---------------------------------------------------------------- 0.3.3: log e controllo funzioni

    /** Riquadro dei risultati del controllo nelle impostazioni (null se le impostazioni sono chiuse). */
    private LinearLayout checkBox;
    /** Risultati dell'ultimo controllo (null = mai fatto in questa apertura), e controllo in corso. */
    private List<Controlli.Esito> checks;
    private boolean checking;

    private void sendLog() {
        toast(L.s(R.string.send_log) + "…");
        LogSend.manual(this, r -> main.post(() -> toast(L.s(r == LogSend.OK ? R.string.log_sent
                : r == LogSend.QUEUED ? R.string.log_queued : r == LogSend.NOT_CONFIGURED ? R.string.log_not_configured
                : r == LogSend.BUSY ? R.string.log_busy : R.string.log_failed))));
    }

    /** Controllo delle funzioni di questa versione: auto = quello che parte da solo una volta per versione. */
    private void runChecks(final boolean auto) {
        if (checking || isFinishing()) return;
        if (auto && !Controlli.due(prefs)) return;
        if (auto && (!hasWindowFocus() || closeBtn == null || !closeBtn.isLaidOut())) {
            autoCheckWaiting = true;
            return;
        }
        autoCheckWaiting = false;
        checking = true;
        showChecks();
        Diag.line("controllo", (auto ? "automatico (prima apertura della " + BuildInfo.VERSION + ")" : "a mano") + " · inizio");
        final List<Controlli.Esito> all = new ArrayList<>(Controlli.onScreen(this, closeBtn, t, prefs));
        all.add(Controlli.tasti(this, closeBtn, gearBtn, refreshBtn, smallClose(v -> { }), t, designScale()));   // 0.4.5
        all.add(Controlli.terzi(prefs, getPackageManager(), items));   // 0.4.5
        all.add(Controlli.licenza(this));   // 0.4.5
        all.add(Controlli.officina(this, items));   // 0.4.6
        all.add(Controlli.icone(this, items, t.day));   // 0.4.6
        all.add(Controlli.novita(prefs));   // 0.4.6
        all.add(Controlli.salta(this, items));   // 0.4.7
        all.add(Controlli.versioni(items));   // 0.4.7
        final List<Item> catalogCopy = new ArrayList<>(items);
        try {
            net.execute(() -> {
                all.addAll(Controlli.inBackground(this, api, catalogCopy));
                Controlli.write(all);
                Diag.line("controllo", "fine · " + Controlli.summary(all));
                if (auto) {
                    Controlli.markDone(prefs);
                    LogSend.auto(this, LogSend.CHECK);
                }
                main.post(() -> {
                    checking = false;
                    checks = all;
                    showChecks();
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {   // schermata gia' chiusa
            checking = false;
        }
    }

    private void showChecks() {
        LinearLayout box = checkBox;
        if (box == null || !box.isAttachedToWindow()) return;   // impostazioni chiuse: si vedra' alla prossima apertura
        box.removeAllViews();
        if (checking) {
            box.addView(text(L.s(R.string.check_running), 14, t.sub, false));
            return;
        }
        if (checks == null) return;
        for (Controlli.Esito e : checks) {
            String line = e.mark() + "  " + L.s(e.label) + (e.state == Controlli.NA ? " · " + L.s(R.string.chk_na) : "");
            TextView v = text(line, 14, e.state == Controlli.OK ? t.ok : e.state == Controlli.FAIL ? t.text : t.sub,
                    e.state == Controlli.FAIL);
            v.setPadding(0, dp(4), 0, dp(4));
            box.addView(v);
        }
    }

    private LinearLayout sheet() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(24), dp(22), dp(24), dp(22));
        p.setBackground(rounded(t.panel, 22));
        p.setClickable(true);
        return p;
    }

    private void openOverlay(View sheet, float widthFrac, float heightFrac) {
        int w = (int) (getResources().getDisplayMetrics().widthPixels * widthFrac);
        int h = heightFrac > 0 ? (int) (getResources().getDisplayMetrics().heightPixels * heightFrac) : -2;
        overlay.addView(sheet, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));
        overlay.setVisibility(View.VISIBLE);
    }

    private void closeOverlay() {
        if (pendingLine != null) {   // finestra ALPHA o dati chiusa senza accettare: conta come Annulla
            int bar = pendingLine.indexOf('|');
            Diag.line(pendingLine.substring(0, bar), pendingLine.substring(bar + 1));
            pendingLine = null;
        }
        detail = null;
        settingsOpen = false;
        checkBox = null;
        overlay.removeAllViews();
        overlay.setVisibility(View.GONE);
    }

    /** Messaggio al centro: icona, titolo, spiegazione, codice breve (per le segnalazioni) e Riprova. */
    private View message(int icon, String title, String sub, boolean retry, String code) {
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setGravity(Gravity.CENTER_HORIZONTAL);
        int maxW = (int) (getResources().getDisplayMetrics().widthPixels * 0.6f);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(t.sub, PorterDuff.Mode.SRC_IN);
        m.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView a = text(title, 21, t.text, true);
        a.setGravity(Gravity.CENTER);
        a.setMaxWidth(maxW);
        a.setPadding(0, dp(18), 0, 0);
        m.addView(a);
        if (sub != null) {
            TextView b = text(sub, 16, t.sub, false);
            b.setGravity(Gravity.CENTER);
            b.setMaxWidth(maxW);
            b.setLineSpacing(0, 1.2f);
            b.setPadding(0, dp(8), 0, 0);
            m.addView(b);
        }
        if (retry) {
            TextView r = text(L.s(R.string.retry), 16, t.onText, true);
            r.setGravity(Gravity.CENTER);
            r.setPadding(dp(36), 0, dp(36), 0);
            r.setBackground(pressable(t.text, 12));
            r.setOnClickListener(v -> load());
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, dp(52));
            rp.topMargin = dp(24);
            m.addView(r, rp);
        }
        if (code != null && !code.isEmpty()) {
            TextView d = text(L.f(R.string.error_code, code), 13, t.sub, false);
            d.setGravity(Gravity.CENTER);
            d.setSingleLine(true);
            d.setPadding(0, dp(14), 0, 0);
            m.addView(d);
        }
        return m;
    }

    private FrameLayout.LayoutParams center() {
        return new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    }

    /**
     * Icona vera dell'app, altrimenti il simbolo predefinito. 0.4.6 regola comune delle icone tema ({@link IconaScelta}):
     * app MG4 installate con l'icona dell'app (chiara dal meta-data mg4.icona_giorno col tema chiaro, android:icon col
     * tema scuro); le altre con l'immagine del catalogo (chiara, se c'e', col tema chiaro). Stessa misura per tutte.
     */
    private View iconBox(Item it, int sizeDp) {
        int scelta = iconChoice(it);
        // le icone hanno gia' il loro sfondo arrotondato (come sul launcher): si mostrano cosi' come sono
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setTag(R.id.tag_icon, scelta);
        if (scelta == IconaScelta.APP_GIORNO || scelta == IconaScelta.APP_ICONA) {
            android.graphics.drawable.Drawable d = Icons.installed(getPackageManager(), it.pkg, scelta == IconaScelta.APP_GIORNO);
            if (d != null) {
                iv.setImageDrawable(d);
                return iv;
            }
            scelta = IconaScelta.scegli(t.day, false, isMg4(it), false, it.bmpDay != null, it.bmp != null);
        }
        if (scelta == IconaScelta.CATALOGO_GIORNO) iv.setImageBitmap(it.bmpDay);
        else if (scelta == IconaScelta.CATALOGO) iv.setImageBitmap(it.bmp);
        else if (it.isSelf()) iv.setImageResource(t.day ? R.drawable.ic_launcher_giorno : R.drawable.ic_launcher);
        else return iconBox(it.iconRes, sizeDp);
        return iv;
    }

    /** 0.4.6: app MG4 (com.mg4.*, it.mg4.* o di ernestomicco2026-cell nel catalogo): per le icone tema. */
    private static boolean isMg4(Item it) {
        return OfficinaRegole.appMg4(it.pkg, !it.isThirdParty());
    }

    /** 0.4.6: quale icona mostrare per l'app con il tema in uso. */
    private int iconChoice(Item it) {
        boolean inst = it.state != Item.INSTALL && !it.pkg.isEmpty();
        boolean mg4 = isMg4(it);
        boolean meta = inst && mg4 && t.day && Icons.hasDay(getPackageManager(), it.pkg);
        return IconaScelta.scegli(t.day, inst, mg4, meta, it.bmpDay != null, it.bmp != null);
    }

    private View iconBox(int res, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(rounded(t.iconBg, sizeDp / 4f));
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setColorFilter(t.text, PorterDuff.Mode.SRC_IN);
        int s = dp(sizeDp * 0.5f);
        f.addView(iv, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        return f;
    }

    /** 0.4.5: riga "Etichetta: valore" della scheda (autore, licenza, codice sorgente). */
    private TextView infoLine(String label, String value) {
        TextView v = text(label + ": " + value, 14, t.sub, false);
        v.setPadding(0, dp(3), 0, dp(3));
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    /** Scala del disegno 1920×720 (densita' 1 sull'auto): le misure della regola comune sono in px di quello schermo. */
    private float designScale() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float s = Math.min(dm.widthPixels / 1920f, dm.heightPixels / 720f);
        return s <= 0 ? 1 : s;
    }

    /**
     * 0.4.5 regola comune, TASTO GRANDE: riquadro 72×72, angoli 22, fondo chip, disegno al centro colore sub
     * (X 54×40, ingranaggio e aggiorna 40×40). Zona di tocco = il riquadro.
     */
    private FrameLayout bigButton(int res, int wPx, int hPx, View.OnClickListener l) {
        float s = designScale();
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(t.chip);
        bg.setCornerRadius(22 * s);
        f.setBackground(new RippleDrawable(ColorStateList.valueOf(t.day ? 0x22000000 : 0x33FFFFFF), bg, null));
        f.setOnClickListener(l);
        if (res != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(res);
            iv.setColorFilter(t.sub, PorterDuff.Mode.SRC_IN);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setTag(R.id.tag_color, t.sub);
            f.addView(iv, new FrameLayout.LayoutParams(Math.round(wPx * s), Math.round(hPx * s), Gravity.CENTER));
        }
        f.setTag(R.id.tag_button, res);
        return f;
    }

    /**
     * 0.4.5 regola comune, TASTO PICCOLO (X di schede, impostazioni e finestre sopra la schermata): cerchio 64, fondo
     * chip, ic_close del launcher (viewport 24, tratto 1.8) da 30 al centro, colore text.
     */
    private FrameLayout smallClose(View.OnClickListener l) {
        float s = designScale();
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(t.chip);
        f.setBackground(new RippleDrawable(ColorStateList.valueOf(t.day ? 0x22000000 : 0x33FFFFFF), bg, null));
        f.setContentDescription(L.s(R.string.close));
        f.setOnClickListener(l);
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_close);
        iv.setColorFilter(t.text, PorterDuff.Mode.SRC_IN);
        iv.setTag(R.id.tag_color, t.text);
        f.addView(iv, new FrameLayout.LayoutParams(Math.round(30 * s), Math.round(30 * s), Gravity.CENTER));
        int d = Math.round(64 * s);
        f.setLayoutParams(new LinearLayout.LayoutParams(d, d));
        f.setTag(R.id.tag_button, R.drawable.ic_close);
        return f;
    }

    /**
     * Nome dell'app su una riga e, per le app in prova, l'etichetta subito dopo: BETA gialla, oppure (0.4.0) ALPHA
     * arancio per le app ancora molto acerbe. Se un'app ha sia alpha sia beta vale ALPHA.
     */
    private View nameRow(Item it, float sp) {
        TextView name = text(it.name, sp, t.text, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        if (!it.beta && !it.alpha) return name;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        name.setMaxWidth(dp(240));   // nomi lunghi: puntini, l'etichetta resta sempre visibile
        row.addView(name, new LinearLayout.LayoutParams(-2, -2));
        TextView b = it.alpha ? label("ALPHA", sp * 0.62f, Theme.WARM) : label("BETA", sp * 0.62f, Theme.BETA);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.leftMargin = dp(10);
        row.addView(b, bp);
        return row;
    }

    /** Etichetta BETA / ALPHA: stesso disegno, colore diverso (palette MG4), testo scuro. */
    private TextView label(String s, float sp, int color) {
        TextView b = text(s, sp, Theme.ON_LABEL, true);
        b.setBackground(rounded(color, 6));
        b.setPadding(dp(8), dp(1), dp(8), dp(1));
        b.setSingleLine(true);
        return b;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif" + (bold ? "-medium" : ""), Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }

    private GradientDrawable rounded(int color, float rDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(rDp));
        return d;
    }

    /** 0.4.5: come pressable, con un bordo sottile colore "track" (riquadri delle app di altri autori). */
    private RippleDrawable framed(int color, float rDp) {
        GradientDrawable g = rounded(color, rDp);
        g.setStroke(dp(2), t.track);
        int ripple = t.day ? 0x22000000 : 0x33FFFFFF;
        return new RippleDrawable(ColorStateList.valueOf(ripple), g, rounded(0xFFFFFFFF, rDp));
    }

    private RippleDrawable pressable(int color, float rDp) {
        int ripple = t.day ? 0x22000000 : 0x33FFFFFF;
        return new RippleDrawable(ColorStateList.valueOf(ripple), rounded(color, rDp), rounded(0xFFFFFFFF, rDp));
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
