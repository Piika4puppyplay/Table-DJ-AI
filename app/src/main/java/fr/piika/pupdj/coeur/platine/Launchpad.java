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

    public Launchpad() { java.util.Arrays.fill(volumes, 0.9f); java.util.Arrays.fill(pos, -1); }

    public void frapper(int i) { if (sons[i] == null) return; if (enBoucle[i] && joue[i]) { joue[i] = false; return; } pos[i] = 0; joue[i] = true; }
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
