package fr.piika.pupdj.appli;

import android.content.Context;
import android.media.*;
import android.os.Build;
import android.os.Process;
import fr.piika.pupdj.coeur.analyse.Tempo;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.ia.JugeTransition;
import java.util.Locale;
import fr.piika.pupdj.coeur.ia.*;
import fr.piika.pupdj.coeur.journal.Journal;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Enchaineur;
import fr.piika.pupdj.coeur.platine.Platine;
import android.net.Uri;
import java.util.List;
import fr.piika.pupdj.coeur.ia.MemoireMix;
import fr.piika.pupdj.coeur.ia.ReseauMelodie;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Table;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Le moteur : la table de mixage + le fil audio qui l'envoie à la sortie son,
 * + les deux IA. Une seule instance pour toute l'appli (elle survit à l'écran
 * qui tourne et continue de jouer en arrière-plan).
 */
public final class Moteur {
    private static Moteur instance;
    public static synchronized Moteur de(Context c) { if (instance == null) instance = new Moteur(c.getApplicationContext()); return instance; }

    public final Table table = new Table();
    public volatile ReseauMelodie melodie;
    public volatile MemoireMix memoire;
    /** Ce que l'IA a appris de ses gestes (boucles, rouleaux, rappels, entrées sur un moment clé). */
    public final fr.piika.pupdj.coeur.ia.MemoireGestes gestes = new fr.piika.pupdj.coeur.ia.MemoireGestes();
    /** L'IA compositrice, à part de tes deux IA (son propre modèle de rythmes et sa propre IA mélodie). */
    public volatile fr.piika.pupdj.coeur.compo.CompositriceIA compositrice;
    public BibliothequeAssets assets;
    public final Micro micro = new Micro();
    public volatile Corpus corpus;
    public final ApprentissageAuto auto;
    public final Journal journal = new Journal();
    public final SauvegardesIA sauvegardes;
    public final CacheAnalyse cache;
    public PiloteAuto pilote;
    public Lumieres lumieres;
    /** Les avis sur ce que l'IA joue seule (module à part). */
    public AvisIA avis;
    public volatile float[] dernierEnchainement;   // caractéristiques du dernier enchaînement fini (à noter)
    public final ExecutorService travail = Executors.newSingleThreadExecutor();
    public final ExecutorService ia = Executors.newSingleThreadExecutor();
    private final Context ctx; private Thread fil; private volatile boolean marche;
    public volatile String erreurSon;
    public final String[] etatChargement = new String[4];
    public static boolean dejaRestaure;

    private Moteur(Context c) {
        ctx = c;
        try { journal.depuisTexte(new String(lire(fichier("journal.txt")), "UTF-8")); } catch (IOException ignore) { }
        journal.nonLus = 0;
        sauvegardes = new SauvegardesIA(c.getFilesDir());
        cache = new CacheAnalyse(c);
        chargerIA(true);
        auto = new ApprentissageAuto(this, c);
        table.enchaineur.ecouteur = this::finEnchainement;
        avis = new AvisIA(this, c.getFilesDir());
        assets = new BibliothequeAssets(this, c.getFilesDir());
        table.launchpad.ecouteurJam = (pad, pas) -> { if (pilote != null && pilote.actif) avis.padDeLIA(pad, pas); };
        pilote = new PiloteAuto(this, c);
        lumieres = new Lumieres(this, c);
        midi = new ControleurMidi(this, c);
        agent = new AgentCommandes(this);
        Thread v = new Thread(this::veilleSet, "liste-du-set"); v.setDaemon(true); v.start();
        demarrer();
        if (Session.salle(c) && c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) demarrerSalle();
    }

    /** Mode battle (toi contre l'IA, chacun son tour). */
    public final fr.piika.pupdj.coeur.ia.Battle battle = new fr.piika.pupdj.coeur.ia.Battle();
    /** Micro de salle : l'énergie suit la foule (seulement des niveaux, rien n'est gardé). */
    public final fr.piika.pupdj.coeur.ia.MicroSalle salle = new fr.piika.pupdj.coeur.ia.MicroSalle();
    public volatile boolean salleActive;
    /** Les chapitres du set enregistré (un par morceau entendu). */
    public final fr.piika.pupdj.coeur.ia.Chapitres chapitres = new fr.piika.pupdj.coeur.ia.Chapitres();
    private fr.piika.pupdj.coeur.ia.Entrainement.Bilan bilanVu;

