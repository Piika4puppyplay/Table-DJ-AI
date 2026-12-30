package fr.piika.pupdj.coeur.lumiere;

/**
 * Le chef lumière. À chaque instant il regarde la musique (oreille de la table,
 * horloge en temps, enchaînement en cours) et décide de la scène : couleur RGB,
 * flashs de stroboscope, torche, bouffées de fumée, canaux DMX.
 * Quand l'IA gère : ambiance calme → couleurs froides qui glissent ; groove →
 * couleur nouvelle à chaque mesure, pulsée sur la grosse caisse ; montée (enchaînement
 * qui avance) → stroboscope qui accélère ; drop → rafale de flashs blancs puis
 * couleurs qui changent à chaque temps, et une bouffée de fumée si une machine est branchée.
 * Sans l'IA : le RGB suit simplement le rythme, le strobo se déclenche à la main.
 */
public final class Spectacle {
    public enum Ambiance { SILENCE, CALME, GROOVE, MONTEE, DROP, PIC }

    /** Ce que les lumières doivent montrer maintenant. */
    public static final class Scene {
        public int r, g, b;                 // 0 … 255 (luminosité comprise)
        public boolean flash;               // flash de stroboscope en ce moment
        public boolean torche;              // torche allumée en ce moment
        public int fumee;                   // 0 … 255
        public Ambiance ambiance = Ambiance.SILENCE;
        public final byte[] dmx = new byte[512];
    }

    public final Scene scene = new Scene();
    private int coupsVus = -1, dropsVus = -1;
    private double pulse, teinte = 0.7, tempsDrop = -1, phaseStrobo, fumeeReste, depuisFumee = 1e9, horlogePrec = Double.NaN;
    private long mesurePrec = Long.MIN_VALUE, tempsPrec = Long.MIN_VALUE;
    /** Strobo tenu à la main (bouton du plein écran). */
    public volatile boolean stroboManuel;
    /** Le boîtier DMX est-il branché ? (sinon la fumée reste coupée) */
    public volatile boolean materiel;

