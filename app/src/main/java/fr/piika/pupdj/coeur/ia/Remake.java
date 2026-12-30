package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import java.util.Random;

/**
 * « Refaire une mélodie à partir d'une musique existante ».
 * On part de la mélodie entendue dans un morceau (jetons YIN calés sur la grille)
 * et l'IA mélodie la rejoue à sa façon :
 *  - le RYTHME de l'original est gardé (les notes tombent aux mêmes endroits) ;
 *  - la HAUTEUR de chaque note est tirée par l'IA, tirée vers la note d'origine
 *    selon la « fidélité » (1 = presque la même, 0 = l'IA invente sur le même rythme) ;
 *  - les notes restent dans la gamme du morceau si elle est connue.
 * Rien de l'audio d'origine n'est copié : seules des notes en sortent.
 */
public final class Remake {
    private Remake() {}

    /**
     * @param original jetons de la mélodie d'origine (Melodie.jetons)
     * @param fidelite 0..1
     * @param tonique 0..11 ou -1 si inconnue
     */
    public static int[] refaire(ReseauMelodie ia, int[] original, double fidelite, double temperature, int tonique, boolean mineur, long graine) {
        Random r = new Random(graine);
        int n = original.length, C = ReseauMelodie.CONTEXTE, J = Melodie.NB_JETONS;
        int[] sortie = new int[n];
        int[] ctx = new int[C]; java.util.Arrays.fill(ctx, Melodie.SILENCE);
        int[] gamme = mineur ? new int[]{0, 2, 3, 5, 7, 8, 10} : new int[]{0, 2, 4, 5, 7, 9, 11};
        double f = Math.max(0, Math.min(1, fidelite));
        int derniere = -1;
        for (int s = 0; s < n; s++) {
            int o = original[s], choix;
            if (o == Melodie.TENUE) choix = derniere >= 0 ? Melodie.TENUE : Melodie.SILENCE;
            else if (o == Melodie.SILENCE) choix = Melodie.SILENCE;
            else {
                // une note à cet endroit : l'IA choisit laquelle, tirée vers la note d'origine
                float[] p = ia.predire(ctx);
                double[] q = new double[J]; double somme = 0;
                for (int k = Melodie.PREMIERE_NOTE; k < J; k++) {
                    if (tonique >= 0 && !dansGamme(Melodie.midiDuJeton(k), tonique, gamme)) continue;
                    double v = Math.pow(Math.max(1e-9, p[k]), (1 - f) / Math.max(0.05, temperature));
                    // attraction vers la note d'origine (ou son octave) : plus la fidélité est haute, plus elle domine
                    int ecart = Math.min(Math.abs(k - o), Math.abs(Math.abs(k - o) - 12) + 1);
                    q[k] = v * Math.exp(-f * 1.5 * ecart * ecart);
                    somme += q[k];
                }
                if (somme <= 0) choix = o;
                else {
                    double x = r.nextDouble() * somme; choix = o;
                    for (int k = 0; k < J; k++) { x -= q[k]; if (x <= 0 && q[k] > 0) { choix = k; break; } }
                }
            }
            sortie[s] = choix;
            if (choix >= Melodie.PREMIERE_NOTE) derniere = choix; else if (choix == Melodie.SILENCE) derniere = -1;
            System.arraycopy(ctx, 1, ctx, 0, C - 1); ctx[C - 1] = choix;
        }
        return sortie;
    }

    static boolean dansGamme(int midi, int tonique, int[] gamme) {
        int pc = ((midi - tonique) % 12 + 12) % 12;
        for (int g : gamme) if (g == pc) return true;
        return false;
    }

    /** Garde le passage le plus chantant (le plus de notes) de « pas » pas, pour ne pas refaire 5 minutes de silence. */
    public static int[] meilleurPassage(int[] j, int pas) {
        if (j.length <= pas) return j.clone();
        int best = 0, nb = 0;
        for (int i = 0; i < pas; i++) if (j[i] >= Melodie.PREMIERE_NOTE) nb++;
        int max = nb;
        for (int d = 16; d + pas <= j.length; d += 16) {             // on avance d'une mesure
            for (int i = d - 16; i < d; i++) if (j[i] >= Melodie.PREMIERE_NOTE) nb--;
            for (int i = d + pas - 16; i < d + pas; i++) if (j[i] >= Melodie.PREMIERE_NOTE) nb++;
            if (nb > max) { max = nb; best = d; }
        }
        int[] out = new int[pas]; System.arraycopy(j, best, out, 0, pas); return out;
    }
}
