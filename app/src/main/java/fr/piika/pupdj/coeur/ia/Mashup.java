package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Fft;
import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Mashup auto : la voix d'un morceau posée sur l'instru d'un autre, au même tempo et dans la même tonalité.
 *
 * Comment (sans IA de séparation, tout sur le téléphone) :
 *  1. La voix est presque toujours au centre du mix, dans les médiums, et « tenue » (harmonique).
 *     Pour chaque fréquence et chaque instant, on garde ce qui est pareil à gauche et à droite,
 *     entre ~150 Hz et ~7 kHz, et qui dure (pas les coups de batterie) : c'est la voix estimée.
 *  2. L'instru = l'autre morceau, moins cette même part centrale (la grosse caisse et la basse restent).
 *  3. La voix est étirée au tempo de l'instru sans changer sa hauteur (vocodeur de phase), puis
 *     transposée vers la tonalité de l'instru (roue Camelot : le plus petit écart).
 *  4. Les premiers temps des deux morceaux sont alignés, la voix est mise à niveau, un limiteur doux évite la saturation.
 *
 * Limite honnête : ce n'est pas une vraie séparation de pistes. Il reste un peu d'instru dans la voix
 * (synthés au centre) et un peu de voix dans l'instru. Sans Android : testable.
 */
public final class Mashup {
    private Mashup() { }

    public interface Suivi { void pct(int p); }

    public static final class Resultat {
        public final Piste piste; public final int demiTons; public final double etirement; public final String remarque;
        Resultat(Piste p, int d, double e, String r) { piste = p; demiTons = d; etirement = e; remarque = r; }
    }

    static final int N = 2048, H = N / 2;           // séparation : fenêtres racine de Hann, recouvrement 50 %
    static final double[] FEN = new double[N];
    static { for (int i = 0; i < N; i++) FEN[i] = Math.sin(Math.PI * (i + 0.5) / N); }

    /** Écart en demi-tons pour amener la tonalité de « voix » sur celle d'« instru » (−5..+6), 0 si inconnue. */
    public static int demiTons(Piste voix, Piste instru) {
        if (voix.tonaliteCamelot <= 0 || instru.tonaliteCamelot <= 0) return 0;
        int d = Math.floorMod((instru.tonaliteCamelot - voix.tonaliteCamelot) * 7, 12);
        return d > 6 ? d - 12 : d;
    }

    /** Tempo de la voix ramené au plus près de l'instru (moitié / double si c'est plus proche). */
    public static double bpmVoisin(double bpm, double cible) {
        if (bpm <= 0 || cible <= 0) return bpm;
        double b = bpm; while (b * 1.414 < cible) b *= 2; while (b / 1.414 > cible) b /= 2; return b;
    }

    // ---------- 1 et 2 : séparation centre / reste ----------

    /** Coefficient de « voix » (0..1) d'une case temps-fréquence. */
    private static double bande(int k) {
        double f = k * (double) Piste.FE / N;
        if (f < 120 || f > 9000) return 0;
        if (f < 200) return (f - 120) / 80; if (f > 7000) return (9000 - f) / 2000; return 1;
    }

