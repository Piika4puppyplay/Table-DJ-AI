package fr.piika.pupdj.coeur.ia;

import java.io.IOException;
import java.util.Random;

/**
 * L'IA du launchpad. Elle écoute QUAND tu tapes chaque pad dans la mesure
 * (16 double-croches, calées sur le tempo du mix) et en tire une probabilité
 * par pad et par pas. En mode « Jam IA », elle joue les pads avec toi en
 * suivant ton style, toujours sur le temps. Exportable en ONNX.
 */
public final class LaunchpadIA {
    public static final int PAS = 16, PADS = 16;
    final float[] frappes = new float[PAS * PADS];   // [pas][pad]
    public volatile float mesuresEcoutees;
    private long derniereMesure = Long.MIN_VALUE;

    /** Une frappe du pad au pas donné, pendant la mesure numéro « mesure ». */
    public synchronized void apprendre(int pad, int pas, long mesure) {
        if (pad < 0 || pad >= PADS || pas < 0 || pas >= PAS) return;
        if (mesure != derniereMesure) { derniereMesure = mesure; mesuresEcoutees++; }
        frappes[pas * PADS + pad] += 1;
        // oubli doux : les vieilles habitudes comptent moins que les récentes
        if (mesuresEcoutees > 64) {
            float f = 64f / mesuresEcoutees;
            for (int i = 0; i < frappes.length; i++) frappes[i] *= f;
            mesuresEcoutees = 64;
        }
    }

    /** Probabilité que tu tapes ce pad à ce pas. */
    public synchronized double probabilite(int pad, int pas) {
        return mesuresEcoutees < 1 ? 0 : Math.min(1, frappes[pas * PADS + pad] / mesuresEcoutees);
    }

    /** Pads que l'IA décide de jouer à ce pas (masque de bits). */
    public int choisir(int pas, double audace, boolean[] disponibles, Random r) {
        int m = 0;
        for (int p = 0; p < PADS; p++) {
            if (!disponibles[p]) continue;
            double q = probabilite(p, pas);
            if (q <= 0.02) continue; // l'IA ne joue jamais un pad à un pas où tu ne l'as jamais tapé
            if (r.nextDouble() < Math.min(1, q * audace)) m |= 1 << p;
        }
        return m;
    }

    /** Ton avis sur un pad que l'IA a joué seule : kiffé = elle le refera plus souvent à ce pas ; erreur = elle l'évite. */
    public synchronized void renforcer(int pad, int pas, boolean kiffe) {
        if (pad < 0 || pad >= PADS || pas < 0 || pas >= PAS) return;
        int i = pas * PADS + pad;
        if (kiffe) frappes[i] = Math.min(Math.max(1, mesuresEcoutees), frappes[i] + Math.max(1, mesuresEcoutees * 0.25f));
        else frappes[i] = 0; // elle ne le jouera plus à ce pas, sauf si tu l'y tapes toi-même plus tard
    }

    public boolean saitQuelqueChose() { return mesuresEcoutees >= 2; }

    /**
     * Pré-apprentissage (quand elle ne t'a encore jamais entendu) : un style de base de DJ,
     * des touches légères juste avant le premier temps (pas 15) et sur le contretemps (pas 7)
     * pour les pads qui ont un son. Tes avis (kiffé / erreur) le corrigent ensuite.
     */
    public synchronized void amorcer(boolean[] avecSon) {
        if (saitQuelqueChose()) return;
        java.util.Arrays.fill(frappes, 0); mesuresEcoutees = 2;
        for (int p = 0; p < PADS; p++) if (avecSon[p]) { frappes[14 * PADS + p] = 0.6f; frappes[6 * PADS + p] = 0.3f; }
    }

    public synchronized void oublier() { java.util.Arrays.fill(frappes, 0); mesuresEcoutees = 0; derniereMesure = Long.MIN_VALUE; }

    public synchronized byte[] versOnnx() {
        float[] p = new float[PAS * PADS];
        for (int i = 0; i < p.length; i++) p[i] = mesuresEcoutees < 1 ? 0 : Math.min(1, frappes[i] / mesuresEcoutees);
        return new Onnx.Modele("launchpad_puppy")
                .tenseur("P", p, PAS, PADS).tenseur("B", new float[PADS], PADS)
                .entree("pas", PAS)
                .noeud("Gemm", "probas", new String[]{"pas", "P", "B"}, new String[]{"probabilites"})
                .sortie("probabilites", PADS)
                .meta("pupdj.type", "launchpad").meta("pupdj.version", "1")
                .meta("entree", "pas dans la mesure (16 double-croches) en vecteur un-parmi-16")
                .meta("sortie", "probabilité de frapper chacun des 16 pads à ce pas")
                .meta("mesures", String.valueOf(mesuresEcoutees))
                .octets();
    }

    public static LaunchpadIA depuisOnnx(byte[] b) throws IOException {
        Onnx.Lu lu = Onnx.lire(b);
        if (!"launchpad".equals(lu.meta.get("pupdj.type"))) throw new IOException("Ce modèle ONNX n'est pas une IA de launchpad de la Table DJ.");
        LaunchpadIA ia = new LaunchpadIA(); ReseauMelodie.copier(lu, "P", ia.frappes);
        float m; try { m = Float.parseFloat(lu.meta.getOrDefault("mesures", "0")); } catch (NumberFormatException e) { m = 0; }
        ia.mesuresEcoutees = Math.max(0, Math.min(64, m));
        for (int i = 0; i < ia.frappes.length; i++) ia.frappes[i] = Math.max(0, Math.min(1, ia.frappes[i])) * ia.mesuresEcoutees;
        return ia;
    }
}
