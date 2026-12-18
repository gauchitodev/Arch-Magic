#!/data/data/com.termux/files/usr/bin/bash
# ✦ Arch-Magic — Arch Linux ARM en chroot sobre Android (requiere root)
#
# Uso:  ./arch.sh <comando> [usuario]
#
#   instalar     descarga Arch Linux ARM y lo descomprime en $ARCH_RAIZ
#   configurar   primer arranque: DNS, llaves de pacman, idioma y tu usuario
#   entrar       monta todo y abre una consola en Arch (como root o [usuario])
#   montar       monta todo sin abrir consola (lo usan los otros scripts)
#   desmontar    desmonta todo en orden inverso
#   estado       muestra qué está montado
#   huella       usa la huella digital para sudo (huella quitar: vuelve a contraseña)
#
# Se corre desde Termux como usuario normal: el script se vuelve a llamar con su.

set -euo pipefail

# --- Configuración -----------------------------------------------------------

ARCH_RAIZ="${ARCH_RAIZ:-/data/local/arch}"
ARCH_URL="${ARCH_URL:-http://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz}"
ARCH_USUARIO="${ARCH_USUARIO:-gauchito}"
# No 1000: en Android ese UID es "system", y Android le da permisos de sistema
# a cualquier proceso con ese número. 6000-9996 no lo usa ni Android ni el
# fabricante (las apps arrancan en 10000).
ARCH_UID="${ARCH_UID:-7000}"
ARCH_IDIOMA="${ARCH_IDIOMA:-es_UY.UTF-8}"
ARCH_ZONA="${ARCH_ZONA:-America/Montevideo}"

# Carpeta que se comparte con Android. Solo esta: el resto de /sdcard no se ve
# desde Arch, así Claude Code no tiene cómo tocar las fotos ni los datos.
COMPARTIDA_ANDROID="${COMPARTIDA_ANDROID:-/sdcard/Arch-Magic}"
COMPARTIDA_ARCH="/mnt/android"
# /sdcard es un FUSE de Android (MediaProvider) que solo atiende a apps: al
# usuario de Arch le contesta "Dirección incorrecta". Se monta lo de abajo,
# /data/media/0, que es la misma carpeta sin el FUSE.
COMPARTIDA_DEBAJO="${COMPARTIDA_ANDROID/#\/sdcard\//\/data\/media\/0\/}"
# Android guarda /data/media con el grupo media_rw (AID_MEDIA_RW) y setgid:
# tu usuario de Arch entra a la carpeta compartida por ese grupo.
GID_MEDIA_RW=1023

# Este repo, visto desde adentro de Arch: así Sway y compañía usan los mismos
# scripts que Termux, sin clonar dos veces.
REPO_ARCH="/opt/arch-magic"

TERMUX="/data/data/com.termux/files"
TERMUX_BIN="$TERMUX/usr/bin"
# El mount de Android (toybox) no entiende --make-rprivate ni --make-rslave:
# responde "bad /etc/fstab" y no hace nada. Para eso va el de util-linux, que
# en Termux viene en el paquete mount-utils. Los demás montajes, con el de Android.
MOUNT_ANDROID=/system/bin/mount
MOUNT_UL="$TERMUX_BIN/mount"
# El su de verdad. KernelSU (y GhostLock) atrapan esta ruta aunque el archivo no
# exista, y Magisk también la usa; el `su` de Termux no la encuentra.
SU="${SU:-/system/bin/su}"

# Socket de huella.sh: en Termux de un lado, /run/arch-magic del otro.
HUELLA_TERMUX="$TERMUX/usr/tmp/arch-magic"
HUELLA_ARCH="/run/arch-magic"

AQUI="$(cd "$(dirname "$0")" && pwd)"
ESTE="$AQUI/$(basename "$0")"
REPO="$(dirname "$AQUI")"

# --- Utilidades --------------------------------------------------------------

violeta=$'\e[38;2;155;107;255m'
dorado=$'\e[38;2;232;193;90m'
rojo=$'\e[31m'
normal=$'\e[0m'

decir() { printf '%s✦%s %s\n' "$violeta" "$normal" "$*"; }
avisar() { printf '%s!%s %s\n' "$dorado" "$normal" "$*"; }
morir() { printf '%s✗%s %s\n' "$rojo" "$normal" "$*" >&2; exit 1; }

