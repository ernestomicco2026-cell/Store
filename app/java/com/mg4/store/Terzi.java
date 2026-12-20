// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
package com.mg4.store;

import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 0.4.5: app divise per autore (profilo GitHub) e app di altri autori.
 *
 * - La griglia si divide in sezioni: in cima ernestomicco2026-cell (le app dell'ecosistema), sotto gli altri autori in
 *   ordine alfabetico. Una sezione senza app per questo modello d'auto non compare (le app sono gia' filtrate).
 * - Firma delle app di altri autori: alla prima installazione lo Store ricorda il certificato dell'app installata;
 *   un aggiornamento entra solo se il certificato del catalogo e' lo stesso (altrimenti APP-4). Le app di Ernesto
 *   restano con il controllo di sempre (sha256 e dimensione, edizioni del Task Manager).
 * - MG4 360 Camera App di jamakr4 (com.drivehub.kamera): prima di disinstallarla lo Store avvisa di usare
 *   Parking → Restore OEM camera dentro l'app. Lo Store non tocca mai la telecamera originale: avvisa e basta.
 */
final class Terzi {
    static final String ERNESTO = "ernestomicco2026-cell";
    /** App che prima della disinstallazione mostrano l'avvertenza "Restore OEM camera" con Apri l'app / Disinstalla comunque. */
    static final String CAM360_PKG = "com.drivehub.kamera";
    private static final String SIG_PREFIX = "firma_terzi_";

    private Terzi() {
    }

    static boolean warnBeforeUninstall(Item it) {
        return CAM360_PKG.equals(it.pkg);
    }

    static String sigKey(String pkg) {
        return SIG_PREFIX + pkg;
    }

    /**
     * Si puo' installare/aggiornare questa app di un altro autore? null = si', altrimenti il motivo (per il log).
     * Non installata: si' (prima installazione; la firma si ricorda dopo). Installata: il certificato del catalogo deve
     * essere quello ricordato (o, se non ricordato perche' installata fuori dallo Store, quello dell'app installata,
     * che da quel momento si ricorda).
     */
    static String checkSignature(SharedPreferences p, PackageManager pm, Item it) {
        if (!it.isThirdParty()) return null;
        if (it.cert.length() != 64) return "certificato mancante nel catalogo";
        if (Item.info(pm, it.pkg) == null) return null;
        String remembered = p.getString(sigKey(it.pkg), null);
        if (remembered == null) {
            String installed = Item.certSha256(pm, it.pkg);
            if (installed == null) return "firma dell'app installata non leggibile";
            p.edit().putString(sigKey(it.pkg), installed).apply();
            remembered = installed;
        }
        return remembered.equals(it.cert) ? null
                : "firma diversa da quella ricordata (" + remembered.substring(0, 8) + "… invece di " + it.cert.substring(0, 8) + "…)";
    }

    /**
     * Dopo un'installazione riuscita: ricorda il certificato dell'app appena installata (solo app di altri autori).
     * Si sovrascrive sempre: per un aggiornamento e' uguale a quello ricordato (controllato prima), per una nuova
     * installazione (anche dopo una disinstallazione fatta fuori dallo Store) e' la firma da cui si riparte.
     */
    static String remember(SharedPreferences p, PackageManager pm, Item it) {
        if (!it.isThirdParty()) return null;
        String installed = Item.certSha256(pm, it.pkg);
        if (installed != null) p.edit().putString(sigKey(it.pkg), installed).apply();
        return installed;
    }

    /** Dopo una disinstallazione riuscita la firma si dimentica: una nuova installazione la ricorda di nuovo. */
    static void forget(SharedPreferences p, Item it) {
        if (it.isThirdParty()) p.edit().remove(sigKey(it.pkg)).apply();
    }

    /** Sezioni della griglia: Ernesto in cima, poi gli altri autori in ordine alfabetico (senza maiuscole). */
    static Map<String, List<Item>> byAuthor(List<Item> items) {
        Map<String, List<Item>> out = new LinkedHashMap<>();
        TreeMap<String, List<Item>> others = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<Item> mine = new ArrayList<>();
        for (Item it : items) {
            if (!it.isThirdParty()) mine.add(it);
            else {
                List<Item> l = others.get(it.author);
                if (l == null) others.put(it.author, l = new ArrayList<>());
                l.add(it);
            }
        }
        if (!mine.isEmpty()) out.put(ERNESTO, mine);
        out.putAll(others);
        return out;
    }

    /** Riga di log con i soli conteggi: "ernestomicco2026-cell 13 · jamakr4 1". */
    static String counts(List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<Item>> e : byAuthor(items).entrySet()) {
            sb.append(sb.length() == 0 ? "" : " · ").append(e.getKey()).append(' ').append(e.getValue().size());
        }
        return sb.length() == 0 ? "nessuna app" : sb.toString();
    }

    /** Ordine per "Aggiorna tutto" e per l'elenco degli aggiornamenti: per autore come la griglia. */
    static List<Item> sortedByAuthor(List<Item> items) {
        List<Item> out = new ArrayList<>();
        for (List<Item> l : byAuthor(items).values()) out.addAll(l);
        return out;
    }

    /** Elenco degli aggiornamenti per autore: "ernestomicco2026-cell: MG4 Clima, MG4 Radio · jamakr4: MG4 360 Camera App". */
    static String updatesText(List<Item> updates) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<Item>> e : byAuthor(updates).entrySet()) {
            sb.append(sb.length() == 0 ? "" : " · ").append(e.getKey()).append(": ");
            for (int i = 0; i < e.getValue().size(); i++) sb.append(i == 0 ? "" : ", ").append(e.getValue().get(i).name);
        }
        return sb.toString();
    }

    /** Indirizzo del repository come testo (senza https://), vuoto se l'app non ne ha uno. */
    static String repoText(Item it) {
        return it.repo.contains("/") ? "github.com/" + it.repo : "";
    }
}
