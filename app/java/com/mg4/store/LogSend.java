// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Invio della diagnostica nel repository privato dei log, attraverso il ponte Cloudflare (come le altre app MG4):
 *   PUT &lt;ponte&gt;/repos/ernestomicco2026-cell/mg4-launcher-logs/contents/STORE-&lt;modello&gt;/&lt;id&gt;/&lt;aaaa-mm-gg&gt;/&lt;hh-mm-ss&gt;-&lt;motivo&gt;.txt
 * Indirizzo del ponte e chiave NON sono nel codice: build.sh genera LogConfig da tools/log-relay.txt e
 * tools/log-token.txt (esclusi da git). La chiave serve SOLO a consegnare log: non va mai usata per altro
 * (catalogo e APK passano dal Worker dello Store, con la sua chiave).
 * <p>
 * 0.3.3, come MG4 Browser. Quando si invia: dopo un crash (al riavvio), dopo il controllo automatico delle funzioni
 * (una volta per versione), se un'installazione non riesce e a mano.
 * Gli invii automatici sono al massimo UNO ogni 10 minuti (una sola richiesta, anche per la coda) e si possono spegnere.
 * Senza rete, o se l'ultimo invio automatico e' troppo vicino, il log resta in coda e parte dopo.
 * <p>
 * 0.4.0: se il ponte rifiuta la cartella (400 "percorso non ammesso", es. STORE- non ancora aggiunta alla sua regola)
 * il log resta in coda, una sola riga al giorno nel log e nessun altro tentativo automatico fino al giorno dopo.
 * La coda tiene solo gli ultimi 3 file: quando il ponte comincera' ad accettare ne partono al massimo 3
 * (uno a ogni apertura, a 10 minuti l'uno dall'altro, o tre insieme con "Invia log").
 */
final class LogSend {
    private static final String REPO = "ernestomicco2026-cell/mg4-launcher-logs";
    /** 0.4.0: 3 (prima 5): con il ponte che rifiuta, alla riapertura partono al massimo gli ultimi 3. */
    private static final int MAX_QUEUE = 3;
    /** Il ponte accetta circa 1 MB di richiesta: 700 KB di testo diventano ~933 KB in Base64 dentro il JSON. */
    static final int MAX_BYTES = 700 * 1024;
    private static final long AUTO_GAP_MS = 10 * 60_000L;
    /** Dopo un 401 (chiave rifiutata) niente nuovi tentativi per un'ora. */
    private static final long KEY_PAUSE_MS = 60 * 60_000L;
    /** A mano si mandano al massimo 3 file della coda insieme al log nuovo. */
    private static final int MANUAL_QUEUE = 3;
    private static final Pattern PATH = Pattern.compile(
            "STORE-(SWI68|SWI69|SWI132|SWI133|UNK00)/[0-9a-f]{8}/[0-9]{4}-[0-9]{2}-[0-9]{2}/[A-Za-z0-9._-]{1,76}\\.txt");

    static final String CRASH = "crash", CHECK = "controllo", INSTALL = "installa", MANUAL = "manuale";

    /** Esito per chi ha chiesto l'invio a mano. */
    static final int OK = 0, QUEUED = 1, NOT_CONFIGURED = 2, FAILED = 3, BUSY = 4;

    interface Done {
        void on(int result);
    }

    private static final ExecutorService ONE = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mg4-store-log");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean MANUAL_RUNNING = new AtomicBoolean();
    private static volatile long keyRefusedAt;
    /** Testo della risposta del ponte all'ultimo PUT (solo sul thread del log). */
    private static String lastBody = "";

    private LogSend() {}

    static boolean configured() {
        return LogConfig.token().length() > 10 && LogConfig.relay().startsWith("https://");
    }

    static boolean autoEnabled(Context c) {
        return prefs(c).getBoolean("send_logs", true);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("store", Context.MODE_PRIVATE);
    }

    /** Codice di installazione casuale: 8 caratteri esadecimali minuscoli (come le altre app MG4). */
    static synchronized String installId(Context c) {
        SharedPreferences p = prefs(c);
        String id = p.getString("log_id", "");
        if (!id.matches("[0-9a-f]{8}")) {
            id = java.util.UUID.randomUUID().toString().substring(0, 8);
            p.edit().putString("log_id", id).apply();
        }
        return id;
    }