# Si no somos root, volver a llamarnos con su. --mount-master hace que los
# montajes queden en el espacio de nombres global y no se pierdan al salir.
como_root() {
  # mount y umount son de Android (/system/bin): el PATH de Termux no los tiene.
  [ "$(id -u)" = 0 ] && { PATH="$PATH:/system/bin:/system/xbin"; return; }
  "$SU" -c true >/dev/null 2>&1 || morir "No hay su. ¿El teléfono tiene root?"
  local linea
  linea=$(printf '%q ' env \
    "ARCH_RAIZ=$ARCH_RAIZ" "ARCH_URL=$ARCH_URL" "ARCH_USUARIO=$ARCH_USUARIO" \
    "ARCH_UID=$ARCH_UID" "ARCH_IDIOMA=$ARCH_IDIOMA" "ARCH_ZONA=$ARCH_ZONA" \
    "COMPARTIDA_ANDROID=$COMPARTIDA_ANDROID" "TERM=${TERM:-xterm-256color}" \
    "PATH=$TERMUX_BIN:/system/bin:/system/xbin" \
    "$TERMUX_BIN/bash" "$ESTE" "$@")
  # Magisk y KernelSU entienden --mount-master; si este su no, va sin él.
  if "$SU" --mount-master -c true >/dev/null 2>&1; then
    exec "$SU" --mount-master -c "$linea"
  fi
  avisar "Este su no acepta --mount-master: los montajes pueden no verse desde otras apps."
  exec "$SU" -c "$linea"
}

montado() { grep -q " $1 " /proc/mounts; }

# ¿El montaje está compartido (shared) con el resto del sistema? Lo dice
# /proc/self/mountinfo, en los campos opcionales que van antes del "-".
# Con grep, que Android trae: si faltara la herramienta, que no diga "no".
compartido() {
  grep -qE "^([^ ]+ ){4}$1 [^ ]+( [^ -][^ ]*)* shared:" /proc/self/mountinfo
}

montar() {
  local destino="$1"; shift
  montado "$destino" && return
  mkdir -p "$destino"
  "$MOUNT_ANDROID" "$@" "$destino" || morir "No pude montar $destino."
}

# --- Comandos ----------------------------------------------------------------

instalar() {
  [ -x "$ARCH_RAIZ/usr/bin/pacman" ] && morir "Ya hay un Arch en $ARCH_RAIZ."

  local paquete="$TERMUX/home/ArchLinuxARM-aarch64-latest.tar.gz"
  if [ ! -f "$paquete" ]; then
    decir "Descargando Arch Linux ARM…"
    "$TERMUX_BIN/curl" -fL --progress-bar -o "$paquete.parcial" "$ARCH_URL"
    mv "$paquete.parcial" "$paquete"
  fi

  decir "Descomprimiendo en $ARCH_RAIZ (tarda un rato)…"
  mkdir -p "$ARCH_RAIZ"
  # -p conserva permisos y dueños: sin eso sudo y compañía no andan.
  "$TERMUX_BIN/tar" -xzpf "$paquete" -C "$ARCH_RAIZ" \
    || morir "Falló la descompresión. Probá borrar $paquete y descargar de nuevo."

  decir "Listo. Seguí con: ./arch.sh configurar"
}