    public synchronized boolean demarrerSalle() {
        if (salleActive) return true;
        micro.salle = true;
        if (!micro.demarrer(false)) { micro.salle = false; journal.attention(L.t("Micro de salle"), L.t("Micro indisponible.")); return false; }
        salle.reinitialiser(); salleActive = true;
        Thread t = new Thread(() -> {
            while (salleActive) {
                try { Thread.sleep(100); } catch (InterruptedException e) { return; }
                salle.mesurer(micro.niveau, table.rmsSortie, 0.1);
            }
        }, "micro-salle"); t.setDaemon(true); t.start();
        journal.info(L.t("Micro de salle"), L.t("L'IA écoute la salle (seulement le niveau, rien n'est enregistré)."));
        return true;
    }

    public synchronized void arreterSalle() {
        if (!salleActive) return;
        salleActive = false; micro.salle = false; salle.reinitialiser();
        if (!micro.enregistre()) micro.arreter();
        if (pilote != null) pilote.reglages.bonusAudace = 0;
    }

    /** Lance la battle : l'IA démarre le set si besoin, puis toi et elle, chacun votre tour. */
    public void demarrerBattle(int mesures) {
        battle.mesuresParTour = mesures; battle.premier = fr.piika.pupdj.coeur.ia.Battle.Joueur.TOI;
        if (!pilote.actif) pilote.demarrer();
        battle.demarrer(table.horloge);
        journal.info(L.t("Battle"), String.format(Locale.FRANCE, L.t("C'est parti : %d mesures chacun, tu commences à la prochaine mesure."), mesures));
    }
    public void arreterBattle() {
        if (!battle.actif) return;
        battle.arreter(); table.mainHumaine = !pilote.actif || pilote.enPause;
        journal.info(L.t("Battle"), L.t("Fin de la battle :") + " " + battle.score());
    }

    /** La liste des morceaux du set (avec l'heure), remplie toute seule. */
    public final fr.piika.pupdj.coeur.ia.ListeDuSet liste = new fr.piika.pupdj.coeur.ia.ListeDuSet();
    public ControleurMidi midi; public AgentCommandes agent;
    Context ctx() { return ctx; }
    private final double[] entendu = new double[4]; private final String[] sourceEntendue = new String[4];
    /** Un morceau entre dans la liste quand on l'entend vraiment pendant 20 secondes. */
    private void veilleSet() {
        while (true) {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            try {
                table.entrainement.actif = Session.entrainement(ctx) || battle.actif;
                var bi = table.entrainement.dernier;
                if (bi != null && bi != bilanVu) {
                    bilanVu = bi;
                    journal.info(L.t("Entraînement"), bi.enTexte());
                    if (battle.actif) battle.noter(fr.piika.pupdj.coeur.ia.Battle.Joueur.TOI, bi.note / 100.0);
                }
                for (int i = 0; i < 4; i++) {
                    Platine p = table.platines[i]; Piste pi = p.piste;
                    if (pi == null || pi.source.startsWith("ia:") && !pi.titre.startsWith(L.t("Labo IA"))) { entendu[i] = 0; continue; }
                    if (!pi.source.equals(sourceEntendue[i])) { sourceEntendue[i] = pi.source; entendu[i] = 0; }
                    if (table.gainEntendu(p) > 0.25) entendu[i] += 1; else continue;
                    if (entendu[i] >= 20 && entendu[i] < 21) {
                        String c = pilote.actif ? L.t("joué par l'IA") : L.t("joué à la main");
                        liste.ajouter(pi.source, pi.titre, p.bpmJoue(), pi.tonalite, c, System.currentTimeMillis() - 20_000);
                        if (table.enregistreur.actif()) chapitres.ajouter(table.enregistreur.secondes() - 20, pi.titre, p.bpmJoue() > 0 ? String.format(Locale.FRANCE, "%.0f BPM", p.bpmJoue()) : "");
                    }
                }
            } catch (Throwable ignore) { }
        }
    }

    private File fichier(String nom) { return new File(ctx.getFilesDir(), nom); }

