package fr.piika.pupdj.coeur.platine;

/**
 * Montée automatique avant un drop, calée sur l'horloge de la table :
 * souffle (bruit filtré qui s'ouvre et monte), roulement de caisse claire qui
 * accélère (noires → croches → doubles croches), puis un impact pile sur le drop.
 * Tout est synthétisé ici, mélangé à la sortie générale.
 */
public final class Montee {
    private volatile double debut = Double.NaN, fin = Double.NaN;
    private double lp, lp2, bp, tCaisse = 9, tImpact = 9, phImpact, hPrec = Double.NaN;
    private int bruit = 0x2468ACE;
    /** Volume de la montée (0 … 1). */
    public volatile double volume = 0.8;

    /** La montée finit (le drop tombe) au temps « fin » de la table et dure « temps » temps. */
    public void lancer(double finHorloge, double temps) { fin = finHorloge; debut = finHorloge - Math.max(1, temps); hPrec = Double.NaN; }
    public void annuler() { debut = fin = Double.NaN; }
    public boolean active() { return !Double.isNaN(fin) || tImpact < 1.2; }

    /** Fil audio : ajoute la montée à l, r. h = horloge au début du bloc, tpsParTrame = temps par trame. */
    void mixer(float[] l, float[] r, int n, double h, double tpsParTrame) {
        double d = debut, f = fin;
        if (Double.isNaN(f) && tImpact >= 1.2) return;
        double fe = Piste.FE, dt = 1 / fe;
        for (int i = 0; i < n; i++) {
            double hi = h + i * tpsParTrame, v = 0;
            if (!Double.isNaN(f)) {
                if (hi >= f) { fin = debut = Double.NaN; f = Double.NaN; tImpact = 0; phImpact = 0; }
                else if (hi >= d) {
                    double x = (hi - d) / (f - d);
                    bruit = bruit * 1103515245 + 12345; double nb = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1;
                    // souffle : passe-bande qui monte de 300 Hz à 8 kHz
                    double fc = 300 * Math.pow(8000 / 300.0, x), a = 1 - Math.exp(-2 * Math.PI * fc / fe);
                    lp += a * (nb - lp); lp2 += a * 0.5 * (lp - lp2); bp = lp - lp2;
                    v += bp * 0.5 * x * x;
                    // roulement : noires, puis croches, puis doubles croches sur le dernier quart
                    int sub = x < 0.5 ? 1 : x < 0.75 ? 2 : 4; double hp = Double.isNaN(hPrec) ? hi : hPrec;
                    if (Math.floor(hi * sub) != Math.floor(hp * sub)) tCaisse = 0;
                    if (tCaisse < 0.2) { v += (nb * 0.7 + Math.sin(2 * Math.PI * 190 * tCaisse) * 0.5) * Math.exp(-tCaisse * 28) * (0.25 + 0.35 * x); tCaisse += dt; }
                }
            }
            if (tImpact < 1.2) {   // impact sur le drop : boum grave + souffle qui retombe
                bruit = bruit * 1103515245 + 12345; double nb = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1;
                phImpact += (45 + 60 * Math.exp(-tImpact * 18)) / fe;
                v += Math.sin(2 * Math.PI * phImpact) * Math.exp(-tImpact * 3.5) * 0.6 + nb * Math.exp(-tImpact * 4) * 0.18;
                tImpact += dt;
            }
            hPrec = hi;
            float vf = (float) (v * volume); l[i] += vf; r[i] += vf;
        }
    }
}
