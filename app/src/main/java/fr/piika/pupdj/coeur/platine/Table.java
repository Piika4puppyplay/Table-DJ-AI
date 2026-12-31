package fr.piika.pupdj.coeur.platine;

import fr.piika.pupdj.coeur.dsp.*;

/**
 * La table de mixage : 4 platines, crossfader A/B, launchpad, sortie générale
 * (égaliseur 10 bandes, balance, élargissement stéréo, volume, limiteur) et
 * enregistrement. Ne connaît pas Android : on lui demande un bloc, elle le remplit.
 */
public final class Table {
    public static final int BLOC = 512;
    public final Platine[] platines = { new Platine(1), new Platine(2), new Platine(3), new Platine(4) };
    public final Launchpad launchpad = new Launchpad();
    public final Egaliseur10 eq10 = new Egaliseur10(Piste.FE);
    public final Stereo stereo = new Stereo();
    public final Limiteur limiteur = new Limiteur(Piste.FE);
    public final Enregistreur enregistreur = new Enregistreur();
    public final Enchaineur enchaineur = new Enchaineur(this);
    public volatile double crossfader = 0;      // -1 = A, 1 = B
    public volatile boolean courbeCoupe;        // false = douce, true = coupe nette (scratch)
    /** Durée des fondus d'entrée et de sortie (en temps), pour les boutons Fondu et pour l'IA. */
    public volatile double fonduEntree = 16, fonduSortie = 16;
    public volatile double volumeGeneral = 0.9;
    /** Mix de l'IA en pause : ses gestes programmés et son enchaînement attendent, rien ne se décale. */
    public volatile boolean pilotageGele;
    /** L'oreille des lumières (graves, grosse caisse, drops), sur la sortie générale. */
    /** Montée automatique avant un drop (souffle, roulement, impact). */
    public final Montee montee = new Montee();
    public final fr.piika.pupdj.coeur.lumiere.Oreille oreille = new fr.piika.pupdj.coeur.lumiere.Oreille(Piste.FE);
    private boolean etaitGele; private double horlogeGel;
    public volatile float niveauG, niveauD;
    public final Automate automate = new Automate();
    /** Boucles programmées (rouleaux de boucles, boucle de secours), calées sur l'horloge. */
    public final GestesBoucle gestes = new GestesBoucle();
    /** Horloge de la table, en temps, calée sur la platine de référence (les temps tombent sur les entiers). */
    public volatile double horloge;
    /** Platine de référence imposée (pilote auto) ; null = la plus forte. */
    public volatile Platine reference;
    private Platine refPrecedente; private double decalage, dernierBpm;

    private final float[] tl = new float[BLOC], tr = new float[BLOC];

    /** Remplit l et r (n ≤ BLOC). Appelé par le fil audio uniquement. */
    public void calculer(float[] l, float[] r, int n) {
        java.util.Arrays.fill(l, 0, n, 0f); java.util.Arrays.fill(r, 0, n, 0f);
        boolean gele = pilotageGele;
        if (gele && !etaitGele) { horlogeGel = horloge; etaitGele = true; }   // l'horloge de l'IA au moment de la pause
        if (!gele) enchaineur.avancer(n);
        double x = crossfader;
        for (Platine p : platines) {
            p.calculer(tl, tr, n);
            double g = p.volume * p.volume * p.gainAuto * gainCrossfader(p.cote, x);
            if (g <= 0) continue;
            float gf = (float) g;
            for (int i = 0; i < n; i++) { l[i] += tl[i] * gf; r[i] += tr[i] * gf; }
        }
        Platine meneuse = meneuse();
        double tps = meneuse == null ? Double.NaN : meneuse.tempsEcoules();
        if (!Double.isNaN(tps)) {
            if (meneuse != refPrecedente) { decalage = Math.round(horloge - tps); refPrecedente = meneuse; }
            else if (dernierBpm > 0) {
                // La meneuse a sauté (boucle, roll, rappel, moment clé) : l'horloge, elle, ne recule jamais.
                double attendu = horloge + dernierBpm / 60.0 * n / Piste.FE;
                if (Math.abs(tps + decalage - attendu) > 0.25) {
                    double d = attendu - tps, q = Math.round(d * 4) / 4.0;
                    decalage = Math.abs(d - q) < 0.03 ? q : d;
                }
            }
            horloge = tps + decalage;
            dernierBpm = meneuse.bpmJoue();
        } else {
            // Rien ne joue (ex. pause sur le temps) : l'horloge continue au dernier tempo connu.
            refPrecedente = null;
            if (dernierBpm > 0) horloge += dernierBpm / 60.0 * n / Piste.FE;
        }
        if (!gele) {
            // à la reprise, les gestes programmés suivent l'horloge des morceaux de l'IA (même phase qu'avant la pause)
            if (etaitGele) { automate.decaler(horloge - horlogeGel); gestes.decaler(horloge - horlogeGel); etaitGele = false; }
            automate.avancer(horloge);
        }
        launchpad.horloge(Double.isNaN(tps) ? Double.NaN : tps * 4);
        launchpad.mixer(l, r, n);
        if (!gele) gestes.avancer(this);
        if (!gele) montee.mixer(l, r, n, horloge, dernierBpm > 0 ? dernierBpm / 60.0 / Piste.FE : 0);
        eq10.traiter(l, r, n);
        stereo.traiter(l, r, n);
        float vg = (float) volumeGeneral;
        for (int i = 0; i < n; i++) { l[i] *= vg; r[i] *= vg; }
        limiteur.traiter(l, r, n);
        ecouterPourLeJuge(l, r, n);
        { double e = 0; for (int i = 0; i < n; i++) e += l[i] * l[i] + r[i] * r[i]; rmsSortie = (float) Math.sqrt(e / Math.max(1, 2 * n)); }
        oreille.ecouter(l, r, n);
        float pl = 0, pr = 0;
        for (int i = 0; i < n; i++) { pl = Math.max(pl, Math.abs(l[i])); pr = Math.max(pr, Math.abs(r[i])); }
        niveauG = Math.max(pl, niveauG * 0.85f); niveauD = Math.max(pr, niveauD * 0.85f);
        enregistreur.deposer(l, r, n);
    }

