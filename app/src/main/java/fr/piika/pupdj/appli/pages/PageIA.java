package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.analyse.Midi;
import fr.piika.pupdj.coeur.ia.*;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.io.*;
import java.util.*;

/**
 * Les deux IA : la mélodie (apprend, invente) et la mémoire de mix (note les
 * enchaînements). Tout se passe sur le téléphone : aucune connexion internet.
 */
public final class PageIA implements Page {
    private final MainActivity a; private final View vue; private final TextView etat, etatMix; private TextView etatAuto;
    private volatile String travail = ""; private volatile boolean arreter;
    private int mesures = 4; private double temperature = 0.9; private boolean dansLaTonalite = true, grosseCaisse = true;
    private int fidelite = 1;
    private volatile int[] derniereIdee; private volatile double bpmIdee = 128;

    public PageIA(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.titre(a, L.t("IA MÉLODIE — apprend tes mélodies, en invente"), Neon.VIOLET));
        etat = Outils.texte(a, "", Neon.TEXTE, 12); c.addView(etat);
        LinearLayout l1 = Outils.ligne(a);
        l1.addView(new BoutonNeon(a, L.t("Amorcer (théorie musicale)"), Neon.VIOLET).action(this::amorcer));
        l1.addView(new BoutonNeon(a, L.t("Apprendre d'une platine"), Neon.VIOLET).action(this::apprendrePlatine));
        l1.addView(new BoutonNeon(a, L.t("Apprendre d'un MIDI"), Neon.VIOLET).action(this::apprendreMidi));
        l1.addView(new BoutonNeon(a, L.t("Stop"), Neon.ROUGE).action(() -> arreter = true));
        c.addView(defile(l1));
        LinearLayout la = Outils.ligne(a);
        BoutonNeon auto = new BoutonNeon(a, L.t("Apprendre pendant le mix"), Neon.VERT); auto.allume(a.moteur.auto.actif);
        auto.action(() -> { a.moteur.auto.actif(!a.moteur.auto.actif); auto.allume(a.moteur.auto.actif); });
        la.addView(auto); etatAuto = Outils.texte(a, "", Neon.GRIS, 11); la.addView(etatAuto);
        c.addView(la);
        c.addView(Outils.texte(a, L.t("Allumé : chaque morceau qui joue au moins 90 secondes dans ton mix, ou que tu notes 👍, est écouté une fois en arrière-plan et ses mélodies sont apprises."), Neon.GRIS, 11));
        c.addView(Outils.texte(a, L.t("Amorçage = mélodies générées par des règles (gammes, arpèges, lignes acid), pas de vraie musique copiée. Apprendre d'une platine marche le mieux sur une mélodie claire (lead, piano, voix)."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, L.t("INVENTER"), Neon.VIOLET));
        LinearLayout l2 = Outils.ligne(a);
        BoutonNeon bm = new BoutonNeon(a, mesures + " " + L.t("mesures"), Neon.VIOLET);
        bm.action(() -> { mesures = mesures == 2 ? 4 : mesures == 4 ? 8 : mesures == 8 ? 16 : 2; bm.texte(mesures + " " + L.t("mesures")); });
        BoutonNeon bt = new BoutonNeon(a, L.t("Dans la tonalité du mix"), Neon.VIOLET); bt.allume(dansLaTonalite);
        bt.action(() -> { dansLaTonalite = !dansLaTonalite; bt.allume(dansLaTonalite); });
        BoutonNeon bk = new BoutonNeon(a, L.t("Grosse caisse"), Neon.VIOLET); bk.allume(grosseCaisse);
        bk.action(() -> { grosseCaisse = !grosseCaisse; bk.allume(grosseCaisse); });
        Potard temp = new Potard(a, L.t("Audace"), 0.3, 1.6, 0.9, Neon.VIOLET).format("%.2f").ecouteur(v -> temperature = v);
        l2.addView(bm); l2.addView(bt); l2.addView(bk);
        l2.addView(new BoutonNeon(a, L.t("INVENTER ▶ platine"), Neon.VERT).action(this::inventer));
        l2.addView(new BoutonNeon(a, L.t("Exporter en MIDI"), Neon.VIOLET).action(this::exporterMidi));
        c.addView(defile(l2));
        // Le bouton rotatif reste hors de la rangée qui défile sur le côté (sinon les deux gestes se gênent).
        LinearLayout lt = Outils.ligne(a); lt.addView(temp, new LinearLayout.LayoutParams(Neon.dpi(a, 90), -2)); c.addView(lt);

        if (fr.piika.pupdj.appli.Session.remake(a)) {
            c.addView(Outils.titre(a, L.t("REFAIRE UNE MÉLODIE"), Neon.ROSE));
            LinearLayout lr = Outils.ligne(a);
            String[] nf = {L.t("Très proche"), L.t("Variation"), L.t("Libre")};
            BoutonNeon bf = new BoutonNeon(a, L.t("Fidélité :") + " " + nf[fidelite], Neon.ROSE);
            bf.action(() -> { fidelite = (fidelite + 1) % 3; bf.texte(L.t("Fidélité :") + " " + nf[fidelite]); });
            lr.addView(bf);
            lr.addView(new BoutonNeon(a, L.t("REFAIRE ▶ platine"), Neon.VERT).action(this::refaire));
            c.addView(defile(lr));
            c.addView(Outils.texte(a, L.t("L'IA écoute la mélodie d'un morceau chargé (le passage le plus chantant), garde son rythme et la rejoue à sa façon dans la même tonalité, avec son propre son. Très proche : presque les mêmes notes. Libre : seulement le rythme. Exportable en MIDI comme une idée inventée."), Neon.GRIS, 11));
        }

        c.addView(Outils.titre(a, L.t("MODÈLE (format ONNX standard)"), Neon.VIOLET));
        LinearLayout l3 = Outils.ligne(a);
        l3.addView(new BoutonNeon(a, L.t("Exporter (ONNX)"), Neon.VIOLET).action(() -> exporter("melodie-ia.onnx", () -> a.moteur.melodie.versOnnx())));
        l3.addView(new BoutonNeon(a, L.t("Importer (ONNX)"), Neon.VIOLET).action(() -> importer(true)));
        l3.addView(new BoutonNeon(a, L.t("Revenir au pré-apprentissage"), Neon.ROUGE).action(() -> a.confirmer(L.t("Revenir à l'IA d'origine (pré-apprise) ?"), L.t("Ce que l'IA a appris de ta musique sera retiré. Une sauvegarde est faite avant : tu pourras y revenir."), () -> {
            if (occupe()) return;
            try { a.moteur.sauverIA(); a.moteur.sauvegardes.creer(L.t("Avant retour au pré-apprentissage")); } catch (IOException e) { a.moteur.journal.attention(L.t("Sauvegardes IA"), e.getMessage()); }
            a.moteur.melodie = a.moteur.preAppris(); a.moteur.corpus = a.moteur.corpusPreAppris(); a.moteur.sauverIA(); })));
        c.addView(defile(l3));
        c.addView(Outils.texte(a, L.t("Le fichier .onnx s'ouvre avec ONNX Runtime, PyTorch, Netron… Entrée « contexte » : 16 double-croches × 50 jetons ; sortie « probabilites » : la note suivante."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, L.t("IA MÉMOIRE DE MIX — note les enchaînements"), Neon.CYAN));
        etatMix = Outils.texte(a, "", Neon.TEXTE, 12); c.addView(etatMix);
        LinearLayout l4 = Outils.ligne(a);
        l4.addView(new BoutonNeon(a, L.t("Exporter (ONNX)"), Neon.CYAN).action(() -> exporter("memoire-mix.onnx", () -> a.moteur.memoire.versOnnx())));
        l4.addView(new BoutonNeon(a, L.t("Importer (ONNX)"), Neon.CYAN).action(() -> importer(false)));
        l4.addView(new BoutonNeon(a, L.t("Remettre à zéro"), Neon.ROUGE).action(() -> a.confirmer(L.t("Revenir aux règles de départ ?"), L.t("Tes notes d'enchaînements seront oubliées."), () -> { a.moteur.memoire = new MemoireMix(); a.moteur.sauverIA(); })));
        c.addView(defile(l4));
        c.addView(Outils.titre(a, L.t("SAUVEGARDES DE L'IA (retour arrière)"), Neon.VERT));
        c.addView(Outils.texte(a, L.t("Une sauvegarde est faite avant chaque apprentissage et chaque import. Si un apprentissage foire, l'IA d'avant est gardée toute seule et c'est noté au journal."), Neon.GRIS, 11));
        LinearLayout l5 = Outils.ligne(a);
        l5.addView(new BoutonNeon(a, L.t("Sauvegarder maintenant"), Neon.VERT).action(() -> {
            try { a.moteur.sauverIA(); a.moteur.sauvegardes.creer(L.t("Sauvegarde manuelle")); a.message(L.t("Sauvegarde faite.")); }
            catch (IOException e) { a.moteur.journal.panne(L.t("Sauvegardes IA"), e.getMessage()); } }));
        l5.addView(new BoutonNeon(a, L.t("Revenir à une sauvegarde…"), Neon.VERT).action(this::revenir));
        c.addView(l5);
        vue = Outils.defilant(a, c);
    }

    private void revenir() {
        if (occupe()) return;
        java.util.List<java.io.File> l = a.moteur.sauvegardes.liste();
        if (l.isEmpty()) { a.message(L.t("Aucune sauvegarde pour l'instant.")); return; }
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).getName().replace('_', ' ') + " — " + fr.piika.pupdj.appli.SauvegardesIA.raison(l.get(i));
        a.choisir(L.t("Revenir à…"), n, i -> a.confirmer(L.t("Remplacer l'IA actuelle par cette sauvegarde ?"), L.t("L'état actuel est d'abord sauvegardé, tu pourras y revenir."), () -> {
            try { a.moteur.sauverIA(); a.moteur.sauvegardes.creer(L.t("Avant retour arrière")); a.moteur.restaurer(l.get(i)); a.message(L.t("Sauvegarde restaurée.")); }
            catch (IOException e) { a.moteur.journal.panne(L.t("Sauvegardes IA"), L.t("Restauration impossible :") + " " + e.getMessage()); }
        }));
    }

