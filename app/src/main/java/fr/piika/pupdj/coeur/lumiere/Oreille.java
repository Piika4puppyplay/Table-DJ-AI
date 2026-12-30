package fr.piika.pupdj.coeur.lumiere;

/**
 * L'oreille de la table : écoute la sortie générale (fil audio) et en tire ce
 * dont les lumières ont besoin. Graves, aigus, énergie rapide et lente, coups
 * de grosse caisse, et « drop » (l'énergie qui explose après un passage calme).
 * Très léger : quelques filtres d'un pôle par échantillon.
 */
public final class Oreille {
    private final int fe;
    private double lpG, lpA, envG, envA, envT, lent = 1e-4, moyG = 1e-4, moyT = 1e-4, plancher = 1e-4;
    private long dernierDropEch = -1_000_000_000L; private double lpK1, lpK2, envK, moyK = 1e-4; private boolean hautK;
    private long dernierCoupEch = -1_000_000, ech;
    /** Valeurs lues par les lumières (0 … ~1). */
    public volatile float graves, aigus, energie, energieLente;
    /** Compteur de coups de grosse caisse (augmente de 1 à chaque coup). */
    public volatile int coups;
    /** Compteur de drops repérés. */
    public volatile int drops;

    public Oreille(int fe) { this.fe = fe; }

    public void ecouter(float[] l, float[] r, int n) {
        double aG = 1 - Math.exp(-2 * Math.PI * 120.0 / fe), aA = 1 - Math.exp(-2 * Math.PI * 3500.0 / fe);
        double aK = 1 - Math.exp(-2 * Math.PI * 65.0 / fe), relG = Math.exp(-1.0 / (0.08 * fe)), relT = Math.exp(-1.0 / (0.25 * fe));
        double kLent = 1 - Math.exp(-1.0 / (6.0 * fe)), kMoy = 1 - Math.exp(-1.0 / (0.6 * fe)), kT = 1 - Math.exp(-1.0 / (1.0 * fe));
        for (int i = 0; i < n; i++, ech++) {
            double x = 0.5 * (l[i] + r[i]);
            lpG += aG * (x - lpG); lpA += aA * (x - lpA);
            double hg = Math.abs(lpG), ha = Math.abs(x - lpA), ht = Math.abs(x);
            envG = Math.max(hg, envG * relG); envA = Math.max(ha, envA * relG); envT = Math.max(ht, envT * relT);
            lent += kLent * (envT - lent); moyG += kMoy * (envG - moyG); moyT += kT * (envT - moyT);
            // coup de grosse caisse : les graves montent net au-dessus de leur moyenne, pas plus de 5 par seconde
            // (sur les très graves, sous ~65 Hz, là où frappe la grosse caisse et où la basse descend peu)
            lpK1 += aK * (x - lpK1); lpK2 += aK * (lpK1 - lpK2);
            envK = Math.max(Math.abs(lpK2), envK * relG); moyK += kMoy * (envK - moyK);
            boolean haut = envK > 1.6 * moyK && envK > 0.03;
            if (haut && !hautK && ech - dernierCoupEch > fe / 5) { coups++; dernierCoupEch = ech; }   // front montant seulement
            hautK = haut;
        }
        graves = (float) Math.min(1, envG * 2); aigus = (float) Math.min(1, envA * 4);
        energie = (float) Math.min(1, envT); energieLente = (float) Math.min(1, lent);
        // plancher : suit l'énergie lente vers le bas tout de suite, remonte en ~15 s.
        // Drop = l'énergie d'une seconde bondit loin au-dessus du plancher (après un break ou une montée calme).
        double blocS = n / (double) fe;
        if (lent < plancher) plancher = lent; else plancher += (lent - plancher) * (1 - Math.exp(-blocS / 15.0));
        if (moyT > 0.15 && moyT > 2.5 * plancher && ech - dernierDropEch > 16L * fe) { drops++; dernierDropEch = ech; }
    }
}
