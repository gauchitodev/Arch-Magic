# termux

Cómo está configurado Termux en este teléfono. Arch se usa desde acá: no tiene terminal propia.

## Apps

Todas tienen que venir de la misma fuente que Termux, porque van firmadas con la misma llave:

| App | Para qué |
|---|---|
| Termux | La terminal. Desde acá se entra a Arch |
| Termux:X11 | Las ventanas de los programas de Arch (ver [`07-gpu/`](../07-gpu/)) |
| Termux:Widget | Los atajos de la pantalla de inicio (ver [`06-launcher/`](../06-launcher/)) |
| Termux:API y Termux:Boot | Instaladas. Las piden los bosquejos de [`05-voice/`](../05-voice/) y [`04-input/`](../04-input/) |

## Entrar a Arch

Un alias en el `.bashrc` de Termux:

```bash
alias arch='~/Arch-Magic/03-chroot/en-arch.sh'
```

Después de reiniciar el teléfono hay que rehacer el root, los montajes y el candado antes de entrar. Lo hace el atajo "Inicio" de Termux:Widget.

## Teclado

[Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard). Gboard a veces no mandaba el Enter en Termux y la causa nunca quedó clara.

Con un teclado completo en pantalla, la fila de teclas extra de Termux queda en dos: abrir el teclado y abrir el panel de sesiones. En `~/.termux/termux.properties`:

```properties
extra-keys = [['KEYBOARD','DRAWER']]
terminal-toolbar-height = 0.6
```

Para dictar, [FUTO Voice Input](https://voiceinput.futo.org) en la tecla del micrófono de Unexpected Keyboard. Usa Whisper y anda sin internet.

## Sesiones

| Atajo | Qué hace |
|---|---|
| Ctrl+Alt+C | Sesión nueva |
| Ctrl+Alt+N / Ctrl+Alt+P | Sesión siguiente / anterior |
| Ctrl+Alt+K | Muestra o esconde el teclado |

Se pueden mandar por ADB con `input keycombination`.

## Tropiezos

- **La Barra lateral Z-Smart** de ZTE se abre con el mismo deslizamiento que el panel de sesiones de Termux. Se apaga buscando "Z-Smart" en Ajustes.
- **Termux crea los archivos con permisos `600`.** El usuario de Arch no los puede leer hasta que se les cambia el permiso, aunque estén en el repo compartido.
- **`su` a secas no anda** con KernelSU: hay que llamarlo con la ruta completa, `/system/bin/su`.
- **Termux no puede leer `/sys`** fuera de un `su -c`. Las temperaturas y el ventilador se miran desde Arch.
- **Para que Arch vea a Termux:X11**, `termux-x11 :0 &` tiene que estar corriendo antes de entrar con `arch`.
