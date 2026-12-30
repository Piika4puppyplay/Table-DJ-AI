package fr.piika.pupdj.coeur.analyse;

/**
 * Détection du tempo (BPM) et du premier temps.
 * Méthode : enveloppe d'attaques (flux d'énergie, graves renforcés),
 * autocorrélation sur 70–180 BPM avec préférence douce autour de 125,
 * puis peigne pour trouver la phase des temps.
 */
public final class Tempo {
    public static final class Resultat {
        public final double bpm, premierTemps, confiance;
        Resultat(double b, double p, double c) { bpm = b; premierTemps = p; confiance = c; }
    }

    private static final int SAUT = 441; // 10 ms à 44,1 kHz

    public static Resultat analyser(float[] mono, int fe) {
        int saut = SAUT * fe / 44100, nb = mono.length / saut;
        if (nb < 400) return new Resultat(0, 0, 0);
        // graves renforcés : passe-bas à un pôle (~150 Hz) mélangé au signal entier
        double a = Math.exp(-2 * Math.PI * 150.0 / fe), lp = 0;
        double[] energie = new double[nb];
        for (int b = 0; b < nb; b++) {
            double eb = 0, ep = 0;
            for (int i = b * saut, f = i + saut; i < f; i++) {
                lp = a * lp + (1 - a) * mono[i]; eb += lp * lp; ep += mono[i] * mono[i];
            }
            energie[b] = Math.log1p(1000 * (eb * 3 + ep));
        }
        double[] env = new double[nb];
        for (int b = 1; b < nb; b++) env[b] = Math.max(0, energie[b] - energie[b - 1]);
        // retirer la moyenne locale (≈ 1 s)
        double[] cumul = new double[nb + 1];
        for (int b = 0; b < nb; b++) cumul[b + 1] = cumul[b] + env[b];
        for (int b = 0; b < nb; b++) {
            int d = Math.max(0, b - 50), f = Math.min(nb, b + 50);
            env[b] = Math.max(0, env[b] - (cumul[f] - cumul[d]) / (f - d));
        }
        double tauxImages = fe / (double) saut; // 100 images par seconde
        int lagMin = (int) (tauxImages * 60 / 180), lagMax = (int) (tauxImages * 60 / 70) + 1;
        double[] ac = new double[lagMax + 2];
        for (int lag = lagMin - 1; lag <= lagMax + 1; lag++) {
            double s = 0;
            for (int b = lag; b < nb; b++) s += env[b] * env[b - lag];
            ac[lag] = s / (nb - lag);
        }
        int meilleur = -1; double score = -1, total = 0;
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double bpm = tauxImages * 60 / lag;
            double pref = Math.exp(-0.5 * Math.pow(Math.log(bpm / 125.0) / 0.35, 2));
            // renfort des multiples (double et 4 temps) : un vrai tempo résonne aussi à 2× et 4×
            double s = ac[lag] + 0.5 * at(ac, env, 2 * lag) + 0.25 * at(ac, env, 4 * lag);
            s *= 0.6 + 0.4 * pref; total += s;
            if (s > score) { score = s; meilleur = lag; }
        }
        if (meilleur < 0 || score <= 0) return new Resultat(0, 0, 0);
        // affinage parabolique
        double y0 = ac[meilleur - 1], y1 = ac[meilleur], y2 = ac[meilleur + 1];
        double dec = (y0 - 2 * y1 + y2) != 0 ? 0.5 * (y0 - y2) / (y0 - 2 * y1 + y2) : 0;
        double periode = meilleur + Math.max(-0.5, Math.min(0.5, dec));
        double bpm = tauxImages * 60 / periode;
        // Affinage fin (±1,5 BPM au centième) : le peigne sur tout le morceau est bien plus précis
        // que l'autocorrélation, car l'erreur s'accumule sur des centaines de temps.
        double bpmFin = bpm, meilleurPeigne = -1;
        for (double b = bpm - 1.5; b <= bpm + 1.5; b += 0.01) {
            double per = tauxImages * 60 / b, best = 0;
            for (int ph = 0; ph < 8; ph++) {
                double o = ph * per / 8, s = 0;
                for (double x = o; x < nb - 1; x += per) { int i0 = (int) x; double f = x - i0; s += env[i0] * (1 - f) + env[i0 + 1] * f; }
                if (s > best) best = s;
            }
            if (best > meilleurPeigne) { meilleurPeigne = best; bpmFin = b; }
        }
        bpm = bpmFin;
        // arrondi au centième, puis au BPM entier si très proche (musique électronique)
        if (Math.abs(bpm - Math.round(bpm)) < 0.12) bpm = Math.round(bpm);
        periode = tauxImages * 60 / bpm;
        // phase : peigne sur l'enveloppe
        int nPhases = (int) Math.ceil(periode); double bestP = 0, bestS = -1;
        for (int ph = 0; ph < nPhases; ph++) {
            double s = 0;
            for (double x = ph; x < nb; x += periode) s += env[(int) x];
            if (s > bestS) { bestS = s; bestP = ph; }
        }
        double premier = bestP * saut;
        double conf = Math.min(1, score / (total / (lagMax - lagMin + 1)) / 4);
        return new Resultat(Math.round(bpm * 100) / 100.0, premier, conf);
    }

    private static double at(double[] ac, double[] env, int lag) {
        if (lag < ac.length) return ac[lag];
        if (lag >= env.length) return 0;
        double s = 0; for (int b = lag; b < env.length; b++) s += env[b] * env[b - lag];
        return s / (env.length - lag);
    }
}