    /**
     * Sépare une piste. Pour la voix : renvoie la voix estimée (mono, 16 bits). Pour l'instru :
     * écrit le reste en stéréo dans « instru » (même longueur que la piste) et renvoie null.
     */
    public static short[] separer(Piste p, boolean garderVoix, short[] instru, Suivi suivi, int pct0, int pct1) {
        int T = p.trames, K = N / 2 + 1, M = 4;                         // M : demi-largeur des médianes (±4 fenêtres / cases)
        int nb = (T + N) / H + 1;
        double[][] reL = new double[2 * M + 1][K], imL = new double[2 * M + 1][K], reR = new double[2 * M + 1][K], imR = new double[2 * M + 1][K];
        float[][] mag = new float[2 * M + 1][K];
        double[] aL = new double[N], bL = new double[N], aR = new double[N], bR = new double[N];
        double[] accV = new double[N], accL = new double[N], accR = new double[N];
        short[] voix = garderVoix ? new short[T] : null;
        float[] tmp = new float[2 * M + 1];
        for (int f = 0; f < nb + M; f++) {
            if (f < nb) {                                               // analyse de la fenêtre f (début à f·H − N/2)
                int s = f * H - N / 2, r = f % (2 * M + 1);
                for (int i = 0; i < N; i++) {
                    int j = s + i; double w = FEN[i];
                    aL[i] = j >= 0 && j < T ? p.pcm[2 * j] / 32768.0 * w : 0; aR[i] = j >= 0 && j < T ? p.pcm[2 * j + 1] / 32768.0 * w : 0; bL[i] = 0; bR[i] = 0;
                }
                Fft.transformer(aL, bL); Fft.transformer(aR, bR);
                for (int k = 0; k < K; k++) {
                    reL[r][k] = aL[k]; imL[r][k] = bL[k]; reR[r][k] = aR[k]; imR[r][k] = bR[k];
                    double mr = (aL[k] + aR[k]) / 2, mi = (bL[k] + bR[k]) / 2; mag[r][k] = (float) Math.hypot(mr, mi);
                }
            }
            int c = f - M; if (c < 0) continue;                         // la fenêtre c a tous ses voisins
            int rc = c % (2 * M + 1);
            for (int k = 0; k < K; k++) {
                double Lr = reL[rc][k], Li = imL[rc][k], Rr = reR[rc][k], Ri = imR[rc][k];
                double eL = Lr * Lr + Li * Li, eR = Rr * Rr + Ri * Ri, w = bande(k);
                double masque = 0;
                if (w > 0 && eL + eR > 1e-12) {
                    double sim = Math.max(0, 2 * (Lr * Rr + Li * Ri) / (eL + eR));     // 1 = identique à gauche et à droite
                    // médiane dans le temps (ce qui dure) contre médiane en fréquence (ce qui claque)
                    int n = 0; for (int q = -M; q <= M; q++) { int ff = c + q; if (ff >= 0 && ff < nb) tmp[n++] = mag[ff % (2 * M + 1)][k]; }
                    double hm = mediane(tmp, n);
                    n = 0; for (int q = -M; q <= M; q++) { int kk = k + q; if (kk >= 0 && kk < K) tmp[n++] = mag[rc][kk]; }
                    double pm = mediane(tmp, n);
                    double harm = hm * hm / (hm * hm + pm * pm + 1e-20);
                    masque = w * sim * sim * harm;
                }
                if (garderVoix) { aL[k] = (Lr + Rr) / 2 * masque; bL[k] = (Li + Ri) / 2 * masque; }
                else { double g = 1 - masque; aL[k] = Lr * g; bL[k] = Li * g; aR[k] = Rr * g; bR[k] = Ri * g; }
            }
            int s = c * H - N / 2;
            if (garderVoix) { inverse(aL, bL); for (int i = 0; i < N; i++) accV[i] += aL[i] * FEN[i]; }
            else { inverse(aL, bL); inverse(aR, bR); for (int i = 0; i < N; i++) { accL[i] += aL[i] * FEN[i]; accR[i] += aR[i] * FEN[i]; } }
            // les H premiers échantillons de l'accumulateur sont finis
            for (int i = 0; i < H; i++) {
                int j = s + i; if (j < 0 || j >= T) continue;
                if (garderVoix) voix[j] = sat(accV[i] * 32768);
                else { instru[2 * j] = sat(accL[i] * 32768); instru[2 * j + 1] = sat(accR[i] * 32768); }
            }
            decaler(accV, H); decaler(accL, H); decaler(accR, H);
            if (suivi != null && c % 200 == 0) suivi.pct(pct0 + (int) ((pct1 - pct0) * (long) c / Math.max(1, nb)));
        }
        return voix;
    }

    private static void decaler(double[] a, int h) { System.arraycopy(a, h, a, 0, a.length - h); java.util.Arrays.fill(a, a.length - h, a.length, 0); }

    /** Transformée inverse (re, im complets reconstruits par symétrie depuis les K premières cases). */
    private static void inverse(double[] re, double[] im) {
        int n = re.length;
        for (int k = 1; k < n / 2; k++) { re[n - k] = re[k]; im[n - k] = -im[k]; }
        im[0] = 0; im[n / 2] = 0;
        for (int i = 0; i < n; i++) im[i] = -im[i];
        Fft.transformer(re, im);
        for (int i = 0; i < n; i++) { re[i] /= n; im[i] = 0; }
    }

    private static double mediane(float[] v, int n) {
        for (int i = 1; i < n; i++) { float x = v[i]; int j = i - 1; while (j >= 0 && v[j] > x) { v[j + 1] = v[j]; j--; } v[j + 1] = x; }
        return n == 0 ? 0 : v[n / 2];
    }

    static short sat(double x) { return (short) Math.max(-32768, Math.min(32767, Math.round(x))); }

    // ---------- 3 : étirer sans changer la hauteur, puis transposer ----------

