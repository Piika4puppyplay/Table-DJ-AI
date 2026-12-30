package fr.piika.pupdj.coeur.analyse;

import fr.piika.pupdj.coeur.platine.Piste;
import java.util.*;

/**
 * Structure d'un morceau en phrases de 32 temps et leur énergie : sert à
 * entrer ou sortir EN PLEIN MORCEAU au bon endroit (début d'une phrase
 * énergique, jamais au milieu d'une phrase).
 */
public final class Structure {
    private Structure() { }

    /** Énergie moyenne de chaque phrase (0..1) ; vide si tempo inconnu. */
    public static double[] energies(Piste p) {
        double t = p.tramesParTemps(); if (t <= 0) return new double[0];
        double phrase = 32 * t; int n = (int) ((p.trames - p.premierTemps) / phrase);
        double[] e = new double[Math.max(0, n)];
        for (int k = 0; k < n; k++) {
            int a = (int) ((p.premierTemps + k * phrase) / 1024), b = (int) ((p.premierTemps + (k + 1) * phrase) / 1024);
            double s = 0; int c = 0; for (int i = Math.max(0, a); i < Math.min(p.apercu.length, b); i++) { s += p.apercu[i]; c++; }
            e[k] = c == 0 ? 0 : s / c;
        }
        return e;
    }

    public static double debutPhrase(Piste p, int k) { return p.premierTemps + k * 32 * p.tramesParTemps(); }

    /** Une entrée en plein morceau : début d'une phrase énergique entre 20 % et 70 % du morceau. -1 si aucune. */
    public static double entreeMilieu(Piste p, Random r) {
        double[] e = energies(p); if (e.length < 4) return -1;
        double[] tri = e.clone(); Arrays.sort(tri); double med = tri[tri.length / 2];
        List<Integer> ok = new ArrayList<>();
        for (int k = (int) (e.length * 0.2); k <= (int) (e.length * 0.7); k++) if (e[k] >= med) ok.add(k);
        if (ok.isEmpty()) return -1;
        return debutPhrase(p, ok.get(r.nextInt(ok.size())));
    }

    /** Une sortie en plein morceau, après « fractionMin » du morceau : fin d'une phrase. -1 si aucune. */
    public static double sortieMilieu(Piste p, double fractionMin, double position, Random r) {
        double[] e = energies(p); if (e.length < 3) return -1;
        List<Integer> ok = new ArrayList<>();
        for (int k = 1; k < e.length; k++) {
            double x = debutPhrase(p, k);
            if (x > position + 8 * p.tramesParTemps() && x >= p.trames * fractionMin && x < p.trames * 0.92) ok.add(k);
        }
        if (ok.isEmpty()) return -1;
        return debutPhrase(p, ok.get(r.nextInt(Math.min(ok.size(), 3)))); // une des prochaines phrases possibles
    }
}
