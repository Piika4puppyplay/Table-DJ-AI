package fr.piika.pupdj.coeur.ia;

import java.util.*;

/**
 * Apprentissage protégé : l'IA apprend sur une COPIE ; le résultat n'est gardé
 * que s'il est sain (poids finis) et ne fait pas nettement pire qu'avant sur
 * des mélodies déjà connues (contrôle « anti-oubli »). Sinon, la version
 * d'avant est gardée et la raison exacte est rendue.
 */
public final class ApprentissageSur {
    public static final class Resultat {
        public final ReseauMelodie garde; public final boolean accepte; public final String raison;
        public final double avant, apres;
        Resultat(ReseauMelodie g, boolean a, String r, double av, double ap) { garde = g; accepte = a; raison = r; avant = av; apres = ap; }
    }

    public static Resultat apprendre(ReseauMelodie actuel, Corpus corpus, List<int[]> nouvelles, int passes, long graine, ReseauMelodie.Suivi suivi) {
        // Contrôle MIS DE CÔTÉ : ces mélodies connues ne servent pas à cet apprentissage,
        // elles mesurent seulement si l'IA les a oubliées.
        List<int[]> connues = corpus.lot(Collections.emptyList(), Integer.MAX_VALUE, graine ^ 0x5DEECE66DL);
        int nc = connues.size() >= 8 ? Math.min(30, connues.size() / 4) : 0;
        List<int[]> controle = new ArrayList<>(connues.subList(0, nc));
        List<int[]> lot = new ArrayList<>(nouvelles);
        List<int[]> revision = connues.subList(nc, connues.size());
        for (int i = 0; i < Math.min(revision.size(), Math.max(20, nouvelles.size() * 2)); i++) lot.add(revision.get(i));
        double avant = controle.isEmpty() ? Double.NaN : actuel.evaluer(controle);
        ReseauMelodie essai = actuel.copie();
        double e;
        try { e = essai.apprendre(lot, passes, 0.02, graine, suivi); }
        catch (RuntimeException ex) { return new Resultat(actuel, false, "Erreur pendant l'apprentissage : " + ex, avant, Double.NaN); }
        if (!essai.sain() || Double.isNaN(e) || Double.isInfinite(e))
            return new Resultat(actuel, false, "Apprentissage raté (valeurs non finies) : l'IA d'avant est gardée.", avant, Double.NaN);
        double apres = controle.isEmpty() ? Double.NaN : essai.evaluer(controle);
        if (!Double.isNaN(avant) && apres > avant * 1.25 + 0.15)
            return new Resultat(actuel, false, String.format(Locale.ROOT, "L'apprentissage lui faisait oublier ce qu'elle savait (erreur %.2f → %.2f) : l'IA d'avant est gardée.", avant, apres), avant, apres);
        return new Resultat(essai, true, "", avant, apres);
    }
}
