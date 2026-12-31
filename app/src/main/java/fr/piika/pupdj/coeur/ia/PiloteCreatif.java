package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Structure;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.platine.*;
import java.util.*;

/**
 * Le côté créatif du pilote : à chaque début de mesure, il peut
 *  - SUPERPOSER un morceau compatible (même tonalité ou voisine, tempo proche),
 *    entré en fondu en plein milieu, sans ses graves (une seule basse à la fois),
 *    puis le ressortir en fondu avec un balayage de filtre ;
 *  - faire une COUPURE sur le temps (1, 2 ou 4 temps) puis reprendre.
 * Il ne le fait que si c'est pertinent (compatibilité harmonique et tempo) et
 * dans la limite des réglages (nombre de couches, audace).
 */
public final class PiloteCreatif {
    private long derniereMesure = Long.MIN_VALUE; private double prochaineCoupure, prochaineCouche, prochainGeste;
    public volatile String derniereAction = "";
    /** Ce que l'IA a appris de ses gestes (posé par l'appli ; null = a priori seulement). */
    public volatile MemoireGestes gestes = new MemoireGestes();

    /** Un geste joué seule (boucle, rouleau, rappel), à juger quand il est fini. */
    public static final class GesteJoue {
        public MemoireGestes.Geste geste; public Platine platine; public Piste piste; public double position, finHorloge, vers = -1, longueur; public double[] ancre;
    }
    public final java.util.concurrent.ConcurrentLinkedQueue<GesteJoue> aJuger = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final Map<Piste, double[]> moments = Collections.synchronizedMap(new WeakHashMap<>());
    private final Set<Piste> rappeles = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    /**
     * L'IA juge seule un geste fini : 0..1 (jointure des boucles, reprise du rappel).
     * NaN = pas encore jugeable.
     */
    public static double juger(GesteJoue g) {
        Piste p = g.piste; if (p == null || p.bpm <= 0) return 0;
        double tp = p.tramesParTemps();
        switch (g.geste) {
            case RAPPEL: {
                Platine pl = g.platine;
                boolean repris = pl.piste == p && pl.lecture && pl.coupEnCours() == Platine.Coup.AUCUN && pl.position() >= g.vers && pl.position() < g.vers + 24 * tp;
                return repris ? 0.9 : 0.1;
            }
            default: {
                if (g.ancre == null || g.ancre[0] < 0) return 0.2;  // la boucle n'a jamais été posée
                double q = 1; for (double l = g.longueur; l >= (g.geste == MemoireGestes.Geste.ROULEAU ? 0.5 : g.longueur); l /= 2)
                    q = Math.min(q, fr.piika.pupdj.coeur.platine.Boucleur.qualiteJointure(p, g.ancre[0], g.ancre[0] + l * tp));
                return q;
            }
        }
    }

    /** Moments clés d'un morceau, calculés une seule fois. */
    public double[] moments(Piste p) { return moments.computeIfAbsent(p, fr.piika.pupdj.coeur.analyse.Moments::trouver); }

