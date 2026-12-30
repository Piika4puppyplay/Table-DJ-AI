package fr.piika.pupdj.coeur.analyse;

import java.io.*;
import java.util.*;

/**
 * Lecture et écriture de fichiers MIDI standards (.mid), pour apprendre des
 * mélodies et exporter celles que l'IA propose. Quand plusieurs notes sonnent
 * en même temps, la plus haute est gardée (la mélodie).
 */
public final class Midi {
    private Midi() { }

    /** Résultat : jetons au double-croche + tempo trouvé dans le fichier. */
    public static final class Lu { public final int[] jetons; public final double bpm; Lu(int[] j, double b) { jetons = j; bpm = b; } }

    public static Lu lire(byte[] donnees) throws IOException {
        try { return lireSansGarde(donnees); }
        catch (ArrayIndexOutOfBoundsException | NegativeArraySizeException | EOFException e) { throw new IOException("Fichier MIDI tronqué ou abîmé."); }
    }

    private static Lu lireSansGarde(byte[] donnees) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(donnees));
        if (in.readInt() != 0x4D546864) throw new IOException("Ce n'est pas un fichier MIDI (en-tête MThd absent).");
        int lg = in.readInt(); in.readShort(); int nbPistes = in.readUnsignedShort(); int division = in.readUnsignedShort();
        in.skipBytes(lg - 6);
        if ((division & 0x8000) != 0) throw new IOException("MIDI en temps SMPTE : pas encore pris en charge.");
        double usParNoire = 500000; // 120 BPM par défaut
        // notes : [début (ticks), fin (ticks), hauteur]
        List<long[]> notes = new ArrayList<>();
        for (int p = 0; p < nbPistes; p++) {
            if (in.available() < 8) break;
            int id = in.readInt(); int taille = in.readInt();
            if (taille < 0 || taille > in.available()) throw new IOException("Fichier MIDI tronqué.");
            byte[] piste = new byte[taille]; in.readFully(piste);
            if (id != 0x4D54726B) continue;
            long tick = 0; int i = 0, statut = 0; long[] ouvertes = new long[128]; Arrays.fill(ouvertes, -1);
            while (i < piste.length) {
                long delta = 0; int b;
                do { b = piste[i++] & 0xFF; delta = (delta << 7) | (b & 0x7F); } while ((b & 0x80) != 0 && i < piste.length);
                tick += delta;
                if (i >= piste.length) break;
                int c = piste[i] & 0xFF;
                // Les méta-événements et SysEx n'entrent pas dans le « statut courant ».
                if (c == 0xFF || c == 0xF0 || c == 0xF7) i++; else if (c >= 0x80) { statut = c; i++; }
                if (c < 0x80 && statut == 0) throw new IOException("Fichier MIDI abîmé (donnée sans statut).");
                int type = statut & 0xF0;
                if (c == 0xFF) {
                    int meta = piste[i++] & 0xFF; long l = 0;
                    do { b = piste[i++] & 0xFF; l = (l << 7) | (b & 0x7F); } while ((b & 0x80) != 0);
                    if (meta == 0x51 && l == 3) usParNoire = ((piste[i] & 0xFF) << 16) | ((piste[i + 1] & 0xFF) << 8) | (piste[i + 2] & 0xFF);
                    i += (int) l; if (meta == 0x2F) break; continue;
                }
                if (c == 0xF0 || c == 0xF7) {
                    long l = 0; do { b = piste[i++] & 0xFF; l = (l << 7) | (b & 0x7F); } while ((b & 0x80) != 0);
                    i += (int) l; continue;
                }
                int canal = statut & 0x0F;
                if (type == 0x90 || type == 0x80) {
                    int note = piste[i++] & 0x7F, vel = piste[i++] & 0x7F;
                    if (canal == 9) continue; // canal 10 = batterie, pas de mélodie
                    if (type == 0x90 && vel > 0) { ouvertes[note] = tick; }
                    else if (ouvertes[note] >= 0) { notes.add(new long[]{ouvertes[note], tick, note}); ouvertes[note] = -1; }
                } else if (type == 0xC0 || type == 0xD0) i += 1; else i += 2;
            }
        }
        double bpm = 60_000_000.0 / usParNoire;
        if (notes.isEmpty()) return new Lu(new int[0], bpm);
        long fin = 0; for (long[] n : notes) fin = Math.max(fin, n[1]);
        double ticksParPas = division / 4.0;
        int nbPas = (int) Math.ceil(fin / ticksParPas) + 1;
        if (nbPas > 200_000) throw new IOException("Fichier MIDI trop long.");
        int[] haut = new int[nbPas]; boolean[] attaque = new boolean[nbPas]; Arrays.fill(haut, -1);
        for (long[] n : notes) {
            int d = (int) Math.round(n[0] / ticksParPas), f = Math.max(d + 1, (int) Math.round(n[1] / ticksParPas));
            for (int s = d; s < Math.min(f, nbPas); s++) {
                if (n[2] > haut[s]) { haut[s] = (int) n[2]; attaque[s] = s == d; }
                else if (n[2] == haut[s] && s == d) attaque[s] = true;
            }
        }
        int[] j = new int[nbPas];
        for (int s = 0; s < nbPas; s++) {
            if (haut[s] < 0) j[s] = Melodie.SILENCE;
            else if (!attaque[s] && s > 0 && haut[s - 1] == haut[s]) j[s] = Melodie.TENUE;
            else j[s] = Melodie.jetonNote(haut[s]);
        }
        return new Lu(j, bpm);
    }

    /** Écrit des jetons en fichier MIDI format 0 (une piste), 480 ticks par noire. */
    public static byte[] ecrire(int[] jetons, double bpm) {
        ByteArrayOutputStream piste = new ByteArrayOutputStream();
        int us = (int) Math.round(60_000_000.0 / (bpm > 0 ? bpm : 120));
        ecrireDelta(piste, 0); piste.write(0xFF); piste.write(0x51); piste.write(3);
        piste.write((us >> 16) & 0xFF); piste.write((us >> 8) & 0xFF); piste.write(us & 0xFF);
        int pas = 120, attente = 0, enCours = -1;
        for (int s = 0; s <= jetons.length; s++) {
            int j = s < jetons.length ? jetons[s] : Melodie.SILENCE;
            if (j == Melodie.TENUE && enCours >= 0) { attente += pas; continue; }
            if (enCours >= 0) { ecrireDelta(piste, attente); piste.write(0x80); piste.write(enCours); piste.write(0); attente = 0; enCours = -1; }
            if (j >= Melodie.PREMIERE_NOTE) {
                enCours = Melodie.midiDuJeton(j);
                ecrireDelta(piste, attente); piste.write(0x90); piste.write(enCours); piste.write(100); attente = 0;
            }
            attente += pas;
        }
        ecrireDelta(piste, 0); piste.write(0xFF); piste.write(0x2F); piste.write(0);
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(f);
        try {
            o.writeInt(0x4D546864); o.writeInt(6); o.writeShort(0); o.writeShort(1); o.writeShort(480);
            o.writeInt(0x4D54726B); o.writeInt(piste.size()); o.write(piste.toByteArray());
        } catch (IOException impossible) { throw new IllegalStateException(impossible); }
        return f.toByteArray();
    }

    private static void ecrireDelta(ByteArrayOutputStream o, int v) {
        int buf = v & 0x7F;
        while ((v >>= 7) > 0) { buf <<= 8; buf |= ((v & 0x7F) | 0x80); }
        while (true) { o.write(buf & 0xFF); if ((buf & 0x80) != 0) buf >>= 8; else break; }
    }
}
