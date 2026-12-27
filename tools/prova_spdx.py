#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
"""Prova della regola comune sulla licenza (0.4.5): ogni file di codice scritto per il progetto (.java, .kt, .py,
.sh, build.sh, script in tools/ e prove) ha in cima la riga SPDX della GNU GPL-3.0 o successive e quella del
copyright (dopo la riga #! se c'e'). I file di terzi sono esclusi dall'elenco qui sotto.

0.4.6: controlla anche che il nome e cognome di chi ha creato il progetto non compaia nel codice, nei testi
dell'app, nel catalogo e nel README (solo l'account GitHub ernestomicco2026-cell). Escluso CLAUDE.md, che lo nomina
come persona che decide.

Uso: python3 tools/prova_spdx.py   (finisce con "prova_spdx: N file, 0 errori" e codice 0)
"""
import os, subprocess, sys

RADICE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ESTENSIONI = (".java", ".kt", ".py", ".sh")
# File di terzi (tengono la loro intestazione e la loro licenza): oggi lo Store non ne ha.
TERZI = set()
SPDX = "SPDX-License-Identifier: GPL-3.0-or-later"
# Il nome si compone a pezzi, così questo file non lo contiene.
NOME = "Ernesto" + " " + "Micco"
SENZA_NOME = {"CLAUDE.md", "LICENSE"}
TESTO = (".java", ".kt", ".py", ".sh", ".json", ".md", ".xml", ".txt", ".properties", ".yml", ".html")
COPY = "Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi"


def file_di_codice():
    out = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard"], cwd=RADICE,
                         capture_output=True, text=True).stdout.split()
    return sorted(f for f in out if (f.endswith(ESTENSIONI) or f == "build.sh") and f not in TERZI
                  and not f.startswith(("build/", "app/res/")))


def file_di_testo():
    out = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard"], cwd=RADICE,
                         capture_output=True, text=True).stdout.split()
    return sorted(f for f in out if (f.endswith(TESTO) or f == "build.sh") and os.path.basename(f) not in SENZA_NOME
                  and not f.startswith("build/"))


def controlla_nome():
    """Elenco dei file che contengono nome e cognome (maiuscole e minuscole indifferenti)."""
    trovati = []
    for f in file_di_testo():
        try:
            testo = open(os.path.join(RADICE, f), encoding="utf-8").read()
        except (UnicodeDecodeError, OSError):
            continue
        if NOME.lower() in testo.lower():
            trovati.append(f)
    return trovati


def main():
    errori = []
    files = file_di_codice()
    for f in files:
        righe = open(os.path.join(RADICE, f), encoding="utf-8").read().split("\n")
        if righe and righe[0].startswith("#!"):
            righe = righe[1:]
        com = "#" if f.endswith((".py", ".sh")) else "//"
        if len(righe) < 2 or righe[0] != f"{com} {SPDX}" or righe[1] != f"{com} {COPY}":
            errori.append(f)
            print("  ✗ " + f)
    # 0.4.7: niente avvio prima dello sblocco dell'utente (crash di MG4 Radio 0.1.7 all'accensione)
    man = open(os.path.join(RADICE, "app", "AndroidManifest.xml"), encoding="utf-8").read()
    for vietato in ("directBootAware", "LOCKED_BOOT_COMPLETED"):
        if vietato in man:
            errori.append("AndroidManifest.xml")
            print("  ✗ " + vietato + " nel manifest: lo Store partirebbe prima dello sblocco")
    nomi = controlla_nome()
    for f in nomi:
        errori.append(f)
        print("  ✗ nome e cognome in " + f)
    print(f"prova_spdx: {len(files)} file, nome assente in {len(file_di_testo()) - len(nomi)} file di testo, "
          f"{len(errori)} errori")
    return 1 if errori else 0


if __name__ == "__main__":
    sys.exit(main())
