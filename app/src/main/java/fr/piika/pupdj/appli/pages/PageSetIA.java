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
    private TextView reponse, titreListe, derniers; private int tailleListe = -1;
    private final BoutonNeon battle, mesuresBattle; private final TextView etatEcole; private final LinearLayout ecole; private static final int[] MESURES_BATTLE = {8, 16, 32}; private int choixBattle = 1;
    private CarnetAvis.Liste choisie = CarnetAvis.Liste.A_ECOUTER; private int signature = -1;
    private static final CarnetAvis.Liste[] LISTES = CarnetAvis.Liste.values();

    public PageSetIA(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        lancer = new BoutonNeon(a, "", Neon.ROSE).action(PageSetIA.basculer(a));
        c.addView(lancer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 64)));
        pause = boutonPause(a); c.addView(pause, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 50)));
        // Battle : toi contre l'IA, chacun son tour
        LinearLayout lbt = Outils.ligne(a);
        battle = new BoutonNeon(a, "", Neon.JAUNE).action(() -> { if (a.moteur.battle.actif) a.moteur.arreterBattle(); else a.moteur.demarrerBattle(MESURES_BATTLE[choixBattle]); });
        mesuresBattle = new BoutonNeon(a, "", Neon.JAUNE).action(() -> { choixBattle = (choixBattle + 1) % MESURES_BATTLE.length; if (a.moteur.battle.actif) a.moteur.battle.mesuresParTour = MESURES_BATTLE[choixBattle]; });
        lbt.addView(battle, Outils.poids(1)); lbt.addView(mesuresBattle);
        c.addView(lbt, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 50)));
        // Entraînement : tes enchaînements notés
        ecole = Outils.panneau(a, Neon.VERT);
        ecole.addView(Outils.titre(a, "🎓 " + L.t("ENTRAÎNEMENT"), Neon.VERT));
        etatEcole = Outils.texte(a, "", Neon.TEXTE, 12); ecole.addView(etatEcole);
        ecole.addView(new BoutonNeon(a, L.t("Vider les notes"), Neon.GRIS).action(() -> a.moteur.table.entrainement.vider()));
        c.addView(ecole);
        etat = Outils.texte(a, "", Neon.GRIS, 12); c.addView(etat);
        // Parler à l'IA DJ (commandes en mots, sans LLM, hors ligne)
        LinearLayout cmd = Outils.ligne(a);
        EditText champ = new EditText(a); champ.setSingleLine(true); champ.setTextColor(Neon.TEXTE); champ.setHintTextColor(Neon.GRIS); champ.setTextSize(14);
        champ.setHint(L.t("Parle à l'IA : « monte l'énergie », « fais un break »…"));
        android.graphics.drawable.GradientDrawable fondChamp = new android.graphics.drawable.GradientDrawable(); fondChamp.setColor(Neon.PANNEAU); fondChamp.setStroke(Neon.dpi(a, 1.5f), Neon.ROSE); fondChamp.setCornerRadius(Neon.dp(a, 10));
        champ.setBackground(fondChamp); champ.setPadding(Neon.dpi(a, 10), Neon.dpi(a, 6), Neon.dpi(a, 10), Neon.dpi(a, 6));
        champ.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        reponse = Outils.texte(a, "", Neon.ROSE, 12);
        Runnable envoyer = () -> { String x = champ.getText().toString().trim(); if (x.isEmpty()) return; reponse.setText("🤖 " + a.moteur.agent.executer(x)); champ.setText(""); };
        champ.setOnEditorActionListener((v, id, ev) -> { envoyer.run(); return true; });
        cmd.addView(champ, Outils.poids(1));
        cmd.addView(new BoutonNeon(a, "▶", Neon.ROSE).action(envoyer));
        cmd.addView(new BoutonNeon(a, "🎤", Neon.ROSE).action(() -> a.dicter(x -> { champ.setText(x); envoyer.run(); })));
        c.addView(cmd); c.addView(reponse);
        c.addView(Outils.texte(a, L.t("L'IA prend tout ton dossier de musique et le mixe seule sur les 4 platines. Elle juge chaque enchaînement elle-même : parfait, elle l'apprend ; raté, elle apprend de son erreur ; si elle doute, elle te demande ton avis en bas de l'écran. Sans réponse, rien ne change : le moment attend ici."), Neon.GRIS, 11));
        LinearLayout ong = Outils.ligne(a);
        String[] noms = {L.t("À écouter"), L.t("J'ai appris seule"), L.t("Tu m'as appris")};
        int[] couls = {Neon.JAUNE, Neon.VIOLET, Neon.VERT};
        for (int i = 0; i < 3; i++) { final int k = i; onglets[i] = new BoutonNeon(a, noms[i], couls[i]).action(() -> { choisie = LISTES[k]; signature = -1; }); ong.addView(onglets[i], Outils.poids(1)); }
        c.addView(ong);
        lecteur = Outils.colonne(a); c.addView(lecteur);
        liste = Outils.colonne(a); c.addView(liste);
        // La liste du set, remplie toute seule (un morceau entendu 20 s)
        LinearLayout ls = Outils.panneau(a, Neon.CYAN);
        titreListe = Outils.titre(a, "", Neon.CYAN); ls.addView(titreListe);
        derniers = Outils.texte(a, "", Neon.GRIS, 11); ls.addView(derniers);
        LinearLayout lb = Outils.ligne(a);
        lb.addView(new BoutonNeon(a, "💾 " + L.t("Exporter la liste"), Neon.CYAN).action(() -> {
            String nom = "liste-du-set-" + new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.FRANCE).format(new Date()) + ".txt";
            a.creerFichier(nom, "text/plain", u -> { try { a.ecrireUri(u, a.moteur.liste.enTexte().getBytes("UTF-8")); a.message(L.t("Liste du set enregistrée.")); } catch (java.io.IOException e) { a.message(e.getMessage()); } });
        }));
        lb.addView(new BoutonNeon(a, L.t("Vider"), Neon.GRIS).action(() -> a.confirmer(L.t("Vider la liste du set ?"), L.t("La liste repart de zéro."), () -> a.moteur.liste.vider())));
        ls.addView(lb); c.addView(ls);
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
        int tl = a.moteur.liste.taille();
        if (tl != tailleListe) {
            tailleListe = tl; titreListe.setText("📜 " + L.t("LISTE DU SET") + " (" + tl + ")");
            var li = a.moteur.liste.lignes(); StringBuilder sb = new StringBuilder(); SimpleDateFormat hf = new SimpleDateFormat("HH:mm", Locale.FRANCE);
            for (int i = Math.max(0, li.size() - 4); i < li.size(); i++) sb.append(hf.format(new Date(li.get(i).quand))).append("  ").append(li.get(i).titre).append('\n');
            derniers.setText(tl == 0 ? L.t("Chaque morceau entendu au moins 20 secondes s'ajoute ici, avec l'heure.") : sb.toString().trim());
        }
        if (enEcoute != null && etatLecteur != null) {
            var t = a.moteur.table; String el = null;
            if (t.enchaineur.demarre()) el = String.format(L.t("Enchaînement en cours : %d %%"), (int) (t.enchaineur.progression() * 100));
            else if (t.enchaineur.actif()) el = L.t("Le passage arrive…");
            else if (t.platines[1].lecture) el = L.t("Passage fini : ton verdict ?");
            if (el != null && !el.contentEquals(etatLecteur.getText())) etatLecteur.setText(el);
        }
        lancer.texte(p.actif ? "■ " + L.t("ARRÊTER LE SET DE L'IA") : "🤖 ▶ " + L.t("LIRE TOUT AVEC L'IA")); lancer.allume(p.actif);
        var bt = a.moteur.battle;
        battle.texte(bt.actif ? "■ " + L.t("FIN DE LA BATTLE") + " · " + bt.score() : "⚔ " + L.t("BATTLE CONTRE L'IA")); battle.allume(bt.actif);
        mesuresBattle.texte(MESURES_BATTLE[choixBattle] + " " + L.t("mesures"));
        var en = a.moteur.table.entrainement;
        boolean voirEcole = Session.entrainement(a) || bt.actif || en.dernier != null;
        ecole.setVisibility(voirEcole ? View.VISIBLE : View.GONE);
        if (voirEcole) {
            var d = en.dernier; int moy = en.moyenne(), pr = en.progres();
            String ee = d == null ? L.t("Enchaîne à la main (pilote arrêté, ou ton tour en battle) : l'IA écoute et te note sur 100, avec des conseils.")
                    : L.t("Dernier :") + " " + d.enTexte() + "\n" + String.format(Locale.FRANCE, L.t("Moyenne %d/100 sur %d enchaînements"), moy, en.historique().size()) + (pr != 0 ? String.format(Locale.FRANCE, " · " + L.t("progrès %+d"), pr) : "");
            if (!ee.contentEquals(etatEcole.getText())) etatEcole.setText(ee);
        }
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
        boolean geste = e.genre == CarnetAvis.Genre.GESTE;
        String titre = pad ? "🐾 " + e.titreA : geste ? "⟲ " + fr.piika.pupdj.appli.AvisIA.nomGeste(e.style) + " · « " + e.titreA + " »" : "« " + e.titreA + " » → « " + e.titreB + " »";
        p.addView(Outils.texte(a, titre, Neon.TEXTE, 13));
        String verdict = e.avis == 1 ? (e.liste == CarnetAvis.Liste.TU_M_AS_APPRIS ? L.t("tu as kiffé") : L.t("jugé réussi")) : e.avis == 0 ? (e.liste == CarnetAvis.Liste.TU_M_AS_APPRIS ? L.t("tu n'as pas aimé") : L.t("jugé raté")) : L.t("en attente de ton avis");
        String det = f.format(new Date(e.quand)) + " · " + (pad || geste ? "" : stylePropre(e.style) + " · ") + verdict + (e.raisons.isEmpty() ? "" : " · " + e.raisons);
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
        p.addView(Outils.texte(a, (e.genre == CarnetAvis.Genre.GESTE ? "⟲ " + fr.piika.pupdj.appli.AvisIA.nomGeste(e.style) + " · « " + e.titreA + " »" : "« " + e.titreA + " » → « " + e.titreB + " » · " + stylePropre(e.style))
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
        int k = s.indexOf('|'); String entree = k > 0 ? s.substring(k + 1) : ""; if (k > 0) s = s.substring(0, k);
        String suite = entree.equals("ENTREE_DROP") ? " · " + L.t("entrée sur le drop") : entree.equals("ENTREE_BREAK") ? " · " + L.t("entrée sur le break") : entree.equals("ENTREE_MONTEE") ? " · " + L.t("drop calé") : "";
        return styleSeul(s) + suite;
    }
    private static String styleSeul(String s) {
        switch (s) { case "AGRESSIF": return L.t("agressif"); case "SUPERPOSITION": return L.t("superposition"); default: return L.t("normal"); }
    }
}
