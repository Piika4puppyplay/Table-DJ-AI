package fr.piika.pupdj.appli.pages;

import android.text.InputType;
import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.Apercu;
import fr.piika.pupdj.appli.Decodeur;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.ia.Remake;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Enregistreur;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import fr.piika.pupdj.coeur.voix.Chanteur;
import fr.piika.pupdj.coeur.voix.Decoupeur;
import java.util.ArrayList;
import java.util.List;

/**
 * VOIX (se coupe dans les Réglages) : découper une voix en syllabes au plus fin,
 * réécrire les paroles en réordonnant les bouts, et faire chanter la voix sur une mélodie.
 */
public final class PageVoix implements Page {
    private final MainActivity a; private final View vue;
    private final TextView etat, etatChant; private final LinearLayout zoneBouts; private final EditText phrase;
    private final BoutonNeon bCalage, bSource, chanter;
    private volatile Piste voix; private volatile float[] mono; private volatile List<Decoupeur.Bout> bouts = new ArrayList<>();
    private volatile Piste resultat, chant; private double sensibilite = 0.5; private int calage = 0, source = -1;
    private volatile String travail = "";
    private static final String[] CALAGES = {"Enchaîné", "Grille ⅛ (croche)", "Grille 1/16 (double-croche)", "Grille ¼ (temps)"};
    private static final double[] PAS = {0, 0.5, 0.25, 1};

