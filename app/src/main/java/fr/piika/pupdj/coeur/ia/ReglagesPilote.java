package fr.piika.pupdj.coeur.ia;

/** Tous les réglages du pilote automatique (chaque comportement se règle ou se coupe). */
public final class ReglagesPilote {
    /** Nombre maximum de platines qui jouent en même temps (1 = simple enchaînement, 4 = tout). */
    public volatile int couchesMax = 3;
    /** 0 = sage, 1 = très créatif (fréquence des superpositions, coupures, sorties en plein morceau). */
    public volatile double audace = 0.5;
    public volatile boolean superpositions = true;
    public volatile boolean coupesEnPleinMorceau = true;   // entrer / sortir au milieu des morceaux
    public volatile boolean pausesReprises = true;          // coupures sur le temps puis reprise
    public volatile boolean effetsAuto = true;              // balayage de filtre à la sortie d'une couche
    public volatile boolean laisserJouer = false;           // ne jamais couper avant la fin d'un morceau
    /** Part minimale d'un morceau jouée avant une sortie en plein milieu (0.3 … 0.9). */
    public volatile double partMinimale = 0.6;
    /** L'IA lance aussi les pads du launchpad pendant le set (si elle a appris tes habitudes). */
    public volatile boolean padsIA = true;
}
