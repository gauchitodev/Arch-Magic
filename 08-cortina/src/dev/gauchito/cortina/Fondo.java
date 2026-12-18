package dev.gauchito.cortina;

import android.app.KeyguardManager;
import android.graphics.Canvas;
import android.os.PowerManager;
import android.view.View;
import android.view.WindowInsets;
import android.view.animation.AnimationUtils;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * El fondo de la cortina: el velo de atrás (behind_scrim) que el SystemUI pinta detrás de los mosaicos y
 * los avisos. Después de que el SystemUI lo dibuja (con su desenfoque y su color), se pinta encima el velo
 * neón (Velo y Marquesina), con la misma transparencia que el de fábrica: aparece y se va con la cortina.
 *
 * Movimiento (0.2.0), cuidando la batería: los cuadros se piden de a uno, desde el mismo dibujo, y solo si
 * la cortina está a la vista de verdad:
 *   - el velo se ve (su transparencia, mViewAlpha, mayor que 0);
 *   - el SystemUI está en la cortina (ScrimController en UNLOCKED o SHADE_LOCKED: no en el bloqueo, el PIN,
 *     la pantalla siempre encendida ni apagada);
 *   - la pantalla está prendida (PowerManager.isInteractive).
 * Si algo de eso falla no se pide el cuadro siguiente y la animación se termina sola: no queda ningún reloj,
 * ni temporizador, ni nada corriendo con la cortina cerrada o la pantalla apagada. A lo sumo ~72 cuadros por
 * segundo (con 144 Hz, uno sí y uno no, como la cinta de Manos); si la cortina queda abierta más de 90 s,
 * ~24 por segundo. Fuera de la cortina (bloqueo, PIN) se pinta quieto, como la 0.1.0.
 *
 * La marquesina sale solo con los ajustes rápidos abiertos (con los avisos quedaba atrás de las tarjetas):
 * entra desde la izquierda a medida que se bajan (ScrimController.mQsExpansion, que mueve el mismo SystemUI).
 *
 * No cambia ningún dato del SystemUI: solo dibuja encima. Con la llave apagada no dibuja nada.
 */
final class Fondo {
    private Fondo() {}

    private static WeakReference<View> ultimo = new WeakReference<>(null);
    /** El estado del ScrimController (UNLOCKED, KEYGUARD...), o null si no se supo (otra versión de la ROM). */
    private static volatile String estado = null;
    /**
     * Cuánto se ve el velo de fábrica con la cortina abierta del todo, en ese estado (en esta ROM 0,73: es la
     * transparencia del color del panel). Se divide por esto: abierta del todo, el neón va entero (la 0.1.0 lo
     * pintaba al 73 % y por eso se veía apagado).
     */
    private static volatile float pleno = 1f;
    /** El ScrimController (de ahí sale cuánto están abiertos los ajustes rápidos) y ese campo, buscado una vez. */
    private static volatile WeakReference<Object> control = new WeakReference<>(null);
    private static Field campoAjustes;
    private static boolean sinAjustes = false;
    private static float navVista = -1;
    private static PowerManager pm;
    private static KeyguardManager km;
    private static boolean visto = false, brillado = false, desbloqueadoAlAbrir = true;
    private static long abiertaEn = 0, ultimoVivo = 0;

    private static final Runnable cuadro = () -> {
        View v = ultimo.get();
        if (v != null) v.invalidate();
    };

