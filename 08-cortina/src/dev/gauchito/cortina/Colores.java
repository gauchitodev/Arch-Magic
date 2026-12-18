package dev.gauchito.cortina;

/**
 * Los flúor de Manos (los de su pastilla de la barra de estado), para que la cortina del sistema hable el
 * mismo idioma que la pastilla: rosa, naranja, amarillo, violeta, cian y el acento cian petróleo. Sin verde
 * lima ni verde flúor: oscurecidos sobre negro se ven oliva.
 */
final class Colores {
    private Colores() {}

    static final int ACENTO = 0xFF4FB3BF, ROSA = 0xFFFF2BD6, CIAN = 0xFF00F0FF, NARANJA = 0xFFFF7A00,
            AMARILLO = 0xFFFFF200, VIOLETA = 0xFFB45CFF;
    static final int NEGRO = 0xFF0B0B0B, APAGADO = 0xFF161616, APAGADO2 = 0xFF1F1F1F, BLANCO = 0xFFF0F0F0,
            GRIS = 0xFF8A8A8A, MUERTO = 0xFF101010, MUERTO_TINTA = 0xFF4A4A4A;

    /** El orden de la rueda: vecinos que se mezclan sin pasar por verde ni por barro (como el CICLO de la pastilla). */
    static final int[] RUEDA = {ROSA, NARANJA, AMARILLO, VIOLETA, CIAN, ACENTO};

    /** El flúor fijo de cada mosaico, por su nombre: siempre el mismo para el mismo mosaico. */
    static int deNombre(String nombre) {
        if (nombre == null || nombre.isEmpty()) return ACENTO;
        int h = 0;
        for (int i = 0; i < nombre.length(); i++) h = h * 31 + Character.toLowerCase(nombre.charAt(i));
        return RUEDA[Math.floorMod(h, RUEDA.length)];
    }

    static int conAlfa(int color, float a) {
        int al = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, a)));
        return (color & 0x00FFFFFF) | (al << 24);
    }

    /** Un color de Compose (androidx.compose.ui.graphics.Color, empaquetado en un long) desde un ARGB de Android. */
    static long compose(int argb) { return ((long) argb) << 32; }
}
