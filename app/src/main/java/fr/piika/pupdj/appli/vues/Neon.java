package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;

/** Les couleurs et pinceaux du thème néon (le même esprit que Pup Countdown). */
public final class Neon {
    // Palette PUP MIX (la table de Pup Countdown) : nuit violette, néons rose, cyan, violet, ambre.
    public static final int FOND = Color.rgb(0x0B, 0x06, 0x14), PANNEAU = Color.rgb(0x1B, 0x0F, 0x2E), PANNEAU2 = Color.rgb(0x26, 0x15, 0x40), BORD = Color.rgb(0x3B, 0x25, 0x60);
    public static final int CYAN = Color.rgb(0x29, 0xE6, 0xFF), ROSE = Color.rgb(0xFF, 0x3F, 0xA4), VERT = Color.rgb(0x3D, 0xFF, 0xB0);
    public static final int JAUNE = Color.rgb(0xFF, 0xB6, 0x27), VIOLET = Color.rgb(0x9B, 0x5C, 0xFF), ROUGE = Color.rgb(0xFF, 0x4D, 0x5E);
    public static final int TEXTE = Color.rgb(0xF6, 0xEE, 0xFE), GRIS = Color.rgb(0xB9, 0xA6, 0xD6), ETEINT = Color.rgb(0x6A, 0x5A, 0x86);
    /** Couleur propre à chaque platine (A rose, B cyan, C ambre, D vert). */
    public static final int[] PLATINES = {ROSE, CYAN, JAUNE, VERT};

    private Neon() { }

    public static float dp(Context c, float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }
    public static int dpi(Context c, float v) { return Math.round(dp(c, v)); }

    public static Paint trait(int couleur, float epaisseur) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setColor(couleur); p.setStrokeWidth(epaisseur); p.setStrokeCap(Paint.Cap.ROUND); return p;
    }
    public static Paint plein(int couleur) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(couleur); return p; }
    public static Paint texte(int couleur, float taille) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(couleur); p.setTextSize(taille); p.setTypeface(Theme.corps()); return p;
    }
    public static Paint chiffres(int couleur, float taille) { Paint p = texte(couleur, taille); p.setTypeface(Theme.chiffres()); return p; }
    /** Même couleur, autre opacité (0..1). */
    public static int alpha(int c, float a) { return Color.argb(Math.round(255 * a), Color.red(c), Color.green(c), Color.blue(c)); }
    /** Mélange de deux couleurs (t = 0 : a, t = 1 : b). */
    public static int melange(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private static final Paint pHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Halo néon sans flou coûteux : quelques traits larges et transparents (thème avancé seulement). */
    public static void halo(Canvas c, android.graphics.RectF r, float rayon, int couleur, float largeur) {
        if (!Theme.avance()) return;
        pHalo.setStyle(Paint.Style.STROKE);
        for (int i = 3; i >= 1; i--) { pHalo.setStrokeWidth(largeur * i); pHalo.setColor(alpha(couleur, 0.10f)); c.drawRoundRect(r, rayon, rayon, pHalo); }
    }

    /** Patte de chien (le motif PuppyPlay) centrée en (cx, cy), de largeur t. */
    public static void patte(Canvas c, float cx, float cy, float t, Paint p) {
        float u = t / 24f;
        c.drawOval(cx - 5.2f * u, cy - 1.5f * u, cx + 5.2f * u, cy + 7.5f * u, p);
        float[][] doigts = {{-6.6f, -3.6f, -20}, {-2.4f, -7.6f, -8}, {2.4f, -7.6f, 8}, {6.6f, -3.6f, 20}};
        for (float[] d : doigts) {
            c.save(); c.rotate(d[2], cx + d[0] * u, cy + d[1] * u);
            c.drawOval(cx + (d[0] - 2.2f) * u, cy + (d[1] - 2.8f) * u, cx + (d[0] + 2.2f) * u, cy + (d[1] + 2.8f) * u, p);
            c.restore();
        }
    }

    /** Os (poignée du crossfader) centré en (cx, cy), de longueur l. */
    public static void os(Canvas c, float cx, float cy, float l, Paint p) {
        float h = l * 0.22f, r = l * 0.17f;
        c.drawRoundRect(cx - l / 2 + r, cy - h / 2, cx + l / 2 - r, cy + h / 2, h / 2, h / 2, p);
        for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2)
            c.drawCircle(cx + sx * (l / 2 - r), cy + sy * r * 0.75f, r, p);
    }

    public static int attenue(int c, float f) { return Color.argb(Color.alpha(c), (int) (Color.red(c) * f), (int) (Color.green(c) * f), (int) (Color.blue(c) * f)); }
}
