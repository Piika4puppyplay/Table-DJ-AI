package fr.piika.pupdj.coeur.compo;

/**
 * Un son du dossier d'assets (ou découpé dans un morceau) : ce que c'est, son style
 * probable, son tempo s'il en a un, et s'il est libre de droits (seuls ceux-là servent
 * à faire APPRENDRE l'IA ; tous peuvent servir dans un morceau).
 */
public final class Asset {
    public enum Type { KICK, CAISSE, CHARLEY, BASSE, MELODIE, VOIX, EFFET, BOUCLE }
    public static final String[] NOMS_TYPES = {"Grosse caisse", "Caisse claire / clap", "Charley", "Basse", "Mélodie", "Voix", "Effet", "Boucle"};

    public String nom = "", source = "";
    public Type type = Type.EFFET;
    public Style style = Style.TECHNO;
    public double bpm, hauteurHz;          // 0 = sans tempo / sans note claire
    public boolean libre, typeImpose;      // typeImpose = corrigé par toi (l'IA ne le change plus)
    /** Le son, mono, 44,1 kHz (au plus 16 s gardées en mémoire). */
    public float[] son = new float[0];

    public double secondes() { return son.length / 44100.0; }

    /** Une ligne d'index (sans le son). */
    public String versLigne() {
        return esc(nom) + '\t' + esc(source) + '\t' + type.name() + '\t' + style.name() + '\t' + bpm + '\t' + hauteurHz + '\t' + libre + '\t' + typeImpose;
    }
    public static Asset depuisLigne(String l) {
        String[] c = l.split("\t", -1); if (c.length < 8) throw new IllegalArgumentException("ligne courte");
        Asset a = new Asset(); a.nom = c[0]; a.source = c[1]; a.type = Type.valueOf(c[2]); a.style = Style.valueOf(c[3]);
        a.bpm = Double.parseDouble(c[4]); a.hauteurHz = Double.parseDouble(c[5]); a.libre = Boolean.parseBoolean(c[6]); a.typeImpose = Boolean.parseBoolean(c[7]);
        if (!Double.isFinite(a.bpm) || !Double.isFinite(a.hauteurHz)) throw new IllegalArgumentException("valeur");
        return a;
    }
    private static String esc(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' '); }
}
