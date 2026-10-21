#!/usr/bin/env bash
# ✦ Arch-Magic — la GPU desde Arch: Turnip (Vulkan) y Zink (OpenGL), compilados acá
#
# Uso (adentro de Arch, sin sudo):
#   ./turnip.sh preparar     herramientas, bibliotecas de Arch Linux ARM (con la
#                            firma verificada) y el código de Mesa (con su suma)
#   ./turnip.sh configurar   qué se compila: Turnip por kgsl y Zink
#   ./turnip.sh compilar     compila e instala; si el procesador pasa CALIENTE °C
#                            (70), pausa hasta que baje. En otra sesión: ./mirar.sh
#   ./turnip.sh probar       le pregunta a la GPU qué es y la pone a calcular
#   ./turnip.sh todo         los cuatro pasos en orden
#
# Todo queda en TURNIP_DIR (~/turnip): no se instala nada en el sistema.
# Para usarlo: ./con-turnip.sh PROGRAMA

set -euo pipefail

AQUI="$(cd "$(dirname "$0")" && pwd)"
T="${TURNIP_DIR:-$HOME/turnip}"
D="$T/deps"
MESA="${MESA_VERSION:-26.2.5}"
ESPEJO="http://mirror.archlinuxarm.org/aarch64"
LLAVERO=/etc/pacman.d/gnupg/pubring.gpg
# Los núcleos 6 y 7 (4,3 GHz) llegan a 104 °C en segundos compilando: afuera.
NUCLEOS="${NUCLEOS:-0-5}"
TRABAJOS="${TRABAJOS:-6}"
CALIENTE="${CALIENTE:-70}"
FRESCO="${FRESCO:-60}"

# Lo que Mesa necesita para compilar y las herramientas para probarlo. Se
# abren en $D en vez de instalarse: así no hace falta sudo.
PAQUETES=(
  libdrm libpciaccess libdisplay-info
  libx11 libxcb libxau libxdmcp xcb-proto xorgproto libxshmfence
  libxext libxfixes libxxf86vm libxrandr libxrender xcb-util-keysyms
  libxkbcommon libxkbcommon-x11 wayland
  spirv-tools glslang vulkan-headers vulkan-icd-loader vulkan-tools mesa-utils
)

violeta=$'\e[38;2;155;107;255m'
dorado=$'\e[38;2;232;193;90m'
rojo=$'\e[31m'
normal=$'\e[0m'
decir() { printf '%s✦%s %s\n' "$violeta" "$normal" "$*"; }
avisar() { printf '%s!%s %s\n' "$dorado" "$normal" "$*"; }
morir() { printf '%s✗%s %s\n' "$rojo" "$normal" "$*" >&2; exit 1; }

entorno() {
  export PATH="$T/venv/bin:$D/usr/bin:$PATH"
  export LD_LIBRARY_PATH="$D/usr/lib"
  export PKG_CONFIG_PATH="$D/usr/lib/pkgconfig:$D/usr/share/pkgconfig"
}

# El archivo más nuevo de un paquete en el listado del espejo.
ultimo() {
  grep -oE "\"$1-[0-9][^\"]*-(aarch64|any)\.pkg\.tar\.(xz|zst)\"" <<<"$2" \
    | tr -d '"' | sort -V | tail -n 1 || true
}

