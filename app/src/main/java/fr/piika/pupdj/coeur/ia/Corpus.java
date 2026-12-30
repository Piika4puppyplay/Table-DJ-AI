package fr.piika.pupdj.coeur.ia;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Mémoire des mélodies déjà apprises. À chaque nouvel apprentissage, l'IA
 * revoit aussi un échantillon des anciennes : elle n'oublie pas ce qu'elle
 * savait en apprenant un nouveau morceau.
 */
public final class Corpus {
    public static final int MAX_SUITES = 2000;
    public final List<int[]> suites = new ArrayList<>();

    public synchronized void ajouter(int[] s) { suites.add(s); while (suites.size() > MAX_SUITES) suites.remove(0); }

    /** Les nouvelles suites + jusqu'à « revision » anciennes tirées au hasard. */
    public synchronized List<int[]> lot(List<int[]> nouvelles, int revision, long graine) {
        List<int[]> l = new ArrayList<>(nouvelles); List<int[]> anc = new ArrayList<>(suites);
        Collections.shuffle(anc, new Random(graine));
        for (int i = 0; i < Math.min(revision, anc.size()); i++) l.add(anc.get(i));
        return l;
    }

    /** Coupe une longue mélodie en morceaux de 8 mesures (128 double-croches). */
    public static List<int[]> decouper(int[] j) {
        List<int[]> l = new ArrayList<>();
        for (int d = 0; d < j.length; d += 128) {
            int[] s = Arrays.copyOfRange(j, d, Math.min(j.length, d + 128));
            if (fr.piika.pupdj.coeur.analyse.Melodie.utile(s)) l.add(s);
        }
        return l;
    }

    public synchronized void ecrire(OutputStream o) throws IOException {
        Writer w = new OutputStreamWriter(o, StandardCharsets.UTF_8);
        for (int[] s : suites) { StringBuilder b = new StringBuilder(); for (int x : s) b.append(x).append(' '); w.write(b.toString().trim()); w.write('\n'); }
        w.flush();
    }

    public static Corpus lire(InputStream in) throws IOException {
        Corpus c = new Corpus(); BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)); String l;
        while ((l = r.readLine()) != null) {
            l = l.trim(); if (l.isEmpty()) continue;
            String[] p = l.split(" "); int[] s = new int[p.length];
            try { for (int i = 0; i < p.length; i++) { s[i] = Integer.parseInt(p[i]); if (s[i] < 0 || s[i] >= ReseauMelodie.J) throw new NumberFormatException(); } }
            catch (NumberFormatException e) { continue; }
            c.ajouter(s);
        }
        return c;
    }
}
