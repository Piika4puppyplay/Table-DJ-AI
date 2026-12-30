package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.platine.Enchaineur;
import java.io.IOException;

/**
 * L'IA qui note les enchaînements et apprend tes goûts de DJ.
 * Point de départ = règles de DJ confirmé (tempo proche, tonalités voisines
 * sur la roue Camelot, style adapté à l'écart) ; ensuite chaque note que tu
 * donnes (👍 / 👎, ou un enchaînement annulé) ajuste les poids.
 * Modèle : régression logistique sur 7 caractéristiques, exportable en ONNX.
 */
public final class MemoireMix {
    public static final int N = 7;
    // [biais, écart tempo (/10 %), distance Camelot (/6), agressif, normal, superposition, écart × (superposition − agressif)]
    // Règle de DJ : gros écart de tempo → coupe courte ; tempos identiques → long fondu possible.
    final float[] w = {1.6f, -3.0f, -2.2f, -0.6f, 0.4f, 0.1f, -2.5f};
    public volatile int notesRecues;

    public static float[] caracteristiques(double bpmA, double bpmB, int distanceCamelot, Enchaineur.Style s) {
        double ecart = bpmA > 0 && bpmB > 0 ? Math.abs(bpmA - bpmB) / bpmA * 100 : 8;
        ecart = Math.min(ecart, Math.abs(bpmA - 2 * bpmB) / bpmA * 100 + 1); // demi/double tempo
        float e = (float) Math.min(2, ecart / 10);
        return new float[]{1, e, Math.min(1, distanceCamelot / 6f),
                s == Enchaineur.Style.AGRESSIF ? 1 : 0, s == Enchaineur.Style.NORMAL ? 1 : 0,
                s == Enchaineur.Style.SUPERPOSITION ? 1 : 0,
                s == Enchaineur.Style.SUPERPOSITION ? e : (s == Enchaineur.Style.AGRESSIF ? -e : 0)};
    }

    /** Probabilité (0..1) que l'enchaînement te plaise. */
    public double note(float[] x) { double z = 0; for (int i = 0; i < N; i++) z += w[i] * x[i]; return 1 / (1 + Math.exp(-z)); }

    /** Le style que l'IA recommande pour ces deux morceaux. */
    public Enchaineur.Style meilleurStyle(double bpmA, double bpmB, int dist) {
        Enchaineur.Style best = Enchaineur.Style.NORMAL; double b = -1;
        for (Enchaineur.Style s : Enchaineur.Style.values()) { double n = note(caracteristiques(bpmA, bpmB, dist, s)); if (n > b) { b = n; best = s; } }
        return best;
    }

    /** Apprend d'une note : 1 = j'aime, 0 = je n'aime pas. */
    public void apprendre(float[] x, double cible) {
        double p = note(x), g = p - cible; float lr = 0.25f;
        for (int i = 0; i < N; i++) w[i] -= lr * g * x[i];
        notesRecues++;
    }

    public byte[] versOnnx() {
        return new Onnx.Modele("memoire_mix_puppy")
                .tenseur("W", w.clone(), N, 1).tenseur("B", new float[]{0}, 1)
                .entree("caracteristiques", N)
                .noeud("Gemm", "logistique", new String[]{"caracteristiques", "W", "B"}, new String[]{"z"})
                .noeud("Sigmoid", "sigmoide", new String[]{"z"}, new String[]{"note"})
                .sortie("note", 1)
                .meta("pupdj.type", "memoire_mix").meta("pupdj.version", "1")
                .meta("caracteristiques", "biais=1, ecart_tempo_pourcent/10, distance_camelot/6, agressif, normal, superposition, ecart*(superposition-agressif)")
                .meta("notes_recues", String.valueOf(notesRecues))
                .octets();
    }

    public static MemoireMix depuisOnnx(byte[] b) throws IOException {
        Onnx.Lu lu = Onnx.lire(b);
        if (!"memoire_mix".equals(lu.meta.get("pupdj.type")))
            throw new IOException("Ce modèle ONNX n'est pas une mémoire de mix de la Table DJ : il ne peut pas être chargé ici.");
        MemoireMix m = new MemoireMix(); ReseauMelodie.copier(lu, "W", m.w);
        try { m.notesRecues = Integer.parseInt(lu.meta.getOrDefault("notes_recues", "0")); } catch (NumberFormatException e) { m.notesRecues = 0; }
        return m;
    }
}
