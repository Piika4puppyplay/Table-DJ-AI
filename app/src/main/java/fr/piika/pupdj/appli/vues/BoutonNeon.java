package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Bouton néon : contour lumineux, plein quand il est allumé. Grisé = désactivé (avec raison au toucher). */
public class BoutonNeon extends View {
    private String texte; private int couleur; private boolean allume; private boolean appuye;
    private final Paint pBord, pFond, pTexte; private final RectF r = new RectF();
    private LinearGradient degrade; private int degradeH;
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
    public void texte(String t) { if (!t.equals(texte)) { boolean taille = t.length() != texte.length(); texte = t; setContentDescription(t); if (taille) requestLayout(); invalidate(); } }
    public void couleur(int c) { couleur = c; pBord.setColor(c); pFond.setColor(c); invalidate(); }
    public void allume(boolean a) { if (a != allume) { allume = a; invalidate(); } }
    public boolean allume() { return allume; }
    /** null = actif ; sinon le bouton est grisé et la raison s'affiche au toucher. */
    public void grise(String raison) { raisonGrise = raison; invalidate(); }
    public String raisonGrise() { return raisonGrise; }

    @Override protected void onMeasure(int w, int h) {
        pTexte.setTypeface(Theme.corps());
        pTexte.setTextSize(Neon.dp(getContext(), 12));
        float larg = 0; for (String ligne : texte.split("\n")) larg = Math.max(larg, pTexte.measureText(ligne));
        int lw = (int) (larg + Neon.dp(getContext(), Theme.avance() ? 26 : 20));
        setMeasuredDimension(resolveSize(Math.max(lw, Neon.dpi(getContext(), 44)), w), resolveSize(Neon.dpi(getContext(), Theme.avance() ? 44 : 36), h));
    }

    @Override protected void onDraw(Canvas c) {
        float m = Neon.dp(getContext(), Theme.avance() ? 4f : 2.5f); r.set(m, m, getWidth() - m, getHeight() - m);
        float rr = Neon.dp(getContext(), Theme.avance() ? 12 : 8);
        int col = raisonGrise != null ? Neon.ETEINT : couleur;
        boolean plein = allume || appuye;
        if (Theme.avance()) {
            if (appuye && Theme.animations()) { c.save(); c.scale(0.95f, 0.95f, getWidth() / 2f, getHeight() / 2f); }
            if (plein) {
                Neon.halo(c, r, rr, col, Neon.dp(getContext(), 2.2f));
                if (Fete.active() && allume) { // l'IA mixe : les boutons allumés battent la mesure
                    Neon.halo(c, r, rr, col, Neon.dp(getContext(), 1.5f + 3.5f * Fete.battement()));
                    postInvalidateOnAnimation();
                }
                pFond.setShader(null); pFond.setColor(col);
            } else {
                if (degrade == null || degradeH != getHeight()) { degrade = new LinearGradient(0, 0, 0, getHeight(), Neon.PANNEAU2, Neon.FOND, Shader.TileMode.CLAMP); degradeH = getHeight(); }
                pFond.setShader(degrade);
            }
            c.drawRoundRect(r, rr, rr, pFond); pFond.setShader(null);
            pBord.setColor(plein ? col : Neon.alpha(col, 0.55f)); c.drawRoundRect(r, rr, rr, pBord);
            pTexte.setColor(plein ? Neon.FOND : (raisonGrise != null ? Neon.ETEINT : Neon.TEXTE));
        } else {
            pBord.setColor(col); pFond.setShader(null); pFond.setColor(plein ? col : Neon.attenue(col, 0.12f));
            c.drawRoundRect(r, rr, rr, pFond); c.drawRoundRect(r, rr, rr, pBord);
            pTexte.setColor(plein ? Neon.FOND : col);
        }
        pTexte.setTypeface(Theme.corps());
        // Plusieurs lignes possibles (« \n ») ; le texte rétrécit s'il ne tient pas dans un bouton étroit.
        String[] lignes = texte.split("\n");
        float taille = Neon.dp(getContext(), 12); pTexte.setTextSize(taille);
        float larg = 0; for (String l : lignes) larg = Math.max(larg, pTexte.measureText(l));
        float dispo = getWidth() - Neon.dp(getContext(), 12);
        if (larg > dispo && larg > 0) pTexte.setTextSize(Math.max(Neon.dp(getContext(), 8), taille * dispo / larg));
        float hl = pTexte.descent() - pTexte.ascent();
        float ty = getHeight() / 2f - (pTexte.descent() + pTexte.ascent()) / 2 - hl * (lignes.length - 1) / 2f;
        for (String l : lignes) { c.drawText(l, getWidth() / 2f, ty, pTexte); ty += hl; }
        if (appuye && Theme.avance() && Theme.animations()) c.restore();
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
