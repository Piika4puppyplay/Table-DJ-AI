package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Un pad du launchpad, façon Pup Pad : carré de couleur avec une patte,
 * qui s'allume quand il joue. Il se déclenche DÈS le toucher (pas au relâché),
 * pour être pile dans le temps. Appui long = réglages du pad.
 */
public class VuePad extends View {
    private int couleur; private String nom = ""; private boolean charge, boucle, joue;
    private Runnable frappe, reglage; private long eclat; private boolean longFait; private float x0, y0;
    private final Paint pFond, pBord, pPatte, pPoint, pNom; private final RectF r = new RectF();
    private final Runnable lanceReglage = () -> { longFait = true; if (reglage != null) reglage.run(); };

    public VuePad(Context c, int couleur) {
        super(c); this.couleur = couleur;
        pFond = Neon.plein(couleur); pBord = Neon.trait(couleur, Neon.dp(c, 1.5f)); pPatte = Neon.plein(couleur);
        pPoint = Neon.plein(Neon.FOND); pNom = Neon.texte(Neon.TEXTE, Neon.dp(c, 9)); pNom.setTextAlign(Paint.Align.CENTER);
    }

    public VuePad frappe(Runnable r) { frappe = r; return this; }
    public VuePad reglage(Runnable r) { reglage = r; return this; }
    public void couleur(int c) { couleur = c; invalidate(); }
    public void etat(String nom, boolean charge, boolean boucle, boolean joue) {
        if (nom == null) nom = "";
        if (!nom.equals(this.nom) || charge != this.charge || boucle != this.boucle || joue != this.joue) {
            this.nom = nom; this.charge = charge; this.boucle = boucle; this.joue = joue; invalidate();
        }
    }

    @Override protected void onMeasure(int w, int h) {
        int s = Neon.dpi(getContext(), 64); setMeasuredDimension(resolveSize(s, w), resolveSize(s, h));
    }

    @Override protected void onDraw(Canvas c) {
        Context x = getContext();
        float m = Neon.dp(x, 4), rr = Neon.dp(x, 12);
        float t = 0; // éclat qui s'éteint après la frappe
        if (Theme.animations()) { long d = SystemClock.uptimeMillis() - eclat; if (d < 260) { t = 1 - d / 260f; postInvalidateOnAnimation(); } }
        boolean allume = joue || t > 0;
        float s = allume && Theme.animations() && t > 0 ? 0.94f + 0.06f * (1 - t) : 1;
        c.save(); c.scale(s, s, getWidth() / 2f, getHeight() / 2f);
        r.set(m, m, getWidth() - m, getHeight() - m);
        if (allume) Neon.halo(c, r, rr, couleur, Neon.dp(x, 3));
        if (joue && Fete.active()) { Neon.halo(c, r, rr, couleur, Neon.dp(x, 2 + 4 * Fete.battement())); postInvalidateOnAnimation(); }
        if (Theme.avance()) {
            pFond.setColor(allume ? couleur : Neon.melange(Neon.FOND, couleur, charge ? 0.22f : 0.10f));
            c.drawRoundRect(r, rr, rr, pFond);
            pBord.setColor(allume ? couleur : Neon.alpha(couleur, charge ? 0.75f : 0.35f));
            if (!charge && !allume) pBord.setPathEffect(new DashPathEffect(new float[]{Neon.dp(x, 4), Neon.dp(x, 3)}, 0)); else pBord.setPathEffect(null);
            c.drawRoundRect(r, rr, rr, pBord);
            pPatte.setColor(allume ? Neon.FOND : Neon.alpha(couleur, charge ? 0.85f : 0.35f));
            float tp = Math.min(r.width(), r.height()) * 0.42f;
            Neon.patte(c, r.centerX(), r.centerY() - (nom.isEmpty() ? 0 : Neon.dp(x, 5)), tp, pPatte);
        } else {
            pFond.setColor(allume ? couleur : Neon.attenue(couleur, charge ? 0.22f : 0.1f)); c.drawRoundRect(r, rr, rr, pFond);
            pBord.setPathEffect(null); pBord.setColor(couleur); c.drawRoundRect(r, rr, rr, pBord);
        }
        if (charge) { pPoint.setColor(allume ? Neon.FOND : couleur); c.drawCircle(r.right - Neon.dp(x, 7), r.top + Neon.dp(x, 7), Neon.dp(x, 2.6f), pPoint); }
        if (!nom.isEmpty()) {
            pNom.setColor(allume ? Neon.FOND : Neon.TEXTE); pNom.setTypeface(Theme.corps());
            String n = (boucle ? "⟲ " : "") + nom;
            while (n.length() > 3 && pNom.measureText(n) > r.width() - Neon.dp(x, 6)) n = n.substring(0, n.length() - 1);
            c.drawText(n, r.centerX(), r.bottom - Neon.dp(x, 7), pNom);
        }
        c.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX(); y0 = e.getY(); longFait = false;
                getParent().requestDisallowInterceptTouchEvent(true); // la grille de pads ne fait pas défiler la page
                eclat = SystemClock.uptimeMillis(); invalidate();
                if (frappe != null) frappe.run();
                postDelayed(lanceReglage, ViewConfiguration.getLongPressTimeout() + 150);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX() - x0, e.getY() - y0) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) removeCallbacks(lanceReglage);
                return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                removeCallbacks(lanceReglage); return true;
        }
        return super.onTouchEvent(e);
    }
}
