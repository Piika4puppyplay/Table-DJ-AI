package fr.piika.pupdj.coeur.dsp;

/**
 * Changement de tonalité sans changer la vitesse (deux têtes de lecture
 * croisées dans une ligne à retard). Sert au « verrou de tonalité » quand on
 * change le tempo, et au réglage de tonalité en demi-tons.
 * Qualité : correcte pour du mix ; un léger flou est audible au-delà de ±4 demi-tons.
 */
public final class DecalageTonalite {
    private final float[] bl, br; private final int fen; private int ecr; private double phase;

    public DecalageTonalite(double fe) {
        fen = (int) (fe * 0.06);           // fenêtre de 60 ms
        bl = new float[fen * 2 + 4]; br = new float[fen * 2 + 4];
    }

    /** rapport : 1 = inchangé, 2 = une octave plus haut, 0.5 = une octave plus bas. */
    public void traiter(float[] l, float[] r, int n, double rapport) {
        if (Math.abs(rapport - 1) < 1e-4) {
            // On continue d'écrire pour que la reprise ne craque pas.
            for (int i = 0; i < n; i++) { bl[ecr] = l[i]; br[ecr] = r[i]; if (++ecr == bl.length) ecr = 0; }
            return;
        }
        double inc = (1 - rapport) / fen;
        for (int i = 0; i < n; i++) {
            bl[ecr] = l[i]; br[ecr] = r[i];
            phase += inc; if (phase >= 1) phase -= 1; if (phase < 0) phase += 1;
            double p2 = phase + 0.5; if (p2 >= 1) p2 -= 1;
            double g1 = Math.sin(Math.PI * phase), g2 = Math.sin(Math.PI * p2);
            g1 *= g1; g2 *= g2;                       // somme = 1 (sin² + cos²)
            float a = lire(bl, phase * fen), b = lire(bl, p2 * fen);
            float c = lire(br, phase * fen), d = lire(br, p2 * fen);
            l[i] = (float) (a * g1 + b * g2); r[i] = (float) (c * g1 + d * g2);
            if (++ecr == bl.length) ecr = 0;
        }
    }

    private float lire(float[] b, double retard) {
        double pos = ecr - retard - 1; while (pos < 0) pos += b.length;
        int i0 = (int) pos; int i1 = i0 + 1; if (i1 >= b.length) i1 = 0; double f = pos - i0;
        return (float) (b[i0] * (1 - f) + b[i1] * f);
    }
}
