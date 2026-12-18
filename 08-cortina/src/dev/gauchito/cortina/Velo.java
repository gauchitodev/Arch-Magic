package dev.gauchito.cortina;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Random;

/**
 * El velo neón de la cortina, con movimiento (0.2.0). Es lo que Fondo pinta encima del velo de atrás del
 * SystemUI, con el idioma de la cortina vieja de Manos y de la pastilla:
 *
 *  - La sábana: negro casi entero (deja ver un poco del desenfoque de atrás).
 *  - La franja, en DIAGONAL con la inclinación de los cortes de Manos (0.42): una banda ancha con degradé entre
 *    dos flúor vecinos (rosa, violeta, cian, petróleo) y, pegadas, dos rayas finas de otros dos flúor de todo el
 *    CICLO (como el cabezal de la pastilla y sus dos rayas), con un halo suave. Corre despacio hacia la derecha
 *    y vuelve a entrar por la izquierda.
 *  - El relevo, con el CICLO de la pastilla: a los 1,5 s de abrir y después cada 3 s, todos los colores pasan al
 *    flúor siguiente (vecinos que se mezclan sin pasar por verde ni por barro) en 0,9 s, y un brillo blanco
 *    cruza en diagonal. Los colores se sortean cada vez que se abre la cortina.
 *  - Dos resplandores que toman los colores de la franja y se mecen despacio.
 *  - Los tubos de neón de los costados, con la luz que sube.
 *  - La textura de LCD de Manos encima de todo: una rayita apenas más oscura cada 3 px.
 *  - Arriba, detrás de la hora y la fecha, un poco más oscuro: la letra blanca se lee aunque pase la franja.
 *  - La marquesina (Marquesina): una cinta flúor con el texto que corre, como la de la cortina vieja.
 *
 * Los halos y resplandores nunca son amarillos ni naranjas: esos, apagados sobre negro, se ven verde oliva o
 * marrón (el «verde moco»). Ahí va el rosa, el violeta o el cian que esté en la franja.
 *
 * Todo sale del reloj, no de contar cuadros (como en Manos): da igual cuántos se dibujen. Los cuadros los pide
 * Fondo, y solo con la cortina a la vista. Se usa desde el hilo principal del SystemUI (y en Muestra).
 */
final class Velo {
    private Velo() {}

    /** La inclinación de los cortes de Manos: el borde de abajo corrido 0.42 del alto hacia la izquierda. */
    static final float INC = 0.42f;
    /** El orden de la pastilla (Pantallita.CICLO): cada par de vecinos se mezcla sin pasar por verde ni barro. */
    static final int[] CICLO = {Colores.ROSA, Colores.NARANJA, Colores.AMARILLO, Colores.ROSA, Colores.VIOLETA,
            Colores.CIAN, Colores.ACENTO, Colores.VIOLETA};
    /**
     * La banda ancha va solo con los flúor «fríos» (en el orden del CICLO, sin el naranja ni el amarillo): arriba,
     * detrás de la hora, se oscurece, y el amarillo o el naranja oscurecidos sobre negro se ven oliva o marrón.
     * Las rayas finas y la marquesina sí usan todo el CICLO (van siempre enteras, sin oscurecer).
     */
    static final int[] FRIOS = {Colores.ROSA, Colores.VIOLETA, Colores.CIAN, Colores.ACENTO, Colores.VIOLETA};
    /** El relevo: el primero a los 1,5 s de abrir (que se vea aunque se abra un ratito), después cada 3 s. */
    static final long PRIMER_RELEVO_MS = 1500, RELEVO_CADA_MS = 3000, RELEVO_MS = 900, BRILLO_MS = 700;
    static final boolean BRILLO_PRENDIDO = false;
    /** Lo que corre la franja y lo que sube la luz de los tubos. */
    static final float FRANJA_DP_S = 34f, TUBO_DP_S = 60f;

    // La paleta de cada paso del relevo (índices en el arreglo de 8).
    private static final int ANCHA1 = 0, ANCHA2 = 1, RAYA1 = 2, RAYA2 = 3, HALO1 = 4, HALO2 = 5, LUZ1 = 6, LUZ2 = 7;

    private static final Random azar = new Random();
    private static final Paint pinta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Matrix m = new Matrix();

    // La apertura en curso: cuándo empezó (reloj del sistema, ms) y el flúor sorteado.
    private static long abiertaEn = 0;
    private static int v0 = 0, f0 = 0;
    private static long brilloEn = Long.MIN_VALUE / 4;

