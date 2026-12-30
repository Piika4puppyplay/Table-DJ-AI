package fr.piika.pupdj.appli.pages;

import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.lumiere.ReglagesLumiere;

/**
 * Réglages → Personnaliser : lumières et mode FESTIVAL.
 * Téléphone : torche, écran qui clignote, plein écran discothèque, RGB au rythme, strobo.
 * Matériel : boîtier DMX USB (projecteur RGB, machine à fumée) et écran vidéo en plus.
 * Ce qui n'est pas branché reste grisé, avec la raison ; MODE FESTIVAL grisé sans aucun matériel.
 */
final class PanneauLumieres {
    static boolean ouvert;
    private final MainActivity a; final LinearLayout vue;
    private final BoutonNeon festival, torche, fumee, video; private final TextView etat;
    private final Runnable maj;

    PanneauLumieres(MainActivity a) {
        this.a = a; ReglagesLumiere r = a.moteur.lumieres.reglages; var lu = a.moteur.lumieres;
        vue = Outils.panneau(a, Neon.JAUNE);
        vue.addView(Outils.titre(a, "✨ " + L.t("LUMIÈRES ET MODE FESTIVAL"), Neon.JAUNE));
        festival = new BoutonNeon(a, "🎪 " + L.t("MODE FESTIVAL"), Neon.ROSE).action(this::festival);
        vue.addView(festival, new LinearLayout.LayoutParams(-1, Neon.dpi(a, 54)));

        vue.addView(Outils.texte(a, L.t("Téléphone"), Neon.GRIS, 11));
        LinearLayout l1 = Outils.ligne(a);
        torche = bascule("🔦 " + L.t("Torche"), r.torche, v -> r.torche = v);
        l1.addView(torche);
        l1.addView(bascule("📱 " + L.t("Écran qui clignote"), r.ecran, v -> r.ecran = v));
        l1.addView(bascule("🌈 " + L.t("RGB au rythme"), r.rgb, v -> r.rgb = v));
        l1.addView(bascule("⚡ " + L.t("Stroboscope"), r.strobo, v -> r.strobo = v));
        l1.addView(bascule("🤖 " + L.t("L'IA gère les lumières"), r.iaGere, v -> r.iaGere = v));
        vue.addView(defile(l1));
        LinearLayout l2 = Outils.ligne(a);
        l2.addView(new BoutonNeon(a, "🪩 " + L.t("Plein écran DISCOTHÈQUE"), Neon.VIOLET).action(a::discotheque));
        l2.addView(choixStrobo());
        l2.addView(choix(L.t("Intensité"), new int[]{25, 50, 80, 100}, (int) Math.round(r.intensite * 100), " %", v -> r.intensite = v / 100.0));
        vue.addView(defile(l2));

        vue.addView(Outils.texte(a, L.t("Matériel"), Neon.GRIS, 11));
        LinearLayout l3 = Outils.ligne(a);
        fumee = bascule("💨 " + L.t("Machine à fumée"), r.fumee, v -> r.fumee = v);
        video = new BoutonNeon(a, "", Neon.CYAN).action(() -> a.ecranFestival.basculer());
        l3.addView(fumee); l3.addView(video);
        l3.addView(new BoutonNeon(a, "🔍 " + L.t("Chercher le matériel"), Neon.GRIS).action(() -> { lu.chercherMateriel(); majEtat(); }));
        int[] adr = new int[64]; for (int i = 0; i < 64; i++) adr[i] = i + 1;
        l3.addView(choix(L.t("DMX projecteur RGB"), adr, r.adresseRgb, "", v -> r.adresseRgb = v));
        l3.addView(choix(L.t("DMX fumée"), adr, r.adresseFumee, "", v -> r.adresseFumee = v));
        vue.addView(defile(l3));
        etat = Outils.texte(a, "", Neon.CYAN, 11); vue.addView(etat);
        vue.addView(Outils.texte(a, L.t("Tout est éteint au départ (batterie). L'IA gère : couleurs froides au calme, une couleur par mesure qui pulse sur la grosse caisse, strobo qui accélère pendant la montée d'un enchaînement, rafale de flashs au drop, et une courte bouffée de fumée (jamais deux en moins de 90 s). Sans l'IA, le RGB suit simplement le rythme et le strobo se tient à la main dans le plein écran. Matériel : boîtier DMX USB type ENTTEC Pro branché en USB-C (projecteur RGB sur 3 canaux, fumée sur 1 canal) et écran en plus (HDMI, USB-C ou sans fil) pour les visuels. Pas encore essayé avec du vrai matériel. ⚠ Les flashs peuvent déclencher une crise chez les personnes photosensibles (épilepsie) : 3 flashs par seconde au plus par défaut (seuil des règles d'accessibilité). Plus rapide seulement après un avertissement, et jamais plus de 8."), Neon.GRIS, 11));
        maj = new Runnable() { public void run() { if (vue.isAttachedToWindow()) { majEtat(); vue.postDelayed(this, 1000); } } };
        vue.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(android.view.View v) { lu.chercherMateriel(); vue.post(maj); }
            public void onViewDetachedFromWindow(android.view.View v) { }
        });
        majEtat();
    }

    private void majEtat() {
        var lu = a.moteur.lumieres; var ef = a.ecranFestival;
        boolean dmx = lu.dmxBranche(), ecran = ef.disponible();
        griser(torche, lu.torcheDispo() ? null : L.t("Pas de flash sur ce téléphone."));
        griser(fumee, dmx ? null : L.t("Branche un boîtier DMX USB et la machine à fumée."));
        video.texte("🖥 " + L.t("Écran vidéo festival")); video.allume(ef.affiche());
        griser(video, ecran ? null : L.t("Aucun écran en plus : branche une télé ou un vidéoprojecteur (HDMI, USB-C) ou un écran sans fil."));
        griser(festival, dmx || ecran ? null : L.t("Aucun matériel de festival branché (boîtier DMX USB ou écran en plus). Les lumières du téléphone restent juste en dessous."));
        festival.allume(dmx || ecran ? enFestival() : false);
        android.view.Display d = ef.ecran();
        String e = "🔦 " + (lu.torcheDispo() ? L.t("torche prête") : L.t("pas de torche")) + "  ·  🎛 " + L.t(lu.etatDmx()) + "  ·  🖥 " + (d == null ? L.t("pas d'écran en plus") : d.getName());
        if (!e.contentEquals(etat.getText())) etat.setText(e);
    }

    private boolean enFestival() { var r = a.moteur.lumieres.reglages; return r.iaGere && r.rgb && r.strobo && (!a.moteur.lumieres.dmxBranche() || r.fumee) && (!a.ecranFestival.disponible() || a.ecranFestival.affiche()); }

    /** MODE FESTIVAL : tout le matériel branché, l'IA aux commandes. Ce qui manque reste coupé. */
    private void festival() {
        var lu = a.moteur.lumieres; var r = lu.reglages; boolean on = !enFestival();
        r.iaGere = true; r.rgb = on; r.strobo = on; if (lu.dmxBranche()) r.fumee = on;
        if (a.ecranFestival.disponible() && a.ecranFestival.affiche() != on) a.ecranFestival.basculer();
        lu.sauver(); a.construire();
        a.message(on ? L.t("Mode festival : l'IA prend les lumières.") : L.t("Mode festival coupé."));
    }

    private static void griser(BoutonNeon b, String raison) { if (raison == null ? b.raisonGrise() != null : !raison.equals(b.raisonGrise())) b.grise(raison); }

    interface SurBool { void v(boolean x); }
    private BoutonNeon bascule(String nom, boolean depart, SurBool s) {
        BoutonNeon b = new BoutonNeon(a, nom, Neon.JAUNE); b.allume(depart);
        b.action(() -> { if (b.raisonGrise() != null) return; boolean n = !b.allume(); b.allume(n); s.v(n); a.moteur.lumieres.sauver(); });
        return b;
    }
    interface SurInt { void v(int x); }
    private BoutonNeon choix(String nom, int[] valeurs, int depart, String unite, SurInt s) {
        BoutonNeon b = new BoutonNeon(a, nom + "\n" + depart + unite, Neon.JAUNE);
        String[] t = new String[valeurs.length]; for (int i = 0; i < t.length; i++) t[i] = valeurs[i] + unite;
        b.action(() -> a.choisir(nom, t, i -> { s.v(valeurs[i]); b.texte(nom + "\n" + valeurs[i] + unite); a.moteur.lumieres.sauver(); }));
        return b;
    }
    /** Vitesse du strobo : jusqu'à 3 flashs/s sans question ; au-dessus, avertissement à accepter. */
    private BoutonNeon choixStrobo() {
        var r = a.moteur.lumieres.reglages; int[] v = {1, 2, 3, 4, 6, 8}; String nom = L.t("Strobo max"), u = " " + L.t("flashs/s");
        BoutonNeon b = new BoutonNeon(a, nom + "\n" + (int) r.stroboMax + u, Neon.JAUNE);
        String[] t = new String[v.length]; for (int i = 0; i < v.length; i++) t[i] = v[i] + u + (v[i] > 3 ? " ⚠" : "");
        b.action(() -> a.choisir(nom, t, i -> {
            Runnable ok = () -> { r.stroboMax = v[i]; b.texte(nom + "\n" + v[i] + u); a.moteur.lumieres.sauver(); };
            if (v[i] <= ReglagesLumiere.STROBO_SUR) ok.run();
            else a.confirmer("⚠ " + L.t("Flashs rapides : risque pour la santé"),
                    L.t("Au-dessus de 3 flashs par seconde, les flashs peuvent déclencher une crise chez les personnes photosensibles (épilepsie), surtout en plein écran et dans le noir. Ne l'utilise que si toutes les personnes présentes sont prévenues. Continuer ?"),
                    () -> { a.moteur.lumieres.accepterStroboRapide(); ok.run(); });
        }));
        return b;
    }

    private HorizontalScrollView defile(LinearLayout l) { HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); return h; }
}
