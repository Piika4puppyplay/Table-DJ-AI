package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.platine.Enchaineur;
import java.util.*;

/**
 * Le cerveau du pilote automatique : choisit le morceau suivant et le style
 * d'enchaînement, avec les mêmes goûts que la mémoire de mix (tempo proche,
 * tonalités voisines, ce que tu as aimé), un peu de hasard pour varier, et
 * jamais deux fois le même morceau dans une séance.
 */
public final class PiloteChoix {
    public static final class Candidat {
        public final String source; public final double bpm; public final int camelot; public final boolean mineur;
        public Candidat(String s, double b, int c, boolean m) { source = s; bpm = b; camelot = c; mineur = m; }
        public boolean analyse() { return bpm > 0; }
    }

    /** Renvoie le meilleur candidat (ou null s'il n'y en a aucun de neuf). */
    public static Candidat suivant(MemoireMix mem, double bpm, int camelot, boolean mineur, List<Candidat> tous, Set<String> dejaJoues, Random r) {
        return suivant(mem, bpm, camelot, mineur, tous, dejaJoues, r, 0);
    }

    /** bpmVise > 0 : la courbe d'énergie veut ce tempo, les morceaux proches gagnent des points. */
    public static Candidat suivant(MemoireMix mem, double bpm, int camelot, boolean mineur, List<Candidat> tous, Set<String> dejaJoues, Random r, double bpmVise) {
        Candidat best = null; double score = -1;
        for (Candidat c : tous) {
            if (dejaJoues.contains(c.source)) continue;
            double n;
            if (!c.analyse() || bpm <= 0) n = 0.45; // inconnu : pas encore analysé, on le découvre
            else {
                int d = Tonalite.distanceCamelot(camelot, mineur, c.camelot, c.mineur);
                Enchaineur.Style s = mem.meilleurStyle(bpm, c.bpm, d);
                n = mem.note(MemoireMix.caracteristiques(bpm, c.bpm, d, s));
            }
            if (bpmVise > 0 && c.analyse()) n += 0.25 * Math.max(0, 1 - Math.abs(c.bpm - bpmVise) / 8);
            n += r.nextDouble() * 0.15;
            if (n > score) { score = n; best = c; }
        }
        return best;
    }

    /**
     * Point de sortie : la dernière fin de phrase de 32 temps qui laisse le temps
     * de finir l'enchaînement avant la fin du morceau (et après la position actuelle).
     */
    public static double pointSortie(double trames, double premierTemps, double tramesParTemps, double position, Enchaineur.Style style) {
        if (tramesParTemps <= 0) return -1;
        double phrase = 32 * tramesParTemps, marge = (style.temps + 8) * tramesParTemps;
        double limite = trames - marge;
        double x = premierTemps + Math.floor((limite - premierTemps) / phrase) * phrase - style.temps * tramesParTemps;
        if (x <= position + 4 * tramesParTemps) x = premierTemps + Math.ceil((position - premierTemps) / (8 * tramesParTemps) + 1) * 8 * tramesParTemps;
        return x < limite ? x : -1;
    }
}
