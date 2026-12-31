package fr.piika.pupdj.coeur.ia;

/**
 * Mode battle : toi et l'IA, chacun votre tour, 16 mesures chacun (réglable).
 * Les tours suivent l'horloge de la table (en temps), donc ils tombent toujours sur une mesure.
 * Pendant ton tour, l'IA ne touche à rien (sauf le filet : la musique n'est jamais coupée).
 * Pendant le sien, elle répond : nouveau morceau, gestes, effets.
 * Chaque enchaînement est noté par la même oreille (calage, trou de son, saturation, tonalités) :
 * le score compte les points de chacun. Sans Android : testable.
 */
public final class Battle {
    public enum Joueur { TOI, IA }

    public volatile boolean actif;
    public volatile int mesuresParTour = 16;
    public volatile Joueur premier = Joueur.TOI;
    private double debut;          // horloge au départ (en temps), calée sur une mesure
    private int dernierTour = -1;
    private double pointsToi, pointsIA; private int notesToi, notesIA;

    /** Démarre la battle à l'horloge donnée : le 1er tour commence à la prochaine mesure. */
    public synchronized void demarrer(double horloge) {
        debut = Math.ceil(horloge / 4 - 1e-9) * 4; dernierTour = -1; pointsToi = pointsIA = 0; notesToi = notesIA = 0; actif = true;
    }
    public synchronized void arreter() { actif = false; }

    private double tempsParTour() { return Math.max(1, mesuresParTour) * 4.0; }

    /** Numéro du tour (−1 avant le départ). */
    public synchronized int tour(double horloge) { return horloge < debut ? -1 : (int) Math.floor((horloge - debut) / tempsParTour()); }

    /** Qui a la main ? Avant le 1er tour, c'est encore celui qui jouait (l'IA si elle pilotait). */
    public synchronized Joueur qui(double horloge) {
        int t = tour(horloge); if (t < 0) return Joueur.IA;
        return (t % 2 == 0) == (premier == Joueur.TOI) ? Joueur.TOI : Joueur.IA;
    }

    /** Temps restant dans le tour en cours. */
    public synchronized double reste(double horloge) {
        if (horloge < debut) return debut - horloge;
        double d = (horloge - debut) % tempsParTour(); return tempsParTour() - d;
    }

    /** Vrai une seule fois, au premier appel après le début d'un nouveau tour. */
    public synchronized boolean nouveauTour(double horloge) {
        int t = tour(horloge); if (t < 0 || t == dernierTour) return false;
        dernierTour = t; return true;
    }

    /** Une note (0..1) pour un enchaînement fait par l'un ou l'autre. */
    public synchronized void noter(Joueur j, double score) {
        double s = Math.max(0, Math.min(1, score));
        if (j == Joueur.TOI) { pointsToi += s; notesToi++; } else { pointsIA += s; notesIA++; }
    }

    /** Points sur 100 par enchaînement (moyenne), −1 si personne n'a encore été noté. */
    public synchronized int moyenne(Joueur j) {
        int n = j == Joueur.TOI ? notesToi : notesIA; if (n == 0) return -1;
        return (int) Math.round((j == Joueur.TOI ? pointsToi : pointsIA) / n * 100);
    }

    /** « Toi 82 · IA 76 » ; les tours où personne n'a enchaîné ne comptent pas. */
    public synchronized String score() {
        int a = moyenne(Joueur.TOI), b = moyenne(Joueur.IA);
        return "Toi " + (a < 0 ? "–" : a) + " · IA " + (b < 0 ? "–" : b);
    }
}
