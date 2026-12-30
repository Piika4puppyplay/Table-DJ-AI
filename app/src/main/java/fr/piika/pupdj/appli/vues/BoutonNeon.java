package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Bouton néon : contour lumineux, plein quand il est allumé. Grisé = désactivé (avec raison au toucher). */
public class BoutonNeon extends View {
    private String texte; private int couleur; private boolean allume; private boolean appuye;
    private final Paint pBord, pFond, pTexte; private final RectF r = new RectF();
    private Runnable action, actionLongue; private String raisonGrise;
    private final Runnable lanceLongue = () -> { if (actionLongue != null) { appuye = false; invalidate(); actionLongue.run(); actionLongue2 = true; } };
    private boolean actionLongue2;

    public BoutonNeon(Context c, String texte, int couleur) {
        super(c); this.texte = texte; this.couleur = couleur;
        pBord = Neon.trait(couleur, Neon.dp(c, 1.6f)); pFond = Neon.plein(couleur);
        pTexte = Neon.texte(couleur, Neon.dp(c, 12)); pTexte.setTextAlign(Paint.Align.CENTER);
        setContentDescription(texte);
    }

    public BoutonNeon action(Runnable a) { action = a; return this; }
    public BoutonNeon actionLongue(Runnable a) { actionLongue = a; return this; }
    public void texte(String t) { if (!t.equals(texte)) { texte = t; setContentDescription(t); invalidate(); } }
    public void couleur(int c) { couleur = c; pBord.setColor(c); pFond.setColor(c); invalidate(); }
    public void allume(boolean a) { if (a != allume) { allume = a; invalidate(); } }
    public boolean allume() { return allume; }
    /** null = actif ; sinon le bouton est grisé et la raison s'affiche au toucher. */
    public void grise(String raison) { raisonGrise = raison; invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        int lw = (int) (pTexte.measureText(texte) + Neon.dp(getContext(), 20));
        setMeasuredDimension(resolveSize(Math.max(lw, Neon.dpi(getContext(), 40)), w), resolveSize(Neon.dpi(getContext(), 36), h));
    }

    @Override protected void onDraw(Canvas c) {
        float m = Neon.dp(getContext(), 2.5f); r.set(m, m, getWidth() - m, getHeight() - m);
        float rr = Neon.dp(getContext(), 8);
        int col = raisonGrise != null ? Neon.GRIS : couleur;
        pBord.setColor(col); pFond.setColor(allume || appuye ? col : Neon.attenue(col, 0.12f));
        c.drawRoundRect(r, rr, rr, pFond); c.drawRoundRect(r, rr, rr, pBord);
        pTexte.setColor(allume || appuye ? Neon.FOND : col);
        float ty = getHeight() / 2f - (pTexte.descent() + pTexte.ascent()) / 2;
        c.drawText(texte, getWidth() / 2f, ty, pTexte);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                appuye = true; actionLongue2 = false; invalidate();
                if (actionLongue != null) postDelayed(lanceLongue, 550);
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(lanceLongue);
                if (appuye && !actionLongue2) {
                    if (raisonGrise != null) android.widget.Toast.makeText(getContext(), raisonGrise, android.widget.Toast.LENGTH_LONG).show();
                    else if (action != null) action.run();
                }
                appuye = false; invalidate(); return true;
            case MotionEvent.ACTION_CANCEL: removeCallbacks(lanceLongue); appuye = false; invalidate(); return true;
        }
        return super.onTouchEvent(e);
    }
}
