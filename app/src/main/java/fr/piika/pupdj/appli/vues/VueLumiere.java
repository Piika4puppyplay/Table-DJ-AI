package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import fr.piika.pupdj.coeur.lumiere.Spectacle;

/**
 * Ce que montre un écran-lumière, d'après la scène du chef lumière.
 *  - plein écran DISCOTHÈQUE (téléphone) : l'écran entier prend la couleur, flash blanc au strobo ;
 *  - ÉCRAN VIDÉO FESTIVAL (écran en plus, HDMI ou sans fil) : visuels qui suivent la musique,
 *    anneaux sur la grosse caisse, lasers qui tournent, patte qui pulse, titre et BPM.
 */
public final class VueLumiere extends View {
    public interface Source { Spectacle.Scene scene(); int coups(); String titre(); double bpm(); }
    private final Source src; private final boolean festival;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), texte = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] anneaux = new float[8]; private int prochain, coupsVus = -1; private float angle; private long avant;

    public VueLumiere(Context c, Source s, boolean festival) {
        super(c); src = s; this.festival = festival;
        texte.setColor(Color.WHITE); texte.setTextAlign(Paint.Align.CENTER); texte.setTypeface(Theme.titre());
        java.util.Arrays.fill(anneaux, -1);
    }

    @Override protected void onDraw(Canvas c) {
        Spectacle.Scene s = src.scene(); int w = getWidth(), h = getHeight();
        long now = System.nanoTime(); float dt = avant == 0 ? 0 : (now - avant) / 1e9f; avant = now;
        int coul = Color.rgb(s.r, s.g, s.b);
        if (!festival) {
            c.drawColor(s.flash ? Color.WHITE : coul);
        } else {
            c.drawColor(Color.BLACK);
            int co = src.coups(); if (coupsVus < 0) coupsVus = co;
            while (coupsVus < co) { anneaux[prochain] = 0; prochain = (prochain + 1) % anneaux.length; coupsVus++; }
            float cx = w / 2f, cy = h / 2f, rmax = (float) Math.hypot(cx, cy);
            // lueur de fond
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(cx, cy, rmax, Neon.alpha(coul, 0.55f), Color.BLACK, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p); p.setShader(null);
            // lasers
            double bpm = src.bpm(); angle += dt * (float) (bpm > 0 ? bpm / 60 * 20 : 12);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(h / 180f); p.setColor(Neon.alpha(Color.rgb(255 - s.r / 2, 255 - s.g / 2, 255 - s.b / 2), 0.7f));
            for (int k = 0; k < 6; k++) { double a = Math.toRadians(angle + k * 60); c.drawLine(cx, h, cx + (float) Math.cos(a) * rmax * 1.5f, h - (float) Math.abs(Math.sin(a)) * rmax * 1.5f, p); }
            // anneaux sur la grosse caisse
            p.setStrokeWidth(h / 60f);
            for (int k = 0; k < anneaux.length; k++) if (anneaux[k] >= 0) {
                anneaux[k] += dt * 1.4f; if (anneaux[k] > 1) { anneaux[k] = -1; continue; }
                p.setColor(Neon.alpha(coul, 1 - anneaux[k])); c.drawCircle(cx, cy, anneaux[k] * rmax, p);
            }
            // patte au centre
            p.setStyle(Paint.Style.FILL); p.setColor(Neon.alpha(Color.WHITE, 0.9f));
            float t = Math.min(w, h) / 5f * (1 + 0.15f * Math.max(0, 1 - (anneaux[(prochain + anneaux.length - 1) % anneaux.length] < 0 ? 1 : anneaux[(prochain + anneaux.length - 1) % anneaux.length] * 3)));
            Neon.patte(c, cx, cy, t, p);
            if (s.flash) c.drawColor(Neon.alpha(Color.WHITE, 0.85f));
            texte.setTextSize(h / 18f);
            String ti = src.titre(); if (ti != null) c.drawText(ti, cx, h - h / 14f, texte);
            if (bpm > 0) { texte.setTextSize(h / 26f); c.drawText(String.format(java.util.Locale.FRANCE, "%.1f BPM", bpm), cx, h / 12f, texte); }
        }
        postInvalidateOnAnimation();
    }
}
