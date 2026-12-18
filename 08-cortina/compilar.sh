#!/bin/bash
# Compila el módulo en el teléfono, adentro de Arch, sin Gradle.
#   ./compilar.sh        arma y firma cortina.apk (no lo instala: ver README.md)
#
# Herramientas, todas para arm64 (las mismas con las que se compilan las otras apps del proyecto):
#   JAVA_HOME       Java 21, con javac, java y keytool en $JAVA_HOME/bin. Si no está, el javac del PATH.
#   AAPT2           aapt2. Si no está, el del PATH (el de Debian para arm64 anda).
#   ANDROID_JAR     android.jar de la plataforma 34.
#   D8_JAR          d8.jar de las build-tools de Google (es Java: anda en arm64).
#   APKSIGNER_JAR   apksigner.jar, de las mismas build-tools.
#   FIRMA           carpeta de la llave de firma (cortina.p12 y clave.txt). Si no hay llave, se crea una.
#                   Sin FIRMA va en firma/, acá adentro, que no entra a git.
# La API de Xposed 82 (libs/api-82.jar) se baja sola la primera vez y se comprueba su suma. Es solo para
# compilar: no va adentro del APK (la pone LSPosed en el teléfono).
set -euo pipefail

VERSION_CODE=3
AQUI="$(cd "$(dirname "$0")" && pwd)"
# la versión se escribe una sola vez, en Blancos.VERSION (sale también en el registro al enganchar)
VERSION_NAME=$(sed -n 's/.*static final String VERSION = "\([0-9.]*\)".*/\1/p' "$AQUI/src/dev/gauchito/cortina/Blancos.java")
[ -n "$VERSION_NAME" ] || { echo "No encontré Blancos.VERSION" >&2; exit 1; }

decir() { printf '\033[1;32m›\033[0m %s\n' "$*"; }
falta() { echo "Falta $1: ver el principio de compilar.sh" >&2; exit 1; }

if [ -z "${JAVA_HOME:-}" ]; then
  JAVAC=$(command -v javac) || falta "Java 21 (JAVA_HOME)"
  JAVA_HOME=$(dirname "$(dirname "$(readlink -f "$JAVAC")")")
fi
J="$JAVA_HOME/bin"
[ -x "$J/javac" ] && [ -x "$J/java" ] && [ -x "$J/keytool" ] || falta "Java 21 (JAVA_HOME)"
AAPT2="${AAPT2:-$(command -v aapt2 || true)}"
[ -n "$AAPT2" ] && [ -x "$AAPT2" ] || falta "aapt2 (AAPT2)"
for v in ANDROID_JAR D8_JAR APKSIGNER_JAR; do
  [ -f "${!v:-}" ] || falta "$v"
done

API="$AQUI/libs/api-82.jar"
API_URL="https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar"
API_SUMA="f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25"
FIRMA="${FIRMA:-$AQUI/firma}"
B="$AQUI/build"

if [ ! -f "$API" ]; then
  decir "Bajando la API de Xposed 82"
  mkdir -p "$AQUI/libs"
  curl -fL --progress-bar -o "$API.parcial" "$API_URL"
  echo "$API_SUMA  $API.parcial" | sha256sum -c --quiet \
    || { rm -f "$API.parcial"; echo "La API bajada no tiene la suma esperada" >&2; exit 1; }
  mv "$API.parcial" "$API"
fi
echo "$API_SUMA  $API" | sha256sum -c --quiet

if [ ! -f "$FIRMA/cortina.p12" ]; then
  decir "Llave de firma nueva en $FIRMA (una sola vez; si se pierde, la próxima versión no se instala encima)"
  mkdir -p "$FIRMA"; chmod 700 "$FIRMA"
  python3 -I -c 'import secrets; print(secrets.token_urlsafe(24), end="")' > "$FIRMA/clave.txt"
  chmod 600 "$FIRMA/clave.txt"
  "$J/keytool" -genkeypair -keystore "$FIRMA/cortina.p12" -storetype PKCS12 -alias cortina \
    -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Cortina neon" \
    -storepass:file "$FIRMA/clave.txt" 2>&1 | grep -v '^$' || true
  chmod 600 "$FIRMA/cortina.p12"
fi

rm -rf "$B"; mkdir -p "$B/clases" "$B/dex"

decir "Recursos y assets (aapt2)"
"$AAPT2" compile --dir "$AQUI/res" -o "$B/res.zip"
"$AAPT2" link -I "$ANDROID_JAR" --manifest "$AQUI/AndroidManifest.xml" -A "$AQUI/assets" \
  --min-sdk-version 34 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -o "$B/base.apk" "$B/res.zip"

decir "Java (javac)"
"$J/javac" -J-Xshare:auto --release 17 -encoding UTF-8 -Xlint:-options -nowarn \
  -classpath "$ANDROID_JAR:$API" -d "$B/clases" $(find "$AQUI/src" -name '*.java')

decir "Dex (d8), sin la API de Xposed adentro"
"$J/java" -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 34 \
  --lib "$ANDROID_JAR" --classpath "$API" --output "$B/dex" $(find "$B/clases" -name '*.class')
if python3 -I "$AQUI/herramientas/dex.py" "$B/dex/classes.dex" clases '^Lde/robv/' | grep -q .; then
  echo "La API de Xposed quedó adentro del dex: no tiene que estar" >&2; exit 1
fi

decir "Empaquetar y alinear"
python3 -I "$AQUI/empaquetar.py" "$B/base.apk" "$B/dex/classes.dex" "$B/sin-firma.apk"

decir "Firmar (apksigner)"
"$J/java" -jar "$APKSIGNER_JAR" sign --ks "$FIRMA/cortina.p12" --ks-type PKCS12 \
  --ks-key-alias cortina --ks-pass "file:$FIRMA/clave.txt" --v4-signing-enabled false \
  --out "$AQUI/cortina.apk" "$B/sin-firma.apk"
"$J/java" -jar "$APKSIGNER_JAR" verify --print-certs "$AQUI/cortina.apk" | grep -E 'SHA-256' | head -1
decir "Listo: $AQUI/cortina.apk ($(du -k "$AQUI/cortina.apk" | cut -f1) KB, versión $VERSION_NAME)"
