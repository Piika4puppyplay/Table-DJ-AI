package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/**
 * Bouton rotatif. On le tourne en glissant le doigt SUR LE CÔTÉ (droite = plus) :
 * glisser vers le haut ou le bas fait défiler la page sans rien changer.
 * Double appui = valeur par défaut.
 */
public class Potard extends View implements Geste.Cible {
    public interface Ecouteur { void change(double v); }
    private final String nom; private final double min, max, defaut; private double val, vDepart; private final int couleur;
    private Ecouteur ecouteur; private final Geste geste;
    private final Paint pFond, pArc, pTexte, pNom, pCorps, pBord, pPatte;
    private String format = "%.0f";
    private final RectF r = new RectF();
    private RadialGradient degrade; private float degradeRayon;

    public Potard(Context c, String nom, double min, double max, double defaut, int couleur) {
        super(c); this.nom = nom; this.min = min; this.max = max; this.defaut = defaut; this.val = defaut; this.couleur = couleur;
        pFond = Neon.trait(Neon.BORD, Neon.dp(c, 4)); pArc = Neon.trait(couleur, Neon.dp(c, 4));
        pTexte = Neon.chiffres(Neon.TEXTE, Neon.dp(c, 10)); pTexte.setTextAlign(Paint.Align.CENTER);
        pNom = Neon.texte(Neon.GRIS, Neon.dp(c, 9)); pNom.setTextAlign(Paint.Align.CENTER);
        pCorps = new Paint(Paint.ANTI_ALIAS_FLAG); pBord = Neon.trait(Neon.alpha(couleur, 0.55f), Neon.dp(c, 1.2f));
        pPatte = Neon.plein(couleur);
        geste = new Geste(this, false, this);
        setMinimumWidth(Neon.dpi(c, 52)); setMinimumHeight(Neon.dpi(c, 60));
        setContentDescription(nom);
    }

    public Potard format(String f) { format = f; return this; }
    public Potard ecouteur(Ecouteur e) { ecouteur = e; return this; }
    public double valeur() { return val; }
    public void valeur(double v) { val = Math.max(min, Math.min(max, v)); invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(resolveSize(Neon.dpi(getContext(), 60), w), resolveSize(Neon.dpi(getContext(), 70), h)); }

    @Override protected void onDraw(Canvas c) {
        Context x = getContext();
        float w = getWidth(), h = getHeight(), rayon = Math.min(w, h - Neon.dp(x, 14)) / 2 - Neon.dp(x, 5);
        float cx = w / 2, cy = rayon + Neon.dp(x, 4);
        r.set(cx - rayon, cy - rayon, cx + rayon, cy + rayon);
        double t = (val - min) / (max - min);
        float aDebut, aLong;
        if (min < 0 && max > 0) { // bipolaire : l'arc part du centre
            double t0 = (0 - min) / (max - min);
            float a0 = (float) (135 + 270 * t0), a1 = (float) (135 + 270 * t);
            aDebut = Math.min(a0, a1); aLong = Math.abs(a1 - a0);
        } else { aDebut = 135; aLong = (float) (270 * t); }
        double ang = Math.toRadians(135 + 270 * t);
        boolean actif = isPressed();

        if (Theme.avance()) {
            // Piste et arc de valeur, avec halo.
            c.drawArc(r, 135, 270, false, pFond);
            if (aLong > 0.5f) {
                pArc.setStrokeWidth(Neon.dp(x, actif ? 12 : 9)); pArc.setColor(Neon.alpha(couleur, 0.18f)); c.drawArc(r, aDebut, aLong, false, pArc);
                pArc.setStrokeWidth(Neon.dp(x, 4)); pArc.setColor(couleur); c.drawArc(r, aDebut, aLong, false, pArc);
            }
            // Corps en relief : dégradé clair en haut, sombre en bas.
            float rc = rayon * 0.72f;
            if (degrade == null || degradeRayon != rc) {
                degrade = new RadialGradient(cx - rc * 0.3f, cy - rc * 0.45f, rc * 1.6f, new int[]{Neon.melange(Neon.PANNEAU2, Neon.TEXTE, 0.18f), Neon.PANNEAU2, Neon.FOND}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP);
                degradeRayon = rc;
            }
            pCorps.setShader(degrade); c.drawCircle(cx, cy, rc, pCorps);
            c.drawCircle(cx, cy, rc, pBord);
            // Repère : une patte au bord du corps.
            float px = (float) (cx + Math.cos(ang) * rc * 0.62f), py = (float) (cy + Math.sin(ang) * rc * 0.62f);
            Neon.patte(c, px, py, rc * 0.62f, pPatte);
            c.drawText(String.format(format, val), cx, h - Neon.dp(x, 14), pTexte);
        } else {
            c.drawArc(r, 135, 270, false, pFond);
            pArc.setStrokeWidth(Neon.dp(x, 4)); pArc.setColor(couleur);
            if (aLong > 0) c.drawArc(r, aDebut, aLong, false, pArc);
            c.drawLine(cx, cy, (float) (cx + Math.cos(ang) * rayon * 0.7), (float) (cy + Math.sin(ang) * rayon * 0.7), pArc);
            c.drawText(String.format(format, val), cx, cy + Neon.dp(x, 4), pTexte);
        }
        c.drawText(nom, cx, h - Neon.dp(x, 3), pNom);
    }

    @Override public boolean onTouchEvent(MotionEvent e) { return geste.toucher(e) || super.onTouchEvent(e); }

    @Override public void debut() { vDepart = val; invalidate(); }
    @Override public void deplacement(float dx, float dy) {
        valeur(vDepart + dx / Neon.dp(getContext(), 180) * (max - min));
        if (ecouteur != null) ecouteur.change(val);
    }
    @Override public void parDefaut() { valeur(defaut); if (ecouteur != null) ecouteur.change(val); }
    @Override public void setPressed(boolean p) { super.setPressed(p); invalidate(); }
}
