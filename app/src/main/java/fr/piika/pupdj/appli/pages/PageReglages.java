package fr.piika.pupdj.appli.pages;

import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.*;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import java.io.*;
import java.util.List;

/** Réglages : langue (fichiers .puplang ajoutés par l'utilisateur) et à propos. */
public final class PageReglages implements Page {
    private final View vue;

    public PageReglages(MainActivity a) {
        LinearLayout c = Outils.colonne(a);
        c.addView(Outils.titre(a, L.t("LANGUE"), Neon.CYAN));
        c.addView(Outils.texte(a, L.t("Langue actuelle :") + " " + L.nom(), Neon.TEXTE, 12));
        LinearLayout l = Outils.ligne(a);
        l.addView(new BoutonNeon(a, "Français", Neon.CYAN).action(() -> { Session.langue(a, ""); L.francais(); a.construire(); }));
        List<File> langues = Langues.liste(a);
        for (File f : langues) {
            String nom = Langues.nom(f);
            l.addView(new BoutonNeon(a, nom, Neon.CYAN).action(() -> { Session.langue(a, f.getName()); Langues.appliquerChoix(a); a.construire(); })
                    .actionLongue(() -> a.confirmer(L.t("Retirer cette langue ?"), nom, () -> { if (f.delete()) { Session.langue(a, ""); L.francais(); a.construire(); } })));
        }
        HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); c.addView(h);
        LinearLayout l2 = Outils.ligne(a);
        l2.addView(new BoutonNeon(a, L.t("Ajouter une langue (.puplang)"), Neon.CYAN).action(() -> a.ouvrirFichier(new String[]{"text/plain", "application/octet-stream", "*/*"}, u -> {
            try {
                L.Fichier f = Langues.ajouter(a, a.lireUri(u, 2 << 20)); Langues.appliquerChoix(a); a.construire();
                a.message(f.nom + " : " + f.traductions.size() + " " + L.t("textes traduits") + (f.refus.isEmpty() ? "" : " · " + f.refus.size() + " " + L.t("lignes ignorées") + " (" + f.refus.get(0) + ")"));
            } catch (IOException e) { a.message(L.t("Langue refusée :") + " " + e.getMessage()); }
        })));
        l2.addView(new BoutonNeon(a, L.t("Exporter le modèle à traduire"), Neon.CYAN).action(() -> a.creerFichier("modele-langue.puplang", "text/plain", u -> {
            try (InputStream in = a.getAssets().open("modele-langue.puplang")) { a.ecrireUri(u, Moteur.lireTout(in, 4 << 20)); a.message(L.t("Modèle exporté : traduis la partie à droite de chaque « = ».")); }
            catch (IOException e) { a.message(e.getMessage()); }
        })));
        c.addView(l2);
        c.addView(Outils.texte(a, L.t("Format : une ligne par texte, « texte français = traduction ». Ligne « # nom: Ma langue » pour le nom. Un texte non traduit reste en français."), Neon.GRIS, 11));

        c.addView(Outils.titre(a, L.t("À PROPOS"), Neon.GRIS));
        String v = "?"; try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignore) { }
        c.addView(Outils.texte(a, "Table DJ " + v + "\n"
                + L.t("Aucune permission internet : rien ne sort du téléphone, l'IA apprend sur place.") + "\n"
                + L.t("Modules séparés : moteur audio, analyse (tempo, tonalité, mélodie), IA mélodie, IA mémoire de mix, interface.") + "\n"
                + L.t("Le cœur (sans Android) est prêt à être porté sous PuppyOS."), Neon.TEXTE, 12));
        vue = Outils.defilant(a, c);
    }

    @Override public View vue() { return vue; }
}
