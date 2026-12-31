package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Tonalite;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.util.*;

/**
 * Mode entraînement : quand TU enchaînes à la main, l'IA écoute avec la même oreille que pour
 * ses propres enchaînements (calage, trou de son, saturation, tonalités, tempos, entrée sur la
 * mesure) et te donne une note sur 100 avec des conseils concrets. Elle n'apprend rien de tes
 * notes : c'est toi qui t'entraînes. Sans Android : testable.
 *
 * Un passage commence quand deux platines s'entendent en même temps, et finit quand l'une
 * des deux s'est tue depuis une seconde.
 */
public final class Entrainement {
    public static final class Bilan {
        public final int note; public final String sortante, entrante; public final List<String> conseils; public final double secondes;
        Bilan(int n, String s, String e, List<String> c, double sec) { note = n; sortante = s; entrante = e; conseils = c; secondes = sec; }
        public String enTexte() {
            StringBuilder b = new StringBuilder(String.format(Locale.FRANCE, "%d/100 · « %s » → « %s » (%.0f s)", note, sortante, entrante, secondes));
            for (String c : conseils) b.append("\n• ").append(c);
            return b.toString();
        }
    }

    public volatile boolean actif;
    private final JugeTransition juge = new JugeTransition();
    private Platine seule, entrante, sortante, apparue; private double posApparition; private boolean enCours; private double duree, silence, horsMesure = -1;
    private final Deque<Bilan> historique = new ArrayDeque<>();
    public volatile Bilan dernier;

    private static final double ON = 0.12, OFF = 0.05;

    /**
     * Un bloc audio. a et b : les deux platines les plus entendues (b peut être nulle), avec leur gain entendu.
     * rms et reductionDb : la sortie de la table.
     * @return un bilan quand un passage vient de finir, sinon null
     */
    public synchronized Bilan bloc(Platine a, double gA, Platine b, double gB, double rms, double reductionDb, double dt) {
        if (!actif) { enCours = false; return null; }
        boolean deux = a != null && b != null && gA > ON && gB > ON;
        if (!enCours) {
            if (deux && seule != null && (seule == a || seule == b)) {
                enCours = true; sortante = seule; entrante = seule == a ? b : a; duree = 0; silence = 0;
                Piste pe = entrante.piste; horsMesure = -1;
                if (pe != null && pe.bpm > 0) {
                    // où en était la nouvelle quand on a commencé à l'entendre (même tout bas)
                    double t = ((apparue == entrante ? posApparition : entrante.position()) - pe.premierTemps) / pe.tramesParTemps();
                    double d = ((t % 4) + 4) % 4; horsMesure = Math.min(d, 4 - d);    // en temps
                }
            } else {
                Platine autre = a != null && a == seule ? b : a; double gAutre = autre == a ? gA : gB;
                if (autre != null && gAutre > 0.01) { if (apparue != autre) { apparue = autre; posApparition = autre.position(); } } else apparue = null;
                if (a != null && gA > ON && (b == null || gB < OFF)) { if (seule != a) juge.reinitialiser(); seule = a; juge.avant(rms); }
                return null;
            }
        }
        duree += dt;
        boolean calable = sortante.piste != null && entrante.piste != null && sortante.piste.bpm > 0 && entrante.piste.bpm > 0 && sortante.lecture && entrante.lecture;
        juge.pendant(calable ? sortante.phaseTemps() : Double.NaN, calable ? entrante.phaseTemps() : Double.NaN, rms, reductionDb);
        double gS = sortante == a ? gA : sortante == b ? gB : 0, gE = entrante == a ? gA : entrante == b ? gB : 0;
        if (Math.min(gS, gE) < OFF || !sortante.lecture || !entrante.lecture) silence += dt; else silence = 0;
        if (silence < 1.0 && duree < 120) return null;
        enCours = false;
        Bilan bi = bilan(); seule = gE >= gS ? entrante : sortante; juge.reinitialiser();
        if (bi == null) return null;
        historique.addLast(bi); while (historique.size() > 30) historique.removeFirst(); dernier = bi;
        return bi;
    }

    private Bilan bilan() {
        Piste ps = sortante.piste, pe = entrante.piste; if (ps == null || pe == null) return null;
        double vrai = duree - silence;
        if (vrai < 0.5) return null;                                        // un simple frôlement de fader
        int dc = ps.tonaliteCamelot > 0 && pe.tonaliteCamelot > 0 ? Tonalite.distanceCamelot(ps.tonaliteCamelot, ps.mineur, pe.tonaliteCamelot, pe.mineur) : 0;
        double ecart = ps.bpm > 0 && pe.bpm > 0 ? Math.abs(sortante.bpmJoue() - entrante.bpmJoue()) / Math.max(1, sortante.bpmJoue()) * 100 : 0;
        JugeTransition.Verdict v = juge.verdict(dc, ecart, 0.5);
        double[] d = juge.details();
        double note = v.score;
        List<String> c = new ArrayList<>();
        if (!Double.isNaN(d[0]) && d[0] > 0.12) c.add("Tes temps ne tombaient pas ensemble : cale le tempo (SYNC ou pitch) puis lance la nouvelle sur le 1er temps d'une mesure.");
        else if (!Double.isNaN(d[0]) && d[0] > 0.06) c.add("Calage un peu flottant : rattrape au pitch-bend (‹ ›) pendant le passage.");
        if (d[1] < -9) c.add(String.format(Locale.FRANCE, "Trou de son de %.0f dB : monte la nouvelle avant de baisser l'ancienne (fondu plus long ou courbe douce).", d[1]));
        if (d[2] > 4) c.add("Les deux morceaux se cognent : coupe les basses de l'un des deux (EQ grave) pendant le passage.");
        if (dc >= 3) c.add("Tonalités qui frottent : choisis un morceau voisin sur la roue (même chiffre, ou ±1), ou fais un passage court.");
        if (ecart > 6) c.add("Tempos trop éloignés : rapproche-les doucement avant, ou fais une coupe franche.");
        if (horsMesure > 0.4) { note -= 0.1; c.add("Entre sur le début d'une phrase (tous les 8 ou 16 temps) : ça sonne tout de suite plus pro."); }
        if (vrai < 3 && ps.bpm > 0) c.add("Passage très court : parfait pour une coupe, sinon prends 8 à 16 temps.");
        if (c.isEmpty()) c.add(note >= 0.78 ? "Rien à redire : calé, sans trou ni saturation. Bravo !" : "Correct. Essaie un passage plus long, en jouant sur les EQ.");
        int n = (int) Math.round(Math.max(0, Math.min(1, note)) * 100);
        return new Bilan(n, ps.titre, pe.titre, c, vrai);
    }

    public synchronized List<Bilan> historique() { return new ArrayList<>(historique); }
    public synchronized void vider() { historique.clear(); dernier = null; }

    /** Moyenne des notes (−1 si aucune) et progrès : moyenne des 5 derniers − des 5 d'avant. */
    public synchronized int moyenne() { if (historique.isEmpty()) return -1; double s = 0; for (Bilan b : historique) s += b.note; return (int) Math.round(s / historique.size()); }
    public synchronized int progres() {
        List<Bilan> l = new ArrayList<>(historique); if (l.size() < 6) return 0;
        int n = l.size(), k = Math.min(5, n / 2); double a = 0, b = 0;
        for (int i = n - k; i < n; i++) a += l.get(i).note;
        for (int i = n - 2 * k; i < n - k; i++) b += l.get(i).note;
        return (int) Math.round((a - b) / k);
    }
}
