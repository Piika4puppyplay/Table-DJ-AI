package fr.piika.pupdj.appli;

import android.content.Context;
import android.content.SharedPreferences;
import fr.piika.pupdj.coeur.platine.*;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Reprise du mix : enregistre l'état de la table (morceaux, positions, tempo,
 * repères, réglages, launchpad) et le restaure au prochain lancement, EN PAUSE.
 */
public final class Session {
    private Session() { }
    private static SharedPreferences pr(Context c) { return c.getSharedPreferences("session", Context.MODE_PRIVATE); }

    public static void sauver(Context c, Table t) {
        try {
            JSONObject o = new JSONObject();
            JSONArray pl = new JSONArray();
            for (Platine p : t.platines) {
                JSONObject j = new JSONObject();
                Piste ps = p.piste;
                if (ps != null && !ps.source.startsWith("ia:")) { j.put("source", ps.source); j.put("bpm", ps.bpm); j.put("premier", ps.premierTemps); }
                j.put("pos", p.position()); j.put("tempo", p.tempo); j.put("plage", p.plageTempo); j.put("verrou", p.verrouTonalite);
                j.put("ton", p.tonaliteDemiTons); j.put("vol", p.volume); j.put("gain", p.gain); j.put("cote", p.cote.name());
                j.put("cue", p.repere); j.put("in", p.pointEntree); j.put("out", p.pointSortie);
                j.put("eqb", p.eq.gravesDb); j.put("eqm", p.eq.mediumsDb); j.put("eqa", p.eq.aigusDb); j.put("filtre", p.filtre.valeur);
                pl.put(j);
            }
            o.put("platines", pl);
            o.put("xf", t.crossfader); o.put("coupe", t.courbeCoupe); o.put("vg", t.volumeGeneral);
            JSONArray eq = new JSONArray(); for (double g : t.eq10.gainsDb) eq.put(g); o.put("eq10", eq); o.put("eq10on", t.eq10.actif);
            o.put("bal", t.stereo.balance); o.put("larg", t.stereo.largeur); o.put("lim", t.limiteur.actif);
            JSONArray lp = new JSONArray();
            for (int i = 0; i < Launchpad.PADS; i++) {
                JSONObject j = new JSONObject();
                Piste s = t.launchpad.sons[i];
                if (s != null) j.put("source", s.source);
                j.put("boucle", t.launchpad.enBoucle[i]); j.put("vol", t.launchpad.volumes[i]);
                lp.put(j);
            }
            o.put("pads", lp);
            pr(c).edit().putString("etat", o.toString()).apply();
        } catch (Exception ignore) { }
    }

    public interface Chargeur { void charger(int platine, String source, double pos, double bpm, double premier); void chargerPad(int pad, String source); }

