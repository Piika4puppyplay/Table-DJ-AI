package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Bouton rotatif néon : glisser vers le haut ou le bas ; double toucher = valeur par défaut. */
public class Potard extends View {
    public interface Ecouteur { void change(double v); }
    private final String nom; private final double min, max, defaut; private double val; private final int couleur;
    private Ecouteur ecouteur; private float yDepart; private double vDepart; private long dernierToucher;
    private final Paint pFond, pArc, pTexte, pNom; private String format = "%.0f";
    private final RectF r = new RectF();

    public Potard(Context c, String nom, double min, double max, double defaut, int couleur) {
        super(c); this.nom = nom; this.min = min; this.max = max; this.defaut = defaut; this.val = defaut; this.couleur = couleur;
        pFond = Neon.trait(Neon.BORD, Neon.dp(c, 4)); pArc = Neon.trait(couleur, Neon.dp(c, 4));
        pTexte = Neon.texte(Neon.TEXTE, Neon.dp(c, 10)); pTexte.setTextAlign(Paint.Align.CENTER);
        pNom = Neon.texte(Neon.GRIS, Neon.dp(c, 9)); pNom.setTextAlign(Paint.Align.CENTER);
        setMinimumWidth(Neon.dpi(c, 52)); setMinimumHeight(Neon.dpi(c, 60));
        setContentDescription(nom);
    }

    public Potard format(String f) { format = f; return this; }
    public Potard ecouteur(Ecouteur e) { ecouteur = e; return this; }
    public double valeur() { return val; }
    public void valeur(double v) { val = Math.max(min, Math.min(max, v)); invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(resolveSize(Neon.dpi(getContext(), 56), w), resolveSize(Neon.dpi(getContext(), 64), h)); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rayon = Math.min(w, h - Neon.dp(getContext(), 14)) / 2 - Neon.dp(getContext(), 5);
        float cx = w / 2, cy = rayon + Neon.dp(getContext(), 4);
        r.set(cx - rayon, cy - rayon, cx + rayon, cy + rayon);
        c.drawArc(r, 135, 270, false, pFond);
        double t = (val - min) / (max - min);
        if (min < 0 && max > 0) { // bipolaire : l'arc part du centre
            double t0 = (0 - min) / (max - min);
            float a0 = (float) (135 + 270 * t0), a1 = (float) (135 + 270 * t);
            c.drawArc(r, Math.min(a0, a1), Math.abs(a1 - a0), false, pArc);
        } else c.drawArc(r, 135, (float) (270 * t), false, pArc);
        double ang = Math.toRadians(135 + 270 * t);
        c.drawLine(cx, cy, (float) (cx + Math.cos(ang) * rayon * 0.7), (float) (cy + Math.sin(ang) * rayon * 0.7), pArc);
        c.drawText(String.format(format, val), cx, cy + Neon.dp(getContext(), 4), pTexte);
        c.drawText(nom, cx, h - Neon.dp(getContext(), 3), pNom);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                long now = System.currentTimeMillis();
                if (now - dernierToucher < 300) { valeur(defaut); if (ecouteur != null) ecouteur.change(val); }
                dernierToucher = now; yDepart = e.getY(); vDepart = val; return true;
            case MotionEvent.ACTION_MOVE:
                double d = (yDepart - e.getY()) / Neon.dp(getContext(), 150) * (max - min);
                valeur(vDepart + d); if (ecouteur != null) ecouteur.change(val); return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false); return true;
        }
        return super.onTouchEvent(e);
    }
}
