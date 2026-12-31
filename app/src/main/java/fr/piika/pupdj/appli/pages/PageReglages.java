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
        p2.addView(duree(a, L.t("Avis sur ses pads, au plus toutes les"), new int[]{15, 30, 45, 90, 180}, a.moteur.avis.intervallePads, v -> {
            a.moteur.avis.intervallePads = v; a.getSharedPreferences("pilote", android.content.Context.MODE_PRIVATE).edit().putInt("avisPads", v).apply(); }, " s"));
        HorizontalScrollView hp = new HorizontalScrollView(a); hp.addView(p2); c.addView(hp);
        LinearLayout p3 = Outils.ligne(a);
        p3.addView(bascule(a, L.t("Courbe d'énergie du set"), r.courbeActive, v -> { r.courbeActive = v; pil.sauverReglages(); }));
        p3.addView(duree(a, L.t("Durée du set"), new int[]{30, 45, 60, 90, 120, 180, 240}, (int) r.courbe.minutes, v -> { r.courbe.minutes = v; pil.sauverReglages(); }, " min"));
        p3.addView(duree(a, L.t("Tempo qui monte"), new int[]{0, 4, 8, 12, 16}, (int) r.courbe.hausse, v -> { r.courbe.hausse = v; pil.sauverReglages(); }, " BPM"));
        p3.addView(bascule(a, L.t("Drops calés"), r.calerSurDrops, v -> { r.calerSurDrops = v; pil.sauverReglages(); }));
        p3.addView(bascule(a, L.t("Montées avant le drop"), r.monteesAuto, v -> { r.monteesAuto = v; pil.sauverReglages(); }));
        HorizontalScrollView hp3 = new HorizontalScrollView(a); hp3.addView(p3); c.addView(hp3);
        c.addView(Outils.titre(a, "✋ " + L.t("CE QUE L'IA A LE DROIT DE FAIRE"), Neon.ROSE));
        LinearLayout p4 = Outils.ligne(a);
        p4.addView(bascule(a, L.t("Boucles de secours"), r.boucles, v -> { r.boucles = v; pil.sauverReglages(); }));
        p4.addView(bascule(a, L.t("Rouleaux de boucles"), r.rouleaux, v -> { r.rouleaux = v; pil.sauverReglages(); }));
        p4.addView(bascule(a, L.t("Rappels (rewind)"), r.rappels, v -> { r.rappels = v; pil.sauverReglages(); }));
        p4.addView(bascule(a, L.t("Entrer sur un moment clé"), r.entreesMoments, v -> { r.entreesMoments = v; pil.sauverReglages(); }));
        HorizontalScrollView hp4 = new HorizontalScrollView(a); hp4.addView(p4); c.addView(hp4);
        c.addView(Outils.texte(a, L.t("Chaque geste se coupe, même si l'IA le fait bien : un geste coupé, elle ne le fait plus jamais. Les autres gestes (superpositions, coupures, effets, pads, tempo qui monte, drops) se coupent juste au-dessus. Boucle de secours : si la suite n'est pas prête, elle boucle les 4 dernières mesures, la musique ne s'arrête jamais. Rouleau : la boucle se resserre 4, 2, 1, ½ temps puis relâche sur le temps. Rappel : juste après un drop, elle rembobine et relance depuis la montée. Moment clé : elle choisit d'entrer au début, sur le break, juste avant le drop ou directement sur le drop. Chaque geste est jugé (par elle, puis par toi) : ce qui rate devient rare."), Neon.GRIS, 11));
        c.addView(Outils.texte(a, L.t("Courbe d'énergie : échauffement (20 %), montée (40 %), pic (25 %), fin (15 %) ; le tempo monte doucement (0,6 BPM par minute au plus, toutes les platines ensemble) et l'IA préfère les morceaux proches du tempo visé. Drops calés : l'IA entre dans le morceau suivant juste ce qu'il faut avant son drop pour qu'il tombe à la fin de l'enchaînement. Montées : souffle, roulement de caisse claire qui accélère et impact sur le drop."), Neon.GRIS, 11));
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
        fo.addView(bascule(a, L.t("Onglet VOIX (découpe, chant)"), Session.voix(a), v -> { Session.voix(a, v); a.construire(); }));
        fo.addView(bascule(a, L.t("Moments clés trouvés seuls"), Session.momentsAuto(a), v -> Session.momentsAuto(a, v)));
        c.addView(fo);
        LinearLayout fo2 = Outils.ligne(a);
        fo2.addView(bascule(a, "🎓 " + L.t("Entraînement : l'IA note mes enchaînements"), Session.entrainement(a), v -> Session.entrainement(a, v)));
        fo2.addView(bascule(a, "🎤 " + L.t("Micro de salle : l'énergie suit la foule"), Session.salle(a), v -> {
            if (!v) { Session.salle(a, false); a.moteur.arreterSalle(); return; }
            a.demanderMicro(() -> { Session.salle(a, true); if (!a.moteur.demarrerSalle()) a.message(L.t("Micro indisponible.")); });
        }));
        HorizontalScrollView hf2 = new HorizontalScrollView(a); hf2.addView(fo2); c.addView(hf2);
        c.addView(Outils.texte(a, L.t("Micro de salle : l'IA compare le son du micro à celui de la table ; ce qui dépasse, c'est la foule. Salle chaude = l'IA ose plus et monte l'énergie ; salle froide = elle calme le jeu. Seul le niveau est mesuré : rien n'est enregistré ni envoyé. Téléphone collé à l'enceinte = la foule est noyée, ça ne change rien. Pas encore essayé en vraie soirée."), Neon.GRIS, 11));
        c.addView(Outils.texte(a, L.t("Coupe ce dont tu ne te sers pas : le bouton et l'onglet disparaissent, rien d'autre ne change."), Neon.GRIS, 11));

        // Contrôleur DJ (MIDI)
        c.addView(Outils.titre(a, "🎛 " + L.t("CONTRÔLEUR DJ (MIDI)"), Neon.CYAN));
        var midi = a.moteur.midi;
        c.addView(Outils.texte(a, !midi.disponible() ? L.t("Ce téléphone ne gère pas le MIDI.") : midi.branche() ? L.t("Branché :") + " " + midi.nomControleur : L.t("Aucun contrôleur branché : branche-le en USB (ou Bluetooth MIDI), puis reviens ici."), Neon.TEXTE, 12));
        LinearLayout lm = Outils.ligne(a);
        for (var f : fr.piika.pupdj.appli.ControleurMidi.Fonction.values()) {
            String t = midi.touche(f);
            BoutonNeon b = new BoutonNeon(a, L.t(f.nom) + "\n" + (t == null ? L.t("à apprendre") : t), Neon.CYAN);
            b.action(() -> { midi.apprendre = f; midi.apresApprentissage = () -> { b.texte(L.t(f.nom) + "\n" + midi.touche(f)); b.allume(false); a.message(L.t("Appris !")); }; b.allume(true); a.message(L.t("Bouge maintenant le bouton du contrôleur pour :") + " " + L.t(f.nom)); });
            b.actionLongue(() -> { midi.oublier(f); b.texte(L.t(f.nom) + "\n" + L.t("à apprendre")); });
            if (!midi.branche()) b.grise(L.t("Aucun contrôleur MIDI branché."));
            lm.addView(b);
        }
        HorizontalScrollView hm = new HorizontalScrollView(a); hm.addView(lm); c.addView(hm);
        c.addView(Outils.texte(a, L.t("Touche une fonction, puis bouge le bouton ou le potard du contrôleur : c'est appris. Appui long = oublier. Pas encore essayé avec un vrai contrôleur."), Neon.GRIS, 11));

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
    private static BoutonNeon duree(MainActivity a, String nom, int[] choix, int depart, SurInt s, String unite) {
        BoutonNeon b = new BoutonNeon(a, nom + "\n" + depart + unite, Neon.VERT);
        String[] t = new String[choix.length]; for (int i = 0; i < choix.length; i++) t[i] = choix[i] + unite;
        b.action(() -> a.choisir(nom, t, i -> { s.v(choix[i]); b.texte(nom + "\n" + choix[i] + unite); }));
        return b;
    }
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
