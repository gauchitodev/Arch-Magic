package dev.gauchito.cortina;

/**
 * Dónde se engancha el módulo en el SystemUI de Evolution X 17.0 (v12.5-20261214, Android 17): las clases
 * y métodos, en un solo lugar. Lo usan Gancho (para enganchar) y Comprobar (para mirar, antes de prender
 * nada, que sigan existiendo en el SystemUI del teléfono: `./verificar.sh`). Sin nada de Xposed acá, así
 * Comprobar corre con app_process sin LSPosed.
 *
 * Si una actualización de la ROM cambia algo, Comprobar lo dice y esa parte del módulo no se engancha (las
 * demás siguen): nunca se rompe el SystemUI por un nombre que ya no está.
 */
final class Blancos {
    private Blancos() {}

    /** La versión del módulo (compilar.sh la saca de acá para el APK; sale en el registro al enganchar). */
    static final String VERSION = "0.2.1";

    static final String PAQUETE = "com.android.systemui";

    // El velo de atrás de la cortina (behind_scrim): lo que se ve detrás de los mosaicos y los avisos.
    static final String SCRIM_VIEW = "com.android.systemui.scrim.ScrimView";
    static final String VELO_DE_ATRAS = "behind_scrim";
    // Quién maneja los velos: su estado (UNLOCKED, SHADE_LOCKED, KEYGUARD, AOD...) dice si es la cortina de verdad.
    static final String SCRIM_CONTROLLER = "com.android.systemui.statusbar.phone.ScrimController";
    static final String SCRIM_STATE = "com.android.systemui.statusbar.phone.ScrimState";

    // Los mosaicos de ajustes rápidos (Compose): las funciones que eligen sus colores, según el estilo.
    static final String TILE_DEFAULTS = "com.android.systemui.qs.panels.ui.compose.infinitegrid.TileDefaults";
    static final String REMIX_TILE_DEFAULTS = "com.android.systemui.qs.panels.ui.compose.infinitegrid.RemixTileDefaults";
    static final String TILE_COLORS = "com.android.systemui.qs.panels.ui.compose.infinitegrid.TileColors";
    static final String TILE_UI_STATE = "com.android.systemui.qs.panels.ui.viewmodel.TileUiState";
    /** Funciones de TileDefaults que devuelven TileColors (de fábrica, ColorOS, Nothing). */
    static final String[] COLORES_MOSAICO = {"getColorForState", "colorOSColorsForState", "nothingColorsForState"};
    /** En RemixTileDefaults la de los colores viene con el nombre cambiado por Kotlin: getColorForState-xqIIw2o. */
    static final String COLORES_REMIX = "getColorForState";

    // La barra de estado: la raíz de su ventana (hora, íconos, globitos de privacidad y de actividad en curso,
    // la animación del globito que se infla) y la de la pantalla bloqueada.
    static final String STATUS_BAR_WINDOW_VIEW = "com.android.systemui.statusbar.window.StatusBarWindowView";
    static final String KEYGUARD_STATUS_BAR_VIEW = "com.android.systemui.statusbar.phone.KeyguardStatusBarView";
    // El puntito verde/naranja de privacidad: vive en la ventana de las esquinas (ScreenDecorations), aparte.
    static final String PRIVACY_DOT_CONTROLLER = "com.android.systemui.statusbar.events.PrivacyDotViewControllerImpl";

    /**
     * Para Comprobar: {clase, miembro, parámetros, qué es}. Miembro "campo:x" = un campo; parámetros "*" =
     * cualquiera (se busca por nombre, o por prefijo si termina en "-").
     */
    static final String[][] TABLA = {
            {SCRIM_VIEW, "onDraw", "android.graphics.Canvas", "fondo: dibujar encima del velo de atrás"},
            {SCRIM_VIEW, "campo:mScrimName", "", "fondo: el nombre del velo"},
            {SCRIM_VIEW, "campo:mViewAlpha", "", "fondo: cuánto se ve el velo"},
            {SCRIM_CONTROLLER, "applyState", "", "fondo: anima solo en la cortina (no en el bloqueo ni apagada)"},
            {SCRIM_CONTROLLER, "campo:mState", "", "fondo: el estado de la cortina"},
            {SCRIM_STATE, "campo:mBehindAlpha", "", "fondo: cuánto se ve el velo con la cortina abierta"},
            {SCRIM_CONTROLLER, "campo:mQsExpansion", "", "marquesina: solo con los ajustes rápidos abiertos"},
            {TILE_DEFAULTS, "getColorForState", "*", "mosaicos: estilo de fábrica"},
            {TILE_DEFAULTS, "colorOSColorsForState", "*", "mosaicos: estilo ColorOS"},
            {TILE_DEFAULTS, "nothingColorsForState", "*", "mosaicos: estilo Nothing"},
            {REMIX_TILE_DEFAULTS, "getColorForState-", "*", "mosaicos: estilo Remix"},
            {TILE_COLORS, "<init>", "long,long,long,long,long,long,long,long,*", "mosaicos: armar los colores"},
            {TILE_UI_STATE, "campo:visualState", "", "mosaicos: prendido / apagado"},
            {TILE_UI_STATE, "campo:label", "", "mosaicos: el nombre (elige el flúor)"},
            {STATUS_BAR_WINDOW_VIEW, "onAttachedToWindow", "", "barra: la raíz de la ventana"},
            {PRIVACY_DOT_CONTROLLER, "initialize", "android.view.View,android.view.View,android.view.View,android.view.View",
                    "barra: el puntito de privacidad"},
            {KEYGUARD_STATUS_BAR_VIEW, "onFinishInflate", "", "barra: la de la pantalla bloqueada (llave aparte)"},
    };
}