    // Lo armado (se rehace solo si cambia el tamaño o un color).
    private static int wHecho = -1, hHecho = -1;
    private static float periodo, altoSombra;
    private static LinearGradient ancha, rayas, tubo, sombraArriba;
    private static final int[] colFranja = new int[6];
    private static RadialGradient luz1, luz2;
    private static int colLuz1, colLuz2;
    private static BitmapShader lcd;
    private static final int[] pal = new int[8], palAntes = new int[8], palAhora = new int[8];

    /** Se abrió la cortina: colores nuevos (al azar) y el reloj del relevo a cero. */
    static void abrir(long ahora) { abrirCon(ahora, azar.nextInt(CICLO.length * FRIOS.length)); }

    /** Lo mismo, con el lugar del ciclo elegido (la vista previa, para que salga siempre igual). */
    static void abrirCon(long ahora, int v) {
        abiertaEn = ahora;
        v0 = Math.floorMod(v, CICLO.length);
        f0 = Math.floorMod(v / CICLO.length + v, FRIOS.length);
        brilloEn = Long.MIN_VALUE / 4;
    }

    /** La cortina terminó de abrir: pasa el brillo (como el cabezal de Manos al abrir). */
    static void brillar(long ahora) { brilloEn = ahora; }

    /** El flúor del ciclo, corrido {@code i} lugares desde el sorteado. */
    private static int fluor(int i) { return CICLO[Math.floorMod(v0 + i, CICLO.length)]; }

    private static int frio(int i) { return FRIOS[Math.floorMod(f0 + i, FRIOS.length)]; }

    private static boolean calido(int c) { return c == Colores.AMARILLO || c == Colores.NARANJA; }

    /** Los colores del paso {@code n} del relevo (ver los índices ANCHA1...LUZ2). */
    private static void paleta(int n, int[] p) {
        int a1 = frio(n), a2 = frio(n + 1), r1 = fluor(n + 2), r2 = fluor(n + 4);
        p[ANCHA1] = a1;
        p[ANCHA2] = a2;
        p[RAYA1] = r1;
        p[RAYA2] = r2;
        // halos: los cálidos, transparentes (apagados se ven oliva o marrón)
        p[HALO1] = a1;
        p[HALO2] = calido(r2) ? Colores.conAlfa(r2, 0f) : r2;
        // resplandores: el de la banda y, para el otro, una raya fría distinta (si no, la otra punta de la banda)
        p[LUZ1] = a1;
        int l2 = a2;
        if (!calido(r2) && r2 != a1) l2 = r2;
        else if (!calido(r1) && r1 != a1) l2 = r1;
        p[LUZ2] = l2;
    }

    private static int relevos(long e) {
        return e < PRIMER_RELEVO_MS ? 0 : 1 + (int) ((e - PRIMER_RELEVO_MS) / RELEVO_CADA_MS);
    }

    /** Cuándo empezó el último relevo (ms desde que abrió; -1 si todavía ninguno). */
    private static long ultimoRelevo(long e) {
        if (e < PRIMER_RELEVO_MS) return -1;
        return PRIMER_RELEVO_MS + (e - PRIMER_RELEVO_MS) / RELEVO_CADA_MS * RELEVO_CADA_MS;
    }

    /** La paleta ahora, en {@code pal}: en un relevo, la mezcla de la de antes con la nueva. */
    private static void paletaAhora(long ahora) {
        long e = Math.max(0, ahora - abiertaEn);
        int n = relevos(e);
        paleta(n, palAhora);
        float k = n == 0 ? 1f : suave((e - ultimoRelevo(e)) / (float) RELEVO_MS);
        if (k >= 1f) {
            System.arraycopy(palAhora, 0, pal, 0, pal.length);
            return;
        }
        paleta(n - 1, palAntes);
        for (int i = 0; i < pal.length; i++) pal[i] = mezcla(palAntes[i], palAhora[i], k);
    }

    /** El flúor de la primera raya ahora (la marquesina va de ese color). */
    static int colorCinta() { return pal[RAYA1]; }