    /** Un invio automatico e' permesso solo se dall'ultimo sono passati 10 minuti; se si', lo segna. */
    private static boolean takeAutoSlot(Context c) {
        long last = prefs(c).getLong("log_auto_at", 0), now = System.currentTimeMillis();
        if (now >= last && now - last < AUTO_GAP_MS) return false;
        prefs(c).edit().putLong("log_auto_at", now).apply();
        return true;
    }

    /** Invio automatico: solo se acceso, configurato e non piu' di uno ogni 10 minuti (altrimenti in coda). */
    static void auto(Context ctx, String why) {
        final Context c = ctx.getApplicationContext();
        if (!autoEnabled(c)) {
            Diag.line("log.invio", "automatico spento nelle impostazioni (" + why + ")");
            return;
        }
        if (!configured()) {
            Diag.line("log.invio", "invio non configurato in questa versione (" + why + ")");
            return;
        }
        ONE.execute(() -> {   // il testo si prepara qui, non sul thread dell'interfaccia (legge il file)
            String path = path(c, why);
            byte[] data = fit(Diag.text(c, why, MAX_BYTES).getBytes(StandardCharsets.UTF_8));
            if (refusedToday(c)) {   // il ponte oggi ha gia' rifiutato la cartella: in coda, senza altre righe
                enqueue(c, path, data);
                return;
            }
            if (keyPaused() || !takeAutoSlot(c)) {
                enqueue(c, path, data);
                Diag.line("log.invio", "via ponte · " + why + " · in coda ("
                        + (keyPaused() ? "chiave rifiutata da poco" : "meno di 10 minuti dall'ultimo invio automatico") + ")");
                return;
            }
            sendNow(c, path, data, 0);
        });
    }

    /** Invio a mano dal pulsante "Invia log" (sempre, anche con gli automatici spenti). done gira sul thread del log. */
    static void manual(Context ctx, Done done) {
        final Context c = ctx.getApplicationContext();
        if (!MANUAL_RUNNING.compareAndSet(false, true)) {   // doppio tocco: un invio alla volta
            if (done != null) done.on(BUSY);
            return;
        }
        if (!configured()) {
            MANUAL_RUNNING.set(false);
            Diag.line("log.invio", "a mano · invio non configurato in questa versione");
            if (done != null) done.on(NOT_CONFIGURED);
            return;
        }
        ONE.execute(() -> {
            int r;
            try {
                String path = path(c, MANUAL);
                r = sendNow(c, path, fit(Diag.text(c, MANUAL, MAX_BYTES).getBytes(StandardCharsets.UTF_8)), MANUAL_QUEUE);
            } finally {
                MANUAL_RUNNING.set(false);
            }
            if (done != null) done.on(r);
        });
    }

    /** All'avvio: se c'e' una coda, ne manda UN file, solo se acceso e se sono passati 10 minuti dall'ultimo invio. */
    static void flushLater(Context ctx) {
        final Context c = ctx.getApplicationContext();
        if (!autoEnabled(c) || !configured()) return;
        File[] q = queueDir(c).listFiles();
        if (q == null || q.length == 0) return;
        ONE.execute(() -> {
            if (keyPaused() || refusedToday(c) || !takeAutoSlot(c)) return;
            String r = flush(c, 1);
            if (r != null) Diag.line("log.invio", "via ponte · coda all'avvio: " + r);
        });
    }

    /** Spegnendo gli invii automatici si cancella anche la coda: niente parte piu' senza un tocco su "Invia log". */
    static void clearQueue(Context ctx) {
        final Context c = ctx.getApplicationContext();
        ONE.execute(() -> {
            File[] q = queueDir(c).listFiles();
            int n = 0;
            if (q != null) for (File f : q) if (f.delete()) n++;
            if (n > 0) Diag.line("log.invio", "coda cancellata (" + n + " file)");
        });
    }

