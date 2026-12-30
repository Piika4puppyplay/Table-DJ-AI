package fr.piika.pupdj.coeur.dsp;

/** Limiteur de sortie : attaque immédiate, relâchement doux, plafond strict. */
public final class Limiteur {
    public volatile boolean actif = true;
    public volatile double plafond = 0.97, relachementMs = 120;
    public volatile float reductionDb; // pour l'afficheur
    private double gain = 1; private final double fe;

    public Limiteur(double fe) { this.fe = fe; }

    public void traiter(float[] l, float[] r, int n) {
        if (!actif) { for (int i = 0; i < n; i++) { l[i] = borne(l[i]); r[i] = borne(r[i]); } reductionDb = 0; return; }
        double rel = Math.exp(-1.0 / (fe * relachementMs / 1000.0)), cap = plafond, minG = 1;
        for (int i = 0; i < n; i++) {
            double pic = Math.max(Math.abs(l[i]), Math.abs(r[i]));
            double voulu = pic * gain > cap ? cap / pic : 1;
            if (voulu < gain) gain = voulu; else gain = 1 - (1 - gain) * rel;
            l[i] = borne((float) (l[i] * gain)); r[i] = borne((float) (r[i] * gain));
            if (gain < minG) minG = gain;
        }
        reductionDb = (float) (20 * Math.log10(minG));
    }

    private static float borne(float x) { return x > 1 ? 1 : (x < -1 ? -1 : x); }
}
