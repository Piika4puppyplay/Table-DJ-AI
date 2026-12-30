package fr.piika.pupdj.coeur.platine;

import fr.piika.pupdj.coeur.dsp.*;

/**
 * Une platine : lecture, tempo, tonalité, repères, boucle, égaliseur 3 bandes,
 * filtre, effets (écho, phaser, flanger). Les réglages sont écrits par
 * l'interface et lus par le fil audio.
 */
public final class Platine {
    public enum Cote { A, B, AUCUN }

    public final int numero;
    public volatile Piste piste;
    public volatile boolean lecture;
    public volatile double tempo = 1.0;            // vitesse : 1 = normale
    public volatile double plageTempo = 0.08;      // ±8 %, ±16 %, ±50 %
    public volatile boolean verrouTonalite = true; // garder la tonalité quand on change le tempo
    public volatile double tonaliteDemiTons = 0;
    public volatile double volume = 0.85;          // fader de voie
    public volatile double gain = 1.0;
    public volatile double gainAuto = 1.0;         // piloté par l'enchaîneur
    public volatile double poussee = 0;            // rattrapage manuel (±)
    public volatile Cote cote;
    public volatile double repere = 0;             // CUE, en trames
    public volatile double pointEntree = -1, pointSortie = -1;
    public volatile double boucleDebut = -1, boucleFin = -1;
    public volatile boolean boucle;
    public volatile float niveau;                  // vu-mètre
    /** 4 moments clés (hot cues), en trames ; -1 = vide. */
    public final double[] moments = {-1, -1, -1, -1};
    /** Coups de platine : frein (le disque ralentit jusqu'à l'arrêt) et retour arrière (spinback). */
    public enum Coup { AUCUN, FREIN, RETOUR }
    private volatile Coup coup = Coup.AUCUN; private double coupMul = 1, coupPas;
    /** Roll : tant qu'il est tenu, rejoue en boucle une fraction de temps ; au relâché, le morceau reprend où il en serait (rien de décalé). */
    public volatile double rollTemps = 0;
    private double rollDebut = -1, rollFantome;

    public final Egaliseur3 eq = new Egaliseur3(Piste.FE);
    public final FiltreDJ filtre = new FiltreDJ(Piste.FE);
    public final Echo echo = new Echo(Piste.FE);
    public final Phaser phaser = new Phaser(Piste.FE);
    public final Flanger flanger = new Flanger(Piste.FE);
    private final DecalageTonalite tonalite = new DecalageTonalite(Piste.FE);

    private double pos;          // position de lecture en trames (fil audio)
    private volatile double demandeSaut = -1;

    public Platine(int numero) { this.numero = numero; cote = (numero % 2 == 1) ? Cote.A : Cote.B; }

    public double position() { return pos; }
    public void sauter(double trames) { demandeSaut = Math.max(0, trames); }

    /** Lance un coup de frein ou un retour arrière (le morceau s'arrête à la fin). */
    public void coup(Coup c) { if (piste != null && lecture) coup = c; }
    public Coup coupEnCours() { return coup; }

    /** Vitesse réelle de lecture. */
    public double vitesse() { return tempo * (1 + poussee); }

    /** Tempo joué (BPM du morceau × vitesse). */
    public double bpmJoue() { Piste p = piste; return p == null ? 0 : p.bpm * vitesse(); }

    /** Nombre de temps écoulés depuis le premier temps (peut être négatif). NaN si tempo inconnu. */
    public double tempsEcoules() {
        Piste p = piste; if (p == null || p.bpm <= 0) return Double.NaN;
        return (pos - p.premierTemps) / p.tramesParTemps();
    }

    /** Phase dans le temps courant : 0..1. */
    public double phaseTemps() {
        Piste p = piste; if (p == null || p.bpm <= 0) return 0;
        double t = p.tramesParTemps(), x = (pos - p.premierTemps) / t;
        return x - Math.floor(x);
    }