    /**
     * Charge les 3 IA. Un modèle abîmé ou incompatible n'est JAMAIS remplacé en
     * silence : c'est noté au journal, et la dernière sauvegarde saine est reprise.
     */
    private void chargerIA(boolean reparer) {
        boolean abime = false;
        if (fichier("melodie.onnx").exists()) {
            try { melodie = ReseauMelodie.depuisOnnx(lire(fichier("melodie.onnx"))); if (!melodie.sain()) throw new IOException(L.t("valeurs non finies")); }
            catch (Exception e) { abime = true; journal.panne(L.t("IA mélodie"), L.t("Modèle abîmé ou incompatible :") + " " + e.getMessage()); melodie = null; }
        }
        if (fichier("memoire_mix.onnx").exists()) {
            try { memoire = MemoireMix.depuisOnnx(lire(fichier("memoire_mix.onnx"))); }
            catch (Exception e) { abime = true; journal.panne(L.t("IA mémoire de mix"), L.t("Modèle abîmé ou incompatible :") + " " + e.getMessage()); memoire = null; }
        }
        if (fichier("launchpad_ia.onnx").exists()) {
            try { table.launchpad.ia = LaunchpadIA.depuisOnnx(lire(fichier("launchpad_ia.onnx"))); }
            catch (Exception e) { abime = true; journal.panne(L.t("IA launchpad"), L.t("Modèle abîmé ou incompatible :") + " " + e.getMessage()); }
        }
        if (fichier("corpus.txt").exists()) {
            try (InputStream in = new FileInputStream(fichier("corpus.txt"))) { corpus = Corpus.lire(in); }
            catch (IOException e) { abime = true; journal.panne(L.t("IA mélodie"), L.t("Mélodies retenues illisibles :") + " " + e.getMessage()); }
        }
        if (fichier("gestes.txt").exists()) {
            try { gestes.depuisTexte(new String(lire(fichier("gestes.txt")), "UTF-8")); }
            catch (IOException e) { journal.attention(L.t("IA gestes"), L.t("Gestes appris illisibles : l'IA garde son pré-apprentissage.") + " " + e.getMessage()); }
        }
        try {
            ReseauMelodie mp = fichier("compositrice_melodie.onnx").exists() ? ReseauMelodie.depuisOnnx(lire(fichier("compositrice_melodie.onnx"))) : preAppris();
            compositrice = fichier("compositrice.onnx").exists() ? fr.piika.pupdj.coeur.compo.CompositriceIA.depuisOnnx(lire(fichier("compositrice.onnx")), mp) : new fr.piika.pupdj.coeur.compo.CompositriceIA(mp);
        } catch (Exception e) {
            journal.panne(L.t("IA compositrice"), L.t("Modèle abîmé ou incompatible : elle repart de son pré-réglage.") + " " + e.getMessage());
            compositrice = new fr.piika.pupdj.coeur.compo.CompositriceIA(preAppris());
        }
        if (abime && reparer) {
            for (File d : sauvegardes.liste()) {
                try {
                    sauvegardes.restaurer(d);
                    journal.attention(L.t("Sauvegardes IA"), L.t("Sauvegarde reprise automatiquement :") + " " + d.getName());
                    chargerIA(false); return;
                } catch (IOException e) { journal.panne(L.t("Sauvegardes IA"), L.t("Sauvegarde illisible :") + " " + d.getName()); }
            }
            journal.panne(L.t("Sauvegardes IA"), L.t("Aucune sauvegarde saine : l'IA concernée repart de zéro."));
        }
        if (melodie == null) melodie = preAppris();
        if (corpus == null) corpus = corpusPreAppris();
        if (memoire == null) memoire = new MemoireMix();
        if (corpus == null) corpus = new Corpus();
    }

    /** L'IA mélodie livrée pré-apprise (bases électro/techno/house/trance, générées par règles). */
    public ReseauMelodie preAppris() {
        try (InputStream in = ctx.getAssets().open("melodie-preapprise.onnx")) { return ReseauMelodie.depuisOnnx(lireTout(in, 8 << 20)); }
        catch (IOException e) { journal.panne(L.t("IA mélodie"), L.t("Pré-apprentissage livré illisible : l'IA part de zéro.") + " " + e.getMessage()); return new ReseauMelodie(System.nanoTime()); }
    }
    public Corpus corpusPreAppris() {
        try (InputStream in = ctx.getAssets().open("corpus-preappris.txt")) { return Corpus.lire(in); } catch (IOException e) { return new Corpus(); }
    }

    /** Recharge les IA après la restauration d'une sauvegarde choisie par l'utilisateur. */
    public void restaurer(File sauvegarde) throws IOException {
        sauvegardes.restaurer(sauvegarde); melodie = null; memoire = null; corpus = null; chargerIA(false);
        journal.info(L.t("Sauvegardes IA"), L.t("Sauvegarde restaurée :") + " " + sauvegarde.getName());
    }

