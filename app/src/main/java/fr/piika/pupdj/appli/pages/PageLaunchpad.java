package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Launchpad;

/** Launchpad 4×4 personnalisable : toucher = jouer ; appui long = régler le pad. */
public final class PageLaunchpad implements Page {
    private final MainActivity a; private final View vue; private final BoutonNeon[] pads = new BoutonNeon[Launchpad.PADS];
    private static final int[] COULEURS = {Neon.CYAN, Neon.ROSE, Neon.VERT, Neon.JAUNE, Neon.VIOLET, Neon.ROUGE};

    public PageLaunchpad(MainActivity a) {
        this.a = a; Launchpad lp = a.moteur.table.launchpad;
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.texte(a, L.t("Toucher un pad = le jouer. Appui long = choisir son son, boucle, couleur, volume."), Neon.GRIS, 11));
        for (int r = 0; r < 4; r++) {
            LinearLayout l = Outils.ligne(a);
            for (int k = 0; k < 4; k++) {
                int i = r * 4 + k;
                pads[i] = new BoutonNeon(a, "", COULEURS[lp.couleurs[i] % COULEURS.length]).action(() -> lp.frapper(i)).actionLongue(() -> regler(i));
                l.addView(pads[i], new LinearLayout.LayoutParams(0, Neon.dpi(a, 64), 1));
            }
            c.addView(l);
        }
        LinearLayout b = Outils.ligne(a);
        b.addView(new BoutonNeon(a, L.t("Tout arrêter"), Neon.ROUGE).action(lp::toutArreter));
        Curseur v = new Curseur(a, L.t("Volume des pads"), false, 0, 1, 0.8, Neon.JAUNE).ecouteur(x -> lp.volumeGeneral = x); v.valeur(lp.volumeGeneral);
        b.addView(v, Outils.poids(1));
        c.addView(b);
        vue = Outils.defilant(a, c);
    }

    private void regler(int i) {
        Launchpad lp = a.moteur.table.launchpad;
        String[] o = {L.t("Choisir un son…"), lp.enBoucle[i] ? L.t("Jouer une seule fois") : L.t("Jouer en boucle"), L.t("Changer la couleur"), L.t("Volume fort / moyen / doux"), L.t("Vider le pad")};
        a.choisir(L.t("Pad") + " " + (i + 1), o, k -> {
            switch (k) {
                case 0: a.ouvrirFichier(MainActivity.TYPES_AUDIO, u -> a.chargerPad(i, u)); break;
                case 1: lp.enBoucle[i] = !lp.enBoucle[i]; break;
                case 2: lp.couleurs[i] = (lp.couleurs[i] + 1) % COULEURS.length; pads[i].couleur(COULEURS[lp.couleurs[i]]); break;
                case 3: lp.volumes[i] = lp.volumes[i] > 0.8f ? 0.6f : lp.volumes[i] > 0.5f ? 0.35f : 0.95f; break;
                default: lp.sons[i] = null; lp.noms[i] = null;
            }
        });
    }

    @Override public View vue() { return vue; }

    @Override public void rafraichir() {
        Launchpad lp = a.moteur.table.launchpad;
        for (int i = 0; i < Launchpad.PADS; i++) {
            String n = lp.noms[i]; if (n != null && n.length() > 10) n = n.substring(0, 10);
            pads[i].texte(n == null ? "·" : (lp.enBoucle[i] ? "⟲ " : "") + n);
            pads[i].allume(lp.joue(i));
        }
    }
}
