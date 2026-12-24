#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
"""Aggiorna lo store: legge fonti.json, controlla l'ultima versione di ogni app
nei repository GitHub e copia gli APK nuovi in apk/<id>/, poi riscrive apps.json.
Se un'app da' errore resta la versione precedente e si passa alla successiva."""

import glob, hashlib, json, os, re, subprocess, sys, tempfile, urllib.request, urllib.error

API = "https://api.github.com"
TOKEN = os.environ.get("GITHUB_TOKEN", "")
RADICE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# 0.4.5: proprietario delle app dell'ecosistema; le voci senza repository valgono come sue
ERNESTO = "ernestomicco2026-cell"


def autore(a):
    """0.4.5: autore della voce = campo "autore" di fonti.json, altrimenti il proprietario del repository,
    altrimenti (voci senza repository: locale, cartella senza repo) Ernesto."""
    if a.get("autore"):
        return a["autore"]
    repo = a.get("repo") or ""
    return repo.split("/")[0] if "/" in repo else ERNESTO


def impronta_github(asset):
    """0.4.5: sha256 che GitHub calcola per il file della Release (campo digest "sha256:<hex>"), oppure ""."""
    d = (asset.get("digest") or "").strip().lower()
    return d[7:] if d.startswith("sha256:") and len(d) == 71 else ""


def richiesta(url, accept="application/vnd.github+json"):
    h = {"Accept": accept, "User-Agent": "store-aggiorna"}
    if TOKEN:
        h["Authorization"] = "Bearer " + TOKEN
    with urllib.request.urlopen(urllib.request.Request(url, headers=h), timeout=120) as r:
        return r.read()


def api_json(percorso):
    return json.loads(richiesta(API + percorso))


def contenuto(repo, percorso):
    return richiesta(f"{API}/repos/{repo}/contents/{percorso}", "application/vnd.github.raw")


def chiave_versione(v):
    return [int(p) if p.isdigit() else p for p in re.split(r"(\d+)", v)]


def note_brevi(t):
    t = re.sub(r"\s+", " ", (t or "")).strip()
    return t[:600]


def trova_aapt2():
    for base in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"), "/usr/local/lib/android/sdk"):
        if base:
            c = sorted(glob.glob(os.path.join(base, "build-tools", "*", "aapt2")), key=chiave_versione)
            if c:
                return c[-1]
    return os.environ.get("AAPT2")


AAPT2 = trova_aapt2()


def trova_apksigner():
    for base in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"), "/usr/local/lib/android/sdk"):
        if base:
            c = sorted(glob.glob(os.path.join(base, "build-tools", "*", "apksigner")), key=chiave_versione)
            if c:
                return c[-1]
    return os.environ.get("APKSIGNER")


APKSIGNER = trova_apksigner()


def certificato(file_apk):
    """Impronta SHA-256 (esadecimale minuscolo) del certificato di firma dell'APK, oppure "" se non si riesce.
    Serve allo Store per scegliere l'edizione con la stessa firma di quella installata, senza scaricare l'APK.
    Prima apksigner (firme v1/v2/v3); se manca, openssl sul certificato della firma v1 (META-INF/*.RSA|DSA|EC)."""
    try:
        if APKSIGNER:
            out = subprocess.run([APKSIGNER, "verify", "--print-certs", file_apk], capture_output=True, text=True,
                                 timeout=120).stdout
            m = re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]{64})", out)
            if m:
                return m.group(1).lower()
        import zipfile
        with zipfile.ZipFile(file_apk) as z:
            firme = [n for n in z.namelist() if re.match(r"META-INF/[^/]+\.(RSA|DSA|EC)$", n)]
            if not firme:
                return ""
            blocco = z.read(firme[0])
        pem = subprocess.run(["openssl", "pkcs7", "-inform", "DER", "-print_certs"], input=blocco,
                             capture_output=True, timeout=60).stdout
        der = subprocess.run(["openssl", "x509", "-outform", "DER"], input=pem, capture_output=True, timeout=60).stdout
        return hashlib.sha256(der).hexdigest() if der else ""
    except Exception:
        return ""


