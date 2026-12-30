package fr.piika.pupdj.coeur.journal;

import java.util.*;

/**
 * Journal des incidents : fichiers en panne ou incompatibles, modèles IA
 * abîmés ou refusés, apprentissages annulés, erreurs du son. Rien n'est caché :
 * chaque incident est noté avec sa raison exacte et ce qui a été fait.
 */
public final class Journal {
    public enum Niveau { INFO, ATTENTION, PANNE }
    public static final class Entree {
        public final long quand; public final Niveau niveau; public final String domaine, message;
        public Entree(long q, Niveau n, String d, String m) { quand = q; niveau = n; domaine = d; message = m; }
    }
    public interface Ecouteur { void nouveau(Entree e); }

    private static final int MAX = 300;
    private final ArrayDeque<Entree> entrees = new ArrayDeque<>();
    public volatile int nonLus;
    public volatile Ecouteur ecouteur;

    public void noter(Niveau n, String domaine, String message) {
        Entree e = new Entree(System.currentTimeMillis(), n, domaine, message);
        synchronized (this) { entrees.addFirst(e); while (entrees.size() > MAX) entrees.removeLast(); if (n != Niveau.INFO) nonLus++; }
        Ecouteur ec = ecouteur; if (ec != null) ec.nouveau(e);
    }
    public void info(String d, String m) { noter(Niveau.INFO, d, m); }
    public void attention(String d, String m) { noter(Niveau.ATTENTION, d, m); }
    public void panne(String d, String m) { noter(Niveau.PANNE, d, m); }

    public synchronized List<Entree> liste() { return new ArrayList<>(entrees); }
    public synchronized void vider() { entrees.clear(); nonLus = 0; }

    /** Format texte une ligne par entrée (pour sauvegarde et export). */
    public synchronized String enTexte() {
        StringBuilder b = new StringBuilder();
        List<Entree> l = new ArrayList<>(entrees); Collections.reverse(l);
        for (Entree e : l) b.append(e.quand).append('\t').append(e.niveau).append('\t').append(e.domaine.replace('\t', ' ')).append('\t').append(e.message.replace('\n', ' ').replace('\t', ' ')).append('\n');
        return b.toString();
    }
    public synchronized void depuisTexte(String t) {
        for (String l : t.split("\n")) {
            String[] p = l.split("\t", 4); if (p.length < 4) continue;
            try { entrees.addFirst(new Entree(Long.parseLong(p[0]), Niveau.valueOf(p[1]), p[2], p[3])); } catch (IllegalArgumentException ignore) { }
        }
        while (entrees.size() > MAX) entrees.removeLast();
    }
}
