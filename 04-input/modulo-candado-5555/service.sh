#!/system/bin/sh
# Pone el candado del 5555 al prender el teléfono. Espera a que termine de
# arrancar para que exista la carpeta de Termux y lea bien su número.
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 5; done
sleep 10
sh ${0%/*}/candado-5555.sh > /data/adb/candado-5555.log 2>&1
