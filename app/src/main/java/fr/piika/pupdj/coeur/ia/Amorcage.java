package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import java.util.*;

/**
 * Amorçage : des mélodies GÉNÉRÉES par des règles de théorie musicale
 * (gammes mineures, arpèges, lignes « acid », motifs question/réponse, notes
 * à contretemps) pour que l'IA ait des bases électro/techno dès le départ.
 * Ce n'est pas de la vraie musique de quelqu'un : aucune œuvre n'est copiée.
 */
public final class Amorcage {
    private static final int[][] GAMMES = {
            {0, 2, 3, 5, 7, 8, 10},  // mineur naturel
            {0, 2, 3, 5, 7, 8, 11},  // mineur harmonique
            {0, 1, 3, 5, 7, 8, 10},  // phrygien (techno sombre)
            {0, 2, 3, 5, 7, 9, 10},  // dorien
            {0, 3, 5, 7, 10, 12, 15}, // pentatonique mineure
            {0, 2, 4, 5, 7, 9, 11},   // majeur (house, trance euphorique)
            {0, 2, 4, 7, 9, 12, 14}   // pentatonique majeure
    };
    // degrés d'accords typiques (i–VI–III–VII, i–iv–VI–V…)
    private static final int[][] GRILLES = {{0, 5, 2, 6}, {0, 3, 5, 4}, {0, 0, 5, 6}, {0, 6, 5, 6}};

    public static List<int[]> generer(int mesures, long graine) {
        Random r = new Random(graine); List<int[]> sortie = new ArrayList<>();
        int fait = 0;
        while (fait < mesures) {
            int[] g = GAMMES[r.nextInt(GAMMES.length)]; int tonique = 45 + r.nextInt(12); // la2..sol#3
            int[] grille = GRILLES[r.nextInt(GRILLES.length)];
            int style = r.nextInt(11), nbMes = 8;
            int[] s = new int[nbMes * 16]; Arrays.fill(s, Melodie.SILENCE);
            int[] motif = null;
            for (int m = 0; m < nbMes; m++) {
                int degre = grille[m % 4];
                int[] mes;
                switch (style) {
                    case 0: mes = arpege(g, tonique, degre, r); break;
                    case 1: mes = acid(g, tonique, degre, r); break;
                    case 2: mes = contretemps(g, tonique, degre, r); break;
                    case 3: mes = longues(g, tonique, degre, r); break;
                    case 5: mes = trance(g, tonique, degre, r); break;
                    case 6: mes = house(g, tonique, degre, r); break;
                    case 7: mes = tresillo(g, tonique, degre, r); break;
                    case 8: mes = minimal(g, tonique, degre, r, m); break;
                    case 9: // développement : le motif est rejoué sur le degré de l'accord (séquence)
                        if (motif == null) motif = arpege(g, tonique, 0, r);
                        mes = sequence(motif, g, tonique, degre); break;
                    default:
                        // question/réponse : mesure paire = motif, impaire = motif varié
                        if (m % 2 == 0 || motif == null) { motif = acid(g, tonique, degre, r); mes = motif; }
                        else mes = varier(motif, g, tonique, r);
                }
                System.arraycopy(mes, 0, s, m * 16, 16);
            }
            // Cadence : la phrase finit souvent sur la tonique (résolution), comme en vraie musique.
            if (r.nextDouble() < 0.6) { s[s.length - 4] = Melodie.jetonNote(note(g, tonique, 0)); s[s.length - 3] = Melodie.TENUE; s[s.length - 2] = Melodie.TENUE; s[s.length - 1] = Melodie.SILENCE; }
            sortie.add(s); fait += nbMes;
        }
        return sortie;
    }

    private static int note(int[] g, int tonique, int degre) {
        int oct = Math.floorDiv(degre, g.length), d = Math.floorMod(degre, g.length);
        return tonique + g[d] + 12 * oct;
    }

    private static int[] arpege(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; int[] acc = {0, 2, 4, 7}; boolean monte = r.nextBoolean(); int pas = r.nextBoolean() ? 1 : 2;
        for (int i = 0; i < 16; i++) {
            if (i % pas != 0) { m[i] = Melodie.TENUE; continue; }
            int k = (i / pas) % 4; if (!monte) k = 3 - k;
            m[i] = Melodie.jetonNote(note(g, t, deg + acc[k]));
        }
        return m;
    }