    private HorizontalScrollView defile(View v) { HorizontalScrollView h = new HorizontalScrollView(a); h.addView(v); return h; }

    private boolean occupe() { if (!travail.isEmpty()) { a.message(L.t("L'IA travaille déjà, patiente ou touche Stop.")); return true; } return false; }

    private void entrainer(String quoi, List<int[]> nouvelles, int passes) {
        arreter = false; travail = quoi;
        a.moteur.ia.execute(() -> {
            try {
                ApprentissageSur.Resultat res = a.moteur.entrainerMelodie(quoi, nouvelles, passes, (p, ps, e) -> { travail = quoi + String.format(" — passe %d/%d, erreur %.3f", p, ps, e); return !arreter; });
                String fin = !res.accepte ? L.t("Apprentissage refusé (l'IA d'avant est gardée) : voir le journal dans RÉGLAGES.")
                        : arreter ? L.t("Apprentissage arrêté (ce qui est appris est gardé).") : L.t("Apprentissage fini.");
                a.surUi(() -> a.message(fin));
            } catch (Throwable t) { a.surUi(() -> a.message(L.t("Erreur pendant l'apprentissage :") + " " + t.getMessage())); }
            travail = "";
        });
    }

    private void amorcer() {
        if (occupe()) return;
        ReseauMelodie r = a.moteur.melodie; if (r.exemplesVus == 0) r.origine = "amorçage théorie musicale";
        entrainer(L.t("Amorçage"), Amorcage.generer(600, System.nanoTime()), 4);
    }