    private static String path(Context c, String why) {
        Date now = new Date();
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now);
        String time = new SimpleDateFormat("HH-mm-ss", Locale.US).format(now);
        return "STORE-" + Firmware.logModel(c) + "/" + installId(c) + "/" + day + "/" + time + "-" + cleanName(why) + ".txt";
    }

    /** Gira sul thread del log. Dopo un invio riuscito manda al massimo extraQueue file della coda. */
    private static int sendNow(Context c, String path, byte[] data, int extraQueue) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (!validPath(path)) {
            Diag.line("log.invio", "via ponte · " + name + " · percorso non valido, non inviato");
            return FAILED;
        }
        if (keyPaused()) {
            enqueue(c, path, data);
            Diag.line("log.invio", "via ponte · " + name + " · in coda (chiave rifiutata da poco)");
            return QUEUED;
        }
        int http;
        try {
            http = put(path, data);
        } catch (Exception e) {
            enqueue(c, path, data);
            Diag.line("log.invio", "via ponte · " + name + " · errore " + e.getClass().getSimpleName() + ", resta in coda");
            return QUEUED;
        }
        if (http == 201 || http == 200 || http == 422) {
            accepted(c);
            Diag.line("log.invio", "via ponte · " + name + " · " + http + (http == 422 ? " già presente" : " inviato"));
            if (extraQueue > 0) {
                String q = flush(c, extraQueue);
                if (q != null) Diag.line("log.invio", "via ponte · coda: " + q);
            }
            return OK;
        }
        if (http == 401) {
            keyRefusedAt = SystemClock.elapsedRealtime();
            enqueue(c, path, data);
            Diag.line("log.invio", "via ponte · " + name + " · 401 chiave rifiutata, resta in coda, niente tentativi per 1 ora");
            return QUEUED;
        }
        if (http == 400 && pathRefused()) {
            enqueue(c, path, data);
            refused(c, extraQueue > 0);
            return FAILED;
        }
        if (http == 413 || http == 400) {
            Diag.line("log.invio", "via ponte · " + name + " · " + http + (http == 413 ? " troppo grande" : " rifiutato") + ", scartato");
            return FAILED;
        }
        enqueue(c, path, data);
        Diag.line("log.invio", "via ponte · " + name + " · HTTP " + http + ", resta in coda");
        return QUEUED;
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    /** Il ponte ha risposto 400 per il percorso (cartella non nella sua regola), non per un log rovinato. */
    private static boolean pathRefused() {
        return lastBody != null && lastBody.toLowerCase(Locale.ROOT).contains("percorso");
    }

    /** Oggi il ponte ha gia' rifiutato la cartella: niente altri tentativi automatici fino a domani. */
    private static boolean refusedToday(Context c) {
        return today().equals(prefs(c).getString("log_refused_day", ""));
    }

    /** Rifiuto della cartella: una sola riga al giorno (anche a mano, cosi' il log non si riempie). */
    private static void refused(Context c, boolean manual) {
        String day = today();
        SharedPreferences p = prefs(c);
        boolean first = !day.equals(p.getString("log_refused_day", ""));
        p.edit().putString("log_refused_day", day).putString("log_last", "rifiutato · 400 percorso non ammesso · " + day).apply();
        if (first) {
            Diag.line("log.invio", "via ponte · 400 percorso non ammesso: il ponte non accetta ancora la cartella STORE-, "
                    + "log in coda (al massimo 3), nuovo tentativo automatico domani" + (manual ? " · a mano" : ""));
        }
    }

    private static void accepted(Context c) {
        SharedPreferences p = prefs(c);
        boolean first = !p.getString("log_last", "").startsWith("accettato");
        p.edit().remove("log_refused_day").putString("log_last", "accettato · " + today()).apply();
        // 0.4.2: il primo invio accettato chiude il "non disponibile · nessun invio ancora" del controllo
        if (first) Diag.line("verifica.log", "✓ · primo invio accettato dal ponte");
    }

    /** Esito dell'ultimo invio per il Controllo funzioni ("accettato · data", "rifiutato · …"), "" se mai inviato. */
    static String lastResult(Context c) {
        return prefs(c).getString("log_last", "");
    }

    private static boolean keyPaused() {
        long at = keyRefusedAt;
        return at > 0 && SystemClock.elapsedRealtime() - at < KEY_PAUSE_MS;
    }

    /** Motivo nel nome del file: solo lettere, cifre, punto, trattino e trattino basso. */
    static String cleanName(String s) {
        String r = s == null ? "" : s.replaceAll("[^A-Za-z0-9._-]", "-");
        if (r.isEmpty()) r = "log";
        return r.length() > 40 ? r.substring(0, 40) : r;
    }

    static boolean validPath(String p) {
        return p != null && PATH.matcher(p).matches();
    }

    /** Taglia un testo troppo grande tenendo la parte finale (la piu' recente), da una riga intera. */
    static byte[] fit(byte[] data) {
        if (data.length <= MAX_BYTES) return data;
        byte[] head = "[log tagliato: tenuta la parte finale]\n".getBytes(StandardCharsets.UTF_8);
        int from = data.length - (MAX_BYTES - head.length);
        while (from < data.length && data[from - 1] != '\n') from++;   // niente mezze righe o caratteri spezzati
        byte[] r = new byte[head.length + data.length - from];
        System.arraycopy(head, 0, r, 0, head.length);
        System.arraycopy(data, from, r, head.length, data.length - from);
        return r;
    }

    private static File queueDir(Context c) {
        File d = new File(c.getFilesDir(), "log-coda");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    /** Mette in coda (scrittura su .tmp e poi rinomina: con lo spegnimento a meta' non resta un file troncato). */
    private static void enqueue(Context c, String path, byte[] data) {
        File dir = queueDir(c);
        File[] old = dir.listFiles((d, n) -> n.endsWith(".txt"));
        if (old != null && old.length >= MAX_QUEUE) {
            Arrays.sort(old, (a, b) -> a.getName().compareTo(b.getName()));
            for (int i = 0; i <= old.length - MAX_QUEUE; i++) //noinspection ResultOfMethodCallIgnored
                old[i].delete();
        }
        File dst = new File(dir, path.replace('/', '~'));
        File tmp = new File(dir, dst.getName() + ".tmp");
        try (OutputStream o = new FileOutputStream(tmp)) {
            o.write(fit(data));
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(dst);
    }

    /** Manda al massimo max file della coda, dal piu' vecchio (sul thread del log). Riassunto, o null se vuota. */
    private static String flush(Context c, int max) {
        File[] files = queueDir(c).listFiles();
        if (files == null || files.length == 0) return null;
        Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        int sent = 0, dropped = 0, left = 0;
        String stop = null;
        for (File f : files) {
            if (f.getName().endsWith(".tmp")) {   // resto di uno spegnimento a meta' scrittura
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                continue;
            }
            if (sent + dropped >= max || stop != null) {
                left++;
                continue;
            }
            String p = f.getName().replace('~', '/');
            if (!validPath(p)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                dropped++;
                continue;
            }
            int http;
            try (InputStream in = new FileInputStream(f)) {
                http = put(p, fit(readAll(in)));
            } catch (Exception e) {
                stop = "rete";
                left++;
                continue;
            }
            if (http == 400 && pathRefused()) {   // cartella non ammessa: il file resta, si riprova domani
                refused(c, false);
                stop = "400 percorso non ammesso";
                left++;
                continue;
            }
            if (http == 201 || http == 200 || http == 422) accepted(c);
            if (http == 201 || http == 200 || http == 422 || http == 413 || http == 400) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                if (http == 413 || http == 400) dropped++;
                else sent++;
            } else {
                if (http == 401) keyRefusedAt = SystemClock.elapsedRealtime();
                stop = http == 401 ? "401" : "HTTP " + http;
                left++;
            }
        }
        return sent + " inviati, " + dropped + " scartati, " + left + " ancora in coda" + (stop != null ? " (fermata: " + stop + ")" : "");
    }

    /** PUT al ponte (mai ad api.github.com). Ritorna il codice HTTP; eccezione solo se la rete non risponde. */
    private static int put(String path, byte[] data) throws Exception {
        JSONObject body = new JSONObject();
        body.put("message", "log " + path);
        body.put("content", Base64.encodeToString(data, Base64.NO_WRAP));
        HttpURLConnection c = (HttpURLConnection) new URL(LogConfig.relay() + "/repos/" + REPO + "/contents/" + path).openConnection();
        try {
            c.setRequestMethod("PUT");
            c.setInstanceFollowRedirects(false);   // la chiave non deve seguire un rinvio verso altri indirizzi
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            c.setRequestProperty("Authorization", "Bearer " + LogConfig.token());
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "MG4Store/" + BuildInfo.VERSION);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = c.getOutputStream()) {
                o.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            lastBody = "";
            if (code >= 400) {   // solo il testo dell'esito del ponte (es. {"esito":"percorso non ammesso"}), max 512 byte
                try (InputStream es = c.getErrorStream()) {
                    if (es != null) {
                        byte[] b = new byte[512];
                        int n = es.read(b);
                        if (n > 0) lastBody = new String(b, 0, n, StandardCharsets.UTF_8);
                    }
                } catch (Exception ignored) {
                }
            }
            return code;
        } finally {
            c.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
