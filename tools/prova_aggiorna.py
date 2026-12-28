#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
"""Prova di tools/aggiorna.py per le voci "release" (0.4.5), senza rete e senza GitHub.

Casi: Release stabile presa, pre-release saltata (solo_stabili), impronta giusta, impronta sbagliata,
impronta assente (con solo_stabili: rifiutata; senza solo_stabili: accettata come prima), bozza saltata,
autore dal proprietario del repo / dal campo "autore" / Ernesto per le voci senza repo.
0.4.7: elenco «versioni» (ultime 5 di releases/, sconsigliate escluse, note dal changelog, file gia' noti non
riscaricati, cartella versioni/ ripulita e non toccata dalla pulizia dell'ultima versione) e regole «sconsigliate».
0.4.6: icona chiara dal meta-data mg4.icona_giorno (APK con e senza meta-data, app di altri autori, stesso APK non
rifatto, pulizia delle icone delle app tolte senza cancellare le chiare). Usa gli APK veri di apk/ e tools/aapt2.

Uso: python3 tools/prova_aggiorna.py   (finisce con "prova_aggiorna: N casi, 0 errori" e codice 0)
"""
import hashlib, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import aggiorna  # noqa: E402

APK_STABILE = b"PK\x03\x04 stabile 0.8.14"
APK_PRE = b"PK\x03\x04 pre-release 0.9.8"
errori = []
casi = 0


def sha(b):
    return hashlib.sha256(b).hexdigest()


def rel(tag, pre, nome, dati, digest="giusto", draft=False):
    d = {"giusto": "sha256:" + sha(dati), "sbagliato": "sha256:" + "0" * 64, "assente": None}[digest]
    asset = {"name": nome, "url": "mem://" + nome}
    if d:
        asset["digest"] = d
    return {"tag_name": tag, "prerelease": pre, "draft": draft, "body": "note " + tag,
            "assets": [asset, {"name": nome + ".sha256", "url": "mem://x"}]}


def con_release(releases, files):
    aggiorna.api_json = lambda percorso: releases
    aggiorna.richiesta = lambda url, accept=None: files[url[len("mem://"):]]


def controlla(nome, cond, dettaglio=""):
    global casi
    casi += 1
    print(("  ✓ " if cond else "  ✗ ") + nome + (" · " + dettaglio if dettaglio else ""))
    if not cond:
        errori.append(nome)


VOCE = {"id": "prova-360", "nome": "Prova", "repo": "jamakr4/MG4-360-Camera-App", "tipo": "release",
        "file": r"^MG4-360-Camera-App-v(.+)-release\.apk$", "solo_stabili": True}
F_PRE, F_ST = "MG4-360-Camera-App-v0.9.8-release.apk", "MG4-360-Camera-App-v0.8.14-release.apk"
FILES = {F_PRE: APK_PRE, F_ST: APK_STABILE}

print("prova_aggiorna (aggiorna.py, voci release)")

# 1-2. stabile presa, pre-release saltata
con_release([rel("v0.9.8", True, F_PRE, APK_PRE), rel("v0.8.14", False, F_ST, APK_STABILE)], FILES)
info = aggiorna.da_release(VOCE)
controlla("pre-release saltata, presa la stabile", info["versione"] == "0.8.14", info["versione"])
controlla("impronta di GitHub letta", info["impronta"] == sha(APK_STABILE))

# 3. impronta giusta: il controllo dopo lo scaricamento passa
dati = info["scarica"]()
controlla("impronta giusta accettata", sha(dati) == info["impronta"])

# 4. impronta sbagliata: main() deve rifiutare la versione (nessuna voce nuova)
con_release([rel("v0.8.14", False, F_ST, APK_STABILE, digest="sbagliato")], FILES)
info = aggiorna.da_release(VOCE)
controlla("impronta sbagliata rilevata", sha(info["scarica"]()) != info["impronta"])

# 5. impronta assente con solo_stabili: rifiutata
con_release([rel("v0.8.14", False, F_ST, APK_STABILE, digest="assente")], FILES)
try:
    aggiorna.da_release(VOCE)
    controlla("senza impronta rifiutata (solo_stabili)", False, "accettata")
