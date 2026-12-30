package fr.piika.pupdj.coeur.dsp;

/** Balance gauche/droite et élargissement stéréo (milieu/côtés). */
public final class Stereo {
    public volatile double balance;      // -1 gauche … 1 droite
    public volatile double largeur = 1;  // 0 mono, 1 normal, 2 très large

    public void traiter(float[] l, float[] r, int n) {
        double w = largeur, b = balance;
        if (w == 1 && b == 0) return;
        double gl = b > 0 ? 1 - b : 1, gr = b < 0 ? 1 + b : 1;
        for (int i = 0; i < n; i++) {
            double m = (l[i] + r[i]) * 0.5, s = (l[i] - r[i]) * 0.5 * w;
            l[i] = (float) ((m + s) * gl); r[i] = (float) ((m - s) * gr);
        }
    }
}
