package fr.piika.pupdj.appli;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Petit lecteur d'écoute à part (casque ou haut-parleur), pour entendre un bout de voix
 * ou un résultat sans toucher aux platines ni au mix en cours. Un seul son à la fois.
 */
public final class Apercu {
    private Apercu() { }
    private static AudioTrack piste;

    /** Joue un son stéréo 44,1 kHz (au plus 60 s). */
    public static synchronized void jouer(short[] pcm) {
        arreter();
        int n = Math.min(pcm.length, Piste.FE * 2 * 60); if (n < 4) return;
        try {
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Piste.FE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n * 2).build();
            t.write(pcm, 0, n); t.play(); piste = t;
        } catch (RuntimeException ignore) { piste = null; }
    }

    public static synchronized void arreter() {
        if (piste != null) { try { piste.stop(); } catch (RuntimeException ignore) { } piste.release(); piste = null; }
    }
}
