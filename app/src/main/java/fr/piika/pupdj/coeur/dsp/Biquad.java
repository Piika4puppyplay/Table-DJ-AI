package fr.piika.pupdj.coeur.dsp;

/**
 * Filtre biquad stéréo (formules RBJ). Un seul métier : filtrer.
 * Aucun lien avec Android : réutilisable tel quel sous PuppyOS.
 */
public final class Biquad {
    public enum Type { PASSE_BAS, PASSE_HAUT, CLOCHE, PLATEAU_BAS, PLATEAU_HAUT }

    private double b0 = 1, b1, b2, a1, a2;
    private double xl1, xl2, yl1, yl2, xr1, xr2, yr1, yr2;
    private Type type; private double freq = -1, q = -1, gainDb = Double.NaN;
    private final double fe;

    public Biquad(double frequenceEchantillonnage) { this.fe = frequenceEchantillonnage; }

    /** Ne recalcule les coefficients que si un réglage a vraiment changé. */
    public void regler(Type t, double f, double qq, double g) {
        if (t == type && f == freq && qq == q && g == gainDb) return;
        type = t; freq = f; q = qq; gainDb = g;
        f = Math.max(10, Math.min(f, fe * 0.45));
        double w0 = 2 * Math.PI * f / fe, cos = Math.cos(w0), sin = Math.sin(w0);
        double alpha = sin / (2 * qq), A = Math.pow(10, g / 40.0);
        double nb0, nb1, nb2, na0, na1, na2;
        switch (t) {
            case PASSE_BAS:
                nb0 = (1 - cos) / 2; nb1 = 1 - cos; nb2 = (1 - cos) / 2;
                na0 = 1 + alpha; na1 = -2 * cos; na2 = 1 - alpha; break;
            case PASSE_HAUT:
                nb0 = (1 + cos) / 2; nb1 = -(1 + cos); nb2 = (1 + cos) / 2;
                na0 = 1 + alpha; na1 = -2 * cos; na2 = 1 - alpha; break;
            case CLOCHE:
                nb0 = 1 + alpha * A; nb1 = -2 * cos; nb2 = 1 - alpha * A;
                na0 = 1 + alpha / A; na1 = -2 * cos; na2 = 1 - alpha / A; break;
            case PLATEAU_BAS: {
                double s = 2 * Math.sqrt(A) * alpha;
                nb0 = A * ((A + 1) - (A - 1) * cos + s);
                nb1 = 2 * A * ((A - 1) - (A + 1) * cos);
                nb2 = A * ((A + 1) - (A - 1) * cos - s);
                na0 = (A + 1) + (A - 1) * cos + s;
                na1 = -2 * ((A - 1) + (A + 1) * cos);
                na2 = (A + 1) + (A - 1) * cos - s; break; }
            default: {
                double s = 2 * Math.sqrt(A) * alpha;
                nb0 = A * ((A + 1) + (A - 1) * cos + s);
                nb1 = -2 * A * ((A - 1) + (A + 1) * cos);
                nb2 = A * ((A + 1) + (A - 1) * cos - s);
                na0 = (A + 1) - (A - 1) * cos + s;
                na1 = 2 * ((A - 1) - (A + 1) * cos);
                na2 = (A + 1) - (A - 1) * cos - s; }
        }
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0;
    }

    public void traiter(float[] l, float[] r, int n) {
        for (int i = 0; i < n; i++) {
            double x = l[i];
            double y = b0 * x + b1 * xl1 + b2 * xl2 - a1 * yl1 - a2 * yl2;
            xl2 = xl1; xl1 = x; yl2 = yl1; yl1 = y; l[i] = (float) y;
            x = r[i];
            y = b0 * x + b1 * xr1 + b2 * xr2 - a1 * yr1 - a2 * yr2;
            xr2 = xr1; xr1 = x; yr2 = yr1; yr1 = y; r[i] = (float) y;
        }
        // Anti-dénormaux : évite que le processeur ralentisse sur du quasi-silence.
        if (Math.abs(yl1) < 1e-20) { yl1 = yl2 = 0; }
        if (Math.abs(yr1) < 1e-20) { yr1 = yr2 = 0; }
    }

    public void vider() { xl1 = xl2 = yl1 = yl2 = xr1 = xr2 = yr1 = yr2 = 0; }
}
