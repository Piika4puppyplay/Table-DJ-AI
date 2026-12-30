package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.analyse.Midi;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.ia.Compositeur;
import fr.piika.pupdj.coeur.ia.RenduMorceau;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Enregistreur;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.io.IOException;

/**
 * LABO (expérimental, se coupe dans les Réglages) : l'IA compose son propre
 * morceau à partir d'un morceau chargé sur une platine. Elle en garde le tempo,
 * la tonalité et la mélodie, puis écrit et joue tout elle-même.
 */
public final class PageLabo implements Page {
    private final MainActivity a; private final View vue;
    private final TextView etat, plan;
    private final BoutonNeon bSource, bGenre, bLongueur, composer;
    private int source = 0, longueur = 1; private Compositeur.Genre genre = Compositeur.Genre.TECHNO; private double audace = 0.5;
    private volatile String travail = ""; private volatile double avance;
    private volatile Compositeur.Partition partition; private volatile Piste morceau;
    private static final int[] MESURES = {64, 96, 128};

    public PageLabo(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        LinearLayout p = Outils.panneau(a, Neon.JAUNE);
        p.addView(Outils.titre(a, "🧪 " + L.t("LABO — L'IA COMPOSE"), Neon.JAUNE));
        p.addView(Outils.texte(a, L.t("Mode expérimental. Choisis un morceau sur une platine : l'IA en garde le tempo, la tonalité et la mélodie, en fait son propre thème, trouve les accords, écrit la basse et la batterie, et arrange un vrai morceau (intro, montée, drop, pause, drop, outro). Tous les sons sont fabriqués par l'IA : rien de l'audio d'origine n'est copié."), Neon.GRIS, 11));
        LinearLayout l1 = Outils.ligne(a);
        bSource = new BoutonNeon(a, "", Neon.CYAN).action(() -> {
            String[] n = new String[4];
            for (int i = 0; i < 4; i++) { Piste x = a.moteur.table.platines[i].piste; n[i] = L.t("Platine") + " " + (i + 1) + (x == null ? " — " + L.t("vide") : " — " + x.titre); }
            a.choisir(L.t("Morceau d'origine"), n, i -> { source = i; maj(); });
        });
        bGenre = new BoutonNeon(a, "", Neon.ROSE).action(() -> a.choisir(L.t("Genre"),
                new String[]{L.t("Techno (basse sur les contretemps)"), L.t("Électro (basse qui roule)"), L.t("Mélodique (nappes au drop)")},
                i -> { genre = Compositeur.Genre.values()[i]; maj(); }));
        bLongueur = new BoutonNeon(a, "", Neon.VIOLET).action(() -> a.choisir(L.t("Longueur"),
                new String[]{"64 " + L.t("mesures"), "96 " + L.t("mesures"), "128 " + L.t("mesures")}, i -> { longueur = i; maj(); }));
        l1.addView(bSource); l1.addView(bGenre); l1.addView(bLongueur);
        HorizontalScrollView h1 = new HorizontalScrollView(a); h1.addView(l1); p.addView(h1);
        // bouton rotatif hors de la rangée qui défile (les deux gestes ne se gênent pas)
        LinearLayout l2 = Outils.ligne(a);
        Potard au = new Potard(a, L.t("Audace"), 0, 1, 0.5, Neon.JAUNE).format("%.2f").ecouteur(v -> audace = v);
        l2.addView(au, new LinearLayout.LayoutParams(Neon.dpi(a, 90), -2));
        l2.addView(Outils.texte(a, L.t("Audace : 0 = thème fidèle à la mélodie d'origine et rythmes sages ; 1 = l'IA s'éloigne et charge la batterie."), Neon.GRIS, 11), Outils.poids(1));
        p.addView(l2);
        composer = new BoutonNeon(a, "", Neon.JAUNE).action(this::composer);
        p.addView(composer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 58)));
        etat = Outils.texte(a, "", Neon.TEXTE, 12); p.addView(etat);
        plan = Outils.texte(a, "", Neon.CYAN, 11); p.addView(plan);
        LinearLayout l3 = Outils.ligne(a);
        l3.addView(new BoutonNeon(a, "▶ " + L.t("Charger sur une platine"), Neon.VERT).action(this::charger));
        l3.addView(new BoutonNeon(a, "💾 " + L.t("Enregistrer en WAV"), Neon.CYAN).action(this::enregistrer));
        l3.addView(new BoutonNeon(a, "🎹 " + L.t("Mélodie en MIDI"), Neon.VIOLET).action(this::midi));
        HorizontalScrollView h3 = new HorizontalScrollView(a); h3.addView(l3); p.addView(h3);
        c.addView(p);
        vue = Outils.defilant(a, c);
        maj();
    }

    private void maj() {
        Piste x = a.moteur.table.platines[source].piste;
        bSource.texte(L.t("Origine :") + " " + L.t("platine") + " " + (source + 1) + (x == null ? " (" + L.t("vide") + ")" : ""));
        bGenre.texte(genre == Compositeur.Genre.TECHNO ? "Techno" : genre == Compositeur.Genre.ELECTRO ? L.t("Électro") : L.t("Mélodique"));
        bLongueur.texte(MESURES[longueur] + " " + L.t("mesures"));
    }

    private void composer() {
        if (!travail.isEmpty()) { a.message(L.t("L'IA travaille déjà, patiente.")); return; }
        Piste src = a.moteur.table.platines[source].piste;
        if (src == null) { a.message(L.t("Charge d'abord un morceau sur la platine d'origine.")); return; }
        if (src.bpm <= 0) { a.message(L.t("Tempo inconnu : impossible de caler la mélodie sur la grille.")); return; }
        final Compositeur.Genre g = genre; final int mesures = MESURES[longueur]; final double au = audace;
        travail = L.t("L'IA écoute le morceau…"); avance = 0;
        a.moteur.ia.execute(() -> {
            try {
                int[] j = Melodie.jetons(src.mono(), Piste.FE, src.bpm, src.premierTemps);
                int ton = src.tonaliteCamelot > 0 ? Tonalite.tonique(src.tonaliteCamelot, src.mineur) : -1;
                travail = Melodie.utile(j) ? L.t("L'IA compose à partir de la mélodie…") : L.t("Pas de mélodie claire : l'IA invente un thème dans la même tonalité…");
                Compositeur.Partition pa = Compositeur.composer(a.moteur.melodie, j, src.bpm, ton, src.mineur, g, mesures, au, System.nanoTime());
                travail = L.t("L'IA joue son morceau…");
                String titre = L.t("Labo IA") + " · " + String.format("%.0f BPM", pa.bpm) + " · " + L.t("d'après") + " " + src.titre;
                Piste m = RenduMorceau.rendre(pa, titre, f -> avance = f);
                m.tonaliteCamelot = src.tonaliteCamelot; m.mineur = src.mineur; m.tonalite = src.tonalite;
                partition = pa; morceau = m;
                a.surUi(() -> a.message(L.t("Morceau composé ! Charge-le sur une platine pour l'écouter.")));
            } catch (Throwable t) {
                a.moteur.journal.panne(L.t("Labo"), L.t("La composition a échoué :") + " " + t);
                a.surUi(() -> a.message(L.t("La composition a échoué (voir le journal des incidents).")));
            } finally { travail = ""; }
        });
    }

    private void charger() {
        Piste m = morceau;
        if (m == null) { a.message(L.t("Compose d'abord un morceau.")); return; }
        String[] n = new String[4];
        for (int i = 0; i < 4; i++) n[i] = L.t("Platine") + " " + (i + 1) + (a.moteur.table.platines[i].lecture ? " (" + L.t("joue") + ")" : "");
        a.choisir(L.t("Charger le morceau sur…"), n, i -> {
            Platine pl = a.moteur.table.platines[i];
            if (pl.lecture) { a.message(L.t("Mets la platine en pause avant de changer de morceau.")); return; }
            pl.piste = m; pl.sauter(0); pl.repere = 0; pl.pointEntree = -1; pl.pointSortie = -1; pl.boucle = false;
            a.message(L.t("Chargé : lance la platine pour écouter."));
        });
    }

    private void enregistrer() {
        Piste m = morceau;
        if (m == null) { a.message(L.t("Compose d'abord un morceau.")); return; }
        String nom = "labo-ia-" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.FRANCE).format(new java.util.Date()) + ".wav";
        a.creerFichier(nom, "audio/wav", u -> {
            try {
                byte[] wav = new byte[44 + m.pcm.length * 2];
                byte[] h = Enregistreur.entete(m.pcm.length * 2L); System.arraycopy(h, 0, wav, 0, 44);
                java.nio.ByteBuffer.wrap(wav, 44, m.pcm.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(m.pcm);
                a.ecrireUri(u, wav); a.message(L.t("Morceau enregistré en WAV."));
            } catch (IOException e) { a.message(e.getMessage()); }
        });
    }

    private void midi() {
        Compositeur.Partition pa = partition;
        if (pa == null) { a.message(L.t("Compose d'abord un morceau.")); return; }
        a.creerFichier("labo-ia-melodie.mid", "audio/midi", u -> { try { a.ecrireUri(u, Midi.ecrire(pa.lead, pa.bpm)); a.message(L.t("MIDI enregistré.")); } catch (IOException e) { a.message(e.getMessage()); } });
    }

    @Override public View vue() { maj(); return vue; }

    @Override public void rafraichir() {
        String t = travail; boolean occupe = !t.isEmpty();
        composer.texte(occupe ? "⏳ " + L.t("COMPOSITION…") + (avance > 0 ? String.format(" %d%%", (int) (avance * 100)) : "") : (morceau == null ? "🧪 ▶ " + L.t("COMPOSER") : "🧪 ▶ " + L.t("RECOMPOSER (nouvelle idée)")));
        composer.allume(occupe);
        Piste m = morceau; Compositeur.Partition pa = partition;
        String e = occupe ? t : m == null ? L.t("Aucun morceau composé pour l'instant.") : String.format("%s · %d:%02d", m.titre, (int) (m.trames / Piste.FE) / 60, (int) (m.trames / Piste.FE) % 60);
        if (!e.contentEquals(etat.getText())) etat.setText(e);
        String pl = pa == null ? "" : L.t("Plan :") + " " + pa.plan() + " · " + Tonalite.NOTES[pa.tonique] + (pa.mineur ? " " + L.t("mineur") : " " + L.t("majeur"));
        if (!pl.contentEquals(plan.getText())) plan.setText(pl);
    }
}
