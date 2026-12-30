package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Platine;

/** Effets et réglages de lecture d'une platine : écho, phaser, flanger, tonalité, plage du tempo. */
public final class PageEffets implements Page {
    private final MainActivity a; private final FrameLayout zone; private final View vue; private final BoutonNeon[] choix = new BoutonNeon[4];
    private int platine;

    public PageEffets(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        LinearLayout haut = Outils.ligne(a);
        for (int i = 0; i < 4; i++) { int k = i; choix[i] = new BoutonNeon(a, L.t("Platine") + " " + (i + 1), Neon.PLATINES[i]).action(() -> afficher(k)); haut.addView(choix[i]); }
        c.addView(haut);
        zone = new FrameLayout(a); c.addView(zone);
        vue = Outils.defilant(a, c);
        afficher(0);
    }

    private void afficher(int n) {
        platine = n; for (int i = 0; i < 4; i++) choix[i].allume(i == n);
        Platine p = a.moteur.table.platines[n]; int col = Neon.PLATINES[n];
        LinearLayout c = Outils.colonne(a);
        // Écho
        c.addView(Outils.titre(a, L.t("ÉCHO (calé sur le tempo)"), col));
        LinearLayout e = Outils.ligne(a);
        BoutonNeon on = interrupteur(p.echo.actif, v -> p.echo.actif = v, col);
        double[] temps = {0.25, 0.5, 0.75, 1, 2}; String[] tn = {"1/4", "1/2", "3/4", "1", "2"};
        BoutonNeon bt = new BoutonNeon(a, L.t("Temps") + " " + tn[indice(temps, p.echo.temps)], col);
        bt.action(() -> a.choisir(L.t("Durée de l'écho (en temps)"), tn, i -> { p.echo.temps = temps[i]; bt.texte(L.t("Temps") + " " + tn[i]); }));
        e.addView(on); e.addView(bt);
        e.addView(new Potard(a, L.t("Retour"), 0, 0.9, 0.45, col).format("%.2f").ecouteur(v -> p.echo.retour = v), Outils.poids(1));
        e.addView(new Potard(a, L.t("Dosage"), 0, 1, 0.4, col).format("%.2f").ecouteur(v -> p.echo.dosage = v), Outils.poids(1));
        c.addView(e);
        // Phaser
        c.addView(Outils.titre(a, L.t("PHASER"), col));
        LinearLayout ph = Outils.ligne(a);
        ph.addView(interrupteur(p.phaser.actif, v -> p.phaser.actif = v, col));
        ph.addView(new Potard(a, L.t("Cycle (temps)"), 0.5, 32, 4, col).format("%.1f").ecouteur(v -> p.phaser.vitesseTemps = v), Outils.poids(1));
        ph.addView(new Potard(a, L.t("Profondeur"), 0, 1, 0.8, col).format("%.2f").ecouteur(v -> p.phaser.profondeur = v), Outils.poids(1));
        ph.addView(new Potard(a, L.t("Retour"), 0, 0.9, 0.5, col).format("%.2f").ecouteur(v -> p.phaser.retour = v), Outils.poids(1));
        ph.addView(new Potard(a, L.t("Dosage"), 0, 1, 0.5, col).format("%.2f").ecouteur(v -> p.phaser.dosage = v), Outils.poids(1));
        c.addView(ph);
        // Flanger
        c.addView(Outils.titre(a, L.t("FLANGER"), col));
        LinearLayout fl = Outils.ligne(a);
        fl.addView(interrupteur(p.flanger.actif, v -> p.flanger.actif = v, col));
        fl.addView(new Potard(a, L.t("Cycle (temps)"), 0.5, 32, 8, col).format("%.1f").ecouteur(v -> p.flanger.vitesseTemps = v), Outils.poids(1));
        fl.addView(new Potard(a, L.t("Retour"), 0, 0.9, 0.6, col).format("%.2f").ecouteur(v -> p.flanger.retour = v), Outils.poids(1));
        fl.addView(new Potard(a, L.t("Dosage"), 0, 1, 0.5, col).format("%.2f").ecouteur(v -> p.flanger.dosage = v), Outils.poids(1));
        c.addView(fl);
        // Lecture
        c.addView(Outils.titre(a, L.t("LECTURE"), col));
        LinearLayout le = Outils.ligne(a);
        BoutonNeon verrou = new BoutonNeon(a, L.t("Verrou de tonalité"), col);
        verrou.allume(p.verrouTonalite); verrou.action(() -> { p.verrouTonalite = !p.verrouTonalite; verrou.allume(p.verrouTonalite); });
        le.addView(verrou);
        Potard ton = new Potard(a, L.t("Tonalité ½t"), -12, 12, 0, col).format("%+.0f"); ton.valeur(p.tonaliteDemiTons);
        ton.ecouteur(v -> p.tonaliteDemiTons = Math.round(v));
        le.addView(ton, Outils.poids(1));
        Potard gain = new Potard(a, L.t("Gain ×"), 0, 4, 1, col).format("%.2f"); gain.valeur(p.gain); gain.ecouteur(v -> p.gain = v);
        le.addView(gain, Outils.poids(1));
        Potard res = new Potard(a, L.t("Résonance filtre"), 0.5, 6, 1.2, col).format("%.1f"); res.valeur(p.filtre.resonance); res.ecouteur(v -> p.filtre.resonance = v);
        le.addView(res, Outils.poids(1));
        String[] plages = {"±8 %", "±16 %", "±50 %"}; double[] pv = {0.08, 0.16, 0.5};
        BoutonNeon plage = new BoutonNeon(a, L.t("Plage tempo") + " " + plages[indice(pv, p.plageTempo)], col);
        plage.action(() -> a.choisir(L.t("Plage du curseur de tempo"), plages, i -> { p.plageTempo = pv[i]; a.construire(); }));
        le.addView(plage);
        c.addView(le);
        c.addView(Outils.texte(a, L.t("Verrou de tonalité : le tempo change sans rendre la voix aiguë (léger flou au-delà de ±8 %)."), Neon.GRIS, 11));
        zone.removeAllViews(); zone.addView(c);
    }

    interface SurBool { void v(boolean b); }
    private BoutonNeon interrupteur(boolean depart, SurBool s, int col) {
        BoutonNeon b = new BoutonNeon(a, depart ? L.t("ACTIF") : L.t("ÉTEINT"), col); b.allume(depart);
        b.action(() -> { boolean n = !b.allume(); b.allume(n); b.texte(n ? L.t("ACTIF") : L.t("ÉTEINT")); s.v(n); });
        return b;
    }
    private static int indice(double[] t, double v) { int best = 0; for (int i = 1; i < t.length; i++) if (Math.abs(t[i] - v) < Math.abs(t[best] - v)) best = i; return best; }

    @Override public View vue() { return vue; }
}