montar_todo() {
  [ -x "$ARCH_RAIZ/usr/bin/pacman" ] || morir "No hay Arch en $ARCH_RAIZ. Corré ./arch.sh instalar"
  [ -x "$MOUNT_UL" ] || morir "Falta el mount de util-linux. En Termux: pkg install mount-utils"

  # Android monta /data con nosuid y nodev: sin esto sudo no funciona.
  "$MOUNT_ANDROID" -o remount,dev,suid /data || morir "No pude remontar /data."

  # La raíz montada sobre sí misma: pacman revisa el espacio libre buscando el
  # punto de montaje de /, y sin esto no lo encuentra (lo mismo hace arch-chroot).
  # Privada: si no, cada montaje de adentro se refleja en /data y aparece dos
  # veces en /proc/mounts.
  if ! montado "$ARCH_RAIZ"; then
    "$MOUNT_ANDROID" --bind "$ARCH_RAIZ" "$ARCH_RAIZ" || morir "No pude montar $ARCH_RAIZ."
    "$MOUNT_UL" --make-rprivate "$ARCH_RAIZ" || morir "No pude hacer privado $ARCH_RAIZ."
  fi

  montar "$ARCH_RAIZ/proc"     -t proc proc
  montar "$ARCH_RAIZ/sys"      -t sysfs sysfs
  # /dev con todo lo que tiene montado adentro (/dev/pts incluido: las mismas
  # terminales que Termux). Esclavo: ve lo que monta Android, pero lo que se
  # monte o desmonte de este lado no vuelve a Android. Compartido, el /dev/pts
  # de Arch tapaba el de Android y Termux no abría ("Cannot open /dev/ptmx").
  if ! montado "$ARCH_RAIZ/dev"; then
    mkdir -p "$ARCH_RAIZ/dev"
    "$MOUNT_UL" --rbind /dev "$ARCH_RAIZ/dev" || morir "No pude montar $ARCH_RAIZ/dev."
  fi
  "$MOUNT_UL" --make-rslave "$ARCH_RAIZ/dev" || true
  if compartido "$ARCH_RAIZ/dev"; then
    morir "$ARCH_RAIZ/dev quedó compartido con Android. No lo desmontes a mano (se llevaría el /dev/pts de Android): reiniciá el teléfono."
  fi
  # Android no tiene /dev/shm. Se crea en el /dev de Android (que vive en RAM y
  # se borra al reiniciar), así que no deja rastros.
  montar "$ARCH_RAIZ/dev/shm"  -t tmpfs tmpfs -o mode=1777
  montar "$ARCH_RAIZ/tmp"      -t tmpfs tmpfs -o mode=1777

  # Socket de Termux:X11, para que Sway pueda dibujar en :0.
  local x11="$TERMUX/usr/tmp/.X11-unix"
  if [ -d "$x11" ]; then
    montar "$ARCH_RAIZ/tmp/.X11-unix" --bind "$x11"
  fi

  # Se crea por /sdcard, así Android la registra como suya; se monta la de abajo.
  mkdir -p "$COMPARTIDA_ANDROID"
  montar "$ARCH_RAIZ$COMPARTIDA_ARCH" --bind "$COMPARTIDA_DEBAJO"
  # El repo es del usuario de Termux. Tu usuario de Arch lo tiene que poder leer
  # (no escribir): no se le da el mismo número de usuario que a Termux porque
  # entonces podría meterse en la carpeta del socket de la huella.
  chmod -R a+rX "$REPO"
  montar "$ARCH_RAIZ$REPO_ARCH" --bind "$REPO"

  # Carpeta del socket de huella.sh. La creamos nosotros (root), pero tiene que
  # ser del usuario de Termux, que es quien pone el socket.
  if [ ! -d "$HUELLA_TERMUX" ]; then
    mkdir -p "$HUELLA_TERMUX"
    chown "$(stat -c %u:%g "$TERMUX")" "$HUELLA_TERMUX"
    chmod 700 "$HUELLA_TERMUX"
  fi
  montar "$ARCH_RAIZ$HUELLA_ARCH" --bind "$HUELLA_TERMUX"
}

# Corre un comando dentro de Arch con un entorno limpio.
en_arch() {
  chroot "$ARCH_RAIZ" /usr/bin/env -i \
    HOME=/root TERM="${TERM:-xterm-256color}" LANG="$ARCH_IDIOMA" \
    PATH=/usr/local/sbin:/usr/local/bin:/usr/bin \
    DISPLAY=:0 \
    "$@"
}

