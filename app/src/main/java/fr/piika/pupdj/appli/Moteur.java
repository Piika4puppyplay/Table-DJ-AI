package fr.piika.pupdj.appli;

import android.content.Context;
import android.media.*;
import android.os.Build;
import android.os.Process;
import fr.piika.pupdj.coeur.analyse.Tempo;
import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.ia.Corpus;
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
    public volatile Corpus corpus;
    public final ApprentissageAuto auto;
    public final ExecutorService travail = Executors.newSingleThreadExecutor();
    public final ExecutorService ia = Executors.newSingleThreadExecutor();
    private final Context ctx; private Thread fil; private volatile boolean marche;
    public volatile String erreurSon;
    public final String[] etatChargement = new String[4];
    public static boolean dejaRestaure;

    private Moteur(Context c) {
        ctx = c;
        melodie = chargerMelodie(); memoire = chargerMemoire();
        try (InputStream in = new FileInputStream(fichier("corpus.txt"))) { corpus = Corpus.lire(in); } catch (IOException e) { corpus = new Corpus(); }
        try { table.launchpad.ia = fr.piika.pupdj.coeur.ia.LaunchpadIA.depuisOnnx(lire(fichier("launchpad_ia.onnx"))); } catch (Exception ignore) { }
        auto = new ApprentissageAuto(this, c);
        demarrer();
    }

    private File fichier(String nom) { return new File(ctx.getFilesDir(), nom); }

    private ReseauMelodie chargerMelodie() {
        try { return ReseauMelodie.depuisOnnx(lire(fichier("melodie.onnx"))); } catch (Exception e) { return new ReseauMelodie(System.nanoTime()); }
    }
    private MemoireMix chargerMemoire() {
        try { return MemoireMix.depuisOnnx(lire(fichier("memoire_mix.onnx"))); } catch (Exception e) { return new MemoireMix(); }
    }
    public synchronized void sauverIA() {
        try {
            ecrireSur(fichier("melodie.onnx"), melodie.versOnnx()); ecrireSur(fichier("memoire_mix.onnx"), memoire.versOnnx());
            ecrireSur(fichier("launchpad_ia.onnx"), table.launchpad.ia.versOnnx());
            ByteArrayOutputStream o = new ByteArrayOutputStream(); corpus.ecrire(o); ecrireSur(fichier("corpus.txt"), o.toByteArray());
        } catch (IOException ignore) { }
    }

    static byte[] lire(File f) throws IOException { try (InputStream in = new FileInputStream(f)) { return lireTout(in, 64 << 20); } }
    public static byte[] lireTout(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new IOException("Fichier trop gros."); }
        return o.toByteArray();
    }
    /** Écriture sûre : fichier temporaire puis renommage (rien d'abîmé si l'appli est coupée). */
    static void ecrireSur(File f, byte[] d) throws IOException {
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
            catch (Exception e) { erreurSon = "Sortie son indisponible : " + e.getMessage(); return; }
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
                catch (Throwable t) { java.util.Arrays.fill(l, 0); java.util.Arrays.fill(r, 0); erreurSon = "Erreur de calcul audio : " + t; }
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
