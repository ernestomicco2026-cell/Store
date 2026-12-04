#!/usr/bin/env bash
# Compila lo Store MG4 senza Gradle: testi -> aapt2 -> javac -> D8 -> firma (stessa chiave platform del launcher).
# Uso: ./build.sh
# Serve tools/app-key.txt con la chiave dello store (non inclusa nel repository): senza la chiave
# giusta l'app compila, ma il catalogo non risponde.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
T="$ROOT/tools"
APP="$ROOT/app"
OUT="$ROOT/build"
ANDROID_JAR="$T/android.jar"
KEYSTORE="${KEYSTORE:-$ROOT/keys/platform.p12}"
KEY_PASS="${KEY_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-platform}"

source "$ROOT/version.properties"   # VERSION_CODE, VERSION_NAME
OUT_NAME="MG4Store-$VERSION_NAME.apk"

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/tools"

echo "==> testi (8 lingue)"
python3 "$T/i18n.py"

echo "==> risorse (aapt2)"
"$T/aapt2" compile --dir "$APP/res" -o "$OUT/res/compiled.zip"
"$T/aapt2" link -I "$ANDROID_JAR" --manifest "$APP/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 28 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/res/compiled.zip"

echo "==> chiavi (Store e ponte dei log) e versione"
# Nessuna chiave e' nel repository e nessuna viene stampata. Diventano classi generate in build/ (esclusa da git),
# offuscate con XOR (solo per non lasciarle in chiaro nell'APK) e cancellate subito dopo la compilazione.
#   tools/app-key.txt                    -> AppKey.get()        chiave del Worker "store" (obbligatoria)
#   tools/log-token.txt / MG4_LOG_TOKEN  -> LogConfig.token()   chiave del ponte dei log: serve SOLO a consegnare log
#   tools/log-relay.txt / MG4_LOG_RELAY  -> LogConfig.relay()   indirizzo del ponte (https://...)
GEN="$OUT/gen/com/mg4/store"
trap 'rm -f "$GEN/AppKey.java" "$GEN/LogConfig.java"' EXIT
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
if not store:
    sys.exit("manca tools/app-key.txt (la chiave APP_KEY del Worker)")
write("AppKey", method("get", store))

tok, ftok = read("log-token.txt", "MG4_LOG_TOKEN")
relay, frelay = read("log-relay.txt", "MG4_LOG_RELAY")
tok = re.sub(r"[^A-Za-z0-9_\-]", "", tok)
relay = relay.rstrip("/")
github_tok = tok.startswith(("ghp_", "github_pat_", "gho_", "ghs_", "ghu_", "ghr_"))
if github_tok or (tok and tok == store):
    tok = ""   # mai un token GitHub nell'app, e la chiave dei log non e' quella dello Store
if not (re.fullmatch(r"https://[A-Za-z0-9.-]+(:[0-9]+)?", relay) and "api.github.com" not in relay):
    relay = ""
write("LogConfig", method("token", tok) + method("relay", relay))
write("BuildInfo", '    static final String VERSION = "%s";\n    static final int CODE = %d;\n' % (ver, int(code)))

print("    chiave Store: presente")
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
javac -nowarn -d "$OUT/tools" -cp "$T/d8.jar" "$T/src/Sign.java" 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT/tools:$T/d8.jar" Sign "$KEYSTORE" "$KEY_PASS" "$KEY_ALIAS" \
  "$OUT/unsigned.apk" "$OUT/$OUT_NAME" 2>&1 | grep -v 'Picked up' || true
test -f "$OUT/$OUT_NAME"
ls -la "$OUT/$OUT_NAME"
