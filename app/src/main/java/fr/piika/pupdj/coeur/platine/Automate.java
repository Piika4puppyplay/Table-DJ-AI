package fr.piika.pupdj.coeur.platine;

import java.util.Iterator;
import java.util.function.DoubleConsumer;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Gestes de mix programmés sur l'horloge de la table (en temps) : fondus
 * d'entrée et de sortie en plein morceau, coupures et reprises sur le temps,
 * balayages de filtre, échange des graves. Exécutés par le fil audio, donc
 * toujours pile sur le temps.
 */
public final class Automate {
    public enum Param { VOLUME, GRAVES, FILTRE }

    static final class Geste {
        final Platine p; final Param param; volatile double debut; final double duree, de, a; final DoubleConsumer auDebut; final Runnable aLaFin;
        boolean commence;
        Geste(Platine p, Param pr, double d, double du, double de, double a, DoubleConsumer deb, Runnable fin) { this.p = p; param = pr; debut = d; duree = du; this.de = de; this.a = a; auDebut = deb; aLaFin = fin; }
    }

    private final ConcurrentLinkedQueue<Geste> gestes = new ConcurrentLinkedQueue<>();

    public boolean occupe(Platine p) { for (Geste g : gestes) if (g.p == p) return true; return false; }
    public boolean vide() { return gestes.isEmpty(); }
    public void annulerTout() { gestes.clear(); }
    /** Repousse tous les gestes pas encore finis de d temps (reprise après une pause). */
    public void decaler(double d) { if (d != 0 && !Double.isNaN(d)) for (Geste g : gestes) g.debut += d; }

    /** Rampe d'un réglage. auDebut (reçoit le retard en temps) / aLaFin peuvent être null. */
    public void rampe(Platine p, Param pr, double debut, double duree, double de, double a, DoubleConsumer auDebut, Runnable aLaFin) {
        gestes.add(new Geste(p, pr, debut, Math.max(0.001, duree), de, a, auDebut, aLaFin));
    }

    /** Fait entrer un morceau en fondu, à partir d'une position (un temps du morceau), au temps « debut » de la table. */
    public void fonduEntree(Table t, Platine p, double debut, double duree, double position, boolean sansGraves) {
        rampe(p, Param.VOLUME, debut, duree, 0, 1, retard -> {
            // le retard (moins d'un bloc audio) est rattrapé : le morceau entre pile en phase
            Piste ps = p.piste; double rattrape = ps == null ? 0 : retard * ps.tramesParTemps();
            p.cote = Platine.Cote.AUCUN; p.gainAuto = 0; p.sauter(position + rattrape); p.lecture = true;
            if (sansGraves) p.eq.gravesDb = -26;
        }, null);
    }

    /** Fait sortir un morceau en fondu (en plein milieu si on veut), puis l'arrête. Balayage de filtre en option. */
    public void fonduSortie(Platine p, double debut, double duree, boolean filtre) {
        if (filtre) rampe(p, Param.FILTRE, debut, duree, p.filtre.valeur, 0.75, null, () -> p.filtre.valeur = 0);
        rampe(p, Param.VOLUME, debut, duree, 1, 0, null, () -> { p.lecture = false; p.gainAuto = 1; p.eq.gravesDb = 0; });
    }

    /**
     * Coupure sur le temps pendant « temps » temps, puis reprise.
     * Seul à jouer : vraie pause puis reprise là où il s'était arrêté.
     * Avec d'autres morceaux : coupure du son, le morceau continue en silence et revient en phase.
     */
    public void coupure(Table t, Platine p, double debut, int temps) {
        final boolean[] pause = {false};
        rampe(p, Param.VOLUME, debut, temps, 1, 1, retard -> {
            boolean seul = true; for (Platine o : t.platines) if (o != p && o.lecture) seul = false;
            pause[0] = seul;
            if (seul) p.lecture = false; else p.gainAuto = 0;
        }, () -> { p.lecture = true; p.gainAuto = 1; });
    }

    /** Fil audio. */
    void avancer(double h) {
        for (Iterator<Geste> it = gestes.iterator(); it.hasNext(); ) {
            Geste g = it.next();
            if (h < g.debut) continue;
            if (!g.commence) { g.commence = true; if (g.auDebut != null) g.auDebut.accept(h - g.debut); }
            double x = Math.min(1, (h - g.debut) / g.duree), v = g.de + (g.a - g.de) * x;
            switch (g.param) {
                case VOLUME: if (g.de != g.a) g.p.gainAuto = v; break;
                case GRAVES: g.p.eq.gravesDb = v; break;
                default: g.p.filtre.valeur = v;
            }
            if (x >= 1) { it.remove(); if (g.aLaFin != null) g.aLaFin.run(); }
        }
    }
}
