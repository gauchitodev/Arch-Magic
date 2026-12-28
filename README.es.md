# Arch-Magic

[English](README.md) · **Español**

**Arch Linux en un teléfono, trabajando junto a Android.**

Arch-Magic pone un Arch Linux ARM completo en un RedMagic 10 Pro y lo conecta con el resto del equipo: la pantalla, la voz, la GPU, el ventilador, las apps de Android y la propia interfaz del sistema. Todo corre en el teléfono. Empezó con el bootloader bloqueado y root temporal; desde el 15 de diciembre de 2026 el equipo está desbloqueado y usa Evolution X con root permanente. Los dos caminos están documentados.

![Arch Linux ARM en el RedMagic 10 Pro](capturas/fastfetch.jpg)

El proyecto empezó en octubre de 2026 como un experimento: ver hasta dónde llegaba Linux en un teléfono. En dos meses pasó a usarse todos los días para programar, compilar y manejar el propio equipo. Desde el 27 de diciembre además [arranca en pantalla completa](#hoja-de-ruta), con su propio systemd y un escritorio KDE Plasma, sobre un kernel compilado para este equipo.

[Instalación](INSTALACION.md) · [Hoja de ruta](#hoja-de-ruta) · [Estado](#estado) · [Riesgos y límites](#riesgos-y-límites) · [Bitácora](BITACORA.md)

## Qué resuelve

Un teléfono de gama alta tiene procesador, memoria y GPU de sobra, y Android deja usar una parte. Termux acerca la terminal, pero corre sobre la libc de Android y no ejecuta programas compilados para un Linux común. Con Arch al lado, el mismo equipo suma:

- **Desarrollo completo.** Los repos de Arch Linux ARM, el AUR, Node, Python, compiladores, git y ssh, igual que en una PC.
- **Apps de Android compiladas en el teléfono.** Java 21, aapt2, d8 y apksigner, sin `sudo` ni Gradle. Se escriben, se firman y se instalan sin otra computadora.
- **Un agente que maneja el equipo.** Claude Code corre nativo en Arch, lee la pantalla de Android como texto y hace gestos exactos. No abre puertos de red: atiende por un socket que solo aceptan root, ADB y el usuario de Arch.
- **Control por voz.** El slider físico abre el micrófono. Al cerrarlo, el pedido llega a Arch y la respuesta sale en voz alta.
- **GPU desde Linux.** Vulkan y OpenGL con los drivers libres de Mesa, usados también para correr redes neuronales.
- **Hardware desde la consola.** Ventilador, temperaturas y entradas físicas. Además, un módulo de KernelSU maneja el ventilador solo, según la temperatura de la piel y del procesador.
- **La interfaz de Android, cambiada desde adentro.** Una cortina de notificaciones dibujada dentro del SystemUI, una barra de estado que muestra la hora y los avisos en texto, íconos neón y widgets para la pantalla de inicio, todo hecho desde Arch. No se graba nada: son módulos de KernelSU y de LSPosed, overlays que se aplican en caliente y apps comunes.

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
│ SystemUI con un módulo LSPosed    │      │ Java, aapt2 y d8: APKs y módulos      │
└─────────────────┬─────────────────┘      └───────────────────┬───────────────────┘
                  └──────── kernel de Android 6.6 (GKI) ───────┘
```

Arch vive en un chroot sobre el kernel de Android. En este equipo ahora corre sobre [Evolution X](https://github.com/devnotcc/nx789j-evox), con el root de KernelSU Next que trae el kernel de la ROM, así que el root sobrevive a los reinicios. Los montajes no: se rehacen al entrar (lo hace `arch`). Android conserva sus apps y datos.

En un equipo bloqueado sigue sirviendo el camino original: root temporal con [GhostLock](02-root/#camino-1--ghostlock-root-temporal-sin-desbloquear), con el bootloader bloqueado, el arranque verificado y el lector de huellas andando.

El código de Manos y del asistente de voz todavía no está en este repositorio.

## La interfaz de Android

Desde el 15 de diciembre de 2026, una parte de la propia interfaz de Android también se hace desde Arch. No se graba nada ni se reemplaza ninguna app del sistema: un módulo de LSPosed corre dentro del SystemUI, módulos de KernelSU suman overlays y servicios, y el resto son apps comunes. Todo se escribe, se compila y se instala en el teléfono.

<p align="center"><img src="capturas/cortina-neon.jpg" width="260" alt="La cortina de notificaciones con el fondo neón, los mosaicos en flúor y la marquesina"> <img src="capturas/inicio-neon.jpg" width="260" alt="La pantalla de inicio con los íconos neón y la pastilla de la barra de estado"><br><sub>La cortina de notificaciones (18 de diciembre) y la pantalla de inicio con los íconos neón (15 de diciembre)</sub></p>

- **Cortina de notificaciones** ([`08-cortina/`](08-cortina/)). Un módulo de LSPosed que cambia la cortina de Android desde adentro del SystemUI: fondo negro con una franja flúor que corre en diagonal y cambia de color, mosaicos de ajustes rápidos en colores flúor y una marquesina con el día, una frase, la batería y la próxima alarma. También esconde la barra de estado, que reemplaza la pastilla. El fondo se anima solo con la cortina a la vista, a unos 72 cuadros por segundo; cerrada, no dibuja nada. Cada parte se apaga sin reiniciar.
- **Pastilla en la barra de estado** (Manos). Reemplaza la hora y los íconos de avisos por una pastilla de color: la hora, un sello que va rotando con el estado del sistema (VPN, Bluetooth, señal, Wi-Fi, batería, sonido, alarma, temperatura) y el último aviso de cada app, de a uno, con el color de esa app. Al lado, una banda con un bloque por cada estado activo: micrófono, cámara, llamada con su tiempo, grabación de pantalla y avisos en curso. Se esconde al abrir la cortina y en la pantalla de bloqueo; desde el 18 de diciembre ya no se esconde cuando aparece el panel del volumen.
- **Íconos neón.** 74 íconos dibujados con Python y Pillow. El launcher de Pixel no usa paquetes de íconos, así que se reemplaza el ícono de cada app: 49 apps con overlays fabricados que se aplican en caliente, sin reiniciar, y 15 con un módulo de KernelSU con overlays estáticos. 7 apps siguen con su ícono original, por APK partidos o recursos ofuscados.
- **Ventilador por temperatura.** Un módulo de KernelSU lee la temperatura de la piel y del procesador y elige el nivel: 2 desde 40 °C de piel y 5 desde 44 °C; 3 y 5 cuando el procesador llega a 75 y 85 °C. Con carga mira cada 5 s y en reposo cada 60 s, sin despertar al teléfono. Un mosaico de ajustes rápidos pasa de automático a prendido y a apagado.
- **Widgets** ([`06-launcher/`](06-launcher/)). Temperaturas y velocidad de la red, y atajos que corren scripts de Termux, con los colores de la combinación 141 de *A Dictionary of Color Combinations*, de Sanzo Wada.

<p align="center"><img src="capturas/pastilla.gif" width="800" alt="La pastilla de la barra de estado, en vivo"><br><sub>La pastilla en vivo: la hora, el sello que va rotando (batería, señal) y la canción que suena</sub></p>

De todo esto, por ahora solo el código de la cortina está en este repositorio.

## Hoja de ruta

La etapa actual es que Arch ocupe toda la pantalla, con su propio systemd, sobre un kernel compilado para este equipo. El escritorio arrancó en el teléfono el 27 de diciembre de 2026; falta dejarlo bien para el uso diario. El plan:

| Paso | Qué incluye |
|---|---|
| 1. Desbloqueo (hecho) | Respaldo completo guardado fuera del teléfono, y después el bootloader. Se hizo desde RedMagicOS 10.0.9 con ZTE Family Toolbox 1.3.4 |
| 2. Base nueva (hecho) | Firmware original 11.0.4 y después Evolution X (Android 17). Arch restaurado desde el respaldo. Llamadas, datos, cámara y huella se están comprobando en el uso diario |
| 3. Kernel propio (hecho) | El kernel publicado, compilado en una PC sin cambios, corre en el teléfono desde el 18 de diciembre. Se graba por fastbootd, y las imágenes de arranque de fábrica de las dos ranuras (boot, init_boot, vendor_boot, dtbo, vbmeta) están respaldadas fuera del teléfono. Los cambios propios vienen después |
| 4. Arch en pantalla completa (en curso) | Una imagen de Arch Linux ARM con KDE Plasma 6.8, que el [nx789j-linux](https://github.com/devnotcc/nx789j-linux) de devnotcc arranca desde un archivo en `/data` sin tocar ninguna partición. Android queda a un reinicio. Andan el escritorio, el Wi-Fi, SSH por Tailscale, Claude Code y la voz desde el slider. Los datos móviles todavía no conectan, no hay llamadas y el teléfono calienta mucho |
| 5. Apps de Android en Arch (empezado) | [Waydroid](https://waydro.id), que corre Android en un contenedor. Abre aplicaciones, pero van lentas y los servicios de Google todavía no funcionan |

<p align="center"><img src="capturas/plasma-acerca.jpg" width="300" alt="Preferencias de KDE, Acerca de este sistema: Arch Linux ARM, Plasma 6.8.4, kernel 6.6.92, Wayland, Adreno 830"><br><sub>Arch Linux ARM en pantalla completa en el teléfono (diciembre de 2026)</sub></p>

El camino se abrió en noviembre de 2026 con el trabajo de [devnotcc](https://github.com/devnotcc) para este mismo modelo: [Evolution X](https://github.com/devnotcc/nx789j-evox), el [código del kernel](https://github.com/devnotcc/android_kernel_nubia_nx789j) y un [Debian con KDE](https://github.com/devnotcc/nx789j-linux) que usa la pantalla completa sobre el kernel de Android.

Puntos abiertos:

- **Actualizaciones de firmware.** Para el desbloqueo quedó resuelto: funcionó desde la 10.0.9 y después se grabó el firmware 11.0.4. Para actualizar más adelante, ver la regla del anti-rollback en [Riesgos y límites](#riesgos-y-límites).
- **Compatibilidad.** En Waydroid, las apps de bancos, el video con protección de copia y los juegos pesados son los casos más dudosos.
- **Componentes cerrados.** El módem, la cámara y varios controladores dependen de piezas hechas para Android, así que una parte de Android va a seguir abajo.

## Estado

Al 28 de diciembre de 2026.

| Componente | Estado |
|---|---|
| Arch en chroot y Claude Code ([`03-chroot/`](03-chroot/)) | En uso diario |
| Bootloader desbloqueado, Evolution X y KernelSU Next | En uso diario desde el 15 de diciembre |
| Root temporal con el equipo bloqueado, respaldo del módem y limpieza de apps ([`02-root/`](02-root/), [`01-debloat/`](01-debloat/)) | Usado hasta el 14 de diciembre; sigue valiendo para equipos bloqueados |
| ADB local cerrado a la red y slider ([`04-input/`](04-input/)) | En uso diario |
| Lectura y control de la pantalla (Manos) | En uso diario |
| Pastilla de la barra de estado (Manos) | En uso diario desde el 15 de diciembre |
| Cortina de notificaciones, módulo LSPosed ([`08-cortina/`](08-cortina/)) | En uso diario desde el 16 de diciembre |
| Íconos neón (overlays y un módulo de KernelSU) | En uso diario desde el 15 de diciembre |
| Ventilador por temperatura (módulo de KernelSU) | En uso diario desde el 15 de diciembre |
| Widgets de temperaturas y atajos ([`06-launcher/`](06-launcher/)) | En uso diario |
| Asistente de voz ([`05-voice/`](05-voice/)) | En uso diario |
| Compilación de apps de Android desde Arch | Funciona |
| Vulkan, OpenGL y Real-ESRGAN en la GPU ([`07-gpu/`](07-gpu/)) | Funciona |
| Programas con ventana, por Termux:X11 | Funciona |
| Sway con modo móvil y escritorio ([`sway/`](sway/)) | Escrito y probado en PC; falta en el teléfono |
| Arch sin root, con proot | Escrito; sin probar en este equipo |
| `sudo` con huella digital | Probado en PC; en pausa |
| Gatillos de hombro | En pausa: no mandan eventos fuera del modo juego |
| Kernel propio (compilado sin cambios) | En uso desde el 18 de diciembre |
| Arch en pantalla completa con KDE Plasma | Arranca en el teléfono desde el 27 de diciembre; en ajuste |
| Teclado en pantalla y modo mouse táctil, en pantalla completa | Escritos; en prueba en el teléfono |
| Waydroid, en pantalla completa | Abre aplicaciones; lento y sin los servicios de Google |
| Datos móviles, en pantalla completa | El chip se registra; todavía sin conexión de datos |

## Riesgos y límites

- **El firmware queda congelado (camino bloqueado).** GhostLock usa una falla del kernel (CVE-2026-43499). Mientras el equipo siga vulnerable para esto, también lo está para una app maliciosa: conviene instalar poco y de fuentes conocidas.
- **El root dura hasta reiniciar (camino bloqueado).** Después hay que rehacer montajes y servicios; acá lo hace un atajo.
- **Fusibles anti-rollback (camino desbloqueado).** Desde RedMagicOS 11.0.14 y el firmware de Android 17, nunca grabar las particiones de la cadena de arranque (xbl, tz, abl, hyp, uefi, aop, devcfg, keymaster): queman eFuses para siempre. Nunca tocar persist, modemst, fsg ni metadata, y bloquear las actualizaciones oficiales (OTA). Las particiones de sistema se pueden actualizar por separado.
- **ADB pasa a ser root.** El puerto tiene que quedar cerrado a la red con el [candado](04-input/#el-candado-del-5555).
- **Módulos dentro del SystemUI.** El módulo de la cortina corre dentro de la interfaz del sistema: una falla ahí puede hacer que se cierre una y otra vez. Se apaga en vivo o con una propiedad del sistema, y el modo seguro de KernelSU arranca con todos los módulos apagados. Si después de varias caídas Android ofrece borrar el teléfono, elegir «Try again»: ver [`08-cortina/`](08-cortina/#si-algo-sale-mal).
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
| Firmware | 11.0.4 global original, debajo de Evolution X (Android 17, kernel 6.6.92). Antes, RedMagicOS 10.0.9 EEA |

## Créditos y referencias

- [GhostLock](https://github.com/YuKongA/ghostlock-app) y [KernelSU](https://kernelsu.org): el root temporal
- **SYXZ**, autor de ZTE Family Toolbox, y **AdaUnlocked**, por la [guía de unlock en XDA](https://xdaforums.com/t/red-magic-11-pro-guide-bootloader-unlock-free-also-support-rm10-pad3pro-z70u-z80u-unlock-zte-family-toolbox.4780930/)
- [Hilo del RedMagic 10 Pro en XDA](https://xdaforums.com/t/redmagic-10-pro.4711211/) y la [wiki de RedMagic](https://mkonic.github.io/redmagic-wiki/rm10pro/overview)
- [devnotcc](https://github.com/devnotcc): Evolution X, el kernel y el Debian para el NX789J, el paquete del firmware 11.0.4 y los consejos sobre el orden del desbloqueo. La imagen de Arch para pantalla completa se apoya en el lanzador, los servicios y los parches de Mesa de nx789j-linux
- **Hammad Yasin** ([HammadY2346](https://github.com/HammadY2346)), que lleva el grupo de Telegram del RedMagic 10 Pro: la Toolbox 1.3.4, la guía de desbloqueo, las reglas del anti-rollback y [ZeroARB Toolkit](https://github.com/HammadY2346/ZeroARB-Toolkit)
- La comunidad del RedMagic 10 Pro en Telegram, por contestar las dudas en el momento
- [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next): root permanente
- [Evolution X](https://evolution-x.org): la ROM en la que se basa este camino
- [Termux](https://termux.dev) y [Termux:X11](https://github.com/termux/termux-x11)
- [Mesa](https://mesa3d.org): Turnip y Zink
- [Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN-ncnn-vulkan) y [ncnn](https://github.com/Tencent/ncnn)
- [NeoZygisk](https://github.com/JingMatrix/NeoZygisk), [Vector](https://github.com/JingMatrix/Vector) (el LSPosed de JingMatrix) y la [API de Xposed](https://api.xposed.info): la base del módulo de la cortina
- *A Dictionary of Color Combinations*, de Sanzo Wada: los colores de los widgets
- [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard), [FUTO Voice Input](https://voiceinput.futo.org) y [Lawnchair](https://lawnchair.app)

## Licencia

[MIT](LICENSE). Las fotos tienen sus propios términos: ver [NOTICE](NOTICE).

---

Desarrollado en Flores, Uruguay, por [gauchitodev](https://github.com/gauchitodev), operador de maquinaria agrícola y autor de [sway-deere](https://github.com/gauchitodev/sway-deere).
