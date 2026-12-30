package fr.piika.pupdj.coeur.dsp;

/** Phaser 6 étages (passe-tout du 1er ordre) modulé par un LFO calé sur le tempo. */
public final class Phaser {
    public volatile boolean actif;
    public volatile double vitesseTemps = 4; // un cycle tous les N temps
    public volatile double profondeur = 0.8, retour = 0.5, dosage = 0.5;
    private final double fe; private double phase;
    private final double[] zl = new double[6], zr = new double[6]; private double fbl, fbr;

    public Phaser(double fe) { this.fe = fe; }

    public void traiter(float[] l, float[] r, int n, double bpm) {
        if (!actif) return;
        double b = bpm > 30 ? bpm : 120;
        double inc = (b / 60.0) / Math.max(0.25, vitesseTemps) / fe;
        for (int i = 0; i < n; i++) {
            phase += inc; if (phase >= 1) phase -= 1;
            double lfo = 0.5 + 0.5 * Math.sin(2 * Math.PI * phase) * profondeur;
            double f = 200 * Math.pow(20, lfo);               // 200 Hz → 4 kHz
            double t = Math.tan(Math.PI * f / fe), a = (t - 1) / (t + 1);
            double xl = l[i] + fbl * retour, xr = r[i] + fbr * retour;
            for (int s = 0; s < 6; s++) {
                double yl = a * xl + zl[s]; zl[s] = xl - a * yl; xl = yl;
                double yr = a * xr + zr[s]; zr[s] = xr - a * yr; xr = yr;
            }
            fbl = xl; fbr = xr;
            l[i] = (float) (l[i] * (1 - dosage * 0.5) + xl * dosage);
            r[i] = (float) (r[i] * (1 - dosage * 0.5) + xr * dosage);
        }
    }
}
