package fr.piika.pupdj.coeur.ia;

import java.text.SimpleDateFormat;
import java.util.*;

/** La liste des morceaux joués pendant le set, avec l'heure : à exporter après la soirée. */
public final class ListeDuSet {
    public static final class Ligne {
        public final long quand; public final String titre, tonalite, comment; public final double bpm;
        public Ligne(long q, String t, double b, String ton, String c) { quand = q; titre = t; bpm = b; tonalite = ton == null ? "" : ton; comment = c == null ? "" : c; }
    }
    private final List<Ligne> lignes = new ArrayList<>();
    private String dernier;

    public synchronized boolean ajouter(String source, String titre, double bpm, String tonalite, String comment, long quand) {
        if (source != null && source.equals(dernier)) return false;
        dernier = source; lignes.add(new Ligne(quand, titre, bpm, tonalite, comment));
        if (lignes.size() > 2000) lignes.remove(0);
        return true;
    }
    public synchronized List<Ligne> lignes() { return new ArrayList<>(lignes); }
    public synchronized void vider() { lignes.clear(); dernier = null; }
    public synchronized int taille() { return lignes.size(); }

    /** Texte lisible : « 23:41  Titre — 128.0 BPM — 8A (la mineur) — IA, superposition ». */
    public synchronized String enTexte() {
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE); StringBuilder s = new StringBuilder("Liste du set — Table DJ\n\n");
        int i = 1;
        for (Ligne l : lignes) {
            s.append(String.format(Locale.FRANCE, "%3d. %s  %s", i++, f.format(new Date(l.quand)), l.titre));
            if (l.bpm > 0) s.append(String.format(Locale.FRANCE, " — %.1f BPM", l.bpm));
            if (!l.tonalite.isEmpty()) s.append(" — ").append(l.tonalite);
            if (!l.comment.isEmpty()) s.append(" — ").append(l.comment);
            s.append('\n');
        }
        return s.toString();
    }
}