    /**
     * Étire x d'un facteur « duree » (2 = deux fois plus long) et le transpose de « demiTons ».
     * Vocodeur de phase (fenêtres de 2048, pas de synthèse 512) suivi d'un rééchantillonnage.
     */
    public static float[] etirer(short[] x, double duree, double demiTons) {
        double p = Math.pow(2, demiTons / 12.0), alpha = duree * p;    // étirement total avant rééchantillonnage
        int n = 2048, hs = 512, K = n / 2 + 1;
        double ha = hs / alpha;
        int sortie = (int) (x.length * alpha) + n;
        float[] y = new float[sortie]; float[] poids = new float[sortie];
        double[] w = new double[n]; for (int i = 0; i < n; i++) w[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n);
        double[] re = new double[n], im = new double[n], phPrec = new double[K], phSyn = new double[K];
        boolean premier = true; double posPrec = 0;
        for (int f = 0; ; f++) {
            double pos = f * ha; int ip = (int) Math.round(pos);
            if (ip >= x.length) break;
            for (int i = 0; i < n; i++) { int j = ip + i - n / 2; re[i] = j >= 0 && j < x.length ? x[j] / 32768.0 * w[i] : 0; im[i] = 0; }
            Fft.transformer(re, im);
            double haReel = premier ? ha : Math.round(pos) - Math.round(posPrec); if (haReel <= 0) haReel = ha;
            for (int k = 0; k < K; k++) {
                double mg = Math.hypot(re[k], im[k]), ph = Math.atan2(im[k], re[k]);
                double om = 2 * Math.PI * k / n;
                if (premier) phSyn[k] = ph;
                else {
                    double d = ph - phPrec[k] - om * haReel; d -= 2 * Math.PI * Math.round(d / (2 * Math.PI));
                    phSyn[k] += (om + d / haReel) * hs;
                }
                phPrec[k] = ph; re[k] = mg * Math.cos(phSyn[k]); im[k] = mg * Math.sin(phSyn[k]);
            }
            inverse(re, im);
            int o = f * hs - n / 2;
            for (int i = 0; i < n; i++) { int j = o + i; if (j >= 0 && j < sortie) { y[j] += (float) (re[i] * w[i]); poids[j] += (float) (w[i] * w[i]); } }
            premier = false; posPrec = pos;
        }
        for (int i = 0; i < sortie; i++) if (poids[i] > 1e-3) y[i] /= poids[i]; else y[i] = 0;
        // rééchantillonnage : lire y p fois plus vite (la hauteur monte de « demiTons », la durée revient à « duree »)
        int m = (int) (x.length * duree); float[] z = new float[m];
        for (int i = 0; i < m; i++) { double q = i * p; int a = (int) q; if (a + 1 >= sortie) break; double fr = q - a; z[i] = (float) (y[a] * (1 - fr) + y[a + 1] * fr); }
        return z;
    }

    // ---------- 4 : assembler ----------

    public static Resultat creer(Piste voix, Piste instru, Suivi suivi) {
        if (voix.bpm <= 0 || instru.bpm <= 0) throw new IllegalArgumentException("Tempo inconnu : analyse les deux morceaux d'abord.");
        double bv = bpmVoisin(voix.bpm, instru.bpm), rho = bv / instru.bpm;       // durée de la voix ×(bv/bi)
        int dt = demiTons(voix, instru);
        if (suivi != null) suivi.pct(1);
        short[] v = separer(voix, true, null, suivi, 1, 40);
        short[] out = new short[instru.pcm.length];
        separer(instru, false, out, suivi, 40, 75);
        if (suivi != null) suivi.pct(76);
        float[] ve = etirer(v, rho, dt);
        if (suivi != null) suivi.pct(92);
        // alignement : le 1er temps de la voix (étiré) tombe sur le 1er temps de l'instru, à une mesure près
        double premV = voix.premierTemps * rho, premI = instru.premierTemps;
        double tpt = instru.tramesParTemps();
        int decal = (int) Math.round(premI - premV);
        while (decal < -tpt * 4 * 64) decal += (int) Math.round(tpt * 4);
        // niveaux : la voix un peu sous l'instru (−4 dB environ sur les passages chantés)
        double eV = 0; int nV = 0; for (int i = 0; i < ve.length; i += 64) { double a = Math.abs(ve[i]); if (a > 0.01) { eV += a * a; nV++; } }
        double eI = 0; int nI = 0; for (int i = 0; i < out.length; i += 128) { double a = Math.abs(out[i]) / 32768.0; if (a > 0.01) { eI += a * a; nI++; } }
        double rV = nV == 0 ? 0 : Math.sqrt(eV / nV), rI = nI == 0 ? 0.1 : Math.sqrt(eI / nI);
        double g = rV < 1e-4 ? 0 : Math.min(8, rI * 0.63 / rV);
        int T = instru.trames;
        for (int j = 0; j < T; j++) {
            int i = j - decal; double a = i >= 0 && i < ve.length ? ve[i] * g : 0;
            for (int ch = 0; ch < 2; ch++) {
                double x = out[2 * j + ch] / 32768.0 * 0.85 + a;
                if (Math.abs(x) > 0.8) x = Math.signum(x) * (0.8 + 0.2 * Math.tanh((Math.abs(x) - 0.8) / 0.2));   // limiteur doux
                out[2 * j + ch] = sat(x * 32767);
            }
        }
        if (suivi != null) suivi.pct(100);
        Piste p = new Piste(out, "Mashup : voix de « " + voix.titre + " » sur « " + instru.titre + " »", "ia:mashup:" + System.nanoTime());
        p.bpm = instru.bpm; p.premierTemps = instru.premierTemps; p.tonalite = instru.tonalite; p.tonaliteCamelot = instru.tonaliteCamelot; p.mineur = instru.mineur;
        String r = String.format(java.util.Locale.FRANCE, "voix %s de %+d demi-ton(s), tempo %.1f → %.1f BPM", dt == 0 ? "gardée" : "transposée", dt, voix.bpm, instru.bpm);
        if (Math.abs(rho - 1) > 0.2) r += " · grand écart de tempo : la voix peut sonner étirée";
        if (g == 0) r += " · aucune voix trouvée au centre du morceau";
        return new Resultat(p, dt, rho, r);
    }
}
