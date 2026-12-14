# 05-voice — Asistente de voz

Sacás el slider y hablás. Lo metés y Claude contesta en voz alta.

> Andando en el teléfono desde el 08/11/2026. El código de la app y del vigía todavía no está en este repo. Lo que hay en esta carpeta es [`asistente.sh`](asistente.sh), el primer diseño, que nunca corrió en el teléfono (ver al final).

## Cómo funciona

```
slider afuera   → pitido, el teléfono escucha (aguanta las pausas)
slider adentro  → pitido, lo dicho va a Claude Code, en Arch
                → la respuesta se dice en voz alta y queda en la notificación
slider afuera   → corta la respuesta y vuelve a escuchar
```

| Pieza | Dónde corre | Qué hace |
|---|---|---|
| App Asistente | Android | El oído y la voz: reconocedor de voz y sintetizador de Android, pitidos y notificación. Atiende por un socket Unix que solo aceptan root, ADB y el usuario de Arch |
| Vigía | Arch | Lee el slider por ADB (`getevent`, `SW_PEN_INSERTED`), le pasa lo dicho a `claude -p` y manda la respuesta a la app |
| `tel` | Arch | Atajos que no usan la pantalla: música, pausa, volumen, alarma, temporizador, ruta en el mapa, temperaturas y batería |

- La charla sigue: dentro de los 15 minutos, la pregunta siguiente va a la misma conversación.
- Si el pedido necesita trabajo (buscar algo, usar una app, compilar), Claude lo hace y va diciendo en voz alta cada paso.
- Para las cosas del teléfono usa primero los atajos de `tel`, que son un intent y salen al instante. Si no alcanzan, maneja la pantalla con Manos.
- Lo que se manda a otra persona, se publica, se borra o no tiene vuelta atrás lo pregunta antes, y lo hace solo si la respuesta siguiente es un sí en voz alta.
- Mientras Claude trabaja, un indicador animado aparece en la pantalla. Con el volumen en cero, muestra por escrito lo que iba a decir.

La app está hecha en Java sin dependencias y se compila en el mismo teléfono, adentro de Arch.

## Tiempos

| Pedido | Tarda |
|---|---|
| El clima | 7 s |
| Batería y temperaturas | 6 s |
| Buscar y abrir una lista en YouTube Music manejando la pantalla | 69 s |

Arrancar `claude -p` lleva unos 2,5 s. Lo que tarda son las tareas que usan la pantalla, no el modelo.

## Lo que hubo que resolver

- **El slider abría el Game Space** y te sacaba de la app en la que estabas. Se apaga con dos comandos: ver [`04-input/`](../04-input/#el-slider).
- **Android no le da el micrófono a un servicio arrancado desde el fondo.** La app tiene una pantalla que prende el servicio, y el vigía la abre si la app no contesta.
- **El reconocedor corta en cada pausa.** La app lo reinicia y junta los pedazos hasta que el slider vuelve a entrar.
- **El número del dispositivo del slider puede cambiar** (`/dev/input/eventN`). El vigía lo busca por nombre: `gpio-keys_nubia`.

## Pendiente

- Reconocimiento de voz sin internet, con whisper.cpp. Hoy usa el reconocedor de Google que trae Android.
- Subir el código de la app y del vigía.

## El primer diseño: `asistente.sh`

> Nunca corrió en el teléfono. Se probó en una PC el 13/10, antes de que llegara, con los comandos de Termux simulados: grabar → convertir a WAV de 16 kHz mono → transcribir → Claude Code → hablar, en unos 6 segundos.

La idea original era todo en Termux, sin app propia, y con los gatillos:

```
gatillos → termux-microphone-record → ffmpeg → whisper.cpp → Claude → termux-tts-speak
```

No llegó al teléfono porque los gatillos no mandan eventos fuera del modo juego. El slider además resultó más cómodo: sacarlo y meterlo marca cuándo empezás y cuándo terminás de hablar. El script queda como referencia.

### Instalación

1. App **Termux:API** desde F-Droid (la misma fuente que Termux).
2. Paquetes:

   ```bash
   pkg install termux-api ffmpeg jq curl git clang cmake
   ```

3. whisper.cpp, compilado en el teléfono:

   ```bash
   git clone https://github.com/ggml-org/whisper.cpp ~/whisper.cpp
   cd ~/whisper.cpp
   cmake -B build && cmake --build build -j --config Release
   ./models/download-ggml-model.sh base
   ```

### Uso

```bash
./asistente.sh                  # empieza a escuchar
./asistente.sh                  # corta, transcribe y responde
./asistente.sh "¿qué hora es en Tokio?"   # sin micrófono, para probar
./asistente.sh boton            # botón fijo en las notificaciones (sin-boton lo saca)
```

### Con qué Claude habla

| Modo | Qué usa | Qué necesita |
|---|---|---|
| `api` | La API de Anthropic con `curl` | Una clave de Console (se paga aparte del plan) |
| `code` | `claude -p` adentro de Arch | El plan Pro o Max |

Sin configurar nada, usa `api` si encuentra una clave y `code` si no. La clave va en `ANTHROPIC_API_KEY` o en `~/.config/arch-magic/anthropic-key`.

| Variable | Por defecto |
|---|---|
| `CLAUDE_MODO` | automático (`api` o `code`) |
| `CLAUDE_MODELO` | `claude-opus-5-5` |
| `WHISPER_BIN` | `~/whisper.cpp/build/bin/whisper-cli` |
| `WHISPER_MODELO` | `~/whisper.cpp/models/ggml-base.bin` |
| `VOZ_IDIOMA` / `VOZ_REGION` | `es` / `UY` |
