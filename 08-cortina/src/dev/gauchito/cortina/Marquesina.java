package dev.gauchito.cortina;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.BatteryManager;

import java.util.Calendar;
import java.util.Locale;

/**
 * La marquesina: la cinta de la cortina vieja de Manos (Cortina.Cinta), en la cortina de Android. Una cinta
 * flúor contra el borde izquierdo (recta ahí, redonda del otro lado), con el texto en negro, negrita
 * condensada itálica, que arranca quieto 0,8 s y después corre a 42 dp/s, esfumándose en diagonal en las
 * dos puntas. El flúor es el de la primera raya de la franja: cambia con el relevo.
 *
 * Dice el día, la frase del día (una por día, como en la pastilla de Manos), la batería y la próxima alarma.
 * Se arma al abrir la cortina (y cada minuto si sigue abierta): mientras corre no lee nada.
 *
 * Va solo con los ajustes rápidos abiertos (con los avisos quedaba atrás de las tarjetas): entra desde el borde
 * izquierdo, aclarándose, a medida que se bajan, y cada vez que entra arranca del principio.
 */
final class Marquesina {
    private Marquesina() {}

    static final float DP_POR_SEG = 42f;
    /** Lo que deja libre abajo, sobre la barra de navegación: el pie de los ajustes rápidos y un poco de aire. */
    static final float SOBRE_EL_PIE_DP = 54f;
    static final long QUIETA_MS = 800;
    private static final String SEPARA = "     •     ";
    // Las frases del día: sale una por día, siempre la misma ese día.
    private static final String[] FRASES = {
            "DESPACITO Y BUENA LETRA",
            "EL QUE MADRUGA, SIEMBRA",
            "SIN APURO PERO SIN PAUSA",
            "HOY SE PUEDE",
            "MATE Y A LABURAR",
            "PASO A PASO SE LLEGA LEJOS",
    };
    private static final String[] DIAS = {"DOMINGO", "LUNES", "MARTES", "MIÉRCOLES", "JUEVES", "VIERNES", "SÁBADO"};
    private static final String[] MESES = {"ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO", "JULIO", "AGOSTO",
            "SETIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"};

    /** Para la vista previa (app_process no puede cargar letras): el texto va como rayitas. */
    static boolean sinLetras = false;
    /** Dónde va: arriba del todo de la cinta, en px (lo pone Fondo según la pantalla; -1: abajo). */
    static float arriba = -1;
    static float abajoLibre = 0;   // lo que ocupa la barra de navegación (si va abajo)

    private static final Paint pinta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint letra = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path forma = new Path();
    private static final RectF r = new RectF();
    private static final float[] radios = new float[8];   // recta a la izquierda, redonda a la derecha
    private static LinearGradient esfumadoHecho;
    private static boolean esfumadoIzq;
    private static float esfumadoTop, esfumadoFin;
    private static Typeface negrita;
    private static String texto = "";
    private static float largo = 0, tamHecho = -1;
    private static long desde = 0, armadoEn = 0;
    private static boolean fuera = false;   // no estaba (ajustes rápidos cerrados): al entrar arranca de nuevo
    private static Context ctx;

    /** Se abrió la cortina: quieta un momento antes de correr. El texto se arma aparte ({@link #armar}). */
    static void abrir(Context c, long ahora) {
        ctx = c;
        desde = ahora;
        fuera = false;
    }

    /**
     * Arma el texto de ahora (la batería y la alarma se preguntan al sistema). Fondo lo llama justo después del
     * cuadro en que se abrió, no adentro del dibujo; abierta, se rearma cada minuto.
     */
    static void armar(long ahora) {
        armadoEn = ahora;
        StringBuilder t = new StringBuilder();
        Calendar cal = Calendar.getInstance();
        t.append(DIAS[cal.get(Calendar.DAY_OF_WEEK) - 1]).append(' ').append(cal.get(Calendar.DAY_OF_MONTH))
                .append(" DE ").append(MESES[cal.get(Calendar.MONTH)]);
        long dia = System.currentTimeMillis() / 86_400_000L;
        t.append(SEPARA).append("FRASE DEL DÍA: ").append(FRASES[(int) (dia % FRASES.length)]);
        String bat = bateria();
        if (bat != null) t.append(SEPARA).append(bat);
        String alarma = alarma();
        if (alarma != null) t.append(SEPARA).append(alarma);
        t.append(SEPARA);
        String nuevo = t.toString();
        if (!nuevo.equals(texto)) {
            texto = nuevo;
            largo = 0;   // se vuelve a medir
        }
    }

    /** La batería, del aviso pegajoso del sistema (sin quedarse escuchando): «BATERÍA 82 %» o «CARGANDO 82 %». */
    private static String bateria() {
        if (ctx == null) return null;
        try {
            Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return null;
            int nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (nivel < 0 || escala <= 0) return null;
            int pct = Math.round(100f * nivel / escala);
            int estado = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean carga = estado == BatteryManager.BATTERY_STATUS_CHARGING || estado == BatteryManager.BATTERY_STATUS_FULL;
            return (carga ? "CARGANDO " : "BATERÍA ") + pct + " %";
        } catch (Throwable t) {
            return null;
        }
    }

