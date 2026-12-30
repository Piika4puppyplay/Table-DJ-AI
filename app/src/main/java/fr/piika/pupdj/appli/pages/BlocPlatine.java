package fr.piika.pupdj.appli.pages;

import android.view.MotionEvent;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;

/** L'affichage et les commandes d'UNE platine. */
final class BlocPlatine {
    final LinearLayout vue; private final Platine pl; private final MainActivity a; private final int n, coul;
    private final TextView entete; private final VueOnde onde;
    private final BoutonNeon lecture, cote, boucle; private final BoutonNeon[] moments = new BoutonNeon[4];
    private Curseur tempo; private final Curseur volume; private final Potard graves, mediums, aigus, filtre;

    BlocPlatine(MainActivity a, int n) {
        this.a = a; this.n = n; pl = a.moteur.table.platines[n]; coul = Neon.PLATINES[n];
        vue = Outils.panneau(a, coul);
        entete = Outils.texte(a, "", coul, 12); entete.setSingleLine(true);
        entete.setOnClickListener(v -> a.ouvrirFichier(MainActivity.TYPES_AUDIO, u -> a.chargerSurPlatine(n, u, 0, 0, 0)));
        vue.addView(entete);
        onde = new VueOnde(a, pl, coul); vue.addView(onde, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 70)));

        LinearLayout b = Outils.ligne(a);
        lecture = new BoutonNeon(a, "▶", coul).action(() -> { if (pl.piste != null) pl.lecture = !pl.lecture; });
        BoutonNeon cue = new BoutonNeon(a, "CUE", coul).action(() -> {
            if (pl.piste == null) return;
            if (pl.lecture) { pl.lecture = false; pl.sauter(pl.repere); } else pl.repere = pl.piste.caleSurTemps(pl.position());
        }).actionLongue(() -> { pl.sauter(pl.repere); pl.lecture = true; });
        BoutonNeon sync = new BoutonNeon(a, "SYNC", coul).action(() -> {
            Platine m = a.moteur.table.meneuse(); if (m == pl || m == null) { m = null; for (Platine o : a.moteur.table.platines) if (o != pl && o.piste != null && o.piste.bpm > 0) { m = o; break; } }
            if (m == null || !a.moteur.table.synchroniser(pl, m)) a.message(L.t("Rien sur quoi se caler (il faut une autre platine avec un tempo connu)."));
            else this.tempo.valeur((pl.tempo - 1) * 100);
        });
        BoutonNeon entree = new BoutonNeon(a, "IN", Neon.VERT).action(() -> { if (pl.piste != null) pl.pointEntree = pl.piste.caleSurTemps(pl.position()); })
                .actionLongue(() -> pl.pointEntree = -1);
        BoutonNeon sortie = new BoutonNeon(a, "OUT", Neon.ROSE).action(() -> { if (pl.piste != null) pl.pointSortie = pl.piste.caleSurTemps(pl.position()); })
                .actionLongue(() -> pl.pointSortie = -1);
        // Boucle 4 temps en un toucher ; appui long = sortir de la boucle (le morceau continue d'où il est).
        boucle = new BoutonNeon(a, "⟲4", Neon.JAUNE).action(() -> {
            if (pl.boucle) { pl.boucle = false; return; }
            if (!fr.piika.pupdj.coeur.platine.Boucleur.boucle(pl, 4)) a.message(L.t("Boucle impossible : tempo encore inconnu."));
        });
        cote = new BoutonNeon(a, "A", coul).action(() -> pl.cote = pl.cote == Platine.Cote.A ? Platine.Cote.B : pl.cote == Platine.Cote.B ? Platine.Cote.AUCUN : Platine.Cote.A);
        BoutonNeon moins = poussee("◀", -0.04), plus = poussee("▶▶", 0.04);
        boolean simple = fr.piika.pupdj.appli.Session.vueSimple(a);
        b.addView(lecture); b.addView(cue); b.addView(sync);
        if (!simple) { b.addView(entree); b.addView(sortie); b.addView(cote); b.addView(moins); b.addView(plus); }
        HorizontalScrollView hb = new HorizontalScrollView(a); hb.addView(b); vue.addView(hb);
        if (!simple) {
            // Gestes de DJ : fondus en plein morceau, coups de platine, rolls (tenir appuyé), moments clés.
            LinearLayout g = Outils.ligne(a);
            g.addView(new BoutonNeon(a, L.t("Fondu") + " ↗", coul).action(() -> {
                var t = a.moteur.table; if (pl.piste == null || pl.lecture) return;
                t.automate.fonduEntree(t, pl, t.horloge, t.fonduEntree, pl.position(), false);
            }));
            g.addView(new BoutonNeon(a, L.t("Fondu") + " ↘", coul).action(() -> {
                var t = a.moteur.table; if (pl.piste == null || !pl.lecture) return;
                t.automate.fonduSortie(pl, t.horloge, t.fonduSortie, false);
            }));
            g.addView(new BoutonNeon(a, "BRAKE", Neon.ROUGE).action(() -> pl.coup(Platine.Coup.FREIN)));
            g.addView(new BoutonNeon(a, "SPINBACK", Neon.ROUGE).action(() -> pl.coup(Platine.Coup.RETOUR)));
            g.addView(tenu("ROLL ¼", () -> pl.rollTemps = 0.25, () -> pl.rollTemps = 0));
            g.addView(tenu("ROLL ½", () -> pl.rollTemps = 0.5, () -> pl.rollTemps = 0));
            HorizontalScrollView hg = new HorizontalScrollView(a); hg.addView(g); vue.addView(hg);
            // Boucle A-B chirurgicale : A et B calés sur la grille, longueur musicale, jointure sans claquement.
            LinearLayout bl = Outils.ligne(a);
            pointA = new BoutonNeon(a, "A", Neon.JAUNE).action(() -> { if (pl.piste != null) fr.piika.pupdj.coeur.platine.Boucleur.poserA(pl); });
            pointB = new BoutonNeon(a, "B", Neon.JAUNE).action(() -> {
                if (pl.boucleDebut < 0 || pl.boucle) { a.message(L.t("Pose d'abord le point A, puis B quand la boucle doit finir.")); return; }
                if (!fr.piika.pupdj.coeur.platine.Boucleur.poserB(pl)) a.message(L.t("B doit venir après A."));
            });
            bl.addView(pointA); bl.addView(pointB); bl.addView(boucle);
            bl.addView(new BoutonNeon(a, "½", Neon.JAUNE).action(() -> fr.piika.pupdj.coeur.platine.Boucleur.changer(pl, 0.5)));
            bl.addView(new BoutonNeon(a, "×2", Neon.JAUNE).action(() -> fr.piika.pupdj.coeur.platine.Boucleur.changer(pl, 2)));
            bl.addView(new BoutonNeon(a, "◀⟲", Neon.JAUNE).action(() -> fr.piika.pupdj.coeur.platine.Boucleur.deplacer(pl, -Math.max(1, fr.piika.pupdj.coeur.platine.Boucleur.longueur(pl)))));
            bl.addView(new BoutonNeon(a, "⟲▶", Neon.JAUNE).action(() -> fr.piika.pupdj.coeur.platine.Boucleur.deplacer(pl, Math.max(1, fr.piika.pupdj.coeur.platine.Boucleur.longueur(pl)))));
            bl.addView(new BoutonNeon(a, "SORTIR", Neon.GRIS).action(() -> { pl.boucle = false; a.moteur.table.gestes.relacher(pl); }));
            // Rappel : rembobine et relance depuis le moment ♥ choisi (par défaut la montée, sinon le début), pile sur la mesure.
            bl.addView(new BoutonNeon(a, "↺ " + L.t("RAPPEL"), Neon.ROUGE).action(() -> {
                Piste p = pl.piste; if (p == null || !pl.lecture) { a.message(L.t("Le rappel se fait pendant que le morceau joue.")); return; }
                double vers = pl.moments[2] >= 0 ? pl.moments[2] : pl.moments[0] >= 0 ? pl.moments[0] : p.premierTemps;
                if (!pl.rappel(vers)) a.message(L.t("Rappel impossible : tempo encore inconnu."));
            }).actionLongue(() -> a.choisir(L.t("Rappel : repartir depuis…"), nomsMoments(), k -> {
                Piste p = pl.piste; if (p == null || !pl.lecture) return;
                double vers = pl.moments[k] >= 0 ? pl.moments[k] : p.premierTemps;
                if (!pl.rappel(vers)) a.message(L.t("Rappel impossible : tempo encore inconnu."));
            })));
            HorizontalScrollView hbl = new HorizontalScrollView(a); hbl.addView(bl); vue.addView(hbl);
            LinearLayout mc = Outils.ligne(a);
            for (int i = 0; i < 4; i++) {
                final int k = i;
                moments[i] = new BoutonNeon(a, "♥" + (i + 1), Neon.JAUNE).action(() -> {
                    if (pl.piste == null) return;
                    if (pl.moments[k] < 0) pl.moments[k] = pl.piste.caleSurTemps(pl.position());
                    else { pl.sauter(pl.moments[k]); }
                }).actionLongue(() -> pl.moments[k] = -1);
                mc.addView(moments[i], Outils.poids(1));
            }
            vue.addView(mc);
        }

        tempo = new Curseur(a, L.t("Tempo %"), false, -pl.plageTempo * 100, pl.plageTempo * 100, 0, coul).format("%+.2f")
                .ecouteur(v -> { pl.tempo = 1 + v / 100.0; });
        tempo.valeur((pl.tempo - 1) * 100);
        vue.addView(tempo, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 40)));

        LinearLayout k = Outils.ligne(a);
        volume = new Curseur(a, L.t("Vol"), true, 0, 1, 0.85, coul).ecouteur(v -> pl.volume = v); volume.valeur(pl.volume);
        graves = new Potard(a, L.t("Graves"), -26, 6, 0, coul).ecouteur(v -> pl.eq.gravesDb = v); graves.valeur(pl.eq.gravesDb);
        mediums = new Potard(a, L.t("Médiums"), -26, 6, 0, coul).ecouteur(v -> pl.eq.mediumsDb = v); mediums.valeur(pl.eq.mediumsDb);
        aigus = new Potard(a, L.t("Aigus"), -26, 6, 0, coul).ecouteur(v -> pl.eq.aigusDb = v); aigus.valeur(pl.eq.aigusDb);
        filtre = new Potard(a, L.t("Filtre"), -1, 1, 0, coul).format("%+.2f").ecouteur(v -> pl.filtre.valeur = v); filtre.valeur(pl.filtre.valeur);
        k.addView(volume, new LinearLayout.LayoutParams(Neon.dpi(a, 44), Neon.dpi(a, 96)));
        // Vue simple : volume + filtre seulement ; tout le reste reste réglable en vue complète.
        for (Potard p : simple ? new Potard[]{filtre} : new Potard[]{graves, mediums, aigus, filtre}) k.addView(p, Outils.poids(1));
        vue.addView(k);
        if (!simple) {
            // Gain (jusqu'à +12 dB, le limiteur protège la sortie) et tonalité (voix, mélodie) sans changer la vitesse.
            LinearLayout k2 = Outils.ligne(a);
            Potard gain = new Potard(a, L.t("Gain"), -24, 12, 0, coul).format("%+.0f dB").ecouteur(v -> pl.gain = Math.pow(10, v / 20));
            gain.valeur(20 * Math.log10(Math.max(0.063, pl.gain)));
            Potard ton = new Potard(a, L.t("Ton ½t"), -12, 12, 0, coul).format("%+.0f").ecouteur(v -> pl.tonaliteDemiTons = Math.round(v));
            ton.valeur(pl.tonaliteDemiTons);
            k2.addView(gain, Outils.poids(1)); k2.addView(ton, Outils.poids(1));
            verrou = new BoutonNeon(a, "", coul).action(() -> pl.verrouTonalite = !pl.verrouTonalite);
            k2.addView(verrou);
            vue.addView(k2);
        }
    }

    private BoutonNeon pointA, pointB, verrou;
    private String[] nomsMoments() {
        String[] n = new String[4];
        for (int i = 0; i < 4; i++) n[i] = "♥" + (i + 1) + " " + L.t(fr.piika.pupdj.coeur.analyse.Moments.NOMS[i]) + (pl.moments[i] < 0 ? " (" + L.t("vide : début du morceau") + ")" : "");
        return n;
    }

    /** Bouton actif seulement tant qu'on le tient (roll). */
    private BoutonNeon tenu(String t, Runnable appui, Runnable relache) {
        return new BoutonNeon(a, t, Neon.VIOLET) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { getParent().requestDisallowInterceptTouchEvent(true); appui.run(); allume(true); }
                else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) { relache.run(); allume(false); }
                return true;
            }
        };
    }

    private BoutonNeon poussee(String t, double v) {
        BoutonNeon b = new BoutonNeon(a, t, coul) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { pl.poussee = v; allume(true); }
                else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) { pl.poussee = 0; allume(false); }
                return true;
            }
        };
        b.setContentDescription(L.t("Rattraper le calage"));
        return b;
    }

    private Piste dernierePiste; private boolean momentsCherches;
    void rafraichir() {
        Piste p = pl.piste;
        if (p != dernierePiste) { dernierePiste = p; momentsCherches = false; java.util.Arrays.fill(pl.moments, -1); } // nouveau morceau = moments clés vides
        // Moments clés trouvés seuls (Début, Break, Montée, Drop), dès que le tempo est connu.
        if (p != null && p.bpm > 0 && !momentsCherches && fr.piika.pupdj.appli.Session.momentsAuto(a)) {
            momentsCherches = true; final Piste q = p;
            a.moteur.travail.execute(() -> {
                double[] m = fr.piika.pupdj.coeur.analyse.Moments.trouver(q);
                a.surUi(() -> { if (pl.piste == q) for (int i = 0; i < 4; i++) if (pl.moments[i] < 0) pl.moments[i] = m[i]; });
            });
        }
        String ch = a.moteur.etatChargement[n];
        String t;
        if (ch != null) t = (n + 1) + " · " + ch;
        else if (p == null) t = (n + 1) + " · " + L.t("vide — touche ici pour charger un morceau");
        else {
            double s = pl.position() / Piste.FE, reste = p.secondes() - s;
            t = String.format("%d · %s · %s · %s · -%d:%02d", n + 1, p.bpm > 0 ? String.format("%.1f BPM", pl.bpmJoue()) : "? BPM",
                    p.tonalite.isEmpty() ? "?" : p.tonalite.split(" ")[0], p.titre, (int) reste / 60, (int) reste % 60);
        }
        if (!t.contentEquals(entete.getText())) entete.setText(t);
        onde.invalidate();
        lecture.texte(pl.lecture ? "❚❚" : "▶"); lecture.allume(pl.lecture);
        cote.texte(pl.cote == Platine.Cote.AUCUN ? "–" : pl.cote.name());
        boucle.allume(pl.boucle);
        for (int i = 0; i < 4; i++) if (moments[i] != null) {
            moments[i].allume(pl.moments[i] >= 0);
            String nom = "♥" + (i + 1) + (pl.moments[i] >= 0 && fr.piika.pupdj.appli.Session.momentsAuto(a) ? " " + L.t(fr.piika.pupdj.coeur.analyse.Moments.NOMS[i]) : "");
            moments[i].texte(nom);
        }
        if (pointA != null) {
            pointA.allume(pl.boucleDebut >= 0 && !pl.boucle); pointB.allume(pl.boucle);
            double lg = fr.piika.pupdj.coeur.platine.Boucleur.longueur(pl);
            boucle.texte(pl.boucle && lg > 0 ? "⟲" + (lg >= 1 ? String.valueOf((int) Math.round(lg)) : lg >= 0.5 ? "½" : lg >= 0.25 ? "¼" : "⅛") : "⟲4");
            verrou.texte(pl.verrouTonalite ? "🔒 " + L.t("ton gardé") : "🔓 " + L.t("ton libre")); verrou.allume(pl.verrouTonalite);
        }
    }
}
