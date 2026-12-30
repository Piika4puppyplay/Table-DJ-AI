package fr.piika.pupdj.coeur.voix;

import fr.piika.pupdj.coeur.analyse.Melodie;

/**
 * Change la hauteur ET la durée d'un bout de voix (méthode PSOLA : on découpe la voix
 * en petites ondes, une par vibration des cordes vocales, puis on les recolle plus
 * serrées ou plus espacées). Le timbre de la voix est mieux gardé qu'avec un simple
 * changement de vitesse. Limites honnêtes : au-delà d'environ ±7 demi-tons, la voix
 * devient robotique ; les consonnes s'étirent mal. Sans Android : testable.
 */
public final class Psola {
    private Psola() { }

    /** Hauteur médiane (Hz) d'un bout de voix, 0 si aucune note claire. */
    public static double hauteurMediane(float[] x, int fe) {
        double[] h = Melodie.hauteurs(x, fe);
        java.util.List<Double> v = new java.util.ArrayList<>(); for (double d : h) if (d > 60 && d < 1100) v.add(d);
        if (v.isEmpty()) return 0;
        java.util.Collections.sort(v); return v.get(v.size() / 2);
    }

    /**
     * @param hzCible hauteur voulue (Hz) ; 0 = garder la hauteur (seulement changer la durée)
     * @param nSortie longueur voulue, en échantillons
     */
    public static float[] transformer(float[] x, int fe, double hzCible, int nSortie) {
        float[] out = new float[Math.max(1, nSortie)]; float[] poids = new float[out.length];
        if (x.length < 64) return out;
        double f0 = hauteurMediane(x, fe);
        boolean voise = f0 > 0;
        int Ta = voise ? (int) Math.round(fe / f0) : fe / 100;            // période d'analyse
        Ta = Math.max(fe / 1000, Math.min(fe / 50, Ta));
        // repères d'analyse, recalés sur les pics (synchronisés sur la vibration)
        int nb = Math.max(1, x.length / Ta + 1); int[] marques = new int[nb]; int k = 0;
        int m = pic(x, 0, Math.min(x.length - 1, Ta));
        while (m < x.length && k < nb) {
            marques[k++] = m;
            int suivant = m + Ta;
            m = voise ? pic(x, Math.max(m + Ta * 3 / 4, suivant - Ta / 4), Math.min(x.length - 1, suivant + Ta / 4)) : suivant;
            if (m <= marques[k - 1]) m = marques[k - 1] + Ta;
        }
        double Ts = voise && hzCible > 0 ? Math.max(fe / 1200.0, Math.min(fe / 50.0, fe / hzCible)) : Ta;   // période de synthèse
        double etire = x.length / (double) out.length;
        int fen = Ta;                                                        // demi-fenêtre
        for (double ts = 0; ts < out.length; ts += Ts) {
            double ta = ts * etire;
            int j = (int) Math.max(0, Math.min(k - 1, Math.round((ta - marques[0]) / Ta)));
            // le repère le plus proche (les repères ne sont pas parfaitement réguliers)
            while (j + 1 < k && Math.abs(marques[j + 1] - ta) < Math.abs(marques[j] - ta)) j++;
            while (j > 0 && Math.abs(marques[j - 1] - ta) < Math.abs(marques[j] - ta)) j--;
            int c = marques[j], dest = (int) Math.round(ts);
            for (int i = -fen; i < fen; i++) {
                int s = c + i, d = dest + i; if (s < 0 || s >= x.length || d < 0 || d >= out.length) continue;
                double w = 0.5 + 0.5 * Math.cos(Math.PI * i / fen);
                out[d] += (float) (x[s] * w); poids[d] += (float) w;
            }
        }
        // normalisation : la somme des fenêtres varie quand on serre les ondes
        double moy = 0; int c = 0; for (float w : poids) if (w > 0) { moy += w; c++; } moy = c == 0 ? 1 : moy / c;
        for (int i = 0; i < out.length; i++) out[i] = poids[i] > 0.05 ? (float) (out[i] / Math.max(poids[i], moy * 0.5)) : out[i];
        return out;
    }

    private static int pic(float[] x, int a, int b) {
        // le plus haut pic positif : toutes les ondes sont prises au même endroit de la vibration
        int m = a; float best = -Float.MAX_VALUE;
        for (int i = Math.max(0, a); i <= b && i < x.length; i++) if (x[i] > best) { best = x[i]; m = i; }
        return m;
    }
}
