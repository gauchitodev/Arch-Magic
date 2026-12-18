# 06-launcher — Pantalla de inicio

El plan era un launcher propio y no se empezó. Con Evolution X, el inicio es el launcher de Pixel que trae la ROM; hasta el 14 de diciembre de 2026 fue [Lawnchair](https://lawnchair.app). Lo propio son los widgets y los íconos.

## Widgets

Los dos son de la misma app propia, que no tiene pantalla: solo los widgets y un mosaico de ajustes rápidos. Usan los colores de la combinación 141 de *A Dictionary of Color Combinations*, de Sanzo Wada: fondo azul petróleo, verde, naranja, ámbar y gris.

| Widget | Qué es |
|---|---|
| Temperaturas | Cuatro números grandes, cada uno con su barrita y su color: procesador, GPU, piel y batería. Abajo, la velocidad de la red: la descarga de ese momento y el promedio desde la medición anterior. Se refresca cada minuto sin despertar al teléfono, y al tocarlo. Lee `/sys/class/thermal` directo, sin root |
| Atajos | Tres botones que corren scripts de Termux (los de `~/.shortcuts`) con el `RUN_COMMAND` de Termux. Pide `allow-external-apps = true` en `~/.termux/termux.properties` y el permiso `com.termux.permission.RUN_COMMAND` para la app. Reemplazó al widget de Termux:Widget |

El mosaico «Ventilador» de la misma app pasa el [módulo del ventilador](../04-input/#en-evolution-x-un-módulo-de-kernelsu) de automático a prendido y a apagado, y muestra la temperatura de la piel.

Los atajos:

| Atajo | Qué hace |
|---|---|
| Inicio | Rehace lo que se pierde al reiniciar: el candado del 5555, ADB, Arch montado y el asistente de voz. Desde el 16 de diciembre corre solo al prender el teléfono, con Termux:Boot. Con el root temporal de GhostLock, lo primero era pedir el root |
| Asistente | Reinicia el asistente de voz y muestra lo último de su registro |
| Claude | Entra a Arch y abre Claude Code |

La app se compila en el mismo teléfono, igual que las otras. Su código y el de los atajos todavía no están en este repo.

Un detalle de Android: en un widget no se puede usar una `View` suelta; para los rectángulos de color hay que usar un contenedor permitido, como `FrameLayout`.

## Íconos neón

El launcher de Pixel no usa paquetes de íconos, y la pantalla de temas de la ROM los carga pero no los muestra. Así que, en vez de un paquete, se cambia el ícono de cada app:

| Camino | Apps | Cómo |
|---|---|---|
| Overlays fabricados | 49 | Con root y sin reiniciar: reemplazan la capa de adelante del ícono adaptativo. El Reloj sigue con sus agujas y el Calendario muestra el día en dígitos de LCD |
| Módulo de KernelSU con overlays estáticos | 15 | Para las apps de ícono plano y las que envuelven la capa en `<bitmap>`, que un overlay fabricado no acepta. Instalarlo pide un reinicio |
| Sin arreglo | 7 | Maps, Contactos, Chrome, Brave y Minecraft tienen el ícono en un APK partido; Teléfono y Clima, en recursos ofuscados |

Los 74 íconos se dibujan con Python y Pillow: trazos de neón con resplandor, rayas en diagonal y dígitos de siete segmentos, cada app con su color. El launcher guarda los íconos y no se entera de los overlays: para que los relea, se prenden y se apagan los íconos temáticos, y la pantalla parpadea unos segundos. Si una app se actualiza y cambia el nombre del recurso de su ícono, vuelve al original.

Los mismos íconos están también en un APK con el formato de los paquetes de íconos (ADW), para los launchers que los aceptan, como Lawnchair. El código todavía no está en este repo.

## Lo que quedó de RedMagicOS

Con RedMagicOS, el launcher de RedMagic seguía instalado y el del Game Space (`cn.nubia.gamelauncher`) quedó deshabilitado para que el slider quedara libre: ver [`04-input/`](../04-input/#el-slider). Evolution X no trae ninguno de los dos.

## El plan del launcher propio

Cualquier app que declare la categoría `HOME` puede ser launcher:

```xml
<activity android:name=".MainActivity"
          android:launchMode="singleTask"
          android:exported="true">
  <intent-filter>
    <action android:name="android.intent.action.MAIN"/>
    <category android:name="android.intent.category.HOME"/>
    <category android:name="android.intent.category.DEFAULT"/>
  </intent-filter>
</activity>
```

La idea era empezar con un trampolín que abriera Termux directo en Arch, y después una pantalla con hora, batería y accesos. Hoy eso lo cubren el launcher de la ROM, los widgets y los atajos, así que quedó sin empezar.
