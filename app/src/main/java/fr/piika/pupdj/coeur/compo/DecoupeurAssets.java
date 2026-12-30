package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.analyse.Moments;
import fr.piika.pupdj.coeur.platine.Piste;
import java.util.ArrayList;
import java.util.List;

/**
 * Découpe un morceau (MP3…) en assets : les coups de grosse caisse, de caisse claire et
 * de charley les plus nets (là où l'instrument ressort le plus du reste), et des boucles
 * d'une ou deux mesures prises au drop et au break. Honnêtement : dans un morceau complet,
 * un coup découpé contient toujours un peu des autres sons ; un pack de sons séparés
 * donnera des assets plus propres. Sans Android : testable.
 */
public final class DecoupeurAssets {
    private DecoupeurAssets() { }

    public static List<Asset> decouper(Piste p, String nomBase) {
        int fe = Piste.FE; float[] x = p.mono();
        int hop = fe / 200, nb = x.length / hop;
        double[] bas = new double[nb], mil = new double[nb], haut = new double[nb];
        double a120 = Math.exp(-2 * Math.PI * 120.0 / fe), a250 = Math.exp(-2 * Math.PI * 250.0 / fe), a2k = Math.exp(-2 * Math.PI * 2500.0 / fe), a6k = Math.exp(-2 * Math.PI * 6000.0 / fe);
        double l1 = 0, l2 = 0, m1 = 0, m2 = 0, h1 = 0;
        for (int k = 0; k < nb; k++) {
            double sb = 0, sm = 0, sh = 0;
            for (int i = 0; i < hop; i++) {
                double v = x[k * hop + i];
                l1 = (1 - a120) * v + a120 * l1; l2 = (1 - a120) * l1 + a120 * l2;
                m1 = (1 - a250) * v + a250 * m1; m2 = (1 - a2k) * v + a2k * m2;
                h1 = (1 - a6k) * v + a6k * h1;
                double mid = m2 - m1, hi = v - h1;
                sb += l2 * l2; sm += mid * mid; sh += hi * hi;
            }
            bas[k] = Math.sqrt(sb / hop); mil[k] = Math.sqrt(sm / hop); haut[k] = Math.sqrt(sh / hop);
        }
        List<Asset> r = new ArrayList<>();
        prendre(r, x, fe, hop, bas, new double[][]{haut, mil}, Asset.Type.KICK, 0.32, 2, nomBase);
        prendre(r, x, fe, hop, mil, new double[][]{bas}, Asset.Type.CAISSE, 0.25, 2, nomBase);
        prendre(r, x, fe, hop, haut, new double[][]{bas, mil}, Asset.Type.CHARLEY, 0.12, 2, nomBase);
        // boucles : au drop (1 mesure), au break (2 mesures)
        double tp = p.tramesParTemps();
        if (tp > 0) {
            double[] mo = Moments.trouver(p);
            if (mo[Moments.DROP] >= 0) r.add(boucle(x, (int) mo[Moments.DROP], (int) (4 * tp), p.bpm, nomBase + " · boucle drop"));
            if (mo[Moments.BREAK] >= 0) r.add(boucle(x, (int) mo[Moments.BREAK], (int) (8 * tp), p.bpm, nomBase + " · boucle break"));
            if (mo[Moments.DROP] >= 0 && mo[Moments.DROP] + 36 * tp < p.trames) r.add(boucle(x, (int) (mo[Moments.DROP] + 32 * tp), (int) (4 * tp), p.bpm, nomBase + " · boucle drop 2"));
        }
        for (Asset s : r) { s.source = nomBase; s.typeImpose = true; if (s.type != Asset.Type.BOUCLE) ClasseurSons.ranger(s, fe); }
        Style st = Style.deviner(p.bpm, false);
        for (Asset s : r) s.style = st;
        return r;
    }

    /** Les coups les plus nets d'un instrument : forte attaque dans sa bande, peu de son dans les autres. */
    private static void prendre(List<Asset> r, float[] x, int fe, int hop, double[] bande, double[][] autres, Asset.Type type, double secondes, int combien, String nom) {
        int nb = bande.length; double[] score = new double[nb];
        for (int k = 4; k < nb - 2; k++) {
            double avant = (bande[k - 1] + bande[k - 2] + bande[k - 3] + bande[k - 4]) / 4;
            double montee = bande[k] - avant; if (montee <= 0) continue;
            double gene = 1e-4; for (double[] o : autres) gene += o[k] + o[k + 1];
            score[k] = montee * bande[k] / gene;
        }
        int lg = (int) (secondes * fe), ecart = (int) (0.25 * fe / hop);
        boolean[] pris = new boolean[nb];
        for (int c = 0; c < combien; c++) {
            int best = -1; for (int k = 0; k < nb; k++) if (!pris[k] && score[k] > 0 && (best < 0 || score[k] > score[best])) best = k;
            if (best < 0) return;
            for (int k = Math.max(0, best - ecart); k < Math.min(nb, best + ecart); k++) pris[k] = true;
            int d = Math.max(0, best * hop - fe / 500); if (d + lg >= x.length) continue;
            Asset a = new Asset(); a.type = type; a.nom = nom + " · " + Asset.NOMS_TYPES[type.ordinal()].toLowerCase(java.util.Locale.ROOT) + " " + (c + 1);
            a.son = new float[lg]; int f = fe / 100;
            for (int i = 0; i < lg; i++) a.son[i] = (float) (x[d + i] * Math.min(1, Math.min((i + 1) / 40.0, (lg - i) / (double) f)));
            r.add(a);
        }
    }

    private static Asset boucle(float[] x, int d, int lg, double bpm, String nom) {
        Asset a = new Asset(); a.type = Asset.Type.BOUCLE; a.bpm = bpm; a.nom = nom;
        lg = Math.min(lg, x.length - d); a.son = new float[Math.max(0, lg)];
        for (int i = 0; i < lg; i++) a.son[i] = (float) (x[d + i] * Math.min(1, Math.min((i + 1) / 66.0, (lg - i) / 66.0)));
        return a;
    }
}
