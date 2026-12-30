package fr.piika.pupdj.coeur.platine;

import java.io.*;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * Enregistre la sortie générale en WAV 16 bits stéréo. Le fil audio ne fait que
 * déposer des blocs ; l'écriture disque se fait dans un fil à part, pour ne
 * jamais faire craquer le son.
 */
public final class Enregistreur {
    private final ArrayBlockingQueue<short[]> file = new ArrayBlockingQueue<>(256);
    private volatile boolean actif; private Thread fil; private File cible;
    private volatile long trames; public volatile int blocsPerdus;

    public boolean actif() { return actif; }
    public double secondes() { return trames / (double) Piste.FE; }

    public synchronized void demarrer(File f) throws IOException {
        if (actif) return;
        cible = f; trames = 0; blocsPerdus = 0;
        final RandomAccessFile raf = new RandomAccessFile(f, "rw");
        raf.setLength(0); raf.write(new byte[44]);
        actif = true;
        fil = new Thread(() -> {
            byte[] tampon = new byte[0];
            try {
                while (actif || !file.isEmpty()) {
                    short[] b = file.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS);
                    if (b == null) continue;
                    if (tampon.length != b.length * 2) tampon = new byte[b.length * 2];
                    for (int i = 0; i < b.length; i++) { tampon[2 * i] = (byte) b[i]; tampon[2 * i + 1] = (byte) (b[i] >> 8); }
                    raf.write(tampon);
                }
                long donnees = raf.length() - 44;
                raf.seek(0); raf.write(entete(donnees)); raf.close();
            } catch (Exception e) { try { raf.close(); } catch (IOException ignore) { } }
        }, "enregistreur");
        fil.start();
    }

    public synchronized File arreter() {
        if (!actif) return null;
        actif = false;
        try { fil.join(3000); } catch (InterruptedException ignore) { }
        return cible;
    }

    /** Appelé par le fil audio. */
    public void deposer(float[] l, float[] r, int n) {
        if (!actif) return;
        short[] b = new short[n * 2];
        for (int i = 0; i < n; i++) { b[2 * i] = (short) (l[i] * 32767); b[2 * i + 1] = (short) (r[i] * 32767); }
        if (file.offer(b)) trames += n; else blocsPerdus++;
    }

    public static byte[] entete(long donnees) {
        java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt((int) (36 + donnees)).put("WAVE".getBytes());
        h.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2)
         .putInt(Piste.FE).putInt(Piste.FE * 4).putShort((short) 4).putShort((short) 16);
        h.put("data".getBytes()).putInt((int) donnees);
        return h.array();
    }
}
