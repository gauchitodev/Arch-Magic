# 07-gpu — La GPU desde Arch: Turnip y Zink

La Adreno 830 del Snapdragon 8 Elite, usada desde Arch con drivers libres de [Mesa](https://mesa3d.org) **compilados en el mismo teléfono**: Vulkan 1.4 con **Turnip** y OpenGL 4.6 / ES 3.2 con **Zink**. No instala nada en el sistema ni necesita `sudo`: todo queda en `~/turnip`.

<p>
  <img src="../capturas/gpu-vkcube.jpg" width="49%" alt="vkcube girando en Termux:X11 con Turnip">
  <img src="../capturas/gpu-glxgears.jpg" width="49%" alt="glxgears en Termux:X11 con Zink">
</p>

`vkcube` (Vulkan) y `glxgears` (OpenGL) en Termux:X11, dibujados por la GPU.

## Uso

Adentro de Arch:

```bash
sudo pacman -S --needed base-devel python   # si faltan compilador o Python
cd /opt/arch-magic/07-gpu
./turnip.sh todo            # preparar, configurar, compilar y probar
```

En otra sesión de Termux, mientras compila: `arch` y después `/opt/arch-magic/07-gpu/mirar.sh` (barra de progreso, temperaturas, ventilador y lo que se está compilando).

Para usar la GPU con cualquier programa:

```bash
./con-turnip.sh vkcube      # Vulkan
./con-turnip.sh glxgears    # OpenGL
```

Para las ventanas, Termux:X11 tiene que estar prendido **antes** de entrar a Arch: [`arch.sh`](../03-chroot/arch.sh) comparte su socket solo si ya existe. En una sesión de Termux:

```bash
pkg install x11-repo && pkg install termux-x11-nightly   # una vez
termux-x11 :0 &
arch
```

Y dejar esa sesión abierta: si se cierra, se apaga el servidor de ventanas.

| Script | Qué hace |
|---|---|
| [`turnip.sh`](turnip.sh) | `preparar` (herramientas, 25 paquetes de Arch Linux ARM con la firma verificada, código de Mesa con su suma), `configurar`, `compilar` (con freno de temperatura), `probar`, `todo` |
| [`mirar.sh`](mirar.sh) | La compilación en vivo |
| [`con-turnip.sh`](con-turnip.sh) | Corre un programa con Turnip y Zink |
| [`prueba/`](prueba/) | La GPU dibuja el conjunto de Mandelbrot y el procesador hace la misma cuenta para comparar |

## Cómo funciona

```
Vulkan:   programa ──▶ Turnip ──▶ /dev/kgsl-3d0 ──▶ Adreno 830
OpenGL:   programa ──▶ Zink ──▶ Turnip ──▶ …
Ventanas: … ──▶ copia por CPU ──▶ Termux:X11 ──▶ pantalla
```

- Android trae su propio driver de la GPU (`vulkan.adreno.so`), pero está hecho para la libc de Android (bionic) y Arch usa glibc: no se puede cargar.
- **Turnip** es el driver libre de Mesa para Adreno. Le habla a la GPU por **kgsl**, el mismo driver del kernel que usa Android. No hay túnel ni emulación.
- El `vulkan-freedreno` de Arch viene compilado solo para Linux de escritorio (DRM): acá prueba `/dev/dri/renderD128`, que es la pantalla (`msm_drm`) y no la GPU, y dice `not compatible with turnip`. Por eso se compila con `-Dfreedreno-kmds=kgsl`.
- **Zink** traduce OpenGL a Vulkan, así que todo lo que es OpenGL termina también en Turnip.

## Resultados (20/10)

| | |
|---|---|
| Compilar Turnip | 706 piezas, unos 3 minutos y medio con 6 núcleos |
| Sumarle Zink y OpenGL | 1217 piezas, 3 min 51 s |
| Todo desde cero con `turnip.sh todo` | 1333 piezas, 4 min 50 s con 8 pausas por calor, más las descargas |
| `vulkaninfo` | `Adreno (TM) 830`, `turnip Mesa driver`, Vulkan 1.4 |
| Mandelbrot de 1216×2688 (la pantalla entera) | GPU: 20 a 25 ms. Un núcleo: 0,7 a 1,2 s, según en cuál caiga la cuenta (de 28 a 61 veces más). 99,98 % de los píxeles iguales: la diferencia es el redondeo en el borde del fractal |
| `vkcube` en Termux:X11 | Sí |
| `glxinfo` / `eglinfo` | OpenGL 4.6 y ES 3.2, `Accelerated: yes` |
| `glxgears` a 1000×1000 | ~405 FPS (inflado: la copia por CPU no espera a la pantalla) |

Durante todo esto: procesador entre 51 y 64 °C, GPU a 38 °C, ningún error de `kgsl` en `dmesg`.

<img src="../capturas/gpu-mandelbrot.png" width="240" alt="Conjunto de Mandelbrot en verde y amarillo, dibujado por la GPU">

El Mandelbrot de la prueba, del tamaño de la pantalla: sirve de fondo.

## Real-ESRGAN en la GPU

El 21/10 se compiló [Real-ESRGAN ncnn Vulkan](https://github.com/xinntao/Real-ESRGAN-ncnn-vulkan) contra el Turnip de arriba: una red que agranda fotos cuatro veces, corriendo en la Adreno desde Arch.

| | |
|---|---|
| Foto de 3 MP agrandada ×4 (`realesrgan-x4plus`, pedazos de 128 px, fp32) | 7 minutos y medio |
| Temperatura de la GPU | 54 °C como máximo |

Para compilarlo:

- El ncnn que trae el repo de Real-ESRGAN es de 2022. Se cambió por el [ncnn](https://github.com/Tencent/ncnn) `20260526`.
- En la configuración de ncnn hay que dejar prendidas las capas `reshape`, `gemm` y `layernorm`, y `NCNN_SIMPLEVK=OFF`.
- CMake 4 no acepta los `CMakeLists.txt` viejos sin `-DCMAKE_POLICY_VERSION_MINIMUM=3.5`.
- La carpeta de modelos tiene que llamarse `models`.

Lo que apareció:

- **Con fp16 salen pedazos enteros en negro**, sin ningún aviso, y fp16 es como viene configurado. Pasa siempre con los blancos saturados, y con casi todo después del primer pedazo. No era memoria ni caché: las opciones de depuración de Turnip (`TU_DEBUG`) no cambian nada. Se arregla guardando todo en fp32, con tres líneas en `realesrgan.cpp`:

  ```cpp
  net.opt.use_fp16_packed = false;
  net.opt.use_fp16_storage = false;
  net.opt.use_int8_storage = false;
  ```

  Tarda un 60 % más.
- **Con pedazos grandes, el vigilante de la GPU corta el trabajo.** Con 400 px por pedazo aparece `gpu timeout` en `dmesg`. La GPU se recupera sola, y con 128 px no pasó nunca.
- Real-ESRGAN no tiene modo CPU: `-g -1` sale con error.
- La red sola inventa: rellena el interior de las letras de un cartel y convierte el pasto en acuarela. Hay que fusionar el resultado con la foto original.

El script de compilación y el parche todavía no están en el repo.

## Tropiezos

- **Los núcleos 6 y 7 (4,3 GHz) llegan a 104 °C en segundos.** Al primer intento se compiló con 7 trabajos en todos los núcleos y ahí llegaron. `turnip.sh` usa solo los 6 medianos (`NUCLEOS=0-5`): quedan entre 51 y 64 °C, y si alguno pasa de 70 °C la compilación se pausa 2 o 3 segundos.
- **Pausar a ninja no pausa a los compiladores.** ninja pone a cada uno en su propio grupo de procesos, así que `kill -STOP -GRUPO` no los alcanza: el primer freno no frenaba nada. Ahora congela proceso por proceso todo el árbol de ninja.
- **GLX en Termux:X11.** Termux:X11 tiene DRI3 pero sin "multibuffer", y Mesa no arranca Zink por GLX: `DRI3 not available`. Con `LIBGL_KOPPER_DRI2=1` arranca, pero la vía DRI3 de Turnip se cae al armar la swapchain (`SIGBUS`, salta a la dirección `0x1`). Con `MESA_VK_WSI_DEBUG=sw` los cuadros se copian por CPU y anda. Las dos variables van en [`con-turnip.sh`](con-turnip.sh). EGL anda sin ninguna.
- **El kernel no trae System V IPC**, así que no hay MIT-SHM con `shmget`. Mesa sigue sin él.
- **Sway dibujaría por CPU.** wlroots necesita un dispositivo DRM de la GPU para usarla, y acá la GPU está detrás de kgsl. Los programas que corran adentro de Sway sí podrían usar la GPU. Sway todavía no se probó en el teléfono.
- **Sin `sudo` no hay pacman.** `turnip.sh` baja los paquetes del espejo y los abre en `~/turnip/deps`. El espejo es http, así que cada paquete se verifica con `gpgv` contra el llavero de pacman. El archivo de Mesa no publica sumas al lado del código: se compara con la de las notas de versión, que están en `docs.mesa3d.org`.

## Pendiente

- Medir `vkcube` como corresponde (la prueba hizo 2400 cuadros en menos de 60 s: al menos 40 por segundo).
- Arreglar la vía DRI3, para no copiar cada cuadro por CPU.
- Probar en proot, sin root. `/dev/kgsl-3d0` es de lectura y escritura para todos, así que debería andar.
- Subir al repo el script de compilación y el parche de Real-ESRGAN.
- Juegos.
