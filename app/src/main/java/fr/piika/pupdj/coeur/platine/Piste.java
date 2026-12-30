package fr.piika.pupdj.coeur.platine;

/**
 * Un morceau décodé en mémoire : PCM 16 bits stéréo entrelacé à 44,1 kHz,
 * plus ce que l'analyse en a appris (tempo, premier temps, tonalité).
 */
public final class Piste {
    public static final int FE = 44100;
    public final short[] pcm;      // G, D, G, D…
    public final int trames;
    public final String titre;
    public final String source;    // adresse du fichier (pour la reprise du mix)
    public volatile double bpm;            // 0 = inconnu
    public volatile double premierTemps;   // en trames
    public volatile String tonalite = "";  // ex. « 8A (la mineur) »
    public volatile int tonaliteCamelot;   // 1..12, 0 = inconnu
    public volatile boolean mineur;
    public final float[] apercu;   // pic par bloc de 1024 trames, pour la forme d'onde

    public Piste(short[] pcm, String titre, String source) {
        this.pcm = pcm; this.trames = pcm.length / 2; this.titre = titre; this.source = source;
        int nb = Math.max(1, trames / 1024);
        apercu = new float[nb];
        for (int b = 0; b < nb; b++) {
            int m = 0, fin = Math.min(trames, (b + 1) * 1024) * 2;
            for (int i = b * 2048; i < fin; i++) { int v = Math.abs(pcm[i]); if (v > m) m = v; }
            apercu[b] = m / 32768f;
        }
    }

    public double secondes() { return trames / (double) FE; }

    /** Durée d'un temps en trames (0 si tempo inconnu). */
    public double tramesParTemps() { return bpm > 0 ? FE * 60.0 / bpm : 0; }

    /** Position (trames) du temps le plus proche. */
    public double caleSurTemps(double pos) {
        double t = tramesParTemps(); if (t <= 0) return pos;
        return premierTemps + Math.round((pos - premierTemps) / t) * t;
    }

    /** Mono flottant (pour les analyses). */
    public float[] mono() {
        float[] m = new float[trames];
        for (int i = 0; i < trames; i++) m[i] = (pcm[2 * i] + pcm[2 * i + 1]) / 65536f;
        return m;
    }
}
