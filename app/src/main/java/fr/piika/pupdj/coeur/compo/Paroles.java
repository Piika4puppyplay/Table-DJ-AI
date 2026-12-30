package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.ia.Compositeur;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.voix.Chanteur;
import fr.piika.pupdj.coeur.voix.Decoupeur;
import java.util.List;

/**
 * Paroles facultatives d'un morceau composé : la voix (ton micro ou une voix du téléphone)
 * est découpée en syllabes puis chante le thème aux endroits « chantés » du morceau
 * (la pause et le second drop, comme dans un vrai morceau). Sans Android : testable.
 */
public final class Paroles {
    private Paroles() { }

    /** Nombre de syllabes à peu près (pour régler la finesse de la découpe). */
    public static int syllabes(String texte) {
        int n = 0; boolean voyelle = false; char avant = ' ';
        for (char c : java.text.Normalizer.normalize(texte.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD).toCharArray()) {
            boolean v = "aeiouy".indexOf(c) >= 0 && !(c == 'u' && avant == 'q');   // le u de « qu » ne se chante pas
            if (v && !voyelle) n++;
            if (c != '\u0301' && c != '\u0300' && c != '\u0302') avant = c;
            if (Character.isLetter(c)) voyelle = v; else if (c != '\u0301' && c != '\u0300' && c != '\u0302') voyelle = false;
        }
        return n;
    }

    /** La partie chantée : le thème du lead, seulement dans la pause et le second drop. */
    public static int[] partieChantee(Compositeur.Partition p) {
        int[] j = new int[p.lead.length]; java.util.Arrays.fill(j, Melodie.SILENCE);
        int drops = 0; Compositeur.Section prec = null;
        for (int m = 0; m < p.mesures(); m++) {
            Compositeur.Section s = p.sections[m];
            if (s == Compositeur.Section.DROP && prec != Compositeur.Section.DROP) drops++;
            prec = s;
            if (s == Compositeur.Section.PAUSE || (s == Compositeur.Section.DROP && drops >= 2)) System.arraycopy(p.lead, m * 16, j, m * 16, 16);
        }
        return j;
    }

    /** Le morceau avec la voix qui chante dessus. */
    public static Piste chanter(Piste morceau, Compositeur.Partition p, short[] voix, double finesse) {
        float[] mono = new float[voix.length / 2];
        for (int i = 0; i < mono.length; i++) mono[i] = (voix[2 * i] + voix[2 * i + 1]) / 65536f;
        List<Decoupeur.Bout> bouts = Decoupeur.decouper(mono, Piste.FE, finesse);
        if (bouts.isEmpty()) return null;
        Piste chant = Chanteur.chanter(voix, bouts, partieChantee(p), p.bpm, "chant");
        return RenduStyle.ajouterVoix(morceau, chant.pcm, 0, 0.75);
    }
}