    /**
     * Pinta el velo de la cortina. {@code a}: cuánto se ve el velo de fábrica (0–1, aparece y se va con la
     * cortina); {@code ahora}: el reloj (ms); {@code vivo}: la cortina de verdad (abierta, desbloqueada o
     * sobre el bloqueo). Sin {@code vivo} (bloqueo, PIN, siempre encendida) se pinta el velo quieto de la 0.1.0.
     * {@code cinta}: cuánto entró la marquesina (0–1: va con los ajustes rápidos abiertos).
     */
    static void dibujar(Canvas c, int w, int h, float a, float dp, long ahora, boolean vivo, float cinta) {
        armar(w, h, dp);
        int alfa = Math.round(255 * a);
        // 1. la sábana
        pinta.setShader(null);
        pinta.setColor(Colores.NEGRO);
        pinta.setAlpha(Math.round(255 * 0.88f * a));
        c.drawRect(0, 0, w, h, pinta);
        if (!vivo) {
            quieto(c, w, h, a, dp);
            return;
        }
        paletaAhora(ahora);
        // 2. los resplandores, con los colores de la franja, meciéndose
        resplandores(c, w, h, alfa, ahora);
        // 3. la banda ancha en diagonal, que corre (las rayas van después, encima de la sombra de arriba)
        boolean igual = ancha != null;
        for (int i = 0; i < colFranja.length && igual; i++) igual = colFranja[i] == pal[i];
        if (!igual) armarFranja(dp);
        float corre = (float) (ahora / 1000.0 * FRANJA_DP_S * dp % periodo);
        m.setTranslate(corre, 0);
        ancha.setLocalMatrix(m);
        rayas.setLocalMatrix(m);
        pinta.setShader(ancha);
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(alfa);
        c.drawRect(0, 0, w, h, pinta);
        // 4. el brillo: al terminar de abrir y en cada relevo, una franja blanca que cruza en diagonal
        long e = ahora - abiertaEn;
        long rel = ultimoRelevo(e);
        long desdeBrillo = Math.min(ahora - brilloEn, rel < 0 ? Long.MAX_VALUE : e - rel);
        // 0.2.1: el brillo que cruzaba de izquierda a derecha en cada relevo era demasiado: apagado (BRILLO_PRENDIDO).
        if (BRILLO_PRENDIDO && desdeBrillo >= 0 && desdeBrillo < BRILLO_MS) brillo(c, w, h, alfa, dp, suave(desdeBrillo / (float) BRILLO_MS));
        // 5. arriba, detrás de la hora y la fecha, un poco más oscuro (que la letra blanca se lea)
        pinta.setShader(sombraArriba);
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(alfa);
        c.drawRect(0, 0, w, altoSombra, pinta);
        // 6. las dos rayas finas, enteras (un amarillo oscurecido se vería oliva)
        pinta.setShader(rayas);
        c.drawRect(0, 0, w, h, pinta);
        // 7. los tubos de los costados, con la luz que sube
        tubos(c, w, h, a, dp, ahora);
        // 8. la textura de LCD, encima de todo lo del velo
        pinta.setShader(lcd);
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(alfa);
        c.drawRect(0, 0, w, h, pinta);
        pinta.setShader(null);
        // 9. la marquesina (con los ajustes rápidos abiertos)
        Marquesina.dibujar(c, w, h, a, dp, ahora, pal[RAYA1], cinta);
    }

