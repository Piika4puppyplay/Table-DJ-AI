package fr.piika.pupdj.appli;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.ia.CarnetAvis;
import fr.piika.pupdj.coeur.langue.L;

/**
 * La petite fenêtre d'avis, en bas de l'écran, qui ne bloque rien : le mix continue.
 * Deux boutons (j'ai kiffé / erreur). Sans réponse, elle se ferme seule après 25 s
 * et le moment reste dans SET IA › À écouter, sans aucune conséquence.
 */
final class PopupAvis {
    private final MainActivity a; private final FrameLayout cadre; private View vue;
    private final Runnable fermer = this::cacher;

    PopupAvis(MainActivity a, FrameLayout cadre) { this.a = a; this.cadre = cadre; }

    void montrer(CarnetAvis.Entree e) {
        cacher();
        LinearLayout p = new LinearLayout(a); p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(Fonds.panneau(a, Neon.ROSE)); int pad = Neon.dpi(a, 14); p.setPadding(pad, pad, pad, pad);
        p.setElevation(Neon.dp(a, 12)); p.setClickable(true);
        boolean pad_ = e.genre == CarnetAvis.Genre.PAD;
        TextView t = new TextView(a); t.setTextColor(Neon.TEXTE); t.setTextSize(14); t.setTypeface(Theme.corps());
        boolean geste = e.genre == CarnetAvis.Genre.GESTE;
        t.setText(geste ? "🤖 " + L.t("J'ai tenté un geste :") + " " + AvisIA.nomGeste(e.style) + "\n« " + e.titreA + " »\n" + L.t("C'était bien, ou une erreur ?") : pad_ ? "🤖 " + L.t("J'ai lancé un pad toute seule :") + " " + e.titreA + "\n" + L.t("Tu as kiffé, ou c'était une erreur de le mettre ici ?")
                : "🤖 " + L.t("Je ne suis pas sûre de cet enchaînement :") + "\n« " + e.titreA + " » → « " + e.titreB + " »\n" + L.t("Ce que j'ai entendu :") + " " + e.raisons);
        p.addView(t);
        LinearLayout l = new LinearLayout(a); l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(new BoutonNeon(a, "😍 " + L.t("J'ai kiffé"), Neon.VERT).action(() -> { a.moteur.avis.repondre(e, true); cacher(); }), poids());
        l.addView(new BoutonNeon(a, pad_ || geste ? "✖ " + L.t("Erreur") : "👎 " + L.t("Pas terrible"), Neon.ROUGE).action(() -> { a.moteur.avis.repondre(e, false); cacher(); }), poids());
        l.addView(new BoutonNeon(a, L.t("Plus tard"), Neon.GRIS).action(this::cacher));
        p.addView(l);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); int m = Neon.dpi(a, 10); lp.setMargins(m, m, m, m);
        cadre.addView(p, lp); vue = p;
        if (Theme.animations()) { p.setTranslationY(Neon.dp(a, 200)); p.animate().translationY(0).setDuration(250).start(); }
        p.postDelayed(fermer, 25_000);
    }

    void cacher() { if (vue != null) { vue.removeCallbacks(fermer); cadre.removeView(vue); vue = null; } }

    private static LinearLayout.LayoutParams poids() { return new LinearLayout.LayoutParams(0, -2, 1); }
}
