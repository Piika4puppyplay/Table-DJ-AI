package fr.piika.pupdj.appli;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import fr.piika.pupdj.coeur.compo.Asset;
import fr.piika.pupdj.coeur.compo.ClasseurSons;
import fr.piika.pupdj.coeur.compo.DecoupeurAssets;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * Les assets de l'IA compositrice, rangés dans l'appli (index texte + sons en 16 bits mono).
 * Un son abîmé est sauté et noté au journal, jamais de plantage.
 */
public final class BibliothequeAssets {
    public static final int MAX = 400, MAX_SECONDES = 16;
    private final Moteur m; private final File dossier, index;
    private final List<Asset> assets = new ArrayList<>();
    public volatile String travail = "";

    BibliothequeAssets(Moteur m, File base) {
        this.m = m; dossier = new File(base, "assets"); dossier.mkdirs(); index = new File(dossier, "index.txt");
        try {
            if (index.exists()) {
                int i = 0;
                for (String l : new String(Moteur.lire(index), "UTF-8").split("\n")) {
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    try {
                        Asset a = Asset.depuisLigne(l); File f = new File(dossier, (i++) + ".pcm");
                        byte[] b = Moteur.lire(f); a.son = new float[b.length / 2];
                        ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
                        for (int k = 0; k < a.son.length; k++) a.son[k] = x.getShort(2 * k) / 32768f;
                        assets.add(a);
                    } catch (Exception e) { m.journal.attention(L.t("Assets"), L.t("Un son abîmé a été sauté.")); }
                }
            }
        } catch (IOException e) { m.journal.attention(L.t("Assets"), L.t("Index des assets illisible : on repart vide.")); }
    }

    public synchronized List<Asset> liste() { return new ArrayList<>(assets); }
    public synchronized int nombre(Asset.Type t) { int n = 0; for (Asset a : assets) if (a.type == t) n++; return n; }
    public synchronized int taille() { return assets.size(); }

    /** Réécrit tout (index + sons, numérotés dans l'ordre). */
    public synchronized void sauver() {
        try {
            File[] vieux = dossier.listFiles(); if (vieux != null) for (File f : vieux) if (f.getName().endsWith(".pcm")) f.delete();
            StringBuilder s = new StringBuilder("# assets 1\n");
            for (int i = 0; i < assets.size(); i++) {
                Asset a = assets.get(i); s.append(a.versLigne()).append('\n');
                ByteBuffer b = ByteBuffer.allocate(a.son.length * 2).order(ByteOrder.LITTLE_ENDIAN);
                for (float v : a.son) b.putShort((short) Math.max(-32767, Math.min(32767, Math.round(v * 32767))));
                Moteur.ecrireSur(new File(dossier, i + ".pcm"), b.array());
            }
            Moteur.ecrireSur(index, s.toString().getBytes("UTF-8"));
        } catch (IOException e) { m.journal.panne(L.t("Assets"), L.t("Assets non sauvegardés :") + " " + e.getMessage()); }
    }

    public synchronized void retirer(Asset a) { assets.remove(a); sauver(); }

    private synchronized boolean ajouter(Asset a) {
        if (assets.size() >= MAX) return false;
        if (a.son.length > Piste.FE * MAX_SECONDES) a.son = java.util.Arrays.copyOf(a.son, Piste.FE * MAX_SECONDES);
        assets.add(a); return true;
    }

    /** Lit tous les sons courts d'un dossier (sous-dossiers compris). Les morceaux de plus de 30 s sont laissés au découpeur. */
    public int ajouterDossier(Context c, Uri arbre, boolean libres) {
        List<Uri> fichiers = new ArrayList<>(); List<String> noms = new ArrayList<>();
        parcourir(c, arbre, DocumentsContract.getTreeDocumentId(arbre), 0, fichiers, noms);
        int ajoutes = 0, longs = 0;
        for (int i = 0; i < fichiers.size(); i++) {
            travail = L.t("Assets :") + " " + (i + 1) + "/" + fichiers.size();
            try {
                Piste p = Decodeur.decoder(c, fichiers.get(i), null);
                if (p.secondes() > 30) { longs++; continue; }
                Asset a = new Asset(); a.nom = noms.get(i); a.source = noms.get(i); a.libre = libres; a.son = p.mono();
                ClasseurSons.ranger(a, Piste.FE);
                if (!ajouter(a)) break;
                ajoutes++;
            } catch (Exception e) { m.journal.attention(L.t("Assets"), L.t("Son illisible, sauté :") + " " + noms.get(i)); }
        }
        travail = ""; sauver();
        if (longs > 0) m.journal.info(L.t("Assets"), longs + " " + L.t("morceau(x) de plus de 30 s laissé(s) de côté : utilise « Découper un morceau »."));
        return ajoutes;
    }

    /** Découpe un morceau entier (MP3…) en assets. */
    public int decouperMorceau(Context c, Uri u, boolean libre) throws IOException {
        travail = L.t("Lecture du morceau…");
        try {
            Piste p = Decodeur.decoder(c, u, pct -> travail = L.t("Décodage") + " " + pct + " %");
            travail = L.t("Analyse du tempo…"); Moteur.analyser(p);
            travail = L.t("Découpe en assets…");
            List<Asset> l = DecoupeurAssets.decouper(p, Decodeur.nom(c, u));
            int n = 0; for (Asset a : l) { a.libre = libre; if (ajouter(a)) n++; }
            sauver(); return n;
        } finally { travail = ""; }
    }

    private void parcourir(Context c, Uri arbre, String id, int niveau, List<Uri> l, List<String> noms) {
        if (niveau > 3 || l.size() >= MAX) return;
        Uri enfants = DocumentsContract.buildChildDocumentsUriUsingTree(arbre, id);
        try (Cursor k = c.getContentResolver().query(enfants, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (k == null) return;
            while (k.moveToNext()) {
                String did = k.getString(0), type = k.getString(1), nom = k.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(type)) parcourir(c, arbre, did, niveau + 1, l, noms);
                else if (type != null && (type.startsWith("audio/") || type.equals("application/ogg"))) { l.add(DocumentsContract.buildDocumentUriUsingTree(arbre, did)); noms.add(nom == null ? "son" : nom); }
            }
        }
    }
}
