package fr.piika.pupdj.coeur.analyse;

import java.util.ArrayList;
import java.util.List;

/**
 * Extraction de mélodie depuis l'audio (suivi de hauteur YIN) puis mise en
 * grille au double-croche, grâce au tempo et au premier temps.
 *
 * Jetons (communs à toute l'IA mélodie) :
 *   0 = silence, 1 = note tenue, 2..49 = attaque de la note MIDI 36..83 (do2 → si5).
 *
 * Limite honnête : fiable sur une mélodie claire (lead, voix, piano seul) ;
 * sur un mix complet, seules les notes dominantes ressortent.
 */
public final class Melodie {
    public static final int SILENCE = 0, TENUE = 1, PREMIERE_NOTE = 2, NB_NOTES = 48, NB_JETONS = 50;
    public static final int MIDI_BAS = 36;

    public static int jetonNote(int midi) {
        while (midi < MIDI_BAS) midi += 12;
        while (midi >= MIDI_BAS + NB_NOTES) midi -= 12;
        return PREMIERE_NOTE + midi - MIDI_BAS;
    }
    public static int midiDuJeton(int j) { return j >= PREMIERE_NOTE ? MIDI_BAS + j - PREMIERE_NOTE : -1; }

    /** Hauteur (Hz) de chaque trame de 256 échantillons à fe/4, 0 = pas de note claire. */
    public static double[] hauteurs(float[] mono, int fe) {
        int r = 4; double fe2 = fe / (double) r; int n = mono.length / r;
        float[] x = new float[n];
        // Passe-haut (2 × 1er ordre, 160 Hz) : la grosse caisse et la basse ne masquent plus la mélodie.
        double a = Math.exp(-2 * Math.PI * 160.0 / fe), hx1 = 0, hy1 = 0, hx2 = 0, hy2 = 0;
        for (int i = 0, k = 0; i < n; i++) {
            double acc = 0;
            for (int q = 0; q < r; q++, k++) {
                double v = mono[k]; hy1 = a * (hy1 + v - hx1); hx1 = v; hy2 = a * (hy2 + hy1 - hx2); hx2 = hy1; acc += hy2;
            }
            x[i] = (float) (acc / r);
        }
        int W = 512, saut = 256, tauMin = (int) (fe2 / 1000), tauMax = (int) (fe2 / 70);
        int nb = Math.max(0, (n - W - tauMax) / saut);
        double[] h = new double[nb]; double[] d = new double[tauMax + 2];
        for (int t = 0; t < nb; t++) {
            int o = t * saut; double rms = 0;
            for (int i = 0; i < W; i++) rms += x[o + i] * x[o + i];
            if (Math.sqrt(rms / W) < 0.01) continue;
            d[0] = 1; double cumul = 0; int trouve = -1;
            for (int tau = 1; tau <= tauMax; tau++) {
                double s = 0;
                for (int i = 0; i < W; i++) { double v = x[o + i] - x[o + i + tau]; s += v * v; }
                cumul += s; d[tau] = cumul > 0 ? s * tau / cumul : 1;
                if (tau >= tauMin && trouve < 0 && d[tau] < 0.15) {
                    while (tau + 1 <= tauMax) { // descendre jusqu'au creux
                        double s2 = 0; for (int i = 0; i < W; i++) { double v = x[o + i] - x[o + i + tau + 1]; s2 += v * v; }
                        double d2 = (cumul + s2) > 0 ? s2 * (tau + 1) / (cumul + s2) : 1;
                        if (d2 < d[tau]) { tau++; cumul += s2; d[tau] = d2; } else break;
                    }
                    trouve = tau; break;
                }
            }
            if (trouve > 0) {
                double y0 = d[trouve - 1], y1 = d[trouve], y2 = trouve + 1 <= tauMax ? d[trouve + 1] : y1;
                double den = y0 - 2 * y1 + y2, dec = den != 0 ? 0.5 * (y0 - y2) / den : 0;
                h[t] = fe2 / (trouve + Math.max(-0.5, Math.min(0.5, dec)));
            }
        }
        return h;
    }

    /** Mélodie en jetons, un par double-croche. */
    public static int[] jetons(float[] mono, int fe, double bpm, double premierTemps) {
        if (bpm <= 0) return new int[0];
        double[] h = hauteurs(mono, fe);
        double tramesParImage = 256.0 * 4; // en échantillons d'origine
        double pas = fe * 60.0 / bpm / 4;   // une double-croche
        int nbPas = (int) ((mono.length - premierTemps) / pas);
        List<Integer> sortie = new ArrayList<>(); int precedente = -1;
        for (int p = 0; p < nbPas; p++) {
            double debut = premierTemps + p * pas, fin = debut + pas;
            int[] votes = new int[128]; int total = 0, avecNote = 0;
            for (int im = (int) (debut / tramesParImage); im < Math.min(h.length, (int) (fin / tramesParImage)); im++) {
                total++;
                if (h[im] <= 0) continue;
                int midi = (int) Math.round(69 + 12 * Math.log(h[im] / 440) / Math.log(2));
                if (midi >= 0 && midi < 128) { votes[midi]++; avecNote++; }
            }
            if (total == 0 || avecNote * 3 < total) { sortie.add(SILENCE); precedente = -1; continue; }
            int best = 0; for (int m = 1; m < 128; m++) if (votes[m] > votes[best]) best = m;
            sortie.add(best == precedente ? TENUE : jetonNote(best)); precedente = best;
        }
        int[] r = new int[sortie.size()]; for (int i = 0; i < r.length; i++) r[i] = sortie.get(i); return r;
    }

    /** Transpose une suite de jetons de d demi-tons (les notes hors plage sont repliées d'une octave). */
    public static int[] transposer(int[] j, int d) {
        int[] r = new int[j.length];
        for (int i = 0; i < j.length; i++) r[i] = j[i] >= PREMIERE_NOTE ? jetonNote(midiDuJeton(j[i]) + d) : j[i];
        return r;
    }

    /** Une suite contient-elle assez de notes pour servir d'exemple ? */
    public static boolean utile(int[] j) {
        int notes = 0; for (int x : j) if (x >= PREMIERE_NOTE) notes++;
        return notes >= 8;
    }
}