except RuntimeError as e:
    controlla("senza impronta rifiutata (solo_stabili)", "impronta" in str(e), str(e))

# 6. impronta assente senza solo_stabili: come prima (accettata)
v2 = dict(VOCE)
v2.pop("solo_stabili")
info = aggiorna.da_release(v2)
controlla("senza solo_stabili e senza impronta: accettata come prima", info["versione"] == "0.8.14" and not info["impronta"])

# 7. senza solo_stabili la pre-release piu' recente viene presa (comportamento di sempre)
con_release([rel("v0.9.8", True, F_PRE, APK_PRE), rel("v0.8.14", False, F_ST, APK_STABILE)], FILES)
controlla("senza solo_stabili: presa l'ultima, anche pre-release", aggiorna.da_release(v2)["versione"] == "0.9.8")

# 8. bozza saltata
con_release([rel("v0.9.9", False, F_PRE, APK_PRE, draft=True), rel("v0.8.14", False, F_ST, APK_STABILE)], FILES)
controlla("bozza saltata", aggiorna.da_release(VOCE)["versione"] == "0.8.14")

# 9. solo pre-release: nessuna versione
con_release([rel("v0.9.8", True, F_PRE, APK_PRE)], FILES)
try:
    aggiorna.da_release(VOCE)
    controlla("solo pre-release: nessuna versione", False)
except RuntimeError:
    controlla("solo pre-release: nessuna versione", True)

# 10. autore
controlla("autore dal proprietario del repo", aggiorna.autore({"repo": "jamakr4/MG4-360-Camera-App"}) == "jamakr4")
controlla("autore dal campo autore", aggiorna.autore({"repo": "x/y", "autore": "jamakr4"}) == "jamakr4")
controlla("voce senza repo = Ernesto", aggiorna.autore({"repo": ""}) == aggiorna.ERNESTO)
controlla("impronta malformata ignorata", aggiorna.impronta_github({"digest": "sha256:abc"}) == "")

# 11. main() con impronta sbagliata: la versione non entra e quella di prima resta
import json, shutil, tempfile  # noqa: E402
tmp = tempfile.mkdtemp()
try:
    os.makedirs(os.path.join(tmp, "apk"))
    os.makedirs(os.path.join(tmp, "icone"))
    voce = dict(VOCE, nome="Prova", per=["SWI68"])
    json.dump({"app": [voce]}, open(os.path.join(tmp, "fonti.json"), "w"))
    json.dump({"apps": []}, open(os.path.join(tmp, "apps.json"), "w"))
    aggiorna.RADICE = tmp
    aggiorna.aggiorna_icona = lambda *a, **k: None
    aggiorna.certificato = lambda f: "c" * 64
    aggiorna.pacchetto = lambda f: {}
    con_release([rel("v0.8.14", False, F_ST, APK_STABILE, digest="sbagliato")], FILES)
    aggiorna.main()
    cat = json.load(open(os.path.join(tmp, "apps.json")))["apps"]
    controlla("main: impronta sbagliata, la versione non entra", cat == [], str(cat))
    con_release([rel("v0.8.14", False, F_ST, APK_STABILE)], FILES)
    aggiorna.main()
    cat = json.load(open(os.path.join(tmp, "apps.json")))["apps"]
    ok = len(cat) == 1 and cat[0]["sha256"] == sha(APK_STABILE) and cat[0]["autore"] == "jamakr4" \
        and cat[0]["certificato"] == "c" * 64
    controlla("main: impronta giusta, voce con autore e certificato", ok, json.dumps(cat)[:160])
finally:
    shutil.rmtree(tmp)


# ---------------------------------------------------------------- 0.4.6: icona chiara dal meta-data
print("prova_aggiorna (0.4.6, icona chiara dal meta-data mg4.icona_giorno)")
import glob
RADICE_VERA = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
AAPT2 = os.path.join(RADICE_VERA, "tools", "aapt2")
con_meta = sorted(glob.glob(os.path.join(RADICE_VERA, "apk", "clima", "*.apk")))
senza_meta = sorted(glob.glob(os.path.join(RADICE_VERA, "apk", "voice", "*.apk"))) or \
    sorted(glob.glob(os.path.join(RADICE_VERA, "apk", "studio-systemui", "*.apk")))
