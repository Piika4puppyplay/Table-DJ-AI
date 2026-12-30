package fr.piika.pupdj.coeur.platine;

/**
 * Boucles A-B « chirurgicales » : les points sont calés sur la grille des temps
 * (jusqu'à la triple-croche), puis affinés sur le passage à zéro le plus proche
 * (à moins de 1,5 ms) en gardant une longueur exacte (aucune dérive de calage) ;
 * la platine fond en plus les 3 ms autour de la jointure pour qu'elle ne claque pas. Sans Android : testable.
 */
public final class Boucleur {
    private Boucleur() { }

    /** Longueurs permises, en temps (de 1/8 de temps à 32 temps = 8 mesures). */
    public static final double[] LONGUEURS = {0.125, 0.25, 0.5, 1, 2, 4, 8, 16, 32};

    /** La position calée sur la grille d'un pas (en temps), vers le plus proche. */
    public static double caler(Piste p, double pos, double pasTemps) {
        double t = p.tramesParTemps(); if (t <= 0) return pos;
        double k = Math.round((pos - p.premierTemps) / (t * pasTemps));
        return p.premierTemps + k * t * pasTemps;
    }

    /** Affine un point sur le passage à zéro (canal gauche + droit) le plus proche, à ±1,5 ms. */
    public static double affiner(Piste p, double pos) {
        int c = (int) Math.round(pos), r = (int) (Piste.FE * 0.0015);
        int meilleur = c; double best = Double.MAX_VALUE;
        for (int d = 0; d <= r; d++) for (int s = -1; s <= 1; s += 2) {
            int i = c + s * d; if (i < 1 || i >= p.trames - 1) continue;
            int a = p.pcm[2 * (i - 1)] + p.pcm[2 * (i - 1) + 1], b = p.pcm[2 * i] + p.pcm[2 * i + 1];
            if ((a <= 0 && b >= 0) || (a >= 0 && b <= 0)) { double v = Math.abs(b) + d * 2.0; if (v < best) { best = v; meilleur = i; } }
            if (d == 0) break;
        }
        return meilleur;
    }

    /** Longueur permise la plus proche (en temps). */
    public static double longueurProche(double temps) {
        double m = LONGUEURS[0];
        for (double l : LONGUEURS) if (Math.abs(Math.log(l / temps)) < Math.abs(Math.log(m / temps))) m = l;
        return m;
    }

    /** Pose une boucle de « temps » temps qui commence sur le temps en cours (celui qu'on vient d'entendre). */
    public static boolean boucle(Platine pl, double temps) {
        Piste p = pl.piste; if (p == null || p.bpm <= 0) return false;
        double t = p.tramesParTemps(), pas = Math.min(1, temps);
        double d = p.premierTemps + Math.floor((pl.position() - p.premierTemps) / (t * pas)) * t * pas;
        return poser(pl, d, d + temps * t);
    }

    /** Pose le point A (calé à la double-croche) ; la boucle n'est active qu'avec B. */
    public static void poserA(Platine pl) {
        Piste p = pl.piste; if (p == null) return;
        pl.boucle = false;
        pl.boucleDebut = p.bpm > 0 ? caler(p, pl.position(), 0.25) : pl.position(); pl.boucleFin = -1;
    }

    /** Pose le point B : la longueur A→B est arrondie à une longueur musicale, puis la boucle démarre. */
    public static boolean poserB(Platine pl) {
        Piste p = pl.piste; if (p == null || pl.boucleDebut < 0) return false;
        double t = p.tramesParTemps();
        if (t <= 0) return poser(pl, pl.boucleDebut, Math.max(pl.boucleDebut + Piste.FE * 0.05, pl.position()));
        double temps = (pl.position() - pl.boucleDebut) / t;
        if (temps <= 0) return false;
        // au-delà d'un temps : nombre entier de temps ; en dessous : 1/2, 1/4, 1/8
        temps = temps >= 1 ? Math.max(1, Math.round(temps)) : longueurProche(temps);
        return poser(pl, pl.boucleDebut, pl.boucleDebut + temps * t);
    }

