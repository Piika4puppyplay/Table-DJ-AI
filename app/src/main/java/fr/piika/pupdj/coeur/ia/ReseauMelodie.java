package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import java.io.IOException;
import java.util.*;

/**
 * L'IA qui apprend les mélodies : un petit réseau de neurones (perceptron à
 * 2 couches cachées) qui, à partir des 16 dernières double-croches (une
 * mesure), prédit la suivante. Il apprend sur l'appareil, à partir de tes
 * morceaux, de fichiers MIDI ou de l'amorçage théorique, et s'exporte en ONNX.
 *
 * Entrée : 16 jetons « un parmi 50 » mis bout à bout = 800 nombres.
 * Couches : 800 → 128 (ReLU) → 128 (ReLU) → 50 (softmax).
 */
public final class ReseauMelodie {
    public static final int CONTEXTE = 16, J = Melodie.NB_JETONS, ENTREE = CONTEXTE * J, C1 = 128, C2 = 128;
    final float[] w1 = new float[ENTREE * C1], b1 = new float[C1];
    final float[] w2 = new float[C1 * C2], b2 = new float[C2];
    final float[] w3 = new float[C2 * J], b3 = new float[J];
    public volatile long exemplesVus;
    public volatile double derniereErreur = Double.NaN;
    public volatile String origine = "neuf";

    public ReseauMelodie(long graine) {
        Random r = new Random(graine);
        init(w2, C1, r); init(w3, C2, r);
        // He : variance 2/entrées actives (16 entrées actives sur 800)
        float s1 = (float) Math.sqrt(2.0 / CONTEXTE);
        for (int i = 0; i < w1.length; i++) w1[i] = (float) (r.nextGaussian() * s1);
    }

    private static void init(float[] w, double entrees, Random r) {
        float s = (float) Math.sqrt(2.0 / entrees); for (int i = 0; i < w.length; i++) w[i] = (float) (r.nextGaussian() * s);
    }

    /** Probabilités du jeton suivant. contexte.length == CONTEXTE. */
    public float[] predire(int[] contexte) {
        float[] h1 = new float[C1], h2 = new float[C2], o = new float[J];
        avant(contexte, h1, h2, o); return o;
    }

    private void avant(int[] ctx, float[] h1, float[] h2, float[] o) {
        System.arraycopy(b1, 0, h1, 0, C1);
        for (int p = 0; p < CONTEXTE; p++) { int ligne = (p * J + ctx[p]) * C1; for (int k = 0; k < C1; k++) h1[k] += w1[ligne + k]; }
        for (int k = 0; k < C1; k++) if (h1[k] < 0) h1[k] = 0;
        System.arraycopy(b2, 0, h2, 0, C2);
        for (int a = 0; a < C1; a++) { float v = h1[a]; if (v == 0) continue; int l = a * C2; for (int k = 0; k < C2; k++) h2[k] += v * w2[l + k]; }
        for (int k = 0; k < C2; k++) if (h2[k] < 0) h2[k] = 0;
        System.arraycopy(b3, 0, o, 0, J);
        for (int a = 0; a < C2; a++) { float v = h2[a]; if (v == 0) continue; int l = a * J; for (int k = 0; k < J; k++) o[k] += v * w3[l + k]; }
        float max = -Float.MAX_VALUE; for (float v : o) max = Math.max(max, v);
        double s = 0; for (int k = 0; k < J; k++) { o[k] = (float) Math.exp(o[k] - max); s += o[k]; }
        for (int k = 0; k < J; k++) o[k] /= s;
    }

    /** Copie indépendante (pour apprendre sur une copie et ne garder le résultat que s'il est sain). */
    public ReseauMelodie copie() {
        ReseauMelodie r = new ReseauMelodie(0);
        System.arraycopy(w1, 0, r.w1, 0, w1.length); System.arraycopy(b1, 0, r.b1, 0, b1.length);
        System.arraycopy(w2, 0, r.w2, 0, w2.length); System.arraycopy(b2, 0, r.b2, 0, b2.length);
        System.arraycopy(w3, 0, r.w3, 0, w3.length); System.arraycopy(b3, 0, r.b3, 0, b3.length);
        r.exemplesVus = exemplesVus; r.derniereErreur = derniereErreur; r.origine = origine; return r;
    }

    /** Erreur moyenne (entropie croisée) sur des suites, sans rien apprendre. */
    public double evaluer(List<int[]> suites) {
        double s = 0; long n = 0; int[] ctx = new int[CONTEXTE];
        for (int[] suite : suites) for (int pos = 0; pos < suite.length; pos++) {
            for (int p = 0; p < CONTEXTE; p++) { int q = pos - CONTEXTE + p; ctx[p] = q < 0 ? Melodie.SILENCE : suite[q]; }
            float[] o = predire(ctx); s += -Math.log(Math.max(1e-7, o[suite[pos]])); n++;
        }
        return n == 0 ? Double.NaN : s / n;
    }

