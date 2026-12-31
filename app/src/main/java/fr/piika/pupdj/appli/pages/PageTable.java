package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.ia.MemoireMix;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.*;

/** La table : 4 platines, crossfader, enregistrement et enchaînements par IA. */
public final class PageTable implements Page {
    private final MainActivity a; private final View vue; private final BlocPlatine[] blocs = new BlocPlatine[4];
    private final BoutonNeon rec, lancer, aime, aimePas, pilote; private final TextView etatPilote; private final Curseur xf; private final TextView conseil;
    private int source = 0, cible = 1;
    private final BoutonNeon bSource, bCible; private final BoutonNeon toutIA;
    private final BoutonNeon[] bStyles = new BoutonNeon[4], bModes = new BoutonNeon[3];

    public PageTable(MainActivity a) {
        this.a = a; Table t = a.moteur.table;
        LinearLayout c = Outils.colonne(a);
        // Le gros bouton : l'IA joue tout le dossier seule (même chose que SET IA).
        toutIA = new BoutonNeon(a, "", Neon.ROSE).action(PageSetIA.basculer(a));
        c.addView(toutIA, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 56)));
        pauseIA = PageSetIA.boutonPause(a);
        c.addView(pauseIA, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 46)));
        for (int r = 0; r < 2; r++) {
            LinearLayout l = Outils.ligne(a); l.setBaselineAligned(false);
            for (int k = 0; k < 2; k++) { int n = r * 2 + k; blocs[n] = new BlocPlatine(a, n); l.addView(blocs[n].vue, Outils.poids(1)); }
            c.addView(l);
        }
        // mixeur
        LinearLayout m = Outils.panneau(a);
        xf = new Curseur(a, "A ◀ CROSSFADER ▶ B", false, -1, 1, 0, Neon.VIOLET).format("%+.2f").os().ecouteur(v -> t.crossfader = v);
        xf.valeur(t.crossfader); m.addView(xf, new LinearLayout.LayoutParams(-1, Neon.dpi(a, Theme.avance() ? 60 : 46)));
        LinearLayout l1 = Outils.ligne(a);
        rec = new BoutonNeon(a, "⏺ REC", Neon.ROUGE).action(this::basculerEnregistrement);
        BoutonNeon courbe = new BoutonNeon(a, L.t("Courbe douce"), Neon.VIOLET);
        courbe.action(() -> { t.courbeCoupe = !t.courbeCoupe; courbe.texte(t.courbeCoupe ? L.t("Courbe coupe") : L.t("Courbe douce")); });
        if (t.courbeCoupe) courbe.texte(L.t("Courbe coupe"));
        pilote = new BoutonNeon(a, "🤖 " + L.t("PILOTE AUTO"), Neon.VERT).action(() -> {
            if (a.moteur.pilote.actif) a.moteur.pilote.arreter();
            else if (fr.piika.pupdj.appli.Session.dossiers(a).isEmpty()) a.message(L.t("Aucun morceau : ajoute un dossier dans l'onglet MUSIQUE."));
            else a.moteur.pilote.demarrer();
        });
        boolean simple = fr.piika.pupdj.appli.Session.vueSimple(a);
        BoutonNeon vueB = new BoutonNeon(a, simple ? L.t("Vue complète") : L.t("Vue simple"), Neon.GRIS)
                .action(() -> { fr.piika.pupdj.appli.Session.vueSimple(a, !simple); a.construire(); });
        BoutonNeon reglerPilote = new BoutonNeon(a, "⚙", Neon.VERT).action(() -> a.montrer(6));
        reglerPilote.setContentDescription(L.t("Réglages du pilote auto"));
        l1.addView(rec); l1.addView(pilote); l1.addView(reglerPilote);
        BoutonNeon disco = new BoutonNeon(a, "🪩", Neon.VIOLET).action(a::discotheque); disco.setContentDescription(L.t("Plein écran discothèque")); l1.addView(disco); if (!simple) l1.addView(courbe); l1.addView(vueB);
        Curseur vg = new Curseur(a, L.t("Général"), false, 0, 1, 0.9, Neon.VERT).ecouteur(v -> t.volumeGeneral = v); vg.valeur(t.volumeGeneral);
        l1.addView(vg, Outils.poids(1));
        m.addView(l1);
        etatPilote = Outils.texte(a, "", Neon.VERT, 11); m.addView(etatPilote);
        // enchaînements
        m.addView(Outils.titre(a, L.t("ENCHAÎNEMENT AUTOMATIQUE"), Neon.VIOLET));
        LinearLayout l2 = Outils.ligne(a);
        bSource = new BoutonNeon(a, "", Neon.PLATINES[source]).action(() -> a.choisir(L.t("Platine qui sort"), noms(), i -> { source = i; maj(); }));
        bCible = new BoutonNeon(a, "", Neon.PLATINES[cible]).action(() -> a.choisir(L.t("Platine qui entre"), noms(), i -> { cible = i; maj(); }));
        BoutonNeon ia = new BoutonNeon(a, L.t("Conseil IA"), Neon.VIOLET).action(this::conseilIA);
        lancer = new BoutonNeon(a, L.t("ENCHAÎNER"), Neon.VERT).action(this::lancerOuAnnuler);
        l2.addView(bSource); l2.addView(Outils.texte(a, " → ", Neon.GRIS, 14)); l2.addView(bCible); l2.addView(ia); l2.addView(lancer);
        HorizontalScrollView h2 = new HorizontalScrollView(a); h2.addView(l2); m.addView(h2);
        conseil = Outils.texte(a, "", Neon.GRIS, 11); m.addView(conseil);
        LinearLayout l3 = Outils.ligne(a);
        aime = new BoutonNeon(a, "👍 " + L.t("j'aime"), Neon.VERT).action(() -> noter(1));
        aimePas = new BoutonNeon(a, "👎 " + L.t("bof"), Neon.ROSE).action(() -> noter(0));
        l3.addView(Outils.texte(a, L.t("Noter le dernier enchaînement (l'IA apprend tes goûts) :") + " ", Neon.GRIS, 11)); l3.addView(aime); l3.addView(aimePas);
        m.addView(l3);
        c.addView(m);

        // En bas de la page : les styles d'enchaînement en gros boutons, et la façon d'utiliser les platines.
        var rp = a.moteur.pilote.reglages;
        LinearLayout bas = Outils.panneau(a, Neon.VIOLET);
        bas.addView(Outils.titre(a, L.t("STYLE D'ENCHAÎNEMENT"), Neon.VIOLET));
        LinearLayout ls = Outils.ligne(a);
        int[] cs = {Neon.VERT, Neon.CYAN, Neon.ROUGE, Neon.ROSE};
        for (int k = 0; k < 4; k++) {
            final int st = k - 1;
            bStyles[k] = new BoutonNeon(a, "", cs[k]).action(() -> { rp.styleImpose = st; a.moteur.pilote.sauverReglages(); maj(); });
            ls.addView(bStyles[k], new LinearLayout.LayoutParams(0, Neon.dpi(a, 58), 1));
        }
        bas.addView(ls);
        bas.addView(Outils.titre(a, L.t("PLATINES DE L'IA"), Neon.VIOLET));
        LinearLayout lm = Outils.ligne(a);
        String[] nm = {L.t("LIBRE"), "A / B", "A B C D"};
        for (int k = 0; k < 3; k++) {
            final int mo = k;
            bModes[k] = new BoutonNeon(a, nm[k], Neon.JAUNE).action(() -> { rp.modePlatines = mo; a.moteur.pilote.sauverReglages(); maj(); });
            lm.addView(bModes[k], new LinearLayout.LayoutParams(0, Neon.dpi(a, 50), 1));
        }
        bas.addView(lm);
        aideBas = Outils.texte(a, "", Neon.GRIS, 11); bas.addView(aideBas);
        c.addView(bas);
        vue = Outils.defilant(a, c);
        maj();
    }

    private TextView aideBas; private BoutonNeon pauseIA;

    /** Le style choisi en bas de page, ou celui que l'IA préfère pour ces deux morceaux. */
    private Enchaineur.Style style() {
        int i = a.moteur.pilote.reglages.styleImpose;
        if (i >= 0 && i < Enchaineur.Style.values().length) return Enchaineur.Style.values()[i];
        Piste ps = a.moteur.table.platines[source].piste, pc = a.moteur.table.platines[cible].piste;
        if (ps == null || pc == null || ps.bpm <= 0 || pc.bpm <= 0) return Enchaineur.Style.NORMAL;
        return a.moteur.memoire.meilleurStyle(ps.bpm, pc.bpm, distance(ps, pc));
    }

    private String[] noms() { String[] n = new String[4]; for (int i = 0; i < 4; i++) { Piste p = a.moteur.table.platines[i].piste; n[i] = L.t("Platine") + " " + (i + 1) + (p == null ? "" : " — " + p.titre); } return n; }

    private static int distance(Piste a, Piste b) {
        if (a == null || b == null) return 3;
        return Tonalite.distanceCamelot(a.tonaliteCamelot, a.mineur, b.tonaliteCamelot, b.mineur);
    }

    private void maj() {
        bSource.texte(L.t("Sort") + " " + (source + 1)); bSource.couleur(Neon.PLATINES[source]);
        bCible.texte(L.t("Entre") + " " + (cible + 1)); bCible.couleur(Neon.PLATINES[cible]);
        var rp = a.moteur.pilote.reglages; Enchaineur.Style style = style();
        String[] ns = {"🤖 " + L.t("IA CHOISIT"), L.t("NORMAL"), L.t("AGRESSIF"), L.t("SUPERPOSITION")};
        for (int k = 0; k < 4; k++) {
            String sous = k == 0 ? "" : "\n" + Enchaineur.Style.values()[k - 1].temps + " " + L.t("temps");
            bStyles[k].texte(ns[k] + sous); bStyles[k].allume(rp.styleImpose == k - 1);
        }
        for (int k = 0; k < 3; k++) bModes[k].allume(rp.modePlatines == k);
        String[] am = {L.t("Libre : l'IA prend les platines libres et superpose selon tes réglages."),
                L.t("A / B : comme un DJ à deux platines, la 1 et la 2, et l'enchaînement se fait au crossfader. Les platines 3 et 4 ne servent qu'aux superpositions."),
                L.t("A B C D : les 4 platines à tour de rôle (1 → 2 → 3 → 4), enchaînements au crossfader, et jusqu'à 4 morceaux ensemble quand ils vont bien ensemble.")};
        aideBas.setText(am[rp.modePlatines] + " " + L.t("Le style vaut pour le bouton ENCHAÎNER et pour le set de l'IA.") + (rp.styleImpose < 0 ? " " + L.t("IA choisit : pour ces deux morceaux elle prendrait") + " « " + nomStyle(style) + " »." : ""));
        Piste ps = a.moteur.table.platines[source].piste, pc = a.moteur.table.platines[cible].piste;
        if (ps != null && pc != null && ps.bpm > 0 && pc.bpm > 0) {
            int d = distance(ps, pc);
            double n = a.moteur.memoire.note(MemoireMix.caracteristiques(ps.bpm, pc.bpm, d, style));
            String harmo = d == 0 ? L.t("même tonalité") : d == 1 ? L.t("tonalités voisines (mix harmonique)") : d == 2 ? L.t("tonalités assez proches") : L.t("tonalités éloignées : risque de fausses notes");
            conseil.setText(String.format("%s %.1f/10 · %s · Δ %.1f BPM", L.t("Note de l'IA :"), n * 10, harmo, Math.abs(ps.bpm - pc.bpm)));
        } else conseil.setText(L.t("Charge un morceau sur les deux platines pour que l'IA note l'enchaînement."));
    }

    private static String nomStyle(Enchaineur.Style s) { return s == Enchaineur.Style.AGRESSIF ? L.t("agressif") : s == Enchaineur.Style.NORMAL ? L.t("normal") : L.t("superposition"); }

    private void conseilIA() {
        Piste ps = a.moteur.table.platines[source].piste, pc = a.moteur.table.platines[cible].piste;
        if (ps == null || pc == null || ps.bpm <= 0 || pc.bpm <= 0) { a.message(L.t("Charge un morceau sur les deux platines pour que l'IA note l'enchaînement.")); return; }
        a.moteur.pilote.reglages.styleImpose = -1; a.moteur.pilote.sauverReglages(); maj(); Enchaineur.Style style = style();
        // Compétence DJ : où sortir ? Fin de phrase de 32 temps la plus proche après la position actuelle.
        Platine s = a.moteur.table.platines[source];
        if (s.pointSortie < 0 && ps.tramesParTemps() > 0) {
            double phrase = 32 * ps.tramesParTemps(), x = (s.position() - ps.premierTemps) / phrase;
            double sortie = ps.premierTemps + Math.ceil(x) * phrase - style.temps * ps.tramesParTemps();
            if (sortie <= s.position()) sortie += phrase;
            if (sortie < ps.trames) { s.pointSortie = sortie; a.message(L.t("Point de sortie posé sur la prochaine fin de phrase (32 temps).")); }
        }
    }

    private void lancerOuAnnuler() {
        Table t = a.moteur.table;
        if (t.enchaineur.actif()) { t.enchaineur.annuler(); return; }
        String refus = t.enchaineur.lancer(t.platines[source], t.platines[cible], style());
        if (refus != null) a.message(L.t(refus));
    }

    private void noter(double v) {
        float[] x = a.moteur.dernierEnchainement;
        if (x == null) { a.message(L.t("Aucun enchaînement terminé à noter.")); return; }
        a.moteur.memoire.apprendre(x, v); a.moteur.dernierEnchainement = null; a.moteur.sauverIA(); maj();
        // 👍 : les deux morceaux de l'enchaînement plaisent → l'IA mélodie les écoute aussi.
        if (v > 0.5) { a.moteur.auto.demander(a.moteur.table.platines[source].piste); a.moteur.auto.demander(a.moteur.table.platines[cible].piste); }
        a.message(L.t("Merci ! L'IA a retenu ta note."));
    }

    private void basculerEnregistrement() {
        Enregistreur e = a.moteur.table.enregistreur;
        var ch = a.moteur.chapitres;
        if (e.actif()) {
            java.io.File f = e.arreter(); String plus = "";
            // les chapitres à côté du WAV : .cue (lecteurs, logiciels) et .txt (« 00:00 Titre », à coller sous une vidéo)
            if (f != null && ch.taille() > 0) {
                String base = f.getName().replaceAll("\\.wav$", "");
                try {
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(f.getParentFile(), base + ".cue"))) { o.write(ch.enCue(f.getName(), base).getBytes("UTF-8")); }
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(f.getParentFile(), base + "-chapitres.txt"))) { o.write(ch.enTexte().getBytes("UTF-8")); }
                    plus = " · " + ch.taille() + " " + L.t("chapitres (.cue et .txt)");
                } catch (java.io.IOException ex) { plus = " · " + L.t("chapitres non écrits :") + " " + ex.getMessage(); }
            }
            a.message(L.t("Enregistré :") + " " + (f == null ? "?" : f.getName()) + plus + " — " + L.t("voir l'onglet MUSIQUE")); return;
        }
        String nom = "mix-" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.FRANCE).format(new java.util.Date()) + ".wav";
        try {
            e.demarrer(new java.io.File(a.dossierEnregistrements(), nom));
            ch.vider();
            // 1er chapitre : le morceau qu'on entend le plus au moment d'appuyer
            Table t = a.moteur.table; Platine best = null; double g = 0.05;
            for (Platine p : t.platines) if (p.piste != null && t.gainEntendu(p) > g) { g = t.gainEntendu(p); best = p; }
            if (best != null) ch.ajouter(0, best.piste.titre, best.bpmJoue() > 0 ? String.format(java.util.Locale.FRANCE, "%.0f BPM", best.bpmJoue()) : "");
        } catch (java.io.IOException ex) { a.message(L.t("Enregistrement impossible :") + " " + ex.getMessage()); }
    }

    @Override public View vue() { return vue; }

    private int compteur;
    @Override public void rafraichir() {
        for (BlocPlatine b : blocs) b.rafraichir();
        Table t = a.moteur.table;
        rec.allume(t.enregistreur.actif());
        pilote.allume(a.moteur.pilote.actif);
        toutIA.texte(a.moteur.pilote.actif ? "■ " + L.t("ARRÊTER LE SET DE L'IA") : "🤖 ▶ " + L.t("LIRE TOUT AVEC L'IA")); toutIA.allume(a.moteur.pilote.actif);
        PageSetIA.majPause(a, pauseIA);
        String ep = a.moteur.pilote.actif ? "🤖 " + a.moteur.pilote.etat : "";
        if (!ep.contentEquals(etatPilote.getText())) etatPilote.setText(ep);
        boolean act = t.enchaineur.actif();
        lancer.texte(act ? L.t("ANNULER") + String.format(" %d%%", (int) (t.enchaineur.progression() * 100)) : L.t("ENCHAÎNER"));
        lancer.allume(act);
        if (Math.abs(xf.valeur() - t.crossfader) > 0.001) xf.valeur(t.crossfader);
        if (++compteur % 25 == 0) maj();
    }
}
