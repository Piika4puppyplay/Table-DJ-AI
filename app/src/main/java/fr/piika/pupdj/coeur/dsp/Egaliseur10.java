package fr.piika.pupdj.coeur.dsp;

/** Égaliseur graphique 10 bandes (sortie générale), ±12 dB par bande. */
public final class Egaliseur10 {
    public static final double[] FREQUENCES = {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    public final double[] gainsDb = new double[10];
    public volatile boolean actif = true;
    private final Biquad[] bandes = new Biquad[10];

    public Egaliseur10(double fe) { for (int i = 0; i < 10; i++) bandes[i] = new Biquad(fe); }

    public void traiter(float[] l, float[] r, int n) {
        if (!actif) return;
        for (int i = 0; i < 10; i++) {
            double g = gainsDb[i];
            if (Math.abs(g) < 0.05) continue;
            bandes[i].regler(Biquad.Type.CLOCHE, FREQUENCES[i], 1.41, g);
            bandes[i].traiter(l, r, n);
        }
    }
}
