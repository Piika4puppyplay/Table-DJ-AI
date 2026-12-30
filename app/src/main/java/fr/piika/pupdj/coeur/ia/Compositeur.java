package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import java.util.Random;

/**
 * LABO (expérimental) : l'IA compose SON propre morceau à partir d'un morceau existant.
 * Du morceau d'origine elle ne garde que des idées : le tempo, la tonalité et la
 * mélodie entendue. Elle en fait un thème (Remake), le prolonge (IA mélodie),
 * trouve les accords sous ce thème, écrit la basse et la batterie du genre choisi,
 * puis arrange le tout en un vrai morceau de DJ : intro, montée, drop, pause, drop, outro.
 * Le son est ensuite fabriqué par RenduMorceau (aucun échantillon de l'original).
 */
public final class Compositeur {
    public enum Genre { TECHNO, ELECTRO, MELODIQUE }
    public enum Section { INTRO, MONTEE, DROP, PAUSE, OUTRO }

    /** Tout le morceau, pas à pas (16 pas par mesure). */
    public static final class Partition {
        public int[] lead, basse;              // jetons Melodie / note MIDI ou -1
        public int[] accord;                   // par mesure : fondamentale MIDI de l'accord (pad)
        public boolean[] accordMineur;         // par mesure
        public byte[] kick, clap, charley;     // 0 = rien, 1 = normal, 2 = accent / ouvert
        public Section[] sections;             // par mesure
        public double bpm; public int tonique; public boolean mineur; public Genre genre;
        public int mesures() { return sections.length; }
        public String plan() {
            StringBuilder s = new StringBuilder(); Section d = null; int n = 0;
            for (Section x : sections) { if (x != d) { if (d != null) s.append(nom(d)).append(' ').append(n).append(" · "); d = x; n = 0; } n++; }
            if (d != null) s.append(nom(d)).append(' ').append(n);
            return s.toString();
        }
        private static String nom(Section s) {
            switch (s) { case INTRO: return "intro"; case MONTEE: return "montée"; case DROP: return "drop"; case PAUSE: return "pause"; default: return "outro"; }
        }
    }

    private Compositeur() {}

    /**
     * @param source mélodie entendue dans le morceau d'origine (peut être null ou vide : l'IA invente alors tout)
     * @param mesures longueur visée (64 … 160), arrondie à 8
     * @param audace 0 = sage et fidèle, 1 = libre et chargé
     */
    public static Partition composer(ReseauMelodie ia, int[] source, double bpm, int tonique, boolean mineur, Genre genre, int mesures, double audace, long graine) {
        Random h = new Random(graine);
        if (bpm < 60 || bpm > 240 || Double.isNaN(bpm)) bpm = genre == Genre.TECHNO ? 130 : 126;
        if (tonique < 0) { tonique = 9; mineur = true; }                        // la mineur par défaut
        mesures = Math.max(64, Math.min(160, (mesures / 8) * 8));
        Partition p = new Partition();
        p.bpm = bpm; p.tonique = tonique; p.mineur = mineur; p.genre = genre;
        p.sections = plan(mesures);
        int pas = mesures * 16;

        // 1. Le thème : 4 mesures refaites depuis la mélodie du morceau, ou inventées.
        double temp = 0.75 + 0.5 * audace;
        int[] themeA;
        if (source != null && Melodie.utile(source)) themeA = Remake.refaire(ia, Remake.meilleurPassage(source, 64), 0.85 - 0.6 * audace, temp, tonique, mineur, h.nextLong());
        else themeA = ia.inventer(null, 64, temp, tonique, mineur, h.nextLong());
        themeA = recaler(themeA, tonique);
        int[] themeB = recaler(ia.inventer(themeA, 64, temp, tonique, mineur, h.nextLong()), tonique);
        int[] themeA2 = recaler(Remake.refaire(ia, themeA, 0.55, temp, tonique, mineur, h.nextLong()), tonique);
        int[][] phrase = {themeA, themeB, themeA, themeA2};

        // 2. Le lead suit l'arrangement : absent en intro, en montée il annonce, au drop il joue tout.
        p.lead = new int[pas]; java.util.Arrays.fill(p.lead, Melodie.SILENCE);
        for (int m = 0; m < mesures; m++) {
            Section s = p.sections[m];
            boolean joue = s == Section.DROP || s == Section.PAUSE || (s == Section.MONTEE && m % 8 >= 4);
            if (!joue) continue;
            int[] t = phrase[(m / 4) % 4];
            System.arraycopy(t, (m % 4) * 16, p.lead, m * 16, 16);
        }

        // 3. Les accords sous le thème (une fondamentale par mesure, dans la gamme).
        p.accord = new int[mesures]; p.accordMineur = new boolean[mesures];
        int[] gamme = mineur ? new int[]{0, 2, 3, 5, 7, 8, 10} : new int[]{0, 2, 4, 5, 7, 9, 11};
        int[] degres = mineur ? new int[]{0, 5, 3, 6} : new int[]{0, 3, 4, 5};   // i VI iv VII / I IV V vi
        int[] parDefaut = mineur ? new int[]{0, 5, 3, 6} : new int[]{0, 5, 3, 4};
        for (int m = 0; m < mesures; m++) {
            int[] t = phrase[(m / 4) % 4]; int base = (m % 4) * 16;
            int meilleur = parDefaut[(m / 2) % 4], score = -1;
            for (int d : degres) {
                int sc = 0;
                for (int i = 0; i < 16; i++) if (t[base + i] >= Melodie.PREMIERE_NOTE) {
                    int pc = ((Melodie.midiDuJeton(t[base + i]) - tonique) % 12 + 12) % 12;
                    for (int k = 0; k < 3; k++) if (gamme[(d + 2 * k) % 7] == pc) sc += (k == 0 ? 2 : 1);
                }
                if (sc > score) { score = sc; meilleur = d; }
            }
            int fond = gamme[meilleur], tierce = gamme[(meilleur + 2) % 7];
            p.accord[m] = 36 + ((tonique + fond) % 12);
            p.accordMineur[m] = ((tierce - fond + 12) % 12) == 3;
        }

        // 4. Basse et batterie du genre.
        p.basse = new int[pas]; java.util.Arrays.fill(p.basse, -1);
        p.kick = new byte[pas]; p.clap = new byte[pas]; p.charley = new byte[pas];
        for (int m = 0; m < mesures; m++) {
            Section s = p.sections[m]; int b = m * 16, racine = p.accord[m];
            boolean finDeSection = m + 1 >= mesures || p.sections[m + 1] != s;
            boolean kick = s != Section.PAUSE && !(s == Section.MONTEE && finDeSection);
            boolean basse = s == Section.DROP || (s == Section.MONTEE && m % 8 >= 2) || (s == Section.OUTRO && m % 16 < 8);
            for (int i = 0; i < 16; i++) {
                if (kick && i % 4 == 0) p.kick[b + i] = (byte) (i == 0 ? 2 : 1);
                if (s != Section.INTRO || m % 8 >= 4) {
                    if (i % 4 == 2) p.charley[b + i] = (byte) (genre == Genre.TECHNO && s == Section.DROP ? 2 : 1);
                    else if (s == Section.DROP && i % 2 == 1 && h.nextDouble() < 0.25 + 0.5 * audace) p.charley[b + i] = 1;
                }
                if ((s == Section.DROP || s == Section.MONTEE) && (i == 4 || i == 12)) p.clap[b + i] = 1;
                if (basse) {
                    switch (genre) {
                        case TECHNO: if (i % 4 == 2 || (audace > 0.6 && i % 4 == 3 && h.nextDouble() < 0.3)) p.basse[b + i] = racine; break;
                        case ELECTRO: if (i % 4 != 0) p.basse[b + i] = racine + (i % 8 == 7 && h.nextDouble() < 0.3 + 0.4 * audace ? 12 : 0); break;
                        default: if (i == 0 || i == 6 || i == 10) p.basse[b + i] = racine + (i == 10 ? 12 : 0);
                    }
                }
            }
            // roulement de caisse claire à la fin d'une montée : 8es puis 16es
            if (s == Section.MONTEE && finDeSection) for (int i = 0; i < 16; i++) if (i % 2 == 0 || i >= 8) p.clap[b + i] = (byte) (i >= 12 ? 2 : 1);
            // petit break avant chaque drop
            if (s == Section.DROP && m % 8 == 7 && h.nextDouble() < 0.3 + 0.5 * audace) for (int i = 12; i < 16; i++) p.kick[b + i] = 0;
        }
        return p;
    }

