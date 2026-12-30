package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Fader néon (horizontal ou vertical). Double toucher = valeur par défaut. */
public class Curseur extends View {
    public interface Ecouteur { void change(double v); }
    private final boolean vertical; private final double min, max, defaut; private double val; private final String nom;
    private Ecouteur ecouteur; private long dernierToucher; private String format = "%.2f";
    private final Paint pRail, pPlein, pPoignee, pTexte;

    public Curseur(Context c, String nom, boolean vertical, double min, double max, double defaut, int couleur) {
        super(c); this.nom = nom; this.vertical = vertical; this.min = min; this.max = max; this.defaut = defaut; this.val = defaut;
        pRail = Neon.trait(Neon.BORD, Neon.dp(c, 6)); pPlein = Neon.trait(couleur, Neon.dp(c, 6));
        pPoignee = Neon.plein(couleur); pTexte = Neon.texte(Neon.GRIS, Neon.dp(c, 9));
        setContentDescription(nom);
    }

    public Curseur format(String f) { format = f; return this; }
    public Curseur ecouteur(Ecouteur e) { ecouteur = e; return this; }
    public double valeur() { return val; }
    public void valeur(double v) { val = Math.max(min, Math.min(max, v)); invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        int a = Neon.dpi(getContext(), vertical ? 44 : 160), b = Neon.dpi(getContext(), vertical ? 140 : 40);
        setMeasuredDimension(resolveSize(a, w), resolveSize(b, h));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), m = Neon.dp(getContext(), 10);
        double t = (val - min) / (max - min);
        String txt = nom + " " + String.format(format, val);
        if (vertical) {
            float x = w / 2, y0 = h - m - Neon.dp(getContext(), 12), y1 = m, y = (float) (y0 + (y1 - y0) * t);
            c.drawLine(x, y0, x, y1, pRail); c.drawLine(x, y0, x, y, pPlein);
            c.drawRoundRect(x - Neon.dp(getContext(), 14), y - Neon.dp(getContext(), 6), x + Neon.dp(getContext(), 14), y + Neon.dp(getContext(), 6), 8, 8, pPoignee);
            pTexte.setTextAlign(Paint.Align.CENTER); c.drawText(txt, x, h - Neon.dp(getContext(), 2), pTexte);
        } else {
            float y = h / 2 + Neon.dp(getContext(), 4), x0 = m, x1 = w - m, x = (float) (x0 + (x1 - x0) * t);
            c.drawLine(x0, y, x1, y, pRail);
            if (min < 0 && max > 0) { float xc = (float) (x0 + (x1 - x0) * ((0 - min) / (max - min))); c.drawLine(xc, y, x, y, pPlein); }
            else c.drawLine(x0, y, x, y, pPlein);
            c.drawRoundRect(x - Neon.dp(getContext(), 6), y - Neon.dp(getContext(), 12), x + Neon.dp(getContext(), 6), y + Neon.dp(getContext(), 12), 8, 8, pPoignee);
            pTexte.setTextAlign(Paint.Align.LEFT); c.drawText(txt, x0, Neon.dp(getContext(), 10), pTexte);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            long now = System.currentTimeMillis();
            if (now - dernierToucher < 300) { valeur(defaut); if (ecouteur != null) ecouteur.change(val); dernierToucher = now; return true; }
            dernierToucher = now;
        }
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
            float m = Neon.dp(getContext(), 10); double t;
            if (vertical) { float y0 = getHeight() - m - Neon.dp(getContext(), 12); t = (y0 - e.getY()) / (y0 - m); }
            else t = (e.getX() - m) / (getWidth() - 2 * m);
            valeur(min + Math.max(0, Math.min(1, t)) * (max - min)); if (ecouteur != null) ecouteur.change(val); return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { getParent().requestDisallowInterceptTouchEvent(false); return true; }
        return super.onTouchEvent(e);
    }
}
