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
    private CarnetAvis.Liste choisie = CarnetAvis.Liste.A_ECOUTER; private int signature = -1;
    private static final CarnetAvis.Liste[] LISTES = CarnetAvis.Liste.values();

    public PageSetIA(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        lancer = new BoutonNeon(a, "", Neon.ROSE).action(PageSetIA.basculer(a));
        c.addView(lancer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 64)));
        etat = Outils.texte(a, "", Neon.GRIS, 12); c.addView(etat);
        c.addView(Outils.texte(a, L.t("L'IA prend tout ton dossier de musique et le mixe seule sur les 4 platines. Elle juge chaque enchaînement elle-même : parfait, elle l'apprend ; raté, elle apprend de son erreur ; si elle doute, elle te demande ton avis en bas de l'écran. Sans réponse, rien ne change : le moment attend ici."), Neon.GRIS, 11));
        LinearLayout ong = Outils.ligne(a);
        String[] noms = {L.t("À écouter"), L.t("J'ai appris seule"), L.t("Tu m'as appris")};
        int[] couls = {Neon.JAUNE, Neon.VIOLET, Neon.VERT};
        for (int i = 0; i < 3; i++) { final int k = i; onglets[i] = new BoutonNeon(a, noms[i], couls[i]).action(() -> { choisie = LISTES[k]; signature = -1; }); ong.addView(onglets[i], Outils.poids(1)); }
        c.addView(ong);
        liste = Outils.colonne(a); c.addView(liste);
        vue = Outils.defilant(a, c);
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
        if (!pad) b.addView(new BoutonNeon(a, "▶ " + L.t("Réécouter"), Neon.CYAN).action(() -> { a.moteur.avis.reecouter(e, a::message); a.montrer(0); }));
        b.addView(new BoutonNeon(a, "😍", Neon.VERT).action(() -> { a.moteur.avis.repondre(e, true); signature = -1; }));
        b.addView(new BoutonNeon(a, pad ? "✖" : "👎", Neon.ROUGE).action(() -> { a.moteur.avis.repondre(e, false); signature = -1; }));
        b.addView(new BoutonNeon(a, L.t("Retirer"), Neon.GRIS).action(() -> { a.moteur.avis.carnet.retirer(e.id); a.moteur.avis.sauver(); signature = -1; }));
        p.addView(b);
        return p;
    }

    private static String stylePropre(String s) {
        switch (s) { case "AGRESSIF": return L.t("agressif"); case "SUPERPOSITION": return L.t("superposition"); default: return L.t("normal"); }
    }
}
