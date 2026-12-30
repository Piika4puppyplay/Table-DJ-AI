package fr.piika.pupdj.coeur.dsp;

/** Écho calé sur le tempo (fraction de temps), avec retour et dosage. */
public final class Echo {
    public volatile boolean actif;
    public volatile double temps = 0.75;   // en temps (beats) : 0.25, 0.5, 0.75, 1, 2…
    public volatile double retour = 0.45;  // 0..0.9
    public volatile double dosage = 0.4;   // 0..1
    private final float[] bl, br; private int ecr; private final double fe;

    public Echo(double fe) { this.fe = fe; int t = (int) (fe * 3); bl = new float[t]; br = new float[t]; }

    public void traiter(float[] l, float[] r, int n, double bpm) {
        if (!actif) return;
        double b = bpm > 30 ? bpm : 120;
        int d = (int) Math.min(bl.length - 1, Math.max(1, temps * 60.0 / b * fe));
        float fb = (float) Math.min(0.9, retour), mx = (float) dosage;
        for (int i = 0; i < n; i++) {
            int lec = ecr - d; if (lec < 0) lec += bl.length;
            float el = bl[lec], er = br[lec];
            bl[ecr] = l[i] + er * fb;      // ping-pong : gauche ↔ droite
            br[ecr] = r[i] + el * fb;
            l[i] += el * mx; r[i] += er * mx;
            if (++ecr == bl.length) ecr = 0;
        }
    }
}
