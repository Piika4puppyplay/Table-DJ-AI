package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.analyse.Tempo;
import fr.piika.pupdj.coeur.voix.Psola;

/**
 * L'IA reconnaît seule ce qu'est un son : grosse caisse, caisse claire, charley, basse,
 * mélodie, voix, effet ou boucle, d'après sa durée, son grave, son brillant, sa note et
 * son rythme. Elle devine aussi son style. Tu peux la corriger (le type devient imposé).
 * Sans Android : testable.
 */
public final class ClasseurSons {
    private ClasseurSons() { }

    /** Mesures simples d'un son. */
    public static final class Mesures {
        public double secondes, graves, brillance, attaque, chute, hauteur, crete; public boolean note, rythme; public double bpm;
    }

    public static Mesures mesurer(float[] x, int fe) {
        Mesures m = new Mesures(); m.secondes = x.length / (double) fe;
        int n = Math.min(x.length, fe * 8);
        double a = Math.exp(-2 * Math.PI * 150.0 / fe), lp = 0, eTot = 0, eBas = 0, zc = 0, pic = 0, rms; float prec = 0;
        for (int i = 0; i < n; i++) {
            double v = x[i]; lp = (1 - a) * v + a * lp; eTot += v * v; eBas += lp * lp; pic = Math.max(pic, Math.abs(v));
            if ((v >= 0) != (prec >= 0)) zc++; prec = x[i];
        }
        rms = Math.sqrt(eTot / Math.max(1, n));
        m.graves = eTot > 0 ? eBas / eTot : 0;
        m.brillance = zc / Math.max(1.0, n) * fe / 2 / 10000.0;            // ~ fréquence de passage à zéro / 10 kHz
        m.crete = rms > 0 ? pic / rms : 0;                                  // faible = son saturé / écrasé
        // attaque et chute : enveloppe par 5 ms
        int hop = fe / 200, nb = Math.max(1, n / hop); double[] e = new double[nb]; double emax = 0; int imax = 0;
        for (int k = 0; k < nb; k++) { double s = 0; for (int i = 0; i < hop && k * hop + i < n; i++) s += x[k * hop + i] * x[k * hop + i]; e[k] = Math.sqrt(s / hop); if (e[k] > emax) { emax = e[k]; imax = k; } }
        m.attaque = imax * 0.005;
        int k = imax; while (k < nb && e[k] > emax * 0.1) k++;
        m.chute = (k - imax) * 0.005;
        m.hauteur = Psola.hauteurMediane(java.util.Arrays.copyOf(x, Math.min(x.length, fe * 4)), fe);
        m.note = m.hauteur > 0;
        if (m.secondes >= 1.5) {
            Tempo.Resultat t = Tempo.analyser(java.util.Arrays.copyOf(x, n), fe);
            m.bpm = t.bpm; m.rythme = t.confiance > 0.3 && t.bpm > 0;
        }
        return m;
    }

    public static Asset.Type classer(Mesures m) {
        if (m.secondes >= 1.5) {
            if (m.rythme && (m.chute < m.secondes * 0.6 || m.graves > 0.12)) return Asset.Type.BOUCLE;
            if (m.note) return m.hauteur < 130 ? Asset.Type.BASSE : (m.brillance < 0.12 && m.hauteur < 450 ? Asset.Type.VOIX : Asset.Type.MELODIE);
            return m.rythme ? Asset.Type.BOUCLE : Asset.Type.EFFET;
        }
        if (m.graves > 0.45 && m.attaque < 0.03 && (!m.note || m.hauteur < 90 || m.chute < 0.5)) return Asset.Type.KICK;
        if (m.note && m.hauteur < 130 && m.graves > 0.3) return Asset.Type.BASSE;
        if (m.graves > 0.6 && m.chute > 0.3) return Asset.Type.BASSE;            // grave et tenu : la note est trop basse pour être lue
        if (m.note && m.chute > 0.12) return Asset.Type.MELODIE;
        if (m.brillance > 0.28 && m.chute < 0.35 && (m.graves < 0.05 || m.chute < 0.09)) return Asset.Type.CHARLEY;   // la caisse claire a un corps
        if (m.attaque < 0.03 && m.chute < 0.5) return m.brillance > 0.08 ? Asset.Type.CAISSE : Asset.Type.KICK;
        return Asset.Type.EFFET;
    }

    /** Range un son : type (sauf s'il a été corrigé), style probable, tempo, note. */
    public static void ranger(Asset a, int fe) {
        Mesures m = mesurer(a.son, fe);
        if (!a.typeImpose) a.type = classer(m);
        a.hauteurHz = m.hauteur; a.bpm = a.type == Asset.Type.BOUCLE ? m.bpm : 0;
        a.style = Style.deviner(m.bpm, m.crete > 0 && m.crete < 2.6);
    }
}
