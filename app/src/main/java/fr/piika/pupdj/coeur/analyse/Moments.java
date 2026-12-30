package fr.piika.pupdj.coeur.analyse;

import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Les moments clés d'un morceau, trouvés seuls à l'analyse :
 * 0 = DÉBUT (premier temps), 1 = BREAK (le creux le plus calme du milieu),
 * 2 = MONTÉE (8 mesures avant le drop), 3 = DROP. -1 = pas trouvé.
 * Tous calés sur un début de mesure. Sans Android : testable.
 */
public final class Moments {
    private Moments() { }
    public static final int DEBUT = 0, BREAK = 1, MONTEE = 2, DROP = 3;
    public static final String[] NOMS = {"Début", "Break", "Montée", "Drop"};

    public static double[] trouver(Piste p) {
        double[] r = {-1, -1, -1, -1};
        double t = p.tramesParTemps(); if (t <= 0) return r;
        r[DEBUT] = p.premierTemps;
        double mesure = 4 * t;
        double[] drops = Structure.drops(p);
        for (double d : drops) if (d < p.trames * 0.75) { r[DROP] = d; break; }
        if (r[DROP] >= 0) { double m = r[DROP] - 8 * mesure; if (m > p.premierTemps) r[MONTEE] = m; }
        // break : la phrase de 4 mesures la plus calme entre 25 % et 85 % du morceau
        double[] e = Structure.energiesMesures(p);
        double best = Double.MAX_VALUE;
        for (int k = 0; k + 4 <= e.length; k += 4) {
            double pos = p.premierTemps + k * mesure;
            if (pos < p.trames * 0.25 || pos > p.trames * 0.85) continue;
            double s = e[k] + e[k + 1] + e[k + 2] + e[k + 3];
            if (s < best) { best = s; r[BREAK] = pos; }
        }
        return r;
    }

    /** Le moment le plus proche d'une position (indice), ou -1. */
    public static int proche(double[] m, double pos) {
        int k = -1; double d = Double.MAX_VALUE;
        for (int i = 0; i < m.length; i++) if (m[i] >= 0 && Math.abs(m[i] - pos) < d) { d = Math.abs(m[i] - pos); k = i; }
        return k;
    }
}