def pacchetto(file_apk):
    """Nome del pacchetto e versione interna dell'APK (servono all'app per sapere cosa e' installato)."""
    if not AAPT2:
        return {}
    try:
        out = subprocess.run([AAPT2, "dump", "badging", file_apk], capture_output=True, text=True, timeout=60).stdout
        m = re.search(r"package: name='([^']+)' versionCode='(\d+)'", out)
        return {"pacchetto": m.group(1), "codice_versione": int(m.group(2))} if m else {}
    except Exception:
        return {}


def icona_repo(repo):
    """(sha, byte) di store-icon.png nella radice del repo, oppure (None, None)."""
    if not repo:
        return None, None
    try:
        meta = api_json(f"/repos/{repo}/contents/store-icon.png")
        return meta.get("sha"), lambda: contenuto(repo, "store-icon.png")
    except urllib.error.HTTPError:
        return None, None


def aggiorna_icona(voce, a, file_abs):
    """Rifa' icone/<id>.png solo se e' cambiato l'APK o lo store-icon.png del repo."""
    try:
        import icone
        sha_repo, leggi = icona_repo(a.get("repo"))
        origine = "repo:" + sha_repo if sha_repo else "apk:" + voce.get("sha256", "")
        rel = f"icone/{a['id']}.png"
        dest = os.path.join(RADICE, rel)
        if voce.get("icona") == rel and voce.get("icona_da") == origine and os.path.exists(dest):
            return
        if os.path.exists(dest):
            os.remove(dest)
        if icone.make(AAPT2, file_abs, dest, leggi() if leggi else None):
            voce["icona"] = rel
            voce["icona_da"] = origine
            voce["icona_sha"] = hashlib.sha256(open(dest, "rb").read()).hexdigest()[:16]
            print(f"ICONA  {a['id']} ({origine.split(':')[0]})")
        else:
            for k in ("icona", "icona_da", "icona_sha"):
                voce.pop(k, None)
    except Exception as e:
        print(f"ICONA  {a['id']}: non riuscita ({e})", file=sys.stderr)


def aggiorna_icona_giorno(voce, a, file_abs):
    """0.4.6: icone/<id>-giorno.png dall'icona chiara dichiarata nell'APK (meta-data mg4.icona_giorno). Si rifa' solo
    se cambia l'APK; le voci che non l'hanno ancora la ricevono al primo giro. Mai per le app di altri autori (le loro
    icone restano come sono). Se non riesce la voce resta senza icona_giorno: il catalogo si aggiorna lo stesso."""
    chiavi = ("icona_giorno", "icona_giorno_da", "icona_giorno_sha")
    try:
        import icone
        rel = f"icone/{a['id']}-giorno.png"
        dest = os.path.join(RADICE, rel)
        if autore(a) != ERNESTO:
            for k in chiavi:
                voce.pop(k, None)
            if os.path.exists(dest):
                os.remove(dest)
            return
        origine = "apk:" + voce.get("sha256", "")
        if voce.get("icona_giorno_da") == origine and (voce.get("icona_giorno") != rel or os.path.exists(dest)):
            return   # stesso APK: gia' fatta (o gia' visto che non ha il meta-data)
        if os.path.exists(dest):
            os.remove(dest)
        if icone.make_giorno(AAPT2, file_abs, dest):
            voce["icona_giorno"] = rel
            voce["icona_giorno_sha"] = hashlib.sha256(open(dest, "rb").read()).hexdigest()[:16]
            print(f"ICONA  {a['id']} chiara (meta-data)")
        else:
            voce.pop("icona_giorno", None)
            voce.pop("icona_giorno_sha", None)
        voce["icona_giorno_da"] = origine
    except Exception as e:
        for k in chiavi:
            voce.pop(k, None)
        print(f"ICONA  {a['id']} chiara: non riuscita ({e})", file=sys.stderr)


