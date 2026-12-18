package dev.gauchito.cortina;

import de.robv.android.xposed.XposedBridge;

/** Lo que pasa, al registro de LSPosed (Administrador de LSPosed → Registros). Este ROM tiene el logcat mudo. */
final class Registro {
    private Registro() {}

    static void i(String s) {
        try { XposedBridge.log("Cortina: " + s); } catch (Throwable ignorado) {}
    }

    static void e(String que, Throwable t) {
        try {
            XposedBridge.log("Cortina: falló " + que + ": " + t);
        } catch (Throwable ignorado) {}
    }
}