    /** Tous les poids sont des nombres finis ? */
    public boolean sain() {
        for (float[] t : new float[][]{w1, b1, w2, b2, w3, b3}) for (float x : t) if (Float.isNaN(x) || Float.isInfinite(x) || Math.abs(x) > 1e4) return false;
        return true;
    }

    public interface Suivi { boolean continuer(int passe, int passes, double erreur); }

    /**
     * Apprend sur des suites de jetons. Transpositions aléatoires (±5 demi-tons)
     * pour apprendre les formes mélodiques plutôt qu'une hauteur précise.
     */
    public double apprendre(List<int[]> suites, int passes, double pasApprentissage, long graine, Suivi suivi) {
        Random r = new Random(graine);
        List<int[]> ex = new ArrayList<>(); // [index suite, position]
        for (int s = 0; s < suites.size(); s++) for (int i = 0; i < suites.get(s).length; i++) ex.add(new int[]{s, i});
        if (ex.isEmpty()) return Double.NaN;
        float[] h1 = new float[C1], h2 = new float[C2], o = new float[J], g3 = new float[J], g2 = new float[C2], g1 = new float[C1];
        int[] ctx = new int[CONTEXTE]; double erreur = 0;
        for (int passe = 0; passe < passes; passe++) {
            Collections.shuffle(ex, r); double somme = 0;
            float lr = (float) (pasApprentissage * (1 - 0.7 * passe / (double) Math.max(1, passes)));
            int[] transp = new int[suites.size()];
            for (int s = 0; s < transp.length; s++) transp[s] = r.nextInt(11) - 5;
            for (int[] e : ex) {
                int[] suite = suites.get(e[0]); int pos = e[1], d = transp[e[0]];
                for (int p = 0; p < CONTEXTE; p++) { int q = pos - CONTEXTE + p; ctx[p] = q < 0 ? Melodie.SILENCE : tr(suite[q], d); }
                int cible = tr(suite[pos], d);
                avant(ctx, h1, h2, o);
                somme += -Math.log(Math.max(1e-7, o[cible]));
                for (int k = 0; k < J; k++) g3[k] = o[k] - (k == cible ? 1 : 0);
                Arrays.fill(g2, 0);
                for (int a = 0; a < C2; a++) { float v = h2[a]; int l = a * J; float acc = 0;
                    for (int k = 0; k < J; k++) { acc += g3[k] * w3[l + k]; if (v != 0) w3[l + k] -= lr * v * g3[k]; }
                    g2[a] = v > 0 ? acc : 0; }
                for (int k = 0; k < J; k++) b3[k] -= lr * g3[k];
                Arrays.fill(g1, 0);
                for (int a = 0; a < C1; a++) { float v = h1[a]; int l = a * C2; float acc = 0;
                    for (int k = 0; k < C2; k++) { acc += g2[k] * w2[l + k]; if (v != 0) w2[l + k] -= lr * v * g2[k]; }
                    g1[a] = v > 0 ? acc : 0; }
                for (int k = 0; k < C2; k++) b2[k] -= lr * g2[k];
                for (int p = 0; p < CONTEXTE; p++) { int ligne = (p * J + ctx[p]) * C1; for (int k = 0; k < C1; k++) w1[ligne + k] -= lr * g1[k]; }
                for (int k = 0; k < C1; k++) b1[k] -= lr * g1[k];
                exemplesVus++;
            }
            erreur = somme / ex.size(); derniereErreur = erreur;
            if (suivi != null && !suivi.continuer(passe + 1, passes, erreur)) break;
        }
        return erreur;
    }

    private static int tr(int j, int d) { return j >= Melodie.PREMIERE_NOTE ? Melodie.jetonNote(Melodie.midiDuJeton(j) + d) : j; }

