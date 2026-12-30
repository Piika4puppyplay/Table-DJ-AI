package fr.piika.pupdj.coeur.ia;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Fabrique le son d'une Partition du Compositeur, échantillon par échantillon,
 * directement en 16 bits (pas de gros tampons : ça tient sur un téléphone).
 * Sons 100 % synthétiques : grosse caisse, clap, charley, basse, lead, nappe.
 * Compression « sidechain » sur la grosse caisse (le pompage électro), filtre
 * qui s'ouvre pendant les montées, petite saturation douce en sortie.
 */
public final class RenduMorceau {
    public interface Suivi { void avance(double fraction); }

    private RenduMorceau() {}

    public static Piste rendre(Compositeur.Partition p, String titre, Suivi suivi) {
        int fe = Piste.FE; double pasT = fe * 60.0 / p.bpm / 4;            // trames par pas (double croche)
        int nPas = p.lead.length, trames = (int) (nPas * pasT) + fe;
        short[] pcm = new short[trames * 2];
        int bruit = 0x1234567;
        // états des voix
        double tKick = 9, tClap = 9, tHat = 9, ouvert = 0, accentKick = 1, accentClap = 1;
        double phL1 = 0, phL2 = 0, phL3 = 0, lpL = 0, lpR = 0, envL = 0, fLead = 0; boolean noteLead = false;
        double phB = 0, phSub = 0, lpB = 0, envB = 0, fBasse = 0;
        double[] phPad = new double[6]; double lpPadL = 0, lpPadR = 0, envPad = 0;
        double hpHat = 0, bpClap = 0, bpClap2 = 0;
        double sidechain = 1;
        int pasCourant = -1;
        double[] fPad = new double[3]; double ouverture = 0.4; boolean pad = false;
        for (int i = 0; i < trames; i++) {
            int s = (int) (i / pasT);
            if (s != pasCourant && s < nPas) {
                pasCourant = s;
                if (p.kick[s] > 0) { tKick = 0; accentKick = p.kick[s] == 2 ? 1 : 0.9; }
                if (p.clap[s] > 0) { tClap = 0; accentClap = p.clap[s] == 2 ? 1 : 0.75; }
                if (p.charley[s] > 0) { tHat = 0; ouvert = p.charley[s] == 2 ? 1 : 0; }
                int j = p.lead[s];
                if (j >= Melodie.PREMIERE_NOTE) { fLead = 440 * Math.pow(2, (Melodie.midiDuJeton(j) - 69) / 12.0); envL = 1; noteLead = true; }
                else if (j == Melodie.SILENCE) noteLead = false;
                if (p.basse[s] >= 0) { fBasse = 440 * Math.pow(2, (p.basse[s] - 69) / 12.0); envB = 1; }
                int mesure = Math.min(p.sections.length - 1, s / 16);
                Compositeur.Section sec = p.sections[mesure];
                // ouverture du filtre : se lève pendant la montée, grand ouvert au drop
                if (sec == Compositeur.Section.MONTEE) {
                    int deb = mesure; while (deb > 0 && p.sections[deb - 1] == sec) deb--;
                    int fin = mesure; while (fin + 1 < p.sections.length && p.sections[fin + 1] == sec) fin++;
                    ouverture = 0.25 + 0.75 * ((s - deb * 16) / (double) ((fin - deb + 1) * 16));
                } else ouverture = sec == Compositeur.Section.DROP ? 1 : sec == Compositeur.Section.PAUSE ? 0.55 : 0.4;
                pad = sec == Compositeur.Section.PAUSE || sec == Compositeur.Section.MONTEE || (sec == Compositeur.Section.DROP && p.genre == Compositeur.Genre.MELODIQUE);
                if (s % 16 == 0) {
                    int m = s / 16, r = p.accord[m] + 24;                       // nappe deux octaves au-dessus de la basse
                    fPad[0] = hz(r); fPad[1] = hz(r + (p.accordMineur[m] ? 3 : 4)); fPad[2] = hz(r + 7);
                }
            }
            double L = 0, R = 0, dt = 1.0 / fe;
            // grosse caisse
            if (tKick < 0.5) {
                double v = Math.sin(2 * Math.PI * kickPhase(tKick)) * Math.exp(-tKick * 6.5) * 0.9 * accentKick;
                v += (tKick < 0.004 ? 0.25 * (1 - tKick / 0.004) : 0);
                L += v; R += v; tKick += dt;
                sidechain = 0.35 + 0.65 * Math.min(1, tKick * 7);
            } else sidechain = 1;
            // clap / caisse claire : bruit filtré, triple attaque
            if (tClap < 0.35) {
                bruit = bruit * 1103515245 + 12345; double n = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1;
                bpClap += 0.35 * (n - bpClap); bpClap2 += 0.08 * (bpClap - bpClap2);
                double band = bpClap - bpClap2;
                double env = Math.exp(-tClap * 16) * (tClap < 0.03 ? (0.6 + 0.4 * Math.cos(tClap * 2 * Math.PI / 0.01)) : 1);
                double v = band * env * 0.9 * accentClap;
                L += v * 0.9; R += v; tClap += dt;
            }
            // charley : bruit aigu
            double decHat = ouvert > 0 ? 9 : 48;
            if (tHat < (ouvert > 0 ? 0.4 : 0.12)) {
                bruit = bruit * 1103515245 + 12345; double n = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1;
                hpHat += 0.5 * (n - hpHat); double v = (n - hpHat) * Math.exp(-tHat * decHat) * 0.22;
                L += v * 0.8; R += v * 1.1; tHat += dt;
            }
            // basse : dent de scie + sous-basse sinus, filtre qui se ferme
            envB *= p.genre == Compositeur.Genre.MELODIQUE ? 0.99993 : 0.99975;
            if (fBasse > 0) {
                phB += fBasse / fe; phB -= Math.floor(phB); phSub += fBasse / fe; phSub -= Math.floor(phSub);
                double x = (2 * phB - 1) * 0.6 + Math.sin(2 * Math.PI * phSub) * 0.8;
                lpB += (0.02 + 0.12 * envB * ouverture) * (x - lpB);
                double v = lpB * envB * 0.55 * sidechain; L += v; R += v;
            }
            // lead : trois dents de scie désaccordées, étalées en stéréo
            double cibleL = noteLead ? 1 : 0;
            envL += (cibleL * (0.6 + 0.4 * envL) - envL) * (noteLead ? 0.0007 : 0.0035);
            if (fLead > 0 && envL > 1e-4) {
                phL1 += fLead / fe; phL1 -= Math.floor(phL1); phL2 += fLead * 1.007 / fe; phL2 -= Math.floor(phL2); phL3 += fLead * 0.994 / fe; phL3 -= Math.floor(phL3);
                double a = 2 * phL1 - 1, b = 2 * phL2 - 1, c = 2 * phL3 - 1;
                double cut = (0.03 + 0.3 * envL) * ouverture;
                lpL += cut * ((a + b) - lpL); lpR += cut * ((a + c) - lpR);
                double g = envL * 0.16 * (0.5 + 0.5 * sidechain);
                L += lpL * g; R += lpR * g;
            }
            // nappe : l'accord en douceur
            envPad += ((pad ? 1 : 0) - envPad) * 0.00003;
            if (envPad > 1e-3 && fPad[0] > 0) {
                double xl = 0, xr = 0;
                for (int k = 0; k < 3; k++) {
                    phPad[2 * k] += fPad[k] * 1.003 / fe; phPad[2 * k] -= Math.floor(phPad[2 * k]);
                    phPad[2 * k + 1] += fPad[k] * 0.997 / fe; phPad[2 * k + 1] -= Math.floor(phPad[2 * k + 1]);
                    xl += 2 * phPad[2 * k] - 1; xr += 2 * phPad[2 * k + 1] - 1;
                }
                lpPadL += 0.025 * (xl - lpPadL); lpPadR += 0.025 * (xr - lpPadR);
                double g = envPad * 0.07 * (0.6 + 0.4 * sidechain);
                L += lpPadL * g; R += lpPadR * g;
            }
            // saturation douce + sortie 16 bits
            pcm[2 * i] = (short) Math.round(Math.tanh(L * 1.1) * 0.89 * 32767);
            pcm[2 * i + 1] = (short) Math.round(Math.tanh(R * 1.1) * 0.89 * 32767);
            if (suivi != null && (i & 0x3FFFF) == 0) suivi.avance(i / (double) trames);
        }
        Piste piste = new Piste(pcm, titre, "ia:" + titre);
        piste.bpm = p.bpm; piste.premierTemps = 0;
        return piste;
    }

    private static double hz(int midi) { return 440 * Math.pow(2, (midi - 69) / 12.0); }

    /** Phase intégrée de la grosse caisse (fréquence 48 Hz + 120 Hz qui retombe vite). */
    private static double kickPhase(double t) { return 48 * t + 120 * (1 - Math.exp(-t * 32)) / 32; }
}