configurar() {
  montar_todo

  decir "DNS y nombre del equipo…"
  # Android no usa /etc/resolv.conf, así que Arch no sabría a quién preguntar.
  rm -f "$ARCH_RAIZ/etc/resolv.conf"
  printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\n' > "$ARCH_RAIZ/etc/resolv.conf"
  echo arch-magic > "$ARCH_RAIZ/etc/hostname"
  printf '127.0.0.1 localhost\n::1 localhost\n127.0.1.1 arch-magic\n' > "$ARCH_RAIZ/etc/hosts"

  decir "Grupos de red de Android…"
  # El kernel de Android solo deja usar la red a los grupos aid_inet y
  # aid_net_raw. alpm es el usuario con el que pacman descarga paquetes.
  en_arch bash -c '
    getent group aid_inet    >/dev/null || groupadd -g 3003 aid_inet
    getent group aid_net_raw >/dev/null || groupadd -g 3004 aid_net_raw
    getent passwd alpm >/dev/null && usermod -aG aid_inet,aid_net_raw alpm
    usermod -aG aid_inet,aid_net_raw root
  '
  en_arch bash -c "getent group $GID_MEDIA_RW >/dev/null || groupadd -g $GID_MEDIA_RW media_rw"

  decir "Llaves de pacman y actualización…"
  en_arch pacman-key --init
  en_arch pacman-key --populate archlinuxarm

  # Cada vez que pacman instala algo, systemd-tmpfiles arregla dueños y permisos
  # de dispositivos. Acá /dev y /sys son los de Android: le cambiaría los
  # permisos al sonido y compañía hasta reiniciar (visto en la prueba en PC).
  # Este hook pisa al de fábrica (mismo nombre) y deja afuera /dev, /sys y /proc.
  mkdir -p "$ARCH_RAIZ/etc/pacman.d/hooks"
  sed 's|^Exec = .*|Exec = /usr/bin/systemd-tmpfiles --create --exclude-prefix=/dev --exclude-prefix=/sys --exclude-prefix=/proc|' \
    "$ARCH_RAIZ/usr/share/libalpm/hooks/21-systemd-tmpfiles.hook" \
    > "$ARCH_RAIZ/etc/pacman.d/hooks/21-systemd-tmpfiles.hook"

  # gpm (lo trae vim) corre `tty` en cada login para ver si estamos en una
  # consola de texto. En el chroot no la hay y tira "ttyname error". Afuera, y
  # que pacman no lo vuelva a poner al actualizar.
  grep -q 'etc/profile.d/gpm.sh' "$ARCH_RAIZ/etc/pacman.conf" ||
    sed -i '/^\[options\]/a NoExtract = etc/profile.d/gpm.sh' "$ARCH_RAIZ/etc/pacman.conf"
  rm -f "$ARCH_RAIZ/etc/profile.d/gpm.sh"

  # La imagen trae kernel, firmware y mkinitcpio para placas como la Raspberry.
  # Acá el kernel es el de Android: afuera, así -Syu no baja cientos de MB al
  # pedo ni arma un initramfs que nadie usa.
  decir "Sacando kernel y firmware que en Android no se usan…"
  en_arch bash -c '
    sobra=$(pacman -Qq | grep -E "^(linux-aarch64|linux-firmware.*|mkinitcpio.*)$" || true)
    [ -z "$sobra" ] || pacman -Rns --noconfirm $sobra
  '

  # pacman 7 se encierra con Landlock al descargar. Si el kernel no lo deja
  # (no alcanza con mirar /sys: puede decir que sí y fallar igual), pacman no
  # descarga nada. Se prueba de verdad y, si falla por eso, se apaga el encierro.
  local prueba
  if ! prueba=$(en_arch pacman -Sy 2>&1); then
    if grep -q Landlock <<<"$prueba"; then
      avisar "El kernel no deja usar Landlock: pacman va sin sandbox."
      sed -i '/^\[options\]/a DisableSandbox' "$ARCH_RAIZ/etc/pacman.conf"
    else
      echo "$prueba" >&2
      morir "pacman no pudo descargar. Mirá 'Si algo falla' en el README."
    fi
  fi
  en_arch pacman -Syu --noconfirm
  en_arch pacman -S --noconfirm --needed sudo git curl base-devel

  decir "Idioma y zona horaria…"
  sed -i "s/^#\\($ARCH_IDIOMA\\)/\\1/" "$ARCH_RAIZ/etc/locale.gen"
  en_arch locale-gen
  echo "LANG=$ARCH_IDIOMA" > "$ARCH_RAIZ/etc/locale.conf"
  ln -sf "/usr/share/zoneinfo/$ARCH_ZONA" "$ARCH_RAIZ/etc/localtime"

  decir "Usuario $ARCH_USUARIO…"
  # La imagen trae un usuario alarm con contraseña alarm: afuera.
  en_arch bash -c 'id alarm >/dev/null 2>&1 && userdel -r alarm || true'
  if ! en_arch id "$ARCH_USUARIO" >/dev/null 2>&1; then
    en_arch useradd -m -u "$ARCH_UID" -G wheel,aid_inet,aid_net_raw -s /bin/bash "$ARCH_USUARIO"
    avisar "Elegí una contraseña para $ARCH_USUARIO:"
    en_arch passwd "$ARCH_USUARIO"
  fi
  en_arch usermod -aG media_rw "$ARCH_USUARIO"
  # Que lo que crees en /mnt/android lo pueda tocar también Android (mismo grupo).
  grep -qx 'umask 002' "$ARCH_RAIZ/home/$ARCH_USUARIO/.bashrc" 2>/dev/null ||
    echo 'umask 002' >> "$ARCH_RAIZ/home/$ARCH_USUARIO/.bashrc"
  echo '%wheel ALL=(ALL:ALL) ALL' > "$ARCH_RAIZ/etc/sudoers.d/wheel"
  chmod 440 "$ARCH_RAIZ/etc/sudoers.d/wheel"

  decir "Arch configurado. Entrá con: ./arch.sh entrar $ARCH_USUARIO"
}

