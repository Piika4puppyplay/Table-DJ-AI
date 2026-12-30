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
            {0, 3, 5, 7, 10, 12, 15} // pentatonique mineure
    };
    // degrés d'accords typiques (i–VI–III–VII, i–iv–VI–V…)
    private static final int[][] GRILLES = {{0, 5, 2, 6}, {0, 3, 5, 4}, {0, 0, 5, 6}, {0, 6, 5, 6}};

    public static List<int[]> generer(int mesures, long graine) {
        Random r = new Random(graine); List<int[]> sortie = new ArrayList<>();
        int fait = 0;
        while (fait < mesures) {
            int[] g = GAMMES[r.nextInt(GAMMES.length)]; int tonique = 45 + r.nextInt(12); // la2..sol#3
            int[] grille = GRILLES[r.nextInt(GRILLES.length)];
            int style = r.nextInt(5), nbMes = 8;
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
                    default:
                        // question/réponse : mesure paire = motif, impaire = motif varié
                        if (m % 2 == 0 || motif == null) { motif = acid(g, tonique, degre, r); mes = motif; }
                        else mes = varier(motif, g, tonique, r);
                }
                System.arraycopy(mes, 0, s, m * 16, 16);
            }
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

    private static int[] varier(int[] motif, int[] g, int t, Random r) {
        int[] m = motif.clone();
        for (int i = 8; i < 16; i++) if (m[i] >= Melodie.PREMIERE_NOTE && r.nextDouble() < 0.5) m[i] = Melodie.jetonNote(note(g, t, r.nextInt(7)));
        return m;
    }
}
