# Arch-Magic

[English](README.md) · **Español**

**Arch Linux en un teléfono, trabajando junto a Android.**

Arch-Magic pone un Arch Linux ARM completo en un RedMagic 10 Pro y lo conecta con el resto del equipo: la pantalla, la voz, la GPU, el ventilador y las apps de Android. Todo corre en el teléfono, sin desbloquear el bootloader ni escribir una sola partición.

![Arch Linux ARM en el RedMagic 10 Pro](capturas/fastfetch.jpg)

El proyecto empezó en octubre de 2026 como un experimento: ver hasta dónde llegaba Linux en un teléfono. En dos meses pasó a usarse todos los días para programar, compilar y manejar el propio equipo. El objetivo ahora es [Arch en pantalla completa, con kernel propio](#hoja-de-ruta).

[Instalación](INSTALACION.md) · [Hoja de ruta](#hoja-de-ruta) · [Estado](#estado) · [Riesgos y límites](#riesgos-y-límites) · [Bitácora](BITACORA.md)

## Qué resuelve

Un teléfono de gama alta tiene procesador, memoria y GPU de sobra, y Android deja usar una parte. Termux acerca la terminal, pero corre sobre la libc de Android y no ejecuta programas compilados para un Linux común. Con Arch al lado, el mismo equipo suma:

- **Desarrollo completo.** Los repos de Arch Linux ARM, el AUR, Node, Python, compiladores, git y ssh, igual que en una PC.
- **Apps de Android compiladas en el teléfono.** Java 21, aapt2, d8 y apksigner, sin `sudo` ni Gradle. Se escriben, se firman y se instalan sin otra computadora.
- **Un agente que maneja el equipo.** Claude Code corre nativo en Arch, lee la pantalla de Android como texto y hace gestos exactos. No abre puertos de red: atiende por un socket que solo aceptan root, ADB y el usuario de Arch.
- **Control por voz.** El slider físico abre el micrófono. Al cerrarlo, el pedido llega a Arch y la respuesta sale en voz alta.
- **GPU desde Linux.** Vulkan y OpenGL con los drivers libres de Mesa, usados también para correr redes neuronales.
- **Hardware desde la consola.** Ventilador, temperaturas y entradas físicas.

## Resultados medidos

Todo en el teléfono, un RedMagic 10 Pro con Snapdragon 8 Elite.

| Prueba | Resultado |
|---|---|
| Leer la pantalla de Android, con todas las ventanas | 2,7 ms |
| Compilar, firmar y empaquetar una app de Android | Unos 15 s |
| Compilar el driver de la GPU (Mesa) desde cero | 4 min 50 s |
| API gráficas disponibles en Arch | Vulkan 1.4 y OpenGL 4.6 |
| Mandelbrot en pantalla completa, GPU contra un núcleo | Entre 28 y 61 veces más rápido |
| Agrandar cuatro veces una foto de 3 MP con Real-ESRGAN | 7 min 30 s |
| Pregunta simple por voz, hasta empezar la respuesta | Unos 7 s |

<p align="center"><img src="capturas/gpu-mandelbrot.png" width="260" alt="Mandelbrot calculado por la GPU desde Arch"><br><sub>Mandelbrot de 1216×2688 calculado por la GPU desde Arch</sub></p>

De acá salieron dos apps publicadas: [RM-VidCamPro](https://github.com/gauchitodev/RM-VidCamPro), una cámara de video que cambia de lente sin cortar la grabación, y [Velocidad Libre](https://github.com/gauchitodev/velocidad-libre), que dice la velocidad en voz alta durante un viaje.

## Cómo funciona

```
┌───────────── Android ─────────────┐      ┌──────────── Arch Linux ARM ───────────┐
│ Llamadas, cámara, mapas, apps     │      │ pacman, compiladores, git, ssh        │
│ Servicio de accesibilidad (Manos) │◄────►│ Claude Code                           │
│ Micrófono y altavoz (Asistente)   │ sock │ Vigía del slider y de la voz          │
│ ADB local, cerrado a la red       │      │ Mesa: Turnip (Vulkan), Zink (OpenGL)  │
└─────────────────┬─────────────────┘      └───────────────────┬───────────────────┘
                  └──────── kernel de Android 6.6 (GKI) ───────┘
```

Arch vive en un chroot sobre el kernel de Android, con el root temporal de [GhostLock](02-root/#camino-1--ghostlock-root-temporal-sin-desbloquear). El bootloader sigue bloqueado, el arranque sigue verificado y el lector de huellas funciona. Android conserva sus apps y datos.

El código de Manos y del asistente de voz todavía no está en este repositorio.

## Hoja de ruta

La etapa siguiente es que Arch ocupe toda la pantalla, con su propio systemd, sobre un kernel compilado para este equipo. **Todavía no está hecha.** El plan:

| Paso | Qué incluye |
|---|---|
| 1. Desbloqueo | Respaldo completo guardado fuera del teléfono, y después el bootloader |
| 2. Base nueva | Evolution X, con llamadas, datos, cámara y huella comprobados |
| 3. Kernel propio | Compilar el kernel publicado sin cambios, arrancar con él y recién después modificarlo |
| 4. Arch en pantalla completa | Escritorio con GPU y systemd; Android queda a un reinicio |
| 5. Apps de Android en Arch | [Waydroid](https://waydro.id), que corre Android en un contenedor |

El camino se abrió en noviembre de 2026 con el trabajo de [devnotcc](https://github.com/devnotcc) para este mismo modelo: [Evolution X](https://github.com/devnotcc/nx789j-evox), el [código del kernel](https://github.com/devnotcc/android_kernel_nubia_nx789j) y un [Debian con KDE](https://github.com/devnotcc/nx789j-linux) que usa la pantalla completa sobre el kernel de Android.

Puntos abiertos:

- **Firmware.** Esa ROM pide RedMagicOS 11.0.4 y este equipo está en 10.0.9. No hay, hasta donde pude encontrar, un desbloqueo documentado desde esa versión.
- **Compatibilidad.** En Waydroid, las apps de bancos, el video con protección de copia y los juegos pesados son los casos más dudosos.
- **Componentes cerrados.** El módem, la cámara y varios controladores dependen de piezas hechas para Android, así que una parte de Android va a seguir abajo.

## Estado

Al 14 de diciembre de 2026.

| Componente | Estado |
|---|---|
| Arch en chroot y Claude Code ([`03-chroot/`](03-chroot/)) | En uso diario |
| Root temporal, respaldo del módem y limpieza de apps ([`02-root/`](02-root/), [`01-debloat/`](01-debloat/)) | En uso diario |
| ADB local cerrado a la red, ventilador y slider ([`04-input/`](04-input/)) | En uso diario |
| Lectura y control de la pantalla (Manos) | En uso diario |
| Asistente de voz ([`05-voice/`](05-voice/)) | En uso diario |
| Compilación de apps de Android desde Arch | Funciona |
| Vulkan, OpenGL y Real-ESRGAN en la GPU ([`07-gpu/`](07-gpu/)) | Funciona |
| Programas con ventana, por Termux:X11 | Funciona |
| Sway con modo móvil y escritorio ([`sway/`](sway/)) | Escrito y probado en PC; falta en el teléfono |
| Arch sin root, con proot | Escrito; sin probar en este equipo |
| `sudo` con huella digital | Probado en PC; en pausa |
| Gatillos de hombro | En pausa: no mandan eventos fuera del modo juego |
| Arch en pantalla completa y kernel propio | Próxima etapa |

## Riesgos y límites

- **El firmware queda congelado.** GhostLock usa una falla del kernel (CVE-2026-43499). Mientras el equipo siga vulnerable para esto, también lo está para una app maliciosa: conviene instalar poco y de fuentes conocidas.
- **El root dura hasta reiniciar.** Después hay que rehacer montajes y servicios; acá lo hace un atajo.
- **ADB pasa a ser root.** El puerto tiene que quedar cerrado a la red con el [candado](04-input/#el-candado-del-5555).
- **Temperatura.** Compilando, los dos núcleos rápidos llegan a 104 °C en segundos. Los scripts de compilación los dejan afuera y frenan a los 70 °C.
- **Desbloquear es otro nivel de riesgo.** Borra el teléfono, anula la garantía y puede dejarlo inutilizable o sin IMEI.

Antes de empezar, leé [las precauciones completas](INSTALACION.md#antes-de-empezar).

## Equipo

| | |
|---|---|
| Modelo | RedMagic 10 Pro (NX789J Global / NX789S China) |
| SoC | Qualcomm Snapdragon 8 Elite (SM8750), GPU Adreno 830 |
| Pantalla | 7", 1216×2688 |
| Extras | Ventilador interno, slider físico, gatillos de hombro, batería de 7050 mAh |
| Firmware | RedMagicOS 10.0.9 EEA (Android 15, kernel 6.6.30) |

## Créditos y referencias

- [GhostLock](https://github.com/YuKongA/ghostlock-app) y [KernelSU](https://kernelsu.org): el root temporal
- **SYXZ**, autor de ZTE Family Toolbox, y **AdaUnlocked**, por la [guía de unlock en XDA](https://xdaforums.com/t/red-magic-11-pro-guide-bootloader-unlock-free-also-support-rm10-pad3pro-z70u-z80u-unlock-zte-family-toolbox.4780930/)
- [Hilo del RedMagic 10 Pro en XDA](https://xdaforums.com/t/redmagic-10-pro.4711211/) y la [wiki de RedMagic](https://mkonic.github.io/redmagic-wiki/rm10pro/overview)
- [devnotcc](https://github.com/devnotcc): Evolution X, kernel y Debian para el NX789J
- [Termux](https://termux.dev) y [Termux:X11](https://github.com/termux/termux-x11)
- [Mesa](https://mesa3d.org): Turnip y Zink
- [Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN-ncnn-vulkan) y [ncnn](https://github.com/Tencent/ncnn)
- [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard), [FUTO Voice Input](https://voiceinput.futo.org) y [Lawnchair](https://lawnchair.app)

## Licencia

[MIT](LICENSE). Las fotos tienen sus propios términos: ver [NOTICE](NOTICE).

---

Desarrollado en Flores, Uruguay, por [gauchitodev](https://github.com/gauchitodev), operador de maquinaria agrícola y autor de [sway-deere](https://github.com/gauchitodev/sway-deere).
