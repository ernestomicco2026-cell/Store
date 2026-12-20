#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
"""Prova di tools/aggiorna.py per le voci "release" (0.4.5), senza rete e senza GitHub.

Casi: Release stabile presa, pre-release saltata (solo_stabili), impronta giusta, impronta sbagliata,
impronta assente (con solo_stabili: rifiutata; senza solo_stabili: accettata come prima), bozza saltata,
autore dal proprietario del repo / dal campo "autore" / Ernesto per le voci senza repo.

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

print(f"prova_aggiorna: {casi} casi, {len(errori)} errori")
sys.exit(1 if errori else 0)
