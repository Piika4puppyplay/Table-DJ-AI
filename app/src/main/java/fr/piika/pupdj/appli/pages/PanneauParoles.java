package fr.piika.pupdj.appli.pages;

import android.text.InputType;
import android.widget.*;
import fr.piika.pupdj.appli.Apercu;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.VoixTelephone;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.compo.Paroles;
import fr.piika.pupdj.coeur.langue.L;

/** Paroles facultatives : tu les écris, puis ta voix au micro ou une voix du téléphone les chante sur le morceau. */
final class PanneauParoles {
    final LinearLayout vue; private final MainActivity a; private final EditText texte; private final TextView etat; private final BoutonNeon micro;
    /** La voix prête à chanter (stéréo 44,1 kHz), ou null = pas de paroles. */
    volatile short[] voix; private float hauteur = 1f;

    PanneauParoles(MainActivity a) {
        this.a = a;
        vue = Outils.panneau(a, Neon.ROSE);
        vue.addView(Outils.titre(a, "🎤 " + L.t("PAROLES (facultatif)"), Neon.ROSE));
        vue.addView(Outils.texte(a, L.t("Écris tes paroles, puis choisis la voix : la tienne au micro (lis ou chante les paroles), ou une voix du téléphone qui les lit. La voix chante ensuite le thème pendant la pause et le second drop. Sans voix, le morceau reste instrumental."), Neon.GRIS, 11));
        texte = new EditText(a); texte.setTextColor(Neon.TEXTE); texte.setHintTextColor(Neon.GRIS); texte.setTextSize(14); texte.setMinLines(2);
        texte.setHint(L.t("Tes paroles…")); texte.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        vue.addView(texte);
        LinearLayout l = Outils.ligne(a);
        micro = new BoutonNeon(a, "", Neon.ROSE).action(this::micro);
        l.addView(micro);
        l.addView(new BoutonNeon(a, "🤖 " + L.t("Voix du téléphone"), Neon.ROSE).action(() -> a.choisir(L.t("Voix"), new String[]{L.t("Grave"), L.t("Normale"), L.t("Aiguë")}, i -> { hauteur = i == 0 ? 0.7f : i == 1 ? 1f : 1.35f; telephone(); })));
        l.addView(new BoutonNeon(a, "▶ " + L.t("Écouter la voix"), Neon.VERT).action(() -> { if (voix != null) Apercu.jouer(voix); }));
        l.addView(new BoutonNeon(a, L.t("Sans paroles"), Neon.GRIS).action(() -> { voix = null; maj(); }));
        HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); vue.addView(h);
        etat = Outils.texte(a, "", Neon.TEXTE, 12); vue.addView(etat);
        maj();
    }

    String paroles() { return texte.getText().toString().trim(); }
    /** Finesse de découpe d'après les paroles : beaucoup de syllabes = découpe plus fine. */
    double finesse() { int s = Paroles.syllabes(paroles()); return s == 0 ? 0.5 : Math.min(0.9, 0.35 + s / 60.0); }

    private void micro() {
        if (a.moteur.micro.enregistre()) { voix = a.moteur.micro.arreter(); if (voix.length < 4410) voix = null; maj(); return; }
        a.demanderMicro(() -> { if (!a.moteur.micro.demarrer(true)) a.message(L.t("Micro indisponible.")); maj(); });
    }

    private void telephone() {
        String t = paroles(); if (t.isEmpty()) { a.message(L.t("Écris d'abord tes paroles.")); return; }
        etat.setText("⏳ " + L.t("La voix du téléphone lit tes paroles…"));
        VoixTelephone.lire(a, t, hauteur, v -> a.surUi(() -> { voix = v; maj(); }), e -> a.surUi(() -> { a.message(L.t(e)); maj(); }));
    }

    void maj() {
        boolean enr = a.moteur.micro.enregistre();
        micro.texte(enr ? "■ " + L.t("Arrêter l'enregistrement") : "🎙 " + L.t("Enregistrer au micro")); micro.allume(enr);
        short[] v = voix;
        etat.setText(enr ? "🔴 " + L.t("Enregistrement… lis ou chante tes paroles") : v == null ? L.t("Pas de voix : morceau instrumental.") : String.format(L.t("Voix prête : %.1f s."), v.length / 2 / 44100.0));
    }
}
