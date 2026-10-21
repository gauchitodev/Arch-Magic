#!/usr/bin/env bash
# ✦ Arch-Magic — mirar en vivo cómo compila Turnip (lo que larga turnip.sh compilar)
#
# Uso:  ./mirar.sh      Ctrl+C sale; la compilación sigue igual.

T="${TURNIP_DIR:-$HOME/turnip}"
LOG="$T/compilacion.log"
ESTADO="$T/estado"

violeta=$'\e[38;2;155;107;255m'
dorado=$'\e[38;2;232;193;90m'
verde=$'\e[38;2;110;200;120m'
rojo=$'\e[38;2;235;90;90m'
gris=$'\e[38;2;140;140;150m'
negrita=$'\e[1m'
normal=$'\e[0m'
borrar=$'\e[K'

zonas_cpu=(); piel=""; bateria=""
for z in /sys/class/thermal/thermal_zone*; do
  case "$(cat "$z/type" 2>/dev/null)" in
    cpu-*) zonas_cpu+=("$z/temp") ;;
    skin-msm-therm) piel="$z/temp" ;;
    battery) bateria="$z/temp" ;;
  esac
done

grados() { local t; t=$(cat "$1" 2>/dev/null) && echo $(( t / 1000 )) || echo 0; }
cpu_max() {
  local m=0 t f
  for f in "${zonas_cpu[@]}"; do
    t=$(cat "$f" 2>/dev/null) || continue
    (( t > m )) && m=$t
  done
  echo $(( m / 1000 ))
}
color_temp() {
  if (( $1 >= 70 )); then printf %s "$rojo"
  elif (( $1 >= 55 )); then printf %s "$dorado"
  else printf %s "$verde"
  fi
}
reloj() { printf '%d:%02d' $(( $1 / 60 )) $(( $1 % 60 )); }

# Las líneas de ninja son larguísimas: dejar solo el archivo y de qué parte es.
lindo() {
  awk -v ancho="$1" -v vi="$violeta" -v dor="$dorado" -v gr="$gris" -v ro="$rojo" -v no="$normal" -v bo="$borrar" '
    function corto(s) { return length(s) > ancho ? substr(s, 1, ancho - 1) "…" : s }
    function base(s,   p, k) { k = split(s, p, "/"); return p[k] }
    {
      sub(/^\[[0-9]+\/[0-9]+\] /, "")
      if ($0 ~ /^Compiling /) {
        k = split($NF, p, "/"); f = p[k]; sub(/\.o$/, "", f); lib = ""
        for (i = 1; i < k; i++) if (p[i] ~ /\.p$/) { lib = p[i]; sub(/^lib/, "", lib); sub(/\.(a|so)\.p$/, "", lib) }
        s = corto("✦ " f (lib != "" ? "  · " lib : ""))
        n = index(s, "  · ")
        if (n) print vi substr(s, 1, 1) no substr(s, 2, n - 2) gr substr(s, n) no bo
        else print vi substr(s, 1, 1) no substr(s, 2) bo
      }
      else if ($0 ~ /^Linking /)    print dor corto("◆ uniendo " base($NF)) no bo
      else if ($0 ~ /^Generating /) print gr corto("» generando " base($2)) no bo
      else if ($0 ~ /^~~ /)         print dor corto("❄ " substr($0, 4)) no bo
      else if ($0 ~ /error/)        print ro corto("  " $0) no bo
      else if ($0 ~ /warning/)      print dor corto("  " $0) no bo
      else if ($0 != "")            print gr corto("  " $0) no bo
    }'
}

tput civis 2>/dev/null
trap 'tput cnorm 2>/dev/null; printf "%s\n" "$normal"; exit 0' INT TERM
clear

