package fr.piika.pupdj.coeur.ia;

import java.util.Locale;

/**
 * Ce que l'IA a appris de ses gestes de DJ (boucles, rouleaux, rappels, façon d'entrer
 * dans un morceau). Pour chaque geste : réussites et ratés, jugés par elle-même ou par toi
 * (ton avis compte triple). L'envie de refaire un geste en découle.
 * Pré-appris : chaque geste part avec un a priori de DJ (pas une coquille vide).
 */
public final class MemoireGestes {
    public enum Geste {
        BOUCLE(6, 2), ROULEAU(5, 2), RAPPEL(3, 2),
        ENTREE_DEBUT(6, 2), ENTREE_BREAK(4, 2), ENTREE_MONTEE(6, 2), ENTREE_DROP(4, 3);
        final double aPrioriBon, aPrioriRate;
        Geste(double b, double r) { aPrioriBon = b; aPrioriRate = r; }
    }
    private final double[] bons = new double[Geste.values().length], rates = new double[Geste.values().length];

    public MemoireGestes() { for (Geste g : Geste.values()) { bons[g.ordinal()] = g.aPrioriBon; rates[g.ordinal()] = g.aPrioriRate; } }

    /** Probabilité estimée que ce geste soit réussi (0..1). */
    public synchronized double confiance(Geste g) { int i = g.ordinal(); return bons[i] / (bons[i] + rates[i]); }

    /** Envie de faire ce geste, entre 0.1 et 1.5 : un geste souvent raté devient rare, jamais impossible (sauf si tu le coupes). */
    public double envie(Geste g) { double c = confiance(g); return Math.max(0.1, Math.min(1.5, (c - 0.3) * 2.2)); }

    /** @param poids 1 = jugé par l'IA elle-même, 3 = ton avis */
    public synchronized void apprendre(Geste g, boolean reussi, double poids) {
        int i = g.ordinal();
        if (reussi) bons[i] += poids; else rates[i] += poids;
        // oubli doux : au-delà de 60 avis, les anciens comptent moins
        double s = bons[i] + rates[i]; if (s > 60) { bons[i] *= 60 / s; rates[i] *= 60 / s; }
    }

    /** Choisit parmi des gestes permis, au hasard pondéré par l'envie. */
    public Geste choisir(Geste[] permis, java.util.Random h) {
        double tot = 0; for (Geste g : permis) tot += envie(g);
        double x = h.nextDouble() * tot;
        for (Geste g : permis) { x -= envie(g); if (x <= 0) return g; }
        return permis[permis.length - 1];
    }

    public synchronized String versTexte() {
        StringBuilder b = new StringBuilder("# gestes 1\n");
        for (Geste g : Geste.values()) b.append(g.name()).append('\t').append(String.format(Locale.ROOT, "%.3f\t%.3f", bons[g.ordinal()], rates[g.ordinal()])).append('\n');
        return b.toString();
    }

    /** Relit ; une ligne abîmée ou inconnue est ignorée (le geste garde son a priori). */
    public synchronized void depuisTexte(String t) {
        for (String l : t.split("\n")) {
            if (l.isEmpty() || l.startsWith("#")) continue;
            String[] c = l.split("\t");
            try {
                Geste g = Geste.valueOf(c[0]); double b = Double.parseDouble(c[1]), r = Double.parseDouble(c[2]);
                if (b >= 0 && r >= 0 && b + r < 1000 && Double.isFinite(b) && Double.isFinite(r)) { bons[g.ordinal()] = b; rates[g.ordinal()] = r; }
            } catch (RuntimeException ignore) { }
        }
    }
}
