package fr.piika.pupdj.coeur.compo;

import fr.piika.pupdj.coeur.analyse.Melodie;
import fr.piika.pupdj.coeur.ia.Compositeur;
import fr.piika.pupdj.coeur.platine.Piste;

/**
 * Le son d'un morceau de la compositrice, dans son style : grosse caisse (ronde, 808,
 * hard, gabber saturée, uptempo), basse du style, timbre du lead (dent de scie,
 * supersaw, carré 80, piano house, « hoover » hardcore). Si un Kit d'assets est donné,
 * ses sons remplacent ceux de l'IA, et ses boucles se calent sur les drops.
 * Échantillon par échantillon, directement en 16 bits. Sans Android : testable.
 */
public final class RenduStyle {
    public interface Suivi { void avance(double fraction); }
    private RenduStyle() { }

    public static Piste rendre(Compositeur.Partition p, Style st, Kit kit, String titre, Suivi suivi) {
        if (kit == null) kit = new Kit();
        int fe = Piste.FE; double pasT = fe * 60.0 / p.bpm / 4;
        int nPas = p.lead.length, trames = (int) (nPas * pasT) + fe;
        short[] pcm = new short[trames * 2];
        int bruit = 0x2345671;
        double tKick = 9, tClap = 9, tHat = 9, ouvert = 0, accK = 1, accC = 1;
        double[] phL = new double[7]; double lpL = 0, lpR = 0, envL = 0, fLead = 0, tNote = 9; boolean noteLead = false; double posMel = -1;
        double phB = 0, phSub = 0, lpB = 0, envB = 0, fBasse = 0, tBasse = 9;
        double[] phPad = new double[6], fPad = new double[3]; double lpPadL = 0, lpPadR = 0, envPad = 0;
        double hpHat = 0, bpC = 0, bpC2 = 0, side = 1, ouverture = 0.4; boolean pad = false, drop = false; int pasCourant = -1;
        double driveKick = 1 + 14 * st.distorsion;
        double[] posBoucle = new double[kit.boucles.size()];
        for (int i = 0; i < trames; i++) {
            int s = (int) (i / pasT);
            if (s != pasCourant && s < nPas) {
                pasCourant = s;
                if (p.kick[s] > 0) { tKick = 0; accK = p.kick[s] == 2 ? 1 : 0.9; }
                if (p.clap[s] > 0) { tClap = 0; accC = p.clap[s] == 2 ? 1 : 0.75; }
                if (p.charley[s] > 0) { tHat = 0; ouvert = p.charley[s] == 2 ? 1 : 0; }
                int j = p.lead[s];
                if (j >= Melodie.PREMIERE_NOTE) { fLead = hz(Melodie.midiDuJeton(j)); envL = st.lead == Style.Lead.PIANO ? 1 : Math.max(envL, 0.3); noteLead = true; tNote = 0; posMel = 0; }
                else if (j == Melodie.SILENCE) noteLead = false;
                if (p.basse[s] >= 0) { fBasse = hz(p.basse[s]); envB = 1; tBasse = 0; }
                int mesure = Math.min(p.sections.length - 1, s / 16);
                Compositeur.Section sec = p.sections[mesure];
                if (sec == Compositeur.Section.MONTEE) {
                    int deb = mesure; while (deb > 0 && p.sections[deb - 1] == sec) deb--;
                    int fin = mesure; while (fin + 1 < p.sections.length && p.sections[fin + 1] == sec) fin++;
                    ouverture = 0.25 + 0.75 * ((s - deb * 16) / (double) ((fin - deb + 1) * 16));
                } else ouverture = sec == Compositeur.Section.DROP ? 1 : sec == Compositeur.Section.PAUSE ? 0.55 : 0.4;
                drop = sec == Compositeur.Section.DROP;
                pad = sec == Compositeur.Section.PAUSE || sec == Compositeur.Section.MONTEE || (drop && (st == Style.TRANCE_90 || st == Style.SYNTHWAVE_80));
                if (s % 16 == 0) {
                    int m = s / 16, r = p.accord[m] + 24;
                    fPad[0] = hz(r); fPad[1] = hz(r + (p.accordMineur[m] ? 3 : 4)); fPad[2] = hz(r + 7);
                    if (s % 64 == 0) for (int b = 0; b < posBoucle.length; b++) posBoucle[b] = 0;   // boucles recalées toutes les 4 mesures
                }
            }
            double L = 0, R = 0, dt = 1.0 / fe;
            // ---- grosse caisse
            if (tKick < 0.7) {
                double v;
                if (kit.kick != null) { int k = (int) (tKick * fe); v = k < kit.kick.length ? kit.kick[k] * 1.1 * accK : 0; }
                else v = kick(st.kick, tKick, driveKick) * accK;
                L += v; R += v; tKick += dt;
                side = 0.3 + 0.7 * Math.min(1, tKick * (st.distorsion > 0.5 ? 4 : 7));
            } else side = 1;
            // ---- clap / caisse claire
            if (tClap < 0.4) {
                double v;
                if (kit.caisse != null) { int k = (int) (tClap * fe); v = k < kit.caisse.length ? kit.caisse[k] * accC : 0; }
                else {
                    bruit = bruit * 1103515245 + 12345; double n = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1;
                    bpC += 0.35 * (n - bpC); bpC2 += 0.08 * (bpC - bpC2);
                    double band = bpC - bpC2, porte = st == Style.SYNTHWAVE_80 ? (tClap < 0.22 ? 1 : 0) : Math.exp(-tClap * 16);   // caisse « gated » des années 80
                    v = band * porte * (tClap < 0.03 ? (0.6 + 0.4 * Math.cos(tClap * 2 * Math.PI / 0.01)) : 1) * 0.9 * accC
                        + (st == Style.SYNTHWAVE_80 || st == Style.EURODANCE_90 ? Math.sin(2 * Math.PI * 190 * tClap) * Math.exp(-tClap * 30) * 0.4 : 0);
                }
                L += v * 0.9; R += v; tClap += dt;
            }
            // ---- charley
            if (tHat < (ouvert > 0 ? 0.4 : 0.12)) {
                double v;
                if (kit.charley != null) { int k = (int) (tHat * fe); v = k < kit.charley.length ? kit.charley[k] * 0.8 : 0; }
                else { bruit = bruit * 1103515245 + 12345; double n = ((bruit >> 8) & 0xFFFF) / 32768.0 - 1; hpHat += 0.5 * (n - hpHat); v = (n - hpHat) * Math.exp(-tHat * (ouvert > 0 ? 9 : 48)) * 0.22; }
                L += v * 0.8; R += v * 1.1; tHat += dt;
            }
            // ---- basse
            envB *= st.basse == Style.Basse.OCTAVES || st.basse == Style.Basse.CROCHES ? 0.99985 : 0.99975;
            if (fBasse > 0 && st.basse != Style.Basse.AUCUNE) {
                double v;
                if (st.basse == Style.Basse.INVERSE || st.basse == Style.Basse.KICKS) {
                    // basse « kick » saturée (hardstyle, frenchcore) : sinus qui tombe sur la note, très saturé
                    phB += (fBasse * (1 + 2.5 * Math.exp(-tBasse * 40))) / fe; phB -= Math.floor(phB);
                    v = Math.tanh(Math.sin(2 * Math.PI * phB) * (3 + 6 * st.distorsion)) * 0.45 * Math.exp(-tBasse * 7) * side;
                    tBasse += dt;
                } else {
                    phB += fBasse / fe; phB -= Math.floor(phB); phSub += fBasse / fe; phSub -= Math.floor(phSub);
                    double x = (2 * phB - 1) * 0.6 + Math.sin(2 * Math.PI * phSub) * 0.8;
                    if (st.basse == Style.Basse.SALE) x = Math.tanh(x * 3);
                    lpB += (0.02 + 0.12 * envB * ouverture) * (x - lpB);
                    v = lpB * envB * 0.55 * side;
                }
                L += v; R += v;
            }
            // ---- lead
            if (kit.melodie != null && kit.hauteurMelodie > 0 && fLead > 0 && posMel >= 0) {
                // le son mélodique de tes assets, rejoué à la hauteur de chaque note
                int k = (int) posMel; double v = noteLead && k < kit.melodie.length - 1 ? kit.melodie[k] * 0.5 * (0.5 + 0.5 * side) : 0;
                if (!noteLead) posMel = -1; else posMel += fLead / kit.hauteurMelodie;
                L += v; R += v;
            } else {
                double cible = noteLead ? 1 : 0;
                if (st.lead == Style.Lead.PIANO) envL *= noteLead ? 0.99992 : 0.9993;
                else envL += (cible * (0.6 + 0.4 * envL) - envL) * (noteLead ? 0.0007 : 0.0035);
                if (fLead > 0 && envL > 1e-4) {
                    double f = fLead * (st.lead == Style.Lead.HOOVER ? 1 + 0.06 * Math.exp(-tNote * 12) : 1);   // le « hoover » glisse sur la note
                    double a = 0, b = 0;
                    switch (st.lead) {
                        case SUPERSAW: for (int v7 = 0; v7 < 7; v7++) { double d = 1 + (v7 - 3) * 0.006; phL[v7] += f * d / fe; phL[v7] -= Math.floor(phL[v7]); double sw = 2 * phL[v7] - 1; if (v7 % 2 == 0) a += sw; else b += sw; } a *= 0.55; b *= 0.7; break;
                        case CARRE: for (int v2 = 0; v2 < 2; v2++) { phL[v2] += f * (v2 == 0 ? 1 : 1.004) / fe; phL[v2] -= Math.floor(phL[v2]); } a = phL[0] < 0.5 ? 1 : -1; b = phL[1] < 0.35 ? 1 : -1; break;
                        case PIANO: phL[0] += f / fe; phL[0] -= Math.floor(phL[0]); a = Math.sin(2 * Math.PI * phL[0]) + 0.4 * Math.sin(4 * Math.PI * phL[0]) + 0.15 * Math.sin(6 * Math.PI * phL[0]); b = a; break;
                        case HOOVER: for (int v3 = 0; v3 < 3; v3++) { phL[v3] += f * (1 + (v3 - 1) * 0.012) / fe; phL[v3] -= Math.floor(phL[v3]); } a = (2 * phL[0] - 1) + (2 * phL[1] - 1); b = (2 * phL[2] - 1) + (2 * phL[1] - 1); break;
                        default: for (int v3 = 0; v3 < 3; v3++) { phL[v3] += f * (v3 == 0 ? 1 : v3 == 1 ? 1.007 : 0.994) / fe; phL[v3] -= Math.floor(phL[v3]); } a = (2 * phL[0] - 1) + (2 * phL[1] - 1); b = (2 * phL[0] - 1) + (2 * phL[2] - 1);
                    }
                    double cut = (0.03 + 0.3 * envL) * ouverture * (st.lead == Style.Lead.PIANO ? 2.5 : 1);
                    lpL += Math.min(1, cut) * (a - lpL); lpR += Math.min(1, cut) * (b - lpR);
                    double g = envL * 0.16 * (0.5 + 0.5 * side);
                    L += lpL * g; R += lpR * g; tNote += dt;
                }
            }
            // ---- nappe
            envPad += ((pad ? 1 : 0) - envPad) * 0.00003;
            if (envPad > 1e-3 && fPad[0] > 0) {
                double xl = 0, xr = 0;
                for (int k = 0; k < 3; k++) {
                    phPad[2 * k] += fPad[k] * 1.003 / fe; phPad[2 * k] -= Math.floor(phPad[2 * k]);
                    phPad[2 * k + 1] += fPad[k] * 0.997 / fe; phPad[2 * k + 1] -= Math.floor(phPad[2 * k + 1]);
                    xl += 2 * phPad[2 * k] - 1; xr += 2 * phPad[2 * k + 1] - 1;
                }
                lpPadL += 0.025 * (xl - lpPadL); lpPadR += 0.025 * (xr - lpPadR);
                double g = envPad * 0.07 * (0.6 + 0.4 * side); L += lpPadL * g; R += lpPadR * g;
            }
            // ---- boucles de tes assets : au drop, calées sur la grille
            if (drop) for (int b = 0; b < posBoucle.length; b++) {
                Asset a = kit.boucles.get(b); double r = p.bpm / a.bpm; if (r > 1.5) r /= 2; else if (r < 0.67) r *= 2;
                int k = (int) posBoucle[b]; if (k >= a.son.length - 1) { posBoucle[b] = 0; k = 0; }
                double v = a.son[k] * 0.45 / posBoucle.length; L += v; R += v; posBoucle[b] += r;
            } else for (int b = 0; b < posBoucle.length; b++) { Asset a = kit.boucles.get(b); double r = p.bpm / a.bpm; if (r > 1.5) r /= 2; else if (r < 0.67) r *= 2; posBoucle[b] += r; if (posBoucle[b] >= a.son.length - 1) posBoucle[b] = 0; }
            pcm[2 * i] = (short) Math.round(Math.tanh(L * 1.1) * 0.89 * 32767);
            pcm[2 * i + 1] = (short) Math.round(Math.tanh(R * 1.1) * 0.89 * 32767);
            if (suivi != null && (i & 0x3FFFF) == 0) suivi.avance(i / (double) trames);
        }
        Piste piste = new Piste(pcm, titre, "ia:" + titre);
        piste.bpm = p.bpm; piste.premierTemps = 0;
        return piste;
    }

