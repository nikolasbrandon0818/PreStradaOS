package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Identidad propia del tema Kia (no se parece a Cobalto): tarjetas rectas con esquinas cortadas en diagonal, una línea
 * de luz que recorre los bordes (cambia a ámbar o rojo si pasas el límite de velocidad), la entrada al arrancar (los
 * bordes se dibujan uno a uno) y un ecualizador animado en la música.
 */
final class Kia {
    private Kia() { }

    static final int ICE = 0xFF8DBBFF, AMBER = 0xFFFFB84D, DANGER = 0xFFFF5A5F;
    static final int TL = 1, TR = 2, BR = 4, BL = 8;

    /** Interruptor de Ajustes («Luz del borde»). */
    static boolean lightOn = true;
    /** Límite de velocidad en km/h (0 = sin límite). */
    static float limitKmh;

    private static int cur = ICE, target = ICE;
    private static boolean playing, introDone, running;
    private static long introAt;
    private static final long INTRO_MS = 2600;
    private static final List<Card> cards = new ArrayList<Card>();
    private static final List<Eq> eqs = new ArrayList<Eq>();
    private static final Handler H = new Handler(Looper.getMainLooper());

    private static final Runnable TICK = new Runnable() {
        public void run() {
            running = false;
            if (cards.isEmpty() && eqs.isEmpty()) return;
            long now = SystemClock.uptimeMillis();
            if (!introDone && introAt != 0 && now - introAt > INTRO_MS) introDone = true;
            cur = mix(cur, target, 0.12f);
            if (lightOn || !introDone) for (int i = 0; i < cards.size(); i++) cards.get(i).invalidateSelf();
            if (playing) for (int i = 0; i < eqs.size(); i++) eqs.get(i).invalidate();
            if (lightOn || playing || !introDone) { running = true; H.postDelayed(TICK, 33); }
        }
    };

    /** Al volver a armar la pantalla se sueltan las tarjetas anteriores. */
    static void reset() { cards.clear(); eqs.clear(); }

    static void start() {
        if (running || (cards.isEmpty() && eqs.isEmpty())) return;
        running = true;
        H.removeCallbacks(TICK);
        H.post(TICK);
    }

    static void stop() { running = false; H.removeCallbacks(TICK); }

    /** ¿Se está haciendo la entrada del arranque? */
    static boolean intro() {
        if (introDone || !lightOn) return false;
        if (introAt != 0 && SystemClock.uptimeMillis() - introAt > INTRO_MS) { introDone = true; return false; }
        return true;
    }

    /** Milisegundos que faltan para que la entrada llegue a un momento dado. */
    static long introWait(long afterMs) {
        if (!intro()) return 0;
        return Math.max(0, introAt + afterMs - SystemClock.uptimeMillis());
    }

    static void setPlaying(boolean on) {
        if (playing == on) return;
        playing = on;
        for (int i = 0; i < eqs.size(); i++) eqs.get(i).postInvalidate();
        if (on) start();
    }

    /** Con cada dato del GPS: azul normal, ámbar al pasar el límite y rojo si lo pasas por más de un 10 %. */
    static void setSpeed(float kmh) {
        int t = ICE;
        if (limitKmh > 0) {
            if (kmh > limitKmh * 1.10f) t = DANGER;
            else if (kmh > limitKmh) t = AMBER;
        }
        target = t;
    }

