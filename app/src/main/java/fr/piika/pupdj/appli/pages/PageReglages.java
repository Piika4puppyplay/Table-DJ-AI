package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.*;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import java.io.*;
import java.util.List;

/** Réglages : langue (fichiers .puplang ajoutés par l'utilisateur) et à propos. */
public final class PageReglages implements Page {
    private final View vue; private final MainActivity a; private LinearLayout zoneJournal;

    public PageReglages(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.titre(a, "🤖 " + L.t("PILOTE AUTO"), Neon.VERT));
        var r = a.moteur.pilote.reglages; var pil = a.moteur.pilote;
        LinearLayout p1 = Outils.ligne(a);
        Potard couches = new Potard(a, L.t("Platines ensemble"), 1, 4, 3, Neon.VERT).format("%.0f"); couches.valeur(r.couchesMax);
        couches.ecouteur(v -> { r.couchesMax = (int) Math.round(v); pil.sauverReglages(); });
        Potard audace = new Potard(a, L.t("Audace"), 0, 1, 0.5, Neon.VERT).format("%.2f"); audace.valeur(r.audace);
        audace.ecouteur(v -> { r.audace = v; pil.sauverReglages(); });
        Potard part = new Potard(a, L.t("Part jouée min."), 0.3, 0.9, 0.6, Neon.VERT).format("%.2f"); part.valeur(r.partMinimale);
        part.ecouteur(v -> { r.partMinimale = v; pil.sauverReglages(); });
        p1.addView(couches, Outils.poids(1)); p1.addView(audace, Outils.poids(1)); p1.addView(part, Outils.poids(1));
        c.addView(p1);
        LinearLayout p2 = Outils.ligne(a);
        p2.addView(bascule(a, L.t("Superpositions"), r.superpositions, v -> { r.superpositions = v; pil.sauverReglages(); }));
        p2.addView(bascule(a, L.t("Entrées/sorties en plein morceau"), r.coupesEnPleinMorceau, v -> { r.coupesEnPleinMorceau = v; pil.sauverReglages(); }));
        p2.addView(bascule(a, L.t("Coupures et reprises"), r.pausesReprises, v -> { r.pausesReprises = v; pil.sauverReglages(); }));
        p2.addView(bascule(a, L.t("Effets de sortie"), r.effetsAuto, v -> { r.effetsAuto = v; pil.sauverReglages(); }));
        p2.addView(bascule(a, L.t("Laisser jouer jusqu'au bout"), r.laisserJouer, v -> { r.laisserJouer = v; pil.sauverReglages(); }));
        p2.addView(bascule(a, L.t("Pads joués par l'IA"), r.padsIA, v -> { r.padsIA = v; pil.sauverReglages(); }));
        HorizontalScrollView hp = new HorizontalScrollView(a); hp.addView(p2); c.addView(hp);
        c.addView(Outils.texte(a, L.t("Platines ensemble : combien de morceaux peuvent jouer en même temps (superpositions seulement si les tonalités et les tempos vont ensemble). Audace : 0 = sage, 1 = très créatif. Part jouée min. : avant une sortie en plein morceau."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, "⏱ " + L.t("DURÉES DES FONDUS ET ENCHAÎNEMENTS"), Neon.CYAN));
        var tb = a.moteur.table;
        LinearLayout du = Outils.ligne(a);
        du.addView(duree(a, L.t("Fondu d'entrée"), new int[]{2, 4, 8, 16, 32, 64}, (int) tb.fonduEntree, v -> { tb.fonduEntree = v; pil.sauverReglages(); }));
        du.addView(duree(a, L.t("Fondu de sortie"), new int[]{2, 4, 8, 16, 32, 64}, (int) tb.fonduSortie, v -> { tb.fonduSortie = v; pil.sauverReglages(); }));
        fr.piika.pupdj.coeur.platine.Enchaineur.Style[] sts = fr.piika.pupdj.coeur.platine.Enchaineur.Style.values();
        String[] noms = {L.t("Agressif"), L.t("Normal"), L.t("Superposition")};
        for (int k = 0; k < sts.length; k++) {
            var st = sts[k]; java.util.List<Integer> choix = new java.util.ArrayList<>();
            for (int v : new int[]{1, 2, 4, 8, 16, 32, 64, 128}) if (v >= st.min && v <= st.max) choix.add(v);
            int[] ch = new int[choix.size()]; for (int i = 0; i < ch.length; i++) ch[i] = choix.get(i);
            du.addView(duree(a, noms[k], ch, st.temps, v -> { st.regler(v); pil.sauverReglages(); }));
        }
        HorizontalScrollView hd = new HorizontalScrollView(a); hd.addView(du); c.addView(hd);
        LinearLayout du2 = Outils.ligne(a);
        du2.addView(bascule(a, L.t("Enchaînements au crossfader (A/B)"), tb.enchaineur.auCrossfader, v -> { tb.enchaineur.auCrossfader = v; pil.sauverReglages(); }));
        c.addView(du2);
        c.addView(Outils.texte(a, L.t("En temps (un temps = une pulsation : 16 temps ≈ 7,5 s à 128 BPM). Fondu d'entrée et de sortie : boutons Fondu des platines et superpositions de l'IA. Agressif, normal, superposition : la longueur de chaque enchaînement, à la main comme pour l'IA. Au crossfader : si les deux platines sont en A et en B, le crossfader bouge tout seul pendant l'enchaînement."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, "🧪 " + L.t("FONCTIONS"), Neon.JAUNE));
        LinearLayout fo = Outils.ligne(a);
        fo.addView(bascule(a, L.t("Refaire une mélodie"), Session.remake(a), v -> { Session.remake(a, v); a.construire(); }));
        fo.addView(bascule(a, L.t("Onglet LABO (expérimental)"), Session.labo(a), v -> { Session.labo(a, v); a.construire(); }));
        c.addView(fo);
        c.addView(Outils.texte(a, L.t("Coupe ce dont tu ne te sers pas : le bouton et l'onglet disparaissent, rien d'autre ne change."), Neon.GRIS, 11));

        // Personnaliser : lumières (torche, écran, RGB, strobo) et mode festival (matériel)
        PanneauLumieres pl = new PanneauLumieres(a); pl.vue.setVisibility(PanneauLumieres.ouvert ? View.VISIBLE : View.GONE);
        BoutonNeon perso = new BoutonNeon(a, "✨ " + L.t("PERSONNALISER : lumières et festival") + " ▾", Neon.JAUNE);
        perso.action(() -> { boolean v = pl.vue.getVisibility() != View.VISIBLE; pl.vue.setVisibility(v ? View.VISIBLE : View.GONE); perso.allume(v); PanneauLumieres.ouvert = v; });
        perso.allume(PanneauLumieres.ouvert);
        c.addView(perso, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 50))); c.addView(pl.vue);

