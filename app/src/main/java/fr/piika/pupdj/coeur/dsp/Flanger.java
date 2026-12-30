package fr.piika.pupdj.coeur.dsp;

/** Flanger : court retard modulé (1 à 8 ms), calé sur le tempo. */
public final class Flanger {
    public volatile boolean actif;
    public volatile double vitesseTemps = 8, retour = 0.6, dosage = 0.5;
    private final float[] bl, br; private int ecr; private double phase; private final double fe;

    public Flanger(double fe) { this.fe = fe; int t = (int) (fe * 0.02); bl = new float[t]; br = new float[t]; }

    public void traiter(float[] l, float[] r, int n, double bpm) {
        if (!actif) return;
        double b = bpm > 30 ? bpm : 120;
        double inc = (b / 60.0) / Math.max(0.25, vitesseTemps) / fe;
        for (int i = 0; i < n; i++) {
            phase += inc; if (phase >= 1) phase -= 1;
            double d = fe * (0.001 + 0.007 * (0.5 + 0.5 * Math.sin(2 * Math.PI * phase)));
            double pos = ecr - d; if (pos < 0) pos += bl.length;
            int i0 = (int) pos; int i1 = (i0 + 1) % bl.length; double fr = pos - i0;
            float dl = (float) (bl[i0] * (1 - fr) + bl[i1] * fr);
            float dr = (float) (br[i0] * (1 - fr) + br[i1] * fr);
            bl[ecr] = (float) (l[i] + dl * retour); br[ecr] = (float) (r[i] + dr * retour);
            l[i] = (float) (l[i] + dl * dosage); r[i] = (float) (r[i] + dr * dosage);
            if (++ecr == bl.length) ecr = 0;
        }
    }
}
