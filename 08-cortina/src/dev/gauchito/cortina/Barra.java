package dev.gauchito.cortina;

import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Esconder la barra de estado entera, para que la pastilla de Manos haga de barra.
 *
 * Cómo: la raíz de la ventana de la barra (StatusBarWindowView) queda transparente (alfa 0). Adentro de
 * esa ventana está todo lo que se ve arriba: la hora, los íconos, los avisos de la izquierda, los globitos
 * de actividad en curso (llamada, grabación, temporizador...) y el globito que se infla con el micrófono o
 * la cámara. Con alfa 0 el sistema no los dibuja, pero:
 *
 *  - la ventana sigue ahí y con su alto: las apps siguen reservando el lugar de la barra (las «insets»);
 *  - los toques le siguen llegando (el alfa no cambia eso; INVISIBLE sí lo cambiaría): deslizar desde
 *    arriba sigue abriendo la cortina, y tocar un globito invisible hace lo mismo que antes.
 *
 * El puntito de privacidad vive aparte, en la ventana de las esquinas redondeadas (ScreenDecorations): ahí
 * se pone transparente solo el puntito, no la ventana (las esquinas siguen). La barra de la pantalla
 * bloqueada (KeyguardStatusBarView) va con otra llave, apagada de fábrica.
 *
 * Si el SystemUI le devuelve la opacidad a alguna (las animaciones del bloqueo lo hacen), antes de cada
 * cuadro se la vuelve a sacar (OnPreDrawListener: no cuesta nada si ya está en 0). Al apagar la llave se
 * le devuelve el 1 solo a las que se tocaron.
 */
final class Barra {
    private Barra() {}

    private static final class Vigilada {
        final WeakReference<View> vista;
        final BooleanSupplier llave;

        Vigilada(View v, BooleanSupplier llave) { vista = new WeakReference<>(v); this.llave = llave; }
    }

    private static final List<Vigilada> vigiladas = new CopyOnWriteArrayList<>();
    private static final WeakHashMap<View, Boolean> tocadas = new WeakHashMap<>();

    static int enganchar(ClassLoader cl) {
        int n = 0;
        try {
            XposedHelpers.findAndHookMethod(Blancos.STATUS_BAR_WINDOW_VIEW, cl, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) { vigilar((View) p.thisObject, Llaves::barra); }
            });
            n++;
        } catch (Throwable t) {
            Registro.e("enganchar la barra de estado", t);
        }
        try {
            XposedHelpers.findAndHookMethod(Blancos.PRIVACY_DOT_CONTROLLER, cl, "initialize",
                    View.class, View.class, View.class, View.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            for (Object o : p.args) if (o instanceof View) vigilar((View) o, Llaves::punto);
                        }
                    });
            n++;
        } catch (Throwable t) {
            Registro.e("enganchar el puntito de privacidad", t);
        }
        try {
            XposedHelpers.findAndHookMethod(Blancos.KEYGUARD_STATUS_BAR_VIEW, cl, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) { vigilar((View) p.thisObject, Llaves::bloqueo); }
            });
            n++;
        } catch (Throwable t) {
            Registro.e("enganchar la barra del bloqueo", t);
        }
        Llaves.alCambiar(Barra::reaplicar);
        return n;
    }

    private static void vigilar(View v, BooleanSupplier llave) {
        if (v == null) return;
        for (Vigilada g : vigiladas) {
            if (g.vista.get() == v) { aplicar(v, llave); return; }
        }
        vigiladas.removeIf(g -> g.vista.get() == null);
        vigiladas.add(new Vigilada(v, llave));
        final WeakReference<View> debil = new WeakReference<>(v);
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                View w = debil.get();
                if (w != null) aplicar(w, llave);
                return true;
            }
        });
        aplicar(v, llave);
    }

    private static void aplicar(View v, BooleanSupplier llave) {
        if (llave.getAsBoolean()) {
            tocadas.put(v, Boolean.TRUE);
            if (v.getAlpha() != 0f) v.setAlpha(0f);
        } else if (tocadas.remove(v) != null) {
            v.setAlpha(1f);
        }
    }

    private static void reaplicar() {
        for (Vigilada g : vigiladas) {
            View v = g.vista.get();
            if (v == null) continue;
            aplicar(v, g.llave);
            v.invalidate();
        }
    }
}