    /**
     * Invente une mélodie. Compétence DJ : si une tonalité est donnée, les notes
     * hors gamme sont interdites, pour que l'idée colle au morceau qui joue.
     * @param tonique 0..11 ou -1 pour libre
     */
    public int[] inventer(int[] amorce, int pas, double temperature, int tonique, boolean mineur, long graine) {
        Random r = new Random(graine);
        int[] ctx = new int[CONTEXTE]; Arrays.fill(ctx, Melodie.SILENCE);
        if (amorce != null) for (int i = 0; i < Math.min(CONTEXTE, amorce.length); i++) ctx[CONTEXTE - Math.min(CONTEXTE, amorce.length) + i] = amorce[amorce.length - Math.min(CONTEXTE, amorce.length) + i];
        int[] gamme = mineur ? new int[]{0, 2, 3, 5, 7, 8, 10} : new int[]{0, 2, 4, 5, 7, 9, 11};
        int[] sortie = new int[pas];
        for (int s = 0; s < pas; s++) {
            float[] p = predire(ctx); double[] q = new double[J]; double somme = 0;
            for (int k = 0; k < J; k++) {
                if (tonique >= 0 && k >= Melodie.PREMIERE_NOTE) {
                    int pc = ((Melodie.midiDuJeton(k) - tonique) % 12 + 12) % 12; boolean ok = false;
                    for (int g : gamme) if (g == pc) ok = true;
                    if (!ok) continue;
                }
                if (k == Melodie.TENUE && ctx[CONTEXTE - 1] == Melodie.SILENCE) continue; // rien à tenir
                q[k] = Math.pow(Math.max(1e-9, p[k]), 1.0 / Math.max(0.05, temperature)); somme += q[k];
            }
            double x = r.nextDouble() * somme; int choix = Melodie.SILENCE;
            for (int k = 0; k < J; k++) { x -= q[k]; if (x <= 0 && q[k] > 0) { choix = k; break; } }
            sortie[s] = choix;
            System.arraycopy(ctx, 1, ctx, 0, CONTEXTE - 1); ctx[CONTEXTE - 1] = choix;
        }
        return sortie;
    }

    // ---------- ONNX ----------
    public byte[] versOnnx() {
        return new Onnx.Modele("melodie_puppy")
                .tenseur("W1", w1, ENTREE, C1).tenseur("B1", b1, C1)
                .tenseur("W2", w2, C1, C2).tenseur("B2", b2, C2)
                .tenseur("W3", w3, C2, J).tenseur("B3", b3, J)
                .entree("contexte", ENTREE)
                .noeud("Gemm", "couche1", new String[]{"contexte", "W1", "B1"}, new String[]{"z1"})
                .noeud("Relu", "relu1", new String[]{"z1"}, new String[]{"h1"})
                .noeud("Gemm", "couche2", new String[]{"h1", "W2", "B2"}, new String[]{"z2"})
                .noeud("Relu", "relu2", new String[]{"z2"}, new String[]{"h2"})
                .noeud("Gemm", "couche3", new String[]{"h2", "W3", "B3"}, new String[]{"logits"})
                .noeud("Softmax", "softmax", new String[]{"logits"}, new String[]{"probabilites"}, "axis", 1L)
                .sortie("probabilites", J)
                .meta("pupdj.type", "melodie")
                .meta("pupdj.version", "1")
                .meta("contexte", String.valueOf(CONTEXTE))
                .meta("jetons", "50 par pas de double-croche : 0=silence, 1=note tenue, 2..49=attaque note MIDI 36..83")
                .meta("entree", "16 derniers jetons, chacun en vecteur un-parmi-50, mis bout à bout (le plus ancien d'abord)")
                .meta("exemples_vus", String.valueOf(exemplesVus))
                .meta("origine", origine)
                .octets();
    }

    /** Recharge un modèle exporté par cette appli. Refuse tout autre modèle, avec la raison. */
    public static ReseauMelodie depuisOnnx(byte[] donnees) throws IOException {
        Onnx.Lu lu = Onnx.lire(donnees);
        if (!"melodie".equals(lu.meta.get("pupdj.type")))
            throw new IOException("Ce modèle ONNX n'a pas été créé par la Table DJ (IA mélodie) : sa structure est inconnue, il ne peut pas être chargé.");
        ReseauMelodie r = new ReseauMelodie(0);
        copier(lu, "W1", r.w1); copier(lu, "B1", r.b1); copier(lu, "W2", r.w2); copier(lu, "B2", r.b2); copier(lu, "W3", r.w3); copier(lu, "B3", r.b3);
        try { r.exemplesVus = Long.parseLong(lu.meta.getOrDefault("exemples_vus", "0")); } catch (NumberFormatException e) { r.exemplesVus = 0; }
        r.origine = lu.meta.getOrDefault("origine", "importé");
        return r;
    }

    public static void copier(Onnx.Lu lu, String nom, float[] dest) throws IOException {
        float[] v = lu.tenseurs.get(nom);
        if (v == null || v.length != dest.length) throw new IOException("Tenseur « " + nom + " » absent ou de mauvaise taille : modèle incompatible avec cette version.");
        for (float x : v) if (Float.isNaN(x) || Float.isInfinite(x)) throw new IOException("Tenseur « " + nom + " » abîmé (valeurs non finies).");
        System.arraycopy(v, 0, dest, 0, dest.length);
    }
}
