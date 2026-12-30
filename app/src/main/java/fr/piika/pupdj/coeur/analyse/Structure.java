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

    /** Énergie (RMS) de chaque mesure de 4 temps, calculée sur le son (1 trame sur 8). */
    public static double[] energiesMesures(Piste p) {
        double t = p.tramesParTemps(); if (t <= 0) return new double[0];
        double mesure = 4 * t; int n = (int) ((p.trames - p.premierTemps) / mesure);
        double[] e = new double[Math.max(0, n)];
        for (int k = 0; k < n; k++) {
            int a = (int) (p.premierTemps + k * mesure), b = (int) Math.min(p.trames, p.premierTemps + (k + 1) * mesure);
            double s = 0; int c = 0;
            for (int i = Math.max(0, a); i < b; i += 8) { double x = (p.pcm[2 * i] + p.pcm[2 * i + 1]) / 65536.0; s += x * x; c++; }
            e[k] = c == 0 ? 0 : Math.sqrt(s / c);
        }
        return e;
    }

    /**
     * Les drops d'un morceau : débuts de phrase (toutes les 8 mesures) où le son arrive presque
     * au plus fort du morceau juste après un creux (break ou fin de montée sans grosse caisse).
     * En trames ; vide si tempo inconnu.
     */
    public static double[] drops(Piste p) {
        double[] e = energiesMesures(p); if (e.length < 12) return new double[0];
        double max = 0; for (double x : e) max = Math.max(max, x);
        List<Double> l = new ArrayList<>();
        for (int k = 8; k < e.length; k += 8) {
            double avant = Math.min(e[k - 1], 0.5 * (e[k - 1] + e[k - 2]));
            if (e[k] >= 0.8 * max && avant <= 0.75 * e[k]) l.add(p.premierTemps + k * 4 * p.tramesParTemps());
        }
        double[] r = new double[l.size()]; for (int i = 0; i < r.length; i++) r[i] = l.get(i); return r;
    }

    /**
     * Point d'entrée pour que le drop du morceau tombe pile à la fin d'un enchaînement de « temps » temps :
     * on entre « temps » avant le premier drop placé avant 60 % du morceau. -1 si aucun.
     */
    public static double entreeAvantDrop(Piste p, int temps) {
        double t = p.tramesParTemps(); if (t <= 0) return -1;
        for (double d : drops(p)) { double e = d - temps * t; if (e >= p.premierTemps && d < p.trames * 0.6) return e; }
        return -1;
    }
}
