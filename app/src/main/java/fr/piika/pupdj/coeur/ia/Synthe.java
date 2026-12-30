package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Petit synthé « lead » (deux dents de scie désaccordées + filtre + enveloppe)
 * pour ÉCOUTER les mélodies inventées par l'IA, et les charger sur une platine.
 * Option : grosse caisse sur chaque temps, pour caler la mélodie dans le mix.
 */
public final class Synthe {
    public static Piste rendre(int[] jetons, double bpm, boolean grosseCaisse, String titre) {
        int fe = Piste.FE; double pas = fe * 60.0 / bpm / 4;
        int trames = (int) (jetons.length * pas) + fe / 2;
        float[] l = new float[trames], r = new float[trames];
        double ph1 = 0, ph2 = 0, lp = 0, env = 0, freq = 0; int note = -1;
        for (int s = 0; s < jetons.length; s++) {
            int j = jetons[s];
            if (j >= Melodie.PREMIERE_NOTE) { note = Melodie.midiDuJeton(j); freq = 440 * Math.pow(2, (note - 69) / 12.0); env = 1; }
            else if (j == Melodie.SILENCE) note = -1;
            int d = (int) (s * pas), f = (int) ((s + 1) * pas);
            for (int i = d; i < f && i < trames; i++) {
                double cible = note >= 0 ? 1 : 0;
                env += (cible * (0.55 + 0.45 * env) - env) * (note >= 0 ? 0.0006 : 0.004);
                ph1 += freq / fe; ph1 -= Math.floor(ph1); ph2 += freq * 1.006 / fe; ph2 -= Math.floor(ph2);
                double x = (2 * ph1 - 1) + (2 * ph2 - 1);
                double coupure = 0.05 + 0.25 * env;
                lp += coupure * (x - lp);
                double v = lp * env * 0.28;
                l[i] += (float) v; r[i] += (float) v;
            }
        }
        if (grosseCaisse) {
            double temps = fe * 60.0 / bpm;
            for (double t0 = 0; t0 < trames; t0 += temps) {
                double ph = 0;
                for (int i = 0; i < fe / 4 && t0 + i < trames; i++) {
                    double tt = i / (double) fe, f = 45 + 120 * Math.exp(-tt * 35);
                    ph += f / fe; double v = Math.sin(2 * Math.PI * ph) * Math.exp(-tt * 9) * 0.7;
                    int k = (int) t0 + i; l[k] += (float) v; r[k] += (float) v;
                }
            }
        }
        short[] pcm = new short[trames * 2];
        for (int i = 0; i < trames; i++) {
            pcm[2 * i] = (short) Math.max(-32767, Math.min(32767, l[i] * 32767));
            pcm[2 * i + 1] = (short) Math.max(-32767, Math.min(32767, r[i] * 32767));
        }
        Piste p = new Piste(pcm, titre, "ia:" + titre);
        p.bpm = bpm; p.premierTemps = 0;
        return p;
    }
}
