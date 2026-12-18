# 03-chroot — Arch Linux en chroot

Arch Linux ARM corriendo sobre el kernel de Android, casi nativo y con acceso real al hardware. **Requiere root** (Etapa 2).

> **Probado en el teléfono (15/10/2026):** RM10 Pro, RedMagicOS 10.0.9 EEA, root de GhostLock. `instalar` (13 s, con la imagen ya bajada), `configurar` (saca kernel y firmware, Landlock no disponible → pacman sin sandbox, `-Syu` y `sudo git curl base-devel`), `entrar gauchito`, `sudo` con contraseña, y Claude Code instalado adentro con su instalador oficial (`curl -fsSL https://claude.ai/install.sh | bash`). Lo que apareció en el teléfono y no en la PC: el `mount` de Android no estaba en el PATH al pasar a root, y el usuario necesitaba un UID que no fuera 1000 (en Android es `system`). El `tar` de Termux no copia las *capabilities* de archivo: solo afecta a `newuidmap`/`newgidmap`. Falta probar en el teléfono: `huella` y `desmontar`. `entrar` muestra `tty: ttyname error`, sin consecuencias.

## Uso

Desde Termux, como usuario normal (el script pide root solo):

```bash
pkg install curl tar mount-utils
cd ~/Arch-Magic/03-chroot

./arch.sh instalar      # descarga Arch Linux ARM (~600 MB) y lo descomprime
./arch.sh configurar    # DNS, pacman, idioma, zona horaria y tu usuario
./arch.sh entrar gauchito
```

| Comando | Qué hace |
|---|---|
| `instalar` | Descarga `ArchLinuxARM-aarch64-latest.tar.gz` y lo descomprime en `/data/local/arch` |
| `configurar` | Primer arranque: DNS, grupos de red, llaves de pacman, `pacman -Syu`, `sudo`, idioma, zona horaria y usuario. Borra el usuario `alarm` que trae la imagen |
| `entrar [usuario]` | Monta todo y abre una consola. Sin usuario, entra como root |
| `montar` | Monta todo sin abrir consola. Lo usan el asistente de voz y el demonio de entradas |
| `desmontar` | Desmonta todo, de adentro hacia afuera |
| `estado` | Muestra qué está montado |
| `huella` | Usa la huella digital para `sudo`. `huella quitar` vuelve a solo contraseña |

`entrar` se puede llamar las veces que quieras: lo que ya está montado no se vuelve a montar.

## Huella digital para sudo

