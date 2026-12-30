package fr.piika.pupdj.coeur.platine;

/**
 * Enchaînements automatiques d'une platine vers une autre, calés sur les temps :
 *  - AGRESSIF : 4 temps, écho sur la sortante, coupure nette au milieu ;
 *  - NORMAL : 16 temps, fondu à puissance constante, échange des graves au milieu ;
 *  - SUPERPOSITION : 32 temps, les deux jouent ensemble, graves échangés à la fin.
 * Points de sortie (platine sortante) et d'entrée (platine entrante) respectés
 * s'ils sont posés ; sinon : maintenant, et le premier temps du morceau.
 */
public final class Enchaineur {
    public enum Style {
        AGRESSIF(4), NORMAL(16), SUPERPOSITION(32);
        public final int temps; Style(int t) { temps = t; }
    }

    public interface Ecouteur { void fini(Platine source, Platine cible, Style style, boolean annule); }

    private final Table table;
    public volatile Ecouteur ecouteur;
    private volatile boolean actif;
    private Platine s, t; private Style style;
    private double attente, duree, ecoule;    // en trames de sortie
    private boolean demarre;
    private double gravesS, gravesT; private Platine.Cote coteS, coteT;
    private boolean echoS; private double echoTempsS, echoRetourS;
    private volatile String etat = "";

    public Enchaineur(Table table) { this.table = table; }

    public boolean actif() { return actif; }
    /** Le passage a commencé (les deux morceaux jouent). */
    public boolean demarre() { return actif && demarre; }
    public Platine source() { return s; }
    public Platine cible() { return t; }
    /** L'oreille critique de l'IA, remise à zéro à chaque enchaînement. */
    public final fr.piika.pupdj.coeur.ia.JugeTransition juge = new fr.piika.pupdj.coeur.ia.JugeTransition();
    public String etat() { return etat; }
    public double progression() { return actif && demarre ? Math.min(1, ecoule / duree) : 0; }

    /** Renvoie null si tout va bien, sinon la raison exacte du refus. */
    public synchronized String lancer(Platine source, Platine cible, Style st) {
        if (actif) return "Un enchaînement est déjà en cours.";
        if (source == cible) return "Choisis deux platines différentes.";
        Piste ps = source.piste, pc = cible.piste;
        if (ps == null || !source.lecture) return "La platine " + source.numero + " ne joue pas.";
        if (pc == null) return "Aucun morceau sur la platine " + cible.numero + ".";
        if (ps.bpm <= 0 || pc.bpm <= 0) return "Tempo encore inconnu (analyse en cours ?).";
        s = source; t = cible; style = st;
        table.synchroniser(t, s);
        double tps = ps.tramesParTemps() / s.vitesse();   // un temps, en trames de sortie
        double avant = 0;
        if (s.pointSortie >= 0 && s.position() < s.pointSortie) avant = (s.pointSortie - s.position()) / s.vitesse();
        double phase = (s.phaseTemps() + avant / tps) % 1.0;
        // On démarre sur le prochain premier temps d'une mesure de 4.
        attente = avant + (1 - phase) * tps;
        duree = st.temps * tps; ecoule = 0; demarre = false;
        gravesS = s.eq.gravesDb; gravesT = t.eq.gravesDb; coteS = s.cote; coteT = t.cote;
        echoS = s.echo.actif; echoTempsS = s.echo.temps; echoRetourS = s.echo.retour;
        t.lecture = false; t.gainAuto = 0;
        etat = "Attente du temps…";
        juge.reinitialiser();
        actif = true;
        return null;
    }

    public synchronized void annuler() { if (actif) terminer(true); }

    /** Fil audio : fait avancer l'automatisme de n trames. */
    void avancer(int n) {
        if (!actif) return;
        if (!demarre) {
            attente -= n;
            if (attente > 0) return;
            double entree = t.pointEntree >= 0 ? t.pointEntree : t.piste.premierTemps;
            t.sauter(entree); t.lecture = true; demarre = true;
            s.cote = Platine.Cote.AUCUN; t.cote = Platine.Cote.AUCUN;
            if (style == Style.AGRESSIF) { s.echo.actif = true; s.echo.temps = 0.5; s.echo.retour = 0.55; }
            etat = style.name();
        }
        ecoule += n;
        double p = Math.min(1, ecoule / duree);
        switch (style) {
            case AGRESSIF:
                t.gainAuto = 1; t.eq.gravesDb = p < 0.5 ? -26 : gravesT;
                s.gainAuto = p < 0.5 ? 1 : 0; break;
            case NORMAL:
                t.gainAuto = Math.sin(p * Math.PI / 2); s.gainAuto = Math.cos(p * Math.PI / 2);
                t.eq.gravesDb = p < 0.5 ? -26 : gravesT; s.eq.gravesDb = p < 0.5 ? gravesS : -26; break;
            default: // SUPERPOSITION
                t.gainAuto = Math.min(1, p * 4);
                s.gainAuto = p < 0.75 ? 1 : Math.cos((p - 0.75) * 4 * Math.PI / 2);
                t.eq.gravesDb = p < 0.75 ? -26 : gravesT; s.eq.gravesDb = p < 0.75 ? gravesS : -26;
        }
        if (p >= 1) terminer(false);
    }

    private void terminer(boolean annule) {
        actif = false;
        if (annule && !demarre) { t.gainAuto = 1; etat = "Annulé"; prevenir(true); return; }
        if (annule) { t.gainAuto = 1; s.gainAuto = 1; t.eq.gravesDb = gravesT; s.eq.gravesDb = gravesS; s.cote = coteS; t.cote = coteT; }
        else {
            s.lecture = false; s.gainAuto = 1; s.eq.gravesDb = gravesS; t.gainAuto = 1; t.eq.gravesDb = gravesT;
            s.cote = coteS; t.cote = coteT;
            if (coteT == Platine.Cote.A) table.crossfader = -1; else if (coteT == Platine.Cote.B) table.crossfader = 1;
        }
        s.echo.actif = echoS; s.echo.temps = echoTempsS; s.echo.retour = echoRetourS;
        etat = annule ? "Annulé" : "Fini";
        prevenir(annule);
    }

    private void prevenir(boolean annule) { Ecouteur e = ecouteur; if (e != null) e.fini(s, t, style, annule); }
}