    /** Lo que hace falta según el tamaño (una vez, o si gira la pantalla). */
    private static void armar(int w, int h, float dp) {
        if (w == wHecho && h == hHecho) return;
        wHecho = w;
        hHecho = h;
        periodo = 0.75f * (w + INC * h);
        tubo = new LinearGradient(0, 0, 0, h * 0.9f,
                new int[]{CICLO[0], CICLO[1], CICLO[2], CICLO[3], CICLO[4], CICLO[5], CICLO[6], CICLO[7], CICLO[0]},
                null, Shader.TileMode.REPEAT);
        altoSombra = 150 * dp;
        sombraArriba = new LinearGradient(0, 0, 0, altoSombra, 0x8C000000, 0x00000000, Shader.TileMode.CLAMP);
        // la textura de LCD: dos renglones transparentes y uno apenas oscuro, fija a la pantalla
        Bitmap tx = Bitmap.createBitmap(1, 3, Bitmap.Config.ARGB_8888);
        tx.setPixel(0, 0, 0x00000000);
        tx.setPixel(0, 1, 0x00000000);
        tx.setPixel(0, 2, 0x2E000000);
        lcd = new BitmapShader(tx, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        ancha = rayas = null;
        luz1 = luz2 = null;
    }

    // las paradas del degradé de la franja (se arman en armarFranja)
    private static final float[] pp = new float[20];
    private static final int[] pc = new int[20];
    private static int np;

    private static void parada(float x, int color) {
        pp[np] = x;
        pc[np++] = color;
    }

    /**
     * La franja: dos degradés a lo largo de la diagonal (u = x + 0.42·y es igual en toda una raya), que se
     * repiten cada {@code periodo}: la banda ancha (con su halo) y las dos rayas finas pegadas a ella (con un
     * halo atrás). Los bordes van con 1,2 px de rampa: así quedan nítidos y sin serrucho.
     */
    private static void armarFranja(float dp) {
        System.arraycopy(pal, 0, colFranja, 0, colFranja.length);
        int a1 = pal[ANCHA1], a2 = pal[ANCHA2], r1 = pal[RAYA1], r2 = pal[RAYA2], h1 = pal[HALO1], h2 = pal[HALO2];
        float halo = 70 * dp, anchura = 112 * dp, g = 10 * dp, raya = 15 * dp, b = 0.6f;
        final float AB = 0.90f, AR = 0.95f;
        // la banda ancha
        np = 0;
        float x = 0;
        parada(x, Colores.conAlfa(h1, 0f));
        x += halo;
        parada(x - b, Colores.conAlfa(h1, 0.26f));
        parada(x + b, Colores.conAlfa(a1, AB));
        x += anchura;
        parada(x - b, Colores.conAlfa(a2, AB));
        parada(x + b, Colores.conAlfa(a2, 0f));
        parada(periodo, Colores.conAlfa(h1, 0f));
        ancha = degrade();
        // las rayas
        np = 0;
        parada(0, Colores.conAlfa(r1, 0f));
        x += g;
        parada(x - b, Colores.conAlfa(r1, 0f));
        parada(x + b, Colores.conAlfa(r1, AR));
        x += raya;
        parada(x - b, Colores.conAlfa(r1, AR));
        parada(x + b, Colores.conAlfa(r1, 0f));
        x += g;
        parada(x - b, Colores.conAlfa(r2, 0f));
        parada(x + b, Colores.conAlfa(r2, AR));
        x += raya;
        parada(x - b, Colores.conAlfa(r2, AR));
        parada(x + b, Colores.conAlfa(h2, 0.20f));
        x += halo * 0.8f;
        parada(x, Colores.conAlfa(h2, 0f));
        parada(periodo, Colores.conAlfa(r1, 0f));
        rayas = degrade();
    }

    /** El degradé con las paradas anotadas: de (0,0) a lo largo de la normal (1, 0.42), el parámetro es u / periodo. */
    private static LinearGradient degrade() {
        float[] p = new float[np];
        int[] k = new int[np];
        for (int j = 0; j < np; j++) {
            p[j] = Math.max(0f, Math.min(1f, pp[j] / periodo));
            k[j] = pc[j];
        }
        float s = periodo / (1 + INC * INC);
        return new LinearGradient(0, 0, s, INC * s, k, p, Shader.TileMode.REPEAT);
    }

    /** Un resplandor grande abajo a la izquierda y otro arriba a la derecha, con los colores de la franja. */
    private static void resplandores(Canvas c, int w, int h, int alfa, long ahora) {
        float r1 = Math.max(w, h) * 0.75f, r2 = w * 0.95f;
        if (luz1 == null || pal[LUZ1] != colLuz1) {
            colLuz1 = pal[LUZ1];
            luz1 = new RadialGradient(0, 0, r1,
                    new int[]{Colores.conAlfa(colLuz1, 0.30f), Colores.conAlfa(colLuz1, 0.10f), Colores.conAlfa(colLuz1, 0f)},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }
        if (luz2 == null || pal[LUZ2] != colLuz2) {
            colLuz2 = pal[LUZ2];
            luz2 = new RadialGradient(0, 0, r2,
                    new int[]{Colores.conAlfa(colLuz2, 0.22f), Colores.conAlfa(colLuz2, 0.07f), Colores.conAlfa(colLuz2, 0f)},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
        }
        double t = (ahora % 3_600_000L) / 1000.0;
        // se mecen despacio (períodos de 11 a 17 s, que no se repita igual)
        float x1 = w * (0.10f + 0.16f * (float) Math.sin(t * 2 * Math.PI / 13)),
                y1 = h * (0.92f - 0.10f * (float) (0.5 + 0.5 * Math.sin(t * 2 * Math.PI / 17)));
        float x2 = w * (0.95f - 0.20f * (float) (0.5 + 0.5 * Math.sin(t * 2 * Math.PI / 11 + 1))),
                y2 = h * (0.28f + 0.08f * (float) Math.sin(t * 2 * Math.PI / 15 + 2));
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(alfa);
        m.setTranslate(x1, y1);
        luz1.setLocalMatrix(m);
        pinta.setShader(luz1);
        c.drawRect(Math.max(0, x1 - r1), Math.max(0, y1 - r1), Math.min(w, x1 + r1), Math.min(h, y1 + r1), pinta);
        m.setTranslate(x2, y2);
        luz2.setLocalMatrix(m);
        pinta.setShader(luz2);
        c.drawRect(Math.max(0, x2 - r2), Math.max(0, y2 - r2), Math.min(w, x2 + r2), Math.min(h, y2 + r2), pinta);
        pinta.setShader(null);
    }

    /** El brillo: una franja blanca en diagonal que cruza la pantalla de izquierda a derecha ({@code k}: 0–1). */
    private static void brillo(Canvas c, int w, int h, int alfa, float dp, float k) {
        float bw = 110 * dp, total = w + INC * h + 2 * bw;
        float u = -bw + k * total;   // dónde está el centro, en u = x + 0.42·y
        float n2 = 1 + INC * INC;
        float u0 = u - bw / 2f, u1 = u + bw / 2f;
        pinta.setShader(new LinearGradient(u0 / n2, INC * u0 / n2, u1 / n2, INC * u1 / n2,
                new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(alfa);
        c.drawRect(0, 0, w, h, pinta);
        pinta.setShader(null);
    }

    /** Los tubos de neón a los costados: un halo ancho y suave y el tubo finito encima, con la luz que sube. */
    private static void tubos(Canvas c, int w, int h, float a, float dp, long ahora) {
        float sube = (float) (ahora / 1000.0 * TUBO_DP_S * dp % (h * 0.9f));
        m.setTranslate(0, -sube);
        tubo.setLocalMatrix(m);
        pinta.setShader(tubo);
        pinta.setColor(0xFFFFFFFF);
        float[][] capas = {{7f * dp, 0.12f}, {4f * dp, 0.25f}, {2.5f * dp, 1f}};
        for (float[] k : capas) {
            pinta.setAlpha(Math.round(255 * a * k[1]));
            c.drawRect(0, 0, k[0], h, pinta);
            c.drawRect(w - k[0], 0, w, h, pinta);
        }
        pinta.setShader(null);
    }

    // ---------------------------------------------------------------------- el velo quieto (como la 0.1.0)

    private static Shader quietoRosa, quietoCian, quietoTubo;
    private static int wQuieto = -1, hQuieto = -1;

    /** Fuera de la cortina (bloqueo, PIN): lo de la 0.1.0, quieto: resplandores rosa y cian y los tubos. */
    private static void quieto(Canvas c, int w, int h, float a, float dp) {
        if (w != wQuieto || h != hQuieto) {
            float r = Math.max(w, h);
            quietoRosa = new RadialGradient(0, h, r * 0.75f,
                    new int[]{Colores.conAlfa(Colores.ROSA, 0.26f), Colores.conAlfa(Colores.VIOLETA, 0.10f), 0},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            quietoCian = new RadialGradient(w, h * 0.30f, w * 0.95f,
                    new int[]{Colores.conAlfa(Colores.CIAN, 0.18f), Colores.conAlfa(Colores.ACENTO, 0.06f), 0},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            quietoTubo = new LinearGradient(0, 0, 0, h,
                    new int[]{Colores.ROSA, Colores.NARANJA, Colores.AMARILLO, Colores.ROSA, Colores.VIOLETA, Colores.CIAN, Colores.ACENTO},
                    null, Shader.TileMode.CLAMP);
            wQuieto = w;
            hQuieto = h;
        }
        pinta.setColor(0xFFFFFFFF);
        pinta.setAlpha(Math.round(255 * a));
        pinta.setShader(quietoRosa);
        c.drawRect(0, 0, w, h, pinta);
        pinta.setShader(quietoCian);
        c.drawRect(0, 0, w, h, pinta);
        pinta.setShader(quietoTubo);
        float[][] capas = {{7f * dp, 0.12f}, {4f * dp, 0.25f}, {2.5f * dp, 1f}};
        for (float[] k : capas) {
            pinta.setAlpha(Math.round(255 * a * k[1]));
            c.drawRect(0, 0, k[0], h, pinta);
            c.drawRect(w - k[0], 0, w, h, pinta);
        }
        pinta.setShader(null);
    }

    // ---------------------------------------------------------------------- de Manos (Fluor)

    /** Entra y sale despacio (cúbica), como Fluor.suave. */
    static float suave(float t) {
        t = Math.max(0, Math.min(1, t));
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    /** La mezcla de dos colores, canal por canal (con la transparencia), como Fluor.mezcla. */
    static int mezcla(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
