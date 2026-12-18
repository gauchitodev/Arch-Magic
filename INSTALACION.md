# Instalación

Pasos para repetirlo en un RedMagic 10 Pro (NX789J). Qué es el proyecto y en qué estado está: [README](README.es.md).

## Antes de empezar

- El camino con el bootloader bloqueado no escribe ninguna partición. El riesgo grande está en el desbloqueo, que en este teléfono se hizo en la noche del 14 al 15 de diciembre de 2026: el orden y los respaldos están en la [bitácora](BITACORA.md#día-62-1512).
- **Con el bootloader bloqueado, una partición modificada deja el teléfono sin arrancar.** Nunca toques «Instalar» en KernelSU ni uses Magisk: ver las reglas en [`02-root/`](02-root/#camino-1--ghostlock-root-temporal-sin-desbloquear).
- **No actualices el firmware.** El actualizador (`com.zte.zdm`) se desactiva por `adb`, sin entrar a la pantalla de actualizaciones: ver [`02-root/`](02-root/#paso-0--frenar-las-actualizaciones-hoy).
- **Cerrá el puerto de ADB a la red** antes de abrirlo: con este root, quien entra por ADB es root. Ver el [candado](04-input/#el-candado-del-5555).
- Con root, `arch.sh` remonta `/data` con `dev,suid` (si no, `sudo` no anda en Arch). Vale para todo Android hasta reiniciar.
- El kernel y los drivers siguen siendo los de Android: `pacman -Syu` actualiza los programas de Arch, no el kernel.

Sobre el desbloqueo, por si alguien va por ese camino:

- Borra todo el teléfono, anula la garantía y puede **apagar el lector de huellas**: con el sistema de fábrica, en el RM10 Android deja de verlo. El autor de Evolution X dice que en su ROM anda; acá se está comprobando en el uso diario.
- Las apps de banco y pagos revisan el estado del bootloader y dejan de andar.
- En el 10 Pro, ZTE deshabilitó `fastboot flashing unlock`. El único método conocido usa el modo EDL (9008) con ZTE Family Toolbox, y un error en EDL puede dejar el teléfono inutilizable.
- **Respaldá el módem antes de flashear.** Las particiones con el IMEI son únicas de cada teléfono: si un flasheo las pisa, no hay señal nunca más. Ver [`02-root/`](02-root/#respaldo-obligatorio-antes-de-flashear).
- Nunca flashees un `vbmeta` para deshabilitar AVB desde fastboot: deja el equipo en bootloop y solo se recupera por EDL.
- No cuentes con un seguro: suelen excluir los daños por "configuración del sistema o programación".

## Etapas

| Etapa | Carpeta | Qué hace |
|---|---|---|
| 0 | — | Sacarlo de la caja: anotar el firmware y frenar las actualizaciones |
| 1 | [`01-debloat/`](01-debloat/) | Sacar las apps de fábrica que sobran |
| 2 | [`02-root/`](02-root/) | Root temporal con GhostLock y respaldo del módem |
| 3 | [`03-chroot/`](03-chroot/) | Arch Linux en chroot y Claude Code |
| 4 | [`04-input/`](04-input/) | ADB local, candado, ventilador y slider |
| 5 | [`05-voice/`](05-voice/) | Asistente de voz |
| 6 | [`06-launcher/`](06-launcher/) | Pantalla de inicio y widgets |
| 7 | [`07-gpu/`](07-gpu/) | La GPU desde Arch |
| 8 | [`08-cortina/`](08-cortina/) | La cortina de notificaciones, como módulo de LSPosed (necesita root permanente) |
| — | [`termux/`](termux/) | Cómo está configurado Termux |
| — | [`sway/`](sway/) | Sway con modo móvil y escritorio (sin probar en el teléfono) |

### Etapa 0 — Sacarlo de la caja

1. Ajustes → Acerca del teléfono → anotar la **versión de firmware**.
2. Anotar el **IMEI** (`*#06#`) y sacarle una foto a la etiqueta de la caja.
3. **Desactivar el actualizador** sin entrar a la pantalla de actualizaciones: ver [`02-root/`](02-root/#paso-0--frenar-las-actualizaciones-hoy).
4. Si más adelante vas a desbloquear el bootloader, no cargues cuentas ni datos todavía: el desbloqueo borra todo.

### Etapa 1 — Debloat

Sacar las apps de fábrica que sobran, de forma reversible (`pm uninstall --user 0`):

```bash
01-debloat/debloat.sh listar      # qué trae de fábrica
01-debloat/debloat.sh sacar       # saca lo de sacar.txt, pidiendo confirmación
01-debloat/debloat.sh restaurar   # vuelve todo atrás
```

Lo que maneja el ventilador y el rendimiento no se saca. Detalles en [`01-debloat/`](01-debloat/).

### Etapa 2 — Root

Hay dos caminos, los dos en [`02-root/`](02-root/):

- **GhostLock**, el que se usó acá hasta el 14 de diciembre de 2026: root temporal sin desbloquear ni flashear nada. Se repite después de cada reinicio y depende de que el kernel exacto esté soportado.
- **Unlock**: root permanente. El bootloader se desbloquea con ZTE Family Toolbox (Windows, modo EDL) y se borra todo. En este teléfono se hizo en la noche del 14 al 15 de diciembre de 2026, desde la 10.0.9, y después fueron el firmware 11.0.4 y Evolution X, que trae KernelSU Next en el kernel: ver la [bitácora](BITACORA.md#día-62-1512).

Con cualquiera de los dos, lo primero es `respaldo-efs.sh`: copia el módem (IMEI y señal) y el arranque de fábrica, y solo lee.

### Etapa 3 — Arch Linux

Desde Termux:

```bash
cd ~/Arch-Magic/03-chroot
./arch.sh instalar && ./arch.sh configurar && ./arch.sh entrar gauchito
```

Claude Code, adentro de Arch (pide plan Pro o Max, o una cuenta de Console):

```bash
curl -fsSL https://claude.ai/install.sh | bash
echo 'export PATH="$HOME/.local/bin:$PATH"' >> ~/.bashrc
```

Adentro del chroot, Claude Code ve Arch y una sola carpeta compartida con Android (`/mnt/android`). Al resto del teléfono llega recién con el ADB de la etapa 4.

Para quien no quiera root está `sin-root.sh`, que arma lo mismo con proot: más lento y sin acceso al hardware. Está escrito y sin probar en este teléfono. Detalles en [`03-chroot/`](03-chroot/).

### Etapa 4 — ADB, ventilador y slider

ADB contra el propio teléfono, para que Arch saque capturas, toque la pantalla y lea los botones:

```bash
04-input/adb-local.sh emparejar PUERTO CODIGO   # una vez, con Wi-Fi
04-input/adb-local.sh abrir PUERTO              # deja ADB en el 5555
04-input/adb-local.sh conectar
```

Antes de abrir el puerto va el [candado](04-input/#el-candado-del-5555).

Lo que mandan las entradas físicas del NX789J (`adb shell getevent -lt`):

| Entrada | Dispositivo | Evento |
|---|---|---|
| Slider | `gpio-keys_nubia` | `EV_SW SW_PEN_INSERTED` (1 afuera, 0 adentro) |
| Gatillos | `nubia_tgk_aw_sar0_ch0` / `sar1` | Nada fuera del modo juego: son capacitivos |

Con RedMagicOS, el slider abre el Game Space y te saca de la app en la que estés. Se apaga con dos comandos por ADB, sin root: ver [`04-input/`](04-input/#el-slider). En Evolution X no hay Game Space y la acción del slider la elige la app de ajustes de la ROM.

El ventilador, con RedMagicOS, se maneja con [`ventilador.sh`](04-input/ventilador.sh), que tiene un modo automático por temperatura. En Evolution X lo maneja un módulo de KernelSU, según la temperatura de la piel y del procesador: ver [`04-input/`](04-input/#en-evolution-x-un-módulo-de-kernelsu).

### Etapa 5 — Asistente de voz

```
slider afuera  → el teléfono escucha
slider adentro → el texto va a Claude Code, en Arch → la respuesta sale en voz alta
```

Una app chica en Android hace de oído y de voz, y un vigía en Arch lee el slider y llama a `claude -p`. Detalles en [`05-voice/`](05-voice/).

### Etapa 6 — Pantalla de inicio

El plan era un launcher propio y no se empezó. Con Evolution X el inicio es el launcher de Pixel que trae la ROM (antes era Lawnchair), con íconos neón y dos widgets propios: uno de temperaturas y otro con tres atajos a scripts de Termux, para rehacer todo después de reiniciar, reiniciar el asistente y abrir Claude Code. Detalles en [`06-launcher/`](06-launcher/).

### Etapa 7 — GPU

Android tiene su driver de la GPU, pero está hecho para la libc de Android y Arch no lo puede cargar. [Turnip](https://docs.mesa3d.org/drivers/freedreno.html), el driver libre de Mesa para Adreno, le habla a la GPU por el mismo driver del kernel que usa Android (kgsl), y [Zink](https://docs.mesa3d.org/drivers/zink.html) pone OpenGL arriba de Vulkan. El de los repos de Arch viene compilado solo para Linux de escritorio y acá no encuentra la GPU, así que se compila en el teléfono, sin `sudo`:

```bash
07-gpu/turnip.sh todo           # baja, compila y prueba
07-gpu/con-turnip.sh glxgears   # cualquier programa con la GPU
```

Detalles y resultados en [`07-gpu/`](07-gpu/).

### Etapa 8 — Cortina

Un módulo de LSPosed que cambia la cortina de notificaciones desde adentro del SystemUI. Necesita root permanente, NeoZygisk y Vector. Se compila en Arch y, antes de prenderlo, `verificar.sh` comprueba que el SystemUI instalado tenga todo lo que el módulo engancha:

```bash
cd 08-cortina
./compilar.sh     # con JAVA_HOME, AAPT2, ANDROID_JAR, D8_JAR y APKSIGNER_JAR
./verificar.sh    # tiene que decir «17 bien, 0 faltan»
```

Cómo instalarlo, cómo apagarlo en vivo y qué hacer si algo sale mal: [`08-cortina/`](08-cortina/).
