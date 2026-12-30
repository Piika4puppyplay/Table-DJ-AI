package fr.piika.pupdj.appli.pages;

import android.widget.*;
import fr.piika.pupdj.appli.Apercu;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.compo.Asset;
import fr.piika.pupdj.coeur.langue.L;
import java.util.List;

/** Le dossier d'assets de l'IA compositrice : ajouter, découper un morceau, écouter, corriger, marquer libre de droits. */
final class PanneauAssets {
    final LinearLayout vue; private final MainActivity a; private final TextView resume; private final LinearLayout liste; private int signature = -1;

    PanneauAssets(MainActivity a) {
        this.a = a;
        vue = Outils.panneau(a, Neon.VERT);
        vue.addView(Outils.titre(a, "📦 " + L.t("ASSETS DE L'IA"), Neon.VERT));
        vue.addView(Outils.texte(a, L.t("Donne-lui tes sons : l'IA reconnaît seule ce que c'est (grosse caisse, caisse claire, charley, basse, mélodie, voix, effet, boucle), leur tempo et leur style. Elle les utilise dans ses morceaux. Elle n'APPREND que sur les sons que tu marques libres de droits."), Neon.GRIS, 11));
        LinearLayout l = Outils.ligne(a);
        l.addView(new BoutonNeon(a, "📂 " + L.t("Ajouter un dossier de sons"), Neon.VERT).action(() -> a.ouvrirDossier(u -> demanderLibre(libre -> a.moteur.travail.execute(() -> {
            int n = a.moteur.assets.ajouterDossier(a, u, libre);
            a.surUi(() -> { a.message(n + " " + L.t("son(s) ajouté(s) et reconnus.")); signature = -1; });
        })))));
        l.addView(new BoutonNeon(a, "✂ " + L.t("Découper un morceau (MP3…)"), Neon.VERT).action(() -> a.ouvrirFichier(MainActivity.TYPES_AUDIO, u -> demanderLibre(libre -> a.moteur.travail.execute(() -> {
            try { int n = a.moteur.assets.decouperMorceau(a, u, libre); a.surUi(() -> { a.message(n + " " + L.t("asset(s) découpé(s) dans le morceau.")); signature = -1; }); }
            catch (Exception e) { a.surUi(() -> a.message(L.t("Découpe impossible :") + " " + e.getMessage())); }
        })))));
        l.addView(new BoutonNeon(a, "📚 " + L.t("Apprendre des boucles libres"), Neon.JAUNE).action(this::apprendre));
        HorizontalScrollView h = new HorizontalScrollView(a); h.addView(l); vue.addView(h);
        resume = Outils.texte(a, "", Neon.TEXTE, 12); vue.addView(resume);
        liste = Outils.colonne(a); vue.addView(liste);
    }

    private void demanderLibre(java.util.function.Consumer<Boolean> suite) {
        a.choisir(L.t("Ces sons sont-ils libres de droits ?"), new String[]{L.t("Oui, libres de droits (l'IA peut apprendre dessus)"), L.t("Non ou je ne sais pas (utilisés seulement, jamais appris)")}, i -> suite.accept(i == 0));
    }

    private void apprendre() {
        int ok = 0, refus = 0;
        for (Asset x : a.moteur.assets.liste()) if (x.type == Asset.Type.BOUCLE) { if (a.moteur.compositrice.apprendreBoucle(x) == null) ok++; else refus++; }
        if (ok > 0) a.moteur.sauverCompositrice();
        a.message(ok == 0 ? L.t("Aucune boucle libre de droits avec un tempo : rien appris.") : String.format(L.t("Rythmes appris sur %d boucle(s) libre(s) ; %d autre(s) seulement utilisable(s)."), ok, refus));
    }

    void rafraichir() {
        var b = a.moteur.assets; String t = b.travail;
        StringBuilder s = new StringBuilder();
        if (!t.isEmpty()) s.append("⏳ ").append(t).append('\n');
        s.append(b.taille()).append(' ').append(L.t("son(s)")).append(" : ");
        for (Asset.Type ty : Asset.Type.values()) { int n = b.nombre(ty); if (n > 0) s.append(L.t(Asset.NOMS_TYPES[ty.ordinal()])).append(' ').append(n).append(" · "); }
        if (!s.toString().contentEquals(resume.getText())) resume.setText(s.toString());
        List<Asset> l = b.liste(); int sig = l.size() * 31 + (l.isEmpty() ? 0 : l.get(l.size() - 1).nom.hashCode());
        for (Asset x : l) sig = sig * 7 + x.type.ordinal() + (x.libre ? 1 : 0);
        if (sig == signature) return;
        signature = sig; liste.removeAllViews();
        for (int i = Math.max(0, l.size() - 40); i < l.size(); i++) {
            Asset x = l.get(i);
            String txt = (x.libre ? "🟢 " : "⚪ ") + L.t(Asset.NOMS_TYPES[x.type.ordinal()]) + " · " + x.nom + " · " + L.t(x.style.nom) + (x.bpm > 0 ? String.format(" · %.0f BPM", x.bpm) : "");
            liste.addView(new BoutonNeon(a, txt, x.libre ? Neon.VERT : Neon.GRIS).action(() -> Apercu.jouer(stereo(x.son))).actionLongue(() -> menu(x)));
        }
        if (l.size() > 40) liste.addView(Outils.texte(a, L.t("(les 40 derniers ; 🟢 = libre de droits)"), Neon.GRIS, 11));
    }

    private void menu(Asset x) {
        a.choisir(x.nom, new String[]{L.t("Écouter"), L.t("Corriger le type…"), x.libre ? L.t("Marquer : PAS libre de droits") : L.t("Marquer : libre de droits"), L.t("Retirer")}, i -> {
            switch (i) {
                case 0: Apercu.jouer(stereo(x.son)); break;
                case 1: {
                    String[] n = new String[Asset.NOMS_TYPES.length]; for (int k = 0; k < n.length; k++) n[k] = L.t(Asset.NOMS_TYPES[k]);
                    a.choisir(L.t("Ce son est…"), n, k -> { x.type = Asset.Type.values()[k]; x.typeImpose = true; a.moteur.assets.sauver(); signature = -1; });
                    break;
                }
                case 2: x.libre = !x.libre; a.moteur.assets.sauver(); signature = -1; break;
                default: a.moteur.assets.retirer(x); signature = -1;
            }
        });
    }

    static short[] stereo(float[] m) {
        short[] s = new short[m.length * 2];
        for (int i = 0; i < m.length; i++) { short v = (short) Math.max(-32767, Math.min(32767, Math.round(m[i] * 32767))); s[2 * i] = v; s[2 * i + 1] = v; }
        return s;
    }
}