giros=(⠋ ⠙ ⠹ ⠸ ⠼ ⠴ ⠦ ⠧ ⠇ ⠏)
vuelta=0
rpm="?"
while true; do
  cols=$(tput cols 2>/dev/null || echo 50)
  filas=$(tput lines 2>/dev/null || echo 30)
  raya=$(printf '─%.0s' $(seq 1 $(( cols > 2 ? cols - 2 : 1 ))))

  hechos=0; total=0
  ultimo=$(tail -n 80 "$LOG" 2>/dev/null | grep -aoE '^\[[0-9]+/[0-9]+\]' | tail -n 1)
  if [[ "$ultimo" =~ ([0-9]+)/([0-9]+) ]]; then hechos=${BASH_REMATCH[1]}; total=${BASH_REMATCH[2]}; fi
  pct=0; (( total > 0 )) && pct=$(( hechos * 100 / total ))

  ancho=$(( cols - 9 )); (( ancho < 10 )) && ancho=10
  llenos=$(( ancho * pct / 100 ))
  barra="$(printf '█%.0s' $(seq 1 $llenos) 2>/dev/null)"
  (( llenos == 0 )) && barra=""
  (( ancho - llenos > 0 )) && barra+="$gris$(printf '░%.0s' $(seq 1 $(( ancho - llenos ))))"

  ahora=$(date +%s); inicio=$(cat "$T/inicio" 2>/dev/null || echo "$ahora")
  pasado=$(( ahora - inicio ))
  falta=""
  (( hechos > 0 && hechos < total )) && falta=" · faltan ~$(reloj $(( pasado * (total - hechos) / hechos )))"

  c=$(cpu_max); p=$(grados "$piel"); b=$(grados "$bateria")
  if (( vuelta % 5 == 0 )); then
    if [ "$(cat /sys/kernel/fan/fan_enable 2>/dev/null)" = 1 ]; then rpm="$(cat /sys/kernel/fan/fan_speed_count 2>/dev/null) RPM"
    else rpm="${rojo}apagado${normal}"
    fi
  fi
  libre=$(awk '/MemAvailable/ { printf "%.1f", $2 / 1048576 }' /proc/meminfo)

  read -r est dato < "$ESTADO" 2>/dev/null || est="esperando"
  case "$est" in
    compilando) linea_estado="${violeta}${giros[vuelta % 10]}${normal} compilando con $dato núcleos" ;;
    pausado)    linea_estado="${dorado}❄ pausa: el procesador llegó a ${dato}°C, se enfría…${normal}" ;;
    bien)       linea_estado="${verde}${negrita}✦ ¡Listo! Terminó en $(reloj "$dato") ✦${normal}"; pasado=$dato ;;
    falló)      linea_estado="${rojo}✗ se frenó con un error (código $dato). Claude lo está mirando.${normal}" ;;
    *)          linea_estado="${gris}esperando que arranque…${normal}" ;;
  esac

  cabeza=9
  quedan=$(( filas - cabeza - 1 )); (( quedan < 3 )) && quedan=3
  cola=$(tail -n 300 "$LOG" 2>/dev/null | lindo "$(( cols - 1 ))" | tail -n "$quedan")

  titulo=$(cat "$T/titulo" 2>/dev/null || echo "Turnip para la Adreno 830")
  pantalla=" ${violeta}${negrita}✦ ${titulo}${normal}${borrar}
 ${gris}${raya}${normal}${borrar}
 ${violeta}${barra}${normal} ${negrita}${pct}%${normal}${borrar}
 ${hechos} de ${total} piezas · $(reloj $pasado)${falta}${borrar}
 procesador $(color_temp "$c")${c}°C${normal}  piel $(color_temp "$p")${p}°C${normal}  batería $(color_temp "$b")${b}°C${normal}${borrar}
 ventilador ${rpm} · memoria libre ${libre} GB${borrar}
 ${linea_estado}${borrar}
 ${gris}${raya}${normal}${borrar}
${borrar}
${cola}"
  printf '\e[H%s\e[J' "$pantalla"

  vuelta=$(( vuelta + 1 ))
  sleep 1
done
