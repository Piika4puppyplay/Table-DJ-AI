package fr.piika.pupdj.coeur.compo;

/**
 * Lit le rythme d'une boucle : pour chaque double-croche de la mesure, la part des
 * mesures où un coup grave (grosse caisse / basse), médium (caisse claire) ou aigu
 * (charley) tombe dessus. Sans Android : testable.
 */
public final class Rythmes {
    private Rythmes() { }

    /** @return [instrument * 16 + pas] (instruments de Style), ou null si moins d'une mesure */
    public static float[] lire(float[] x, int fe, double bpm) {
        double pas = fe * 60.0 / bpm / 4; int mesures = (int) (x.length / (16 * pas));
        if (mesures < 1) return null;
        double a120 = Math.exp(-2 * Math.PI * 120.0 / fe), a250 = Math.exp(-2 * Math.PI * 250.0 / fe), a2k = Math.exp(-2 * Math.PI * 2500.0 / fe), a6k = Math.exp(-2 * Math.PI * 6000.0 / fe);
        int n = mesures * 16; double[][] e = new double[3][n];
        double l1 = 0, l2 = 0, m1 = 0, m2 = 0, h1 = 0;
        for (int k = 0; k < n; k++) {
            int d = (int) (k * pas), f = (int) Math.min(x.length, d + pas * 0.35);   // début de la double-croche
            double sb = 0, sm = 0, sh = 0;
            for (int i = (int) (k * pas - pas * 0.65); i < f; i++) {
                if (i < 0) continue; double v = x[i];
                l1 = (1 - a120) * v + a120 * l1; l2 = (1 - a120) * l1 + a120 * l2;
                m1 = (1 - a250) * v + a250 * m1; m2 = (1 - a2k) * v + a2k * m2; h1 = (1 - a6k) * v + a6k * h1;
                if (i >= d) { sb += l2 * l2; double mi = m2 - m1, hi = v - h1; sm += mi * mi; sh += hi * hi; }
            }
            e[0][k] = sb; e[1][k] = sm; e[2][k] = sh;
        }
        float[] r = new float[Style.INSTRUMENTS * 16];
        int[] instr = {Style.KICK, Style.CLAP, Style.CHARLEY};
        for (int b = 0; b < 3; b++) {
            double max = 0; for (double v : e[b]) max = Math.max(max, v);
            if (max <= 0) continue;
            for (int k = 0; k < n; k++) {
                double avant = e[b][(k + n - 1) % n];
                if (e[b][k] > 0.35 * max && e[b][k] > 1.8 * avant) r[instr[b] * 16 + k % 16] += 1f / mesures;
            }
        }
        // la basse suit les coups graves qui ne sont pas sur les temps
        for (int i = 0; i < 16; i++) if (i % 4 != 0) r[Style.BASSE * 16 + i] = r[Style.KICK * 16 + i];
        for (int i = 0; i < 16; i++) if (i % 4 != 0) r[Style.KICK * 16 + i] *= 0.5f;
        return r;
    }
}