# ---------- le tre fonti ----------
def da_json(a):
    d = json.loads(contenuto(a["repo"], "releases/latest.json"))
    if a.get("chiave"):
        d = d[a["chiave"]]
    apk = d["apk"]
    note = note_brevi(d.get("notes"))
    if a.get("avviso"):   # avviso fisso dello Store, aggiunto alle note di ogni versione
        note = (note + " " + a["avviso"]).strip()
    return {"versione": str(d["version"]), "nome_file": apk.split("/")[-1],
            "note": note,
            "scarica": lambda: contenuto(a["repo"], apk)}


def da_cartella(a):
    rx = re.compile(a["file"])
    trovati = []
    for f in api_json(f"/repos/{a['repo']}/contents/releases"):
        m = rx.search(f["name"]) if f.get("type") == "file" else None
        if m:
            trovati.append((m.group(1) if m.groups() else f["name"], f))
    if not trovati:
        raise RuntimeError("nessun APK trovato in releases/")
    versione, f = max(trovati, key=lambda x: chiave_versione(x[0]))
    return {"versione": versione, "nome_file": f["name"], "note": "",
            "scarica": lambda: contenuto(a["repo"], f["path"])}


def da_release(a):
    rx = re.compile(a["file"])
    for rel in api_json(f"/repos/{a['repo']}/releases?per_page=20"):
        if rel.get("draft"):
            continue
        if a.get("solo_stabili") and rel.get("prerelease"):   # 0.4.5: le pre-release non entrano
            continue
        for asset in rel.get("assets", []):
            if rx.search(asset["name"]):
                m = re.search(r"\d[\w.\-]*", rel["tag_name"])
                info = {"versione": m.group(0) if m else rel["tag_name"], "nome_file": asset["name"],
                        "note": note_brevi(rel.get("body")),
                        "impronta": impronta_github(asset),
                        "scarica": lambda u=asset["url"]: richiesta(u, "application/octet-stream")}
                # 0.4.5: con solo_stabili l'impronta di GitHub e' obbligatoria (si confronta dopo lo scaricamento)
                if a.get("solo_stabili") and not info["impronta"]:
                    raise RuntimeError(f"{rel['tag_name']}: GitHub non da' l'impronta sha256 del file, versione non accettata")
                # 0.4.2: app con piu' edizioni (es. Task Manager normale e di sistema, firme diverse): tutte dalla
                # stessa Release. La prima edizione e' quella principale (campi file/dimensione/sha256 di sempre).
                if a.get("edizioni"):
                    info["edizioni"] = []
                    for ed in a["edizioni"]:
                        rxe = re.compile(ed["file"])
                        trovato = next((x for x in rel.get("assets", []) if rxe.search(x["name"])), None)
                        if not trovato:
                            raise RuntimeError(f"edizione {ed['nome']}: file non trovato nella Release")
                        info["edizioni"].append({"nome": ed["nome"], "nome_file": trovato["name"],
                                                 "scarica": lambda u=trovato["url"]: richiesta(u, "application/octet-stream")})
                return info
    raise RuntimeError("nessuna release con il file cercato")


def da_locale(a):
    """APK caricato a mano direttamente nello Store, in apk/<id>/ (resta finche' la voce e' in fonti.json)."""
    cartella = os.path.join(RADICE, "apk", a["id"])
    apk = sorted(f for f in os.listdir(cartella) if f.endswith(".apk")) if os.path.isdir(cartella) else []
    if not apk:
        raise RuntimeError("nessun APK in apk/" + a["id"])
    percorso = os.path.join(cartella, apk[-1])
    versione = a.get("versione", "")
    if AAPT2 and not versione:
        out = subprocess.run([AAPT2, "dump", "badging", percorso], capture_output=True, text=True, timeout=60).stdout
        m = re.search(r"versionName='([^']*)'", out)
        versione = m.group(1) if m else ""
    return {"versione": versione or "1", "nome_file": apk[-1], "note": a.get("note", ""),
            "scarica": lambda: open(percorso, "rb").read()}


FONTI = {"json": da_json, "cartella": da_cartella, "release": da_release, "locale": da_locale}