if not (os.path.exists(AAPT2) and con_meta and senza_meta):
    controlla("APK di prova e aapt2 presenti", False, "servono apk/clima, apk/voice e tools/aapt2")
else:
    import importlib
    importlib.reload(aggiorna)   # toglie le sostituzioni dei casi sopra (aggiorna_icona finta)
    tmp2 = tempfile.mkdtemp()
    try:
        aggiorna.RADICE = tmp2
        aggiorna.AAPT2 = AAPT2
        voce = {"sha256": "a" * 64}
        aggiorna.aggiorna_icona_giorno(voce, {"id": "clima", "repo": "ernestomicco2026-cell/HVAC-Clima-MG4"}, con_meta[0])
        f = os.path.join(tmp2, "icone", "clima-giorno.png")
        controlla("APK con meta-data: icona chiara fatta", voce.get("icona_giorno") == "icone/clima-giorno.png"
                  and os.path.getsize(f) > 0 and len(voce.get("icona_giorno_sha", "")) == 16, json.dumps(voce)[:120])
        prima = os.path.getmtime(f)
        aggiorna.aggiorna_icona_giorno(voce, {"id": "clima", "repo": "ernestomicco2026-cell/HVAC-Clima-MG4"}, con_meta[0])
        controlla("stesso APK: non rifatta", os.path.getmtime(f) == prima)
        v2 = {"sha256": "b" * 64}
        aggiorna.aggiorna_icona_giorno(v2, {"id": "voice", "repo": "ernestomicco2026-cell/Mg4-Voice"}, senza_meta[0])
        controlla("APK senza meta-data: nessuna icona chiara, catalogo aggiornato lo stesso",
                  "icona_giorno" not in v2 and v2.get("icona_giorno_da") == "apk:" + "b" * 64, json.dumps(v2))
        v3 = {"sha256": "c" * 64, "icona_giorno": "icone/terzi-giorno.png"}
        aggiorna.aggiorna_icona_giorno(v3, {"id": "terzi", "repo": "jamakr4/MG4-360-Camera-App"}, con_meta[0])
        controlla("app di altri autori: icona come è (nessuna chiara)", not any(k.startswith("icona_giorno") for k in v3),
                  json.dumps(v3))
        # caso sfuggito alla prima pubblicazione: icona di sempre gia' fatta con lo stesso APK → la chiara va fatta lo stesso
        src = open(aggiorna.__file__, encoding="utf-8").read()
        corpo = src[src.index("def aggiorna_icona("):src.index("def aggiorna_icona_giorno(")]
        controlla("icona chiara chiamata dal giro principale, non dentro aggiorna_icona",
                  "aggiorna_icona_giorno(" not in corpo and src.count("            aggiorna_icona_giorno(voce, a, file_abs)") == 1)
        # pulizia: le icone delle app tolte si cancellano, le chiare delle app rimaste no
        os.makedirs(os.path.join(tmp2, "apk"), exist_ok=True)
        for n in ("clima.png", "tolta.png", "tolta-giorno.png"):
            open(os.path.join(tmp2, "icone", n), "wb").write(b"x")
        json.dump({"apps": []}, open(os.path.join(tmp2, "apps.json"), "w"))
        fonti_finte = [{"id": "clima", "nome": "Clima", "repo": "x/y", "tipo": "json", "per": ["SWI68"]}]
        def senza_rete(*a, **k):
            raise RuntimeError("prova senza rete")
        aggiorna.richiesta = aggiorna.api_json = aggiorna.contenuto = senza_rete
        json.dump({"app": fonti_finte}, open(os.path.join(tmp2, "fonti.json"), "w"))
        try:
            aggiorna.main()
        except SystemExit:
            pass
        rimaste = sorted(os.listdir(os.path.join(tmp2, "icone")))
        controlla("pulizia: tolte le icone dell'app eliminata, restano clima e clima-giorno",
                  rimaste == ["clima-giorno.png", "clima.png"], str(rimaste))
    finally:
        shutil.rmtree(tmp2)

