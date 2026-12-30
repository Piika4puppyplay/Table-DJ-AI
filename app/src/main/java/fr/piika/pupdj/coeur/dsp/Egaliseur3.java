package fr.piika.pupdj.coeur.dsp;

/** Égaliseur DJ 3 bandes par platine (graves, médiums, aigus) avec coupure totale. */
public final class Egaliseur3 {
    public static final double MIN_DB = -26, MAX_DB = 6;
    private final Biquad bas, milieu, haut;
    public volatile double gravesDb, mediumsDb, aigusDb;

    public Egaliseur3(double fe) { bas = new Biquad(fe); milieu = new Biquad(fe); haut = new Biquad(fe); }

    public void traiter(float[] l, float[] r, int n) {
        if (gravesDb == 0 && mediumsDb == 0 && aigusDb == 0) return;
        bas.regler(Biquad.Type.PLATEAU_BAS, 220, 0.707, gravesDb);
        milieu.regler(Biquad.Type.CLOCHE, 1000, 0.6, mediumsDb);
        haut.regler(Biquad.Type.PLATEAU_HAUT, 4500, 0.707, aigusDb);
        bas.traiter(l, r, n); milieu.traiter(l, r, n); haut.traiter(l, r, n);
    }
}