    /**
     * Apprentissage protégé de l'IA mélodie (sauvegarde avant, contrôle après,
     * retour à l'état d'avant si ça foire). À appeler dans le fil « ia ».
     */
    public ApprentissageSur.Resultat entrainerMelodie(String quoi, List<int[]> nouvelles, int passes, ReseauMelodie.Suivi suivi) {
        sauverIA();
        try { sauvegardes.creer(L.t("Avant :") + " " + quoi); }
        catch (IOException e) { journal.attention(L.t("Sauvegardes IA"), L.t("Sauvegarde impossible avant l'apprentissage :") + " " + e.getMessage()); }
        ApprentissageSur.Resultat r = ApprentissageSur.apprendre(melodie, corpus, nouvelles, passes, System.nanoTime(), suivi);
        if (r.accepte) { melodie = r.garde; for (int[] x : nouvelles) corpus.ajouter(x); sauverIA(); }
        else journal.panne(L.t("IA mélodie"), quoi + " : " + L.t(r.raison));
        return r;
    }

    private void finEnchainement(Platine s, Platine c, Enchaineur.Style st, boolean annule) {
        Piste ps = s.piste, pc = c.piste;
        int d = ps == null || pc == null ? 3 : Tonalite.distanceCamelot(ps.tonaliteCamelot, ps.mineur, pc.tonaliteCamelot, pc.mineur);
        float[] x = MemoireMix.caracteristiques(ps == null ? 0 : ps.bpm, pc == null ? 0 : pc.bpm, d, st);
        if (annule) { memoire.apprendre(x, 0.2); dernierEnchainement = null; }
        else dernierEnchainement = x;
        // Pilote auto : l'IA juge elle-même son enchaînement (calage, trou de son, saturation, tonalités…)
        // puis l'apprend seule, apprend de son erreur, ou te demande ton avis.
        if (pilote != null && pilote.actif && avis != null) {
            double ecart = ps == null || pc == null || ps.bpm <= 0 ? 10 : Math.abs(s.bpmJoue() - pc.bpm * c.vitesse()) / Math.max(1, s.bpmJoue()) * 100;
            JugeTransition.Verdict v = table.enchaineur.juge.verdict(d, ecart, memoire.note(x));
            avis.enchainementDuPilote(s, c, st, annule, x, v);
            if (battle.actif && !annule) battle.noter(fr.piika.pupdj.coeur.ia.Battle.Joueur.IA, v.score);
        }
        if (pilote != null) pilote.enchainementFini(c, annule);
    }

    /** Charge un morceau sur une platine (décodage + analyse en tâche de fond). */
    public void charger(int n, Uri u, double pos, double bpm, double premier, Runnable fini) {
        Platine pl = table.platines[n];
        etatChargement[n] = L.t("Chargement…");
        travail.execute(() -> {
            try {
                Piste p = Decodeur.decoder(ctx, u, pct -> etatChargement[n] = L.t("Décodage") + " " + pct + " %");
                pl.piste = null;
                CacheAnalyse.Info i = cache.lire(p.source);
                if (bpm > 0) { p.bpm = bpm; p.premierTemps = premier; }
                if (i != null && i.bpm > 0 && bpm <= 0) { p.bpm = i.bpm; p.premierTemps = i.premier; }
                if (i != null) { p.tonaliteCamelot = i.camelot; p.mineur = i.mineur; p.tonalite = i.tonalite; }
                if (p.bpm <= 0) { etatChargement[n] = L.t("Analyse du tempo et de la tonalité…"); analyser(p); }
                else if (p.tonaliteCamelot <= 0) { etatChargement[n] = L.t("Tonalité…"); analyserTonalite(p); }
                if (p.bpm <= 0) journal.attention(L.t("Analyse"), "« " + p.titre + " » : " + L.t("tempo introuvable (pas de rythme régulier) : calage et enchaînements automatiques impossibles."));
                cache.ecrire(p);
                if (pos <= 0) { pl.pointEntree = -1; pl.pointSortie = -1; pl.boucle = false; pl.boucleDebut = pl.boucleFin = -1; pl.repere = p.premierTemps; }
                pl.piste = p; pl.sauter(pos > 0 ? pos : p.premierTemps);
                etatChargement[n] = null;
                if (fini != null) fini.run();
            } catch (Throwable e) {
                etatChargement[n] = null;
                journal.panne(L.t("Fichier"), L.t("Platine") + " " + (n + 1) + " — " + Decodeur.nom(ctx, u) + " : " + e.getMessage());
                if (pilote != null) pilote.echecChargement(u.toString());
            }
        });
    }

    public void sauverJournal() { try { ecrireSur(fichier("journal.txt"), journal.enTexte().getBytes("UTF-8")); } catch (IOException ignore) { } }

