package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.dsp.Egaliseur10;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Table;

/** Sortie générale : égaliseur 10 bandes, balance, élargissement stéréo, limiteur. */
public final class PageSortie implements Page {
    private final View vue; private final Curseur[] bandes = new Curseur[10];

    public PageSortie(MainActivity a) {
        Table t = a.moteur.table;
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.titre(a, L.t("ÉGALISEUR 10 BANDES (sortie générale)"), Neon.VERT));
        LinearLayout eq = Outils.ligne(a);
        for (int i = 0; i < 10; i++) {
            int k = i; double f = Egaliseur10.FREQUENCES[i];
            String nom = f >= 1000 ? (int) (f / 1000) + "k" : String.valueOf((int) f);
            bandes[i] = new Curseur(a, nom, true, -12, 12, 0, Neon.VERT).format("%+.0f").ecouteur(v -> t.eq10.gainsDb[k] = v);
            bandes[i].valeur(t.eq10.gainsDb[i]);
            eq.addView(bandes[i], new LinearLayout.LayoutParams(0, Neon.dpi(a, 170), 1));
        }
        c.addView(eq);
        LinearLayout l = Outils.ligne(a);
        BoutonNeon on = new BoutonNeon(a, t.eq10.actif ? L.t("Égaliseur actif") : L.t("Égaliseur éteint"), Neon.VERT); on.allume(t.eq10.actif);
        on.action(() -> { t.eq10.actif = !t.eq10.actif; on.allume(t.eq10.actif); on.texte(t.eq10.actif ? L.t("Égaliseur actif") : L.t("Égaliseur éteint")); });
        BoutonNeon zero = new BoutonNeon(a, L.t("Tout à zéro"), Neon.VERT).action(() -> { for (int i = 0; i < 10; i++) { t.eq10.gainsDb[i] = 0; bandes[i].valeur(0); } });
        String[] noms = {L.t("Plat"), L.t("Club (graves)"), L.t("Voix"), L.t("Brillant"), L.t("Petit haut-parleur")};
        double[][] pre = {{0,0,0,0,0,0,0,0,0,0},{6,5,3,0,-1,-1,0,1,2,2},{-2,-1,0,2,4,4,3,1,0,-1},{0,0,0,0,0,1,2,4,5,5},{-12,-8,-2,2,3,2,1,0,0,0}};
        BoutonNeon pres = new BoutonNeon(a, L.t("Préréglages"), Neon.VERT).action(() -> a.choisir(L.t("Préréglages"), noms, i -> { for (int b = 0; b < 10; b++) { t.eq10.gainsDb[b] = pre[i][b]; bandes[b].valeur(pre[i][b]); } }));
        l.addView(on); l.addView(zero); l.addView(pres);
        c.addView(l);
        c.addView(Outils.titre(a, L.t("STÉRÉO ET PROTECTION"), Neon.CYAN));
        LinearLayout s = Outils.ligne(a);
        Potard bal = new Potard(a, L.t("Balance"), -1, 1, 0, Neon.CYAN).format("%+.2f"); bal.valeur(t.stereo.balance); bal.ecouteur(v -> t.stereo.balance = v);
        Potard larg = new Potard(a, L.t("Largeur"), 0, 2, 1, Neon.CYAN).format("%.2f"); larg.valeur(t.stereo.largeur); larg.ecouteur(v -> t.stereo.largeur = v);
        Potard plaf = new Potard(a, L.t("Plafond"), 0.5, 1, 0.97, Neon.ROSE).format("%.2f"); plaf.valeur(t.limiteur.plafond); plaf.ecouteur(v -> t.limiteur.plafond = v);
        BoutonNeon lim = new BoutonNeon(a, L.t("Limiteur"), Neon.ROSE); lim.allume(t.limiteur.actif);
        lim.action(() -> { if (t.limiteur.actif) a.confirmer(L.t("Couper le limiteur ?"), L.t("Sans limiteur, le son peut saturer et abîmer des enceintes ou tes oreilles."), () -> { t.limiteur.actif = false; lim.allume(false); }); else { t.limiteur.actif = true; lim.allume(true); } });
        s.addView(bal, Outils.poids(1)); s.addView(larg, Outils.poids(1)); s.addView(plaf, Outils.poids(1)); s.addView(lim);
        c.addView(s);
        c.addView(Outils.texte(a, L.t("Largeur : 0 = mono, 1 = normal, 2 = très large. Le limiteur empêche toute saturation de la sortie."), Neon.GRIS, 11));
        vue = Outils.defilant(a, c);
    }

    @Override public View vue() { return vue; }
}
