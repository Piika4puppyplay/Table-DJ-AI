package fr.piika.pupdj.appli;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Sauvegardes de l'IA : avant chaque apprentissage, une copie datée des
 * 3 modèles + des mélodies retenues. On garde les 15 dernières ; on peut
 * revenir à n'importe laquelle. Un seul métier.
 */
public final class SauvegardesIA {
    static final String[] FICHIERS = {"melodie.onnx", "memoire_mix.onnx", "launchpad_ia.onnx", "corpus.txt", "gestes.txt", "compositrice.onnx", "compositrice_melodie.onnx"};
    static final int GARDER = 15;
    private final File racine, donnees;

    SauvegardesIA(File donnees) { this.donnees = donnees; racine = new File(donnees, "sauvegardes-ia"); racine.mkdirs(); }

    /** Crée une sauvegarde ; renvoie son dossier (null si rien à sauvegarder). */
    public synchronized File creer(String raison) throws IOException {
        String nom = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.FRANCE).format(new Date());
        File d = new File(racine, nom); int k = 2; while (d.exists()) d = new File(racine, nom + "_" + k++);
        File tmp = new File(racine, ".en-cours"); supprimer(tmp); if (!tmp.mkdirs()) throw new IOException("dossier de sauvegarde impossible");
        int copies = 0;
        for (String f : FICHIERS) { File s = new File(donnees, f); if (s.exists()) { Moteur.ecrireSur(new File(tmp, f), Moteur.lire(s)); copies++; } }
        if (copies == 0) { supprimer(tmp); return null; }
        Moteur.ecrireSur(new File(tmp, "raison.txt"), raison.getBytes("UTF-8"));
        if (!tmp.renameTo(d)) throw new IOException("renommage impossible");
        List<File> l = liste();
        for (int i = GARDER; i < l.size(); i++) supprimer(l.get(i));
        return d;
    }

    /** Les sauvegardes, la plus récente d'abord. */
    public synchronized List<File> liste() {
        File[] f = racine.listFiles(x -> x.isDirectory() && !x.getName().startsWith("."));
        List<File> l = new ArrayList<>(); if (f != null) l.addAll(Arrays.asList(f));
        l.sort((a, b) -> b.getName().compareTo(a.getName())); return l;
    }

    public static String raison(File d) {
        try { return new String(Moteur.lire(new File(d, "raison.txt")), "UTF-8"); } catch (IOException e) { return ""; }
    }

    /** Recopie une sauvegarde à la place des modèles actuels. */
    public synchronized void restaurer(File d) throws IOException {
        for (String f : FICHIERS) { File s = new File(d, f); if (s.exists()) Moteur.ecrireSur(new File(donnees, f), Moteur.lire(s)); }
    }

    private static void supprimer(File f) {
        File[] e = f.listFiles(); if (e != null) for (File x : e) supprimer(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