    /** Grosse caisse fabriquée selon le style. */
    static double kick(Style.Kick k, double t, double drive) {
        double f0, f1, chute, decay;
        switch (k) {
            case ROND: f0 = 52; f1 = 90; chute = 28; decay = 7; break;
            case BOITE: f0 = 45; f1 = 70; chute = 18; decay = 3.2; break;
            case HARD: f0 = 50; f1 = 220; chute = 22; decay = 3.6; break;
            case GABBER: f0 = 58; f1 = 260; chute = 26; decay = 4.5; break;
            case UPTEMPO: f0 = 64; f1 = 340; chute = 30; decay = 4; break;
            default: f0 = 48; f1 = 120; chute = 32; decay = 6.5;
        }
        double ph = f0 * t + f1 * (1 - Math.exp(-t * chute)) / chute;
        double v = Math.sin(2 * Math.PI * ph) * Math.exp(-t * decay);
        if (drive > 1.5) v = Math.tanh(v * drive) * 0.75;               // saturation gabber / uptempo
        else v *= 0.9;
        return v + (t < 0.004 ? 0.25 * (1 - t / 0.004) : 0);
    }

    private static double hz(int midi) { return 440 * Math.pow(2, (midi - 69) / 12.0); }

    /** Ajoute une voix (mono) par-dessus un morceau, à partir d'une trame, avec un gain. */
    public static Piste ajouterVoix(Piste m, short[] voixStereo, int debut, double gain) {
        short[] pcm = m.pcm.clone();
        for (int i = 0; i < voixStereo.length / 2 && debut + i < m.trames; i++) {
            int k = 2 * (debut + i);
            pcm[k] = (short) Math.max(-32767, Math.min(32767, pcm[k] + voixStereo[2 * i] * gain));
            pcm[k + 1] = (short) Math.max(-32767, Math.min(32767, pcm[k + 1] + voixStereo[2 * i + 1] * gain));
        }
        Piste p = new Piste(pcm, m.titre, m.source); p.bpm = m.bpm; p.premierTemps = m.premierTemps; p.tonalite = m.tonalite; p.tonaliteCamelot = m.tonaliteCamelot; p.mineur = m.mineur;
        return p;
    }
}
