package fr.piika.pupdj.coeur.ia;

/**
 * Micro de salle : l'IA écoute la foule avec le micro du téléphone et adapte l'énergie.
 *
 * Le micro entend surtout la musique. On compare donc le niveau du micro à celui de la
 * sortie de la table : ce qui dépasse ce que la musique explique, c'est la salle (cris,
 * applaudissements, chant de la foule). Une référence lente (quelques minutes) donne le
 * « normal » de la soirée ; la chaleur est l'écart récent à ce normal.
 * Limite honnête : téléphone collé à l'enceinte = la foule est noyée, la chaleur reste à 0.
 * Rien n'est enregistré ni envoyé : seuls des niveaux sont mesurés. Sans Android : testable.
 */
public final class MicroSalle {
    private double base = Double.NaN, court = Double.NaN, pics; private long mesures;
    /** Chaleur de la salle : −1 (froide) … 0 (normale) … +1 (en feu). */
    public volatile double chaleur;

    private static double db(double x) { return 20 * Math.log10(Math.max(1e-5, x)); }

    /**
     * Une mesure (environ toutes les 100 ms).
     * @param micro niveau RMS du micro (0..1)
     * @param sortie niveau RMS de la sortie de la table (0..1)
     * @param dt secondes depuis la mesure précédente
     */
    public synchronized void mesurer(double micro, double sortie, double dt) {
        if (sortie < 0.003) return;                                  // musique coupée : pas de comparaison possible
        double x = db(micro) - db(sortie);
        mesures++;
        double aBase = 1 - Math.exp(-dt / 180.0), aCourt = 1 - Math.exp(-dt / 8.0), aPic = 1 - Math.exp(-dt / 20.0);
        if (Double.isNaN(base)) { base = x; court = x; }
        // la référence lente n'apprend pas des cris (sinon une salle chaude deviendrait « normale » trop vite)
        base += aBase * (Math.min(x, base + 3) - base);
        court += aCourt * (x - court);
        pics += aPic * ((x > base + 9 ? 1 : 0) - pics);
        if (mesures < 50) { chaleur = 0; return; }                   // ~5 s pour se faire une idée
        double c = (court - base) / 6.0 + pics * 1.5;
        chaleur = Math.max(-1, Math.min(1, c));
    }

    public synchronized void reinitialiser() { base = Double.NaN; court = Double.NaN; pics = 0; mesures = 0; chaleur = 0; }

    /** Combien l'audace de l'IA monte ou descend (−0,25 … +0,25). */
    public double bonusAudace() { return 0.25 * chaleur; }

    public String dire() {
        double c = chaleur;
        return c > 0.6 ? "la salle est en feu 🔥" : c > 0.25 ? "la salle chauffe" : c < -0.5 ? "la salle s'endort" : c < -0.2 ? "la salle est calme" : "la salle est normale";
    }
}
