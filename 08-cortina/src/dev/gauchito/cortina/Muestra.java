package dev.gauchito.cortina;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.FileOutputStream;

/**
 * Vista previa sin LSPosed: dibuja en una imagen, con el mismo código del módulo (Fondo.dibujar y
 * Mosaicos.argb), cómo quedaría la cortina abierta: el velo neón y una grilla de mosaicos de muestra. Lo de
 * atrás (la app, el velo de fábrica) y la forma de los mosaicos son aproximados; los colores son los reales.
 *
 *   CLASSPATH=cortina.apk app_process /system/bin dev.gauchito.cortina.Muestra salida.png [ancho alto densidad] [letras] [cuadros]
 *
 * Con «color=N» (0–7) arranca en ese lugar del ciclo de colores (si no, 0). Con «cuadros», una tira de seis cuadros a distintos tiempos desde que se abrió (0,4 a 9 s): se ve cómo corre
 * la franja, el brillo y el relevo de los colores (el velo se mueve; los mosaicos no).
 *
 * 15/12: en esta ROM, cargar las letras (Typeface) desde app_process hace que maten el proceso (exit 137, sin
 * importar la memoria) y sin ellas el dibujo de texto aborta. Por eso, sin «letras» al final, los textos van como
 * rayitas del mismo color y tamaño (alcanza para ver los colores).
 */
public final class Muestra {
    private Muestra() {}

    private static int semilla = 0;   // el lugar del ciclo de colores al abrir (siempre el mismo: se comparan los cuadros)
    private static boolean letras;   // con «letras»: textos de verdad (en esta ROM, app_process se muere al cargarlas)

    /** El texto, o (sin letras) una rayita redondeada del color, alto y largo aproximados. */
    private static void texto(Canvas c, Paint p, String s, float x, float y, float tam, Typeface t) {
        if (letras) {
            p.setTypeface(t);
            p.setTextSize(tam);
            c.drawText(s, x, y, p);
            return;
        }
        float alto = tam * 0.62f, largo = s.length() * tam * 0.5f;
        c.drawRoundRect(new RectF(x, y - alto, x + largo, y), alto / 2f, alto / 2f, p);
    }

    public static void main(String[] a) throws Exception {
        String salida = a.length > 0 ? a[0] : "/data/local/tmp/cortina-muestra.png";
        boolean numeros = a.length > 3 && a[1].matches("\\d+");
        int w = numeros ? Integer.parseInt(a[1]) : 1216, h = numeros ? Integer.parseInt(a[2]) : 2688;
        float dp = (numeros ? Integer.parseInt(a[3]) : 460) / 160f;
        boolean cuadros = false;
        for (String x : a) {
            if (x.equals("letras")) letras = true;
            if (x.equals("cuadros")) cuadros = true;
            if (x.startsWith("color=")) semilla = Integer.parseInt(x.substring(6));
        }
        Marquesina.sinLetras = !letras;
        Marquesina.abajoLibre = (48 + Marquesina.SOBRE_EL_PIE_DP) * dp;   // la barra de navegación de 3 botones y el pie
        if (!cuadros) {
            Bitmap b = cortina(w, h, dp, 2400);
            guardar(b, salida);
            System.out.println("vista previa: " + salida + " (" + w + "x" + h + ", a los 2,4 s de abrir)");
            return;
        }
        // Una tira de cuadros a tiempos distintos desde que se abrió: se ve cómo corre la franja y el relevo.
        long[] ts = {400, 1950, 2600, 4950, 7900, 12000};
        float esc = 0.30f;
        int cw = Math.round(w * esc), ch = Math.round(h * esc), sep = 6;
        Bitmap tira = Bitmap.createBitmap(ts.length * (cw + sep) - sep, ch, Bitmap.Config.ARGB_8888);
        Canvas ct = new Canvas(tira);
        Paint filtro = new Paint(Paint.FILTER_BITMAP_FLAG);
        for (int i = 0; i < ts.length; i++) {
            Bitmap b = cortina(w, h, dp, ts[i]);
            ct.drawBitmap(b, null, new RectF(i * (cw + sep), 0, i * (cw + sep) + cw, ch), filtro);
            b.recycle();
        }
        guardar(tira, salida);
        System.out.println("vista previa: " + salida + " (" + ts.length + " cuadros a 0,4 · 1,95 · 2,6 · 4,95 · 7,9 y 12 s de abrir)");
    }

