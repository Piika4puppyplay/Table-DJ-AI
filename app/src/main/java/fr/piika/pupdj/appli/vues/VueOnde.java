package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;

/**
 * Forme d'onde d'une platine : en haut, le zoom autour de la tête de lecture
 * avec la grille des temps ; en bas, le morceau entier (toucher = aller à).
 * Repères : CUE en blanc, entrée en vert, sortie en rose, boucle en jaune.
 */
public class VueOnde extends View {
    private final Platine pl; private final int couleur;
    private final Paint pOnde, pOndeFaible, pTete, pTemps, pMesure, pCue, pIn, pOut, pBoucle, pVide;

    public VueOnde(Context c, Platine pl, int couleur) {
        super(c); this.pl = pl; this.couleur = couleur;
        pOnde = Neon.trait(couleur, 1); pOndeFaible = Neon.trait(Neon.attenue(couleur, 0.45f), 1);
        pTete = Neon.trait(Color.WHITE, Neon.dp(c, 2)); pTemps = Neon.trait(Neon.attenue(Color.WHITE, 0.25f), 1);
        pMesure = Neon.trait(Neon.attenue(Color.WHITE, 0.6f), Neon.dp(c, 1.5f));
        pCue = Neon.trait(Color.WHITE, Neon.dp(c, 2)); pIn = Neon.trait(Neon.VERT, Neon.dp(c, 2)); pOut = Neon.trait(Neon.ROSE, Neon.dp(c, 2));
        pBoucle = Neon.plein(Color.argb(60, 255, 228, 92)); pVide = Neon.texte(Neon.GRIS, Neon.dp(c, 10));
        setContentDescription("Forme d'onde de la platine " + pl.numero);
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(resolveSize(Neon.dpi(getContext(), 200), w), resolveSize(Neon.dpi(getContext(), 64), h)); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), hz = h * 0.66f, hg = h - hz;
        c.drawColor(Neon.PANNEAU);
        Piste p = pl.piste;
        if (p == null) { c.drawText(fr.piika.pupdj.coeur.langue.L.t("Vide : touche le titre pour charger"), Neon.dp(getContext(), 6), h / 2, pVide); return; }
        double pos = pl.position(), fenetre = Piste.FE * 6.0; // 6 s visibles
        double debut = pos - fenetre / 2;
        float milieu = hz / 2;
        // boucle
        if (pl.boucleDebut >= 0 && pl.boucleFin > pl.boucleDebut) {
            float a = (float) ((pl.boucleDebut - debut) / fenetre * w), b = (float) ((pl.boucleFin - debut) / fenetre * w);
            c.drawRect(Math.max(0, a), 0, Math.min(w, b), hz, pBoucle);
        }
        for (int x = 0; x < w; x += 2) {
            double t = debut + x / w * fenetre; if (t < 0 || t >= p.trames) continue;
            int b = (int) (t / 1024); if (b >= p.apercu.length) continue;
            float v = p.apercu[b] * milieu;
            c.drawLine(x, milieu - v, x, milieu + v, t < pos ? pOndeFaible : pOnde);
        }
        double tpt = p.tramesParTemps();
        if (tpt > 0) {
            double premier = p.premierTemps + Math.ceil((debut - p.premierTemps) / tpt) * tpt;
            for (double t = premier; t < debut + fenetre; t += tpt) {
                float x = (float) ((t - debut) / fenetre * w);
                long n = Math.round((t - p.premierTemps) / tpt);
                c.drawLine(x, 0, x, n % 4 == 0 ? hz : hz * 0.18f, n % 4 == 0 ? pMesure : pTemps);
            }
        }
        repere(c, pl.repere, debut, fenetre, w, hz, pCue);
        repere(c, pl.pointEntree, debut, fenetre, w, hz, pIn);
        repere(c, pl.pointSortie, debut, fenetre, w, hz, pOut);
        c.drawLine(w / 2, 0, w / 2, hz, pTete);
        // vue d'ensemble
        float y0 = hz + 2, mg = (hg - 2) / 2, yc = y0 + mg;
        for (int x = 0; x < w; x++) {
            int b = (int) (x / w * p.apercu.length); float v = p.apercu[Math.min(b, p.apercu.length - 1)] * mg;
            c.drawLine(x, yc - v, x, yc + v, (x / w) < pos / p.trames ? pOndeFaible : pOnde);
        }
        float xp = (float) (pos / p.trames * w); c.drawLine(xp, y0, xp, h, pTete);
    }

    private static void repere(Canvas c, double t, double debut, double fen, float w, float h, Paint p) {
        if (t < 0) return; float x = (float) ((t - debut) / fen * w); if (x < 0 || x > w) return; c.drawLine(x, 0, x, h, p);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        Piste p = pl.piste; if (p == null) return false;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && e.getY() > getHeight() * 0.66f) {
            pl.sauter(e.getX() / getWidth() * p.trames); return true;
        }
        return e.getActionMasked() == MotionEvent.ACTION_DOWN;
    }
}