# ---------------------------------------------------------------- 0.4.7: elenco «versioni»
print("prova_aggiorna (0.4.7, elenco versioni)")
import importlib
importlib.reload(aggiorna)
tmp3 = tempfile.mkdtemp()
try:
    aggiorna.RADICE = tmp3
    nomi = [f"MG4Radio-0.1.{i}.apk" for i in range(1, 8)] + ["MG4Radio-bench.apk", "altro-0.9.9.apk", "latest.json"]
    scaricati = []

    def finto_api(percorso):
        assert percorso.endswith("/contents/releases"), percorso
        return [{"type": "file", "name": n, "path": "releases/" + n, "sha": "blob-" + n} for n in nomi]

    def finto_contenuto(repo, percorso):
        if percorso.endswith(".md"):
            return ("# MG4 Radio\n#### 0.1.6\n- **Corretto** il volume\n- DAB piu' stabile\n#### 0.1.5\n- altro\n"
                    "## English\n#### 0.1.6\n- Fixed volume\n").encode()
        scaricati.append(percorso)
        return b"PK" + percorso.encode()

    aggiorna.api_json = finto_api
    aggiorna.contenuto = finto_contenuto
    a = {"id": "radio", "repo": "ernestomicco2026-cell/MG4-Radio", "tipo": "json", "sconsigliate": ["0.1.7"]}
    voce = {"versione": "0.1.7", "file": "apk/radio/MG4Radio-0.1.7.apk"}
    v = aggiorna.elenco_versioni(a, voce, None, "apk/radio")
    controlla("ultime 5, sconsigliata 0.1.7 esclusa, altri file ignorati",
              [x["versione"] for x in v] == ["0.1.6", "0.1.5", "0.1.4", "0.1.3", "0.1.2"], str([x["versione"] for x in v]))
    controlla("campi: file in apk/radio/versioni, dimensione, sha256", all(x["file"].startswith("apk/radio/versioni/")
              and x["dimensione"] > 0 and len(x["sha256"]) == 64 and os.path.exists(os.path.join(tmp3, x["file"])) for x in v))
    controlla("note dal changelog (sezione italiana)", v[0]["note"] == "Corretto il volume DAB piu' stabile", v[0]["note"])
    n_prima = len(scaricati)
    v2 = aggiorna.elenco_versioni(a, voce, {"versioni": v}, "apk/radio")
    controlla("giro dopo: niente riscaricato", len(scaricati) == n_prima and [x["versione"] for x in v2] == [x["versione"] for x in v])
    nomi.append("MG4Radio-0.1.8.apk")
    v3 = aggiorna.elenco_versioni(a, dict(voce, versione="0.1.8", file="apk/radio/MG4Radio-0.1.8.apk"), {"versioni": v2}, "apk/radio")
    rimasti = sorted(os.listdir(os.path.join(tmp3, "apk/radio/versioni")))
    controlla("esce la 0.1.8: entra, la 0.1.2 esce e il suo file si cancella",
              [x["versione"] for x in v3][0] == "0.1.8" and "MG4Radio-0.1.2.apk" not in rimasti and len(rimasti) == 5, str(rimasti))
    a3 = {"id": "jamakr4-360", "repo": "jamakr4/MG4-360-Camera-App", "tipo": "release"}
    controlla("app di altri autori / tipo release: niente elenco", aggiorna.elenco_versioni(a3, voce, None, "apk/x") is None)
    a4 = {"id": "taskmanager", "repo": "ernestomicco2026-cell/mg4-taskmanager", "tipo": "json", "edizioni": [{}]}
    controlla("app con edizioni: niente elenco", aggiorna.elenco_versioni(a4, voce, None, "apk/x") is None)
    # lo Store: gli APK vecchi sono gia' in releases/ di questo repository (niente copia)
    os.makedirs(os.path.join(tmp3, "releases"))
    nomi[:] = [f"MG4Store-0.4.{i}.apk" for i in range(0, 8)]
    for n in nomi:
        open(os.path.join(tmp3, "releases", n), "wb").write(b"PK" + n.encode())
    scaricati.clear()
    vs = aggiorna.elenco_versioni({"id": "store", "repo": "ernestomicco2026-cell/Store", "tipo": "json"},
                                  {"versione": "0.4.7", "file": "apk/store/MG4Store-0.4.7.apk"}, None, "apk/store")
    controlla("Store: APK presi da releases/ di questo repository (niente scaricamenti), copie in apk/store/versioni",
              [x["file"] for x in vs][0] == "apk/store/versioni/MG4Store-0.4.7.apk" and not scaricati
              and len(os.listdir(os.path.join(tmp3, "apk/store/versioni"))) == 5, str([x["file"] for x in vs][:2]))
    # la pulizia dell'ultima versione non tocca la cartella versioni/ (prima era un os.remove su una cartella)
    src = open(aggiorna.__file__, encoding="utf-8").read()
    controlla("pulizia dell'ultima versione solo sui file", "if os.path.isfile(os.path.join(cartella, vecchio_file)):" in src)
    controlla("regole sconsigliate", aggiorna.sconsigliata("1.4.5", ["<2.0.0"]) and aggiorna.sconsigliata("0.6.5", ["<1.0.0", "0.6.5"])
              and not aggiorna.sconsigliata("1.0.0", ["<1.0.0"]) and not aggiorna.sconsigliata("2.0.1", ["<2.0.0", "1.4.6"]))
