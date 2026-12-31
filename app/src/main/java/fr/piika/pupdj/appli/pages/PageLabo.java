package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.analyse.Midi;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.compo.*;
import fr.piika.pupdj.coeur.ia.Compositeur;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Enregistreur;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.io.IOException;

/**
 * LABO (expérimental, se coupe dans les Réglages) : l'IA compositrice, à part de tes deux IA,
 * écrit un morceau dans un style (uptempo, hardcore, années 80/90/2000…), avec ses propres
 * sons ou ceux de tes assets, et des paroles si tu veux. Tes avis la font progresser.
 */
public final class PageLabo implements Page {
    private final MainActivity a; private final View vue;
    private final TextView etat, plan;
    private final BoutonNeon bStyle, bSource, bLongueur, bAssets, composer;
    private final PanneauAssets assets; private final PanneauParoles paroles; private final PanneauMashup mashup;
    private int source = -1, longueur = 1; private Style style = null; private double audace = 0.5; private boolean avecAssets = true;
    private volatile String travail = ""; private volatile double avance;
    private volatile Compositeur.Partition partition; private volatile Piste morceau; private volatile Style styleJoue;
    private static final int[] MESURES = {64, 96, 128};

    public PageLabo(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        LinearLayout p = Outils.panneau(a, Neon.JAUNE);
        p.addView(Outils.titre(a, "🧪 " + L.t("LABO — L'IA COMPOSE"), Neon.JAUNE));
        p.addView(Outils.texte(a, L.t("L'IA compositrice est à part de tes deux IA : elle a ses propres rythmes par style et sa propre mélodie. Choisis un style (ou laisse-la deviner d'après un morceau), une source d'idée si tu veux, et elle écrit un vrai morceau de DJ : intro, montée, drop, pause, drop, outro."), Neon.GRIS, 11));
        LinearLayout l1 = Outils.ligne(a);
        bStyle = new BoutonNeon(a, "", Neon.ROSE).action(() -> {
            Style[] st = Style.values(); String[] n = new String[st.length + 1]; n[0] = "🤖 " + L.t("L'IA devine (d'après la source)");
            for (int i = 0; i < st.length; i++) n[i + 1] = L.t(st[i].nom) + String.format(" · %.0f BPM", st[i].bpm);
            a.choisir(L.t("Style"), n, i -> { style = i == 0 ? null : st[i - 1]; maj(); });
        });
        bSource = new BoutonNeon(a, "", Neon.CYAN).action(() -> {
            String[] n = new String[5]; n[0] = L.t("Aucune : l'IA invente tout");
            for (int i = 0; i < 4; i++) { Piste x = a.moteur.table.platines[i].piste; n[i + 1] = L.t("Platine") + " " + (i + 1) + (x == null ? " — " + L.t("vide") : " — " + x.titre); }
            a.choisir(L.t("Idée de départ"), n, i -> { source = i - 1; maj(); });
        });
        bLongueur = new BoutonNeon(a, "", Neon.VIOLET).action(() -> a.choisir(L.t("Longueur"),
                new String[]{"64 " + L.t("mesures"), "96 " + L.t("mesures"), "128 " + L.t("mesures")}, i -> { longueur = i; maj(); }));
        bAssets = new BoutonNeon(a, "", Neon.VERT).action(() -> { avecAssets = !avecAssets; maj(); });
        l1.addView(bStyle); l1.addView(bSource); l1.addView(bLongueur); l1.addView(bAssets);
        HorizontalScrollView h1 = new HorizontalScrollView(a); h1.addView(l1); p.addView(h1);
        LinearLayout l2 = Outils.ligne(a);
        Potard au = new Potard(a, L.t("Audace"), 0, 1, 0.5, Neon.JAUNE).format("%.2f").ecouteur(v -> audace = v);
        l2.addView(au, new LinearLayout.LayoutParams(Neon.dpi(a, 90), -2));
        l2.addView(Outils.texte(a, L.t("Audace : 0 = fidèle au style et à la source ; 1 = l'IA s'éloigne et charge le rythme."), Neon.GRIS, 11), Outils.poids(1));
        p.addView(l2);
        composer = new BoutonNeon(a, "", Neon.JAUNE).action(this::composer);
        p.addView(composer, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 58)));
        etat = Outils.texte(a, "", Neon.TEXTE, 12); p.addView(etat);
        plan = Outils.texte(a, "", Neon.CYAN, 11); p.addView(plan);
        LinearLayout l3 = Outils.ligne(a);
        l3.addView(new BoutonNeon(a, "😍 " + L.t("J'aime"), Neon.VERT).action(() -> avis(true)));
        l3.addView(new BoutonNeon(a, "👎 " + L.t("Bof"), Neon.ROUGE).action(() -> avis(false)));
        l3.addView(new BoutonNeon(a, "▶ " + L.t("Charger sur une platine"), Neon.VERT).action(this::charger));
        l3.addView(new BoutonNeon(a, "💾 " + L.t("Enregistrer en WAV"), Neon.CYAN).action(this::enregistrer));
        l3.addView(new BoutonNeon(a, "🎹 " + L.t("Mélodie en MIDI"), Neon.VIOLET).action(this::midi));
        HorizontalScrollView h3 = new HorizontalScrollView(a); h3.addView(l3); p.addView(h3);
        LinearLayout l4 = Outils.ligne(a);
        l4.addView(new BoutonNeon(a, L.t("Exporter la compositrice (ONNX)"), Neon.VIOLET).action(() -> a.creerFichier("compositrice-ia.onnx", "application/octet-stream", u -> {
            try { a.ecrireUri(u, a.moteur.compositrice.versOnnx()); a.message(L.t("IA compositrice exportée au format ONNX.")); } catch (IOException e) { a.message(e.getMessage()); } })));
        l4.addView(new BoutonNeon(a, L.t("Importer une compositrice"), Neon.VIOLET).action(() -> a.ouvrirFichier(new String[]{"*/*"}, u -> {
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) {
                a.moteur.compositrice = CompositriceIA.depuisOnnx(fr.piika.pupdj.appli.Moteur.lireTout(in, 8 << 20), a.moteur.compositrice.melodie);
                a.moteur.sauverCompositrice(); a.message(L.t("IA compositrice importée."));
            } catch (Exception e) { a.message(L.t("Import refusé :") + " " + e.getMessage()); } })));
        HorizontalScrollView h4 = new HorizontalScrollView(a); h4.addView(l4); p.addView(h4);
        c.addView(p);
        paroles = new PanneauParoles(a); c.addView(paroles.vue);
        assets = new PanneauAssets(a); c.addView(assets.vue);
        mashup = new PanneauMashup(a, p2 -> { morceau = p2; partition = null; styleJoue = null; });
        c.addView(mashup.vue);
        vue = Outils.defilant(a, c);
        maj();
    }

    private void maj() {
        Piste x = source >= 0 ? a.moteur.table.platines[source].piste : null;
        bStyle.texte(L.t("Style :") + " " + (style == null ? L.t("l'IA devine") : L.t(style.nom)));
        bSource.texte(source < 0 ? L.t("Idée : aucune") : L.t("Idée : platine") + " " + (source + 1) + (x == null ? " (" + L.t("vide") + ")" : ""));
        bLongueur.texte(MESURES[longueur] + " " + L.t("mesures"));
        bAssets.texte(avecAssets ? "📦 " + L.t("avec mes assets") : "🤖 " + L.t("sons de l'IA seulement")); bAssets.allume(avecAssets);
    }

    private void composer() {
        if (!travail.isEmpty()) { a.message(L.t("L'IA travaille déjà, patiente.")); return; }
        Piste src = source >= 0 ? a.moteur.table.platines[source].piste : null;
        if (source >= 0 && src == null) { a.message(L.t("Cette platine est vide : choisis une autre idée de départ, ou aucune.")); return; }
        final Style choisi = style; final int mesures = MESURES[longueur]; final double au = audace; final boolean av = avecAssets;
        final short[] voix = paroles.voix; final double finesse = paroles.finesse();
        travail = L.t("L'IA réfléchit…"); avance = 0;
        a.moteur.ia.execute(() -> {
            try {
                CompositriceIA ia = a.moteur.compositrice;
                int[] j = null; int ton = -1; boolean mineur = true; double bpmSrc = 0;
                if (src != null) {
                    if (src.bpm > 0) { travail = L.t("L'IA écoute le morceau…"); j = Melodie.jetons(src.mono(), Piste.FE, src.bpm, src.premierTemps); bpmSrc = src.bpm; }
                    if (src.tonaliteCamelot > 0) { ton = Tonalite.tonique(src.tonaliteCamelot, src.mineur); mineur = src.mineur; }
                }
                Style st = choisi != null ? choisi : Style.deviner(bpmSrc, false);
                travail = L.t("L'IA compose en") + " " + L.t(st.nom) + "…";
                long graine = System.nanoTime();
                Compositeur.Partition pa = Compositrice.composer(ia, st, j, bpmSrc, ton, mineur, mesures, au, graine);
                Kit kit = av ? Kit.choisir(a.moteur.assets.liste(), st, pa.bpm, new java.util.Random(graine)) : new Kit();
                travail = L.t("L'IA joue son morceau…");
                String titre = L.t("Labo IA") + " · " + L.t(st.nom) + " · " + String.format("%.0f BPM", pa.bpm) + (src != null ? " · " + L.t("d'après") + " " + src.titre : "");
                Piste m = RenduStyle.rendre(pa, st, kit, titre, f -> avance = f);
                if (voix != null) {
                    travail = L.t("La voix chante les paroles…");
                    Piste avecVoix = Paroles.chanter(m, pa, voix, finesse);
                    if (avecVoix != null) m = avecVoix; else a.surUi(() -> a.message(L.t("Aucune syllabe trouvée dans la voix : morceau gardé instrumental.")));
                }
                if (src != null) { m.tonaliteCamelot = src.tonaliteCamelot; m.mineur = src.mineur; m.tonalite = src.tonalite; }
                partition = pa; morceau = m; styleJoue = st;
                final String sons = kit.utilises.isEmpty() ? L.t("tous les sons fabriqués par l'IA") : kit.utilises.size() + " " + L.t("son(s) de tes assets");
                a.surUi(() -> a.message(L.t("Morceau composé") + " (" + sons + ") !"));
            } catch (Throwable t) {
                a.moteur.journal.panne(L.t("Labo"), L.t("La composition a échoué :") + " " + t);
                a.surUi(() -> a.message(L.t("La composition a échoué (voir le journal des incidents).")));
            } finally { travail = ""; }
        });
    }

    private void avis(boolean kiffe) {
        Style s = styleJoue; if (s == null) { a.message(L.t("Compose d'abord un morceau.")); return; }
        a.moteur.compositrice.avis(s, kiffe); a.moteur.sauverCompositrice();
        a.message(kiffe ? L.t("Merci ! La compositrice garde ces idées pour ce style.") : L.t("Noté : la compositrice s'éloigne de ces rythmes (les temps forts restent)."));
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
        assets.rafraichir(); mashup.maj();
        if (a.moteur.micro.enregistre()) paroles.maj();
    }
}
