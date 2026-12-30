package fr.piika.pupdj.appli.pages;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.vues.Fonds;
import fr.piika.pupdj.appli.vues.Neon;
import fr.piika.pupdj.appli.vues.Theme;

/** Petites briques de mise en page partagées par les pages. */
final class Outils {
    private Outils() { }
    static LinearLayout ligne(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    static LinearLayout colonne(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static TextView texte(Context c, String s, int couleur, float taille) {
        TextView t = new TextView(c); t.setText(s); t.setTextColor(couleur); t.setTextSize(taille);
        t.setTypeface(Theme.corps()); return t;
    }
    static TextView titre(Context c, String s, int couleur) {
        TextView t = texte(c, s, couleur, Theme.avance() ? 14 : 15); t.setTypeface(Theme.titre());
        if (Theme.avance()) t.setShadowLayer(Neon.dp(c, 8), 0, 0, couleur);
        t.setPadding(0, Neon.dpi(c, 10), 0, Neon.dpi(c, 4)); return t;
    }
    static ScrollView defilant(Context c, View contenu) {
        ScrollView s = new ScrollView(c); s.setFillViewport(true);
        int p = Neon.dpi(c, 8); contenu.setPadding(p, p, p, p); s.addView(contenu); return s;
    }
    static LinearLayout panneau(Context c) { return panneau(c, Neon.VIOLET); }
    static LinearLayout panneau(Context c, int couleur) {
        LinearLayout l = colonne(c);
        l.setBackground(Fonds.panneau(c, couleur)); int p = Neon.dpi(c, Theme.avance() ? 12 : 6); l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); int m = Neon.dpi(c, Theme.avance() ? 4 : 2); lp.setMargins(0, m, 0, m); l.setLayoutParams(lp);
        return l;
    }
    static LinearLayout.LayoutParams poids(float p) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, p); lp.setMargins(4, 4, 4, 4); return lp; }
}