    private static int mix(int a, int b, float k) {
        if (a == b) return a;
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int x = (a >>> sh) & 255, y = (b >>> sh) & 255;
            int v = Math.round(x + (y - x) * k);
            if (v == x && y != x) v = x + (y > x ? 1 : -1);
            r |= (v & 255) << sh;
        }
        return r;
    }

    static int color() { return cur; }

    /** Fondo de tarjeta: cristal negro con reflejo, esquinas cortadas y la línea de luz. */
    static final class Card extends Drawable {
        private final float cut, stroke;
        private final int cuts, delay;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), shine = new Paint(Paint.ANTI_ALIAS_FLAG),
            edge = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path(), seg = new Path();
        private PathMeasure pm;
        private float len;

        Card(float cut, float stroke, int cuts, int delay) {
            this.cut = cut;
            this.stroke = Math.max(1f, stroke);
            this.cuts = cuts;
            this.delay = delay;
            if (Kia.introAt == 0) Kia.introAt = SystemClock.uptimeMillis();
            for (Paint p : new Paint[]{edge, glow, core}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
            }
            edge.setStrokeWidth(this.stroke);
            edge.setColor(0x33FFFFFF);
            glow.setStrokeWidth(this.stroke * 5f);
            core.setStrokeWidth(this.stroke * 2f);
            Kia.cards.add(this);
        }

        @Override protected void onBoundsChange(android.graphics.Rect b) {
            float e = stroke * 2, l = b.left + e, t = b.top + e, r = b.right - e, bt = b.bottom - e, c = cut;
            path.rewind();
            if ((cuts & TL) != 0) path.moveTo(l + c, t); else path.moveTo(l, t);
            if ((cuts & TR) != 0) { path.lineTo(r - c, t); path.lineTo(r, t + c); } else path.lineTo(r, t);
            if ((cuts & BR) != 0) { path.lineTo(r, bt - c); path.lineTo(r - c, bt); } else path.lineTo(r, bt);
            if ((cuts & BL) != 0) { path.lineTo(l + c, bt); path.lineTo(l, bt - c); } else path.lineTo(l, bt);
            if ((cuts & TL) != 0) path.lineTo(l, t + c);
            path.close();
            pm = new PathMeasure(path, true);
            len = Math.max(1f, pm.getLength());
            fill.setShader(new LinearGradient(l, t, l + (r - l) * 0.35f, bt, Cobalto.glassTop(false), Cobalto.glassBottom(false), Shader.TileMode.CLAMP));
            shine.setShader(new LinearGradient(l, t, l + (r - l) * 0.55f, t + (bt - t) * 0.55f,
                new int[]{0x2EFFFFFF, 0x0FFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) {
            if (pm == null) return;
            long now = SystemClock.uptimeMillis();
            float ip = 1f;
            if (intro()) {
                ip = Math.max(0f, Math.min(1f, (now - Kia.introAt - delay) / 900f));
                ip = 1f - (1f - ip) * (1f - ip);   // sale rápido y frena al llegar
            }
            if (ip <= 0f) return;
            int a = Math.round(255 * ip);
            fill.setAlpha(a);
            shine.setAlpha(a);
            c.drawPath(path, fill);
            c.drawPath(path, shine);
            edge.setAlpha(Math.round(0x33 * ip));
            c.drawPath(path, edge);
            if (!lightOn) return;
            int col = cur;
            seg.rewind();
            if (ip < 1f) {
                // entrada: el borde se va dibujando desde la esquina de arriba
                pm.getSegment(0, len * ip, seg, true);
            } else {
                float dash = len * 0.14f, head = ((now + delay * 7L) % 7000L) / 7000f * len;
                float tail = head - dash;
                if (tail >= 0) pm.getSegment(tail, head, seg, true);
                else { pm.getSegment(len + tail, len, seg, true); pm.getSegment(0, head, seg, true); }
            }
            glow.setColor(col);
            glow.setAlpha(0x3A);
            c.drawPath(seg, glow);
            core.setColor(col);
            core.setAlpha(0xFF);
            c.drawPath(seg, core);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Ecualizador pequeño: las barras suben y bajan mientras suena la música (animación, no lee el audio). */
    static final class Eq extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final float[] SPEED = {1.9f, 2.6f, 1.4f, 3.1f, 2.2f};
        private static final float[] SHIFT = {0f, 1.7f, 3.1f, 0.8f, 2.4f};

        Eq(Context c) {
            super(c);
            Kia.eqs.add(this);
        }

        @Override protected void onDraw(Canvas c) {
            int n = SPEED.length, w = getWidth(), h = getHeight();
            float gap = w / (n * 2f - 1f), bw = gap;
            float t = SystemClock.uptimeMillis() / 400f;
            p.setColor(cur);
            for (int i = 0; i < n; i++) {
                float k = playing ? 0.30f + 0.70f * (0.5f + 0.5f * (float) Math.sin(t * SPEED[i] + SHIFT[i])) : 0.16f;
                float bh = Math.max(bw, h * k);
                float x = i * gap * 2f;
                c.drawRect(x, h - bh, x + bw, h, p);
            }
        }
    }
}
