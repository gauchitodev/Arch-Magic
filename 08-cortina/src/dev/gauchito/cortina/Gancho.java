package dev.gauchito.cortina;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * La entrada del módulo (assets/xposed_init). Solo actúa en el proceso principal de com.android.systemui.
 * Cada parte se engancha por su cuenta, dentro de su try: si una no encuentra lo que busca (otra versión de
 * la ROM), se anota en el registro de LSPosed y las demás siguen. Y adentro de cada gancho, si algo tira
 * una excepción, LSPosed la ataja y el SystemUI sigue con lo suyo.
 */
public final class Gancho implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!Blancos.PAQUETE.equals(lp.packageName) || !Blancos.PAQUETE.equals(lp.processName)) return;
        if (Llaves.apagadoDuro()) {
            Registro.i("persist.sys.cortina_apagada=1: no engancho nada");
            return;
        }
        ClassLoader cl = lp.classLoader;
        int fondo = Fondo.enganchar(cl), mosaicos = Mosaicos.enganchar(cl), barra = Barra.enganchar(cl);
        Registro.i("enganchado (" + Blancos.VERSION + "): fondo " + fondo + "/2, mosaicos " + mosaicos + "/4, barra " + barra + "/3");
    }
}