finally:
    shutil.rmtree(tmp3)

# 0.4.8: avviso fisso una volta sola nelle note (anche se cambia in fonti.json) e note senza resti di markdown
AVV = ("App di jamakr4, licenza GPL-3.0: non fa parte delle app di ernestomicco2026-cell. Solo per auto con "
       "telecamere 360°. Prima di disinstallarla usa Parking → Restore OEM camera dentro l'app, altrimenti la "
       "telecamera originale può restare spenta.")
doppia = "- Wheels. " + aggiorna.AVVISI_VECCHI[0] + " " + AVV
n1 = aggiorna.note_con_avviso(doppia, AVV, AVV)
controlla("nota con l'avviso vecchio e quello nuovo: resta un avviso solo", n1.count("App di jamakr4") == 1 and n1.endswith(AVV), n1[-60:])
n2 = aggiorna.note_con_avviso(aggiorna.note_con_avviso("note 0.8.14", AVV), AVV, AVV)
controlla("avviso aggiunto due giri di fila: una volta sola", n2 == "note 0.8.14 " + AVV)
controlla("avviso cambiato in fonti.json: quello del catalogo di prima si toglie",
          aggiorna.note_con_avviso("note X vecchio avviso.", "nuovo avviso.", "vecchio avviso.") == "note X nuovo avviso.")
controlla("senza avviso: note come sono", aggiorna.note_con_avviso("solo note", None, None) == "solo note")
src2 = open(aggiorna.__file__, encoding="utf-8").read()
controlla("note rifatte dalla fonte a ogni giro", 'voce["note"] = note_con_avviso(info.get("note"), a.get("avviso"), (prima or {}).get("avviso"))' in src2
          and 'if a.get("avviso"):   # avviso fisso' not in src2)
md = aggiorna.note_brevi("Correzioni. Vedi [CHANGELOG.md](CHANGELOG.md) --- `adb` acceso")
controlla("note senza markdown (link, ---, apici inversi)", md == "Correzioni. Vedi CHANGELOG.md adb acceso", md)

controlla("BETA fino alla 1.0.0 (MG4 Games)", aggiorna.ancora_beta({"beta": True, "beta_fino": "1.0.0"}, "0.7.6")
          and not aggiorna.ancora_beta({"beta": True, "beta_fino": "1.0.0"}, "1.0.0")
          and not aggiorna.ancora_beta({"beta": True, "beta_fino": "1.0.0"}, "1.2.0")
          and aggiorna.ancora_beta({"beta": True, "beta_fino": "1.0.0"}, "1.0.0-rc1")
          and aggiorna.ancora_beta({"beta": True}, "3.0.0") and not aggiorna.ancora_beta({}, "0.1.0"))

print(f"prova_aggiorna: {casi} casi, {len(errori)} errori")
sys.exit(1 if errori else 0)