def edizioni_complete(prima, info):
    """True se la voce di prima ha gia' tutte le edizioni giuste (stessi file, presenti, con il certificato).
    Per le app senza edizioni e' sempre True."""
    if not info.get("edizioni"):
        return True
    if not prima:
        return False
    vecchie = prima.get("edizioni") or []
    if [e.get("file") for e in vecchie] != [f"apk/{prima['id']}/{e['nome_file']}" for e in info["edizioni"]]:
        return False
    return all(e.get("certificato") and os.path.exists(os.path.join(RADICE, e["file"])) for e in vecchie)


def scarica_edizioni(a, info, cartella):
    """0.4.2: scarica tutte le edizioni nella cartella dell'app (tiene solo l'ultima versione) e prepara la voce:
    campi di sempre (file, dimensione, sha256) = prima edizione, per gli Store vecchi; piu' "edizioni" con
    l'impronta del certificato di ciascuna, per scegliere quella con la stessa firma dell'app installata."""
    dati = []
    for ed in info["edizioni"]:
        b = ed["scarica"]()
        if not b.startswith(b"PK"):
            raise RuntimeError(f"edizione {ed['nome']}: il file scaricato non e' un APK")
        dati.append((ed, b))
    os.makedirs(cartella, exist_ok=True)
    for vecchio_file in os.listdir(cartella):   # tiene solo l'ultima versione
        os.remove(os.path.join(cartella, vecchio_file))
    edizioni = []
    for ed, b in dati:
        rel = f"apk/{a['id']}/{ed['nome_file']}"
        ab = os.path.join(RADICE, rel)
        open(ab, "wb").write(b)
        cert = certificato(ab)
        if not cert:
            raise RuntimeError(f"edizione {ed['nome']}: certificato non leggibile")
        edizioni.append({"nome": ed["nome"], "file": rel, "dimensione": len(b),
                         "sha256": hashlib.sha256(b).hexdigest(), "certificato": cert})
    principale = edizioni[0]
    voce = {"id": a["id"], "versione": info["versione"], "file": principale["file"],
            "dimensione": principale["dimensione"], "sha256": principale["sha256"], "note": info["note"],
            "edizioni": edizioni}
    voce.update(pacchetto(os.path.join(RADICE, principale["file"])))
    return voce


