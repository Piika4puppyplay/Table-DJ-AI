package fr.piika.pupdj.coeur.lumiere;

/** Réglages des lumières. Tout est ÉTEINT par défaut (batterie). */
public final class ReglagesLumiere {
    public volatile boolean torche, ecran, rgb, strobo, iaGere = true, fumee;
    /** 0.1 … 1 : luminosité maximale. */
    public volatile double intensite = 0.8;
    /**
     * Flashs par seconde au plus. Par défaut 3 : c'est le seuil des règles d'accessibilité (WCAG 2.3.1) ;
     * au-dessus, risque de crise chez les personnes photosensibles (épilepsie). Plus rapide seulement
     * après un avertissement accepté, et jamais au-delà de 8.
     */
    public volatile double stroboMax = 3;
    public static final double STROBO_SUR = 3, STROBO_PLAFOND = 8;
    /** Adresses DMX (1 … 512) : projecteur RGB (3 canaux R, V, B à la suite) et machine à fumée (1 canal). */
    public volatile int adresseRgb = 1, adresseFumee = 10;
    /** Bouffée de fumée : durée max et pause minimale entre deux bouffées (secondes). */
    public volatile double fumeeDuree = 3, fumeePause = 90;
    public boolean quelqueChose() { return torche || ecran || rgb || strobo || fumee; }
    public double stroboHz() { return Math.max(1, Math.min(STROBO_PLAFOND, stroboMax)); }
}