    /**
     * @param dt secondes écoulées depuis l'appel précédent
     * @param horloge temps de la table (NaN si rien ne joue en rythme)
     * @param enchainement progression 0 … 1 de l'enchaînement en cours, ou -1
     */
    public Scene avancer(double dt, Oreille o, double horloge, double bpm, boolean iaJoue, double enchainement, ReglagesLumiere r) {
        Scene s = scene;
        if (coupsVus < 0) { coupsVus = o.coups; dropsVus = o.drops; }
        int nouveauxCoups = o.coups - coupsVus; coupsVus = o.coups;
        boolean drop = o.drops != dropsVus; dropsVus = o.drops;
        if (nouveauxCoups > 0) pulse = 1; else pulse *= Math.exp(-dt * 7);
        double tempsS = bpm > 0 ? 60 / bpm : 0.5;
        boolean ia = r.iaGere && iaJoue;
        depuisFumee += dt;

        // 1. Ambiance
        if (drop && ia) tempsDrop = 0; else if (tempsDrop >= 0) tempsDrop += dt;
        if (tempsDrop > 16 * tempsS) tempsDrop = -1;
        Ambiance amb;
        if (o.energie < 0.01) amb = Ambiance.SILENCE;
        else if (ia && tempsDrop >= 0) amb = Ambiance.DROP;
        else if (ia && enchainement >= 0.5) amb = Ambiance.MONTEE;
        else if (o.energieLente < 0.07) amb = Ambiance.CALME;
        else if (o.energieLente > 0.22) amb = Ambiance.PIC;
        else amb = Ambiance.GROOVE;
        if (!ia && amb != Ambiance.SILENCE) amb = Ambiance.GROOVE;
        s.ambiance = amb;

        // 2. Couleur
        long mesure = Double.isNaN(horloge) ? Long.MIN_VALUE : (long) Math.floor(horloge / 4);
        long temps = Double.isNaN(horloge) ? Long.MIN_VALUE : (long) Math.floor(horloge);
        double lum;
        switch (amb) {
            case SILENCE: lum = 0; break;
            case CALME: teinte = 0.62 + 0.14 * Math.sin(System.nanoTime() / 4e9); lum = 0.25 + 0.35 * o.graves; break;
            case PIC: case DROP:
                if (temps != tempsPrec || (temps == Long.MIN_VALUE && nouveauxCoups > 0)) teinte += 0.27;
                lum = 0.15 + 0.85 * pulse; break;
            case MONTEE: teinte += dt * 0.25; lum = 0.3 + 0.7 * enchainement; break;
            default: // GROOVE : nouvelle couleur à chaque mesure (ou tous les 4 coups sans tempo), pulsée sur la grosse caisse
                if (ia ? mesure != mesurePrec : nouveauxCoups > 0) teinte += ia ? 0.17 : 0.09;
                lum = 0.2 + 0.8 * pulse;
        }
        mesurePrec = mesure; tempsPrec = temps; teinte -= Math.floor(teinte);
        int[] c = hsv(teinte, 1, Math.min(1, lum) * r.intensite);

        // 3. Stroboscope : rafale au drop, accélère pendant la montée, ou tenu à la main
        double hz = 0;
        if (r.strobo) {
            if (stroboManuel) hz = r.stroboHz();
            else if (amb == Ambiance.DROP && tempsDrop < 4 * tempsS) hz = Math.min(r.stroboHz(), 2 / tempsS);           // en croches
            else if (amb == Ambiance.MONTEE && enchainement > 0.75) hz = Math.min(r.stroboHz(), (enchainement > 0.9 ? 4 : 2) / tempsS);
        }
        boolean flash = false;
        if (hz > 0) { phaseStrobo += dt * hz; if (phaseStrobo >= 1) { phaseStrobo -= Math.floor(phaseStrobo); } flash = phaseStrobo < 0.35; }
        else phaseStrobo = 0.99;
        s.flash = flash;
        if (flash) { int w = (int) (255 * r.intensite); c = new int[]{w, w, w}; }
        s.r = c[0]; s.g = c[1]; s.b = c[2];

        // 4. Torche : avec le strobo, et sur les grosses caisses quand ça tape
        s.torche = r.torche && (flash || ((amb == Ambiance.PIC || amb == Ambiance.DROP || !ia) && amb != Ambiance.SILENCE && pulse > 0.75));

        // 5. Fumée (seulement avec la machine branchée) : courte bouffée au drop, jamais deux de suite
        if (r.fumee && materiel && ia && drop && depuisFumee > r.fumeePause) { fumeeReste = Math.min(10, r.fumeeDuree); depuisFumee = 0; }
        if (fumeeReste > 0) fumeeReste -= dt;
        s.fumee = fumeeReste > 0 && r.fumee && materiel ? 255 : 0;

        // 6. DMX
        java.util.Arrays.fill(s.dmx, (byte) 0);
        int a = r.adresseRgb - 1;
        if (r.rgb && a >= 0 && a + 2 < 512) { s.dmx[a] = (byte) s.r; s.dmx[a + 1] = (byte) s.g; s.dmx[a + 2] = (byte) s.b; }
        int f = r.adresseFumee - 1;
        if (f >= 0 && f < 512 && f != a && f != a + 1 && f != a + 2) s.dmx[f] = (byte) s.fumee;
        return s;
    }

    /** Teinte 0..1, saturation, valeur → R, V, B (0..255). */
    static int[] hsv(double h, double sat, double v) {
        h = (h - Math.floor(h)) * 6; int i = (int) h; double f = h - i;
        double p = v * (1 - sat), q = v * (1 - sat * f), t = v * (1 - sat * (1 - f)), r, g, b;
        switch (i % 6) { case 0: r = v; g = t; b = p; break; case 1: r = q; g = v; b = p; break; case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break; case 4: r = t; g = p; b = v; break; default: r = v; g = p; b = q; }
        return new int[]{(int) Math.round(r * 255), (int) Math.round(g * 255), (int) Math.round(b * 255)};
    }
}
