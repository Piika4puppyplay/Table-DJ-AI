package fr.piika.pupdj.coeur.voix;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.platine.Piste;
import java.util.List;

/**
 * Fait « chanter » une voix fournie sur une mélodie : chaque note de la mélodie
 * prend le bout de voix suivant (syllabe), mis à la hauteur de la note et à sa
 * durée (PSOLA). L'octave est choisie près de la voix d'origine pour rester naturelle.
 * C'est un effet de type voix accordée / vocoder, pas une vraie chanteuse : il ne crée
 * pas de nouveaux mots. Sans Android : testable.
 */
public final class Chanteur {
    private Chanteur() { }

    /**
     * @param voix voix d'origine (stéréo entrelacée, 44,1 kHz)
     * @param bouts ses bouts (Decoupeur), dans l'ordre où ils seront chantés (en boucle)
     * @param jetons mélodie, un jeton Melodie par double-croche
     */
    public static Piste chanter(short[] voix, List<Decoupeur.Bout> bouts, int[] jetons, double bpm, String titre) {
        int fe = Piste.FE;
        double pas = fe * 60.0 / bpm / 4;
        int total = (int) Math.ceil(jetons.length * pas) + fe / 4;
        float[] sortie = new float[total];
        if (bouts.isEmpty()) return piste(sortie, titre, bpm);
        int b = 0;
        for (int i = 0; i < jetons.length; i++) {
            if (jetons[i] < Melodie.PREMIERE_NOTE) continue;
            int duree = 1; while (i + duree < jetons.length && jetons[i + duree] == Melodie.TENUE) duree++;
            Decoupeur.Bout bt = bouts.get(b++ % bouts.size());
            float[] x = new float[bt.longueur()];
            for (int k = 0; k < x.length; k++) x[k] = (voix[2 * (bt.debut + k)] + voix[2 * (bt.debut + k) + 1]) / 65536f;
            double f0 = Psola.hauteurMediane(x, fe);
            int midi = Melodie.midiDuJeton(jetons[i]);
            if (f0 > 0) {
                double midiVoix = 69 + 12 * Math.log(f0 / 440) / Math.log(2);
                while (midi - midiVoix > 6) midi -= 12;
                while (midiVoix - midi > 6) midi += 12;
            }
            double hz = 440 * Math.pow(2, (midi - 69) / 12.0);
            int n = (int) (duree * pas * 0.94);
            n = Math.min(n, x.length * 3);                                   // au-delà, la voix s'étire trop
            float[] y = Psola.transformer(x, fe, f0 > 0 ? hz : 0, n);
            int debut = (int) Math.round(i * pas), fondu = fe * 5 / 1000;
            for (int k = 0; k < y.length && debut + k < total; k++) {
                double g = Math.min(1, Math.min((k + 1) / (double) fondu, (y.length - k) / (double) fondu));
                sortie[debut + k] += (float) (y[k] * g);
            }
        }
        return piste(sortie, titre, bpm);
    }

    private static Piste piste(float[] m, String titre, double bpm) {
        float pic = 1e-6f; for (float v : m) pic = Math.max(pic, Math.abs(v));
        double g = pic > 0.9 ? 0.9 / pic : 1;
        short[] pcm = new short[m.length * 2];
        for (int i = 0; i < m.length; i++) { short v = Decoupeur.sat(m[i] * g); pcm[2 * i] = v; pcm[2 * i + 1] = v; }
        Piste p = new Piste(pcm, titre, "ia:voix");
        p.bpm = bpm; p.premierTemps = 0;
        return p;
    }
}
