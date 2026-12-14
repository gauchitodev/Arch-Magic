# 06-launcher — Pantalla de inicio

El plan era un launcher propio y no se empezó. El inicio es [Lawnchair](https://lawnchair.app), y lo propio son los widgets.

## Lo que hay

| Widget | Qué es |
|---|---|
| Temperaturas | App propia, sin pantalla: solo el widget. Muestra procesador, GPU, piel y batería, con colores, y se refresca cada minuto sin despertar al teléfono. Lee `/sys/class/thermal` directo: en este firmware una app común puede |
| Inicio | Atajo de Termux:Widget. Rehace todo lo que se pierde al reiniciar, en orden: root con GhostLock, candado del 5555, ADB, Arch montado, ventilador automático y asistente de voz |
| Asistente | Atajo de Termux:Widget. Reinicia el asistente de voz y muestra lo último de su registro |
| Claude | Atajo de Termux:Widget. Entra a Arch y abre Claude Code |

El widget de temperaturas se compila en el mismo teléfono, igual que las otras apps. Su código y el de los atajos todavía no están en este repo.

El launcher de RedMagic sigue instalado. El del Game Space (`cn.nubia.gamelauncher`) está deshabilitado para que el slider quede libre: ver [`04-input/`](../04-input/#el-slider).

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

La idea era empezar con un trampolín que abriera Termux directo en Arch, y después una pantalla con hora, batería y accesos. Hoy eso lo cubren Lawnchair y los atajos, así que quedó sin empezar.
