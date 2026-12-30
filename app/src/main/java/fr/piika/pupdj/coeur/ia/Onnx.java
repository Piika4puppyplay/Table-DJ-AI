package fr.piika.pupdj.coeur.ia;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Écriture et lecture de modèles au format ONNX (le format d'échange standard
 * des IA : lisible par ONNX Runtime, PyTorch, TensorFlow, Netron…).
 * Encodage protobuf écrit à la main : aucune bibliothèque externe.
 * Seuls les opérateurs utilisés ici sont produits (Gemm, Relu, Softmax, Sigmoid).
 */
public final class Onnx {
    public static final int OPSET = 13, IR_VERSION = 8, FLOAT = 1;

    // ---------- écriture ----------
    public static final class Modele {
        final List<byte[]> noeuds = new ArrayList<>(), initialiseurs = new ArrayList<>(),
                entrees = new ArrayList<>(), sorties = new ArrayList<>(), meta = new ArrayList<>();
        final String nom;
        public Modele(String nom) { this.nom = nom; }

        public Modele tenseur(String nom, float[] valeurs, long... dims) {
            Pb t = new Pb();
            for (long d : dims) t.varint(1, d);
            t.varint(2, FLOAT);
            t.chaine(8, nom);
            ByteBuffer bb = ByteBuffer.allocate(valeurs.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (float v : valeurs) bb.putFloat(v);
            t.octets(9, bb.array());
            initialiseurs.add(t.fin()); return this;
        }

        public Modele noeud(String op, String nom, String[] in, String[] out, Object... attributs) {
            Pb n = new Pb();
            for (String s : in) n.chaine(1, s);
            for (String s : out) n.chaine(2, s);
            n.chaine(3, nom); n.chaine(4, op);
            for (int i = 0; i + 1 < attributs.length; i += 2) {
                Pb a = new Pb(); a.chaine(1, (String) attributs[i]);
                Object v = attributs[i + 1];
                if (v instanceof Float) { a.flottant(2, (Float) v); a.varint(20, 1); }
                else { a.varint(3, ((Number) v).longValue()); a.varint(20, 2); }
                n.message(5, a.fin());
            }
            noeuds.add(n.fin()); return this;
        }

        /** Entrée ou sortie : la 1re dimension est le lot (« N », variable). */
        public Modele entree(String nom, long largeur) { entrees.add(valeur(nom, largeur)); return this; }
        public Modele sortie(String nom, long largeur) { sorties.add(valeur(nom, largeur)); return this; }
        public Modele meta(String cle, String val) { Pb p = new Pb(); p.chaine(1, cle); p.chaine(2, val); meta.add(p.fin()); return this; }

        private static byte[] valeur(String nom, long largeur) {
            Pb d1 = new Pb(); d1.chaine(2, "N");
            Pb d2 = new Pb(); d2.varint(1, largeur);
            Pb forme = new Pb(); forme.message(1, d1.fin()); forme.message(1, d2.fin());
            Pb tt = new Pb(); tt.varint(1, FLOAT); tt.message(2, forme.fin());
            Pb type = new Pb(); type.message(1, tt.fin());
            Pb v = new Pb(); v.chaine(1, nom); v.message(2, type.fin());
            return v.fin();
        }

        public byte[] octets() {
            Pb g = new Pb();
            for (byte[] b : noeuds) g.message(1, b);
            g.chaine(2, nom);
            for (byte[] b : initialiseurs) g.message(5, b);
            for (byte[] b : entrees) g.message(11, b);
            for (byte[] b : sorties) g.message(12, b);
            Pb op = new Pb(); op.chaine(1, ""); op.varint(2, OPSET);
            Pb m = new Pb();
            m.varint(1, IR_VERSION);
            m.chaine(2, "Table DJ Puppy"); m.chaine(3, "1.0");
            m.message(7, g.fin());
            m.message(8, op.fin());
            for (byte[] b : meta) m.message(14, b);
            return m.fin();
        }
    }

