#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
# 0.4.6: prove senza Android delle regole nuove (0.4.8: anche officina comune e tema dal launcher) (classi senza import di Android, compilate con il JDK).
set -e
QUI="$(cd "$(dirname "$0")" && pwd)"
RADICE="$(cd "$QUI/../.." && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
S="$RADICE/app/java/com/mg4/store"
javac -encoding UTF-8 -d "$OUT" "$S/OfficinaRegole.java" "$S/TemaRegole.java" "$S/IconaScelta.java" "$S/NovitaRegole.java" "$S/VersioniRegole.java" "$S/MarciaRegole.java" "$S/CambioVersione.java" "$QUI/ProvaLogica.java"
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" com.mg4.store.ProvaLogica
