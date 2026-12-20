#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright © 2026 ernestomicco2026-cell e gli autori dei contributi
# Compila lo Store MG4 senza Gradle: testi -> aapt2 -> javac -> D8 -> firma (stessa chiave platform del launcher).
# Uso: ./build.sh
# tools/app-key.txt (chiave del Worker "store", non inclusa nel repository): senza, l'APK compila lo stesso ma
# non parla con il Worker store e non manda i log (va bene solo per provare la grafica).
# Se mancano tools/android.jar, tools/d8.jar (o la libreria di firma apksig) li scarica da Google con controllo sha256.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
T="$ROOT/tools"
APP="$ROOT/app"
OUT="$ROOT/build"
ANDROID_JAR="$T/android.jar"
KEYSTORE="${KEYSTORE:-$ROOT/keys/platform.p12}"
# La chiave comune delle app MG4 NON sta nel repository (vedi .gitignore): sta solo nell'Occorrente.
# Se manca ci si ferma subito. Mai generarne una nuova: le auto non aggiornerebbero più l'app.
if [ ! -f "$KEYSTORE" ]; then
  echo "ERRORE: manca la chiave di firma $KEYSTORE"
  echo "        Copiala da ProgettiMG4/Launcher/SWI68/Occorrente/segreti/platform.p12 in keys/platform.p12."
  echo "        Deve avere SHA-256 aba9e0b85fc8a87c50d0d37df6dd18eebbabd0764273337f435b99b783f7c18c."
  echo "        Non generarne una nuova: con una firma diversa l'app non si aggiorna più sulle auto."
  exit 1
fi
KEY_PASS="${KEY_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-platform}"

source "$ROOT/version.properties"   # VERSION_CODE, VERSION_NAME
OUT_NAME="MG4Store-$VERSION_NAME.apk"

# --- strumenti esterni (esclusi da git): se mancano li scarico dalle fonti ufficiali Google ---
# Versioni fissate e hash SHA-256 controllati. D8 8.5.35 è la versione usata per gli APK già pubblicati.
PLATFORM_URL="https://dl.google.com/android/repository/platform-28_r06.zip"
PLATFORM_SHA256="8452dbbf9668a428abb243c4f02a943b7aa83af3cca627629a15c4c09f28e7bd"
ANDROID_JAR_SHA256="d20853d289a5161d9cf1c1268d7923076487d4fa68c970b0733e2d5a0ccfc3c5"
R8_VERSION="8.5.35"
R8_URL="https://dl.google.com/dl/android/maven2/com/android/tools/r8/$R8_VERSION/r8-$R8_VERSION.jar"
R8_SHA256="4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294"
# libreria di firma (serve solo se d8.jar non la contiene già)
APKSIG_VERSION="8.5.2"
APKSIG_URL="https://dl.google.com/dl/android/maven2/com/android/tools/build/apksig/$APKSIG_VERSION/apksig-$APKSIG_VERSION.jar"
APKSIG_SHA256="c4f6fdf2148490296f422a7eb37647ea11d1c3b02f1f2349c33ce257f3c29b1f"

manca_strumento() {  # $1 = file da allegare, $2 = descrizione
  echo
  echo "ERRORE: non riesco a procurarmi tools/$1."
  echo "  Allega il file tools/$1 ($2) e rilancia ./build.sh."
  exit 1
}

hash_ok() {  # $1 = file, $2 = sha256 atteso
  [ "$(sha256sum "$1" | cut -d' ' -f1)" = "$2" ]
}

TMP_DL="$(mktemp -d)"
trap 'rm -rf "$TMP_DL"' EXIT   # (0.4.4) sostituito piu' sotto da una trap che pulisce anche le chiavi

if [ ! -f "$T/android.jar" ]; then
  echo "==> tools/android.jar mancante: scarico la piattaforma Android API 28 (platform-28_r06)"
  if curl -fsSL --retry 3 -o "$TMP_DL/platform.zip" "$PLATFORM_URL" \
     && hash_ok "$TMP_DL/platform.zip" "$PLATFORM_SHA256" \
     && unzip -q -o "$TMP_DL/platform.zip" android-9/android.jar -d "$TMP_DL" \
     && hash_ok "$TMP_DL/android-9/android.jar" "$ANDROID_JAR_SHA256"; then
    mv "$TMP_DL/android-9/android.jar" "$T/android.jar"
    echo "    android.jar scaricato e verificato"
  else
    manca_strumento "android.jar" "android.jar della piattaforma Android API 28, dall'Android SDK"
  fi