    public void calculer(float[] l, float[] r, int n) {
        Piste p = piste;
        if (demandeSaut >= 0) { pos = demandeSaut; demandeSaut = -1; }
        if (p == null || !lecture) {
            java.util.Arrays.fill(l, 0, n, 0f); java.util.Arrays.fill(r, 0, n, 0f);
            niveau *= 0.8f; return;
        }
        double v = vitesse();
        short[] d = p.pcm; int max = p.trames - 2;
        double bd = boucleDebut, bf = boucleFin; boolean bcl = boucle && bd >= 0 && bf > bd;
        // Coups de platine : préparés une fois au début du coup.
        Coup cp = coup; boolean coupActif = cp != Coup.AUCUN;
        if (cp != Coup.AUCUN && coupPas == 0) {
            if (cp == Coup.FREIN) { coupMul = 1; coupPas = -1.0 / (1.1 * Piste.FE); }       // arrêt en ~1,1 s
            else { coupMul = -3; coupPas = 3.0 / (1.4 * Piste.FE); }                       // recule vite puis s'arrête en ~1,4 s
        }
        // Roll : début et fin.
        double rt = rollTemps, rollLong = rt > 0 && p.bpm > 0 ? rt * p.tramesParTemps() : 0;
        if (rollLong > 0 && rollDebut < 0) { rollDebut = pos; rollFantome = pos; }
        else if (rollLong <= 0 && rollDebut >= 0) { pos = rollFantome; rollDebut = -1; }
        for (int i = 0; i < n; i++) {
            if (bcl && pos >= bf) pos = bd + (pos - bf);
            if (rollDebut >= 0) { rollFantome += v; if (pos >= rollDebut + rollLong) pos -= rollLong; }
            if (pos >= max || pos < 0) { l[i] = r[i] = 0; if (pos < 0) pos = 0; if (cp == Coup.AUCUN) continue; }
            else {
                int i0 = (int) pos; double f = pos - i0;
                // interpolation d'Hermite (4 points) : propre même avec un tempo modifié
                int im = Math.max(0, i0 - 1), i1 = i0 + 1, i2 = Math.min(max + 1, i0 + 2);
                l[i] = (float) (hermite(d[2 * im], d[2 * i0], d[2 * i1], d[2 * i2], f) / 32768.0);
                r[i] = (float) (hermite(d[2 * im + 1], d[2 * i0 + 1], d[2 * i1 + 1], d[2 * i2 + 1], f) / 32768.0);
            }
            if (cp != Coup.AUCUN) {
                pos += v * coupMul; coupMul += coupPas;
                if ((cp == Coup.FREIN && coupMul <= 0) || (cp == Coup.RETOUR && coupMul >= 0)) {
                    for (int k = i + 1; k < n; k++) l[k] = r[k] = 0;
                    lecture = false; coup = Coup.AUCUN; coupPas = 0; coupMul = 1; cp = Coup.AUCUN; break;
                }
            } else pos += v;
        }
        if (pos >= max) lecture = false;
        double rapport = Math.pow(2, tonaliteDemiTons / 12.0) * (verrouTonalite && !coupActif ? 1.0 / v : 1.0); // pendant un coup, le son descend comme un vrai disque
        tonalite.traiter(l, r, n, rapport);
        eq.traiter(l, r, n);
        filtre.traiter(l, r, n);
        double bpm = bpmJoue();
        echo.traiter(l, r, n, bpm);
        phaser.traiter(l, r, n, bpm);
        flanger.traiter(l, r, n, bpm);
        float g = (float) (gain), pic = 0;
        for (int i = 0; i < n; i++) {
            l[i] *= g; r[i] *= g;
            float a = Math.max(Math.abs(l[i]), Math.abs(r[i])); if (a > pic) pic = a;
        }
        niveau = Math.max(pic, niveau * 0.85f);
    }

    private static double hermite(double xm, double x0, double x1, double x2, double t) {
        double c = (x1 - xm) * 0.5, v = x0 - x1, w = c + v, a = w + v + (x2 - x0) * 0.5, b = w + a;
        return ((((a * t) - b) * t + c) * t + x0);
    }
}
