package fr.piika.pupdj.appli;

import android.content.Context;
import android.content.SharedPreferences;
import fr.piika.pupdj.coeur.platine.Piste;
import org.json.JSONObject;

/** Garde le tempo et la tonalité de chaque morceau déjà analysé (le pilote auto s'en sert pour choisir). */
public final class CacheAnalyse {
    public static final class Info { public double bpm, premier; public int camelot; public boolean mineur; public String tonalite = ""; }
    private final SharedPreferences pr;

    CacheAnalyse(Context c) { pr = c.getSharedPreferences("analyses", Context.MODE_PRIVATE); }

    public Info lire(String source) {
        String s = pr.getString(source, null); if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s); Info i = new Info();
            i.bpm = o.optDouble("bpm", 0); i.premier = o.optDouble("p", 0); i.camelot = o.optInt("c", 0); i.mineur = o.optBoolean("m", false); i.tonalite = o.optString("t", "");
            return i;
        } catch (Exception e) { return null; }
    }

    public void ecrire(Piste p) {
        if (p.source.startsWith("ia:")) return;
        try {
            JSONObject o = new JSONObject();
            o.put("bpm", p.bpm); o.put("p", p.premierTemps); o.put("c", p.tonaliteCamelot); o.put("m", p.mineur); o.put("t", p.tonalite);
            pr.edit().putString(p.source, o.toString()).apply();
        } catch (Exception ignore) { }
    }
}
