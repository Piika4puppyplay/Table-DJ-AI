package fr.piika.pupdj.appli;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.ia.Corpus;
import fr.piika.pupdj.coeur.ia.ReseauMelodie;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.util.*;

/**
 * L'IA mélodie apprend toute seule pendant le mix : un morceau qui a joué
 * au moins 90 secondes, ou que tu as noté 👍 dans un enchaînement, est écouté
 * (en tâche de fond, priorité basse) et ses mélodies sont apprises.
 * Chaque morceau n'est appris qu'une fois. Un seul métier.
 */
public final class ApprentissageAuto {
    public static final int SECONDES_MIN = 90;
    public volatile boolean actif = true;
    public volatile String dernier = "";
    private final Moteur m;
    private final Set<String> appris = Collections.synchronizedSet(new HashSet<>());
    private final double[] ecoute = new double[4]; private final Piste[] suivie = new Piste[4];
    private final android.content.SharedPreferences pr;

    ApprentissageAuto(Moteur m, android.content.Context c) {
        this.m = m; pr = c.getSharedPreferences("apprentissage", android.content.Context.MODE_PRIVATE);
        appris.addAll(pr.getStringSet("appris", new HashSet<>()));
        actif = pr.getBoolean("actif", true);
        Thread t = new Thread(this::boucle, "apprentissage-auto"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
    }

    public void actif(boolean a) { actif = a; pr.edit().putBoolean("actif", a).apply(); }
    public int nombreAppris() { return appris.size(); }

    private void boucle() {
        while (true) {
            try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
            if (!actif) continue;
            for (int i = 0; i < 4; i++) {
                Platine p = m.table.platines[i]; Piste ps = p.piste;
                if (ps != suivie[i]) { suivie[i] = ps; ecoute[i] = 0; }
                if (ps != null && p.lecture && p.gainAuto > 0.1) ecoute[i] += 2;
                if (ps != null && ecoute[i] >= SECONDES_MIN) { ecoute[i] = -1e9; demander(ps); }
            }
        }
    }

    /** Apprendre ce morceau (s'il ne l'a pas déjà été). */
    public void demander(Piste p) {
        if (!actif || p == null || p.bpm <= 0 || p.source.startsWith("ia:") || appris.contains(p.source)) return;
        appris.add(p.source); pr.edit().putStringSet("appris", new HashSet<>(appris)).apply();
        m.ia.execute(() -> {
            Thread.currentThread().setPriority(Thread.MIN_PRIORITY);
            dernier = "⏳ " + p.titre;
            int[] j = Melodie.jetons(p.mono(), Piste.FE, p.bpm, p.premierTemps);
            List<int[]> l = Corpus.decouper(j);
            if (l.isEmpty()) { dernier = p.titre + " : pas de mélodie claire"; return; }
            ReseauMelodie r = m.melodie;
            r.apprendre(m.corpus.lot(l, Math.max(20, l.size() * 2), System.nanoTime()), 6, 0.02, System.nanoTime(), null);
            for (int[] s : l) m.corpus.ajouter(s);
            m.sauverIA();
            dernier = p.titre + " : " + l.size() + " phrase(s) apprise(s)";
            Thread.currentThread().setPriority(Thread.NORM_PRIORITY);
        });
    }
}
