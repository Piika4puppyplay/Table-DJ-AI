package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/**
 * Fader (horizontal ou vertical). Toucher ne change rien : il faut faire glisser
 * la poignée dans le sens du fader. Un geste dans l'autre sens fait défiler la page.
 * Un fader vertical se prend par sa poignée. Double appui = valeur par défaut.
 */
public class Curseur extends View implements Geste.Cible {
    public interface Ecouteur { void change(double v); }
    private final boolean vertical; private final double min, max, defaut; private double val, vDepart; private final String nom;
    private final int couleur; private boolean os;
    private Ecouteur ecouteur; private String format = "%.2f"; private final Geste geste;
    private final Paint pRail, pPlein, pPoignee, pTexte, pNuit, pAnneau, pHaloP;
    private final RectF rr = new RectF();

    public Curseur(Context c, String nom, boolean vertical, double min, double max, double defaut, int couleur) {
        super(c); this.nom = nom; this.vertical = vertical; this.min = min; this.max = max; this.defaut = defaut; this.val = defaut; this.couleur = couleur;
        pRail = Neon.trait(Neon.BORD, Neon.dp(c, 6)); pPlein = Neon.trait(couleur, Neon.dp(c, 6));
        pPoignee = Neon.plein(couleur); pTexte = Neon.texte(Neon.GRIS, Neon.dp(c, 9));
        pNuit = Neon.plein(Neon.FOND); pAnneau = Neon.trait(couleur, Neon.dp(c, 2.5f)); pHaloP = Neon.plein(Neon.alpha(couleur, 0.22f));
        geste = new Geste(this, vertical, this);
        setContentDescription(nom);
    }

    public Curseur format(String f) { format = f; return this; }
    public Curseur ecouteur(Ecouteur e) { ecouteur = e; return this; }
    /** Poignée en forme d'os (crossfader). */
    public Curseur os() { os = true; return this; }
    public double valeur() { return val; }
    public void valeur(double v) { val = Math.max(min, Math.min(max, v)); invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        int a = Neon.dpi(getContext(), vertical ? 44 : 160), b = Neon.dpi(getContext(), vertical ? 140 : 44);
        setMeasuredDimension(resolveSize(a, w), resolveSize(b, h));
    }

    private float marge() { return Neon.dp(getContext(), os ? 30 : 16); }
    private float bas() { return getHeight() - marge() - Neon.dp(getContext(), 12); }
    /** Position (px) de la poignée sur le rail. */
    private float posPoignee() {
        double t = (val - min) / (max - min); float m = marge();
        return vertical ? (float) (bas() + (m - bas()) * t) : (float) (m + (getWidth() - 2 * m) * t);
    }

    @Override protected void onDraw(Canvas c) {
        Context x = getContext();
        float w = getWidth(), h = getHeight(), m = marge();
        String txt = nom.isEmpty() ? "" : nom + " " + String.format(format, val);
        boolean av = Theme.avance(), actif = isPressed();
        pRail.setStrokeWidth(Neon.dp(x, av ? 6 : 6)); pPlein.setStrokeWidth(Neon.dp(x, 6));
        float p = posPoignee();
        float ax, ay, bx, by, px, py; // rail et poignée
        if (vertical) { ax = bx = w / 2; ay = bas(); by = m; px = w / 2; py = p; }
        else { ay = by = h / 2 + Neon.dp(x, 5); ax = m; bx = w - m; px = p; py = ay; }
        c.drawLine(ax, ay, bx, by, pRail);
        float sx = ax, sy = ay; // départ du remplissage
        if (min < 0 && max > 0) { float t0 = (float) ((0 - min) / (max - min)); sx = ax + (bx - ax) * t0; sy = ay + (by - ay) * t0; }
        if (!os) {
            if (av) { pPlein.setColor(Neon.alpha(couleur, 0.2f)); pPlein.setStrokeWidth(Neon.dp(x, 12)); c.drawLine(sx, sy, px, py, pPlein); pPlein.setStrokeWidth(Neon.dp(x, 6)); }
            pPlein.setColor(couleur); c.drawLine(sx, sy, px, py, pPlein);
        }
        if (av) {
            float rp = Neon.dp(x, actif ? 15 : 13);
            if (os) {
                c.drawCircle(px, py, rp * 1.5f, pHaloP);
                Neon.os(c, px, py, Neon.dp(x, 48), pPoignee);
            } else {
                c.drawCircle(px, py, rp * 1.35f, pHaloP);
                c.drawCircle(px, py, rp, pNuit); c.drawCircle(px, py, rp, pAnneau);
                Neon.patte(c, px, py + rp * 0.08f, rp * 1.15f, pPoignee);
            }
        } else if (vertical) c.drawRoundRect(px - Neon.dp(x, 14), py - Neon.dp(x, 6), px + Neon.dp(x, 14), py + Neon.dp(x, 6), 8, 8, pPoignee);
        else c.drawRoundRect(px - Neon.dp(x, 6), py - Neon.dp(x, 12), px + Neon.dp(x, 6), py + Neon.dp(x, 12), 8, 8, pPoignee);
        if (!txt.isEmpty()) {
            if (vertical) { pTexte.setTextAlign(Paint.Align.CENTER); c.drawText(txt, w / 2, h - Neon.dp(x, 2), pTexte); }
            else { pTexte.setTextAlign(Paint.Align.LEFT); c.drawText(txt, Neon.dp(x, 10), Neon.dp(x, 10), pTexte); }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) { return geste.toucher(e) || super.onTouchEvent(e); }

    @Override public boolean surPoignee(float x, float y) {
        float p = posPoignee(), z = Neon.dp(getContext(), 26);
        return vertical ? Math.abs(y - p) < z : false;
    }
    @Override public void debut() { vDepart = val; invalidate(); }
    @Override public void deplacement(float dx, float dy) {
        float m = marge(); double t;
        if (vertical) t = -dy / Math.max(1, bas() - m); else t = dx / Math.max(1, getWidth() - 2 * m);
        valeur(vDepart + t * (max - min)); if (ecouteur != null) ecouteur.change(val);
    }
    @Override public void parDefaut() { valeur(defaut); if (ecouteur != null) ecouteur.change(val); }
    @Override public void setPressed(boolean p) { super.setPressed(p); invalidate(); }
}
