package fr.piika.pupdj.coeur.dsp;

/**
 * Le bouton « filtre » d'une table DJ : à gauche passe-bas, à droite passe-haut,
 * au centre rien. Valeur de -1 à 1.
 */
public final class FiltreDJ {
    public volatile double valeur; // -1..1
    public volatile double resonance = 1.2;
    private final Biquad bq;
    private boolean etaitActif;

    public FiltreDJ(double fe) { bq = new Biquad(fe); }

    public void traiter(float[] l, float[] r, int n) {
        double v = valeur;
        if (Math.abs(v) < 0.02) { if (etaitActif) { bq.vider(); etaitActif = false; } return; }
        etaitActif = true;
        if (v < 0) bq.regler(Biquad.Type.PASSE_BAS, 20000 * Math.pow(10, v * 2.0), resonance, 0);
        else bq.regler(Biquad.Type.PASSE_HAUT, 20 * Math.pow(10, v * 2.4), resonance, 0);
        bq.traiter(l, r, n);
    }
}
