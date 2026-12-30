package fr.piika.pupdj.appli;

import android.content.Context;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Piste;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Décode un fichier audio (MP3, AAC/M4A, OGG, FLAC, WAV, OPUS… tout ce que le
 * téléphone sait lire) en PCM 16 bits stéréo 44,1 kHz, avec les décodeurs
 * d'Android. Un seul métier : décoder.
 */
public final class Decodeur {
    public static final int MAX_SECONDES = 15 * 60;
    public interface Progression { void avance(int pourcent); }

    public static String nom(Context c, Uri u) {
        try (Cursor k = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (k != null && k.moveToFirst()) { String n = k.getString(0); if (n != null) return n.replaceFirst("\\.[A-Za-z0-9]{2,5}$", ""); }
        } catch (Exception ignore) { }
        String s = u.getLastPathSegment(); return s == null ? "?" : s;
    }

    public static Piste decoder(Context c, Uri u, Progression prog) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try { ex.setDataSource(c, u, null); }
        catch (Exception e) { throw new IOException(L.t("Fichier illisible ou introuvable (droit d'accès perdu ?)")); }
        int piste = -1; MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i); String m = f.getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith("audio/")) { piste = i; fmt = f; break; }
        }
        if (piste < 0) { ex.release(); throw new IOException(L.t("Aucune piste audio dans ce fichier.")); }
        ex.selectTrack(piste);
        String mime = fmt.getString(MediaFormat.KEY_MIME);
        long dureeUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
        if (dureeUs > MAX_SECONDES * 1_000_000L) { ex.release(); throw new IOException(L.t("Morceau trop long : 15 minutes au maximum (mémoire du téléphone).")); }
        MediaCodec codec;
        try { codec = MediaCodec.createDecoderByType(mime); codec.configure(fmt, null, null, 0); codec.start(); }
        catch (Exception e) { ex.release(); throw new IOException(L.t("Ce téléphone ne sait pas décoder ce format :") + " " + mime); }
        int feSource = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), canaux = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        boolean flottant = false;
        Tampon sortie = new Tampon((int) Math.min(Integer.MAX_VALUE / 4, Math.max(1, dureeUs) / 1_000_000L * Piste.FE * 2 + 8192));
        double pasRe = feSource / (double) Piste.FE, posRe = 0; short[] prec = {0, 0}; boolean aPrec = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo(); boolean finEntree = false, finSortie = false; int dernierPct = -1;
        try {
            while (!finSortie) {
                if (!finEntree) {
                    int ie = codec.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        ByteBuffer b = codec.getInputBuffer(ie); int n = ex.readSampleData(b, 0);
                        if (n < 0) { codec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntree = true; }
                        else { codec.queueInputBuffer(ie, 0, n, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int is = codec.dequeueOutputBuffer(info, 10000);
                if (is == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    feSource = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); canaux = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    pasRe = feSource / (double) Piste.FE;
                    flottant = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT;
                } else if (is >= 0) {
                    ByteBuffer b = codec.getOutputBuffer(is); b.position(info.offset); b.limit(info.offset + info.size); b.order(ByteOrder.LITTLE_ENDIAN);
                    int ech = info.size / (flottant ? 4 : 2), trames = ech / Math.max(1, canaux);
                    for (int t = 0; t < trames; t++) {
                        short g, d;
                        if (flottant) { float x = b.getFloat(); float y = canaux > 1 ? b.getFloat() : x; for (int k = 2; k < canaux; k++) b.getFloat(); g = sat(x * 32767); d = sat(y * 32767); }
                        else { short x = b.getShort(); short y = canaux > 1 ? b.getShort() : x; for (int k = 2; k < canaux; k++) b.getShort(); g = x; d = y; }
                        if (feSource == Piste.FE) { sortie.ajouter(g, d); continue; }
                        // rééchantillonnage linéaire vers 44,1 kHz
                        if (!aPrec) { prec[0] = g; prec[1] = d; aPrec = true; continue; }
                        while (posRe < 1) { sortie.ajouter((short) (prec[0] + (g - prec[0]) * posRe), (short) (prec[1] + (d - prec[1]) * posRe)); posRe += pasRe; }
                        posRe -= 1; prec[0] = g; prec[1] = d;
                    }
                    if (sortie.trames() > (long) MAX_SECONDES * Piste.FE) throw new IOException(L.t("Morceau trop long : 15 minutes au maximum (mémoire du téléphone)."));
                    codec.releaseOutputBuffer(is, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) finSortie = true;
                    if (dureeUs > 0 && prog != null) { int pct = (int) Math.min(99, info.presentationTimeUs * 100 / dureeUs); if (pct != dernierPct) { dernierPct = pct; prog.avance(pct); } }
                }
            }
        } catch (OutOfMemoryError oom) {
            throw new IOException(L.t("Mémoire insuffisante : vide une platine puis réessaie."));
        } finally {
            try { codec.stop(); } catch (Exception ignore) { }
            codec.release(); ex.release();
        }
        if (sortie.trames() < Piste.FE / 2) throw new IOException(L.t("Fichier vide ou trop court."));
        return new Piste(sortie.versTableau(), nom(c, u), u.toString());
    }

    private static short sat(float v) { return (short) Math.max(-32768, Math.min(32767, v)); }

    /** Tableau qui grandit, sans copier à chaque ajout. */
    private static final class Tampon {
        short[] d; int n;
        Tampon(int cap) { d = new short[Math.max(8192, cap)]; }
        void ajouter(short g, short dr) { if (n + 2 > d.length) d = java.util.Arrays.copyOf(d, (int) Math.min(Integer.MAX_VALUE - 8, d.length * 3L / 2)); d[n++] = g; d[n++] = dr; }
        long trames() { return n / 2; }
        short[] versTableau() { return n == d.length ? d : java.util.Arrays.copyOf(d, n); }
    }
}
