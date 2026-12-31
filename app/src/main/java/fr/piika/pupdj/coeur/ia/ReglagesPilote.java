package fr.piika.pupdj.coeur.ia;

/** Tous les réglages du pilote automatique (chaque comportement se règle ou se coupe). */
public final class ReglagesPilote {
    /** Nombre maximum de platines qui jouent en même temps (1 = simple enchaînement, 4 = tout). */
    public volatile int couchesMax = 3;
    /** 0 = sage, 1 = très créatif (fréquence des superpositions, coupures, sorties en plein morceau). */
    public volatile double audace = 0.5;
    /** Ajout temporaire à l'audace (micro de salle, battle) : jamais enregistré. */
    public volatile double bonusAudace;
    public double audaceEffective() { return Math.max(0, Math.min(1, audace + bonusAudace)); }
    public volatile boolean superpositions = true;
    public volatile boolean coupesEnPleinMorceau = true;   // entrer / sortir au milieu des morceaux
    public volatile boolean pausesReprises = true;          // coupures sur le temps puis reprise
    public volatile boolean effetsAuto = true;              // balayage de filtre à la sortie d'une couche
    public volatile boolean laisserJouer = false;           // ne jamais couper avant la fin d'un morceau
    /** Part minimale d'un morceau jouée avant une sortie en plein milieu (0.3 … 0.9). */
    public volatile double partMinimale = 0.6;
    /** L'IA lance aussi les pads du launchpad pendant le set (si elle a appris tes habitudes). */
    public volatile boolean padsIA = true;

    /** Façon d'utiliser les platines : LIBRE (comme avant), AB (platines 1 et 2 au crossfader), ABCD (les 4 à tour de rôle, jusqu'à 4 ensemble). */
    public static final int LIBRE = 0, AB = 1, ABCD = 2;
    public volatile int modePlatines = LIBRE;
    /** Style imposé aux enchaînements du pilote : -1 = l'IA choisit, sinon l'indice dans Enchaineur.Style. */
    public volatile int styleImpose = -1;

    /** Courbe d'énergie du set (échauffement → montée → pic → fin) et tempo qui monte doucement. */
    public final CourbeEnergie courbe = new CourbeEnergie();
    public volatile boolean courbeActive = true;
    /** Faire tomber le drop du morceau suivant pile à la fin de l'enchaînement, avec une montée automatique. */
    public volatile boolean calerSurDrops = true, monteesAuto = true;

    /**
     * Ce que l'IA a le droit de faire (chaque geste se coupe, même si elle le fait bien) :
     * boucles de secours en fin de morceau, rouleaux de boucles, rappels (rewind), entrées
     * sur un moment clé (break, montée, drop), glissement du tempo.
     */
    public volatile boolean boucles = true, rouleaux = true, rappels = true, entreesMoments = true;

    /** Nombre de platines qui peuvent jouer ensemble, selon le mode. */
    public int couchesEffectives() { return modePlatines == ABCD ? 4 : Math.max(1, Math.min(4, couchesMax)); }
}