    private void apprendrePlatine() {
        if (occupe()) return;
        String[] n = new String[4]; for (int i = 0; i < 4; i++) { Piste p = a.moteur.table.platines[i].piste; n[i] = L.t("Platine") + " " + (i + 1) + (p == null ? " — " + L.t("vide") : " — " + p.titre); }
        a.choisir(L.t("Apprendre la mélodie de…"), n, i -> {
            Piste p = a.moteur.table.platines[i].piste;
            if (p == null) { a.message(L.t("Cette platine est vide.")); return; }
            if (p.bpm <= 0) { a.message(L.t("Tempo inconnu : impossible de caler la mélodie sur la grille.")); return; }
            travail = L.t("Écoute de la mélodie…");
            a.moteur.ia.execute(() -> {
                int[] j = Melodie.jetons(p.mono(), Piste.FE, p.bpm, p.premierTemps);
                List<int[]> l = Corpus.decouper(j);
                travail = "";
                if (l.isEmpty()) { a.surUi(() -> a.message(L.t("Aucune mélodie claire trouvée dans ce morceau (trop de sons mélangés)."))); return; }
                a.surUi(() -> entrainer(L.t("Apprentissage de") + " « " + p.titre + " »", l, 8));
            });
        });
    }

    private void apprendreMidi() {
        if (occupe()) return;
        a.ouvrirFichier(new String[]{"audio/midi", "audio/x-midi", "application/x-midi", "application/octet-stream"}, u -> {
            try {
                Midi.Lu m = Midi.lire(a.lireUri(u, 4 << 20));
                List<int[]> l = Corpus.decouper(m.jetons);
                if (l.isEmpty()) { a.message(L.t("Ce fichier MIDI ne contient pas assez de notes.")); return; }
                entrainer(L.t("Apprentissage MIDI"), l, 8);
            } catch (IOException e) { a.message(L.t("MIDI refusé :") + " " + e.getMessage()); }
        });
    }

