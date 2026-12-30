package fr.piika.pupdj.coeur.platine;

/**
 * Launchpad : 16 pads, chacun joue un son court (« one-shot ») ou en boucle
 * calée sur le tempo général. Chaque pad a son volume et sa couleur.
 */
public final class Launchpad {
    public static final int PADS = 16;
    public final Piste[] sons = new Piste[PADS];
    public final String[] noms = new String[PADS];
    public final boolean[] enBoucle = new boolean[PADS];
    public final float[] volumes = new float[PADS];
    public final int[] couleurs = new int[PADS];
    private final double[] pos = new double[PADS];
    private final boolean[] joue = new boolean[PADS];
    public volatile double volumeGeneral = 0.8;
    /** Frappes calées sur la double-croche suivante (si un tempo joue). */
    public volatile boolean calage = true;
    /** L'IA joue avec toi. */
    public volatile boolean jamIA;
    public volatile double audaceIA = 1.0;
    /** Prévenu quand l'IA joue un pad seule (fil audio : ne rien faire de lourd). */
    public interface EcouteurJam { void joue(int pad, int pas); }
    public volatile EcouteurJam ecouteurJam;
    public volatile fr.piika.pupdj.coeur.ia.LaunchpadIA ia = new fr.piika.pupdj.coeur.ia.LaunchpadIA();
    private volatile int enAttente;          // pads à lancer au prochain pas (bits)
    private volatile boolean horlogeActive;  // un tempo joue
    private volatile long pasCourant = Long.MIN_VALUE; private volatile double derniereValeur;
    private final java.util.Random hasard = new java.util.Random();

    public Launchpad() { java.util.Arrays.fill(volumes, 0.9f); java.util.Arrays.fill(pos, -1); for (int i = 0; i < PADS; i++) couleurs[i] = i / 4; }

    /** Toucher d'un pad par l'utilisateur. */
    public void frapper(int i) {
        if (sons[i] == null) return;
        if (enBoucle[i] && joue[i]) { joue[i] = false; return; }
        // Calage : frappe dans la 1re moitié de la double-croche → elle part tout de suite (en retard de
        // moins d'une demi-double-croche, inaudible) ; dans la 2e moitié → elle part au pas suivant.
        if (calage && horlogeActive && derniereValeur - pasCourant >= 0.5) { synchronized (this) { enAttente |= 1 << i; } return; }
        lancer(i);
        apprendreMaintenant(i);
    }

    private void lancer(int i) { pos[i] = 0; joue[i] = true; }

    private void apprendreMaintenant(int i) { long p = pasCourant; if (horlogeActive && p != Long.MIN_VALUE) ia.apprendre(i, (int) Math.floorMod(p, 16), Math.floorDiv(p, 16)); }

    /**
     * Fil audio : appelé à chaque bloc avec la position de la platine meneuse
     * en double-croches (NaN si aucun tempo ne joue).
     */
    public void horloge(double doublesCroches) {
        if (Double.isNaN(doublesCroches)) { horlogeActive = false; pasCourant = Long.MIN_VALUE;
            int att; synchronized (this) { att = enAttente; enAttente = 0; }
            for (int i = 0; i < PADS; i++) if ((att & (1 << i)) != 0) lancer(i);
            return; }
        horlogeActive = true; derniereValeur = doublesCroches;
        long p = (long) Math.floor(doublesCroches);
        if (p == pasCourant) return;
        pasCourant = p;
        int att; synchronized (this) { att = enAttente; enAttente = 0; }
        int pasMesure = (int) Math.floorMod(p, 16); long mesure = Math.floorDiv(p, 16);
        for (int i = 0; i < PADS; i++) if ((att & (1 << i)) != 0) { lancer(i); ia.apprendre(i, pasMesure, mesure); }
        if (jamIA && ia.saitQuelqueChose()) {
            boolean[] dispo = new boolean[PADS];
            for (int i = 0; i < PADS; i++) dispo[i] = sons[i] != null && !enBoucle[i] && (att & (1 << i)) == 0;
            int m = ia.choisir(pasMesure, audaceIA, dispo, hasard);
            EcouteurJam ej = ecouteurJam;
            for (int i = 0; i < PADS; i++) if ((m & (1 << i)) != 0) { lancer(i); if (ej != null) ej.joue(i, pasMesure); }
        }
    }
    public boolean joue(int i) { return joue[i]; }
    public boolean joueQuelquechose() { for (boolean b : joue) if (b) return true; return false; }
    public void toutArreter() { java.util.Arrays.fill(joue, false); }

    /** Ajoute les pads en cours au mélange. */
    public void mixer(float[] l, float[] r, int n) {
        float vg = (float) volumeGeneral;
        for (int p = 0; p < PADS; p++) {
            if (!joue[p]) continue;
            Piste s = sons[p]; if (s == null) { joue[p] = false; continue; }
            int i0 = (int) pos[p]; float v = volumes[p] * vg;
            for (int i = 0; i < n; i++) {
                if (i0 >= s.trames) { if (enBoucle[p]) i0 = 0; else { joue[p] = false; break; } }
                l[i] += s.pcm[2 * i0] / 32768f * v; r[i] += s.pcm[2 * i0 + 1] / 32768f * v; i0++;
            }
            pos[p] = i0;
        }
    }
}