    /** La próxima alarma, si es en menos de 24 h: «ALARMA 07:30». */
    private static String alarma() {
        if (ctx == null) return null;
        try {
            AlarmManager am = ctx.getSystemService(AlarmManager.class);
            AlarmManager.AlarmClockInfo a = am == null ? null : am.getNextAlarmClock();
            if (a == null) return null;
            long falta = a.getTriggerTime() - System.currentTimeMillis();
            if (falta < 0 || falta > 24 * 3600_000L) return null;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(a.getTriggerTime());
            return String.format(Locale.ROOT, "ALARMA %02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        } catch (Throwable t) {
            return null;
        }
    }

    /** El alto de la cinta. */
    static float alto(float dp) { return 28 * dp; }

    /**
     * Pinta la cinta y el texto que corre. {@code color}: el flúor de la cinta (cambia con el relevo);
     * {@code entra}: cuánto entró (0: no está, 1: entera en su lugar).
     */
    static void dibujar(Canvas c, int w, int h, float a, float dp, long ahora, int color, float entra) {
        if (!(entra > 0.003f)) {
            fuera = true;
            return;
        }
        if (fuera) {   // recién entra: quieta un momento, desde el principio
            desde = ahora;
            fuera = false;
        }
        if (ahora - armadoEn > 60_000 && armadoEn != 0) armar(ahora);   // abierta hace rato: batería y alarma al día
        float hh = alto(dp);
        float top = arriba >= 0 ? arriba : h - abajoLibre - hh;
        float bot = top + hh, fin = w - 12 * dp, inc = hh * Velo.INC;
        int alfa = Math.round(255 * a * Math.min(1f, entra));
        int guardado = c.save();
        try {
            c.translate(-(1 - Math.min(1f, entra)) * 0.35f * fin, 0);   // sale de atrás del borde izquierdo
            // la cinta: recta contra el borde, redonda del otro lado
            r.set(0, top, fin, bot);
            radios[2] = radios[3] = radios[4] = radios[5] = hh / 2;
            forma.reset();
            forma.addRoundRect(r, radios, Path.Direction.CW);
            pinta.setShader(null);
            pinta.setColor(color);
            pinta.setAlpha(alfa);
            c.drawPath(forma, pinta);
            // el texto: en una zona cortada en diagonal, que se esfuma en las dos puntas
            float x0 = 14 * dp, x1 = fin - hh * 0.55f;
            float tam = hh * 0.52f;
            if (!sinLetras) {
                if (negrita == null) negrita = Typeface.create(Typeface.create("sans-serif-condensed", Typeface.NORMAL), 800, true);
                letra.setTypeface(negrita);
            }
            letra.setTextSize(tam);
            if (largo == 0 || tam != tamHecho) {
                largo = sinLetras ? texto.length() * tam * 0.5f : letra.measureText(texto);
                tamHecho = tam;
            }
            if (largo <= 0) return;
            float corrido = (float) ((Math.max(0, ahora - desde - QUIETA_MS) / 1000.0 * DP_POR_SEG * dp) % largo);
            forma.reset();
            forma.moveTo(x0 + inc, top);
            forma.lineTo(x1 + inc, top);
            forma.lineTo(x1, bot);
            forma.lineTo(x0, bot);
            forma.close();
            c.clipPath(forma);
            float fade = 26 * dp;
            boolean izq = corrido > 0;
            if (esfumadoHecho == null || izq != esfumadoIzq || top != esfumadoTop || x1 != esfumadoFin) {
                esfumadoHecho = esfumado(x0, x1 - x0, top, hh, fade, Colores.NEGRO, izq);
                esfumadoIzq = izq;
                esfumadoTop = top;
                esfumadoFin = x1;
            }
            letra.setShader(esfumadoHecho);
            letra.setAlpha(alfa);
            float base = 0;
            if (!sinLetras) {   // (sin letras no se puede ni preguntar la medida: app_process se cae)
                Paint.FontMetrics fm = letra.getFontMetrics();
                base = (top + bot) / 2f - (fm.ascent + fm.descent) / 2f;
            }
            for (float x = x0 - corrido; x < x1 + inc; x += largo) {
                if (sinLetras) rayitas(c, x, top, hh, tam);
                else c.drawText(texto, x, base, letra);
            }
        } finally {
            letra.setShader(null);
            c.restoreToCount(guardado);
        }
    }

    /**
     * El esfumado de Manos (Cortina.esfumado): un solo degradé a lo largo de la diagonal, así las dos puntas
     * se esfuman paralelas al corte. La de la izquierda solo cuando el texto ya corre.
     */
    private static LinearGradient esfumado(float x0, float ancho, float top, float alto, float fade, int color, boolean izq) {
        float n2 = 1 + Velo.INC * Velo.INC;
        float s = ancho / n2;
        float f = Math.min(0.45f, fade / Math.max(1, ancho));
        int nada = color & 0x00FFFFFF;
        float y = top + alto;
        return new LinearGradient(x0, y, x0 + s, y + Velo.INC * s,
                new int[]{izq ? nada : color, color, color, nada}, new float[]{0, f, 1 - f, 1}, Shader.TileMode.CLAMP);
    }

    /** Sin letras (vista previa): cada palabra, una rayita redondeada del alto de las mayúsculas. */
    private static void rayitas(Canvas c, float x, float top, float hh, float tam) {
        float alto = tam * 0.62f, y1 = top + (hh + alto) / 2f;
        int i = 0, n = texto.length();
        while (i < n) {
            while (i < n && texto.charAt(i) == ' ') i++;
            int j = i;
            while (j < n && texto.charAt(j) != ' ') j++;
            if (j > i) {
                float l = x + i * tam * 0.5f, rr = x + j * tam * 0.5f;
                c.drawRoundRect(l, y1 - alto, rr, y1, alto / 2f, alto / 2f, letra);
            }
            i = j;
        }
    }
}