        c.addView(Outils.titre(a, L.t("AFFICHAGE"), Neon.ROSE));
        LinearLayout af = Outils.ligne(a);
        af.addView(bascule(a, L.t("Thème avancé"), Theme.avance(), v -> { Theme.avance(a, v); a.construire(); }));
        af.addView(bascule(a, L.t("Animations"), Theme.animations(), v -> { Theme.animations(a, v); a.construire(); }));
        c.addView(af);
        c.addView(Outils.texte(a, L.t("Thème avancé : relief, pattes, os, halos et polices PUP MIX. Coupe-le si la table rame : tu retrouves le mode simple, plus léger. Animations : éclats des pads et petits rebonds des boutons."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, L.t("LANGUE"), Neon.CYAN));
        c.addView(Outils.texte(a, L.t("Langue actuelle :") + " " + L.nom(), Neon.TEXTE, 12));
        LinearLayout l = Outils.ligne(a);
        l.addView(new BoutonNeon(a, "Français", Neon.CYAN).action(() -> { Session.langue(a, ""); L.francais(); a.construire(); }));
        List<File> langues = Langues.liste(a);
        for (File f : langues) {
            String nom = Langues.nom(f);
            l.addView(new BoutonNeon(a, nom, Neon.CYAN).action(() -> { Session.langue(a, f.getName()); Langues.appliquerChoix(a); a.construire(); })
                    .actionLongue(() -> a.confirmer(L.t("Retirer cette langue ?"), nom, () -> { if (f.delete()) { Session.langue(a, ""); L.francais(); a.construire(); } })));
        }
        HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); c.addView(h);
        LinearLayout l2 = Outils.ligne(a);
        l2.addView(new BoutonNeon(a, L.t("Ajouter une langue (.puplang)"), Neon.CYAN).action(() -> a.ouvrirFichier(new String[]{"text/plain", "application/octet-stream", "*/*"}, u -> {
            try {
                L.Fichier f = Langues.ajouter(a, a.lireUri(u, 2 << 20)); Langues.appliquerChoix(a); a.construire();
                a.message(f.nom + " : " + f.traductions.size() + " " + L.t("textes traduits") + (f.refus.isEmpty() ? "" : " · " + f.refus.size() + " " + L.t("lignes ignorées") + " (" + f.refus.get(0) + ")"));
            } catch (IOException e) { a.message(L.t("Langue refusée :") + " " + e.getMessage()); }
        })));
        l2.addView(new BoutonNeon(a, L.t("Exporter le modèle à traduire"), Neon.CYAN).action(() -> a.creerFichier("modele-langue.puplang", "text/plain", u -> {
            try (InputStream in = a.getAssets().open("modele-langue.puplang")) { a.ecrireUri(u, Moteur.lireTout(in, 4 << 20)); a.message(L.t("Modèle exporté : traduis la partie à droite de chaque « = ».")); }
            catch (IOException e) { a.message(e.getMessage()); }
        })));
        c.addView(l2);
        c.addView(Outils.texte(a, L.t("Format : une ligne par texte, « texte français = traduction ». Ligne « # nom: Ma langue » pour le nom. Un texte non traduit reste en français."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, L.t("JOURNAL DES INCIDENTS"), Neon.ROUGE));
        c.addView(Outils.texte(a, L.t("Fichiers en panne ou incompatibles, modèles IA abîmés ou refusés, apprentissages annulés, erreurs du son : tout est noté ici avec la raison exacte."), Neon.GRIS, 11));
        LinearLayout lj = Outils.ligne(a);
        lj.addView(new BoutonNeon(a, L.t("Exporter le journal"), Neon.ROUGE).action(() -> a.creerFichier("journal-table-dj.txt", "text/plain", u -> {
            try { a.ecrireUri(u, a.moteur.journal.enTexte().getBytes("UTF-8")); a.message(L.t("Journal exporté.")); } catch (IOException e) { a.message(e.getMessage()); } })));
        lj.addView(new BoutonNeon(a, L.t("Vider le journal"), Neon.ROUGE).action(() -> a.confirmer(L.t("Vider le journal ?"), L.t("Les incidents notés seront effacés."), () -> { a.moteur.journal.vider(); a.moteur.sauverJournal(); remplirJournal(); })));
        c.addView(lj);
        zoneJournal = Outils.colonne(a); c.addView(zoneJournal);

        c.addView(Outils.titre(a, L.t("À PROPOS"), Neon.GRIS));
        String v = "?"; try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignore) { }
        c.addView(Outils.texte(a, "Table DJ " + v + "\n"
                + L.t("Aucune permission internet : rien ne sort du téléphone, l'IA apprend sur place.") + "\n"
                + L.t("Modules séparés : moteur audio, analyse (tempo, tonalité, mélodie), IA mélodie, IA mémoire de mix, interface.") + "\n"
                + L.t("Le cœur (sans Android) est prêt à être porté sous PuppyOS."), Neon.TEXTE, 12));
        vue = Outils.defilant(a, c);
    }

    interface SurBool { void v(boolean b); }
    interface SurInt { void v(int x); }
    /** Bouton qui affiche une durée et propose la liste des valeurs permises (pas de glissement : rien ne bouge par erreur). */
    private static BoutonNeon duree(MainActivity a, String nom, int[] choix, int depart, SurInt s) {
        BoutonNeon b = new BoutonNeon(a, nom + "\n" + depart + " " + L.t("temps"), Neon.CYAN);
        String[] t = new String[choix.length]; for (int i = 0; i < choix.length; i++) t[i] = choix[i] + " " + L.t("temps");
        b.action(() -> a.choisir(nom, t, i -> { s.v(choix[i]); b.texte(nom + "\n" + choix[i] + " " + L.t("temps")); }));
        return b;
    }

    private static BoutonNeon bascule(MainActivity a, String nom, boolean depart, SurBool s) {
        BoutonNeon b = new BoutonNeon(a, nom, Neon.VERT); b.allume(depart);
        b.action(() -> { boolean n = !b.allume(); b.allume(n); s.v(n); });
        return b;
    }

    @Override public View vue() { remplirJournal(); return vue; }

    private void remplirJournal() {
        zoneJournal.removeAllViews();
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE);
        java.util.List<fr.piika.pupdj.coeur.journal.Journal.Entree> ent = a.moteur.journal.liste();
        if (ent.isEmpty()) zoneJournal.addView(Outils.texte(a, L.t("Aucun incident."), Neon.VERT, 12));
        for (int i = 0; i < Math.min(80, ent.size()); i++) {
            var e = ent.get(i);
            int col = e.niveau == fr.piika.pupdj.coeur.journal.Journal.Niveau.PANNE ? Neon.ROUGE : e.niveau == fr.piika.pupdj.coeur.journal.Journal.Niveau.ATTENTION ? Neon.JAUNE : Neon.GRIS;
            zoneJournal.addView(Outils.texte(a, f.format(new java.util.Date(e.quand)) + "  " + e.domaine + " : " + e.message, col, 11));
        }
        a.moteur.journal.nonLus = 0;
    }
}
