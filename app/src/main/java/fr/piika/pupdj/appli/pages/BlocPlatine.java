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
        boucle = new BoutonNeon(a, "⟲4", Neon.JAUNE).action(() -> {
            Piste p = pl.piste; if (p == null || p.bpm <= 0) return;
            if (pl.boucle) { pl.boucle = false; return; }
            double d = p.caleSurTemps(pl.position()); if (d > pl.position()) d -= p.tramesParTemps();
            pl.boucleDebut = d; pl.boucleFin = d + 4 * p.tramesParTemps(); pl.boucle = true;
        });
        cote = new BoutonNeon(a, "A", coul).action(() -> pl.cote = pl.cote == Platine.Cote.A ? Platine.Cote.B : pl.cote == Platine.Cote.B ? Platine.Cote.AUCUN : Platine.Cote.A);
        BoutonNeon moins = poussee("◀", -0.04), plus = poussee("▶▶", 0.04);
        boolean simple = fr.piika.pupdj.appli.Session.vueSimple(a);
        b.addView(lecture); b.addView(cue); b.addView(sync);
        if (!simple) { b.addView(entree); b.addView(sortie); b.addView(boucle); b.addView(cote); b.addView(moins); b.addView(plus); }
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

    private Piste dernierePiste;
    void rafraichir() {
        Piste p = pl.piste;
        if (p != dernierePiste) { dernierePiste = p; java.util.Arrays.fill(pl.moments, -1); } // nouveau morceau = moments clés vides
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
        for (int i = 0; i < 4; i++) if (moments[i] != null) moments[i].allume(pl.moments[i] >= 0);
    }
}