    private static int[] acid(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; int base = note(g, t, deg) - 12;
        for (int i = 0; i < 16; i++) {
            double x = r.nextDouble();
            if (x < 0.15) m[i] = Melodie.SILENCE;
            else if (x < 0.3 && i > 0 && m[i - 1] != Melodie.SILENCE) m[i] = Melodie.TENUE;
            else if (x < 0.6) m[i] = Melodie.jetonNote(base);
            else if (x < 0.75) m[i] = Melodie.jetonNote(base + 12);
            else m[i] = Melodie.jetonNote(note(g, t, deg + r.nextInt(5)) - 12);
        }
        m[0] = Melodie.jetonNote(base);
        return m;
    }

    private static int[] contretemps(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; Arrays.fill(m, Melodie.SILENCE); int n = note(g, t, deg + (r.nextBoolean() ? 2 : 4));
        for (int i = 2; i < 16; i += 4) { m[i] = Melodie.jetonNote(n); m[i + 1] = Melodie.TENUE; }
        return m;
    }

    private static int[] longues(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; Arrays.fill(m, Melodie.TENUE);
        m[0] = Melodie.jetonNote(note(g, t, deg + 7)); m[8] = Melodie.jetonNote(note(g, t, deg + 7 + (r.nextBoolean() ? 1 : -1)));
        return m;
    }

    /** Trance : arpège en double-croches 1-5-8-5 (« gated »), une octave qui saute. */
    private static int[] trance(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; int[] motif = r.nextBoolean() ? new int[]{0, 4, 7, 4} : new int[]{0, 2, 4, 7};
        for (int i = 0; i < 16; i++) m[i] = Melodie.jetonNote(note(g, t, deg + motif[i % 4]) + (i >= 8 && r.nextDouble() < 0.3 ? 12 : 0));
        return m;
    }

    /** House : accords « stab » à contretemps (on garde la note du haut = la mélodie). */
    private static int[] house(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; Arrays.fill(m, Melodie.SILENCE); int haut = note(g, t, deg + 4) + 12;
        int[] places = r.nextBoolean() ? new int[]{2, 6, 10, 14} : new int[]{3, 6, 10, 13};
        for (int p : places) { m[p] = Melodie.jetonNote(haut); if (p + 1 < 16) m[p + 1] = Melodie.TENUE; }
        return m;
    }

    /** Rythme 3-3-2 (tresillo), très utilisé en électro. */
    private static int[] tresillo(int[] g, int t, int deg, Random r) {
        int[] m = new int[16]; int[] att = {0, 3, 6, 8, 11, 14};
        Arrays.fill(m, Melodie.TENUE);
        for (int k = 0; k < att.length; k++) m[att[k]] = Melodie.jetonNote(note(g, t, deg + (k % 3 == 0 ? 0 : r.nextInt(5))));
        return m;
    }

    /** Minimal : peu de notes, répétées, une petite variation toutes les 4 mesures. */
    private static int[] minimal(int[] g, int t, int deg, Random r, int mesure) {
        int[] m = new int[16]; Arrays.fill(m, Melodie.SILENCE); int n = note(g, t, 0);
        m[0] = Melodie.jetonNote(n); m[7] = Melodie.jetonNote(n + (mesure % 4 == 3 ? g[2] : 0)); m[10] = Melodie.jetonNote(n + 12);
        return m;
    }

    /** Séquence : même motif décalé sur le degré (développement mélodique). */
    private static int[] sequence(int[] motif, int[] g, int t, int deg) {
        int[] m = motif.clone();
        for (int i = 0; i < 16; i++) if (m[i] >= Melodie.PREMIERE_NOTE) m[i] = Melodie.jetonNote(Melodie.midiDuJeton(m[i]) + g[Math.floorMod(deg, g.length)]);
        return m;
    }

    private static int[] varier(int[] motif, int[] g, int t, Random r) {
        int[] m = motif.clone();
        for (int i = 8; i < 16; i++) if (m[i] >= Melodie.PREMIERE_NOTE && r.nextDouble() < 0.5) m[i] = Melodie.jetonNote(note(g, t, r.nextInt(7)));
        return m;
    }
}
