package fr.piika.pupdj.appli;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import fr.piika.pupdj.appli.pages.*;
import fr.piika.pupdj.appli.vues.BoutonNeon;
import fr.piika.pupdj.appli.vues.Neon;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * L'écran principal : la barre d'onglets et la page affichée. Ne contient
 * aucune logique de mix : elle est dans le moteur et dans chaque page.
 */
public class MainActivity extends Activity {
    public interface SurUri { void recu(Uri u); }
    private final Map<Integer, SurUri> attentes = new HashMap<>(); private int prochainCode = 100;
    private final Handler ui = new Handler(Looper.getMainLooper());
    public Moteur moteur;
    private FrameLayout conteneur; private Page[] pages; private BoutonNeon[] onglets; private int pageActive = -1;
    private TextView barreEtat; private PopupAvis popup; private View fond; private FrameLayout cadre, disco;
    public EcranFestival ecranFestival;
    private final Runnable tic = new Runnable() { public void run() { if (pageActive >= 0) pages[pageActive].rafraichir(); majEtat(); ui.postDelayed(this, 40); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Neon.FOND); getWindow().setNavigationBarColor(Neon.FOND);
        Langues.appliquerChoix(this);
        fr.piika.pupdj.appli.vues.Theme.charger(this);
        moteur = Moteur.de(this);
        boolean premiereFois = !Moteur.dejaRestaure; Moteur.dejaRestaure = true;
        ecranFestival = new EcranFestival(this, moteur);
        moteur.midi.surChangement = this::construire;
        construire();
        moteur.journal.ecouteur = e -> { if (e.niveau != fr.piika.pupdj.coeur.journal.Journal.Niveau.INFO) ui.post(() -> message("⚠ " + e.domaine + " : " + e.message)); };
        if (premiereFois) restaurer();
        moteur.pilote.relireDossiers(); // le dossier de musique est relu à chaque ouverture
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    /** (Re)construit tout l'écran : sert aussi au changement de langue. */
    public void construire() {
        LinearLayout racine = new LinearLayout(this); racine.setOrientation(LinearLayout.VERTICAL); racine.setBackground(fr.piika.pupdj.appli.vues.Fonds.general(this));
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout barre = new LinearLayout(this); barre.setGravity(Gravity.CENTER_VERTICAL);
        pages = new Page[]{ new PageTable(this), new PageEffets(this), new PageSortie(this), new PageLaunchpad(this),
                new PageIA(this), new PageBibliotheque(this), new PageReglages(this), new PageSetIA(this) };
        String[] noms = { L.t("TABLE"), L.t("EFFETS"), L.t("SORTIE"), L.t("LAUNCHPAD"), L.t("IA"), L.t("MUSIQUE"), L.t("RÉGLAGES"), L.t("SET IA") };
        int[] couleurs = { Neon.CYAN, Neon.ROSE, Neon.VERT, Neon.JAUNE, Neon.VIOLET, Neon.CYAN, Neon.GRIS, Neon.ROSE };
        // Onglet VOIX (découpe et chant), puis LABO (expérimental), en dernier pour ne pas déplacer les autres ; chacun se coupe dans les Réglages.
        if (Session.voix(this)) {
            pages = java.util.Arrays.copyOf(pages, pages.length + 1); pages[pages.length - 1] = new PageVoix(this);
            noms = java.util.Arrays.copyOf(noms, noms.length + 1); noms[noms.length - 1] = "🎤 " + L.t("VOIX");
            couleurs = java.util.Arrays.copyOf(couleurs, couleurs.length + 1); couleurs[couleurs.length - 1] = Neon.CYAN;
        }

        if (Session.labo(this)) {
            pages = java.util.Arrays.copyOf(pages, pages.length + 1); pages[pages.length - 1] = new PageLabo(this);
            noms = java.util.Arrays.copyOf(noms, noms.length + 1); noms[noms.length - 1] = "🧪 " + L.t("LABO");
            couleurs = java.util.Arrays.copyOf(couleurs, couleurs.length + 1); couleurs[couleurs.length - 1] = Neon.JAUNE;
        }
        TextView logo = new TextView(this);
        android.text.SpannableString ls = new android.text.SpannableString("PUP DJ");
        ls.setSpan(new android.text.style.ForegroundColorSpan(Neon.ROSE), 0, 3, 0); ls.setSpan(new android.text.style.ForegroundColorSpan(Neon.CYAN), 4, 6, 0);
        logo.setText(ls); logo.setTextSize(18); logo.setTypeface(fr.piika.pupdj.appli.vues.Theme.titre());
        if (fr.piika.pupdj.appli.vues.Theme.avance()) logo.setShadowLayer(Neon.dp(this, 10), 0, 0, Neon.ROSE);
        logo.setPadding(Neon.dpi(this, 10), 0, Neon.dpi(this, 8), 0); barre.addView(logo);
        onglets = new BoutonNeon[noms.length];
        for (int i = 0; i < noms.length; i++) { final int k = i; onglets[i] = new BoutonNeon(this, noms[i], couleurs[i]).action(() -> montrer(k)); barre.addView(onglets[i]); }
        barreEtat = new TextView(this); barreEtat.setTextColor(Neon.GRIS); barreEtat.setTextSize(11); barreEtat.setTypeface(fr.piika.pupdj.appli.vues.Theme.chiffres()); barreEtat.setPadding(Neon.dpi(this, 10), 0, 0, 0);
        barre.addView(barreEtat);
        hs.addView(barre); racine.addView(hs);
        conteneur = new FrameLayout(this);
        racine.addView(conteneur, new LinearLayout.LayoutParams(-1, 0, 1));
        if (disco != null) { disco = null; moteur.lumieres.spectateurs--; }
        cadre = new FrameLayout(this); cadre.addView(racine, new FrameLayout.LayoutParams(-1, -1));
        popup = new PopupAvis(this, cadre); moteur.avis.demandeur = popup::montrer;
        fond = racine;
        setContentView(cadre);
        int p = pageActive < 0 || pageActive >= pages.length ? 0 : pageActive; pageActive = -1; montrer(p);
    }

    public void montrer(int i) {
        if (i == pageActive) return;
        pageActive = i; conteneur.removeAllViews(); conteneur.addView(pages[i].vue());
        for (int k = 0; k < onglets.length; k++) onglets[k].allume(k == i);
    }

    private void majEtat() {
        var t = moteur.table; StringBuilder s = new StringBuilder();
        Platine men = t.meneuse(); boolean avantFete = fr.piika.pupdj.appli.vues.Fete.active();
        fr.piika.pupdj.appli.vues.Fete.maj(moteur.pilote.actif && men != null, men == null ? Double.NaN : men.phaseTemps());
        if (fr.piika.pupdj.appli.vues.Fete.active() != avantFete && fond != null) fond.invalidate();
        double bpm = t.bpmGeneral(); if (bpm > 0) s.append(String.format("%.1f BPM  ", bpm));
        if (t.enregistreur.actif()) s.append("⏺ ").append(String.format("%d:%02d  ", (int) t.enregistreur.secondes() / 60, (int) t.enregistreur.secondes() % 60));
        if (t.limiteur.reductionDb < -0.5) s.append(L.t("limiteur")).append(String.format(" %.1f dB  ", t.limiteur.reductionDb));
        if (moteur.pilote.actif) s.append("🤖 ").append(L.t("pilote auto")).append("  ");
        if (moteur.journal.nonLus > 0) s.append("⚠ ").append(moteur.journal.nonLus).append(" ").append(L.t("incident(s) : voir RÉGLAGES")).append("  ");
        String x = s.toString(); if (!x.contentEquals(barreEtat.getText())) barreEtat.setText(x);
    }

    @Override protected void onDestroy() { if (moteur != null) moteur.midi.surChangement = null; if (ecranFestival != null) ecranFestival.fermer(); if (moteur != null && moteur.avis.demandeur != null) moteur.avis.demandeur = null; super.onDestroy(); }

    @Override protected void onResume() { super.onResume(); ui.post(tic); stopService(new Intent(this, ServiceLecture.class)); }
    @Override protected void onPause() {
        super.onPause(); ui.removeCallbacks(tic);
        Session.sauver(this, moteur.table); moteur.sauverIA(); moteur.sauverJournal();
        if (moteur.occupe()) {
            Intent s = new Intent(this, ServiceLecture.class);
            try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s); }
            catch (Exception e) { message(L.t("Android refuse la lecture en arrière-plan : garde l'appli ouverte pendant le mix.")); }
        }
    }

    // ---------- fichiers (sélecteur Android : aucune permission de stockage) ----------
    public void ouvrirFichier(String[] types, SurUri suite) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(types.length == 1 ? types[0] : "*/*");
        if (types.length > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, types);
        lancer(i, suite);
    }
    public void creerFichier(String nom, String type, SurUri suite) {
        lancer(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, nom), suite);
    }
    /** Le micro : demandé seulement quand tu t'en sers (paroles, salle) ; refusé = la fonction reste grisée. */
    private Runnable apresMicro;
    public void demanderMicro(Runnable siOk) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { siOk.run(); return; }
        apresMicro = siOk; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 77);
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code != 77) return;
        Runnable s = apresMicro; apresMicro = null;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) { if (s != null) s.run(); }
        else message(L.t("Micro refusé : cette fonction reste grisée. Tu peux l'autoriser plus tard dans les réglages d'Android."));
    }
    public void ouvrirDossier(SurUri suite) { lancer(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), suite); }

    private void lancer(Intent i, SurUri suite) {
        int code = prochainCode++; attentes.put(code, suite);
        try { startActivityForResult(i, code); } catch (Exception e) { attentes.remove(code); message(L.t("Aucun sélecteur de fichiers sur ce téléphone.")); }
    }

    private java.util.function.Consumer<String> dictee;
    /** Dictée : la reconnaissance vocale du téléphone (hors ligne si elle le permet) ; l'appli n'a pas Internet. */
    public void dicter(java.util.function.Consumer<String> suite) {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, L.t("Parle à l'IA DJ…"));
        dictee = suite;
        try { startActivityForResult(i, 99); } catch (Exception e) { dictee = null; message(L.t("Pas de dictée sur ce téléphone : écris la commande.")); }
    }

    @Override protected void onActivityResult(int code, int res, Intent d) {
        if (code == 99) {
            var s = dictee; dictee = null;
            java.util.ArrayList<String> r = d == null ? null : d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (s != null && res == RESULT_OK && r != null && !r.isEmpty()) s.accept(r.get(0));
            return;
        }
        SurUri s = attentes.remove(code);
        if (s == null || res != RESULT_OK || d == null || d.getData() == null) return;
        Uri u = d.getData();
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | (d.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION)); }
        catch (Exception ignore) { } // pas grave : le fichier reste lisible pendant cette séance
        s.recu(u);
    }

    // ---------- chargement des morceaux ----------
    public static final String[] TYPES_AUDIO = {"audio/*", "application/ogg", "video/mp4"};

    public void chargerSurPlatine(int n, Uri u, double pos, double bpm, double premier) {
        if (moteur.table.platines[n].lecture) { message(L.t("Mets la platine en pause avant de changer de morceau.")); return; }
        moteur.charger(n, u, pos, bpm, premier, null);
    }

    public void chargerPad(int pad, Uri u) {
        moteur.travail.execute(() -> {
            try {
                Piste p = Decodeur.decoder(this, u, null);
                if (p.secondes() > 30) throw new java.io.IOException(L.t("Son trop long pour un pad : 30 secondes au maximum."));
                moteur.table.launchpad.sons[pad] = p; moteur.table.launchpad.noms[pad] = p.titre;
            } catch (Exception e) { moteur.journal.panne(L.t("Fichier"), L.t("Pad") + " " + (pad + 1) + " — " + Decodeur.nom(this, u) + " : " + e.getMessage()); }
        });
    }

    private void restaurer() {
        Session.restaurer(this, moteur.table, new Session.Chargeur() {
            public void charger(int i, String s, double pos, double bpm, double prem) { chargerSurPlatine(i, Uri.parse(s), pos, bpm, prem); }
            public void chargerPad(int i, String s) { MainActivity.this.chargerPad(i, Uri.parse(s)); }
        });
    }

    // ---------- petits outils d'interface ----------
    public void message(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }
    public void surUi(Runnable r) { ui.post(r); }

    public interface SurChoix { void choisi(int i); }
    public void choisir(String titre, String[] options, SurChoix c) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(titre).setItems(options, (d, i) -> c.choisi(i)).show();
    }
    public void confirmer(String titre, String texte, Runnable oui) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(titre).setMessage(texte)
                .setPositiveButton(L.t("Oui"), (d, w) -> oui.run()).setNegativeButton(L.t("Annuler"), null).show();
    }

    public byte[] lireUri(Uri u, int max) throws java.io.IOException {
        try (InputStream in = getContentResolver().openInputStream(u)) { if (in == null) throw new java.io.IOException(L.t("Fichier illisible.")); return Moteur.lireTout(in, max); }
    }
    public void ecrireUri(Uri u, byte[] d) throws java.io.IOException {
        try (java.io.OutputStream o = getContentResolver().openOutputStream(u, "wt")) { if (o == null) throw new java.io.IOException(L.t("Écriture impossible.")); o.write(d); }
    }
    public void copierVersUri(File f, Uri u) throws java.io.IOException {
        try (java.io.OutputStream o = getContentResolver().openOutputStream(u, "wt"); InputStream in = new java.io.FileInputStream(f)) {
            if (o == null) throw new java.io.IOException(L.t("Écriture impossible."));
            byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
    }
    public File dossierEnregistrements() { File d = new File(getExternalFilesDir(null), "enregistrements"); d.mkdirs(); return d; }

    /**
     * Plein écran DISCOTHÈQUE : le téléphone devient une lumière qui suit le mix.
     * Toucher = fermer ; appui long tenu = stroboscope (si le strobo est permis dans les réglages).
     */
    public void discotheque() {
        FrameLayout f = new FrameLayout(this);
        f.addView(new fr.piika.pupdj.appli.vues.VueLumiere(this, EcranFestival.source(moteur), false), new FrameLayout.LayoutParams(-1, -1));
        TextView aide = new TextView(this); aide.setTextColor(0xB0FFFFFF); aide.setTextSize(12); aide.setShadowLayer(6, 0, 0, 0xFF000000);
        aide.setText(L.t("Touche pour fermer") + (moteur.lumieres.reglages.strobo ? " · " + L.t("appui long tenu : stroboscope") : ""));
        aide.setPadding(24, 24, 24, 24);
        f.addView(aide, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        var sp = moteur.lumieres.spectacle; final boolean[] long_ = {false};
        Runnable strobo = () -> { long_[0] = true; sp.stroboManuel = true; };
        f.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: long_[0] = false; ui.postDelayed(strobo, 350); return true;
                case android.view.MotionEvent.ACTION_UP: case android.view.MotionEvent.ACTION_CANCEL:
                    ui.removeCallbacks(strobo); sp.stroboManuel = false;
                    if (!long_[0] && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) { cadre.removeView(f); if (disco == f) { disco = null; moteur.lumieres.spectateurs--; } }
                    return true;
            }
            return true;
        });
        if (disco != null) return;
        disco = f; moteur.lumieres.spectateurs++;
        cadre.addView(f, new FrameLayout.LayoutParams(-1, -1));
    }
}
