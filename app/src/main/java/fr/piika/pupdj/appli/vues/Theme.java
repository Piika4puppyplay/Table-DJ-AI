package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

/**
 * Choix d'affichage, réglables dans RÉGLAGES :
 *  - thème avancé (relief, polices PUP MIX, pattes, os, halos) ou mode simple (léger, pour les téléphones qui rament) ;
 *  - animations (éclats des pads, pulsation) activées ou non.
 * Module à part : les vues lisent ces drapeaux, rien d'autre ne dépend de lui.
 */
public final class Theme {
    private Theme() { }

    private static boolean charge;
    private static boolean avance = true, animations = true;
    private static Typeface titre, corps, chiffres;

    public static void charger(Context c) {
        SharedPreferences p = c.getSharedPreferences("theme", Context.MODE_PRIVATE);
        avance = p.getBoolean("avance", true); animations = p.getBoolean("animations", true);
        if (titre == null) {
            titre = police(c, "Bungee-Regular.ttf", Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            corps = police(c, "ChakraPetch-SemiBold.ttf", Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            chiffres = police(c, "ShareTechMono-Regular.ttf", Typeface.MONOSPACE);
        }
        charge = true;
    }

    private static Typeface police(Context c, String f, Typeface repli) {
        try { return Typeface.createFromAsset(c.getAssets(), "polices/" + f); } catch (RuntimeException e) { return repli; }
    }

    public static boolean avance() { return avance; }
    public static boolean animations() { return animations; }

    public static void avance(Context c, boolean v) { avance = v; c.getSharedPreferences("theme", Context.MODE_PRIVATE).edit().putBoolean("avance", v).apply(); }
    public static void animations(Context c, boolean v) { animations = v; c.getSharedPreferences("theme", Context.MODE_PRIVATE).edit().putBoolean("animations", v).apply(); }

    /** Police des titres (Bungee) en thème avancé, gras simple sinon. */
    public static Typeface titre() { return charge && avance ? titre : Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); }
    /** Police des boutons et des textes. */
    public static Typeface corps() { return charge && avance ? corps : Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); }
    /** Police des chiffres (BPM, temps, valeurs). */
    public static Typeface chiffres() { return charge && avance ? chiffres : Typeface.MONOSPACE; }
}