    private void inventer() {
        if (occupe()) return;
        Platine m = a.moteur.table.meneuse();
        Piste ref = m != null ? m.piste : null;
        double bpm = m != null && m.bpmJoue() > 0 ? m.bpmJoue() : 128;
        int tonique = -1; boolean mineur = true;
        if (dansLaTonalite && ref != null && ref.tonaliteCamelot > 0) { tonique = toniqueDe(ref.tonaliteCamelot, ref.mineur); mineur = ref.mineur; }
        final int ton = tonique; final boolean min = mineur;
        String[] n = new String[4]; for (int i = 0; i < 4; i++) n[i] = L.t("Platine") + " " + (i + 1) + (a.moteur.table.platines[i].lecture ? " (" + L.t("joue") + ")" : "");
        a.choisir(L.t("Charger l'idée sur…"), n, i -> {
            Platine pl = a.moteur.table.platines[i];
            if (pl.lecture) { a.message(L.t("Mets la platine en pause avant de changer de morceau.")); return; }
            a.moteur.ia.execute(() -> {
                int[] idee = a.moteur.melodie.inventer(null, mesures * 16, temperature, ton, min, System.nanoTime());
                derniereIdee = idee; bpmIdee = bpm;
                Piste p = Synthe.rendre(idee, bpm, grosseCaisse, L.t("Idée IA") + " " + String.format("%.0f BPM", bpm));
                if (ton >= 0) { p.tonaliteCamelot = ref.tonaliteCamelot; p.mineur = ref.mineur; p.tonalite = ref.tonalite; }
                pl.piste = p; pl.sauter(0); pl.repere = 0; pl.pointEntree = -1; pl.pointSortie = -1; pl.boucle = false;
                a.surUi(() -> a.message(L.t("Idée chargée : lance-la, ou SYNC pour la caler sur le mix.")));
            });
        });
    }

    /** Camelot → tonique (do = 0). */
    private static int toniqueDe(int camelot, boolean mineur) { return fr.piika.pupdj.coeur.analyse.Tonalite.tonique(camelot, mineur); }

    /** Refaire une mélodie : platine d'origine → l'IA la rejoue à sa façon → platine de destination. */
    private void refaire() {
        if (occupe()) return;
        a.choisir(L.t("Refaire la mélodie de…"), nomsPlatines(false), i -> {
            Piste src = a.moteur.table.platines[i].piste;
            if (src == null) { a.message(L.t("Cette platine est vide.")); return; }
            if (src.bpm <= 0) { a.message(L.t("Tempo inconnu : impossible de caler la mélodie sur la grille.")); return; }
            a.choisir(L.t("Charger la mélodie refaite sur…"), nomsPlatines(true), k -> {
                Platine pl = a.moteur.table.platines[k];
                if (pl.lecture) { a.message(L.t("Mets la platine en pause avant de changer de morceau.")); return; }
                double f = fidelite == 0 ? 0.9 : fidelite == 1 ? 0.6 : 0.15;
                int ton = src.tonaliteCamelot > 0 ? toniqueDe(src.tonaliteCamelot, src.mineur) : -1;
                travail = L.t("Écoute de la mélodie…");
                a.moteur.ia.execute(() -> {
                    try {
                        int[] j = Melodie.jetons(src.mono(), Piste.FE, src.bpm, src.premierTemps);
                        if (!Melodie.utile(j)) { a.surUi(() -> a.message(L.t("Aucune mélodie claire trouvée dans ce morceau (trop de sons mélangés)."))); return; }
                        travail = L.t("L'IA refait la mélodie…");
                        int[] passage = Remake.meilleurPassage(j, Math.max(4, mesures) * 16);
                        int[] r = Remake.refaire(a.moteur.melodie, passage, f, temperature, ton, src.mineur, System.nanoTime());
                        derniereIdee = r; bpmIdee = src.bpm;
                        Piste p = Synthe.rendre(r, src.bpm, grosseCaisse, L.t("Remake IA") + " · " + src.titre);
                        p.tonaliteCamelot = src.tonaliteCamelot; p.mineur = src.mineur; p.tonalite = src.tonalite;
                        pl.piste = p; pl.sauter(0); pl.repere = 0; pl.pointEntree = -1; pl.pointSortie = -1; pl.boucle = false;
                        a.surUi(() -> a.message(L.t("Mélodie refaite et chargée : lance-la, ou SYNC pour la caler sur le mix.")));
                    } finally { travail = ""; }
                });
            });
        });
    }

