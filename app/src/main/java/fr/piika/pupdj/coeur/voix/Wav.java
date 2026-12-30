package fr.piika.pupdj.coeur.voix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Lit un WAV PCM 16 bits (mono ou stéréo, toute fréquence) et le rend en stéréo 44,1 kHz. Sans Android : testable. */
public final class Wav {
    private Wav() { }

    public static short[] lire(byte[] b) {
        ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (b.length < 44 || x.getInt(0) != 0x46464952 || x.getInt(8) != 0x45564157) throw new IllegalArgumentException("pas un WAV");
        int pos = 12, canaux = 1, fe = 44100, bits = 16, debut = -1, taille = 0;
        while (pos + 8 <= b.length) {
            int id = x.getInt(pos), lg = x.getInt(pos + 4);
            if (id == 0x20746d66) { canaux = x.getShort(pos + 10); fe = x.getInt(pos + 12); bits = x.getShort(pos + 22); }
            else if (id == 0x61746164) { debut = pos + 8; taille = Math.min(lg < 0 ? Integer.MAX_VALUE : lg, b.length - debut); break; }
            pos += 8 + Math.max(0, lg) + (lg & 1);
        }
        if (debut < 0 || bits != 16 || canaux < 1 || canaux > 2 || fe < 8000 || fe > 192000) throw new IllegalArgumentException("WAV non pris en charge");
        int n = taille / (2 * canaux);
        double r = fe / 44100.0; int m = (int) (n / r);
        short[] out = new short[2 * m];
        for (int i = 0; i < m; i++) {
            double p = i * r; int i0 = (int) p; double f = p - i0; int i1 = Math.min(n - 1, i0 + 1);
            for (int c = 0; c < 2; c++) {
                int cc = Math.min(c, canaux - 1);
                double a = x.getShort(debut + 2 * (i0 * canaux + cc)), bb = x.getShort(debut + 2 * (i1 * canaux + cc));
                out[2 * i + c] = (short) Math.round(a + (bb - a) * f);
            }
        }
        return out;
    }
}
