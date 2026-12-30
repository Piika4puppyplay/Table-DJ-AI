package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.ia.Compositeur;
import java.util.Random;

/**
 * Écrit un morceau dans un style : le thème, les accords et l'arrangement viennent du
 * Compositeur (avec la propre IA mélodie de la compositrice), puis la batterie et la
 * basse sont réécrites mesure par mesure avec le modèle de rythmes du style.
 */
public final class Compositrice {
    private Compositrice() { }

    public static Compositeur.Partition composer(CompositriceIA ia, Style st, int[] source, double bpmSource, int tonique, boolean mineur, int mesures, double audace, long graine) {
        Random h = new Random(graine);
        double bpm = st.bpm;
        if (bpmSource > 0) {                                        // le tempo de la source s'il va dans le style (ou son double)
            for (double b : new double[]{bpmSource, bpmSource * 2, bpmSource / 2}) if (b >= st.bpmMin && b <= st.bpmMax) { bpm = b; break; }
        }
        if (tonique < 0) mineur = st.mineur;
        Compositeur.Partition p = Compositeur.composer(ia.melodie, source, bpm, tonique, mineur, Compositeur.Genre.TECHNO, mesures, audace, h.nextLong());
        int n = p.mesures(); byte[] motif = ia.mesure(st, audace, h);
        for (int m = 0; m < n; m++) {
            if (m % 4 == 0 && m > 0 && h.nextDouble() < 0.35 + 0.4 * audace) motif = ia.mesure(st, audace, h);   // variations toutes les 4 mesures
            Compositeur.Section s = p.sections[m]; int b = m * 16, racine = p.accord[m];
            boolean finDeSection = m + 1 >= n || p.sections[m + 1] != s;
            boolean kick = s != Compositeur.Section.PAUSE && !(s == Compositeur.Section.MONTEE && finDeSection);
            boolean basse = s == Compositeur.Section.DROP || (s == Compositeur.Section.MONTEE && m % 8 >= 2) || (s == Compositeur.Section.OUTRO && m % 16 < 8);
            boolean charley = s != Compositeur.Section.INTRO || m % 8 >= 4;
            boolean clap = s == Compositeur.Section.DROP || s == Compositeur.Section.MONTEE;
            boolean roulement = s == Compositeur.Section.MONTEE && finDeSection;
            for (int i = 0; i < 16; i++) {
                p.kick[b + i] = kick ? motif[Style.KICK * 16 + i] : 0;
                if (!roulement) p.clap[b + i] = clap ? motif[Style.CLAP * 16 + i] : 0;
                p.charley[b + i] = charley ? motif[Style.CHARLEY * 16 + i] : 0;
                int note = -1;
                if (basse && motif[Style.BASSE * 16 + i] > 0) {
                    note = racine;
                    if (st.basse == Style.Basse.OCTAVES && i % 4 == 2) note += 12;
                    if (st.basse == Style.Basse.SALE && i % 8 == 7 && h.nextDouble() < 0.4) note += 12;
                }
                p.basse[b + i] = note;
            }
            if (s == Compositeur.Section.DROP && m % 8 == 7 && h.nextDouble() < 0.3 + 0.5 * audace) for (int i = 12; i < 16; i++) p.kick[b + i] = 0;
        }
        return p;
    }
}