    /** Applique les réglages tout de suite ; les fichiers sont rechargés par le Chargeur (en tâche de fond). */
    public static void restaurer(Context c, Table t, Chargeur ch) {
        String s = pr(c).getString("etat", null); if (s == null) return;
        try {
            JSONObject o = new JSONObject(s); JSONArray pl = o.getJSONArray("platines");
            for (int i = 0; i < Math.min(4, pl.length()); i++) {
                JSONObject j = pl.getJSONObject(i); Platine p = t.platines[i];
                p.tempo = j.optDouble("tempo", 1); p.plageTempo = j.optDouble("plage", 0.08); p.verrouTonalite = j.optBoolean("verrou", true);
                p.tonaliteDemiTons = j.optDouble("ton", 0); p.volume = j.optDouble("vol", 0.85); p.gain = j.optDouble("gain", 1);
                try { p.cote = Platine.Cote.valueOf(j.optString("cote", p.cote.name())); } catch (IllegalArgumentException ignore) { }
                p.repere = j.optDouble("cue", 0); p.pointEntree = j.optDouble("in", -1); p.pointSortie = j.optDouble("out", -1);
                p.eq.gravesDb = j.optDouble("eqb", 0); p.eq.mediumsDb = j.optDouble("eqm", 0); p.eq.aigusDb = j.optDouble("eqa", 0); p.filtre.valeur = j.optDouble("filtre", 0);
                String src = j.optString("source", "");
                if (!src.isEmpty()) ch.charger(i, src, j.optDouble("pos", 0), j.optDouble("bpm", 0), j.optDouble("premier", 0));
            }
            t.crossfader = o.optDouble("xf", 0); t.courbeCoupe = o.optBoolean("coupe", false); t.volumeGeneral = o.optDouble("vg", 0.9);
            JSONArray eq = o.optJSONArray("eq10"); if (eq != null) for (int i = 0; i < Math.min(10, eq.length()); i++) t.eq10.gainsDb[i] = eq.optDouble(i, 0);
            t.eq10.actif = o.optBoolean("eq10on", true);
            t.stereo.balance = o.optDouble("bal", 0); t.stereo.largeur = o.optDouble("larg", 1); t.limiteur.actif = o.optBoolean("lim", true);
            JSONArray lp = o.optJSONArray("pads");
            if (lp != null) for (int i = 0; i < Math.min(Launchpad.PADS, lp.length()); i++) {
                JSONObject j = lp.getJSONObject(i);
                t.launchpad.enBoucle[i] = j.optBoolean("boucle", false); t.launchpad.volumes[i] = (float) j.optDouble("vol", 0.9);
                String src = j.optString("source", ""); if (!src.isEmpty()) ch.chargerPad(i, src);
            }
        } catch (Exception ignore) { }
    }

    // Dossiers sauvegardés de la bibliothèque
    public static java.util.List<String> dossiers(Context c) {
        java.util.List<String> l = new java.util.ArrayList<>();
        try { JSONArray a = new JSONArray(pr(c).getString("dossiers", "[]")); for (int i = 0; i < a.length(); i++) l.add(a.getString(i)); } catch (Exception ignore) { }
        return l;
    }
    public static void dossiers(Context c, java.util.List<String> l) { pr(c).edit().putString("dossiers", new JSONArray(l).toString()).apply(); }

    public static boolean vueSimple(Context c) { return pr(c).getBoolean("vueSimple", true); }
    public static void vueSimple(Context c, boolean v) { pr(c).edit().putBoolean("vueSimple", v).apply(); }

    /** Fonctions qui se coupent : « Refaire une mélodie » et l'onglet LABO expérimental. */
    public static boolean remake(Context c) { return pr(c).getBoolean("remake", true); }
    public static void remake(Context c, boolean v) { pr(c).edit().putBoolean("remake", v).apply(); }
    public static boolean labo(Context c) { return pr(c).getBoolean("labo", true); }
    public static void labo(Context c, boolean v) { pr(c).edit().putBoolean("labo", v).apply(); }

    /** Onglet VOIX (découpeur et voix qui chante), se coupe comme le LABO. */
    public static boolean voix(Context c) { return pr(c).getBoolean("voix", true); }
    public static void voix(Context c, boolean v) { pr(c).edit().putBoolean("voix", v).apply(); }
    /** Moments clés trouvés seuls (Début, Break, Montée, Drop) sur les 4 boutons ♥ de chaque platine. */
    public static boolean entrainement(Context c) { return pr(c).getBoolean("entrainement", false); }
    public static void entrainement(Context c, boolean v) { pr(c).edit().putBoolean("entrainement", v).apply(); }
    public static boolean salle(Context c) { return pr(c).getBoolean("micSalle", false); }
    public static void salle(Context c, boolean v) { pr(c).edit().putBoolean("micSalle", v).apply(); }
    public static boolean momentsAuto(Context c) { return pr(c).getBoolean("momentsAuto", true); }
    public static void momentsAuto(Context c, boolean v) { pr(c).edit().putBoolean("momentsAuto", v).apply(); }

    public static String langue(Context c) { return pr(c).getString("langue", ""); }
    public static void langue(Context c, String fichier) { pr(c).edit().putString("langue", fichier).apply(); }
}