    public PageVoix(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        LinearLayout p = Outils.panneau(a, Neon.CYAN);
        p.addView(Outils.titre(a, "✂ " + L.t("DÉCOUPEUR DE VOIX"), Neon.CYAN));
        p.addView(Outils.texte(a, L.t("Choisis une voix (un a cappella marche le mieux). L'IA la coupe syllabe par syllabe, sur des passages à zéro (aucun claquement). Touche un bout pour l'ajouter à ta phrase (et l'entendre), appui long pour l'écouter ou régler ses bords à 5 ms près. Tu réécris ainsi les paroles avec les mots de la voix."), Neon.GRIS, 11));
        LinearLayout l1 = Outils.ligne(a);
        l1.addView(new BoutonNeon(a, "📂 " + L.t("Choisir une voix"), Neon.CYAN).action(() -> a.ouvrirFichier(MainActivity.TYPES_AUDIO, this::lireFichier)));
        l1.addView(new BoutonNeon(a, "🎚 " + L.t("Voix d'une platine"), Neon.CYAN).action(() -> {
            String[] n = new String[4];
            for (int i = 0; i < 4; i++) { Piste x = a.moteur.table.platines[i].piste; n[i] = L.t("Platine") + " " + (i + 1) + (x == null ? " — " + L.t("vide") : " — " + x.titre); }
            a.choisir(L.t("Prendre la voix de…"), n, i -> { Piste x = a.moteur.table.platines[i].piste; if (x == null) a.message(L.t("Cette platine est vide.")); else poserVoix(x); });
        }));
        HorizontalScrollView h1 = new HorizontalScrollView(a); h1.addView(l1); p.addView(h1);
        LinearLayout l2 = Outils.ligne(a);
        Potard se = new Potard(a, L.t("Finesse"), 0, 1, 0.5, Neon.CYAN).format("%.2f").ecouteur(v -> sensibilite = v);
        l2.addView(se, new LinearLayout.LayoutParams(Neon.dpi(a, 90), -2));
        l2.addView(new BoutonNeon(a, "✂ " + L.t("DÉCOUPER"), Neon.CYAN).action(this::decouper), Outils.poids(1));
        p.addView(l2);
        p.addView(Outils.texte(a, L.t("Finesse : 0 = gros morceaux (mots), 1 = très fin (syllabes)."), Neon.GRIS, 11));
        etat = Outils.texte(a, "", Neon.TEXTE, 12); p.addView(etat);
        zoneBouts = Outils.colonne(a); p.addView(zoneBouts);
        p.addView(Outils.texte(a, L.t("Ta phrase (numéros des bouts, « - » = un silence) :"), Neon.CYAN, 12));
        phrase = new EditText(a); phrase.setTextColor(Neon.TEXTE); phrase.setHintTextColor(Neon.GRIS); phrase.setTextSize(15);
        phrase.setHint("1 2 2 5 - 3"); phrase.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        p.addView(phrase);
        LinearLayout l3 = Outils.ligne(a);
        l3.addView(new BoutonNeon(a, "⌫", Neon.GRIS).action(() -> { String t = phrase.getText().toString().trim(); int k = t.lastIndexOf(' '); phrase.setText(k < 0 ? "" : t.substring(0, k)); }));
        l3.addView(new BoutonNeon(a, "–  " + L.t("silence"), Neon.GRIS).action(() -> ajouter("-")));
        l3.addView(new BoutonNeon(a, L.t("Tout dans l'ordre"), Neon.GRIS).action(() -> { StringBuilder b = new StringBuilder(); for (int i = 1; i <= bouts.size(); i++) b.append(i).append(' '); phrase.setText(b.toString().trim()); }));
        l3.addView(new BoutonNeon(a, L.t("Vider"), Neon.GRIS).action(() -> phrase.setText("")));
        bCalage = new BoutonNeon(a, "", Neon.VIOLET).action(() -> a.choisir(L.t("Placement des bouts"), traduire(CALAGES), i -> { calage = i; maj(); }));
        l3.addView(bCalage);
        HorizontalScrollView h3 = new HorizontalScrollView(a); h3.addView(l3); p.addView(h3);
        LinearLayout l4 = Outils.ligne(a);
        l4.addView(new BoutonNeon(a, "▶ " + L.t("Écouter la phrase"), Neon.VERT).action(() -> { Piste r = assembler(); if (r != null) Apercu.jouer(r.pcm); }));
        l4.addView(new BoutonNeon(a, "■", Neon.GRIS).action(Apercu::arreter));
        l4.addView(new BoutonNeon(a, "🎚 " + L.t("Sur une platine"), Neon.VERT).action(() -> { Piste r = assembler(); if (r != null) surPlatine(r); }));
        l4.addView(new BoutonNeon(a, "🐾 " + L.t("Sur un pad"), Neon.JAUNE).action(() -> { Piste r = assembler(); if (r != null) surPad(r); }));
        l4.addView(new BoutonNeon(a, "💾 WAV", Neon.CYAN).action(() -> { Piste r = assembler(); if (r != null) wav(r, "voix-decoupee"); }));
        HorizontalScrollView h4 = new HorizontalScrollView(a); h4.addView(l4); p.addView(h4);
        c.addView(p);

        LinearLayout q = Outils.panneau(a, Neon.ROSE);
        q.addView(Outils.titre(a, "🎤 " + L.t("FAIRE CHANTER LA VOIX"), Neon.ROSE));
        q.addView(Outils.texte(a, L.t("Chaque note de la mélodie prend le bout de voix suivant (ceux de ta phrase, sinon tous), mis à la bonne hauteur et à la bonne durée, en gardant le timbre de la voix. Honnêtement : c'est un effet de voix accordée, pas une vraie chanteuse ; au-delà de 7 demi-tons d'écart la voix devient robotique, et elle ne crée pas de nouveaux mots."), Neon.GRIS, 11));
        bSource = new BoutonNeon(a, "", Neon.ROSE).action(() -> {
            String[] n = new String[5]; n[0] = L.t("L'IA invente une mélodie");
            for (int i = 0; i < 4; i++) { Piste x = a.moteur.table.platines[i].piste; n[i + 1] = L.t("Mélodie de la platine") + " " + (i + 1) + (x == null ? " (" + L.t("vide") + ")" : " — " + x.titre); }
            a.choisir(L.t("Quelle mélodie chanter ?"), n, i -> { source = i - 1; maj(); });
        });
        q.addView(bSource);
        chanter = new BoutonNeon(a, "", Neon.ROSE).action(this::chanter);
        q.addView(chanter, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 54)));
        etatChant = Outils.texte(a, "", Neon.TEXTE, 12); q.addView(etatChant);
        LinearLayout l5 = Outils.ligne(a);
        l5.addView(new BoutonNeon(a, "▶ " + L.t("Écouter"), Neon.VERT).action(() -> { if (chant != null) Apercu.jouer(chant.pcm); }));
        l5.addView(new BoutonNeon(a, "■", Neon.GRIS).action(Apercu::arreter));
        l5.addView(new BoutonNeon(a, "🎚 " + L.t("Sur une platine"), Neon.VERT).action(() -> { if (chant != null) surPlatine(chant); }));
        l5.addView(new BoutonNeon(a, "🐾 " + L.t("Sur un pad"), Neon.JAUNE).action(() -> { if (chant != null) surPad(chant); }));
        l5.addView(new BoutonNeon(a, "💾 WAV", Neon.CYAN).action(() -> { if (chant != null) wav(chant, "voix-chantee"); }));
        HorizontalScrollView h5 = new HorizontalScrollView(a); h5.addView(l5); q.addView(h5);
        c.addView(q);
        vue = Outils.defilant(a, c);
        maj();
    }

    private static String[] traduire(String[] t) { String[] r = new String[t.length]; for (int i = 0; i < t.length; i++) r[i] = L.t(t[i]); return r; }

    private void lireFichier(android.net.Uri u) {
        travail = L.t("Lecture de la voix…");
        a.moteur.travail.execute(() -> {
            try { Piste p = Decodeur.decoder(a, u, pct -> travail = L.t("Décodage") + " " + pct + " %"); a.surUi(() -> poserVoix(p)); }
            catch (Exception e) { a.surUi(() -> a.message(L.t("Voix illisible :") + " " + e.getMessage())); }
            finally { travail = ""; }
        });
    }

    private void poserVoix(Piste p) {
        voix = p; mono = p.mono(); bouts = new ArrayList<>(); phrase.setText(""); resultat = null;
        decouper();
    }

    private void decouper() {
        Piste v = voix; if (v == null) { a.message(L.t("Choisis d'abord une voix.")); return; }
        final double s = sensibilite; travail = L.t("Découpe en cours…");
        a.moteur.travail.execute(() -> {
            List<Decoupeur.Bout> b = Decoupeur.decouper(mono, Piste.FE, s);
            travail = "";
            a.surUi(() -> { bouts = b; construireBouts(); if (b.isEmpty()) a.message(L.t("Aucune syllabe trouvée : la voix est peut-être trop basse ou couverte par la musique.")); });
        });
    }

    private void construireBouts() {
        zoneBouts.removeAllViews();
        LinearLayout ligne = null;
        for (int i = 0; i < bouts.size(); i++) {
            if (i % 8 == 0) { ligne = Outils.ligne(a); zoneBouts.addView(ligne); }
            final int k = i;
            BoutonNeon b = new BoutonNeon(a, String.valueOf(i + 1), Neon.PLATINES[i % 4]).action(() -> { ajouter(String.valueOf(k + 1)); ecouterBout(k); })
                    .actionLongue(() -> reglerBout(k));
            ligne.addView(b, Outils.poids(1));
        }
    }

    private void ajouter(String m) { String t = phrase.getText().toString().trim(); phrase.setText(t.isEmpty() ? m : t + " " + m); }

    private void ecouterBout(int k) {
        Piste v = voix; if (v == null || k >= bouts.size()) return;
        Decoupeur.Bout b = bouts.get(k);
        Apercu.jouer(Decoupeur.assembler(v.pcm, bouts, new int[]{k}, 0, Piste.FE));
        if (b.longueur() > 0) etat.setText(String.format(L.t("Bout %d : %.2f s à %.2f s"), k + 1, b.debut / (double) Piste.FE, b.fin / (double) Piste.FE));
    }

    private void reglerBout(int k) {
        String[] o = {L.t("Écouter"), L.t("Début plus tôt (−5 ms)"), L.t("Début plus tard (+5 ms)"), L.t("Fin plus tôt (−5 ms)"), L.t("Fin plus tard (+5 ms)")};
        a.choisir(L.t("Bout") + " " + (k + 1), o, i -> {
            Decoupeur.Bout b = bouts.get(k);
            if (i == 1) Decoupeur.ajuster(mono, Piste.FE, b, true, -5); else if (i == 2) Decoupeur.ajuster(mono, Piste.FE, b, true, 5);
            else if (i == 3) Decoupeur.ajuster(mono, Piste.FE, b, false, -5); else if (i == 4) Decoupeur.ajuster(mono, Piste.FE, b, false, 5);
            ecouterBout(k);
        });
    }

    private double bpm() { double b = a.moteur.table.bpmGeneral(); if (b <= 0 && voix != null) b = voix.bpm; return b > 0 ? b : 128; }

    private Piste assembler() {
        Piste v = voix; if (v == null || bouts.isEmpty()) { a.message(L.t("Choisis et découpe d'abord une voix.")); return null; }
        int[] ordre = Decoupeur.lireOrdre(phrase.getText().toString(), bouts.size());
        if (ordre.length == 0) { a.message(L.t("Ta phrase est vide : touche des bouts pour l'écrire.")); return null; }
        double bpm = bpm(), pas = PAS[calage] * Piste.FE * 60.0 / bpm;
        Piste r = new Piste(Decoupeur.assembler(v.pcm, bouts, ordre, pas, Piste.FE), L.t("Voix découpée") + " · " + v.titre, "ia:voix");
        if (pas > 0) { r.bpm = bpm; r.premierTemps = 0; }
        resultat = r; return r;
    }

    private void chanter() {
        if (!travail.isEmpty()) { a.message(L.t("Patiente, ça travaille.")); return; }
        Piste v = voix; if (v == null || bouts.isEmpty()) { a.message(L.t("Choisis et découpe d'abord une voix.")); return; }
        int[] ordre = Decoupeur.lireOrdre(phrase.getText().toString(), bouts.size());
        List<Decoupeur.Bout> choisis = new ArrayList<>();
        for (int o : ordre) if (o >= 0) choisis.add(bouts.get(o));
        if (choisis.isEmpty()) choisis.addAll(bouts);
        final int src = source; final double bpm = bpm();
        Piste ref = src >= 0 ? a.moteur.table.platines[src].piste : a.moteur.table.meneuse() == null ? null : a.moteur.table.meneuse().piste;
        if (src >= 0 && (ref == null || ref.bpm <= 0)) { a.message(L.t("Il faut un morceau avec un tempo connu sur cette platine.")); return; }
        travail = L.t("L'IA prépare la mélodie…");
        a.moteur.ia.execute(() -> {
            try {
                int[] mel;
                int ton = ref != null && ref.tonaliteCamelot > 0 ? Tonalite.tonique(ref.tonaliteCamelot, ref.mineur) : 9; boolean mineur = ref == null || ref.mineur;
                if (src >= 0) {
                    mel = Remake.meilleurPassage(Melodie.jetons(ref.mono(), Piste.FE, ref.bpm, ref.premierTemps), 64);
                    if (!Melodie.utile(mel)) { a.surUi(() -> a.message(L.t("Pas de mélodie claire sur ce morceau : l'IA en invente une dans sa tonalité."))); mel = null; }
                } else mel = null;
                if (mel == null) mel = a.moteur.melodie.inventer(null, 64, 0.9, ton, mineur, System.nanoTime());
                travail = L.t("La voix chante…");
                final double tempo = src >= 0 ? ref.bpm : bpm;
                Piste p = Chanteur.chanter(v.pcm, choisis, mel, tempo, L.t("Voix chantée") + " · " + v.titre);
                chant = p;
                a.surUi(() -> a.message(L.t("La voix a chanté ! Écoute le résultat.")));
            } catch (Throwable t) {
                a.moteur.journal.panne(L.t("Voix"), L.t("Le chant a échoué :") + " " + t);
                a.surUi(() -> a.message(L.t("Le chant a échoué (voir le journal des incidents).")));
            } finally { travail = ""; }
        });
    }

    private void surPlatine(Piste r) {
        String[] n = new String[4];
        for (int i = 0; i < 4; i++) n[i] = L.t("Platine") + " " + (i + 1) + (a.moteur.table.platines[i].lecture ? " (" + L.t("joue") + ")" : "");
        a.choisir(L.t("Charger sur…"), n, i -> {
            Platine pl = a.moteur.table.platines[i];
            if (pl.lecture) { a.message(L.t("Mets la platine en pause avant de changer de morceau.")); return; }
            pl.piste = r; pl.sauter(0); pl.repere = 0; pl.pointEntree = -1; pl.pointSortie = -1; pl.boucle = false;
            a.message(L.t("Chargé : lance la platine pour écouter."));
        });
    }

    private void surPad(Piste r) {
        var lp = a.moteur.table.launchpad; String[] n = new String[lp.sons.length];
        for (int i = 0; i < n.length; i++) n[i] = L.t("Pad") + " " + (i + 1) + (lp.noms[i] == null ? "" : " — " + lp.noms[i]);
        a.choisir(L.t("Mettre sur le pad…"), n, i -> { lp.sons[i] = r; lp.noms[i] = r.titre.length() > 18 ? r.titre.substring(0, 18) : r.titre; a.message(L.t("Posé sur le pad.")); });
    }

    private void wav(Piste m, String base) {
        String nom = base + "-" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.FRANCE).format(new java.util.Date()) + ".wav";
        a.creerFichier(nom, "audio/wav", u -> {
            try {
                byte[] w = new byte[44 + m.pcm.length * 2];
                System.arraycopy(Enregistreur.entete(m.pcm.length * 2L), 0, w, 0, 44);
                java.nio.ByteBuffer.wrap(w, 44, m.pcm.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(m.pcm);
                a.ecrireUri(u, w); a.message(L.t("Enregistré en WAV."));
            } catch (java.io.IOException e) { a.message(e.getMessage()); }
        });
    }

    private void maj() {
        bCalage.texte(L.t(CALAGES[calage]));
        bSource.texte(source < 0 ? L.t("Mélodie : l'IA invente") : L.t("Mélodie : platine") + " " + (source + 1));
    }

    @Override public View vue() { maj(); return vue; }

    @Override public void rafraichir() {
        String t = travail; boolean occupe = !t.isEmpty();
        Piste v = voix;
        String e = occupe ? t : v == null ? L.t("Aucune voix choisie.") : String.format(L.t("%s · %d bouts"), v.titre, bouts.size());
        if (!occupe && !e.contentEquals(etat.getText()) && !etat.getText().toString().startsWith(L.t("Bout"))) etat.setText(e);
        if (occupe) etat.setText(t);
        chanter.texte(occupe ? "⏳ " + t : "🎤 ▶ " + L.t("CHANTER"));
        chanter.allume(occupe);
        Piste ch = chant;
        String ec = ch == null ? L.t("Pas encore de chant.") : String.format("%s · %d:%02d", ch.titre, (int) ch.secondes() / 60, (int) ch.secondes() % 60);
        if (!ec.contentEquals(etatChant.getText())) etatChant.setText(ec);
    }
}
