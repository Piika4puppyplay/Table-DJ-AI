package fr.piika.pupdj.appli.pages;

import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.View;
import android.widget.*;
import fr.piika.pupdj.appli.MainActivity;
import fr.piika.pupdj.appli.Page;
import fr.piika.pupdj.appli.Session;
import fr.piika.pupdj.appli.vues.*;
import fr.piika.pupdj.coeur.langue.L;
import java.io.File;
import java.util.*;

/** Musique : dossiers sauvegardés (accès donné une fois, gardé), fichiers, et enregistrements du mix. */
public final class PageBibliotheque implements Page {
    private final MainActivity a; private final View vue; private final LinearLayout liste, enreg;

    public PageBibliotheque(MainActivity a) {
        this.a = a;
        LinearLayout c = Outils.colonne(a);
        LinearLayout h = Outils.ligne(a);
        h.addView(new BoutonNeon(a, L.t("+ Ajouter un dossier"), Neon.CYAN).action(() -> a.ouvrirDossier(u -> {
            List<String> d = Session.dossiers(a); if (!d.contains(u.toString())) d.add(u.toString()); Session.dossiers(a, d); remplir();
        })));
        h.addView(new BoutonNeon(a, L.t("Ouvrir un fichier"), Neon.CYAN).action(() -> a.ouvrirFichier(MainActivity.TYPES_AUDIO, this::choisirPlatine)));
        c.addView(h);
        liste = Outils.colonne(a); c.addView(liste);
        c.addView(Outils.titre(a, L.t("MES ENREGISTREMENTS"), Neon.ROSE));
        enreg = Outils.colonne(a); c.addView(enreg);
        vue = Outils.defilant(a, c);
        remplir();
    }

    private void remplir() {
        liste.removeAllViews();
        List<String> d = Session.dossiers(a);
        if (d.isEmpty()) liste.addView(Outils.texte(a, L.t("Aucun dossier. Ajoute ton dossier de musique : il restera accessible à chaque lancement."), Neon.GRIS, 12));
        for (String s : d) {
            Uri arbre = Uri.parse(s);
            LinearLayout l = Outils.ligne(a);
            l.addView(new BoutonNeon(a, "📁 " + nomDossier(arbre), Neon.CYAN).action(() -> parcourir(arbre, DocumentsContract.getTreeDocumentId(arbre))));
            l.addView(new BoutonNeon(a, "✕", Neon.ROUGE).action(() -> a.confirmer(L.t("Retirer ce dossier de la liste ?"), L.t("Les fichiers ne sont pas supprimés."), () -> {
                List<String> d2 = Session.dossiers(a); d2.remove(s); Session.dossiers(a, d2);
                try { a.getContentResolver().releasePersistableUriPermission(arbre, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignore) { }
                remplir(); })));
            liste.addView(l);
        }
        enreg.removeAllViews();
        File[] f = a.dossierEnregistrements().listFiles((x, n) -> n.endsWith(".wav"));
        if (f == null || f.length == 0) { enreg.addView(Outils.texte(a, L.t("Aucun enregistrement. Touche ⏺ REC sur la table."), Neon.GRIS, 12)); return; }
        Arrays.sort(f, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
        for (File x : f) {
            LinearLayout l = Outils.ligne(a);
            l.addView(Outils.texte(a, x.getName() + String.format("  %.1f Mo  ", x.length() / 1e6), Neon.TEXTE, 12));
            l.addView(new BoutonNeon(a, L.t("Enregistrer sous…"), Neon.ROSE).action(() -> a.creerFichier(x.getName(), "audio/wav", u -> {
                a.moteur.travail.execute(() -> { try { a.copierVersUri(x, u); a.surUi(() -> a.message(L.t("Copié."))); } catch (Exception e) { a.surUi(() -> a.message(e.getMessage())); } });
            })));
            l.addView(new BoutonNeon(a, L.t("Charger"), Neon.ROSE).action(() -> choisirPlatine(Uri.fromFile(x))));
            l.addView(new BoutonNeon(a, "🗑", Neon.ROUGE).action(() -> a.confirmer(L.t("Supprimer cet enregistrement ?"), x.getName(), () -> { if (!x.delete()) a.message(L.t("Suppression impossible.")); remplir(); })));
            enreg.addView(l);
        }
    }

    private String nomDossier(Uri arbre) {
        String id = DocumentsContract.getTreeDocumentId(arbre); int i = id.lastIndexOf(':'), j = id.lastIndexOf('/');
        String n = id.substring(Math.max(i, j) + 1); return n.isEmpty() ? id : n;
    }

    /** Liste un dossier (et ses sous-dossiers) dans une fenêtre. */
    private void parcourir(Uri arbre, String docId) {
        List<String> noms = new ArrayList<>(); List<Uri> uris = new ArrayList<>(); List<Boolean> dossier = new ArrayList<>();
        Uri enfants = DocumentsContract.buildChildDocumentsUriUsingTree(arbre, docId);
        try (Cursor k = a.getContentResolver().query(enfants, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (k != null) while (k.moveToNext()) {
                String id = k.getString(0), nom = k.getString(1), type = k.getString(2);
                boolean d = DocumentsContract.Document.MIME_TYPE_DIR.equals(type);
                if (!d && (type == null || !(type.startsWith("audio/") || type.equals("application/ogg")))) continue;
                noms.add((d ? "📁 " : "♪ ") + nom); uris.add(DocumentsContract.buildDocumentUriUsingTree(arbre, id)); dossier.add(d);
            }
        } catch (Exception e) { a.message(L.t("Dossier inaccessible : redonne l'accès avec « + Ajouter un dossier ».")); return; }
        if (noms.isEmpty()) { a.message(L.t("Aucun fichier audio dans ce dossier.")); return; }
        Integer[] ordre = new Integer[noms.size()]; for (int i = 0; i < ordre.length; i++) ordre[i] = i;
        Arrays.sort(ordre, (x, y) -> dossier.get(x) != dossier.get(y) ? (dossier.get(x) ? -1 : 1) : noms.get(x).compareToIgnoreCase(noms.get(y)));
        String[] t = new String[ordre.length]; for (int i = 0; i < t.length; i++) t[i] = noms.get(ordre[i]);
        a.choisir(nomDossier(arbre), t, i -> {
            int k = ordre[i];
            if (dossier.get(k)) parcourir(arbre, DocumentsContract.getDocumentId(uris.get(k))); else choisirPlatine(uris.get(k));
        });
    }

    private void choisirPlatine(Uri u) {
        String[] n = new String[4];
        for (int i = 0; i < 4; i++) n[i] = L.t("Platine") + " " + (i + 1) + (a.moteur.table.platines[i].lecture ? " (" + L.t("joue") + ")" : "");
        a.choisir(L.t("Charger sur…"), n, i -> { a.chargerSurPlatine(i, u, 0, 0, 0); a.montrer(0); });
    }

    @Override public View vue() { remplirSiChange(); return vue; }
    private long dernier; private void remplirSiChange() { long now = System.currentTimeMillis(); if (now - dernier > 1000) { dernier = now; remplir(); } }
}