def main():
    fonti = json.load(open(os.path.join(RADICE, "fonti.json"), encoding="utf-8"))["app"]
    percorso_cat = os.path.join(RADICE, "apps.json")
    try:
        vecchio = {x["id"]: x for x in json.load(open(percorso_cat, encoding="utf-8"))["apps"]}
    except (OSError, ValueError, KeyError):
        vecchio = {}

    nuovo, errori = [], 0
    for a in fonti:
        prima = vecchio.get(a["id"])
        try:
            info = FONTI[a["tipo"]](a)
            cartella = os.path.join(RADICE, "apk", a["id"])
            file_rel = f"apk/{a['id']}/{info['nome_file']}"
            file_abs = os.path.join(RADICE, file_rel)

            edizioni_ok = edizioni_complete(prima, info)
            if prima and prima.get("versione") == info["versione"] and prima.get("file") == file_rel \
                    and os.path.exists(file_abs) and edizioni_ok:
                voce = dict(prima)
            elif info.get("edizioni"):
                voce = scarica_edizioni(a, info, cartella)
                print(f"NUOVA  {a['id']} {info['versione']} ({len(info['edizioni'])} edizioni)")
            else:
                dati = info["scarica"]()
                if not dati.startswith(b"PK"):
                    raise RuntimeError("il file scaricato non e' un APK")
                os.makedirs(cartella, exist_ok=True)
                for vecchio_file in os.listdir(cartella):   # tiene solo l'ultima versione
                    os.remove(os.path.join(cartella, vecchio_file))
                sha = hashlib.sha256(dati).hexdigest()
                if info.get("impronta") and sha != info["impronta"]:   # 0.4.5: file diverso da quello di GitHub
                    raise RuntimeError(f"{info['versione']}: sha256 {sha[:12]}… diverso dall'impronta di GitHub "
                                       f"{info['impronta'][:12]}…, versione non accettata")
                open(file_abs, "wb").write(dati)
                voce = {"id": a["id"], "versione": info["versione"], "file": file_rel,
                        "dimensione": len(dati), "sha256": hashlib.sha256(dati).hexdigest(),
                        "note": info["note"]}
                voce.update(pacchetto(file_abs))
                print(f"NUOVA  {a['id']} {info['versione']}")
            if "pacchetto" not in voce:
                voce.update(pacchetto(file_abs))
            if not a.get("edizioni"):
                voce.pop("edizioni", None)   # edizioni tolte da fonti.json: si torna al solo file principale
            voce.update({"nome": a["nome"], "per": a.get("per", []), "repo": a["repo"]})
            # 0.4.5: autore (sezione nello Store) e, per le app di altri autori, licenza e certificato di firma:
            # lo Store ricorda la firma alla prima installazione e aggiorna solo se resta la stessa
            voce["autore"] = autore(a)
            if a.get("licenza"):
                voce["licenza"] = a["licenza"]
            else:
                voce.pop("licenza", None)
            if voce["autore"] != ERNESTO and not voce.get("certificato"):
                cert = certificato(file_abs)
                if not cert:
                    raise RuntimeError("app di un altro autore: certificato di firma non leggibile")
                voce["certificato"] = cert
            if a.get("avviso") and a["avviso"] not in (voce.get("note") or ""):   # (per il tipo json lo fa gia' da_json)
                voce["note"] = ((voce.get("note") or "") + " " + a["avviso"]).strip()
            # 0.4.5: l'avviso anche a parte, cosi' lo Store che lo mostra gia' tradotto non lo ripete nelle note
            if a.get("avviso"):
                voce["avviso"] = a["avviso"]
            else:
                voce.pop("avviso", None)
            if a.get("beta"):
                voce["beta"] = True      # etichetta BETA nello Store
            else:
                voce.pop("beta", None)
            if a.get("alpha"):
                voce["alpha"] = True     # 0.4.0: etichetta ALPHA e conferma prima di installare (vale piu' di BETA)
            else:
                voce.pop("alpha", None)
            if a.get("nascosta"):
                # resta nello Store (APK e icona) ma non compare sulle auto
                print(f"NASCOSTA {a['id']}")
                continue
            aggiorna_icona(voce, a, file_abs)
            # 0.4.6: a parte, cosi' parte anche quando l'icona di sempre non cambia (APK gia' presenti)
            aggiorna_icona_giorno(voce, a, file_abs)
            if a.get("richiede"):
                voce["richiede"] = a["richiede"]
            else:
                voce.pop("richiede", None)
            nuovo.append(voce)
        except Exception as e:
            errori += 1
            print(f"ERRORE {a['id']}: {e}", file=sys.stderr)
            if prima and not a.get("nascosta"):
                nuovo.append(prima)

    # toglie le cartelle delle app eliminate da fonti.json
    ids = {a["id"] for a in fonti}
    base = os.path.join(RADICE, "apk")
    for d in (os.listdir(base) if os.path.isdir(base) else []):
        if d not in ids:
            for f in os.listdir(os.path.join(base, d)):
                os.remove(os.path.join(base, d, f))
            os.rmdir(os.path.join(base, d))

    # toglie le icone delle app eliminate
    cart_icone = os.path.join(RADICE, "icone")
    for f in (os.listdir(cart_icone) if os.path.isdir(cart_icone) else []):
        nome = f[:-4]
        if nome.endswith("-giorno"):   # 0.4.6: icona chiara della stessa app
            nome = nome[:-len("-giorno")]
        if nome not in ids:
            os.remove(os.path.join(cart_icone, f))

    testo = json.dumps({"versione_catalogo": 1, "apps": nuovo}, ensure_ascii=False, indent=2) + "\n"
    open(percorso_cat, "w", encoding="utf-8").write(testo)
    print(f"Fatto: {len(nuovo)} app, {errori} errori")


if __name__ == "__main__":
    main()
