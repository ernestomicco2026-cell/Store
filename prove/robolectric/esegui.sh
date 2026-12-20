#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
# Prove Robolectric dello Store (0.4.5). Prima ./build.sh (servono build/gen, build/base.apk, build/assets).
# Le due librerie androidx.test esistono solo come .aar su Google Maven: qui si scaricano (con controllo sha256),
# se ne estrae classes.jar in lib/ (esclusa da git) e poi Maven esegue le prove e scrive gli screenshot.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p lib
scarica() {   # percorso su Google Maven, sha256 dell'.aar, nome del jar
  local url="https://dl.google.com/dl/android/maven2/$1" sha="$2" jar="lib/$3"
  [ -f "$jar" ] && return 0
  local tmp; tmp="$(mktemp -d)"
  curl -fsSL -o "$tmp/x.aar" "$url"
  echo "$sha  $tmp/x.aar" | sha256sum -c --quiet - || { echo "ERRORE: sha256 diverso per $1"; exit 1; }
  unzip -p "$tmp/x.aar" classes.jar > "$jar"
  rm -rf "$tmp"
}
scarica androidx/test/monitor/1.7.2/monitor-1.7.2.aar \
  868cc120d10d024b886fa157e1e1eaee0e6a8e5d55e7f765ef41d8fc0fea775b monitor-1.7.2.jar
scarica androidx/test/espresso/espresso-idling-resource/3.6.1/espresso-idling-resource-3.6.1.aar \
  bc63a8780f1c707724e389f530cb2e1a6847da97f6a8114604c002aba2fd86ca espresso-idling-resource-3.6.1.jar
mvn -q -B test