    private String[] nomsPlatines(boolean etat) {
        String[] n = new String[4];
        for (int i = 0; i < 4; i++) { Platine p = a.moteur.table.platines[i]; n[i] = L.t("Platine") + " " + (i + 1) + (etat ? (p.lecture ? " (" + L.t("joue") + ")" : "") : (p.piste == null ? " — " + L.t("vide") : " — " + p.piste.titre)); }
        return n;
    }

    private void exporterMidi() {
        int[] j = derniereIdee;
        if (j == null) { a.message(L.t("Invente d'abord une mélodie.")); return; }
        a.creerFichier("idee-ia.mid", "audio/midi", u -> { try { a.ecrireUri(u, Midi.ecrire(j, bpmIdee)); a.message(L.t("MIDI enregistré.")); } catch (IOException e) { a.message(e.getMessage()); } });
    }

    interface Octets { byte[] f(); }
    private void exporter(String nom, Octets o) {
        a.creerFichier(nom, "application/octet-stream", u -> { try { a.ecrireUri(u, o.f()); a.message(L.t("Modèle exporté au format ONNX.")); } catch (IOException e) { a.message(e.getMessage()); } });
    }

    private void importer(boolean melodie) {
        if (melodie && occupe()) return;
        a.ouvrirFichier(new String[]{"application/octet-stream", "*/*"}, u -> {
            try {
                byte[] b = a.lireUri(u, 32 << 20);
                a.moteur.sauverIA(); a.moteur.sauvegardes.creer(L.t("Avant import d'un modèle"));
                if (melodie) { ReseauMelodie r = ReseauMelodie.depuisOnnx(b); if (!r.sain()) throw new IOException(L.t("valeurs non finies")); a.moteur.melodie = r; }
                else a.moteur.memoire = MemoireMix.depuisOnnx(b);
                a.moteur.sauverIA(); a.message(L.t("Modèle importé."));
            } catch (IOException e) { a.moteur.journal.attention(L.t("Import ONNX"), L.t("Modèle refusé :") + " " + e.getMessage()); }
        });
    }

    @Override public View vue() { return vue; }

    private int compteur;
    @Override public void rafraichir() {
        if (++compteur % 5 != 0) return;
        ReseauMelodie r = a.moteur.melodie;
        String t = L.t("Exemples vus :") + " " + r.exemplesVus + " · " + L.t("mélodies retenues :") + " " + a.moteur.corpus.suites.size()
                + (Double.isNaN(r.derniereErreur) ? "" : String.format(" · %s %.3f", L.t("erreur :"), r.derniereErreur))
                + " · " + L.t("origine :") + " " + r.origine + (travail.isEmpty() ? "" : "\n⏳ " + travail);
        if (!t.contentEquals(etat.getText())) etat.setText(t);
        String m = L.t("Notes reçues :") + " " + a.moteur.memoire.notesRecues + " · " + L.t("au départ : règles de DJ (tempo proche, tonalités voisines Camelot, style selon l'écart).");
        if (!m.contentEquals(etatMix.getText())) etatMix.setText(m);
        String au = " " + a.moteur.auto.nombreAppris() + " " + L.t("morceaux appris en mixant") + (a.moteur.auto.dernier.isEmpty() ? "" : " · " + a.moteur.auto.dernier);
        if (!au.contentEquals(etatAuto.getText())) etatAuto.setText(au);
    }
}
