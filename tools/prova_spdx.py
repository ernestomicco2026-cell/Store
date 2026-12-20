#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
"""Prova della regola comune sulla licenza (0.4.5): ogni file di codice scritto per il progetto (.java, .kt, .py,
.sh, build.sh, script in tools/ e prove) ha in cima la riga SPDX della GNU GPL-3.0 o successive e quella del
copyright (dopo la riga #! se c'e'). I file di terzi sono esclusi dall'elenco qui sotto.

Uso: python3 tools/prova_spdx.py   (finisce con "prova_spdx: N file, 0 errori" e codice 0)
"""
import os, subprocess, sys

RADICE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ESTENSIONI = (".java", ".kt", ".py", ".sh")
# File di terzi (tengono la loro intestazione e la loro licenza): oggi lo Store non ne ha.
TERZI = set()
SPDX = "SPDX-License-Identifier: GPL-3.0-or-later"
COPY = "Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi"


def file_di_codice():
    out = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard"], cwd=RADICE,
                         capture_output=True, text=True).stdout.split()
    return sorted(f for f in out if (f.endswith(ESTENSIONI) or f == "build.sh") and f not in TERZI
                  and not f.startswith(("build/", "app/res/")))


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
    print(f"prova_spdx: {len(files)} file, {len(errori)} errori")
    return 1 if errori else 0


if __name__ == "__main__":
    sys.exit(main())