    /** @param candidate platine libre où un morceau pour superposer est chargé (ou null) */
    public void decider(Table t, Platine principale, Platine candidate, ReglagesPilote r, Random h) {
        Piste pp = principale == null ? null : principale.piste;
        if (pp == null || !principale.lecture || pp.bpm <= 0) return;
        long mesure = (long) Math.floor(t.horloge / 4);
        if (mesure == derniereMesure) return;
        derniereMesure = mesure;
        int jouent = 0; for (Platine p : t.platines) if (p.lecture) jouent++;
        double resteTemps = (pp.trames - principale.position()) / pp.tramesParTemps();
        boolean enchainement = t.enchaineur.actif();

        // 1. Superposition
        if (r.superpositions && candidate != null && !candidate.lecture && candidate.piste != null && jouent < r.couchesEffectives()
                && !enchainement && resteTemps > 96 && t.horloge >= prochaineCouche && !t.automate.occupe(candidate)) {
            Piste pc = candidate.piste;
            int d = Tonalite.distanceCamelot(pp.tonaliteCamelot, pp.mineur, pc.tonaliteCamelot, pc.mineur);
            double rapport = principale.bpmJoue() / Math.max(1, pc.bpm); if (rapport > 1.5) rapport /= 2; else if (rapport < 0.67) rapport *= 2;
            boolean pertinent = pc.bpm > 0 && d <= 1 && Math.abs(rapport - 1) < 0.07;
            if (pertinent && h.nextDouble() < 0.12 + 0.35 * r.audaceEffective()) {
                double debut = Math.ceil(t.horloge / 16) * 16;               // sur un quart de phrase
                double pos = r.coupesEnPleinMorceau ? Structure.entreeMilieu(pc, h) : pc.premierTemps;
                if (pos < 0) pos = pc.premierTemps;
                candidate.tempo = rapport; candidate.poussee = 0;
                double duree = 32 + 32 * h.nextInt(2);                        // 32 ou 64 temps ensemble
                double fe = t.fonduEntree, fs = t.fonduSortie;
                // Avec 3 ou 4 platines permises, les couches s'empilent : la suivante peut entrer
                // pendant que la première joue encore (jusqu'à 4 sons ensemble).
                boolean empiler = r.couchesEffectives() >= 3 && jouent >= 1;
                if (empiler) duree += 32;
                t.automate.fonduEntree(t, candidate, debut, fe, pos, true);
                t.automate.fonduSortie(candidate, debut + fe + duree, fs, r.effetsAuto);
                prochaineCouche = empiler ? debut + fe + 16 + 16 * (1 - r.audaceEffective()) : debut + fe + duree + 16 + 32 * (1 - r.audaceEffective());
                derniereAction = "superposition de « " + pc.titre + " »";
                return;
            }
        }
        // 2. Coupure et reprise sur le temps
        if (r.pausesReprises && !enchainement && resteTemps > 48 && t.horloge >= prochaineCoupure
                && !t.automate.occupe(principale) && h.nextDouble() < 0.02 + 0.08 * r.audaceEffective()) {
            // juste avant une fin de phrase de 16 temps : effet « break » classique
            double finPhrase = Math.ceil((t.horloge + 1) / 16) * 16;
            int duree = h.nextDouble() < 0.5 ? 1 : (h.nextDouble() < 0.7 ? 2 : 4);
            t.automate.coupure(t, principale, finPhrase - duree, duree);
            prochaineCoupure = finPhrase + 64 + 64 * (1 - r.audaceEffective());
            derniereAction = "coupure de " + duree + " temps puis reprise";
            return;
        }
        if (enchainement || t.horloge < prochainGeste || t.gestes.occupe(principale) || t.automate.occupe(principale)) return;
        MemoireGestes mg = gestes;
        // 3. Rappel (rewind) : juste après le drop, on rembobine et on relance depuis la montée, pile sur la mesure.
        if (r.rappels && !rappeles.contains(pp) && resteTemps > 96) {
            double[] m = moments(pp); double tp = pp.tramesParTemps(), pos = principale.position();
            if (m[fr.piika.pupdj.coeur.analyse.Moments.DROP] > 0 && pos > m[3] + 16 * tp && pos < m[3] + 32 * tp) {
                rappeles.add(pp);
                if (h.nextDouble() < (0.2 + 0.4 * r.audaceEffective()) * mg.envie(MemoireGestes.Geste.RAPPEL)) {
                    double vers = m[2] > 0 ? m[2] : Math.max(pp.premierTemps, m[3] - 16 * tp);
                    if (principale.rappel(vers)) {
                        GesteJoue g = new GesteJoue(); g.geste = MemoireGestes.Geste.RAPPEL; g.platine = principale; g.piste = pp; g.position = pos; g.vers = vers; g.finHorloge = t.horloge + 8;
                        aJuger.add(g); prochainGeste = t.horloge + 128;
                        derniereAction = "rappel : je rembobine et je relance depuis la montée";
                        return;
                    }
                }
            }
        }
        // 4. Rouleau de boucles (4 → 2 → 1 → ½ temps) avant une fin de phrase de 32 temps.
        if (r.rouleaux && resteTemps > 64 && jouent <= 2 && h.nextDouble() < (0.015 + 0.05 * r.audaceEffective()) * mg.envie(MemoireGestes.Geste.ROULEAU)) {
            double fin = Math.ceil((t.horloge + 17) / 32) * 32, debut = fin - 16;
            double[] an = t.gestes.rouleau(principale, debut);
            GesteJoue g = new GesteJoue(); g.ancre = an; g.longueur = 4; g.geste = MemoireGestes.Geste.ROULEAU; g.platine = principale; g.piste = pp; g.position = principale.position(); g.finHorloge = fin + 1;
            aJuger.add(g); prochainGeste = fin + 96 + 64 * (1 - r.audaceEffective());
            derniereAction = "rouleau de boucles avant la fin de phrase";
        }
    }
}
