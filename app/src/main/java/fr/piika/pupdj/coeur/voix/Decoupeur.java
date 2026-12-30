package fr.piika.pupdj.coeur.voix;

import java.util.ArrayList;
import java.util.List;

/**
 * Découpeur de voix « chirurgical » : trouve chaque syllabe / mot d'une voix
 * (attaques d'énergie), coupe sur des passages à zéro, puis réassemble dans
 * l'ordre que tu veux (répéter, enlever, inverser des mots), enchaîné ou calé
 * sur la grille du tempo. Fondus de 3 ms : aucune coupe ne claque.
 * Sans Android : testable.
 */
public final class Decoupeur {
    private Decoupeur() { }

    /** Un bout de voix, en trames. */
    public static final class Bout {
        public int debut, fin;
        public Bout(int d, int f) { debut = d; fin = f; }
        public int longueur() { return fin - debut; }
    }

    /**
     * Découpe une voix en bouts (syllabes ou mots).
     * @param sensibilite 0 = gros morceaux (mots), 1 = très fin (syllabes)
     */
    public static List<Bout> decouper(float[] mono, int fe, double sensibilite) {
        int hop = fe / 200, n = mono.length / hop;                     // 5 ms
        double[] e = new double[n]; double max = 0;
        for (int i = 0; i < n; i++) { double s = 0; for (int k = 0; k < hop; k++) { double v = mono[i * hop + k]; s += v * v; } e[i] = Math.sqrt(s / hop); max = Math.max(max, e[i]); }
        List<Bout> r = new ArrayList<>();
        if (max <= 1e-5) return r;
        double seuil = max * 0.06, montee = 2.4 - 1.2 * sensibilite;
        int refr = (int) Math.round((0.14 - 0.08 * sensibilite) * 200), silenceMin = 8; // 40 ms de silence = fin
        int debut = -1, dernier = -1000, calme = 0;
        for (int i = 0; i < n; i++) {
            double creux = Double.MAX_VALUE; for (int k = Math.max(0, i - 8); k < i; k++) creux = Math.min(creux, e[k]);
            if (i == 0) creux = 0;
            boolean attaque = e[i] > seuil && e[i] > montee * creux + seuil * 0.3 && i - dernier >= refr;
            if (attaque) {
                if (debut >= 0) r.add(new Bout(debut, i));
                debut = Math.max(0, i - 2); dernier = i; calme = 0; continue;
            }
            if (debut >= 0) {
                calme = e[i] < seuil ? calme + 1 : 0;
                if (calme >= silenceMin) { r.add(new Bout(debut, i - calme + 2)); debut = -1; }
            }
        }
        if (debut >= 0) r.add(new Bout(debut, n));
        // en trames, bords sur un passage à zéro
        List<Bout> out = new ArrayList<>();
        for (Bout b : r) {
            int d = zero(mono, b.debut * hop, fe), f = zero(mono, Math.min(mono.length - 1, b.fin * hop), fe);
            if (f - d >= fe * 0.03) out.add(new Bout(d, f));
        }
        return out;
    }

    /** Passage à zéro le plus proche (±2 ms). */
    static int zero(float[] x, int c, int fe) {
        int r = fe / 500;
        for (int d = 0; d <= r; d++) for (int s = -1; s <= 1; s += 2) {
            int i = c + s * d; if (i < 1 || i >= x.length) continue;
            if ((x[i - 1] <= 0 && x[i] >= 0) || (x[i - 1] >= 0 && x[i] <= 0)) return i;
            if (d == 0) break;
        }
        return Math.max(0, Math.min(x.length - 1, c));
    }

    /** Déplace un bord d'un bout de « ms » millisecondes (réglage au plus fin), recalé sur un zéro. */
    public static void ajuster(float[] mono, int fe, Bout b, boolean debut, double ms) {
        int d = (int) Math.round(ms * fe / 1000.0);
        if (debut) b.debut = zero(mono, Math.max(0, Math.min(b.fin - fe / 100, b.debut + d)), fe);
        else b.fin = zero(mono, Math.min(mono.length - 1, Math.max(b.debut + fe / 100, b.fin + d)), fe);
    }

    /**
     * Réassemble la voix (stéréo entrelacée G, D…) selon « ordre » (numéros de bouts, -1 = silence d'un pas).
     * @param pasTrames 0 = bouts enchaînés l'un après l'autre ; sinon chaque entrée tombe sur un pas de la grille
     */
    public static short[] assembler(short[] pcm, List<Bout> bouts, int[] ordre, double pasTrames, int fe) {
        int fondu = Math.max(1, fe * 3 / 1000);
        long total = 0;
        if (pasTrames > 0) total = (long) Math.ceil(ordre.length * pasTrames) + fe / 10;
        else for (int o : ordre) total += o >= 0 && o < bouts.size() ? bouts.get(o).longueur() : fe / 8;
        total = Math.min(total, (long) fe * 600);
        float[] l = new float[(int) total], r = new float[(int) total];
        double pos = 0;
        for (int k = 0; k < ordre.length; k++) {
            int o = ordre[k];
            int place = (int) Math.round(pasTrames > 0 ? k * pasTrames : pos);
            if (o < 0 || o >= bouts.size()) { pos += pasTrames > 0 ? 0 : fe / 8; continue; }
            Bout b = bouts.get(o);
            int lg = b.longueur();
            if (pasTrames > 0) {
                // le bout s'arrête à l'entrée suivante qui n'est pas un silence
                int libre = (int) Math.round(pasTrames); for (int q = k + 1; q < ordre.length && ordre[q] < 0; q++) libre += (int) Math.round(pasTrames);
                lg = Math.min(lg, libre);
            }
            for (int i = 0; i < lg && place + i < total; i++) {
                double g = Math.min(1, Math.min((i + 1) / (double) fondu, (lg - i) / (double) fondu));
                l[place + i] += (float) (pcm[2 * (b.debut + i)] / 32768.0 * g);
                r[place + i] += (float) (pcm[2 * (b.debut + i) + 1] / 32768.0 * g);
            }
            pos += lg;
        }
        int fin = (int) Math.min(total, pasTrames > 0 ? total : (long) pos);
        short[] out = new short[2 * Math.max(1, fin)];
        for (int i = 0; i < fin; i++) { out[2 * i] = sat(l[i]); out[2 * i + 1] = sat(r[i]); }
        return out;
    }

    static short sat(double v) { return (short) Math.max(-32767, Math.min(32767, Math.round(v * 32767))); }

    /** Lit un ordre tapé : « 1 2 2 5 - 3 » (numéros à partir de 1, « - » = silence). Les numéros inconnus sont ignorés. */
    public static int[] lireOrdre(String t, int nb) {
        List<Integer> l = new ArrayList<>();
        for (String m : t.trim().split("[\\s,;]+")) {
            if (m.isEmpty()) continue;
            if (m.equals("-") || m.equals("_")) { l.add(-1); continue; }
            try { int v = Integer.parseInt(m); if (v >= 1 && v <= nb) l.add(v - 1); } catch (NumberFormatException ignore) { }
        }
        int[] r = new int[l.size()]; for (int i = 0; i < r.length; i++) r[i] = l.get(i); return r;
    }
}
