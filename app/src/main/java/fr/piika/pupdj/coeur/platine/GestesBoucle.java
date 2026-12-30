package fr.piika.pupdj.coeur.platine;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Boucles programmées sur l'horloge de la table (en temps), jouées par le fil audio :
 *  - ROULEAU : la boucle se resserre 4 → 2 → 1 → ½ temps sur 16 temps, puis relâche
 *    sur le premier temps (montée classique de DJ) ;
 *  - MAINTIEN : boucle de secours sur les dernières mesures jouées, tenue jusqu'à ce
 *    qu'on la relâche (le morceau ne se termine jamais dans le vide).
 * Chaque boucle passe par le Boucleur (points chirurgicaux, jointure sans claquement).
 */
public final class GestesBoucle {
    public enum Genre { ROULEAU, MAINTIEN }
    private static final class Etape {
        final Platine p; volatile double debut; final double longueur; final double[] ancre; final boolean derriere;
        Etape(Platine p, double debut, double longueur, double[] ancre, boolean derriere) { this.p = p; this.debut = debut; this.longueur = longueur; this.ancre = ancre; this.derriere = derriere; }
    }
    private final CopyOnWriteArrayList<Etape> etapes = new CopyOnWriteArrayList<>();
    /** Platines tenues par une boucle de secours. */
    private final CopyOnWriteArrayList<Platine> tenues = new CopyOnWriteArrayList<>();

    /** Rouleau de boucles à partir de « debut » (de préférence un premier temps de mesure), fini 16 temps plus tard. */
    /** @return la case où sera noté le début de la boucle (en trames), pour juger la jointure ensuite */
    public double[] rouleau(Platine p, double debut) {
        double[] a = {-1};
        etapes.add(new Etape(p, debut, 4, a, false));
        etapes.add(new Etape(p, debut + 8, 2, a, false));
        etapes.add(new Etape(p, debut + 12, 1, a, false));
        etapes.add(new Etape(p, debut + 14, 0.5, a, false));
        etapes.add(new Etape(p, debut + 16, 0, a, false));
        return a;
    }

    /** Boucle de secours : les « temps » derniers temps joués, en boucle, à partir de « debut ». */
    public double[] maintenir(Platine p, double debut, double temps) {
        double[] a = {-1};
        etapes.add(new Etape(p, debut, temps, a, true));
        tenues.addIfAbsent(p);
        return a;
    }

    /** Relâche la boucle de la platine (tout de suite) et oublie ses étapes en attente. */
    public void relacher(Platine p) { etapes.removeIf(e -> e.p == p); tenues.remove(p); p.boucle = false; }
    public void annulerTout() { for (Platine p : tenues) p.boucle = false; for (Etape e : etapes) e.p.boucle = false; etapes.clear(); tenues.clear(); }
    public boolean occupe(Platine p) { for (Etape e : etapes) if (e.p == p) return true; return tenues.contains(p); }
    public boolean tenue(Platine p) { return tenues.contains(p); }
    public void decaler(double d) { if (d != 0 && !Double.isNaN(d)) for (Etape e : etapes) e.debut += d; }

    /** Fil audio : applique les étapes arrivées à l'heure. */
    void avancer(Table t) {
        if (etapes.isEmpty()) return;
        double h = t.horloge;
        for (Etape e : etapes) {
            if (e.debut > h) continue;
            etapes.remove(e);
            Piste p = e.p.piste;
            if (p == null || p.bpm <= 0) continue;
            if (e.longueur <= 0) { e.p.boucle = false; continue; }
            double tp = p.tramesParTemps(), mesure = 4 * tp;
            if (e.ancre[0] < 0) {
                if (e.derriere) {
                    // les « longueur » temps qui finissent au début de la mesure en cours
                    double f = p.premierTemps + Math.floor((e.p.position() - p.premierTemps) / mesure) * mesure;
                    e.ancre[0] = Math.max(p.premierTemps, f - e.longueur * tp);
                } else e.ancre[0] = p.premierTemps + Math.floor((e.p.position() - p.premierTemps) / tp + 0.02) * tp;
            }
            Boucleur.poser(e.p, e.ancre[0], e.ancre[0] + e.longueur * tp);
        }
    }
}
