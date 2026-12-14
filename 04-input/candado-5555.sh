# ✦ Arch-Magic — candado para ADB por red (adbd, puerto 5555)
#
# `adb-local.sh abrir` deja a adbd escuchando en todas las redes (Wi-Fi, hotspot,
# datos con IPv6 pública) y, con la KernelSU de GhostLock, ADB es root. Con esto:
#  - de afuera el 5555 queda cerrado;
#  - adentro del teléfono solo entran Arch (7000) y Termux (10483 en este
#    teléfono: `id -u` en Termux dice el tuyo).
# Va antes de abrir el puerto. Se pierde al reiniciar, igual que el root.
#
# Correr en Termux:
#   C=~/Arch-Magic/04-input/candado-5555.sh
#   /system/bin/su -c "sh $C"         poner
#   /system/bin/su -c "sh $C sacar"   sacar

modo="${1:-poner}"
for ipt in iptables ip6tables; do
  while $ipt -w -D INPUT -p tcp --dport 5555 ! -i lo -j DROP 2>/dev/null; do :; done
  for u in 7000 10483; do
    while $ipt -w -D OUTPUT -o lo -p tcp --dport 5555 -m owner --uid-owner $u -j ACCEPT 2>/dev/null; do :; done
  done
  while $ipt -w -D OUTPUT -o lo -p tcp --dport 5555 -j REJECT 2>/dev/null; do :; done
  [ "$modo" = sacar ] && continue
  $ipt -w -I INPUT -p tcp --dport 5555 ! -i lo -j DROP
  $ipt -w -A OUTPUT -o lo -p tcp --dport 5555 -j REJECT
  for u in 7000 10483; do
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