    static int enganchar(ClassLoader cl) {
        int n = 0;
        try {
            Class<?> velo = XposedHelpers.findClass(Blancos.SCRIM_VIEW, cl);
            XposedHelpers.findAndHookMethod(velo, "onDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    if (!Blancos.VELO_DE_ATRAS.equals(XposedHelpers.getObjectField(v, "mScrimName"))) return;
                    dibujado(v, (Canvas) p.args[0], XposedHelpers.getFloatField(v, "mViewAlpha"));
                }
            });
            Llaves.alCambiar(() -> {
                View v = ultimo.get();
                if (v != null) v.invalidate();
            });
            n++;
        } catch (Throwable t) {
            Registro.e("enganchar el fondo", t);
        }
        try {
            XposedHelpers.findAndHookMethod(Blancos.SCRIM_CONTROLLER, cl, "applyState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    if (control.get() != p.thisObject) control = new WeakReference<>(p.thisObject);
                    Object s = XposedHelpers.getObjectField(p.thisObject, "mState");
                    estado = s instanceof Enum ? ((Enum<?>) s).name() : null;
                    try {
                        float f = XposedHelpers.getFloatField(s, "mBehindAlpha");
                        pleno = f > 0.05f && f <= 1f ? f : 1f;
                    } catch (Throwable t) {
                        pleno = 1f;
                    }
                }
            });
            n++;
        } catch (Throwable t) {
            Registro.e("enganchar el estado de la cortina (anima solo desbloqueado)", t);
        }
        return n;
    }

    /** Después de que el SystemUI dibujó el velo de atrás: el neón encima y, si corresponde, el cuadro siguiente. */
    private static void dibujado(View v, Canvas c, float a) {
        if (ultimo.get() != v) ultimo = new WeakReference<>(v);
        int w = v.getWidth(), h = v.getHeight();
        if (!Llaves.fondo() || !(a > 0.003f) || w <= 0 || h <= 0) {
            visto = false;
            return;
        }
        long ahora = AnimationUtils.currentAnimationTimeMillis();
        boolean vivo = enCortina(v) && prendida(v);
        // en la cortina, cuánto está abierta (0–1); fuera de ella (bloqueo, PIN), como el velo de fábrica
        a = Math.min(1f, vivo ? a / pleno : a);
        if (vivo && (!visto || ahora - ultimoVivo > 600)) abrir(v, ahora);
        visto = vivo;
        if (vivo) {
            ultimoVivo = ahora;
            if (!brillado && a >= 0.97f) {   // terminó de abrir: pasa el brillo
                Velo.brillar(ahora);
                brillado = true;
            }
        }
        // la marquesina, solo con los ajustes rápidos abiertos: entra entre el 40 % y el 100 % de mQsExpansion
        float cinta = vivo ? Velo.suave((ajustes() - 0.4f) / 0.6f) : 0f;
        Velo.dibujar(c, w, h, a, v.getResources().getDisplayMetrics().density, ahora, vivo, cinta);
        if (vivo) {
            v.removeCallbacks(cuadro);
            v.postOnAnimationDelayed(cuadro, ahora - abiertaEn > 90_000 ? 36 : 8);
        }
    }

    /** Se abrió (o se volvió a ver): colores nuevos, el texto de la marquesina y dónde va. */
    private static void abrir(View v, long ahora) {
        abiertaEn = ahora;
        brillado = false;
        Velo.abrir(ahora);
        Marquesina.abrir(v.getContext(), ahora);
        v.post(() -> Marquesina.armar(AnimationUtils.currentAnimationTimeMillis()));   // fuera del dibujo
        ubicarMarquesina(v);
    }

    /**
     * La cortina de verdad: desbloqueado o sobre el bloqueo (no el bloqueo solo, ni el PIN, ni apagada). Si no
     * se supo el estado (otra versión de la ROM), solo con el teléfono desbloqueado, mirado una vez al abrir.
     */
    private static boolean enCortina(View v) {
        String e = estado;
        if (e != null) return "UNLOCKED".equals(e) || "SHADE_LOCKED".equals(e);
        if (!visto) {
            try {
                if (km == null) km = v.getContext().getSystemService(KeyguardManager.class);
                desbloqueadoAlAbrir = km == null || !km.isKeyguardLocked();
            } catch (Throwable t) {
                desbloqueadoAlAbrir = true;
            }
        }
        return desbloqueadoAlAbrir;
    }

    /**
     * Cuánto están abiertos los ajustes rápidos: 0 con los avisos, 1 abiertos. Es ScrimController.mQsExpansion,
     * que el SystemUI pone en cada movimiento (llega a 1 a mitad de camino, suavizado). Si no se puede saber
     * (otra versión de la ROM), 1: la marquesina va siempre, como antes.
     */
    private static float ajustes() {
        Object s = control.get();
        if (s == null || sinAjustes) return 1f;
        try {
            if (campoAjustes == null) campoAjustes = XposedHelpers.findField(s.getClass(), "mQsExpansion");
            float f = campoAjustes.getFloat(s);
            return f > 1f ? 1f : f > 0f ? f : 0f;
        } catch (Throwable t) {
            sinAjustes = true;
            Registro.e("leer si están abiertos los ajustes rápidos (la marquesina va siempre)", t);
            return 1f;
        }
    }

    private static boolean prendida(View v) {
        try {
            if (pm == null) pm = v.getContext().getSystemService(PowerManager.class);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * La marquesina va abajo, donde en los ajustes rápidos abiertos queda lugar libre: arriba de la fila de
     * botones del pie (seguridad, usuarios, ajustes, apagar: ~40 dp) y de la barra de navegación (lo que mide
     * sale de la ventana). Con los avisos abiertos, ese lugar queda debajo de ellos (si son muchos, la tapan).
     */
    private static void ubicarMarquesina(View v) {
        float dp = v.getResources().getDisplayMetrics().density;
        float nav = 48 * dp;
        try {
            WindowInsets wi = v.getRootWindowInsets();
            if (wi != null) nav = wi.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom;
        } catch (Throwable ignorado) {}
        Marquesina.abajoLibre = nav + Marquesina.SOBRE_EL_PIE_DP * dp;
        Marquesina.arriba = -1;
        if (nav != navVista) {   // al registro una vez (y si cambia: girar, otra navegación)
            navVista = nav;
            Registro.i("marquesina: barra de navegación " + Math.round(nav) + " px, cinta a " + Math.round(Marquesina.abajoLibre) + " px del borde de abajo; velo pleno " + pleno + " (" + estado + ")");
        }
    }
}
