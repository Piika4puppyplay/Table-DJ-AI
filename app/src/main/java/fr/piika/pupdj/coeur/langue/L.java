package fr.piika.pupdj.coeur.langue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Langues. Le français est intégré : chaque texte de l'appli EST sa propre clé.
 * Une autre langue (par exemple le puppyplay) est un fichier .puplang ajouté
 * par l'utilisateur, lignes « texte français = traduction ». Un texte absent
 * du fichier reste en français : rien ne casse si la traduction est partielle.
 */
public final class L {
    private static volatile Map<String, String> trad = Collections.emptyMap();
    private static volatile String nom = "Français";
    private L() { }

    public static String t(String francais) { String v = trad.get(francais); return v == null || v.isEmpty() ? francais : v; }
    public static String nom() { return nom; }
    public static void francais() { trad = Collections.emptyMap(); nom = "Français"; }

    /** Résultat de lecture : traductions + nom + lignes refusées (avec la raison). */
    public static final class Fichier { public final Map<String, String> traductions = new HashMap<>(); public String nom; public final List<String> refus = new ArrayList<>(); }

    public static Fichier lire(InputStream in, String nomParDefaut) throws IOException {
        Fichier f = new Fichier(); f.nom = nomParDefaut;
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String ligne; int n = 0;
        while ((ligne = r.readLine()) != null) {
            n++;
            if (n > 20000) { f.refus.add("Fichier trop long : lecture arrêtée à 20 000 lignes."); break; }
            String s = ligne.trim();
            if (s.startsWith("\uFEFF")) s = s.substring(1);
            if (s.isEmpty()) continue;
            if (s.startsWith("#")) {
                String c = s.substring(1).trim();
                if (c.toLowerCase(Locale.ROOT).startsWith("nom:")) f.nom = c.substring(4).trim();
                continue;
            }
            int eg = s.indexOf(" = ");
            if (eg <= 0) { f.refus.add("Ligne " + n + " ignorée : il manque « = » entouré d'espaces."); continue; }
            String cle = s.substring(0, eg).trim(), val = s.substring(eg + 3).trim();
            if (val.length() > 400) { f.refus.add("Ligne " + n + " ignorée : traduction trop longue."); continue; }
            f.traductions.put(cle.replace("\\n", "\n"), val.replace("\\n", "\n"));
        }
        if (f.nom == null || f.nom.trim().isEmpty()) f.nom = "Langue ajoutée";
        if (f.nom.length() > 40) f.nom = f.nom.substring(0, 40);
        return f;
    }

    public static void appliquer(Fichier f) { trad = Collections.unmodifiableMap(new HashMap<>(f.traductions)); nom = f.nom; }
}
