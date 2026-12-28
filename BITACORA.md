# Bitácora

Registro cronológico del proyecto: lo que funcionó, lo que falló y cómo se resolvió.

El día 1 es el 15 de octubre de 2026, cuando llegó el teléfono. El estado de hoy está en el [README](README.es.md#estado).

## Día 1 (15/10)

Llegó el RM10 Pro NX789J, con RedMagicOS 10.0.9 EEA. Actualizaciones frenadas, root temporal con GhostLock, respaldo de particiones, primera ronda de debloat y, a la noche, **Arch en chroot con Claude Code adentro**. Se entra escribiendo `arch` en Termux.

## Día 2 (16/10)

Claude Code dejó de estar encerrado en la terminal:

| | Estado |
|---|---|
| ADB contra el propio teléfono, sin root ([`adb-local.sh`](04-input/adb-local.sh)) | Funciona. Claude ve la pantalla (capturas), toca, desliza y cambia de sesión en Termux |
| Ventilador desde la consola ([`ventilador.sh`](04-input/ventilador.sh)) | Funciona. Prender, apagar, modo fuerte y un `auto` que lo prende al pasar 40 °C de piel |
| Carpeta compartida Android ↔ Arch (`/sdcard/Arch-Magic` ↔ `/mnt/android`) | Funciona. Lee y escribe en las dos direcciones |
| Slider → teclado | En pausa. El slider se lee bien, pero RedMagic lo usa para abrir el Game Space y te saca de la app. Se resolvió el día 26 |
| Gatillos | En pausa. No mandan nada fuera del modo juego |

Tropiezos:

- El servidor de ADB, en su puerto de siempre (5037), no pide llave: cualquier app del teléfono que se conectara ahí manejaba el teléfono entero. Ahora atiende por un socket de archivo que solo ve su dueño.
- La **Barra lateral Z-Smart** de ZTE se abre con el mismo deslizamiento que el panel de sesiones de Termux. Se apaga buscando "Z-Smart" en Ajustes.
- **Gboard** a veces deja de mandar el Enter en Termux.

## Día 4 (18/10)

Gboard afuera. `enforce-char-based-input` no arregló lo del Enter y la causa nunca quedó clara. Entró [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard), y la fila de teclas extra de Termux se achicó a una sola, fina. Detalle en [`termux/`](termux/).

## Día 5 (19/10)

`foto`, una herramienta de consola para editar fotos adentro de Arch, con Pillow, OpenCV y modelos ONNX que corren en el procesador: corregir luz y color, quitar el fondo, agrandar. Al otro día se le sumaron sacar el movido (NAFNet, unos 55 segundos por pedazo de 768 px) y el desenfoque de fondo a partir de un mapa de profundidad (Depth Anything V2). Es de uso propio y no está en el repo.

## Día 6 (20/10)

La primera compilación grande fue un driver de GPU: Mesa compilado adentro de Arch, en el teléfono, en menos de 4 minutos cada vez ([`07-gpu/`](07-gpu/)).

| | Estado |
|---|---|
| Vulkan con Turnip, por el driver de Android (kgsl) | Funciona. Adreno 830, Vulkan 1.4. Un Mandelbrot de pantalla entera en 20 a 25 ms, entre 28 y 61 veces más rápido que un núcleo |
| Ventanas de Arch en Termux:X11 | Funciona. `vkcube` girando |
| OpenGL con Zink | Funciona. OpenGL 4.6 y ES 3.2, `glxgears` a ~405 FPS |
| Sway con la GPU | No funciona. wlroots necesita un dispositivo DRM de la GPU: seguiría dibujando por CPU |

Tropiezos:

- Compilando, los **dos núcleos de 4,3 GHz llegan a 104 °C en segundos**. Ahora se dejan afuera.
- **La app del ventilador se trabó**: el botón decía prendido y giraba a 0 RPM. Con root se prende directo con `su -c 'echo 1 > /sys/kernel/fan/fan_enable'` (`0` lo apaga). Termux no puede leer `/sys` fuera del `su -c`: el resultado se mira desde Arch.

De paso quedó anotado [qué no trae el kernel de Android](03-chroot/#lo-que-el-kernel-de-android-no-trae).

## Día 7 (21/10)

Real-ESRGAN en la GPU: la primera red neuronal corriendo en la Adreno desde Linux, sobre el Turnip del día anterior. Una foto de 3 MP agrandada cuatro veces en siete minutos y medio, con la GPU a 54 °C como máximo. Detalle en [`07-gpu/`](07-gpu/#real-esrgan-en-la-gpu).

Tropiezos:

- Con los datos en fp16, que es como viene, **hay pedazos de la imagen que salen enteros en negro**, sin ningún aviso: los blancos saturados siempre, y casi todo después del primer pedazo. No era memoria ni caché. Se arregla guardando todo en fp32, que tarda un 60 % más.
- Con pedazos grandes (400 px), el vigilante de la GPU corta el trabajo (`gpu timeout` en `dmesg`). La GPU se recupera sola, y con pedazos de 128 px no pasó nunca.
- La red sola inventa: rellena el interior de las letras de un cartel y convierte el pasto en acuarela. Hay que fusionar el resultado con la foto original.

## Día 8 (22/10)

El ventilador se prendía solo. Lo prendía el modo automático, y con razón: el teléfono estaba caliente porque había **seis `ventilador.sh auto` corriendo a la vez** (el archivo con el PID no frenaba los duplicados) y tres monitores de temperatura que habían quedado huérfanos de la prueba del día anterior, corriendo cada segundo durante 30 horas. Ahora `arrancar` mira los procesos con `pgrep`, y la zona térmica de la piel se busca una sola vez en lugar de recorrer las 84 en cada vuelta. De los monitores quedó la regla: un bucle de fondo sin `trap` sigue vivo para siempre si el comando que lo iba a matar se corta antes.

La luna de la pantalla siempre encendida es un video de 720 cuadros en `/system/media/aodfiles`, y el sistema salta al cuadro que corresponde a la fase del día. Se cambió por uno propio, renderizado en el teléfono, con un bind mount encima del original: no se escribe la partición y se pierde al reiniciar. El video tiene que ir entero en cuadros clave. Con una compresión normal, el salto caía siempre en el primer cuadro.

Y se revisó el camino a un root fijo: no hay ninguna ROM ni GSI confirmada para el RM10 Pro. Queda en espera.

## Día 10 (24/10)

`pantalla`: Claude dejó de mirar el teléfono por capturas. Con uiautomator2 lee lo que hay en pantalla como texto, con sus coordenadas, en unos 50 ms (un `uiautomator dump` tarda 2,6 s), y toca por texto.

Tropiezo: el servidor que uiautomator2 deja en el teléfono escucha en el puerto 9008 **en todas las redes y sin contraseña**. No se usa sin antes cerrarlo con reglas de iptables.

También entró Chromium, con Playwright, para probar webs adentro de Arch, y con ventana en Termux:X11 para verlas como en el teléfono. El kernel no trae user namespaces, así que Chromium corre con `--no-sandbox`.

## Día 13 (27/10)

Revisión de seguridad del propio teléfono, leyendo por ADB sin cambiar nada. Dos cosas que le importan a cualquiera que siga esta guía:

- `adbd` en el 5555 escucha en todas las interfaces, y con datos móviles el teléfono tiene una IPv6 pública.
- Con la KernelSU de GhostLock, `adb shell` consigue root con `su` aunque en la app el interruptor de Shell esté apagado.

Las dos juntas quieren decir que un «Permitir» de más en el cartel de depuración entrega el teléfono entero. El arreglo es el [candado del 5555](04-input/#el-candado-del-5555), puesto el día 18.

Lo que estaba bien: bootloader bloqueado y arranque verificado, cifrado, SELinux en modo estricto, y nada de Arch escuchando en la red.

## Día 14 (28/10)

El sistema de ZTE fuerza la detención de Chrome varias veces por día, y con él se cuelga cualquier web instalada como app. Ponerlo en la lista blanca de doze no alcanzó. La salida fue una APK propia con un WebView, compilada en GitHub Actions.

## Días 17 y 18 (31/10 y 01/11)

Manos. Un servicio de accesibilidad propio reemplazó a uiautomator2: no abre ningún puerto, no se apaga solo y no depende de que ADB esté conectado. En dos días pasó de la primera versión a la 0.6.0.

| | |
|---|---|
| Leer la pantalla, con todas las ventanas | 2 ms adentro del servicio. El comando completo, 2,7 ms con el cliente en C y 38 ms con el de Python |
| Tocar | 50 a 75 ms |
| Deslizar una cantidad exacta de píxeles | Pedidos 500, 300 y 800: se movió 497, 296 y 793 |
| Pellizcar con un factor exacto | Pedidos ×2 y ×3: dio ×2,02 y ×3,02 |
| Arrastrar y gestos libres | Posición al píxel, hasta cinco dedos a la vez |
| Texto de la terminal de Termux | Funciona. Con la accesibilidad prendida, Termux lo entrega |

Para compilarlo hubo que armar las herramientas de Android adentro de Arch, sin `sudo`: Java 21 de Arch Linux ARM, aapt2 de Debian para arm64, y d8 y apksigner de las build-tools de Google. Una compilación completa, con firma, tarda unos 15 segundos.

Tropiezos:

- `uiautomator` suspende los servicios de accesibilidad mientras corre. Con el lector viejo todavía vivo, Manos no conectaba.
- Un gesto mandado a menos de 450 ms de un cambio de app no llega, o cae corrido. Manos espera.
- El navegador devolvía la página vieja, porque mientras espera al servidor en la pantalla no cambia nada. Ahora Manos mira la barra de carga.
- Tres dedos hacia abajo es la captura de pantalla de ZTE, y a unos 30 px del borde el teléfono ignora los toques.

El día 18 también se puso el candado del 5555.

## Día 19 (02/11)

Un widget con las temperaturas en la pantalla de inicio: procesador, GPU, piel y batería, cada minuto. En este firmware una app común puede leer `/sys/class/thermal` sin ningún permiso. El estado del ventilador no.

Y dictado sin internet: [FUTO Voice Input](https://voiceinput.futo.org), que usa Whisper, en la tecla del micrófono de Unexpected Keyboard.

## Días 20 a 23 (03/11 al 06/11)

Una cámara de video propia, [RM-VidCamPro](https://github.com/gauchitodev/RM-VidCamPro), para cambiar de lente mientras graba. Lo que hubo que descubrir:

- Android lista solo dos cámaras, pero se pueden abrir todas por número. La 4 es una cámara lógica que junta la gran angular y la principal, con zoom de 0,67× a 10×.
- Pedir estabilización en una sesión común **tira abajo el servicio de cámara**, que vuelve solo a los segundos. Hay que abrir la sesión con los modos de operación propios de ZTE, que salieron de descompilar la cámara de fábrica con jadx, adentro de Arch.
- El servicio de cámara no hace zoom en la gran angular: al pasar a la principal hay un salto de 1,6× en un solo cuadro. Ahora el zoom de ese tramo lo hace un motor propio en la GPU, que en el cambio corrige escala, posición, color y brillo.
- Con la cámara abierta, la pantalla queda fija a 60 Hz.

Después vinieron el nivel de horizonte con el giroscopio y una estabilización propia, todavía experimental. Lo publicado llega hasta la versión 3.1; lo demás está en el teléfono.

## Día 25 (08/11)

[Velocidad Libre](https://github.com/gauchitodev/velocidad-libre): dice la velocidad del GPS en voz alta cada tantos minutos o cada 10 km/h, y guarda el historial de viajes. Se probó en ruta el mismo día. Tropiezo: con la pantalla apagada el teléfono entrega las posiciones del GPS de a tandas, y la primera versión decía siempre «sin GPS». Ahora pide los datos pendientes antes de hablar.

A la noche, el asistente de voz, una de las ideas con las que empezó este repo: sacar el slider, hablar, meterlo, y Claude contesta en voz alta. La primera pregunta fue el clima y salió en 7 segundos. Para que el slider quedara libre hubo que deshabilitar el launcher del Game Space. Detalle en [`05-voice/`](05-voice/).

## Día 26 (09/11)

El slider seguía mandándote al inicio cada vez que salía. El origen estaba en `services.jar`: un ajuste decide qué función tiene el slider, y con un valor que no corresponde a ninguna el sistema no hace nada. Detalle en [`04-input/`](04-input/#el-slider).

El asistente ahora va diciendo en voz alta lo que hace mientras trabaja y sigue la misma charla durante 15 minutos. Lo que se manda a otra persona, se publica o se borra lo pregunta antes, y lo hace solo con un sí en voz alta.

## Día 61 (14/12)

Hay ROM para el NX789J. El 22 de octubre no encontré ninguna confirmada; ahora están Evolution X, el código del kernel y un Debian con escritorio que corre sobre el kernel de Android, todo de [devnotcc](https://github.com/devnotcc). El plan cambió: el objetivo pasa a ser [Arch en pantalla completa](README.es.md#hoja-de-ruta).

Las herramientas de desbloqueo solo andan en Windows, así que se está preparando uno virtual, con QEMU, en la notebook con Arch. Falta ver si el teléfono se puede pasar por USB en modo EDL: en el medio se desconecta y vuelve como si fuera otro aparato. La primera prueba va a ser solo de lectura.

Y un arreglo en el asistente de voz: después de una pausa larga, el reconocedor de Google cierra la frase y empieza otra de cero, y la app se quedaba solo con la última. Ahora las guarda todas.

Más tarde, el kernel de devnotcc compiló en la notebook sin tocarle el código: 4 minutos y medio, y cero diferencias contra los 683 módulos de fábrica de la 11.0.4. Todavía no arrancó en el teléfono.

## Día 62 (15/12)

**Bootloader desbloqueado y Evolution X instalada.**

Antes de tocar nada, tres respaldos fuera del teléfono, comprobados archivo por archivo con sha256: el Arch entero, los 77 GB de almacenamiento interno de Android y todas las particiones menos los datos (21 GB, con el módem y la calibración incluidos), sacadas en modo EDL con la opción de respaldo de ZTE Family Toolbox 1.3.4, corriendo en el Windows virtual.

Nadie había publicado un desbloqueo desde RedMagicOS 10.0.9, pero en el grupo de Telegram Hammad Yasin contó que lo había hecho desde la rama 10 en otro modelo, y devnotcc recomendó desbloquear primero y actualizar después. Ese fue el orden: desbloqueo desde la 10.0.9 con la Toolbox, después el firmware original 11.0.4 que publicó devnotcc y arriba Evolution X 17, con KernelSU Next en el kernel.

Después de restaurar Arch apareció un tropiezo: Termux no abría («Cannot open /dev/ptmx»). El script que monta el chroot compartía /dev y el /dev/pts de Arch tapaba el de Android. Se arregló montando /dev con `rbind` y `make-rslave`, sin el bind aparte de /dev/pts.

Para actualizar en el futuro, Hammad dejó la regla clave: desde la 11.0.14 y el firmware de Android 17, nunca grabar las particiones de arranque (xbl, tz, abl y compañía), porque queman fusibles anti-rollback para siempre. Se actualiza solo el sistema, con su ZeroARB Toolkit o a mano.

A la tarde, con Arch andando sobre la ROM nueva, empezó la parte de la interfaz:

- **Íconos neón.** 74 íconos dibujados con Python y Pillow. El launcher de Pixel no acepta paquetes de íconos y la pantalla de temas de la ROM no los muestra, así que se cambia el ícono de cada app con overlays fabricados: se registran con root, se aplican sin reiniciar y alcanzan a 49 apps. Para que el launcher los relea hay que prender y apagar los íconos temáticos. Las apps que envuelven el ícono en un `<bitmap>` no aceptan un overlay fabricado: para esas quedó armado un módulo de KernelSU con overlays estáticos.
- **Ventilador.** En Evolution X no está la app del ventilador de RedMagic, y la de la ROM no mira la temperatura: lo prende con el modo de rendimiento, con los juegos o al sacar el slider, que acá es cada vez que se usa el asistente de voz. La acción del slider quedó en «ninguna» y un módulo de KernelSU maneja el ventilador por la temperatura de la piel, con un mosaico en los ajustes rápidos para pasarlo a prendido o apagado.
- **Pastilla en la barra de estado.** Manos dibuja, encima de la barra y sin frenar los toques, una pastilla con la hora, el estado del sistema y el último aviso de cada app con su color. A la noche sumó una banda con el micrófono, la cámara, las llamadas y la grabación de pantalla.
- **Kernel propio, fase 0.** Sin cable ni reinicios: las imágenes de arranque de las dos ranuras (boot, init_boot, vendor_boot, dtbo, vbmeta) respaldadas fuera del teléfono y comprobadas con sha256, y la configuración del kernel que corre comparada con la del compilado: es la misma.
- **Cortina.** Manos llegó a dibujar una cortina propia encima de la de Android, pero la de Android seguía abajo. Quedó preparado un módulo de LSPosed (0.1.0) que la cambia desde adentro del SystemUI, con el paso a paso para instalar NeoZygisk y Vector.

## Día 63 (16/12)

Primer reinicio con la ROM nueva, y Arch arrancó a medias: sin `/proc` ni `/dev`, `/dev/null: Permission denied` y Claude Code sin encontrar la carpeta del usuario, que estaba bien. El root de KernelSU Next sobrevive al reinicio; los montajes no, y el atajo que los rehace fallaba sin que se viera.

Eran tres cosas juntas:

- El `su` de KernelSU Next le pasa al script el `PATH` de Termux, sin `/system/bin`: todos los `mount` daban «not found». El atajo mandaba la salida a `/dev/null` y entraba al chroot igual.
- El `mount` de Android es el de toybox y no entiende `--make-rprivate` ni `--make-rslave`. El arreglo del día 62 fallaba en silencio desde el principio: `/dev` seguía compartido con Android, que es justamente lo que había tirado abajo Termux.
- Sin `make-rprivate`, cada montaje del chroot aparecía dos veces en `/proc/mounts`.

Arreglo: el `mount` de util-linux de Termux (`pkg install mount-utils`) para esos dos pasos, rutas completas para el de Android, y el script corta con un mensaje si algo falla en vez de entrar a un Arch a medio montar. Si `/dev` queda compartido, el script ya no lo desmonta: un `umount` ahí se lleva las terminales de Android. Se sale reiniciando.

También: el candado del 5555 tenía fijo el número de usuario de Termux, que cambió al reinstalar. Ahora lo lee del sistema.

Ese reinicio, en dos pasos, era para instalar lo preparado el día anterior: el metamódulo de montaje de KernelSU (meta-overlayfs, sin el que los módulos no montan sus archivos de sistema), el módulo de los íconos, NeoZygisk y Vector. Vector cargó la cortina en el SystemUI, y salió la 0.2.0: una franja en diagonal que corre y cambia de flúor, la marquesina y un brillo que cruzaba en cada cambio de color. Con la cortina abierta va a 72 cuadros por segundo, con una mediana de 11 a 14 ms por cuadro; cerrada, no queda nada corriendo.

El ventilador pasó a mirar también el procesador, que llegaba a 100 °C con la piel en 40: nivel 3 desde 75 °C y 5 desde 85 °C, y el intervalo cambia según el uso del procesador. Al revisar quién más tocaba el ventilador apareció el modo manual de la app de la ROM, prendido: lo prendía y apagaba con la pantalla y se peleaba con el módulo. Quedó apagado; la app todavía lo prende con la carga rápida, el modo de rendimiento y los juegos.

Probado y descartado: una barra de navegación más baja (40 dp en vez de 48) con un overlay de `framework-res` puesto por un módulo de KernelSU. La barra quedaba bien, pero todo lo que usa WebView dejó de cargar, Chrome incluido: el proceso `webview_zygote` no ve los montajes de los módulos, busca el APK del overlay, no lo encuentra («Failed open(/product/overlay/BarraBaja/BarraBaja.apk)») y aborta. Pasa con cualquier overlay de `framework-res` puesto así. No se puede apagar en caliente, y montarlo a mano en el espacio de `webview_zygote` dio «Invalid argument». Un overlay fabricado tampoco sirve: acepta enteros, colores y archivos, pero no medidas. El módulo quedó apagado; la barra baja queda para cuando se pueda hacer desde la ROM.

## Día 64 (17/12)

El widget de temperaturas, rehecho con la combinación 141 de *A Dictionary of Color Combinations*, de Sanzo Wada: fondo azul petróleo, verde, naranja, ámbar y gris. Cuatro números grandes con su barrita (procesador, GPU, piel y batería) y abajo la velocidad de la red. Al lado, un segundo widget de la misma app, Atajos, con el mismo estilo: corre los scripts de Termux con `RUN_COMMAND` y reemplazó al de Termux:Widget. Un detalle de Android: en un widget no se puede usar una `View` suelta, solo los contenedores permitidos, como `FrameLayout`.

En la notebook quedó armada la imagen de Arch Linux ARM con KDE Plasma 6.8 para el lanzador nx789j-linux de devnotcc: 712 paquetes, Mesa con los parches de devnotcc y los servicios del lanzador pasados a Arch. En una máquina virtual aarch64, systemd llega al modo multiusuario en unos 75 segundos; lo que necesita el hardware del teléfono (pantalla, GPU, Wi-Fi, Bluetooth, sonido) solo se puede probar ahí. La imagen está lista y sin instalar. Cuando se instale, arranca Linux una sola vez por pedido (si no levanta, el reinicio siguiente ya es Android) y no toca particiones.

## Día 65 (18/12)

La cortina pasa a la 0.2.1: el brillo que cruzaba de izquierda a derecha en cada cambio de color era demasiado y se sacó.

La pastilla ya no se esconde cuando aparece el panel del volumen. Para saber si se abrió la cortina mira las ventanas del sistema, y el panel del volumen es una ventana alta pero angosta. Ahora solo se esconde con una ventana que ocupe más de un tercio del alto y más de la mitad del ancho.

El código de la cortina entra al repositorio, en [`08-cortina/`](08-cortina/), con un script para compilarla en Arch y otro que comprueba, antes de prenderla, que el SystemUI instalado tenga todo lo que el módulo engancha.

## Día 74 (27/12)

Arch arrancó en pantalla completa en el teléfono. Los primeros intentos quedaban en el logo: KWin se caía en bucle. La causa fue Turnip, a través de Zink, al crear una consulta de tiempo de la GPU (`GL_ARB_timer_query`). Con esas extensiones deshabilitadas, KDE Plasma levantó.

Después vino el Wi-Fi: NetworkManager veía `wlan0` pero la dejaba sin administrar porque no tenía registro en udev. También quedaron andando un teclado en pantalla propio, SSH por Tailscale, Claude Code y la voz desde el slider, con Whisper para transcribir y Kokoro para contestar. Waydroid abrió aplicaciones de Android.

## Día 75 (28/12)

Datos móviles: al principio el chip se registraba en la red pero la llamada de datos fallaba. Se cambió el programa que habla con la radio para que cargue antes el perfil de datos, como hace Android, y los datos funcionan. El teclado en pantalla se rehízo con la disposición de Unexpected Keyboard y se sumó un modo mouse para usar la pantalla como panel táctil.

Quedan dos problemas grandes: el teléfono calienta mucho con Plasma y las aplicaciones dentro de Waydroid van lentas.
