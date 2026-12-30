package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;

/** Les couleurs et pinceaux du thème néon (le même esprit que Pup Countdown). */
public final class Neon {
    public static final int FOND = Color.rgb(8, 8, 14), PANNEAU = Color.rgb(18, 18, 30), BORD = Color.rgb(40, 40, 64);
    public static final int CYAN = Color.rgb(0x2B, 0xF0, 0xFF), ROSE = Color.rgb(0xFF, 0x2B, 0xD6), VERT = Color.rgb(0x6B, 0xFF, 0x8E);
    public static final int JAUNE = Color.rgb(0xFF, 0xE4, 0x5C), VIOLET = Color.rgb(0x9B, 0x5C, 0xFF), ROUGE = Color.rgb(0xFF, 0x44, 0x55);
    public static final int TEXTE = Color.rgb(230, 230, 245), GRIS = Color.rgb(120, 120, 150);
    /** Couleur propre à chaque platine. */
    public static final int[] PLATINES = {CYAN, ROSE, VERT, JAUNE};

    private Neon() { }

    public static float dp(Context c, float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }
    public static int dpi(Context c, float v) { return Math.round(dp(c, v)); }

    public static Paint trait(int couleur, float epaisseur) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setColor(couleur); p.setStrokeWidth(epaisseur); p.setStrokeCap(Paint.Cap.ROUND); return p;
    }
    public static Paint plein(int couleur) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(couleur); return p; }
    public static Paint texte(int couleur, float taille) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(couleur); p.setTextSize(taille); p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)); return p;
    }
    public static int attenue(int c, float f) { return Color.argb(Color.alpha(c), (int) (Color.red(c) * f), (int) (Color.green(c) * f), (int) (Color.blue(c) * f)); }
}
