# ✦ Arch-Magic — candado para ADB por red (adbd, puerto 5555)
#
# `adb-local.sh abrir` deja a adbd escuchando en todas las redes (Wi-Fi, hotspot,
# datos con IPv6 pública) y, con la KernelSU de GhostLock, ADB es root. Con esto:
#  - de afuera el 5555 queda cerrado;
#  - adentro del teléfono solo entran Arch (7000) y Termux (su UID se lee del
#    dueño de su carpeta: cambia si se reinstala Termux o la ROM).
# Va antes de abrir el puerto. Se pierde al reiniciar, igual que el root.
#
# Correr en Termux:
#   C=~/Arch-Magic/04-input/candado-5555.sh
#   /system/bin/su -c "sh $C"         poner
#   /system/bin/su -c "sh $C sacar"   sacar

# El su de KernelSU Next deja el PATH de Termux: sin esto no encuentra iptables.
PATH=/system/bin:$PATH
modo="${1:-poner}"
TERMUX_UID=$(stat -c %u /data/data/com.termux) || {
  echo "No encuentro Termux: no pongo el candado." >&2; exit 1; }
UIDS="7000 $TERMUX_UID"
for ipt in iptables ip6tables; do
  while $ipt -w -D INPUT -p tcp --dport 5555 ! -i lo -j DROP 2>/dev/null; do :; done
  for u in $UIDS; do
    while $ipt -w -D OUTPUT -o lo -p tcp --dport 5555 -m owner --uid-owner $u -j ACCEPT 2>/dev/null; do :; done
  done
  while $ipt -w -D OUTPUT -o lo -p tcp --dport 5555 -j REJECT 2>/dev/null; do :; done
  [ "$modo" = sacar ] && continue
  $ipt -w -I INPUT -p tcp --dport 5555 ! -i lo -j DROP
  $ipt -w -A OUTPUT -o lo -p tcp --dport 5555 -j REJECT
  for u in $UIDS; do
    $ipt -w -I OUTPUT -o lo -p tcp --dport 5555 -m owner --uid-owner $u -j ACCEPT
  done
done
if [ "$modo" = sacar ]; then
  echo "Candado del 5555 sacado."
else
  echo "Candado del 5555 puesto:"
  iptables -w -S | grep 5555
  ip6tables -w -S | grep 5555
fi
