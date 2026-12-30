package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.ia.Onnx;
import fr.piika.pupdj.coeur.ia.ReseauMelodie;
import java.io.IOException;
import java.util.Random;

/**
 * L'IA compositrice, À PART de tes deux IA (mélodie et mémoire de mix) : elle a son
 * propre modèle de rythmes par style et sa propre copie de l'IA mélodie, qu'elle ne
 * partage avec personne. Elle part du pré-réglage de chaque style, puis apprend :
 *  - des boucles libres de droits que tu lui donnes (jamais des sons commerciaux) ;
 *  - de tes avis sur ses morceaux (😍 / 👎).
 * Exportable au format ONNX (rythmes) ; sa mélodie s'exporte comme l'IA mélodie.
 */
public final class CompositriceIA {
    public static final int N = Style.values().length, L = Style.INSTRUMENTS * 16;
    final float[] rythmes = new float[N * L];
    final float[] experience = new float[N];
    /** Sa propre IA mélodie (copie, jamais celle de tes modèles). */
    public volatile ReseauMelodie melodie;
    private final float[][] dernier = new float[N][];

    public CompositriceIA(ReseauMelodie melodiePropre) {
        melodie = melodiePropre;
        for (Style s : Style.values()) System.arraycopy(s.rythmeDeBase(), 0, rythmes, s.ordinal() * L, L);
    }

    public synchronized float[] rythme(Style s) { float[] r = new float[L]; System.arraycopy(rythmes, s.ordinal() * L, r, 0, L); return r; }
    public synchronized float experience(Style s) { return experience[s.ordinal()]; }

    /** Une mesure de rythme tirée du modèle : 0 = rien, 1 = coup, 2 = accent (les temps forts sûrs). */
    public byte[] mesure(Style s, double audace, Random h) {
        float[] r = rythme(s); byte[] m = new byte[L];
        for (int i = 0; i < L; i++) {
            double q = r[i];
            if (q >= 0.85) m[i] = (byte) (i % 16 == 0 ? 2 : 1);
            else if (h.nextDouble() < q * (0.6 + 0.8 * audace)) m[i] = 1;
        }
        synchronized (this) { float[] d = new float[L]; for (int i = 0; i < L; i++) d[i] = m[i] > 0 ? 1 : 0; dernier[s.ordinal()] = d; }
        return m;
    }

    /**
     * Apprend le rythme d'une boucle LIBRE DE DROITS (refuse les autres) : où tombent les
     * coups graves, médiums et aigus sur la grille des double-croches.
     * @return null si appris, sinon la raison du refus
     */
    public String apprendreBoucle(Asset a) {
        if (!a.libre) return "Ce son n'est pas marqué libre de droits : l'IA ne l'apprend pas (elle peut quand même l'utiliser).";
        if (a.type != Asset.Type.BOUCLE || a.bpm <= 0) return "Seules les boucles avec un tempo apprennent un rythme.";
        float[] cible = Rythmes.lire(a.son, 44100, a.bpm);
        if (cible == null) return "Boucle trop courte (au moins une mesure).";
        synchronized (this) {
            int o = a.style.ordinal() * L; double lr = 0.2;
            for (int i = 0; i < L; i++) rythmes[o + i] = (float) Math.max(0, Math.min(1, rythmes[o + i] * (1 - lr) + cible[i] * lr));
            experience[a.style.ordinal()] += 1;
        }
        return null;
    }

    /** Ton avis sur son dernier morceau de ce style : kiffé = elle garde ces idées, bof = elle s'en éloigne (les temps forts restent). */
    public synchronized void avis(Style s, boolean kiffe) {
        float[] d = dernier[s.ordinal()]; if (d == null) return;
        int o = s.ordinal() * L;
        for (int i = 0; i < L; i++) {
            float v = rythmes[o + i];
            if (kiffe) v += 0.12f * (d[i] - v);
            else if (d[i] > 0 && v < 0.85f) v *= 0.7f;
            rythmes[o + i] = Math.max(0, Math.min(1, v));
        }
        experience[s.ordinal()] += 1;
    }

    public synchronized byte[] versOnnx() {
        StringBuilder noms = new StringBuilder(); for (Style s : Style.values()) { if (noms.length() > 0) noms.append(','); noms.append(s.name()); }
        StringBuilder ex = new StringBuilder(); for (float e : experience) { if (ex.length() > 0) ex.append(','); ex.append(e); }
        return new Onnx.Modele("compositrice_puppy")
                .tenseur("R", rythmes.clone(), N, L).tenseur("B", new float[L], L)
                .entree("style", N)
                .noeud("Gemm", "rythmes", new String[]{"style", "R", "B"}, new String[]{"probabilites"})
                .sortie("probabilites", L)
                .meta("pupdj.type", "compositrice").meta("pupdj.version", "1")
                .meta("styles", noms.toString()).meta("experience", ex.toString())
                .meta("entree", "style en vecteur un-parmi-" + N + " (ordre de « styles »)")
                .meta("sortie", "probabilité de jouer chaque instrument (grosse caisse, clap, charley, basse) sur chacune des 16 double-croches de la mesure")
                .octets();
    }

    public static CompositriceIA depuisOnnx(byte[] b, ReseauMelodie melodiePropre) throws IOException {
        Onnx.Lu lu = Onnx.lire(b);
        if (!"compositrice".equals(lu.meta.get("pupdj.type"))) throw new IOException("Ce modèle ONNX n'est pas une IA compositrice de la Table DJ.");
        CompositriceIA ia = new CompositriceIA(melodiePropre);
        ReseauMelodie.copier(lu, "R", ia.rythmes);
        for (int i = 0; i < ia.rythmes.length; i++) ia.rythmes[i] = Math.max(0, Math.min(1, ia.rythmes[i]));
        String[] e = lu.meta.getOrDefault("experience", "").split(",");
        for (int i = 0; i < Math.min(e.length, N); i++) { try { ia.experience[i] = Math.max(0, Float.parseFloat(e[i])); } catch (NumberFormatException ignore) { } }
        return ia;
    }
}
