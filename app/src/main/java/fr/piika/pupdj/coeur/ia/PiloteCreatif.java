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
    private long derniereMesure = Long.MIN_VALUE; private double prochaineCoupure, prochaineCouche;
    public volatile String derniereAction = "";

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
            if (pertinent && h.nextDouble() < 0.12 + 0.35 * r.audace) {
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
                prochaineCouche = empiler ? debut + fe + 16 + 16 * (1 - r.audace) : debut + fe + duree + 16 + 32 * (1 - r.audace);
                derniereAction = "superposition de « " + pc.titre + " »";
                return;
            }
        }
        // 2. Coupure et reprise sur le temps
        if (r.pausesReprises && !enchainement && resteTemps > 48 && t.horloge >= prochaineCoupure
                && !t.automate.occupe(principale) && h.nextDouble() < 0.02 + 0.08 * r.audace) {
            // juste avant une fin de phrase de 16 temps : effet « break » classique
            double finPhrase = Math.ceil((t.horloge + 1) / 16) * 16;
            int duree = h.nextDouble() < 0.5 ? 1 : (h.nextDouble() < 0.7 ? 2 : 4);
            t.automate.coupure(t, principale, finPhrase - duree, duree);
            prochaineCoupure = finPhrase + 64 + 64 * (1 - r.audace);
            derniereAction = "coupure de " + duree + " temps puis reprise";
        }
    }
}
