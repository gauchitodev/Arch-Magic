#!/bin/bash
# Mira, sin LSPosed y sin instalar nada, que todo lo que engancha el módulo exista en el SystemUI que tiene
# el teléfono ahora (después de cada actualización de Evolution X, correr esto ANTES de prender el módulo).
# Copia cortina.apk a /data/local/tmp, corre Comprobar con app_process como shell y lo borra.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"
A=(adb -s "${ADB_SERIAL:-127.0.0.1:5555}")
[ -f "$AQUI/cortina.apk" ] || "$AQUI/compilar.sh" >/dev/null
TMP=/data/local/tmp/cortina-verificar.apk
"${A[@]}" push -q "$AQUI/cortina.apk" "$TMP"
SYSUI=$("${A[@]}" shell pm path com.android.systemui | sed -n 's/^package://p' | tr -d '\r' | head -1)
set +e
"${A[@]}" shell "CLASSPATH=$TMP app_process /system/bin dev.gauchito.cortina.Comprobar $SYSUI"
rc=$?
set -e
"${A[@]}" shell rm -f "$TMP"
exit $rc
