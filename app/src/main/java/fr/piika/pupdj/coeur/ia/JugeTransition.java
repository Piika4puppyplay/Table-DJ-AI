package fr.piika.pupdj.coeur.ia;

/**
 * L'oreille critique de l'IA : pendant un enchaînement, elle écoute la sortie
 * et juge elle-même le résultat. Sans Android, testable seule.
 *
 * Ce qu'elle mesure :
 *  - le calage : les deux morceaux tombent-ils sur le même temps ?
 *  - le trou de son : le volume s'effondre-t-il pendant le passage ?
 *  - la saturation : les deux morceaux se cognent-ils (le limiteur doit écraser) ?
 *  - plus ce qu'elle sait déjà : tonalités qui frottent, tempos trop éloignés, et sa mémoire de tes goûts.
 * Verdict : PARFAITE (elle l'apprend seule), ERREUR (elle apprend de son erreur) ou DOUTE (elle te demande).
 */
public final class JugeTransition {
    public enum Categorie { PARFAITE, DOUTE, ERREUR }

    public static final class Verdict {
        public final double score; public final Categorie categorie; public final String raisons;
        Verdict(double score, Categorie c, String raisons) { this.score = score; this.categorie = c; this.raisons = raisons; }
    }

    private double base = -1, lisse = -1, minLisse = Double.MAX_VALUE, sommePhase, reductionMax; private long blocsPhase, blocs;

    public synchronized void reinitialiser() { base = -1; lisse = -1; minLisse = Double.MAX_VALUE; sommePhase = 0; reductionMax = 0; blocsPhase = 0; blocs = 0; }

    /** Avant le passage : le niveau habituel du morceau qui joue. */
    public synchronized void avant(double rms) { base = base < 0 ? rms : base * 0.97 + rms * 0.03; }

    /**
     * Pendant le passage (un appel par bloc audio).
     * phaseS / phaseT : position dans le temps (0..1) de chaque morceau, NaN si tempo inconnu.
     */
    public synchronized void pendant(double phaseS, double phaseT, double rms, double reductionDb) {
        blocs++;
        if (!Double.isNaN(phaseS) && !Double.isNaN(phaseT)) {
            double d = Math.abs(phaseS - phaseT); if (d > 0.5) d = 1 - d;
            sommePhase += d; blocsPhase++;
        }
        lisse = lisse < 0 ? rms : lisse * 0.9 + rms * 0.1;   // ~0,1 s de lissage
        if (blocs > 8) minLisse = Math.min(minLisse, lisse);
        reductionMax = Math.max(reductionMax, -reductionDb);
    }

    /** Le détail mesuré : {écart de calage moyen 0..0,5 (NaN si inconnu), chute de niveau en dB (≤ 0), réduction max du limiteur en dB}. */
    public synchronized double[] details() {
        double ph = blocsPhase > 0 ? sommePhase / blocsPhase : Double.NaN;
        double ch = base > 1e-4 && minLisse < Double.MAX_VALUE ? Math.min(0, 20 * Math.log10(Math.max(1e-6, minLisse) / base)) : 0;
        return new double[]{ph, ch, reductionMax};
    }

    /**
     * Le verdict. distanceCamelot : 0 = même tonalité … 6 = opposées ; ecartTempo en % ; noteMemoire 0..1.
     */
    public synchronized Verdict verdict(int distanceCamelot, double ecartTempo, double noteMemoire) {
        double s = 1; StringBuilder r = new StringBuilder();
        if (blocsPhase > 0) {
            double ph = sommePhase / blocsPhase;
            if (ph > 0.12) { s -= 0.45; r.append("décalé (les temps ne tombent pas ensemble) · "); }
            else if (ph > 0.06) { s -= 0.2; r.append("calage un peu flottant · "); }
        }
        if (base > 1e-4 && minLisse < Double.MAX_VALUE) {
            double chute = 20 * Math.log10(Math.max(1e-6, minLisse) / base);
            if (chute < -9) { s -= 0.3; r.append(String.format(java.util.Locale.FRANCE, "trou de son (%.0f dB) · ", chute)); }
        }
        if (reductionMax > 4) { s -= 0.25; r.append("les deux morceaux se cognent (saturation) · "); }
        if (distanceCamelot >= 3) { s -= 0.25; r.append("tonalités qui frottent · "); }
        else if (distanceCamelot == 2) { s -= 0.1; }
        if (ecartTempo > 6) { s -= 0.2; r.append("tempos trop éloignés · "); }
        s = Math.max(0, Math.min(1, 0.65 * s + 0.35 * noteMemoire));
        Categorie c = s >= 0.78 ? Categorie.PARFAITE : s <= 0.40 ? Categorie.ERREUR : Categorie.DOUTE;
        String raisons = r.length() == 0 ? (c == Categorie.PARFAITE ? "calé, sans trou ni saturation" : "rien de grave entendu") : r.substring(0, r.length() - 3);
        return new Verdict(s, c, raisons);
    }
}