entrar() {
  montar_todo
  if [ -n "${1:-}" ]; then
    en_arch su - "$1"
  else
    en_arch bash --login
  fi
}

desmontar() {
  # Orden inverso: primero lo más adentro.
  local destinos=(
    "$ARCH_RAIZ$HUELLA_ARCH"
    "$ARCH_RAIZ$REPO_ARCH"
    "$ARCH_RAIZ$COMPARTIDA_ARCH"
    "$ARCH_RAIZ/tmp/.X11-unix"
    "$ARCH_RAIZ/tmp"
    "$ARCH_RAIZ/dev/shm"
    "$ARCH_RAIZ/dev"
    "$ARCH_RAIZ/sys"
    "$ARCH_RAIZ/proc"
    "$ARCH_RAIZ"
  )
  local d
  for d in "${destinos[@]}"; do
    montado "$d" || continue
    # Un /dev compartido no se toca: el desmontaje llegaría a Android.
    if [ "$d" = "$ARCH_RAIZ/dev" ] && compartido "$d"; then
      avisar "$d está compartido con Android: no lo desmonto. Se va al reiniciar."
      continue
    fi
    umount "$d" 2>/dev/null || {
      avisar "$d está ocupado, lo desmonto en diferido."
      # Si ni así se puede, avisar y seguir con el resto: cortar acá dejaría
      # todo lo demás montado.
      umount -l "$d" 2>/dev/null || avisar "No pude desmontar $d."
    }
  done
  decir "Desmontado."
}

# Huella para sudo: pam_exec le pregunta a huella.sh antes que la contraseña.
# Si la huella falla, se cancela o huella.sh no está corriendo, sudo pide la
# contraseña como siempre: nunca te deja afuera. seteuid hace que huella-pam
# corra como root (sin eso corre como vos y no llega al socket).
PAM_HUELLA="auth sufficient pam_exec.so quiet stdout seteuid /usr/local/lib/arch-magic/huella-pam"

huella() {
  local pam="$ARCH_RAIZ/etc/pam.d/sudo"
  [ -f "$pam" ] || morir "No encuentro $pam. ¿Corriste ./arch.sh configurar?"

  if [ "${1:-}" = quitar ]; then
    sed -i '/huella-pam/d' "$pam"
    decir "sudo vuelve a pedir solo contraseña."
    return
  fi

  montar_todo
  en_arch pacman -S --noconfirm --needed socat
  # De root y sin permiso de escritura para nadie más: lo ejecuta sudo.
  install -D -m 755 -o 0 -g 0 "$AQUI/huella-pam" \
    "$ARCH_RAIZ/usr/local/lib/arch-magic/huella-pam"
  if ! grep -q huella-pam "$pam"; then
    # Primera regla de auth, justo debajo de la cabecera.
    sed -i "1a $PAM_HUELLA" "$pam"
  fi

  decir "Listo. Dejá corriendo ./huella.sh en Termux y probá: sudo true"
  avisar "La contraseña sigue andando: si la huella falla, sudo te la pide."
}

estado() {
  local lineas
  lineas=$(grep " $ARCH_RAIZ" /proc/mounts | awk '{print "  " $2 "  (" $3 ")"}' || true)
  if [ -n "$lineas" ]; then
    decir "Montado en $ARCH_RAIZ:"
    echo "$lineas"
  else
    decir "No hay nada montado."
  fi
}

# --- Principal ---------------------------------------------------------------

comando="${1:-}"
case "$comando" in
  instalar|configurar|entrar|desmontar|estado|huella)
    como_root "$@"
    shift
    "$comando" "$@"
    ;;
  montar)
    como_root "$@"
    montar_todo
    ;;
  *)
    sed -n '2,14p' "$0" | sed 's/^# \{0,1\}//'
    exit 1
    ;;
esac
