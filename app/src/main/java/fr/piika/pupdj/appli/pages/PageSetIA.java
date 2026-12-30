package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.Session;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.ia.CarnetAvis;
import fr.piika.pupdj.coeur.langue.L;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * SET IA : le gros bouton pour que l'IA joue tout le dossier seule, et le carnet
 * de ce qu'elle a joué : À écouter (ton avis manque), J'ai appris seule
 * (elle a jugé), Tu m'as appris (tu as validé ou refusé). Chaque moment se réécoute.
 */
public final class PageSetIA implements Page {
    private final MainActivity a; private final View vue; private final BoutonNeon lancer; private final TextView etat;
    private final BoutonNeon[] onglets = new BoutonNeon[3]; private final LinearLayout liste;
    private final BoutonNeon pause; private final LinearLayout lecteur; private TextView etatLecteur;
    private volatile CarnetAvis.Entree enEcoute;
    private CarnetAvis.Liste choisie = CarnetAvis.Liste.A_ECOUTER; private int signature = -1;
    private static final CarnetAvis.Liste[] LISTES = CarnetAvis.Liste.values();

    public PageSetIA(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        lancer = new BoutonNeon(a, "", Neon.ROSE).action(PageSetIA.basculer(a));
        c.addView(lancer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 64)));
        pause = boutonPause(a); c.addView(pause, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 50)));
        etat = Outils.texte(a, "", Neon.GRIS, 12); c.addView(etat);
        c.addView(Outils.texte(a, L.t("L'IA prend tout ton dossier de musique et le mixe seule sur les 4 platines. Elle juge chaque enchaînement elle-même : parfait, elle l'apprend ; raté, elle apprend de son erreur ; si elle doute, elle te demande ton avis en bas de l'écran. Sans réponse, rien ne change : le moment attend ici."), Neon.GRIS, 11));
        LinearLayout ong = Outils.ligne(a);
        String[] noms = {L.t("À écouter"), L.t("J'ai appris seule"), L.t("Tu m'as appris")};
        int[] couls = {Neon.JAUNE, Neon.VIOLET, Neon.VERT};
        for (int i = 0; i < 3; i++) { final int k = i; onglets[i] = new BoutonNeon(a, noms[i], couls[i]).action(() -> { choisie = LISTES[k]; signature = -1; }); ong.addView(onglets[i], Outils.poids(1)); }
        c.addView(ong);
        lecteur = Outils.colonne(a); c.addView(lecteur);
        liste = Outils.colonne(a); c.addView(liste);
        vue = Outils.defilant(a, c);
    }

    /** Bouton pause / reprise du mix de l'IA (grisé quand ce n'est pas l'IA qui joue). */
    static BoutonNeon boutonPause(MainActivity a) {
        return new BoutonNeon(a, "", Neon.CYAN).action(() -> {
            var p = a.moteur.pilote;
            if (!p.actif) return;
            if (p.enPause) p.reprendre(); else p.pause();
        });
    }
    static void majPause(MainActivity a, BoutonNeon b) {
        var p = a.moteur.pilote;
        b.texte(p.enPause ? "▶ " + L.t("REPRENDRE LE MIX DE L'IA") : "⏸ " + L.t("PAUSE DU MIX DE L'IA"));
        b.allume(p.actif && p.enPause);
        String raison = p.actif ? null : L.t("Ce n'est pas l'IA qui joue : lance d'abord « Lire tout avec l'IA ».");
        if (raison == null ? b.raisonGrise() != null : b.raisonGrise() == null) b.grise(raison);
    }

    /** Le même geste que le bouton de la table : lancer ou arrêter le set de l'IA. */
    static Runnable basculer(MainActivity a) {
        return () -> {
            var p = a.moteur.pilote;
            if (p.actif) { p.arreter(); return; }
            if (Session.dossiers(a).isEmpty()) { a.message(L.t("Aucun morceau : ajoute ton dossier de musique dans l'onglet MUSIQUE.")); a.montrer(5); return; }
            p.demarrer();
        };
    }

    @Override public View vue() { signature = -1; return vue; }

    @Override public void rafraichir() {
        var p = a.moteur.pilote; var carnet = a.moteur.avis.carnet;
        majPause(a, pause);
        if (enEcoute != null && etatLecteur != null) {
            var t = a.moteur.table; String el = null;
            if (t.enchaineur.demarre()) el = String.format(L.t("Enchaînement en cours : %d %%"), (int) (t.enchaineur.progression() * 100));
            else if (t.enchaineur.actif()) el = L.t("Le passage arrive…");
            else if (t.platines[1].lecture) el = L.t("Passage fini : ton verdict ?");
            if (el != null && !el.contentEquals(etatLecteur.getText())) etatLecteur.setText(el);
        }
        lancer.texte(p.actif ? "■ " + L.t("ARRÊTER LE SET DE L'IA") : "🤖 ▶ " + L.t("LIRE TOUT AVEC L'IA")); lancer.allume(p.actif);
        String e = String.format(L.t("%d morceaux dans tes dossiers"), p.morceaux()) + (p.actif && !p.etat.isEmpty() ? " · " + p.etat : "");
        if (!e.contentEquals(etat.getText())) etat.setText(e);
        for (int i = 0; i < 3; i++) {
            onglets[i].allume(LISTES[i] == choisie);
            String base = i == 0 ? L.t("À écouter") : i == 1 ? L.t("J'ai appris seule") : L.t("Tu m'as appris");
            onglets[i].texte(base + " (" + carnet.nombre(LISTES[i]) + ")");
        }
        List<CarnetAvis.Entree> l = carnet.liste(choisie);
        int sig = choisie.ordinal() * 1_000_003 + l.size() * 31 + (l.isEmpty() ? 0 : (int) l.get(0).id) + (l.isEmpty() ? 0 : l.get(0).avis);
        if (sig == signature) return;
        signature = sig; liste.removeAllViews();
        if (l.isEmpty()) {
            liste.addView(Outils.texte(a, choisie == CarnetAvis.Liste.A_ECOUTER ? L.t("Rien à écouter pour l'instant.") : choisie == CarnetAvis.Liste.APPRIS_SEULE ? L.t("L'IA n'a encore rien appris seule : lance un set.") : L.t("Pas encore d'avis de ta part."), Neon.GRIS, 12));
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE);
        for (int i = 0; i < Math.min(60, l.size()); i++) liste.addView(ligne(l.get(i), f));
    }

    private View ligne(CarnetAvis.Entree e, SimpleDateFormat f) {
        boolean pad = e.genre == CarnetAvis.Genre.PAD;
        int col = e.avis == 1 ? Neon.VERT : e.avis == 0 ? Neon.ROUGE : Neon.JAUNE;
        LinearLayout p = Outils.panneau(a, col);
        String titre = pad ? "🐾 " + e.titreA : "« " + e.titreA + " » → « " + e.titreB + " »";
        p.addView(Outils.texte(a, titre, Neon.TEXTE, 13));
        String verdict = e.avis == 1 ? (e.liste == CarnetAvis.Liste.TU_M_AS_APPRIS ? L.t("tu as kiffé") : L.t("jugé réussi")) : e.avis == 0 ? (e.liste == CarnetAvis.Liste.TU_M_AS_APPRIS ? L.t("tu n'as pas aimé") : L.t("jugé raté")) : L.t("en attente de ton avis");
        String det = f.format(new Date(e.quand)) + " · " + (pad ? "" : stylePropre(e.style) + " · ") + verdict + (e.raisons.isEmpty() ? "" : " · " + e.raisons);
        p.addView(Outils.texte(a, det, col, 11));
        LinearLayout b = Outils.ligne(a);
        if (!pad) b.addView(new BoutonNeon(a, "▶ " + L.t("Réécouter"), Neon.CYAN).action(() -> ecouter(e)));
        ajouterVerdicts(b, e, pad);
        b.addView(new BoutonNeon(a, L.t("Retirer"), Neon.GRIS).action(() -> { a.moteur.avis.carnet.retirer(e.id); a.moteur.avis.sauver(); signature = -1; }));
        p.addView(b);
        return p;
    }

    /**
     * Les boutons d'avis. Sur ce que l'IA a jugé seule, on lui dit si elle a raison ou si elle
     * s'est trompée (y compris une transition jugée bonne mais en fait ratée).
     */
    private void ajouterVerdicts(LinearLayout b, CarnetAvis.Entree e, boolean pad) {
        if (e.liste == CarnetAvis.Liste.APPRIS_SEULE) {
            b.addView(new BoutonNeon(a, "✔ " + L.t("Elle a raison"), Neon.VERT).action(() -> verdict(e, e.avis == 1)));
            b.addView(new BoutonNeon(a, "✖ " + L.t("Elle s'est trompée"), Neon.ROUGE).action(() -> verdict(e, e.avis != 1)));
        } else {
            b.addView(new BoutonNeon(a, "😍 " + (pad ? "" : L.t("Réussi")), Neon.VERT).action(() -> verdict(e, true)));
            b.addView(new BoutonNeon(a, pad ? "✖" : "👎 " + L.t("Raté"), Neon.ROUGE).action(() -> verdict(e, false)));
        }
    }

    private void verdict(CarnetAvis.Entree e, boolean reussi) {
        boolean corrige = e.liste == CarnetAvis.Liste.APPRIS_SEULE && (e.avis == 1) != reussi;
        a.moteur.avis.repondre(e, reussi); signature = -1;
        if (enEcoute == e) { enEcoute = null; construireLecteur(); }
        a.message(corrige ? L.t("Merci : l'IA corrige son jugement et apprend de son erreur.") : L.t("Merci ! L'IA a retenu ton avis."));
    }

    /** Le lecteur de réécoute, ici même : rejouer le passage, l'arrêter, donner son verdict. */
    private void ecouter(CarnetAvis.Entree e) {
        enEcoute = e; construireLecteur();
        a.moteur.avis.reecouter(e, m -> a.surUi(() -> { if (etatLecteur != null) etatLecteur.setText(m); }));
    }

    private void construireLecteur() {
        lecteur.removeAllViews(); etatLecteur = null;
        CarnetAvis.Entree e = enEcoute; if (e == null) return;
        LinearLayout p = Outils.panneau(a, Neon.CYAN);
        p.addView(Outils.titre(a, "🎧 " + L.t("RÉÉCOUTE"), Neon.CYAN));
        p.addView(Outils.texte(a, "« " + e.titreA + " » → « " + e.titreB + " » · " + stylePropre(e.style)
                + (e.liste == CarnetAvis.Liste.APPRIS_SEULE ? " · " + (e.avis == 1 ? L.t("l'IA l'a jugé réussi") : L.t("l'IA l'a jugé raté")) : ""), Neon.TEXTE, 12));
        etatLecteur = Outils.texte(a, "", Neon.CYAN, 12); p.addView(etatLecteur);
        LinearLayout b = Outils.ligne(a);
        b.addView(new BoutonNeon(a, "↺ " + L.t("Rejouer"), Neon.CYAN).action(() -> ecouter(e)));
        b.addView(new BoutonNeon(a, "■ " + L.t("Stop"), Neon.GRIS).action(() -> {
            var t = a.moteur.table; if (t.enchaineur.actif()) t.enchaineur.annuler();
            t.platines[0].lecture = false; t.platines[1].lecture = false; enEcoute = null; construireLecteur(); }));
        p.addView(b);
        LinearLayout v = Outils.ligne(a); ajouterVerdicts(v, e, false); p.addView(v);
        lecteur.addView(p);
    }

    private static String stylePropre(String s) {
        switch (s) { case "AGRESSIF": return L.t("agressif"); case "SUPERPOSITION": return L.t("superposition"); default: return L.t("normal"); }
    }
}
