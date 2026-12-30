package fr.piika.pupdj.coeur.ia;

import java.util.ArrayList;
import java.util.List;

/**
 * Le carnet des moments joués par l'IA : enchaînements et pads lancés seule.
 * Trois listes : à écouter (tu n'as pas encore donné ton avis), j'ai appris seule
 * (elle a jugé que c'était parfait), tu m'as appris (tu as validé ou refusé).
 * Sans Android : lecture et écriture en texte, testables.
 */
public final class CarnetAvis {
    public enum Liste { A_ECOUTER, APPRIS_SEULE, TU_M_AS_APPRIS }
    public enum Genre { ENCHAINEMENT, PAD, GESTE }

    public static final class Entree {
        public long id, quand; public Genre genre = Genre.ENCHAINEMENT; public Liste liste = Liste.A_ECOUTER;
        /** Avis donné : 1 = kiffé, 0 = mauvais, -1 = pas encore. */
        public int avis = -1;
        public String sourceA = "", titreA = "", sourceB = "", titreB = "", style = "", raisons = "";
        public double sortieA = -1, entreeB = -1, score;
        public float[] x = new float[0];
        /** Pour un pad : numéro du pad, pas dans la mesure, nom du son. */
        public int pad = -1, pas = -1;
    }

    public static final int MAX = 300;
    private final List<Entree> entrees = new ArrayList<>();

    public synchronized void ajouter(Entree e) {
        entrees.add(0, e);
        while (entrees.size() > MAX) entrees.remove(entrees.size() - 1);
    }
    public synchronized List<Entree> liste(Liste l) {
        List<Entree> r = new ArrayList<>(); for (Entree e : entrees) if (e.liste == l) r.add(e); return r;
    }
    public synchronized int nombre(Liste l) { int n = 0; for (Entree e : entrees) if (e.liste == l) n++; return n; }
    public synchronized Entree trouver(long id) { for (Entree e : entrees) if (e.id == id) return e; return null; }
    public synchronized void retirer(long id) { entrees.removeIf(e -> e.id == id); }
    public synchronized void vider() { entrees.clear(); }

    // ---- texte : une entrée par ligne, champs séparés par des tabulations ----

    private static String echapper(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n"); }
    private static String lire(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { char d = s.charAt(++i); b.append(d == 't' ? '\t' : d == 'n' ? '\n' : d); } else b.append(c);
        }
        return b.toString();
    }

    public synchronized String versTexte() {
        StringBuilder b = new StringBuilder("# carnet-avis 1\n");
        for (Entree e : entrees) {
            StringBuilder xs = new StringBuilder(); for (int i = 0; i < e.x.length; i++) { if (i > 0) xs.append(','); xs.append(e.x[i]); }
            b.append(e.id).append('\t').append(e.quand).append('\t').append(e.genre.name()).append('\t').append(e.liste.name()).append('\t').append(e.avis).append('\t')
             .append(echapper(e.sourceA)).append('\t').append(echapper(e.titreA)).append('\t').append(e.sortieA).append('\t')
             .append(echapper(e.sourceB)).append('\t').append(echapper(e.titreB)).append('\t').append(e.entreeB).append('\t')
             .append(echapper(e.style)).append('\t').append(e.score).append('\t').append(echapper(e.raisons)).append('\t').append(xs).append('\t')
             .append(e.pad).append('\t').append(e.pas).append('\n');
        }
        return b.toString();
    }

    /** Relit un carnet. Une ligne abîmée est sautée (jamais de plantage). Renvoie le nombre de lignes sautées. */
    public synchronized int depuisTexte(String t) {
        entrees.clear(); int abimees = 0;
        for (String ligne : t.split("\n")) {
            if (ligne.isEmpty() || ligne.startsWith("#")) continue;
            try {
                String[] c = ligne.split("\t", -1);
                if (c.length < 17) { abimees++; continue; }
                Entree e = new Entree();
                e.id = Long.parseLong(c[0]); e.quand = Long.parseLong(c[1]); e.genre = Genre.valueOf(c[2]); e.liste = Liste.valueOf(c[3]);
                e.avis = Integer.parseInt(c[4]); e.sourceA = lire(c[5]); e.titreA = lire(c[6]); e.sortieA = Double.parseDouble(c[7]);
                e.sourceB = lire(c[8]); e.titreB = lire(c[9]); e.entreeB = Double.parseDouble(c[10]); e.style = lire(c[11]);
                e.score = Double.parseDouble(c[12]); e.raisons = lire(c[13]);
                if (!c[14].isEmpty()) { String[] xs = c[14].split(","); if (xs.length > 64) throw new IllegalArgumentException(); e.x = new float[xs.length]; for (int i = 0; i < xs.length; i++) e.x[i] = Float.parseFloat(xs[i]); }
                e.pad = Integer.parseInt(c[15]); e.pas = Integer.parseInt(c[16]);
                if (entrees.size() < MAX) entrees.add(e);
            } catch (RuntimeException ex) { abimees++; }
        }
        return abimees;
    }
}
