package fr.piika.pupdj.appli.pages;

import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.ia.Mashup;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;

/** Mashup auto : la voix d'une platine sur l'instru d'une autre, au même tempo et dans la même tonalité. */
final class PanneauMashup {
    final LinearLayout vue; private final MainActivity a; private final BoutonNeon bVoix, bInstru, creer; private final TextView etat;
    private int voix = 0, instru = 1; private volatile String travail = ""; private volatile int pct; private volatile String dernier = "";
    private final java.util.function.Consumer<Piste> resultat;

    PanneauMashup(MainActivity a, java.util.function.Consumer<Piste> resultat) {
        this.a = a; this.resultat = resultat;
        vue = Outils.panneau(a, Neon.VIOLET);
        vue.addView(Outils.titre(a, "🎭 " + L.t("MASHUP AUTO"), Neon.VIOLET));
        vue.addView(Outils.texte(a, L.t("La voix d'un morceau posée sur l'instru d'un autre : l'IA garde ce qui est au centre du mix (la voix, en général), l'étire au tempo de l'instru sans changer sa hauteur, la transpose dans la bonne tonalité et cale les premiers temps. Ce n'est pas une vraie séparation de pistes : il reste un peu de musique derrière la voix."), Neon.GRIS, 11));
        LinearLayout l = Outils.ligne(a);
        bVoix = new BoutonNeon(a, "", Neon.ROSE).action(() -> choisir(true));
        bInstru = new BoutonNeon(a, "", Neon.CYAN).action(() -> choisir(false));
        l.addView(bVoix); l.addView(bInstru);
        HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); vue.addView(h);
        creer = new BoutonNeon(a, "", Neon.VIOLET).action(this::creer);
        vue.addView(creer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 52)));
        etat = Outils.texte(a, "", Neon.TEXTE, 12); vue.addView(etat);
        maj();
    }

    private String nom(int i) { Piste x = a.moteur.table.platines[i].piste; return L.t("Platine") + " " + (i + 1) + (x == null ? " — " + L.t("vide") : " — " + x.titre); }

    private void choisir(boolean pourVoix) {
        String[] n = new String[4]; for (int i = 0; i < 4; i++) n[i] = nom(i);
        a.choisir(pourVoix ? L.t("La voix vient de…") : L.t("L'instru vient de…"), n, i -> { if (pourVoix) voix = i; else instru = i; maj(); });
    }

    private void creer() {
        if (!travail.isEmpty()) { a.message(L.t("L'IA travaille déjà, patiente.")); return; }
        Piste pv = a.moteur.table.platines[voix].piste, pi = a.moteur.table.platines[instru].piste;
        if (pv == null || pi == null) { a.message(L.t("Charge un morceau sur les deux platines choisies.")); return; }
        if (voix == instru) { a.message(L.t("Choisis deux platines différentes.")); return; }
        if (pv.bpm <= 0 || pi.bpm <= 0) { a.message(L.t("Tempo inconnu : attends la fin de l'analyse des deux morceaux.")); return; }
        travail = L.t("Mashup en cours…"); pct = 0; maj();
        new Thread(() -> {
            try {
                Mashup.Resultat r = Mashup.creer(pv, pi, p -> pct = p);
                dernier = r.piste.titre + " · " + r.remarque;
                a.moteur.journal.info(L.t("Mashup"), dernier);
                a.surUi(() -> { resultat.accept(r.piste); a.message(L.t("Mashup prêt : charge-le sur une platine ou enregistre-le en WAV (boutons du labo).")); });
            } catch (Throwable e) { dernier = L.t("Mashup impossible :") + " " + e.getMessage(); }
            travail = "";
        }, "mashup").start();
    }

    void maj() {
        bVoix.texte("🎤 " + L.t("Voix :") + " " + nom(voix));
        bInstru.texte("🎹 " + L.t("Instru :") + " " + nom(instru));
        boolean occ = !travail.isEmpty();
        creer.texte(occ ? "⏳ " + travail + " " + pct + " %" : "🎭 ▶ " + L.t("CRÉER LE MASHUP")); creer.allume(occ);
        String e = dernier; if (!e.contentEquals(etat.getText())) etat.setText(e);
    }
}