    /** Pose et arme une boucle exacte (points affinés). */
    public static boolean poser(Platine pl, double debut, double fin) {
        Piste p = pl.piste; if (p == null) return false;
        // le début est affiné sur un passage à zéro ; la longueur, elle, reste EXACTE (aucune dérive de calage, boucle après boucle)
        double d = Math.max(0, affiner(p, debut)), f = d + (fin - debut);
        if (f > p.trames - 2) return false;
        if (f - d < Piste.FE * 0.02) return false;
        pl.boucleDebut = d; pl.boucleFin = f; pl.boucle = true;
        // si on est déjà passé après la fin, on revient dans la boucle à la même phase
        double pos = pl.position();
        if (pos >= f) pl.sauter(d + (pos - d) % (f - d));
        return true;
    }

    /** Longueur de la boucle en temps (0 si pas de boucle). */
    public static double longueur(Platine pl) {
        Piste p = pl.piste; if (p == null || pl.boucleFin <= pl.boucleDebut || pl.boucleDebut < 0) return 0;
        double t = p.tramesParTemps(); return t > 0 ? (pl.boucleFin - pl.boucleDebut) / t : 0;
    }

    /** Divise (0.5) ou double (2) la boucle, depuis son début. */
    public static boolean changer(Platine pl, double facteur) {
        double l = longueur(pl); Piste p = pl.piste; if (l <= 0) return false;
        double n = l * facteur; if (n < LONGUEURS[0] - 1e-9 || n > 64) return false;
        double t = p.tramesParTemps(), d = pl.boucleDebut;
        // en divisant, on garde la moitié où l'on se trouve (comme un vrai lecteur DJ)
        if (facteur < 1 && pl.position() >= d + n * t) d += Math.floor((pl.position() - d) / (n * t)) * n * t;
        return poser(pl, d, d + n * t);
    }

    /** Déplace la boucle d'un nombre de temps (négatif = vers l'arrière), même longueur. */
    public static boolean deplacer(Platine pl, double temps) {
        double l = longueur(pl); Piste p = pl.piste; if (l <= 0) return false;
        double t = p.tramesParTemps(), d = pl.boucleDebut + temps * t;
        if (d < 0 || d + l * t >= p.trames - 2) return false;
        double phase = pl.position() - pl.boucleDebut;
        boolean ok = poser(pl, d, d + l * t);
        if (ok) pl.sauter(pl.boucleDebut + Math.max(0, Math.min(phase, pl.boucleFin - pl.boucleDebut - 1)));
        return ok;
    }

    /**
     * Qualité de la jointure (0..1) : compare le son juste avant la fin et juste après
     * le début (niveau et forme sur 10 ms). 1 = invisible, 0 = gros saut.
     */
    public static double qualiteJointure(Piste p, double debut, double fin) {
        int w = (int) (Piste.FE * 0.010), a = (int) fin - w, b = (int) debut;
        if (a < 0 || b + w >= p.trames || b < 0) return 0;
        double ea = 0, eb = 0, diff = 0;
        for (int i = 0; i < w; i++) {
            double x = (p.pcm[2 * (a + i)] + p.pcm[2 * (a + i) + 1]) / 65536.0, y = (p.pcm[2 * (b + i)] + p.pcm[2 * (b + i) + 1]) / 65536.0;
            ea += x * x; eb += y * y;
        }
        // saut d'échantillon au point de jointure (après le fondu de 3 ms il reste surtout le saut de niveau)
        double xa = (p.pcm[2 * ((int) fin - 1)] + p.pcm[2 * ((int) fin - 1) + 1]) / 65536.0, xb = (p.pcm[2 * b] + p.pcm[2 * b + 1]) / 65536.0;
        diff = Math.abs(xa - xb);
        double ra = Math.sqrt(ea / w), rb = Math.sqrt(eb / w), m = Math.max(1e-4, Math.max(ra, rb));
        double niveau = 1 - Math.min(1, Math.abs(ra - rb) / m);
        double saut = 1 - Math.min(1, diff / (2 * m + 1e-3));
        return Math.max(0, Math.min(1, 0.6 * niveau + 0.4 * saut));
    }
}
