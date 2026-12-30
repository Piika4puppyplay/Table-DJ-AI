package fr.piika.pupdj.appli.pages;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.vues.Neon;

/** Petites briques de mise en page partagées par les pages. */
final class Outils {
    private Outils() { }
    static LinearLayout ligne(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    static LinearLayout colonne(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static TextView texte(Context c, String s, int couleur, float taille) {
        TextView t = new TextView(c); t.setText(s); t.setTextColor(couleur); t.setTextSize(taille);
        t.setTypeface(android.graphics.Typeface.MONOSPACE); return t;
    }
    static TextView titre(Context c, String s, int couleur) {
        TextView t = texte(c, s, couleur, 15); t.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        t.setPadding(0, Neon.dpi(c, 10), 0, Neon.dpi(c, 4)); return t;
    }
    static ScrollView defilant(Context c, View contenu) {
        ScrollView s = new ScrollView(c); s.setFillViewport(true);
        int p = Neon.dpi(c, 8); contenu.setPadding(p, p, p, p); s.addView(contenu); return s;
    }
    static LinearLayout panneau(Context c) {
        LinearLayout l = colonne(c);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Neon.PANNEAU); g.setCornerRadius(Neon.dp(c, 10)); g.setStroke(Neon.dpi(c, 1), Neon.BORD);
        l.setBackground(g); int p = Neon.dpi(c, 6); l.setPadding(p, p, p, p); return l;
    }
    static LinearLayout.LayoutParams poids(float p) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, p); lp.setMargins(4, 4, 4, 4); return lp; }
}
