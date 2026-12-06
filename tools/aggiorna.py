#!/usr/bin/env python3
"""Aggiorna lo store: legge fonti.json, controlla l'ultima versione di ogni app
nei repository GitHub e copia gli APK nuovi in apk/<id>/, poi riscrive apps.json.
Se un'app da' errore resta la versione precedente e si passa alla successiva."""

import glob, hashlib, json, os, re, subprocess, sys, tempfile, urllib.request, urllib.error

API = "https://api.github.com"
TOKEN = os.environ.get("GITHUB_TOKEN", "")
RADICE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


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
        for asset in rel.get("assets", []):
            if rx.search(asset["name"]):
                m = re.search(r"\d[\w.\-]*", rel["tag_name"])
                return {"versione": m.group(0) if m else rel["tag_name"], "nome_file": asset["name"],
                        "note": note_brevi(rel.get("body")),
                        "scarica": lambda u=asset["url"]: richiesta(u, "application/octet-stream")}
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

            if prima and prima.get("versione") == info["versione"] and prima.get("file") == file_rel \
                    and os.path.exists(file_abs):
                voce = dict(prima)
            else:
                dati = info["scarica"]()
                if not dati.startswith(b"PK"):
                    raise RuntimeError("il file scaricato non e' un APK")
                os.makedirs(cartella, exist_ok=True)
                for vecchio_file in os.listdir(cartella):   # tiene solo l'ultima versione
                    os.remove(os.path.join(cartella, vecchio_file))
                open(file_abs, "wb").write(dati)
                voce = {"id": a["id"], "versione": info["versione"], "file": file_rel,
                        "dimensione": len(dati), "sha256": hashlib.sha256(dati).hexdigest(),
                        "note": info["note"]}
                voce.update(pacchetto(file_abs))
                print(f"NUOVA  {a['id']} {info['versione']}")
            if "pacchetto" not in voce:
                voce.update(pacchetto(file_abs))
            voce.update({"nome": a["nome"], "per": a.get("per", []), "repo": a["repo"]})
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
        if f[:-4] not in ids:
            os.remove(os.path.join(cart_icone, f))

    testo = json.dumps({"versione_catalogo": 1, "apps": nuovo}, ensure_ascii=False, indent=2) + "\n"
    open(percorso_cat, "w", encoding="utf-8").write(testo)
    print(f"Fatto: {len(nuovo)} app, {errori} errori")


if __name__ == "__main__":
    main()
