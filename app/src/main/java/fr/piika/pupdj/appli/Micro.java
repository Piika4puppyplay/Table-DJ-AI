package fr.piika.pupdj.appli;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import fr.piika.pupdj.coeur.platine.Piste;
import java.io.ByteArrayOutputStream;

/**
 * Le micro du téléphone : enregistrer ta voix (paroles), ou écouter la salle (niveau de la foule).
 * Rien ne sort du téléphone. Demande la permission micro (refusable : la fonction est alors grisée).
 */
public final class Micro {
    private volatile AudioRecord rec; private volatile boolean marche; private Thread fil;
    private final ByteArrayOutputStream tampon = new ByteArrayOutputStream();
    /** Niveau actuel (0..1), lissé. */
    public volatile float niveau;
    private volatile boolean garder;

    /** @param enregistrer true = garder le son (paroles) ; false = seulement mesurer le niveau (salle) */
    @SuppressWarnings("MissingPermission")
    public synchronized boolean demarrer(boolean enregistrer) {
        if (marche) { if (enregistrer) { tampon.reset(); garder = true; } return true; }   // déjà ouvert pour la salle : on garde le son en plus
        int min = AudioRecord.getMinBufferSize(Piste.FE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try { rec = new AudioRecord(MediaRecorder.AudioSource.MIC, Piste.FE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8192) * 2); }
        catch (RuntimeException e) { return false; }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = null; return false; }
        garder = enregistrer; tampon.reset(); marche = true; rec.startRecording();
        fil = new Thread(() -> {
            short[] b = new short[2048];
            while (marche) {
                int n = rec.read(b, 0, b.length); if (n <= 0) continue;
                double s = 0; for (int i = 0; i < n; i++) s += b[i] * (double) b[i];
                float rms = (float) (Math.sqrt(s / n) / 32768.0);
                niveau = niveau * 0.8f + rms * 0.2f;
                if (garder && tampon.size() < Piste.FE * 2 * 120) for (int i = 0; i < n; i++) { tampon.write(b[i] & 0xFF); tampon.write((b[i] >> 8) & 0xFF); }
            }
        }, "micro"); fil.start();
        return true;
    }

    /** Arrête ; renvoie la voix enregistrée en stéréo 44,1 kHz (vide si on ne gardait rien). */
    public synchronized short[] arreter() {
        if (salle && marche) {                                       // le micro de salle continue : on rend seulement la voix
            garder = false; byte[] b = tampon.toByteArray(); tampon.reset(); short[] out = new short[b.length];
            for (int i = 0; i < b.length / 2; i++) { short v = (short) ((b[2 * i] & 0xFF) | (b[2 * i + 1] << 8)); out[2 * i] = v; out[2 * i + 1] = v; }
            return out;
        }
        marche = false;
        try { if (fil != null) fil.join(500); } catch (InterruptedException ignore) { }
        if (rec != null) { try { rec.stop(); } catch (RuntimeException ignore) { } rec.release(); rec = null; }
        byte[] b = tampon.toByteArray(); short[] out = new short[b.length];
        for (int i = 0; i < b.length / 2; i++) { short v = (short) ((b[2 * i] & 0xFF) | (b[2 * i + 1] << 8)); out[2 * i] = v; out[2 * i + 1] = v; }
        niveau = 0; return out;
    }
    public boolean actif() { return marche; }
    /** Vrai pendant un enregistrement de voix (pas pendant la seule écoute de la salle). */
    public boolean enregistre() { return marche && garder; }
    /** Le micro de salle l'utilise : arreter() ne coupe plus que l'enregistrement de la voix. */
    public volatile boolean salle;
}