> En el RM10, **desbloquear el bootloader apaga el lector de huellas**: Android deja de verlo y no hay arreglo publicado. La huella para `sudo` anda con root temporal (GhostLock, bootloader bloqueado); con unlock, `sudo` cae siempre a la contraseña. Ver [`02-root/`](../02-root/#lo-que-se-pierde).

Linux no puede leer el sensor de huellas: lo maneja Android. Así que se hace un puente:

```
sudo (Arch) → huella-pam → socket → huella.sh (Termux) → cartel de huella de Android
```

```bash
pkg install termux-api socat jq   # y la app Termux:API de F-Droid
./arch.sh huella                  # instala el lado de Arch (una sola vez)
./huella.sh                       # dejarlo corriendo (o con Termux:Boot)
```

Cuando hagas `sudo` en Arch, aparece el cartel de Android con quién lo pide y **qué comando** quiere correr (por ejemplo `gauchito quiere usar sudo: sudo pacman -Syu`). Así, si Claude Code pide `sudo`, sabés para qué antes de poner el dedo. Los caracteres raros se muestran como `?`, para que un comando tramposo no se disfrace de otro.

**La contraseña nunca deja de andar.** Si la huella falla, si tocás "Usar contraseña", si pasan 30 segundos o si `huella.sh` no está corriendo, sudo te pide la contraseña como siempre. Para volver a solo contraseña: `./arch.sh huella quitar`.

Por qué no se puede trampear desde Arch: el socket vive en una carpeta que es del usuario de Termux con permisos `700`. Los usuarios de Arch no pueden ni mirarla, así que no pueden poner un socket falso que conteste "OK". Solo root (o sea, sudo) llega.

Probado en una PC con `sudo` y PAM de verdad y un sensor simulado: huella buena entra sin contraseña, huella mala cae a la contraseña, y sin demonio también. Vuelto a probar el 13/10 con el comando en el cartel: huella buena, mala, sin demonio y huella que tarda demasiado. En esa prueba apareció que `pam_exec` corre el programa como el usuario y no como root, por eso la regla lleva `seteuid`.

## Configuración

Por variables de entorno, sin tocar el script:

| Variable | Por defecto |
|---|---|
| `ARCH_RAIZ` | `/data/local/arch` |
| `ARCH_USUARIO` | `gauchito` |
| `ARCH_UID` | `7000` (no 1000: en Android ese número es `system`) |
| `ARCH_IDIOMA` | `es_UY.UTF-8` |
| `ARCH_ZONA` | `America/Montevideo` |
| `COMPARTIDA_ANDROID` | `/sdcard/Arch-Magic` |

```bash
ARCH_USUARIO=franco ./arch.sh configurar
```

## Qué se monta

| Adentro de Arch | Viene de | Para qué |
|---|---|---|
| `/proc`, `/sys` | kernel | Lo básico de cualquier Linux |
| `/dev`, con `/dev/pts` adentro | Android | Dispositivos y terminales (las mismas que Termux). Montado con `rbind` y `make-rslave`: lo que pase de este lado no vuelve a Android |
| `/dev/shm`, `/tmp` | RAM | Temporales; se borran al desmontar |
| `/tmp/.X11-unix` | Termux:X11 | Que Sway pueda dibujar en `DISPLAY=:0` |
| `/mnt/android` | `/sdcard/Arch-Magic` | **La única** carpeta compartida con Android |
| `/opt/arch-magic` | Este repo (en Termux) | Que Sway y compañía usen los mismos scripts, sin clonar dos veces. Tu usuario de Arch lo puede leer, no escribir |
| `/run/arch-magic` | Termux | El socket de la huella para `sudo` (solo lo ve root) |

El resto de `/sdcard` y las particiones de Android **no se ven** desde Arch. Es a propósito: Claude Code trabaja ahí adentro y no tiene por qué tocar tus fotos.

## Detalles de Android que el script resuelve

- **`/data` viene con `nosuid`**: sin remontarlo, `sudo` no funciona. El script lo remonta con `dev,suid`.
- **pacman no encuentra el punto de montaje de `/`** al revisar el espacio libre: el script monta la raíz de Arch sobre sí misma, como hace `arch-chroot`.
- **pacman 7 se encierra con Landlock** y el kernel de Android puede no dejarlo: `configurar` prueba `pacman -Sy` y, si falla por eso, agrega `DisableSandbox` solo. (Mirar `/sys/kernel/security/lsm` no alcanza: en la prueba en PC decía que sí y pacman falló igual.)
- **pacman toca `/dev` y `/sys` sin avisar**: cada vez que instala algo, `systemd-tmpfiles` arregla dueños y permisos de dispositivos (sonido, `/dev/kvm`, `/dev/loop-control`…). Acá son los de Android, así que podría romper el sonido de Android hasta reiniciar. `configurar` pone un hook en `/etc/pacman.d/hooks/` que hace lo mismo pero deja afuera `/dev`, `/sys` y `/proc`. Apareció en la prueba en PC.
- **La imagen trae kernel, firmware y mkinitcpio** para placas como la Raspberry. En Android no sirven: `configurar` los saca antes de actualizar (1,3 GB menos).
- **No hay `/etc/resolv.conf`**: Android resuelve DNS por otro lado. Se escribe uno con 1.1.1.1 y 8.8.8.8.
- **Red restringida por grupo**: el kernel de Android solo deja usar internet a los grupos `aid_inet` (3003) y `aid_net_raw` (3004). Se crean en Arch y se agregan root, tu usuario y `alpm`, que es con el que pacman descarga.
- **El `mount` de Android no entiende `--make-rprivate` ni `--make-rslave`**: es el de toybox, contesta `bad /etc/fstab` y no hace nada. El script usa para eso el de util-linux (`pkg install mount-utils`) y corta si falla. Sin esos dos pasos, el `/dev` de Arch queda compartido con el de Android: su `/dev/pts` tapa el de Android y Termux no abre más (`Cannot open /dev/ptmx`). Si `/dev` quedó compartido, **no lo desmontes a mano**: se llevaría las terminales de Android. Reiniciá.
- **El `su` de KernelSU Next le pasa al script el `PATH` de Termux**, que no tiene `/system/bin`: el script llama a `mount` por su ruta completa.
- **Los montajes se pierden al reiniciar**, aunque el root sea permanente. Nada los rehace solo: se montan al entrar.
- **Los montajes se pierden entre sesiones de su**: el script usa `su --mount-master` (Magisk y KernelSU) para que queden en el espacio de nombres global.

## Lo que el kernel de Android no trae

Arch usa el kernel del teléfono (6.6.30, armado por Google para Android): no hay máquina virtual ni emulación. Las llamadas al sistema son las de cualquier Linux, y por eso los programas de Arch andan. Lo que cambia es qué viene incluido. Revisado en `/proc/config.gz` del NX789J:

| Falta | Qué no anda |
|---|---|
| systemd como PID 1 (el 1 es el `init` de Android) | `systemctl`: los servicios se arrancan a mano o con scripts. Los avisos de systemd en pacman son inofensivos |
| System V IPC y colas POSIX (`CONFIG_SYSVIPC`, `CONFIG_POSIX_MQUEUE`) | PostgreSQL, y todo lo que use `shmget` (como MIT-SHM en X11) |
| User y PID namespaces (`CONFIG_USER_NS`, `CONFIG_PID_NS`) | Docker, Podman, Flatpak y bubblewrap. Chrome y Electron, solo con `--no-sandbox` |
| btrfs y NTFS | Pendrives en NTFS (FAT32 y ext4 sí) |

A favor:

- **Páginas de 4K.** Otros teléfonos con Android 15 usan 16K, y con eso mucho software se rompe.
- **Módulos de CAN y USB-serie cargados**: `can`, `slcan`, `vcan`, `usbserial`, `ftdi_sio` y `cdc_acm`. Faltan `cp210x` y `ch341`, que son los de los adaptadores baratos.
- **El matador de procesos de Android no cuenta a Arch.** Los procesos del chroot quedan fuera del grupo de la app de Termux, así que una compilación larga no se corta por eso.
- **La GPU se puede usar**: ver [`07-gpu/`](../07-gpu/).

## Si algo falla

- **pacman no descarga nada** (`failed retrieving file`): revisá que `alpm` esté en `aid_inet` con `id alpm`. Si sigue fallando, en `/etc/pacman.conf` comentá `DownloadUser = alpm`.
- **pacman se queja del sandbox** (Landlock) igual: revisá que `DisableSandbox` esté en la sección `[options]` de `/etc/pacman.conf`.
- **`sudo: effective uid is not 0`**: `/data` quedó con `nosuid`. Salí y volvé a entrar con `./arch.sh entrar`.
- **`desmontar` dice que algo está ocupado**: hay un proceso de Arch todavía corriendo. Lo desmonta en diferido igual, pero conviene cerrar todo antes.

## Sin root

Mientras no haya root (o si no querés rootear): Arch con `proot-distro`. Es más lento y no ve el hardware, pero anda desde el primer día y no toca nada de Android.

```bash
./sin-root.sh instalar     # proot-distro, Termux:X11 y Arch
./sin-root.sh configurar   # pacman -Syu, idioma, zona horaria y tu usuario
./en-arch.sh               # consola en Arch
```

Igual que con root, de `/sdcard` solo se ve `/sdcard/Arch-Magic` (en `/mnt/android`) y el repo aparece en `/opt/arch-magic`. El `/tmp` es el de Termux, para que Sway encuentre a Termux:X11.

En proot, `sudo` no pide contraseña: el root es simulado y no puede tocar Android, así que no hay nada que proteger. Si `sudo` se queja de permisos (pasa en algunos proot), entrá como root con `ARCH_USUARIO=root ./en-arch.sh`.

## Con root o sin root: `en-arch.sh`

Los otros scripts (el asistente de voz, el escritorio) no llaman a `arch.sh` ni a `proot-distro`: llaman a `en-arch.sh`, que elige solo.

```bash
./en-arch.sh                       # consola
./en-arch.sh claude --version      # un comando (la entrada estándar pasa derecho)
ARCH_MODO=proot ./en-arch.sh       # forzar un modo
```

Si hay root y Arch está instalado con `arch.sh`, entra por chroot. Si no, por proot. Así, el día que rootees, instalás el chroot y todo lo demás sigue igual.