fi

if [ ! -f "$T/d8.jar" ]; then
  echo "==> tools/d8.jar mancante: scarico R8/D8 $R8_VERSION da Google Maven"
  if curl -fsSL --retry 3 -o "$TMP_DL/r8.jar" "$R8_URL" \
     && hash_ok "$TMP_DL/r8.jar" "$R8_SHA256"; then
    mv "$TMP_DL/r8.jar" "$T/d8.jar"
    echo "    d8.jar scaricato e verificato"
  else
    manca_strumento "d8.jar" "D8/R8 $R8_VERSION, com.android.tools:r8 da Google Maven"
  fi
fi

SIGN_CP="$T/d8.jar"
if ! unzip -l "$T/d8.jar" 'com/android/apksig/ApkSigner.class' >/dev/null 2>&1; then
  if [ ! -f "$T/apksig.jar" ]; then
    echo "==> tools/apksig.jar mancante: scarico apksig $APKSIG_VERSION da Google Maven"
    if curl -fsSL --retry 3 -o "$TMP_DL/apksig.jar" "$APKSIG_URL" \
       && hash_ok "$TMP_DL/apksig.jar" "$APKSIG_SHA256"; then
      mv "$TMP_DL/apksig.jar" "$T/apksig.jar"
      echo "    apksig.jar scaricato e verificato"
    else
      manca_strumento "apksig.jar" "libreria di firma com.android.tools.build:apksig da Google Maven"
    fi
  fi
  SIGN_CP="$T/d8.jar:$T/apksig.jar"
fi

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/tools"

echo "==> testi (8 lingue)"
python3 "$T/i18n.py"

echo "==> risorse (aapt2)"
"$T/aapt2" compile --dir "$APP/res" -o "$OUT/res/compiled.zip"
# 0.4.5: il testo completo della licenza (copia di LICENSE) va dentro l'APK, in assets/
mkdir -p "$OUT/assets"
cp "$ROOT/LICENSE" "$OUT/assets/LICENSE"
"$T/aapt2" link -I "$ANDROID_JAR" --manifest "$APP/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 28 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -A "$OUT/assets" \
  --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/res/compiled.zip"

echo "==> chiavi (Store e ponte dei log) e versione"
# Nessuna chiave e' nel repository e nessuna viene stampata. Diventano classi generate in build/ (esclusa da git),
# offuscate con XOR (solo per non lasciarle in chiaro nell'APK) e cancellate subito dopo la compilazione.
#   tools/app-key.txt                    -> AppKey.get()        chiave del Worker "store" (senza: APK solo di prova)
#   tools/log-token.txt / MG4_LOG_TOKEN  -> LogConfig.token()   chiave del ponte dei log: serve SOLO a consegnare log
#   tools/log-relay.txt / MG4_LOG_RELAY  -> LogConfig.relay()   indirizzo del ponte (https://...)
GEN="$OUT/gen/com/mg4/store"
trap 'rm -f "$GEN/AppKey.java" "$GEN/LogConfig.java"; rm -rf "$TMP_DL"' EXIT
python3 - "$T" "$GEN" "$VERSION_NAME" "$VERSION_CODE" <<'PY'
import os, random, re, sys
t, dst, ver, code = sys.argv[1:5]

def read(name, env=None):
    p = os.path.join(t, name)
    if os.path.exists(p):
        return open(p).read().strip(), "tools/" + name
    return (os.environ.get(env, "").strip(), "variabile " + env) if env else ("", "")

