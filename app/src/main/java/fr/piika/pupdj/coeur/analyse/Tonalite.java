package fr.piika.pupdj.coeur.analyse;

/**
 * Détection de la tonalité (profils de Krumhansl-Schmuckler sur un chromagramme)
 * et notation Camelot, pour le mix harmonique.
 */
public final class Tonalite {
    public static final String[] NOTES = {"do", "do#", "ré", "mi♭", "mi", "fa", "fa#", "sol", "la♭", "la", "si♭", "si"};
    private static final double[] MAJ = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
    private static final double[] MIN = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};
    // Camelot : numéro pour chaque tonique (do = 0). Majeur = B, mineur = A.
    private static final int[] CAMELOT_MAJ = {8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1};
    private static final int[] CAMELOT_MIN = {5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10};

    public static final class Resultat {
        public final int tonique; public final boolean mineur; public final int camelot; public final double confiance;
        Resultat(int t, boolean m, double c) { tonique = t; mineur = m; camelot = m ? CAMELOT_MIN[t] : CAMELOT_MAJ[t]; confiance = c; }
        public String code() { return camelot + (mineur ? "A" : "B"); }
        public String nom() { return NOTES[tonique] + (mineur ? " mineur" : " majeur"); }
    }

    public static double[] chroma(float[] mono, int fe) {
        // réduction à ~11 kHz (moyenne de 4)
        int r = 4, n = mono.length / r; double fe2 = fe / (double) r;
        int N = 4096; double[] chroma = new double[12];
        double[] re = new double[N], im = new double[N], fen = new double[N];
        for (int i = 0; i < N; i++) fen[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
        int saut = N; // une trame sur deux de 0,37 s suffit pour une moyenne
        for (int debut = 0; debut + N * r <= mono.length; debut += saut * r) {
            for (int i = 0; i < N; i++) {
                int j = debut + i * r; re[i] = (mono[j] + mono[j + 1] + mono[j + 2] + mono[j + 3]) * 0.25 * fen[i]; im[i] = 0;
            }
            Fft.transformer(re, im);
            for (int k = 1; k < N / 2; k++) {
                double f = k * fe2 / N; if (f < 55 || f > 2000) continue;
                double mag = Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                double midi = 69 + 12 * Math.log(f / 440) / Math.log(2);
                int pc = ((int) Math.round(midi) % 12 + 12) % 12;
                chroma[pc] += Math.log1p(mag);
            }
        }
        return chroma;
    }

    public static Resultat analyser(float[] mono, int fe) {
        double[] c = chroma(mono, fe);
        double meilleur = -2, second = -2; int t = 0; boolean m = false;
        for (int ton = 0; ton < 12; ton++) {
            for (int mode = 0; mode < 2; mode++) {
                double[] prof = mode == 0 ? MAJ : MIN, rot = new double[12];
                for (int i = 0; i < 12; i++) rot[(i + ton) % 12] = prof[i];
                double r = correlation(c, rot);
                if (r > meilleur) { second = meilleur; meilleur = r; t = ton; m = mode == 1; }
                else if (r > second) second = r;
            }
        }
        return new Resultat(t, m, Math.max(0, Math.min(1, (meilleur - second) * 5)));
    }

    /** Distance harmonique Camelot : 0 = même, 1 = voisin compatible, plus = risqué. */
    public static int distanceCamelot(int c1, boolean min1, int c2, boolean min2) {
        if (c1 <= 0 || c2 <= 0) return 3;
        int d = Math.abs(c1 - c2); d = Math.min(d, 12 - d);
        if (min1 != min2) return d == 0 ? 1 : d + 2;
        return d;
    }

    static double correlation(double[] a, double[] b) {
        double ma = 0, mb = 0; for (int i = 0; i < 12; i++) { ma += a[i]; mb += b[i]; } ma /= 12; mb /= 12;
        double n = 0, da = 0, db = 0;
        for (int i = 0; i < 12; i++) { n += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma) * (a[i] - ma); db += (b[i] - mb) * (b[i] - mb); }
        return da > 0 && db > 0 ? n / Math.sqrt(da * db) : 0;
    }

    /** Camelot → tonique (do = 0), ou -1 si inconnue. */
    public static int tonique(int camelot, boolean mineur) {
        int[] maj = {8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1}, mn = {5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10};
        int[] t = mineur ? mn : maj; for (int i = 0; i < 12; i++) if (t[i] == camelot) return i; return -1;
    }
}
