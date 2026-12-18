# 04-input — ADB, ventilador y slider

El ADB local con el que Arch alcanza al resto del teléfono, y las piezas físicas del RedMagic: el ventilador, el slider y los gatillos de hombro.

## Lo que anda

| Script | Qué hace |
|---|---|
| [`adb-local.sh`](adb-local.sh) | ADB contra el propio teléfono en `127.0.0.1:5555`. Se empareja una vez con Wi-Fi y después anda sin red hasta reiniciar. El usuario `shell` saca capturas, toca la pantalla y lee los botones (`getevent`) |
| [`candado-5555.sh`](candado-5555.sh) | Cierra ese puerto a la red y, adentro del teléfono, lo deja solo para Arch y Termux. Necesita root |
| [`ventilador.sh`](ventilador.sh) | Con RedMagicOS: `estado`, `prender`, `fuerte`, `apagar`, y `auto` (prende a 40 °C de piel, apaga a 37 °C; si lo prendiste vos, no lo toca). `arrancar` lo deja de fondo, para el `.bashrc` de Termux. En Evolution X no anda: ver [el módulo](#en-evolution-x-un-módulo-de-kernelsu) |

Termux y Arch comparten la red: el mismo `adb-local.sh conectar` anda de los dos lados (cada uno con su llave; la primera vez Android pregunta).

El servidor de ADB atiende por un socket de archivo adentro de `~/.android`, no por el puerto 5037. Ese puerto no pide llave, y cualquier app del teléfono que se conectara ahí manejaría el teléfono entero.

## El candado del 5555

`adb-local.sh abrir` deja a `adbd` escuchando en el 5555 en **todas** las redes: Wi-Fi, hotspot y datos móviles, que pueden traer una IPv6 pública. ADB pide llave, pero con la KernelSU de GhostLock el usuario `shell` pasa a root con `su` aunque en la app el interruptor de Shell esté apagado. Un «Permitir» de más en el cartel de depuración entrega el teléfono entero.

El candado son reglas de `iptables` e `ip6tables`: descartan lo que llega al 5555 desde afuera y, por adentro, dejan pasar solo al usuario de Arch (7000) y al de Termux.

```bash
C=~/Arch-Magic/04-input/candado-5555.sh
/system/bin/su -c "sh $C"         # poner
/system/bin/su -c "sh $C sacar"   # sacar
```

Va **antes** de abrir el puerto, y se pierde al reiniciar: acá lo vuelve a poner el atajo Inicio, que con Evolution X corre solo al prender el teléfono ([`06-launcher/`](../06-launcher/)). El UID de Termux lo saca solo, del dueño de su carpeta: cambia cada vez que se reinstala Termux o la ROM.

## Lo que encontramos en el NX789J

| Entrada | Dispositivo | Evento | Estado |
|---|---|---|---|
| Slider | `gpio-keys_nubia` | `EV_SW SW_PEN_INSERTED` (1 afuera, 0 adentro) | Lo usa el [asistente de voz](../05-voice/) |
| Gatillos | `nubia_tgk_aw_sar0_ch0` / `sar1` | Nada fuera del modo juego | ⏸️ Sin resolver |

Para verlo en cualquier teléfono, sin root: `adb shell getevent -lt`, y mover el slider o apretar los gatillos. Cada entrada imprime una línea como esta, y el tercer campo es el código:

```
/dev/input/event4: EV_SW        SW_PEN_INSERTED      00000001
```

### El slider

De fábrica, RedMagic usa el slider para abrir el Game Space. Al sacarlo pone `default_home=cn.nubia.gamelauncher`, te manda al inicio, silencia las notificaciones y sube a 90 Hz; al meterlo, lo deshace. No hay opción para apagarlo en Ajustes ni en el Game Space.

Se apaga con dos comandos por ADB, sin root:

```bash
adb shell pm disable-user --user 0 cn.nubia.gamelauncher
adb shell settings put system fourth_physical_key_function_value 99
```

El primero deshabilita el launcher del Game Space. El segundo cambia el ajuste que decide qué función tiene el slider: sin valor vale 2, que es abrir el Game Space, y el 99 no corresponde a ninguna función, así que el sistema no hace nada. El nombre del ajuste salió de leer `services.jar` (`PhoneWindowManager` y `GameAssistController`). Con solo el primer comando, el slider igual te mandaba al inicio.

Para volver atrás:

```bash
adb shell pm enable cn.nubia.gamelauncher
adb shell settings delete system fourth_physical_key_function_value
```

Con el slider libre, lo lee el vigía del [asistente de voz](../05-voice/).

En Evolution X no está el Game Space. El slider lo maneja la app de ajustes de la ROM (`org.lineageos.nubia.parts`), que le asigna una acción: acá tenía la de prender el ventilador, que arrancaba cada vez que se usaba el asistente. Quedó sin acción (`slider_action` en `none`), y el slider lo lee solo el vigía.

Aparte: Termux alterna su teclado con **Ctrl+Alt+K**, que se puede mandar por ADB con `input keycombination`. `dumpsys input_method | grep mInputShown` dice si está visible.

### Los gatillos

Son capacitivos y fuera del modo juego no mandan ningún evento. Sin resolver.

### El ventilador

Con RedMagicOS, el botón de los ajustes rápidos no habla con el kernel: cambia ajustes de Android, y la app `cn.nubia.fan` los pasa a `/sys/kernel/fan` (`fan_enable`, `fan_speed_level`, `fan_speed_count` = RPM). Desde Arch y desde ADB esos archivos se leen sin root; Termux y las apps comunes no pueden.

| Ajuste (`settings put system …`) | Valor | Efecto |
|---|---|---|
| `fan_state_of_manual` | `2` / `-2` | Prende / apaga |
| `fan_state_of_mode` | `1` / `0` | Normal (nivel 2, ~8.400 RPM) / fuerte (nivel 4, ~16.400 RPM) |

`global game_fan_off_on` es solo un reflejo del estado: cambiarlo no hace nada.

Dos cosas que pasaron:

- **La app del ventilador se puede trabar.** El botón dice prendido y gira a 0 RPM. Mientras siga así, ni el botón ni `ventilador.sh` hacen nada, porque los dos van por los ajustes. Con root se prende directo: `su -c 'echo 1 > /sys/kernel/fan/fan_enable'` (`0` lo apaga).
- **Un solo `auto` a la vez.** `arrancar` mira los procesos con `pgrep`. La versión anterior guardaba el PID en un archivo y llegó a haber seis `auto` corriendo juntos.

#### En Evolution X: un módulo de KernelSU

Evolution X no trae `cn.nubia.fan`, así que los ajustes de arriba y `ventilador.sh` no hacen nada. El ventilador lo maneja la app de ajustes de la ROM, que no mira la temperatura: lo prende con la carga rápida, el modo de rendimiento y los juegos, y, si su modo manual está prendido, cada vez que se prende la pantalla.

Acá lo maneja un módulo de KernelSU, `ventilador_auto`, que escribe directo en `/sys/kernel/fan`:

| Mira | Sube | Baja |
|---|---|---|
| Piel (`skin-msm-therm`) | Nivel 2 desde 40 °C, nivel 5 desde 44 °C | De 5 a 2 bajo 42 °C; apaga bajo 37 °C |
| Procesador (la zona más caliente de `cpu-*` y `cpuss-*`) | Nivel 3 desde 75 °C, nivel 5 desde 85 °C | Lo sostiene hasta bajar de 65 °C |

Manda el más alto de los dos. Mira cada 5 s con el procesador arriba del 40 % de uso o de 75 °C, cada 15 s si hay algo de uso o el ventilador está prendido, y cada 60 s en reposo; la espera no despierta al teléfono. Tiene tres modos, `auto`, `prendido` y `apagado`, que se cambian con el botón del módulo en KernelSU o con un mosaico de los ajustes rápidos de la app de temperaturas ([`06-launcher/`](../06-launcher/)). Para que no se pelee con el módulo, el modo manual de la app de la ROM tiene que quedar apagado.

El código del módulo todavía no está en este repositorio.

## Bosquejo: `entradas.sh`

> Escrito antes de que llegara el teléfono y nunca usado en él. La idea era manejar Sway con las entradas físicas. El slider terminó en el asistente de voz, los gatillos no mandan eventos y Sway sigue sin probar en el teléfono. Queda como referencia. La lógica de los gatillos está probada con eventos falsos en una PC.

| Entrada | Acción |
|---|---|
| Slider afuera | Muestra el teclado en pantalla |
| Slider adentro | Lo esconde |
| Gatillo izquierdo | Pantalla de trabajo anterior |
| Gatillo derecho | Pantalla de trabajo siguiente |
| Los dos gatillos juntos | Asistente de voz (de nuevo para cortar) |

Los gatillos actúan **al soltarlos**: así, si apretás los dos juntos, la pantalla no se mueve antes de que arranque el asistente.

```bash
SLIDER=SW_PEN_INSERTED GATILLO_IZQ=CODIGO GATILLO_DER=CODIGO ./entradas.sh
```

Si el teclado aparece al revés (al meter el slider en vez de sacarlo): `SLIDER_INVERTIDO=1`. Para que arranque solo: un script en `~/.termux/boot/` con **Termux:Boot**.

### Cómo habla con Sway

El demonio corre en Termux, pero Sway vive adentro de Arch. Para hablarle, busca el socket de Sway en el `/tmp` del chroot (por eso [`sway/iniciar.sh`](../sway/iniciar.sh) pone `XDG_RUNTIME_DIR` en `/tmp`) y llama a `swaymsg` con `chroot`.

El teclado en pantalla ([wvkbd](https://github.com/jjsullivan5196/wvkbd)) se controla con señales: `SIGUSR2` lo muestra y `SIGUSR1` lo esconde.

### Modo escritorio con teclado Bluetooth

Del mismo bosquejo: detecta un teclado Bluetooth y levanta Termux:X11 con Sway.

```bash
#!/data/data/com.termux/files/usr/bin/bash
TECLADO="Keyboard"   # parte del nombre del teclado BT

while true; do
  if su -c cat /proc/bus/input/devices | grep -qi "$TECLADO"; then
    if ! pgrep -f termux-x11 >/dev/null; then
      ~/Arch-Magic/sway/escritorio.sh &
    fi
  else
    pkill -f termux-x11
  fi
  sleep 3
done
```
