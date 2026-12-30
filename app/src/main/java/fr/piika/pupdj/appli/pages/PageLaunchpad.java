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
    private final MainActivity a; private final View vue; private BoutonNeon jam; private TextView etatIA; private final VuePad[] pads = new VuePad[Launchpad.PADS];
    /** Une couleur par rangée, comme Pup Pad (rose, ambre, violet, cyan), puis vert et rouge au choix. */
    private static final int[] COULEURS = {Neon.ROSE, Neon.JAUNE, Neon.VIOLET, Neon.CYAN, Neon.VERT, Neon.ROUGE};

    public PageLaunchpad(MainActivity a) {
        this.a = a; Launchpad lp = a.moteur.table.launchpad;
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.titre(a, "PUP PAD", Neon.ROSE));
        c.addView(Outils.texte(a, L.t("Toucher un pad = le jouer. Appui long = choisir son son, boucle, couleur, volume."), Neon.GRIS, 11));
        LinearLayout grille = Outils.colonne(a);
        for (int r = 0; r < 4; r++) {
            LinearLayout l = Outils.ligne(a);
            for (int k = 0; k < 4; k++) {
                int i = r * 4 + k;
                pads[i] = new VuePad(a, COULEURS[lp.couleurs[i] % COULEURS.length]).frappe(() -> lp.frapper(i)).reglage(() -> regler(i));
                l.addView(pads[i], new LinearLayout.LayoutParams(0, Neon.dpi(a, 76), 1));
            }
            grille.addView(l);
        }
        // La grille reste carrée et centrée, même sur un écran large.
        LinearLayout centre = Outils.ligne(a); centre.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        centre.addView(grille, new LinearLayout.LayoutParams(Neon.dpi(a, 4 * 84), -2));
        c.addView(centre);
        LinearLayout b = Outils.ligne(a);
        b.addView(new BoutonNeon(a, L.t("Tout arrêter"), Neon.ROUGE).action(lp::toutArreter));
        Curseur v = new Curseur(a, L.t("Volume des pads"), false, 0, 1, 0.8, Neon.JAUNE).ecouteur(x -> lp.volumeGeneral = x); v.valeur(lp.volumeGeneral);
        b.addView(v, Outils.poids(1));
        c.addView(b);
        c.addView(Outils.titre(a, L.t("IA DU LAUNCHPAD"), Neon.VIOLET));
        LinearLayout ia = Outils.ligne(a);
        BoutonNeon cal = new BoutonNeon(a, L.t("Calage sur le temps"), Neon.VIOLET); cal.allume(lp.calage);
        cal.action(() -> { lp.calage = !lp.calage; cal.allume(lp.calage); });
        jam = new BoutonNeon(a, L.t("Jam IA"), Neon.VERT);
        jam.action(() -> { if (!lp.jamIA && !lp.ia.saitQuelqueChose()) { a.message(L.t("L'IA n'a pas encore assez écouté : joue des pads sur au moins 2 mesures pendant qu'un morceau tourne.")); return; } lp.jamIA = !lp.jamIA; });
        Potard au = new Potard(a, L.t("Audace"), 0.2, 2, 1, Neon.VIOLET).format("%.1f").ecouteur(x -> lp.audaceIA = x); au.valeur(lp.audaceIA);
        ia.addView(cal); ia.addView(jam);
        ia.addView(new BoutonNeon(a, L.t("Exporter (ONNX)"), Neon.VIOLET).action(() -> a.creerFichier("launchpad-ia.onnx", "application/octet-stream", u -> {
            try { a.ecrireUri(u, lp.ia.versOnnx()); a.message(L.t("Modèle exporté au format ONNX.")); } catch (java.io.IOException e) { a.message(e.getMessage()); } })));
        ia.addView(new BoutonNeon(a, L.t("Importer (ONNX)"), Neon.VIOLET).action(() -> a.ouvrirFichier(new String[]{"application/octet-stream", "*/*"}, u -> {
            try { lp.ia = fr.piika.pupdj.coeur.ia.LaunchpadIA.depuisOnnx(a.lireUri(u, 1 << 20)); a.moteur.sauverIA(); a.message(L.t("Modèle importé.")); }
            catch (java.io.IOException e) { a.message(L.t("Modèle refusé :") + " " + e.getMessage()); } })));
        ia.addView(new BoutonNeon(a, L.t("Oublier"), Neon.ROUGE).action(() -> a.confirmer(L.t("Effacer ce que l'IA du launchpad a appris ?"), L.t("Pense à exporter le modèle avant si tu veux le garder."), () -> { lp.jamIA = false; lp.ia.oublier(); a.moteur.sauverIA(); })));
        HorizontalScrollView hi = new HorizontalScrollView(a); hi.addView(ia); c.addView(hi);
        LinearLayout la = Outils.ligne(a); la.addView(au, new LinearLayout.LayoutParams(Neon.dpi(a, 90), -2)); c.addView(la);
        etatIA = Outils.texte(a, "", Neon.GRIS, 11); c.addView(etatIA);
        c.addView(Outils.texte(a, L.t("L'IA apprend à quel moment de la mesure tu tapes chaque pad (quand un morceau avec tempo joue). En Jam IA, elle joue les pads avec toi dans ton style, toujours calés sur le temps. Elle ne touche jamais aux pads en boucle."), Neon.GRIS, 11));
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
            pads[i].etat(lp.noms[i], lp.sons[i] != null, lp.enBoucle[i], lp.joue(i));
        }
        jam.allume(lp.jamIA);
        String e = String.format(L.t("Mesures écoutées :") + " %.0f", lp.ia.mesuresEcoutees) + (a.moteur.table.bpmGeneral() > 0 ? "" : " · " + L.t("aucun tempo ne joue : l'IA n'écoute pas et le calage est en pause"));
        if (!e.contentEquals(etatIA.getText())) etatIA.setText(e);
    }
}