preparar() {
  local falta=()
  for programa in gcc g++ bison flex pkg-config python3 curl bsdtar gpgv taskset; do
    command -v "$programa" >/dev/null || falta+=("$programa")
  done
  [ ${#falta[@]} -eq 0 ] || morir "Faltan: ${falta[*]}. Instalalos con: sudo pacman -S --needed base-devel python"

  mkdir -p "$T/paquetes" "$D" "$T/fuente"

  if [ ! -x "$T/venv/bin/meson" ]; then
    decir "Meson, Ninja y Mako en un entorno de Python…"
    python3 -m venv "$T/venv"
    "$T/venv/bin/pip" install -q --disable-pip-version-check meson ninja mako pyyaml packaging
  fi

  decir "Bibliotecas de Arch Linux ARM (${#PAQUETES[@]} paquetes)…"
  local extra core n archivo repo ruta
  extra=$(curl -fsSL "$ESPEJO/extra/") || morir "No pude leer el espejo de Arch Linux ARM."
  core=$(curl -fsSL "$ESPEJO/core/") || morir "No pude leer el espejo de Arch Linux ARM."
  for n in "${PAQUETES[@]}"; do
    repo=extra; archivo=$(ultimo "$n" "$extra")
    [ -n "$archivo" ] || { repo=core; archivo=$(ultimo "$n" "$core"); }
    [ -n "$archivo" ] || morir "No encontré $n en el espejo."
    ruta="$T/paquetes/${archivo//%3A/:}"
    if [ ! -f "$ruta" ]; then
      curl -fsSL -o "$ruta" "$ESPEJO/$repo/$archivo"
      curl -fsSL -o "$ruta.sig" "$ESPEJO/$repo/$archivo.sig"
    fi
    # El espejo es http: lo que garantiza que el paquete es de Arch es la firma.
    if ! gpgv --keyring "$LLAVERO" "$ruta.sig" "$ruta" >/dev/null 2>&1; then
      rm -f "$ruta" "$ruta.sig"
      morir "La firma de $n no coincide. No lo uso."
    fi
    bsdtar -xf "$ruta" -C "$D" --exclude .PKGINFO --exclude .BUILDINFO --exclude .MTREE --exclude .INSTALL
  done
  # Los .pc dicen prefix=/usr: que apunten a donde quedaron.
  find "$D/usr" -path '*pkgconfig/*.pc' -exec sed -i "s#^prefix=/usr\$#prefix=$D/usr#" {} +

  if [ ! -d "$T/fuente/mesa-$MESA" ]; then
    decir "Código de Mesa $MESA…"
    local tarball="$T/fuente/mesa-$MESA.tar.xz" suma notas
    curl -fsSL -o "$tarball" "https://archive.mesa3d.org/mesa-$MESA.tar.xz"
    # El archivo de Mesa no publica sumas al lado del código: se compara con la
    # de las notas de versión, que están en otro sitio. (Se bajan enteras antes
    # de buscar: con pipefail, si grep -q corta el caño, curl cuenta como falla.)
    suma=$(sha256sum "$tarball" | cut -d' ' -f1)
    notas=$(curl -fsSL "https://docs.mesa3d.org/relnotes/$MESA.html") \
      || morir "No pude leer las notas de versión de Mesa $MESA."
    if ! grep -q "$suma" <<<"$notas"; then
      rm -f "$tarball"
      morir "La suma de Mesa no coincide con sus notas de versión. No lo uso."
    fi
    tar -xJf "$tarball" -C "$T/fuente"
  fi

  decir "Listo. Seguí con: $0 configurar"
}

configurar() {
  [ -d "$T/fuente/mesa-$MESA" ] || morir "Falta el código. Corré: $0 preparar"
  entorno
  local otra_vez=()
  [ -d "$T/build" ] && otra_vez=(--reconfigure)
  # Turnip le habla a la GPU por kgsl, el driver de Android, en vez de por DRM
  # (así viene el de Arch, y acá no encuentra la GPU). Zink traduce OpenGL a
  # Vulkan. Sin LLVM, video ni capas: lo justo.
  meson setup "${otra_vez[@]}" "$T/build" "$T/fuente/mesa-$MESA" \
    --prefix="$T/instalado" --libdir=lib \
    -Dbuildtype=release -Db_ndebug=true \
    -Dvulkan-drivers=freedreno -Dfreedreno-kmds=kgsl \
    -Dgallium-drivers=zink \
    -Dplatforms=x11 -Dxlib-lease=disabled \
    -Dopengl=true -Dgles1=disabled -Dgles2=enabled -Degl=enabled -Dglx=dri -Dgbm=disabled \
    -Dllvm=disabled -Dvulkan-layers= -Dtools= -Dvideo-codecs= -Dbuild-tests=false \
    -Dvalgrind=disabled -Dlibunwind=disabled -Dlmsensors=disabled \
    >"$T/configuracion.log" 2>&1 \
    || { tail -n 15 "$T/configuracion.log"; morir "Meson no pudo configurar (todo en $T/configuracion.log)."; }
  local piezas
  piezas=$(ninja -C "$T/build" -n 2>/dev/null | grep -c '^\[' || true)
  decir "Configurado: $piezas piezas para compilar. Seguí con: $0 compilar"
}

# El núcleo más caliente, en grados enteros.
zonas=()
for z in /sys/class/thermal/thermal_zone*; do
  [[ "$(cat "$z/type" 2>/dev/null)" == cpu-* ]] && zonas+=("$z/temp")
done
cpu_max() {
  local m=0 t f
  for f in "${zonas[@]}"; do
    t=$(cat "$f" 2>/dev/null) || continue
    if (( t > m )); then m=$t; fi
  done
  echo $(( m / 1000 ))
}

# ninja pone cada compilador en su propio grupo de procesos, así que pausar el
# grupo de ninja no los frena: hay que ir por ninja y todos sus descendientes.
arbol() {
  ps -eo pid=,ppid= | awk -v raiz="$1" '
    { padre[$1] = $2 }
    END {
      en[raiz] = 1; cambio = 1
      while (cambio) {
        cambio = 0
        for (p in padre) if (!(p in en) && (padre[p] in en)) { en[p] = 1; cambio = 1 }
      }
      for (p in en) print p
    }'
}

compilar() {
  [ -f "$T/build/build.ninja" ] || morir "Falta configurar. Corré: $0 configurar"
  entorno
  local log="$T/compilacion.log" estado="$T/estado"
  : >"$log"
  date +%s >"$T/inicio"
  echo "Mesa $MESA: Turnip y Zink" >"$T/titulo"
  echo "compilando $TRABAJOS" >"$estado"
  decir "Compilando con $TRABAJOS trabajos en los núcleos $NUCLEOS. Para mirar, en otra sesión: $AQUI/mirar.sh"

  NINJA_STATUS='[%f/%t] ' taskset -c "$NUCLEOS" ninja -C "$T/build" -j"$TRABAJOS" >>"$log" 2>&1 &
  local ninja=$! pausado=0 t
  while kill -0 "$ninja" 2>/dev/null; do
    t=$(cpu_max)
    if (( ! pausado && t >= CALIENTE )); then
      pausado=1
      echo "pausado $t" >"$estado"
      echo "~~ $(date +%H:%M:%S) pausa: procesador a ${t}°C, sigue a ${FRESCO}°C" >>"$log"
    elif (( pausado && t <= FRESCO )); then
      kill -CONT $(arbol "$ninja") 2>/dev/null || true
      pausado=0
      echo "compilando $TRABAJOS" >"$estado"
      echo "~~ $(date +%H:%M:%S) sigue: bajó a ${t}°C" >>"$log"
    fi
    # Mientras dure la pausa se vuelve a congelar todo, por si algo arrancó
    # justo entre que se listaron los procesos y se los frenó.
    if (( pausado )); then kill -STOP $(arbol "$ninja") 2>/dev/null || true; fi
    sleep 2
  done

  local codigo=0
  wait "$ninja" || codigo=$?
  if (( codigo != 0 )); then
    echo "falló $codigo" >"$estado"
    tail -n 15 "$log"
    morir "La compilación se frenó (todo en $log)."
  fi
  meson install -C "$T/build" --quiet >>"$log" 2>&1 || morir "No pude instalar en $T/instalado."
  local duro=$(( $(date +%s) - $(cat "$T/inicio") ))
  echo "bien $duro" >"$estado"
  decir "Listo en $(( duro / 60 )) min $(( duro % 60 )) s. Seguí con: $0 probar"
}

probar() {
  [ -f "$T/instalado/lib/libvulkan_freedreno.so" ] || morir "Falta compilar. Corré: $0 compilar"
  local con="$AQUI/con-turnip.sh"

  decir "Vulkan (Turnip):"
  "$con" vulkaninfo --summary 2>/dev/null | grep -E 'deviceName|driverName|apiVersion' | head -n 3 || true

  decir "OpenGL (Zink), sin ventana:"
  "$con" eglinfo -B 2>/dev/null | grep -m 2 -E 'OpenGL (core|ES) profile version' || true

  decir "La GPU dibuja el conjunto de Mandelbrot y el procesador lo verifica:"
  entorno
  mkdir -p "$T/prueba"
  glslangValidator -V "$AQUI/prueba/mandelbrot.comp" -o "$T/prueba/mandelbrot.spv" >/dev/null 2>&1 \
    || morir "glslang no pudo compilar el shader."
  gcc -O2 -std=c11 -D_POSIX_C_SOURCE=200809L -Wall "$AQUI/prueba/prueba.c" -o "$T/prueba/prueba" \
    -I"$D/usr/include" -L"$D/usr/lib" -lvulkan -lz -lm
  taskset -c "$NUCLEOS" "$con" "$T/prueba/prueba" "$T/prueba/mandelbrot.spv" "$T/prueba/dibujo.png"

  if [ -S /tmp/.X11-unix/X0 ]; then
    decir "OpenGL en Termux:X11 (GLX):"
    "$con" glxinfo -B 2>/dev/null | grep -E 'direct rendering|Device:|Max core profile' || true
    decir "Para verlo andar: $con vkcube   o   $con glxgears"
  else
    avisar "Termux:X11 no está prendido, o se prendió después de entrar a Arch: salteo la prueba con ventanas."
  fi
}

case "${1:-}" in
  preparar|configurar|compilar|probar) "$1" ;;
  todo) preparar; configurar; compilar; probar ;;
  *) sed -n '4,15p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