    /** Donne au juge de l'IA de quoi évaluer l'enchaînement en cours (niveau, calage, saturation). */
    private void ecouterPourLeJuge(float[] l, float[] r, int n) {
        boolean ecoleOk = entrainement.actif && mainHumaine && !enchaineur.actif();
        if ((!enchaineur.actif() || pilotageGele) && !ecoleOk) return;
        double e = 0; for (int i = 0; i < n; i++) e += l[i] * l[i] + r[i] * r[i];
        double rms = Math.sqrt(e / Math.max(1, 2 * n));
        if (ecoleOk) { ecouterTonEnchainement(rms, n); return; }
        if (!enchaineur.demarre()) { enchaineur.juge.avant(rms); return; }
        Platine s = enchaineur.source(), c = enchaineur.cible();
        boolean deux = s != null && c != null && s.lecture && c.lecture && s.piste != null && c.piste != null && s.piste.bpm > 0 && c.piste.bpm > 0;
        enchaineur.juge.pendant(deux ? s.phaseTemps() : Double.NaN, deux ? c.phaseTemps() : Double.NaN, rms, limiteur.reductionDb);
    }

    /** Mode entraînement : l'IA note tes enchaînements à la main (voir Entrainement). */
    public final fr.piika.pupdj.coeur.ia.Entrainement entrainement = new fr.piika.pupdj.coeur.ia.Entrainement();
    /** Vrai quand c'est toi qui mixes (pilote arrêté, ou ton tour en battle) : seuls ces enchaînements sont notés. */
    public volatile boolean mainHumaine = true;
    /** Niveau moyen de la sortie (pour le micro de salle). */
    public volatile float rmsSortie;

    private void ecouterTonEnchainement(double rms, int n) {
        Platine a = null, b = null; double ga = 0, gb = 0;
        for (Platine p : platines) {
            if (p.piste == null || !p.lecture) continue;
            double g = gainEntendu(p);
            if (g > ga) { b = a; gb = ga; a = p; ga = g; } else if (g > gb) { b = p; gb = g; }
        }
        entrainement.bloc(a, ga, b, gb, rms, limiteur.reductionDb, n / (double) Piste.FE);
    }

    /** Gain réellement entendu d'une platine (volume, automatismes, crossfader). */
    public double gainEntendu(Platine p) { return p.lecture ? p.volume * p.volume * p.gainAuto * gainCrossfader(p.cote, crossfader) : 0; }

    double gainCrossfader(Platine.Cote c, double x) {
        if (c == Platine.Cote.AUCUN) return 1;
        double v = c == Platine.Cote.A ? -x : x;          // -1 = coupé … 1 = plein
        if (courbeCoupe) return v > -0.9 ? 1 : 0;
        double t = (v + 1) / 2;                            // 0..1
        return Math.sin(Math.min(1, t * 2) * Math.PI / 2); // puissance constante, plein dès le milieu
    }

    /** Cale le tempo et le temps de « suiveuse » sur « meneuse ». */
    public boolean synchroniser(Platine suiveuse, Platine meneuse) {
        Piste ps = suiveuse.piste, pm = meneuse.piste;
        if (ps == null || pm == null || ps.bpm <= 0 || pm.bpm <= 0) return false;
        double cible = meneuse.bpmJoue();
        // demi/double tempo si c'est plus proche (ex. 70 ↔ 140)
        double rapport = cible / ps.bpm;
        if (rapport > 1.5) rapport /= 2; else if (rapport < 0.67) rapport *= 2;
        suiveuse.tempo = rapport; suiveuse.poussee = 0;
        if (suiveuse.lecture) {
            double dphase = meneuse.phaseTemps() - suiveuse.phaseTemps();
            if (dphase > 0.5) dphase -= 1; if (dphase < -0.5) dphase += 1;
            suiveuse.sauter(suiveuse.position() + dphase * ps.tramesParTemps());
        }
        return true;
    }

    /** La platine qui joue le plus fort : la référence du tempo général. */
    public Platine meneuse() {
        // une platine en plein coup (frein, spinback, rappel) ne donne jamais le tempo
        Platine r = reference; if (r != null && r.lecture && r.piste != null && r.coupEnCours() == Platine.Coup.AUCUN) return r;
        Platine m = null; double best = -1;
        for (Platine p : platines) {
            if (p.piste == null || !p.lecture || p.coupEnCours() != Platine.Coup.AUCUN) continue;
            double g = p.volume * p.gainAuto * gainCrossfader(p.cote, crossfader);
            if (g > best) { best = g; m = p; }
        }
        return m;
    }

    public double bpmGeneral() { Platine m = meneuse(); return m == null ? 0 : m.bpmJoue(); }
}
