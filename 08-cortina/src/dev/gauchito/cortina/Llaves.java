package dev.gauchito.cortina;

import android.app.Application;
import android.content.ContentResolver;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Las llaves del módulo, en Settings.Global: se cambian en vivo desde Arch o desde la compu sin reiniciar
 * nada (el SystemUI las mira con un observador):
 *
 *   adb shell settings put global cortina_lsposed 0          todo apagado (vuelve a lo de fábrica al toque)
 *   adb shell settings put global cortina_lsposed_fondo 0    solo el fondo del panel
 *   ...                          cortina_lsposed_mosaicos     los colores de los mosaicos (cambia al redibujarse)
 *   ...                          cortina_lsposed_barra        la barra de estado escondida
 *   ...                          cortina_lsposed_punto        el puntito de privacidad escondido
 *   ...                          cortina_lsposed_bloqueo      la barra de la pantalla bloqueada (de fábrica: 0)
 *   adb shell settings delete global cortina_lsposed_barra    vuelve al valor de fábrica
 *
 * Y la llave dura, por si el SystemUI no levanta: con root, `setprop persist.sys.cortina_apagada 1` y
 * reiniciar el SystemUI: el módulo no engancha nada (ver README.md).
 */
final class Llaves {
    private Llaves() {}

    static final String TODO = "cortina_lsposed", FONDO = "cortina_lsposed_fondo", MOSAICOS = "cortina_lsposed_mosaicos",
            BARRA = "cortina_lsposed_barra", PUNTO = "cortina_lsposed_punto", BLOQUEO = "cortina_lsposed_bloqueo";
    private static final String[] NOMBRES = {TODO, FONDO, MOSAICOS, BARRA, PUNTO, BLOQUEO};
    private static final int[] FABRICA = {1, 1, 1, 1, 1, 0};
    private static final int[] valor = FABRICA.clone();
    private static volatile boolean listo = false;
    private static final List<Runnable> avisar = new CopyOnWriteArrayList<>();

    /** La llave dura: persist.sys.cortina_apagada=1 (se pone con root) y el módulo no engancha nada. */
    static boolean apagadoDuro() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object v = sp.getMethod("get", String.class).invoke(null, "persist.sys.cortina_apagada");
            return "1".equals(v) || "true".equals(v);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean fondo() { return si(1); }
    static boolean mosaicos() { return si(2); }
    static boolean barra() { return si(3); }
    static boolean punto() { return si(4); }
    static boolean bloqueo() { return si(5); }

    /** Para enganchar algo que se tiene que rehacer cuando cambia una llave (en el hilo principal). */
    static void alCambiar(Runnable r) { avisar.add(r); }

    /** Lo que vale cada llave ahora, para el registro. */
    static String resumen() {
        iniciar();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < NOMBRES.length; i++) b.append(i == 0 ? "" : " ").append(NOMBRES[i]).append('=').append(valor[i]);
        return b.toString();
    }

    private static boolean si(int i) {
        iniciar();
        return valor[0] != 0 && valor[i] != 0;
    }

    /** La primera vez que hay una app (el SystemUI ya arrancó): lee las llaves y se queda mirándolas. */
    private static void iniciar() {
        if (listo) return;
        synchronized (Llaves.class) {
            if (listo) return;
            Application app;
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                app = (Application) at.getMethod("currentApplication").invoke(null);
            } catch (Throwable t) {
                app = null;
            }
            if (app == null) return;   // todavía no: valen las de fábrica
            final ContentResolver cr = app.getContentResolver();
            leer(cr);
            ContentObserver mira = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean propio) {
                    leer(cr);
                    Registro.i("llaves: " + resumenSinIniciar());
                    for (Runnable r : avisar) {
                        try { r.run(); } catch (Throwable t) { Registro.e("al cambiar una llave", t); }
                    }
                }
            };
            for (String k : NOMBRES) {
                try { cr.registerContentObserver(Settings.Global.getUriFor(k), false, mira); } catch (Throwable t) { Registro.e("observar " + k, t); }
            }
            listo = true;
            Registro.i("llaves: " + resumenSinIniciar());
        }
    }

    private static void leer(ContentResolver cr) {
        for (int i = 0; i < NOMBRES.length; i++) {
            try { valor[i] = Settings.Global.getInt(cr, NOMBRES[i], FABRICA[i]); } catch (Throwable t) { valor[i] = FABRICA[i]; }
        }
    }

    private static String resumenSinIniciar() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < NOMBRES.length; i++) b.append(i == 0 ? "" : " ").append(NOMBRES[i]).append('=').append(valor[i]);
        return b.toString();
    }
}
