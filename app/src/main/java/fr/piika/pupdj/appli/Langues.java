package fr.piika.pupdj.appli;

import android.content.Context;
import fr.piika.pupdj.coeur.langue.L;
import java.io.*;
import java.util.*;

/** Gère les fichiers de langue ajoutés par l'utilisateur (dossier privé de l'appli). */
public final class Langues {
    private Langues() { }
    public static File dossier(Context c) { File d = new File(c.getFilesDir(), "langues"); d.mkdirs(); return d; }

    public static List<File> liste(Context c) {
        File[] f = dossier(c).listFiles((d, n) -> n.endsWith(".puplang"));
        List<File> l = new ArrayList<>(); if (f != null) l.addAll(Arrays.asList(f)); Collections.sort(l); return l;
    }

    public static String nom(File f) {
        try (InputStream in = new FileInputStream(f)) { return L.lire(in, f.getName().replace(".puplang", "")).nom; } catch (IOException e) { return f.getName(); }
    }

    public static void appliquerChoix(Context c) {
        String choix = Session.langue(c);
        if (choix.isEmpty()) { L.francais(); return; }
        File f = new File(dossier(c), choix);
        try (InputStream in = new FileInputStream(f)) { L.appliquer(L.lire(in, choix)); } catch (IOException e) { L.francais(); }
    }

    /** Ajoute une langue ; renvoie le résultat de lecture (avec les lignes refusées). */
    public static L.Fichier ajouter(Context c, byte[] donnees) throws IOException {
        L.Fichier f = L.lire(new ByteArrayInputStream(donnees), "Langue ajoutée");
        if (f.traductions.isEmpty()) throw new IOException(L.t("Aucune traduction trouvée : chaque ligne doit être « texte français = traduction »."));
        String nomFichier = f.nom.replaceAll("[^A-Za-z0-9À-ÿ _-]", "_").trim() + ".puplang";
        Moteur.ecrireSur(new File(dossier(c), nomFichier), donnees);
        Session.langue(c, nomFichier);
        return f;
    }
}
