# 08-cortina — La cortina de notificaciones, desde adentro del SystemUI

Un módulo de LSPosed que cambia la cortina de Android desde adentro del proceso del SystemUI: el fondo, los mosaicos de ajustes rápidos y la barra de estado. No reemplaza ninguna app del sistema ni escribe particiones, y se compila en el teléfono, adentro de Arch, sin Gradle.

> En uso en el teléfono desde el 16/12/2026. Versión 0.2.1 (18/12). Probado con Evolution X 17.0 (v12.5-20261214, Android 17), KernelSU Next 3.4.2 con SUSFS, [NeoZygisk](https://github.com/JingMatrix/NeoZygisk) v2.4 y [Vector](https://github.com/JingMatrix/Vector) v2.2, que es el LSPosed de JingMatrix con otro nombre. Necesita root permanente: Zygisk se carga cuando arranca el sistema.

<p align="center"><img src="../capturas/cortina-neon.jpg" width="300" alt="La cortina con el fondo neón, los mosaicos en flúor y la marquesina abajo"></p>

## Qué cambia

| | |
|---|---|
| Fondo | Negro con textura de LCD y una franja en diagonal que corre despacio: una banda ancha en degradé entre dos flúor (rosa, violeta, cian o petróleo) y dos rayas finas de otros dos. A los 1,5 s de abrir y después cada 3 s, los colores pasan al siguiente del ciclo; cada vez que se abre arrancan en otro lugar. Dos resplandores que se mecen y tubos de neón a los costados |
| Marquesina | Con los ajustes rápidos abiertos, una cinta flúor arriba del pie del panel con el día, una frase, la batería y la próxima alarma. Entra desde la izquierda a medida que se bajan los ajustes |
| Mosaicos | Prendidos, del flúor que les toca por el nombre (siempre el mismo para cada uno) y con letra negra. Apagados, gris carbón con el ícono y el borde de su color. Cubre los estilos de fábrica, ColorOS, Nothing y Remix de Evolution X |
| Barra de estado | Invisible entera (hora, íconos, globitos de llamada y de grabación), sin sacarla: deslizar desde arriba sigue bajando la cortina y las apps le siguen dejando su lugar. En este teléfono la reemplaza la pastilla de Manos |
| Punto de privacidad | Escondido. En pantalla completa no queda ningún aviso de micrófono o cámara en uso: se vuelve a ver con una llave |
| Barra del bloqueo | Sin cambios (tiene su llave, apagada de fábrica) |

## Batería

El fondo anima solo si la cortina está a la vista (desbloqueado, o bajada sobre el bloqueo) y la pantalla prendida. Los cuadros se piden de a uno desde el mismo dibujo, así que con la cortina cerrada no queda nada corriendo. Va a unos 72 cuadros por segundo (uno sí y uno no, a 144 Hz) y, si queda abierta más de 90 s, a unos 24. En el bloqueo y en el PIN queda quieto.

Medido el 16/12 con la versión 0.2.0, que además tenía un brillo que cruzaba en cada cambio de color:

| | Cuadros por segundo | Mediana por cuadro | GPU, mediana |
|---|---|---|---|
| Abierta, con los avisos | 72 | 11,1 ms | 6,1 ms |
| Abierta, con los ajustes rápidos | 72 | 13,8 ms | 8,7 ms |
| Cerrada | 0 | — | — |

## Dónde engancha

El SystemUI de esta ROM es el de los Pixel (`SystemUIGoogle`). Sus ajustes rápidos son 100 % Compose: no hay vistas de mosaicos para pintar, así que los colores se cambian en las funciones que los eligen.

| Qué | Clase y miembro (en `com.android.systemui`) |
|---|---|
| Fondo | `scrim.ScrimView.onDraw(Canvas)`: dibuja encima del velo de atrás (`behind_scrim`), con su misma transparencia |
| Estado de la cortina | `statusbar.phone.ScrimController.applyState()` y su `mState` (desbloqueado, bloqueo, pantalla apagada…); `mQsExpansion` dice cuánto están abiertos los ajustes rápidos |
| Mosaicos | `qs.panels.ui.compose.infinitegrid.TileDefaults` (`getColorForState`, `colorOSColorsForState`, `nothingColorsForState`) y `RemixTileDefaults.getColorForState-…`: devuelven otro `TileColors`, el mismo tipo que arma el SystemUI |
| Barra de estado | `statusbar.window.StatusBarWindowView.onAttachedToWindow()`: la raíz de la ventana queda con alfa 0. Los toques le siguen llegando |
| Punto de privacidad | `statusbar.events.PrivacyDotViewControllerImpl.initialize(View, View, View, View)` |
| Barra del bloqueo | `statusbar.phone.KeyguardStatusBarView.onFinishInflate()` |

Cada parte se engancha por separado. Si una actualización de la ROM cambia un nombre, esa parte no se engancha, queda anotado en el registro de LSPosed y las demás siguen. La lista completa está en [`Blancos.java`](src/dev/gauchito/cortina/Blancos.java).

## Compilar

Adentro de Arch, con las herramientas de Android para arm64 (las mismas que usan las otras apps del proyecto):

```bash
export JAVA_HOME=…        # Java 21
export AAPT2=…            # aapt2 para arm64 (el de Debian anda)
export ANDROID_JAR=…      # android.jar de la plataforma 34
export D8_JAR=…           # d8.jar de las build-tools de Google
export APKSIGNER_JAR=…    # apksigner.jar, de las mismas build-tools
./compilar.sh
```

Tarda unos 4 segundos. La primera vez baja la API de Xposed 82 (de [api.xposed.info](https://api.xposed.info), con su suma comprobada) y crea una llave de firma en `firma/`, que no entra a git; con `FIRMA=` se usa otra carpeta. Guardá esa llave: sin ella, una versión nueva no se instala encima de la anterior. La API de Xposed solo se usa para compilar y no queda adentro del APK. Si `aapt2` salió de un paquete de Debian desarmado a mano, puede necesitar `LD_LIBRARY_PATH` con sus bibliotecas.

## Antes de prenderlo

```bash
./verificar.sh
```

Copia el APK al teléfono por ADB y, con `app_process` como usuario `shell`, carga el SystemUI instalado sin arrancarlo y mira que existan las 17 clases, métodos y campos que usa el módulo. No cambia nada. Tiene que decir **17 bien, 0 faltan**. Conviene correrlo después de cada actualización de la ROM, antes de volver a prender el módulo. Usa `127.0.0.1:5555` (el [ADB local](../04-input/)); `ADB_SERIAL` lo cambia.

## Instalar

1. NeoZygisk y Vector, como módulos de KernelSU (desde las páginas de Releases de cada proyecto), y reiniciar. El administrador de Vector no es una app aparte: se abre desde una notificación.
2. `adb install -r cortina.apk`.
3. En el administrador de Vector, prender «Cortina neón». En el alcance tiene que quedar solo la interfaz del sistema (`com.android.systemui`); el módulo ya lo sugiere.
4. Reiniciar el SystemUI: `adb shell su -c 'killall com.android.systemui'`. El teléfono queda bloqueado y hay que desbloquearlo.
5. En los registros de Vector tiene que aparecer `Cortina: enganchado (0.2.1): fondo 2/2, mosaicos 4/4, barra 3/3`. El logcat de esta ROM no muestra nada: por eso el módulo escribe ahí.

## Llaves

Se cambian en vivo, sin reiniciar nada:

```bash
adb shell settings put global cortina_lsposed 0            # todo apagado (1: prendido)
adb shell settings put global cortina_lsposed_fondo 0      # el fondo
adb shell settings put global cortina_lsposed_mosaicos 0   # los colores de los mosaicos
adb shell settings put global cortina_lsposed_barra 0      # vuelve la barra de estado
adb shell settings put global cortina_lsposed_punto 0      # vuelve el punto de privacidad
adb shell settings put global cortina_lsposed_bloqueo 1    # esconde también la barra del bloqueo
```

Sin algo que haga de barra de estado, como la pastilla de Manos, conviene `cortina_lsposed_barra 0`.

Apagado duro, para cuando el SystemUI no levanta: con root, `setprop persist.sys.cortina_apagada 1` y reiniciar el SystemUI. Así el módulo no engancha nada. Se vuelve con `0`.

## Si algo sale mal

De lo más suave a lo más fuerte:

1. **Se ve raro, pero anda.** Las llaves de arriba, o el apagado duro.
2. **El SystemUI se cierra solo.** `settings put global cortina_lsposed 0`; si sigue, el apagado duro; si sigue, `adb shell pm uninstall dev.gauchito.cortina`. Si el SystemUI se cae varias veces seguidas, Android puede mostrar el recovery con «Try again» y «Factory data reset»: elegir **Try again**, nunca el borrado.
3. **El teléfono no termina de arrancar.** Modo seguro de KernelSU: desde el primer logo, apretar y soltar Bajar volumen tres veces o más. Arranca con todos los módulos apagados, y quedan así: después hay que prender a mano los que sí van.

Para sacarlo del todo: desinstalar la app, después Vector y NeoZygisk desde KernelSU, y reiniciar.

## Vista previa sin instalar

[`Muestra.java`](src/dev/gauchito/cortina/Muestra.java) dibuja la cortina abierta en una imagen, con el mismo código del módulo, sin LSPosed:

```bash
adb push cortina.apk /data/local/tmp/muestra.apk
adb shell CLASSPATH=/data/local/tmp/muestra.apk app_process /system/bin dev.gauchito.cortina.Muestra /data/local/tmp/muestra.png
adb pull /data/local/tmp/muestra.png && adb shell rm /data/local/tmp/muestra.apk /data/local/tmp/muestra.png
```

Con `cuadros` al final saca una tira de seis cuadros a distintos tiempos desde que se abre. Los textos salen como rayitas: en esta ROM, cargar las letras desde `app_process` hace que Android mate el proceso.

## Sin LSPosed

Parte de la barra de estado se puede esconder sin instalar nada. Probado ida y vuelta en este teléfono:

| Qué | Cómo | Dura |
|---|---|---|
| La hora y los íconos de la derecha | `clock`, `wifi`, `battery` y compañía en `settings put secure icon_blacklist …` | Hasta que se cambie |
| Globito y punto de privacidad | `settings put secure enable_camera_privacy_indicator 0` (micrófono y cámara juntos), igual con `enable_location_privacy_indicator` y `enable_projection_privacy_indicator`. Esta ROM los lee de ahí, en vivo, no de `device_config` | Hasta que se cambie |
| Íconos de notificaciones y de sistema | `cmd statusbar send-disable-flag system-icons clock notification-icons` (`none` lo deshace) | Hasta reiniciar |
| Globitos de llamada, grabación, compartir pantalla y avisos promovidos | No se puede: no dependen de esas marcas | — |

Las marcas `notification-peek`, `statusbar-expansion` y `quick-settings` no hay que usarlas: la primera mata los avisos que caen de arriba y las otras dos no dejan bajar la cortina.

## Lo que falta

- El panel de los avisos sigue con el tinte del sistema, y los deslizadores de brillo y volumen con su verde lima.
- Los avisos de la cortina con el mismo estilo.
- Que el módulo le pase a Manos, desde adentro del SystemUI, qué app usa el micrófono o la cámara: hoy la pastilla lo sabe sin root, pero no sabe quién.