    public synchronized void sauverIA() {
        try {
            ecrireSur(fichier("melodie.onnx"), melodie.versOnnx()); ecrireSur(fichier("memoire_mix.onnx"), memoire.versOnnx());
            ecrireSur(fichier("launchpad_ia.onnx"), table.launchpad.ia.versOnnx());
            ByteArrayOutputStream o = new ByteArrayOutputStream(); corpus.ecrire(o); ecrireSur(fichier("corpus.txt"), o.toByteArray());
            ecrireSur(fichier("gestes.txt"), gestes.versTexte().getBytes("UTF-8"));
        } catch (IOException e) { journal.panne(L.t("IA"), L.t("Enregistrement des modèles impossible :") + " " + e.getMessage()); }
    }

    public synchronized void sauverCompositrice() {
        try { ecrireSur(fichier("compositrice.onnx"), compositrice.versOnnx()); ecrireSur(fichier("compositrice_melodie.onnx"), compositrice.melodie.versOnnx()); }
        catch (IOException e) { journal.panne(L.t("IA compositrice"), L.t("Enregistrement impossible :") + " " + e.getMessage()); }
    }

    public static byte[] lire(File f) throws IOException { try (InputStream in = new FileInputStream(f)) { return lireTout(in, 64 << 20); } }
    public static byte[] lireTout(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new IOException("Fichier trop gros."); }
        return o.toByteArray();
    }
    /** Écriture sûre : fichier temporaire puis renommage (rien d'abîmé si l'appli est coupée). */
    public static void ecrireSur(File f, byte[] d) throws IOException {
        File t = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(d); o.getFD().sync(); }
        if (!t.renameTo(f)) throw new IOException("renommage impossible");
    }

    /** Analyse tempo + tonalité d'un morceau (en tâche de fond). */
    public static void analyser(Piste p) {
        float[] m = p.mono();
        Tempo.Resultat t = Tempo.analyser(m, Piste.FE);
        p.bpm = t.bpm; p.premierTemps = t.premierTemps;
        Tonalite.Resultat k = Tonalite.analyser(m, Piste.FE);
        p.tonalite = k.code() + " " + k.nom(); p.tonaliteCamelot = k.camelot; p.mineur = k.mineur;
    }

    public static void analyserTonalite(Piste p) {
        Tonalite.Resultat k = Tonalite.analyser(p.mono(), Piste.FE);
        p.tonalite = k.code() + " " + k.nom(); p.tonaliteCamelot = k.camelot; p.mineur = k.mineur;
    }

    private void demarrer() {
        marche = true;
        fil = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
            int min = AudioTrack.getMinBufferSize(Piste.FE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
            AudioTrack.Builder b = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(Piste.FE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                    .setBufferSizeInBytes(Math.max(min * 2, Table.BLOC * 8 * 4)).setTransferMode(AudioTrack.MODE_STREAM);
            if (Build.VERSION.SDK_INT >= 26) b.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
            AudioTrack piste;
            try { piste = b.build(); piste.play(); }
            catch (Exception e) { erreurSon = L.t("Sortie son indisponible :") + " " + e.getMessage(); journal.panne(L.t("Son"), erreurSon); return; }
            float[] l = new float[Table.BLOC], r = new float[Table.BLOC], ent = new float[Table.BLOC * 2];
            int calme = 0; boolean enPause = false;
            while (marche) {
                // Économie de batterie : rien ne joue depuis ~3 s → on met la sortie son en pause.
                if (occupe() || table.launchpad.joueQuelquechose() || table.enchaineur.actif()) calme = 0; else calme++;
                if (calme > 260) {
                    if (!enPause) { piste.pause(); piste.flush(); enPause = true; }
                    try { Thread.sleep(25); } catch (InterruptedException ignore) { }
                    continue;
                }
                if (enPause) { piste.play(); enPause = false; }
                try { table.calculer(l, r, Table.BLOC); }
                catch (Throwable t) { java.util.Arrays.fill(l, 0); java.util.Arrays.fill(r, 0); if (erreurSon == null) { erreurSon = L.t("Erreur de calcul audio :") + " " + t; journal.panne(L.t("Son"), erreurSon); } }
                for (int i = 0; i < Table.BLOC; i++) { ent[2 * i] = l[i]; ent[2 * i + 1] = r[i]; }
                piste.write(ent, 0, ent.length, AudioTrack.WRITE_BLOCKING);
            }
            piste.stop(); piste.release();
        }, "audio-table-dj");
        fil.start();
    }

    public boolean occupe() {
        if (table.enregistreur.actif()) return true;
        for (var p : table.platines) if (p.lecture) return true;
        return false;
    }
}
