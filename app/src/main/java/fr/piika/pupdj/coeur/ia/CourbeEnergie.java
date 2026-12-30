package fr.piika.pupdj.coeur.ia;

/**
 * La courbe d'énergie d'un set, comme en festival : échauffement, montée, pic, fin.
 * Elle donne, à chaque moment du set, l'énergie et le tempo visés. Le pilote s'en sert
 * pour choisir les morceaux et faire monter le tempo doucement (toutes les platines ensemble).
 */
public final class CourbeEnergie {
    public enum Phase { ECHAUFFEMENT, MONTEE, PIC, FIN }
    /** Durée du set en minutes, tempo de départ et tempo au pic. */
    public volatile double minutes = 60, bpmDepart = 124, bpmPic = 132;
    /** Vitesse maximale de changement de tempo, en BPM par minute (pour que personne ne l'entende). */
    public volatile double glisseMax = 0.6;
    /** De combien le tempo monte entre le départ et le pic (BPM). */
    public volatile double hausse = 8;

    public Phase phase(double minutesEcoulees) {
        double f = minutesEcoulees / Math.max(1, minutes);
        return f < 0.2 ? Phase.ECHAUFFEMENT : f < 0.6 ? Phase.MONTEE : f < 0.85 ? Phase.PIC : Phase.FIN;
    }

    /** Énergie visée 0 … 1. */
    public double energie(double minutesEcoulees) {
        double f = Math.max(0, Math.min(1, minutesEcoulees / Math.max(1, minutes)));
        if (f < 0.2) return 0.3 + 0.1 * (f / 0.2);
        if (f < 0.6) return 0.4 + 0.5 * ((f - 0.2) / 0.4);
        if (f < 0.85) return 0.9 + 0.1 * Math.sin((f - 0.6) / 0.25 * Math.PI);
        return 0.9 - 0.4 * ((f - 0.85) / 0.15);
    }

    /** Tempo visé : départ pendant l'échauffement, monte jusqu'au pic, redescend un peu à la fin. */
    public double bpm(double minutesEcoulees) {
        double f = Math.max(0, Math.min(1, minutesEcoulees / Math.max(1, minutes)));
        if (f < 0.2) return bpmDepart;
        if (f < 0.6) return bpmDepart + (bpmPic - bpmDepart) * ((f - 0.2) / 0.4);
        if (f < 0.85) return bpmPic;
        return bpmPic - (bpmPic - bpmDepart) * 0.3 * ((f - 0.85) / 0.15);
    }

    /** Facteur de vitesse à appliquer maintenant (glissement doux vers le tempo visé), pendant dt secondes. */
    public double facteur(double bpmActuel, double minutesEcoulees, double dtSecondes) {
        if (bpmActuel <= 0) return 1;
        double cible = bpm(minutesEcoulees), pas = glisseMax * dtSecondes / 60;
        double d = Math.max(-pas, Math.min(pas, cible - bpmActuel));
        if (Math.abs(cible - bpmActuel) < 0.05) return 1;
        return (bpmActuel + d) / bpmActuel;
    }
}