    private static void guardar(Bitmap b, String salida) throws Exception {
        try (FileOutputStream o = new FileOutputStream(salida)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    /** La cortina abierta, {@code t} ms después de abrir (el brillo de abrir pasa a los 300 ms). */
    private static Bitmap cortina(int w, int h, float dp, long t) {
        final long abre = 1_000_000L;   // un reloj cualquiera
        Velo.abrirCon(abre, semilla);
        Marquesina.abrir(null, abre);
        Marquesina.armar(abre);
        Velo.brillar(abre + 300);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Lo de atrás: una app cualquiera, y el velo de fábrica (gris oscuro casi entero).
        p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF2B4C7E, 0xFF5B3A70, 0xFF1F6B5C}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(0xE61C1B1F);
        c.drawRect(0, 0, w, h, p);
        // Lo del módulo: el velo neón, entero (cortina abierta).
        Velo.dibujar(c, w, h, 1f, dp, abre + t, true, 1f);   // con los ajustes rápidos abiertos
        dibujarEncima(c, p, w, h, dp);
        return b;
    }

    /**
     * Lo que va encima del velo, como los ajustes rápidos abiertos de esta ROM (medido en una captura del 16/12,
     * en dp): la hora grande y la fecha, los deslizadores (en el verde lima del sistema), ocho mosaicos en dos
     * columnas con los colores reales del módulo, los puntitos de página, el pie (seguridad, usuarios, ajustes,
     * apagar) y la barra de navegación de tres botones. Las formas son aproximadas; los colores del módulo, reales.
     */
    private static void dibujarEncima(Canvas c, Paint p, int w, int h, float dp) {
        Typeface normal = letras ? Typeface.create("sans-serif", Typeface.NORMAL) : null;
        Typeface negrita = letras ? Typeface.create(normal, 700, false) : null;
        float m = 16 * dp, der = w - m;
        // Encabezado: la hora grande, la fecha; a la derecha la compañía y la batería.
        p.setColor(Colores.BLANCO);
        texto(c, p, "9:52", m, 55 * dp, 40 * dp, normal);
        texto(c, p, "Mié, 16 dic.", m, 74 * dp, 14 * dp, normal);
        texto(c, p, "Antel", der - 40 * dp, 47 * dp, 14 * dp, normal);
        texto(c, p, "54%", der - 26 * dp, 72 * dp, 14 * dp, normal);

        // Deslizadores de brillo y volumen, con su botón al lado (del color del sistema).
        final int LIMA = 0xFFD6E84A;
        float st = 135 * dp, sb = 177 * dp, rr = 21 * dp;
        p.setColor(LIMA);
        c.drawRoundRect(new RectF(17 * dp, st, 137 * dp, sb), rr, rr, p);
        c.drawRoundRect(new RectF(225 * dp, st, 345 * dp, sb), rr, rr, p);
        c.drawRoundRect(new RectF(354 * dp, st, 407 * dp, sb), rr, rr, p);
        p.setColor(Colores.APAGADO2);
        c.drawRoundRect(new RectF(147 * dp, st, 199 * dp, sb), rr, rr, p);

        // Mosaicos: cuatro filas de dos (algunos chicos), como en la captura.
        String[][] mosaicos = {
                {"Ventilador", "", "2", "c"}, {"Wi-Fi", "", "1", "m"},
                {"HOCO E67", "Audio", "2", ""}, {"Datos móviles", "Antel, H+", "2", ""},
                {"Quick Share", "", "1", ""}, {"Modos", "", "1", ""},
                {"Billetera", "Toca para abrir", "1", ""}, {"Modo avión", "", "1", "c"},
        };
        float gap = 8 * dp, tw = (w - 2 * m - gap) / 2f, th = 72 * dp, y0 = 196 * dp, chico = tw * 0.46f;
        for (int i = 0; i < mosaicos.length; i++) {
            float x = m + (i % 2) * (tw + gap), y = y0 + (i / 2) * (th + gap);
            float ancho = mosaicos[i][3].equals("c") ? chico : mosaicos[i][3].equals("m") ? tw * 0.98f : tw;
            int[] k = Mosaicos.argb(Integer.parseInt(mosaicos[i][2]), mosaicos[i][0]);
            RectF t = new RectF(x, y, x + ancho, y + th);
            p.setColor(k[0]);
            c.drawRoundRect(t, 28 * dp, 28 * dp, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * dp);
            p.setColor(k[5]);
            c.drawRoundRect(t, 28 * dp, 28 * dp, p);
            p.setStyle(Paint.Style.FILL);
            float cx = mosaicos[i][3].equals("c") ? x + ancho / 2f : x + 36 * dp, cy = y + th / 2f;
            p.setColor(k[1]);
            c.drawCircle(cx, cy, 20 * dp, p);
            p.setColor(k[4]);   // el ícono: un circulito lleno (es una muestra)
            c.drawCircle(cx, cy, 8 * dp, p);
            if (mosaicos[i][3].equals("c")) continue;
            p.setColor(k[2]);
            texto(c, p, mosaicos[i][0], x + 66 * dp, cy + (mosaicos[i][1].isEmpty() ? 5 : -2) * dp, 15 * dp, negrita);
            if (!mosaicos[i][1].isEmpty()) {
                p.setColor(k[3]);
                texto(c, p, mosaicos[i][1], x + 66 * dp, cy + 17 * dp, 13 * dp, normal);
            }
        }
        // Los puntitos de página y el lápiz.
        p.setColor(0xFFBFC28A);
        c.drawRoundRect(new RectF(w / 2f - 14 * dp, 529 * dp, w / 2f - 2 * dp, 535 * dp), 3 * dp, 3 * dp, p);
        p.setColor(0xFF7A7C66);
        c.drawCircle(w / 2f + 5 * dp, 532 * dp, 3 * dp, p);
        p.setColor(Colores.BLANCO);
        c.drawRect(der - 18 * dp, 526 * dp, der - 4 * dp, 538 * dp, p);

        // El pie: «Este dispositivo está...», usuarios, ajustes y apagar (en lima).
        float pt = 848 * dp, pb = 886 * dp, pr = 19 * dp;
        p.setColor(0xFF1E1E1A);
        c.drawRoundRect(new RectF(m, pt, 263 * dp, pb), pr, pr, p);
        c.drawCircle(291 * dp, (pt + pb) / 2f, pr, p);
        c.drawCircle(340 * dp, (pt + pb) / 2f, pr, p);
        p.setColor(LIMA);
        c.drawCircle(388 * dp, (pt + pb) / 2f, pr, p);
        p.setColor(Colores.BLANCO);
        texto(c, p, "Este dispositivo está...", m + 40 * dp, (pt + pb) / 2f + 5 * dp, 14 * dp, normal);

        // La barra de navegación de tres botones.
        p.setColor(Colores.BLANCO);
        float ny = 914 * dp;
        c.drawCircle(w / 2f, ny, 9 * dp, p);
        c.drawRect(w * 0.79f - 8 * dp, ny - 8 * dp, w * 0.79f + 8 * dp, ny + 8 * dp, p);
        android.graphics.Path tri = new android.graphics.Path();
        tri.moveTo(w * 0.21f - 8 * dp, ny);
        tri.lineTo(w * 0.21f + 7 * dp, ny - 9 * dp);
        tri.lineTo(w * 0.21f + 7 * dp, ny + 9 * dp);
        tri.close();
        c.drawPath(tri, p);
    }
}