    /** Le découpage DJ, en proportions de la longueur voulue (multiples de 8 mesures). */
    static Section[] plan(int mesures) {
        int blocs = mesures / 8;                     // 8 … 20
        int intro = blocs >= 12 ? 2 : 1, outro = blocs >= 12 ? 2 : 1, pause = blocs >= 12 ? 2 : 1, montee = 1, reste = blocs - intro - outro - pause - 2 * montee;
        int drop1 = Math.max(1, reste / 2), drop2 = Math.max(1, reste - drop1);
        Section[] s = new Section[mesures]; int m = 0;
        Object[][] suite = {{Section.INTRO, intro}, {Section.MONTEE, montee}, {Section.DROP, drop1}, {Section.PAUSE, pause}, {Section.MONTEE, montee}, {Section.DROP, drop2}, {Section.OUTRO, outro}};
        for (Object[] x : suite) for (int k = 0; k < (Integer) x[1] * 8 && m < mesures; k++) s[m++] = (Section) x[0];
        while (m < mesures) s[m++] = Section.OUTRO;
        return s;
    }

    /** Ramène le thème dans un registre de lead (do3 … do5) et termine les notes tenues sans note. */
    static int[] recaler(int[] t, int tonique) {
        int[] o = t.clone(); long somme = 0; int n = 0;
        for (int j : o) if (j >= Melodie.PREMIERE_NOTE) { somme += Melodie.midiDuJeton(j); n++; }
        if (n == 0) return o;
        double moy = somme / (double) n; int dec = 0;
        while (moy + dec < 60) dec += 12;
        while (moy + dec > 76) dec -= 12;
        boolean note = false;
        for (int i = 0; i < o.length; i++) {
            if (o[i] >= Melodie.PREMIERE_NOTE) {
                int midi = Math.max(Melodie.MIDI_BAS, Math.min(Melodie.MIDI_BAS + Melodie.NB_NOTES - 1, Melodie.midiDuJeton(o[i]) + dec));
                o[i] = Melodie.jetonNote(midi); note = true;
            } else if (o[i] == Melodie.TENUE && !note) o[i] = Melodie.SILENCE;
            else if (o[i] == Melodie.SILENCE) note = false;
        }
        return o;
    }
}
