package fr.piika.pupdj.coeur.compo;

/**
 * Les styles que connaît l'IA compositrice dès le départ (pré-réglage de DJ, sans aucun
 * son copié) : tempo, grosse caisse, basse, timbre du lead, et le rythme de base de chaque
 * instrument (probabilité de jouer sur chacune des 16 double-croches de la mesure).
 * Ce rythme de base est le point de départ du modèle CompositriceIA, qui l'ajuste ensuite.
 */
public enum Style {
    //            nom                  bpm  min  max  kick                 basse              lead            dist  mineur
    TECHNO       ("Techno",            132, 126, 138, Kick.NORMAL,   Basse.CONTRETEMPS, Lead.DENT,      0.2, true),
    HOUSE        ("House",             124, 120, 127, Kick.ROND,     Basse.SYNCOPEE,    Lead.PIANO,     0.0, false),
    TRANCE_90    ("Trance années 90",  138, 134, 142, Kick.NORMAL,   Basse.ROULANTE,    Lead.SUPERSAW,  0.1, true),
    EURODANCE_90 ("Eurodance années 90", 136, 130, 142, Kick.ROND,   Basse.OCTAVES,     Lead.CARRE,     0.0, true),
    SYNTHWAVE_80 ("Synthwave années 80", 110, 96, 118, Kick.BOITE,   Basse.CROCHES,     Lead.CARRE,     0.0, true),
    ELECTRO_2000 ("Électro années 2000", 128, 124, 132, Kick.NORMAL, Basse.SALE,        Lead.DENT,      0.5, true),
    HARDSTYLE    ("Hardstyle",         150, 145, 155, Kick.HARD,     Basse.INVERSE,     Lead.SUPERSAW,  0.6, true),
    HARDCORE     ("Hardcore",          175, 165, 185, Kick.GABBER,   Basse.AUCUNE,      Lead.HOOVER,    0.85, true),
    FRENCHCORE   ("Frenchcore",        195, 188, 200, Kick.GABBER,   Basse.KICKS,       Lead.HOOVER,    0.9, true),
    UPTEMPO      ("Uptempo",           210, 200, 230, Kick.UPTEMPO,  Basse.AUCUNE,      Lead.HOOVER,    1.0, true);

    public enum Kick { ROND, NORMAL, BOITE, HARD, GABBER, UPTEMPO }
    public enum Basse { CONTRETEMPS, SYNCOPEE, ROULANTE, OCTAVES, CROCHES, SALE, INVERSE, KICKS, AUCUNE }
    public enum Lead { DENT, PIANO, SUPERSAW, CARRE, HOOVER }

    public final String nom; public final double bpm, bpmMin, bpmMax, distorsion; public final Kick kick; public final Basse basse; public final Lead lead; public final boolean mineur;
    Style(String nom, double bpm, double min, double max, Kick k, Basse b, Lead l, double dist, boolean mineur) {
        this.nom = nom; this.bpm = bpm; bpmMin = min; bpmMax = max; kick = k; basse = b; lead = l; distorsion = dist; this.mineur = mineur;
    }

    public static final int KICK = 0, CLAP = 1, CHARLEY = 2, BASSE = 3, INSTRUMENTS = 4;

    /** Rythme de base (pré-réglage) : [instrument * 16 + pas] = probabilité 0..1. */
    public float[] rythmeDeBase() {
        float[] r = new float[INSTRUMENTS * 16];
        for (int i = 0; i < 16; i++) {
            boolean noire = i % 4 == 0, contre = i % 4 == 2, croche = i % 2 == 0;
            // grosse caisse : 4 temps partout, sauf la synthwave (1 et 3) ; l'uptempo ajoute un coup avant la mesure
            r[KICK * 16 + i] = this == SYNTHWAVE_80 ? (i == 0 || i == 8 ? 1f : i == 10 ? 0.35f : 0f) : noire ? 1f : (this == UPTEMPO && i == 14 ? 0.4f : 0f);
            // clap / caisse claire sur 2 et 4 ; plus discret en hardcore
            r[CLAP * 16 + i] = (i == 4 || i == 12) ? (this == HARDCORE || this == UPTEMPO ? 0.5f : 0.95f) : (this == HOUSE && i == 15 ? 0.15f : 0f);
            // charley : contretemps, + double-croches selon le style
            float ch = contre ? 1f : 0f;
            if (this == SYNTHWAVE_80 || this == EURODANCE_90) ch = croche ? 0.9f : 0f;
            else if (!noire && !contre) ch = this == ELECTRO_2000 ? 0.6f : this == TECHNO || this == TRANCE_90 ? 0.3f : 0.1f;
            r[CHARLEY * 16 + i] = ch;
            float b;
            switch (basse) {
                case CONTRETEMPS: b = contre ? 0.95f : (i % 4 == 3 ? 0.2f : 0f); break;
                case SYNCOPEE: b = (i == 0 || i == 3 || i == 6 || i == 10 || i == 11) ? 0.8f : 0f; break;
                case ROULANTE: b = noire ? 0f : 0.9f; break;
                case OCTAVES: case CROCHES: b = croche ? 0.95f : 0f; break;
                case SALE: b = (i % 4 == 2 || i % 4 == 3) ? 0.75f : 0f; break;
                case INVERSE: case KICKS: b = contre ? 0.9f : 0f; break;
                default: b = 0f;
            }
            r[BASSE * 16 + i] = b;
        }
        return r;
    }

    /** Style le plus probable d'un son ou d'un morceau, d'après son tempo et sa grosse caisse (saturée ou non). */
    public static Style deviner(double bpm, boolean kickSature) {
        if (bpm <= 0) return TECHNO;
        if (kickSature && bpm < 115) bpm *= 2;                    // le détecteur de tempo lit souvent le hardcore à mi-vitesse
        if (bpm >= 200) return UPTEMPO;
        if (bpm >= 186) return FRENCHCORE;
        if (bpm >= 160) return HARDCORE;
        if (bpm >= 144) return HARDSTYLE;
        if (bpm >= 134) return TRANCE_90;
        if (bpm >= 128) return kickSature ? ELECTRO_2000 : TECHNO;
        if (bpm >= 119) return HOUSE;
        return SYNTHWAVE_80;
    }
}
