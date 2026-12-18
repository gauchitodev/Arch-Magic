package dev.gauchito.cortina;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import dalvik.system.PathClassLoader;

/**
 * Prueba sin LSPosed: carga el SystemUI del teléfono (el APK, sin arrancarlo) y mira que cada clase, método
 * y campo que usa el módulo (Blancos.TABLA) exista con la forma esperada. Corre con app_process desde la
 * shell; lo llama ./verificar.sh. Sale con 0 si está todo, 1 si falta algo.
 *
 * No toca nada de Xposed (esas clases no se cargan acá) ni cambia nada en el teléfono.
 */
public final class Comprobar {
    private Comprobar() {}

    public static void main(String[] a) {
        String apk = a.length > 0 ? a[0] : "/system_ext/priv-app/SystemUIGoogle/SystemUIGoogle.apk";
        ClassLoader cl = new PathClassLoader(apk, ClassLoader.getSystemClassLoader());
        int bien = 0, mal = 0;
        System.out.println("SystemUI: " + apk);
        for (String[] f : Blancos.TABLA) {
            String r;
            try {
                r = mirar(cl, f[0], f[1], f[2]);
            } catch (Throwable t) {
                r = null;
                System.out.println("FALTA  " + corto(f[0]) + "." + f[1] + "  (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")  ← " + f[3]);
                mal++;
                continue;
            }
            if (r == null) {
                System.out.println("FALTA  " + corto(f[0]) + "." + f[1] + "(" + f[2] + ")  ← " + f[3]);
                mal++;
            } else {
                System.out.println("ok     " + corto(f[0]) + "." + r + "  ← " + f[3]);
                bien++;
            }
        }
        System.out.println(bien + " bien, " + mal + " faltan");
        System.exit(mal == 0 ? 0 : 1);
    }

    private static String mirar(ClassLoader cl, String clase, String miembro, String params) throws Exception {
        Class<?> c = Class.forName(clase, false, cl);
        if (miembro.startsWith("campo:")) {
            Field f = c.getDeclaredField(miembro.substring(6));
            return f.getName() + ":" + f.getType().getSimpleName();
        }
        if (miembro.equals("<init>")) {
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                if (calza(k.getParameterTypes(), params)) return "<init>(" + nombres(k.getParameterTypes()) + ")";
            }
            return null;
        }
        boolean prefijo = miembro.endsWith("-");
        String n = prefijo ? miembro.substring(0, miembro.length() - 1) : miembro;
        for (Method m : c.getDeclaredMethods()) {
            boolean nombre = prefijo ? m.getName().startsWith(n) : m.getName().equals(n);
            if (nombre && calza(m.getParameterTypes(), params))
                return m.getName() + "(" + nombres(m.getParameterTypes()) + ") → " + m.getReturnType().getSimpleName();
        }
        return null;
    }

    /** "" = sin parámetros; "*" = cualquiera; si no, la lista separada por comas ("*" = uno cualquiera). */
    private static boolean calza(Class<?>[] tipos, String params) {
        if (params.equals("*")) return true;
        if (params.isEmpty()) return tipos.length == 0;
        String[] p = params.split(",");
        if (p.length != tipos.length) return false;
        for (int i = 0; i < p.length; i++) {
            if (p[i].equals("*")) continue;
            if (!p[i].equals(tipos[i].getName())) return false;
        }
        return true;
    }

    private static String nombres(Class<?>[] t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length; i++) b.append(i == 0 ? "" : ",").append(t[i].getSimpleName());
        return b.toString();
    }

    private static String corto(String clase) { return clase.substring(clase.lastIndexOf('.') + 1); }
}
