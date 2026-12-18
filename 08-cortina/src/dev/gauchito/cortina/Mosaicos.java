package dev.gauchito.cortina;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Los mosaicos de ajustes rápidos. En este SystemUI son de Compose: no hay vistas que pintar, pero cada
 * mosaico le pide sus colores a una función (TileDefaults.getColorForState y las de los otros estilos de
 * Evolution: ColorOS, Nothing, Remix) que devuelve un TileColors. Se deja que el SystemUI arme el suyo y
 * se devuelve otro TileColors con los flúor: cada mosaico con su color fijo (sale de su nombre),
 *
 *   prendido: todo del flúor, ícono y letra negros (como los carteles de la pastilla);
 *   apagado:  gris casi negro, el ícono y el borde del flúor (se sabe de quién es aunque esté apagado);
 *   sin uso:  más oscuro todavía, tinta apagada.
 *
 * Es el mismo tipo de objeto que arma el SystemUI, con los mismos 8 colores: no hay forma de que reviente
 * por el tipo. Si la llave está apagada devuelve el de fábrica.
 */
final class Mosaicos {
    private Mosaicos() {}

    private static Constructor<?> armar;
    private static Field estadoVisual, nombre;

    static int enganchar(ClassLoader cl) {
        int n = 0;
        try {
            Class<?> colores = XposedHelpers.findClass(Blancos.TILE_COLORS, cl);
            Class<?> brocha = colores.getDeclaredField("backgroundGradient").getType();
            armar = colores.getDeclaredConstructor(long.class, long.class, long.class, long.class, long.class, long.class,
                    long.class, long.class, brocha);
            armar.setAccessible(true);
            Class<?> estado = XposedHelpers.findClass(Blancos.TILE_UI_STATE, cl);
            estadoVisual = estado.getDeclaredField("visualState");
            estadoVisual.setAccessible(true);
            nombre = estado.getDeclaredField("label");
            nombre.setAccessible(true);
            XC_MethodHook gancho = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    if (!Llaves.mosaicos() || p.getThrowable() != null || p.getResult() == null) return;
                    Object e = p.args.length > 0 ? p.args[0] : null;
                    if (e == null || !estadoVisual.getDeclaringClass().isInstance(e)) return;
                    p.setResult(colores(estadoVisual.getInt(e), (String) nombre.get(e)));
                }
            };
            Class<?> defaults = XposedHelpers.findClass(Blancos.TILE_DEFAULTS, cl);
            for (Method m : defaults.getDeclaredMethods()) {
                if (m.getReturnType() != colores) continue;
                for (String quiero : Blancos.COLORES_MOSAICO) {
                    if (m.getName().equals(quiero)) { XposedBridge.hookMethod(m, gancho); n++; }
                }
            }
            try {
                Class<?> remix = XposedHelpers.findClass(Blancos.REMIX_TILE_DEFAULTS, cl);
                for (Method m : remix.getDeclaredMethods()) {
                    if (m.getReturnType() == colores && m.getName().startsWith(Blancos.COLORES_REMIX)) { XposedBridge.hookMethod(m, gancho); n++; }
                }
            } catch (Throwable t) {
                Registro.e("enganchar el estilo Remix", t);
            }
        } catch (Throwable t) {
            Registro.e("enganchar los mosaicos", t);
        }
        return n;
    }

    /** 2 = prendido, 1 = apagado, otro = sin uso (como en TileDefaults.getColorForState). */
    private static Object colores(int visual, String n) throws Exception {
        int[] c = argb(visual, n);
        // orden del constructor (visto en el SystemUI): fondo, fondo del ícono, letra, letra chica, ícono,
        // borde, letra clásica, letra chica clásica, degradé (null: color liso)
        return armar.newInstance(Colores.compose(c[0]), Colores.compose(c[1]), Colores.compose(c[2]), Colores.compose(c[3]),
                Colores.compose(c[4]), Colores.compose(c[5]), Colores.compose(c[6]), Colores.compose(c[7]), null);
    }

    /**
     * Los 8 colores de un mosaico, en ARGB y en el orden del constructor de TileColors: fondo, fondo del ícono,
     * letra, letra chica, ícono, borde, letra clásica, letra chica clásica. Aparte para la vista previa (Muestra).
     */
    static int[] argb(int visual, String n) {
        int f = Colores.deNombre(n);
        if (visual == 2) {
            return new int[]{f, f, Colores.NEGRO, Colores.conAlfa(Colores.NEGRO, 0.78f), Colores.NEGRO, f, f, Colores.conAlfa(f, 0.80f)};
        }
        if (visual == 1) {
            return new int[]{Colores.APAGADO, Colores.APAGADO2, Colores.BLANCO, Colores.GRIS, f, Colores.conAlfa(f, 0.55f),
                    Colores.BLANCO, Colores.GRIS};
        }
        int t = Colores.MUERTO_TINTA;
        return new int[]{Colores.MUERTO, Colores.MUERTO, t, t, t, t, t, t};
    }
}