    /** Petit encodeur protobuf. */
    static final class Pb {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream();
        void cle(int champ, int type) { brut((long) champ << 3 | type); }
        void brut(long v) { while ((v & ~0x7FL) != 0) { o.write((int) ((v & 0x7F) | 0x80)); v >>>= 7; } o.write((int) v); }
        void varint(int champ, long v) { cle(champ, 0); brut(v); }
        void octets(int champ, byte[] b) { cle(champ, 2); brut(b.length); o.write(b, 0, b.length); }
        void chaine(int champ, String s) { octets(champ, s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        void message(int champ, byte[] b) { octets(champ, b); }
        void flottant(int champ, float f) { cle(champ, 5); int i = Float.floatToIntBits(f); for (int k = 0; k < 4; k++) o.write((i >>> (8 * k)) & 0xFF); }
        byte[] fin() { return o.toByteArray(); }
    }

    // ---------- lecture ----------
    public static final class Lu {
        public final Map<String, float[]> tenseurs = new HashMap<>();
        public final Map<String, long[]> formes = new HashMap<>();
        public final Map<String, String> meta = new HashMap<>();
        public final List<String> operateurs = new ArrayList<>();
    }

    public static Lu lire(byte[] b) throws IOException {
        Lu lu = new Lu();
        Lecteur m = new Lecteur(b, 0, b.length);
        boolean graphe = false;
        while (m.reste()) {
            int k = (int) m.brut(); int champ = k >>> 3, type = k & 7;
            if (champ == 7 && type == 2) { graphe = true; lireGraphe(m.sous(), lu); }
            else if (champ == 14 && type == 2) {
                Lecteur e = m.sous(); String c = null, v = null;
                while (e.reste()) { int kk = (int) e.brut(); if ((kk >>> 3) == 1) c = e.chaine(); else if ((kk >>> 3) == 2) v = e.chaine(); else e.sauter(kk & 7); }
                if (c != null) lu.meta.put(c, v);
            } else m.sauter(type);
        }
        if (!graphe) throw new IOException("Fichier ONNX sans graphe.");
        return lu;
    }

    private static void lireGraphe(Lecteur g, Lu lu) throws IOException {
        while (g.reste()) {
            int k = (int) g.brut(); int champ = k >>> 3, type = k & 7;
            if (champ == 5 && type == 2) {
                Lecteur t = g.sous(); List<Long> dims = new ArrayList<>(); String nom = null; float[] val = null; int dt = FLOAT;
                List<Float> fd = new ArrayList<>();
                while (t.reste()) {
                    int kk = (int) t.brut(); int c = kk >>> 3, ty = kk & 7;
                    if (c == 1 && ty == 0) dims.add(t.brut());
                    else if (c == 1 && ty == 2) { Lecteur p = t.sous(); while (p.reste()) dims.add(p.brut()); }
                    else if (c == 2) dt = (int) t.brut();
                    else if (c == 8) nom = t.chaine();
                    else if (c == 9) { byte[] raw = t.octetsBruts(); ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN); val = new float[raw.length / 4]; for (int i = 0; i < val.length; i++) val[i] = bb.getFloat(); }
                    else if (c == 4 && ty == 2) { Lecteur p = t.sous(); while (p.reste()) fd.add(Float.intBitsToFloat(p.fixe32())); }
                    else if (c == 4 && ty == 5) fd.add(Float.intBitsToFloat(t.fixe32()));
                    else t.sauter(ty);
                }
                if (dt != FLOAT) throw new IOException("Tenseur « " + nom + " » : seuls les nombres à virgule 32 bits sont acceptés.");
                if (val == null) { val = new float[fd.size()]; for (int i = 0; i < val.length; i++) val[i] = fd.get(i); }
                long[] d = new long[dims.size()]; for (int i = 0; i < d.length; i++) d[i] = dims.get(i);
                lu.tenseurs.put(nom, val); lu.formes.put(nom, d);
            } else if (champ == 1 && type == 2) {
                Lecteur n = g.sous();
                while (n.reste()) { int kk = (int) n.brut(); if ((kk >>> 3) == 4) lu.operateurs.add(n.chaine()); else n.sauter(kk & 7); }
            } else g.sauter(type);
        }
    }

    static final class Lecteur {
        final byte[] b; int i; final int fin;
        Lecteur(byte[] b, int d, int f) { this.b = b; i = d; fin = f; }
        boolean reste() { return i < fin; }
        long brut() throws IOException { long v = 0; int s = 0; while (true) { if (i >= fin) throw new IOException("Fichier ONNX tronqué."); int x = b[i++] & 0xFF; v |= (long) (x & 0x7F) << s; if (x < 0x80) return v; s += 7; if (s > 63) throw new IOException("Fichier ONNX abîmé."); } }
        int fixe32() throws IOException { if (i + 4 > fin) throw new IOException("Fichier ONNX tronqué."); int v = (b[i] & 0xFF) | (b[i + 1] & 0xFF) << 8 | (b[i + 2] & 0xFF) << 16 | (b[i + 3] & 0xFF) << 24; i += 4; return v; }
        Lecteur sous() throws IOException { long l = brut(); if (l < 0 || i + l > fin) throw new IOException("Fichier ONNX abîmé."); Lecteur s = new Lecteur(b, i, (int) (i + l)); i += (int) l; return s; }
        byte[] octetsBruts() throws IOException { Lecteur s = sous(); return Arrays.copyOfRange(b, s.i, s.fin); }
        String chaine() throws IOException { return new String(octetsBruts(), java.nio.charset.StandardCharsets.UTF_8); }
        void sauter(int type) throws IOException {
            switch (type) { case 0: brut(); break; case 1: i += 8; break; case 2: sous(); break; case 5: i += 4; break;
                default: throw new IOException("Fichier ONNX : type de champ inconnu " + type + "."); }
        }
    }
}
