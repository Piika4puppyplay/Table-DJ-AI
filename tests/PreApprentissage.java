import fr.piika.pupdj.coeur.ia.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Pré-apprentissage livré avec l'appli : l'IA mélodie démarre avec des bases
 * électro/techno/house/trance au lieu d'être vide. Données = mélodies générées
 * par des règles de théorie musicale (Amorcage), aucune musique copiée.
 * Usage : java PreApprentissage <dossier assets>
 */
public class PreApprentissage {
    public static void main(String[] a) throws Exception {
        Path out = Paths.get(a[0]); Files.createDirectories(out);
        List<int[]> corpus = Amorcage.generer(24000, 2026);
        List<int[]> controle = Amorcage.generer(800, 77);
        ReseauMelodie r = new ReseauMelodie(2026);
        r.origine = "pré-apprentissage théorie musicale (électro, techno, house, trance, acid, minimal)";
        double hasard = r.evaluer(controle);
        long t0 = System.currentTimeMillis();
        r.apprendre(corpus, 8, 0.02, 2026, (p, ps, e) -> { System.out.printf("  passe %d/%d erreur %.3f%n", p, ps, e); return true; });
        double fin = r.evaluer(controle);
        System.out.printf("pré-apprentissage : %d exemples, %.0f s, erreur sur mélodies jamais vues %.3f (au départ %.3f)%n", r.exemplesVus, (System.currentTimeMillis() - t0) / 1000.0, fin, hasard);
        if (!r.sain() || !(fin < hasard * 0.6)) { System.out.println("ÉCHEC : pré-apprentissage pas assez bon"); System.exit(1); }
        Files.write(out.resolve("melodie-preapprise.onnx"), r.versOnnx());
        Corpus c = new Corpus(); Collections.shuffle(corpus, new Random(1)); for (int i = 0; i < 300; i++) c.ajouter(corpus.get(i));
        try (OutputStream o = Files.newOutputStream(out.resolve("corpus-preappris.txt"))) { c.ecrire(o); }
        System.out.println("OK    modèle pré-appris écrit");
    }
}
