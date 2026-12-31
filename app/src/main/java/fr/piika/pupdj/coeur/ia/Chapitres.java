package fr.piika.pupdj.coeur.ia;

import java.util.*;

/**
 * Le set enregistré avec ses chapitres : chaque morceau entendu pendant l'enregistrement
 * devient un repère (temps dans le fichier, titre). À l'arrêt, on écrit à côté du WAV :
 *  - un .cue (standard des mix DJ : lecteurs, logiciels de découpe, gravure) ;
 *  - un .txt « 00:00 Titre » (à coller tel quel en description d'une vidéo pour avoir les chapitres).
 * Sans Android : testable.
 */
public final class Chapitres {
    public static final class Chapitre {
        public final double secondes; public final String titre, detail;
        Chapitre(double s, String t, String d) { secondes = s; titre = t; detail = d == null ? "" : d; }
    }
    private final List<Chapitre> liste = new ArrayList<>();

    public synchronized void vider() { liste.clear(); }
    public synchronized int taille() { return liste.size(); }
    public synchronized List<Chapitre> chapitres() { return new ArrayList<>(liste); }

    /** Ajoute un repère (gardé dans l'ordre du temps ; deux repères à moins de 5 s : le dernier gagne). */
    public synchronized void ajouter(double secondes, String titre, String detail) {
        final double s = liste.isEmpty() && secondes < 5 ? 0 : Math.max(0, secondes);
        liste.removeIf(c -> Math.abs(c.secondes - s) < 5);
        liste.add(new Chapitre(s, titre == null || titre.isEmpty() ? "?" : titre, detail));
        liste.sort(Comparator.comparingDouble(c -> c.secondes));
    }

    private static String hms(double s) {
        int t = (int) Math.floor(s), h = t / 3600, m = t / 60 % 60, x = t % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, x) : String.format(Locale.ROOT, "%02d:%02d", m, x);
    }

    /** « 00:00 Titre » : le premier chapitre est toujours à 00:00 (règle des chapitres vidéo). */
    public synchronized String enTexte() {
        StringBuilder b = new StringBuilder(); boolean premier = true;
        for (Chapitre c : liste) { b.append(hms(premier ? 0 : c.secondes)).append(' ').append(c.titre); if (!c.detail.isEmpty()) b.append(" — ").append(c.detail); b.append('\n'); premier = false; }
        return b.toString();
    }

    private static String propre(String s) { return s.replace('"', '\'').replace('\n', ' ').replace('\r', ' '); }

    /** Fichier .cue (temps en minutes:secondes:images, 75 images par seconde). */
    public synchronized String enCue(String fichierWav, String titreSet) {
        StringBuilder b = new StringBuilder();
        b.append("TITLE \"").append(propre(titreSet)).append("\"\n").append("PERFORMER \"Table DJ\"\n");
        b.append("FILE \"").append(propre(fichierWav)).append("\" WAVE\n");
        int n = 1; boolean premier = true;
        for (Chapitre c : liste) {
            long im = premier ? 0 : Math.round(c.secondes * 75); premier = false;
            b.append(String.format(Locale.ROOT, "  TRACK %02d AUDIO\n", n++));
            b.append("    TITLE \"").append(propre(c.titre)).append("\"\n");
            b.append(String.format(Locale.ROOT, "    INDEX 01 %02d:%02d:%02d\n", im / 75 / 60, im / 75 % 60, im % 75));
        }
        return b.toString();
    }
}