def method(name, s):
    key = [random.randrange(1, 255) for _ in s] or [0]
    enc = [ord(ch) ^ key[i] for i, ch in enumerate(s)]
    n = name.upper()
    return ("    private static final int[] %s_A = {%s};\n    private static final int[] %s_B = {%s};\n"
            "    static String %s() {\n        char[] c = new char[%s_A.length];\n"
            "        for (int i = 0; i < %s_A.length; i++) c[i] = (char) (%s_A[i] ^ %s_B[i]);\n        return new String(c);\n    }\n"
            % (n, ",".join(map(str, enc)), n, ",".join(map(str, key[:len(enc)])), name, n, n, n, n))

def write(cls, body):
    os.makedirs(dst, exist_ok=True)
    open(os.path.join(dst, cls + ".java"), "w").write(
        "package com.mg4.store;\n\n/** Generato da build.sh: non modificare, non salvare in git. */\n"
        "final class %s {\n    private %s() {}\n%s}\n" % (cls, cls, body))

store, _ = read("app-key.txt")
store = re.sub(r"[^A-Za-z0-9]", "", store)
write("AppKey", method("get", store))

tok, ftok = read("log-token.txt", "MG4_LOG_TOKEN")
relay, frelay = read("log-relay.txt", "MG4_LOG_RELAY")
tok = re.sub(r"[^A-Za-z0-9_\-]", "", tok)
relay = relay.rstrip("/")
github_tok = tok.startswith(("ghp_", "github_pat_", "gho_", "ghs_", "ghu_", "ghr_"))
if github_tok or (tok and tok == store):
    tok = ""   # mai un token GitHub nell'app, e la chiave dei log non e' quella dello Store
if not store:
    tok, relay = "", ""   # APK senza chiave dello Store = APK di prova: niente log nelle cartelle vere
if not (re.fullmatch(r"https://[A-Za-z0-9.-]+(:[0-9]+)?", relay) and "api.github.com" not in relay):
    relay = ""
write("LogConfig", method("token", tok) + method("relay", relay))
write("BuildInfo", '    static final String VERSION = "%s";\n    static final int CODE = %d;\n' % (ver, int(code)))

if store:
    print("    chiave Store: presente")
else:
    print("    ATTENZIONE: manca tools/app-key.txt. Compilo lo stesso con la chiave vuota, ma")
    print("    questo APK non parla con il Worker store e non manda i log.")
if github_tok:
    print("    ATTENZIONE: tools/log-token.txt contiene un token GitHub, non la chiave del ponte: NON lo metto nell'APK.")
print("    chiave log:   " + ("presente (da %s)" % ftok if tok else "ASSENTE"))
print("    ponte log:    " + ("presente (da %s)" % frelay if relay else "ASSENTE o non valido"))
if not tok or not relay:
    print("    Compilo lo stesso, ma questo APK NON inviera' i log.")
PY

echo "==> java (javac, bytecode 8)"
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
if ! javac -nowarn -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR" \
     -d "$OUT/classes" @"$OUT/sources.txt" > "$OUT/javac.log" 2>&1; then
  grep -v 'Picked up JAVA_TOOL_OPTIONS' "$OUT/javac.log"
  echo "compilazione fallita"; exit 1
fi
rm -f "$GEN/AppKey.java" "$GEN/LogConfig.java"   # non lascio in giro i sorgenti con le chiavi
grep -v -E '^(Picked up JAVA_TOOL_OPTIONS|Note: )' "$OUT/javac.log" || true

echo "==> dex (D8)"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
java -cp "$T/d8.jar" com.android.tools.r8.D8 --release --min-api 26 \
  --lib "$ANDROID_JAR" --output "$OUT/dex" @"$OUT/classes.txt" 2>&1 | grep -v 'Picked up JAVA_TOOL_OPTIONS' || true
test -f "$OUT/dex/classes.dex" || { echo "D8 fallito"; exit 1; }

echo "==> pacchetto"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -X "$OUT/unsigned.apk" classes*.dex)

echo "==> firma"
javac -nowarn -d "$OUT/tools" -cp "$SIGN_CP" "$T/src/Sign.java" 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT/tools:$SIGN_CP" Sign "$KEYSTORE" "$KEY_PASS" "$KEY_ALIAS" \
  "$OUT/unsigned.apk" "$OUT/$OUT_NAME" 2>&1 | grep -v 'Picked up' || true
test -f "$OUT/$OUT_NAME"
ls -la "$OUT/$OUT_NAME"
