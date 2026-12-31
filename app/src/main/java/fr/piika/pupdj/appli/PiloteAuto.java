package fr.piika.pupdj.appli;

import fr.piika.pupdj.coeur.ia.MemoireGestes;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import fr.piika.pupdj.coeur.ia.PiloteChoix;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.*;
import java.util.*;

/**
 * Pilote automatique (« mode autonomie ») : la table mixe toute seule pendant
 * que tu profites. Elle prend les morceaux dans tes dossiers sauvegardés,
 * choisit le suivant (tempo, tonalité, tes goûts appris), le charge sur une
 * platine libre, pose le point de sortie sur une fin de phrase et enchaîne.
 * Pendant ce temps les IA continuent d'apprendre : ce que tu laisses aller
 * au bout compte comme « bien », ce que tu annules comme « bof ».
 * Tu peux reprendre la main à tout moment (le pilote se coupe si tu le demandes).
 */
public final class PiloteAuto {
    public volatile boolean actif;
    public volatile String etat = "";
    private final Moteur m; private final Context ctx;
    private final Set<String> joues = Collections.synchronizedSet(new HashSet<>());
    private final Set<String> enPanne = Collections.synchronizedSet(new HashSet<>());
    private volatile List<PiloteChoix.Candidat> bibliotheque = new ArrayList<>();
    private long derniereLecture; private volatile int chargementVers = -1; private volatile boolean arme;
    private final Random hasard = new Random();
    public final fr.piika.pupdj.coeur.ia.ReglagesPilote reglages = new fr.piika.pupdj.coeur.ia.ReglagesPilote();
    private final fr.piika.pupdj.coeur.ia.PiloteCreatif creatif = new fr.piika.pupdj.coeur.ia.PiloteCreatif();
    private volatile Platine principale;
    private volatile int chargementCouche = -1;

    PiloteAuto(Moteur m, Context c) {
        this.m = m; ctx = c;
        lireReglages();
        Thread t = new Thread(this::boucle, "pilote-auto"); t.setDaemon(true); t.start();
    }

    private android.content.SharedPreferences pr() { return ctx.getSharedPreferences("pilote", Context.MODE_PRIVATE); }
    private void lireReglages() {
        var p = pr(); var r = reglages;
        r.couchesMax = p.getInt("couches", 3); r.audace = p.getFloat("audace", 0.5f); r.superpositions = p.getBoolean("superpositions", true);
        r.coupesEnPleinMorceau = p.getBoolean("coupes", true); r.pausesReprises = p.getBoolean("pauses", true); r.effetsAuto = p.getBoolean("effets", true);
        r.laisserJouer = p.getBoolean("laisser", false); r.partMinimale = p.getFloat("part", 0.6f); r.padsIA = p.getBoolean("pads", true);
        r.modePlatines = p.getInt("mode", 0); r.styleImpose = p.getInt("style", -1);
        r.courbeActive = p.getBoolean("courbe", true); r.courbe.minutes = p.getFloat("minutesSet", 60); r.courbe.hausse = p.getFloat("hausse", 8); r.calerSurDrops = p.getBoolean("drops", true); r.monteesAuto = p.getBoolean("montees", true);
        r.boucles = p.getBoolean("boucles", true); r.rouleaux = p.getBoolean("rouleaux", true); r.rappels = p.getBoolean("rappels", true); r.entreesMoments = p.getBoolean("moments", true);
        Table t = m.table; t.fonduEntree = p.getFloat("fonduE", 16); t.fonduSortie = p.getFloat("fonduS", 16);
        t.enchaineur.auCrossfader = p.getBoolean("xfader", true);
        for (Enchaineur.Style st : Enchaineur.Style.values()) st.regler(p.getInt("duree-" + st.name(), st.tempsDefaut));
    }
    public void sauverReglages() {
        var r = reglages;
        pr().edit().putInt("couches", r.couchesMax).putFloat("audace", (float) r.audace).putBoolean("superpositions", r.superpositions)
                .putBoolean("coupes", r.coupesEnPleinMorceau).putBoolean("pauses", r.pausesReprises).putBoolean("effets", r.effetsAuto)
                .putBoolean("laisser", r.laisserJouer).putFloat("part", (float) r.partMinimale).putBoolean("pads", r.padsIA)
                .apply();
        Table t = m.table; var e = pr().edit();
        e.putBoolean("courbe", r.courbeActive).putFloat("minutesSet", (float) r.courbe.minutes).putFloat("hausse", (float) r.courbe.hausse).putBoolean("drops", r.calerSurDrops).putBoolean("montees", r.monteesAuto)
                .putBoolean("boucles", r.boucles).putBoolean("rouleaux", r.rouleaux).putBoolean("rappels", r.rappels).putBoolean("moments", r.entreesMoments);
        e.putInt("mode", r.modePlatines).putInt("style", r.styleImpose).putFloat("fonduE", (float) t.fonduEntree).putFloat("fonduS", (float) t.fonduSortie)
                .putBoolean("xfader", t.enchaineur.auCrossfader);
        for (Enchaineur.Style st : Enchaineur.Style.values()) e.putInt("duree-" + st.name(), st.temps);
        e.apply();
    }

    private boolean jamAvant;
    /** Relit les dossiers de musique (appelé à chaque ouverture de l'appli). */
    public void relireDossiers() { derniereLecture = 0; new Thread(() -> { try { lireBibliotheque(); } catch (Throwable t) { m.journal.attention(L.t("Pilote auto"), String.valueOf(t)); } }, "relire-dossiers").start(); }
    /** Nombre de morceaux trouvés dans tes dossiers. */
    public int morceaux() { return bibliotheque.size(); }

    /** Début du set (pour la courbe d'énergie), décalage voulu par « monte l'énergie » / « calme le jeu ». */
    private volatile long debutSet; public volatile double decalageMinutes; private volatile boolean departFixe;
    /** Pourquoi l'IA a choisi le dernier morceau et sa façon d'enchaîner (pour « pourquoi ? »). */
    public volatile String pourquoi = "";
    private volatile boolean presse, ignorerAnnulation;
    public double minutesDuSet() { return actif ? (System.currentTimeMillis() - debutSet) / 60000.0 + decalageMinutes : 0; }
    /** « Passe au suivant » : enchaîner dès la prochaine mesure. */
    public void passerAuSuivant() {
        presse = true;
        if (m.table.enchaineur.actif() && !m.table.enchaineur.demarre()) { ignorerAnnulation = true; m.table.enchaineur.annuler(); }
    }

    public void demarrer() { debutSet = System.currentTimeMillis(); decalageMinutes = 0; departFixe = false; pourquoi = ""; jamAvant = m.table.launchpad.jamIA; joues.clear(); enPanne.clear(); derniereLecture = 0; arme = false; chargementVers = -1; actif = true; etat = L.t("Démarrage…"); m.journal.info(L.t("Pilote auto"), L.t("Démarré.")); }
    /** Mix de l'IA en pause (pour écouter autre chose, un son de l'IA par exemple). */
    public volatile boolean enPause;
    private final List<Platine> gelees = new ArrayList<>(); private boolean jamPause;
    public synchronized void pause() {
        if (!actif || enPause) return;
        Table t = m.table; jamPause = t.launchpad.jamIA; t.launchpad.jamIA = false;
        t.pilotageGele = true; gelees.clear();
        for (Platine p : t.platines) if (p.lecture) { gelees.add(p); p.lecture = false; }
        enPause = true; m.journal.info(L.t("Pilote auto"), L.t("Mix de l'IA en pause."));
    }
    public synchronized void reprendre() {
        if (!enPause) return;
        Table t = m.table;
        for (Platine p : gelees) if (p.piste != null) p.lecture = true;
        gelees.clear(); t.pilotageGele = false; t.launchpad.jamIA = jamPause; enPause = false;
        m.journal.info(L.t("Pilote auto"), L.t("Mix de l'IA repris."));
    }
    public void arreter() {
        if (m.battle.actif) m.arreterBattle();
        if (enPause) { gelees.clear(); m.table.pilotageGele = false; enPause = false; m.table.launchpad.jamIA = jamPause; }
        actif = false; arme = false; if (m.table.enchaineur.actif()) m.table.enchaineur.annuler();
        m.table.launchpad.jamIA = jamAvant;
        m.table.automate.annulerTout(); m.table.gestes.annulerTout(); m.table.reference = null; principale = null; etat = "";
        for (Platine p : m.table.platines) { if (p.gainAuto < 1 && p.lecture) p.gainAuto = 1; } m.table.mainHumaine = true; reglages.bonusAudace = 0; m.journal.info(L.t("Pilote auto"), L.t("Arrêté : tu reprends la main.")); }

    void enchainementFini(Platine cible, boolean annule) {
        arme = false;
        if (annule && ignorerAnnulation) { ignorerAnnulation = false; return; }   // annulé pour passer au suivant : pas un « bof »
        if (!annule) { principale = cible; m.table.reference = cible; }
        // Annulé par toi pendant le pilote : ce morceau-là ne te plaisait pas, on en prend un autre.
        if (annule && actif && cible.piste != null) joues.add(cible.piste.source);
    }
    void echecChargement(String source) { enPanne.add(source); chargementVers = -1; chargementCouche = -1; }

    private void boucle() {
        while (true) {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            if (!actif) { m.table.mainHumaine = true; reglages.bonusAudace = m.salleActive ? m.salle.bonusAudace() : 0; continue; }
            if (enPause) { m.table.mainHumaine = true; etat = L.t("En pause : touche ▶ pour reprendre le mix de l'IA."); continue; }
            try { pas(); } catch (Throwable t) { m.journal.panne(L.t("Pilote auto"), L.t("Erreur, pilote arrêté :") + " " + t); actif = false; etat = ""; }
        }
    }

    private void pas() {
        Table t = m.table;
        // Pads joués par l'IA pendant le set (seulement si elle a appris tes habitudes de pads).
        if (reglages.padsIA && !t.launchpad.ia.saitQuelqueChose()) {
            boolean[] avec = new boolean[t.launchpad.sons.length]; boolean un = false;
            for (int i = 0; i < avec.length; i++) { avec[i] = t.launchpad.sons[i] != null && !t.launchpad.enBoucle[i]; un |= avec[i]; }
            if (un) { t.launchpad.ia.amorcer(avec); m.journal.info(L.t("Pilote auto"), L.t("Pads : je commence avec un style de base, dis-moi ce que tu en penses.")); }
        }
        boolean jam = reglages.padsIA && t.launchpad.ia.saitQuelqueChose();
        if (jam != t.launchpad.jamIA && (jam || !jamAvant)) t.launchpad.jamIA = jam;
        if (System.currentTimeMillis() - derniereLecture > 5 * 60_000 || bibliotheque.isEmpty()) lireBibliotheque();
        if (bibliotheque.isEmpty()) { etat = L.t("Aucun morceau : ajoute un dossier dans l'onglet MUSIQUE."); return; }
        if (chargementVers >= 0) { etat = L.t("Chargement du morceau suivant…"); if (m.etatChargement[chargementVers] == null && t.platines[chargementVers].piste != null) chargementVers = -1; return; }
        if (chargementCouche >= 0 && m.etatChargement[chargementCouche] == null) chargementCouche = -1;
        Platine joue = principale != null && principale.lecture && principale.piste != null ? principale : null;
        if (joue == null) for (Platine p : t.platines) if (p.lecture && p.piste != null && !t.automate.occupe(p)) { joue = p; break; }
        if (joue != null && joue != principale) { principale = joue; t.reference = joue; }
        // Micro de salle : la foule chaude rend l'IA plus audacieuse et avance la courbe d'énergie ; une salle froide la calme.
        double bonus = 0;
        if (m.salleActive) {
            bonus += m.salle.bonusAudace();
            if (reglages.courbeActive) decalageMinutes = Math.max(-15, Math.min(15, decalageMinutes + m.salle.chaleur * 0.02));
        }
        // Battle : pendant ton tour, l'IA ne touche à rien (sauf le filet : la musique n'est jamais coupée).
        // À son tour, elle répond tout de suite par un nouveau morceau, un peu plus audacieuse.
        var bt = m.battle;
        if (bt.actif) {
            double h = t.horloge; boolean nouveau = bt.nouveauTour(h);
            boolean toi = bt.qui(h) == fr.piika.pupdj.coeur.ia.Battle.Joueur.TOI;
            t.mainHumaine = toi;
            if (nouveau) m.journal.info(L.t("Battle"), (toi ? L.t("À toi !") : L.t("À l'IA !")) + " · " + bt.score());
            if (toi) {
                reglages.bonusAudace = bonus; filet(t, joue);
                etat = String.format(Locale.FRANCE, "⚔ " + L.t("Battle : à toi ! encore %d mesures"), (int) Math.ceil(bt.reste(h) / 4)) + " · " + bt.score() + salleDite();
                return;
            }
            bonus += 0.15;
            if (nouveau && !t.enchaineur.actif() && !arme) presse = true;
        } else t.mainHumaine = false;
        reglages.bonusAudace = bonus;
        // Côté créatif (superpositions, coupures), à chaque mesure
        if (joue != null) {
            Platine couche = coucheCandidate(joue);
            creatif.gestes = m.gestes;
            creatif.decider(t, joue, couche, reglages, hasard);
            jugerGestes(t);
            if (creatif.derniereAction.startsWith("superposition") && couche != null && couche.piste != null) joues.add(couche.piste.source);
            if (!creatif.derniereAction.isEmpty()) { m.journal.info(L.t("Pilote auto"), creatif.derniereAction); creatif.derniereAction = ""; }
            // Préparer un morceau pour superposer, sur une platine libre en plus de la suivante
            if (reglages.superpositions && reglages.couchesEffectives() >= 2 && couche == null && chargementCouche < 0 && chargementVers < 0) {
                Platine libre = platineLibre(joue, suivante(joue));
                if (libre != null && (libre.piste == null || joues.contains(libre.piste.source))) { chargementCouche = libre.numero - 1; chargerSuivant(chargementCouche, joue.piste); chargementVers = -1; }
            }
        }
        // Courbe d'énergie : le tempo glisse doucement vers celui du moment du set (toutes les platines ensemble,
        // seulement quand aucun geste n'est en attente, pour que tout reste calé).
        var co = reglages.courbe;
        if (reglages.courbeActive && joue != null && joue.piste != null && joue.piste.bpm > 0) {
            if (!departFixe) { co.bpmDepart = Math.round(joue.bpmJoue()); co.bpmPic = co.bpmDepart + co.hausse; departFixe = true; }
            if (!t.enchaineur.actif() && t.automate.vide()) {
                double f = co.facteur(joue.bpmJoue(), minutesDuSet(), 1.0);
                if (f != 1) for (Platine p : t.platines) if (p.lecture) p.tempo *= f;
            }
        }
        filet(t, joue);
        if (t.enchaineur.actif()) { etat = t.enchaineur.etat() + (arme ? " · " + L.t("enchaînement prévu") : "") + phaseSet(); return; }

        if (joue == null) {
            // Rien ne joue : lancer une platine chargée, sinon charger un premier morceau.
            for (Platine p : t.platines) if (p.piste != null && !p.piste.source.startsWith("ia:") && p.position() < p.piste.trames - Piste.FE * 20) {
                p.gainAuto = 1; if (p.cote == Platine.Cote.A) t.crossfader = -1; else if (p.cote == Platine.Cote.B) t.crossfader = 1;
                p.lecture = true; joues.add(p.piste.source); principale = p; t.reference = p; etat = L.t("Lecture :") + " " + p.piste.titre; return;
            }
            chargerSuivant(0, null); return;
        }
        joues.add(joue.piste.source);
        // La platine suivante : une autre que celle qui joue, de préférence de l'autre côté.
        Platine suiv = suivante(joue);
        if (suiv == null) { etat = L.t("Toutes les platines jouent : le pilote attend."); return; }
        Piste ps = suiv.piste;
        if (ps == null || (joues.contains(ps.source) && !ps.source.equals(relance)) || ps.source.startsWith("ia:")) { chargerSuivant(suiv.numero - 1, joue.piste); return; }
        Piste pj = joue.piste;
        if (pj.bpm <= 0 || ps.bpm <= 0) {
            // Sans tempo, pas d'enchaînement calé : on lance la suivante à la fin du morceau.
            if (!joue.lecture || joue.position() >= pj.trames - Piste.FE * 2) { suiv.sauter(ps.premierTemps); suiv.gainAuto = 1; suiv.lecture = true; joue.lecture = false; }
            etat = L.t("Tempo inconnu : la suivante partira à la fin du morceau."); return;
        }
        if (!arme) {
            int d = fr.piika.pupdj.coeur.analyse.Tonalite.distanceCamelot(pj.tonaliteCamelot, pj.mineur, ps.tonaliteCamelot, ps.mineur);
            Enchaineur.Style st = reglages.styleImpose >= 0 && reglages.styleImpose < Enchaineur.Style.values().length
                    ? Enchaineur.Style.values()[reglages.styleImpose] : m.memoire.meilleurStyle(joue.bpmJoue(), ps.bpm, d);
            double sortie = PiloteChoix.pointSortie(pj.trames, pj.premierTemps, pj.tramesParTemps(), joue.position(), st);
            // Sortie en plein morceau (si permis), sur une fin de phrase, après la part minimale réglée
            if (!reglages.laisserJouer && reglages.coupesEnPleinMorceau && hasard.nextDouble() < reglages.audaceEffective() * 0.6) {
                double milieu = fr.piika.pupdj.coeur.analyse.Structure.sortieMilieu(pj, reglages.partMinimale, joue.position(), hasard);
                if (milieu > 0 && (sortie < 0 || milieu < sortie)) sortie = milieu;
            }
            if (presse) { sortie = joue.position() + 2 * pj.tramesParTemps(); presse = false; }
            // Boucle de secours en cours : on la relâche et on enchaîne tout de suite (le morceau finit bientôt).
            if (t.gestes.tenue(joue)) {
                t.gestes.relacher(joue); sortie = joue.position() + 2 * pj.tramesParTemps();
                double resteT = (pj.trames - sortie) / pj.tramesParTemps();
                if (resteT < st.temps + 4) st = Enchaineur.Style.AGRESSIF;
            }
            if (sortie < 0) st = Enchaineur.Style.AGRESSIF;
            joue.pointSortie = sortie >= 0 ? sortie : joue.position();
            suiv.pointEntree = ps.premierTemps;
            // Entrée : en plein morceau (ancien comportement) ou, si permis, sur un moment clé choisi par l'IA.
            if (!reglages.entreesMoments && reglages.coupesEnPleinMorceau && hasard.nextDouble() < reglages.audaceEffective() * 0.5) {
                double e = fr.piika.pupdj.coeur.analyse.Structure.entreeMilieu(ps, hasard); if (e > 0) suiv.pointEntree = e;
            }
            // A/B et ABCD : la sortante est du côté où se trouve le crossfader, l'entrante de l'autre côté,
            // et l'enchaînement se fait en bougeant le crossfader.
            if (reglages.modePlatines != fr.piika.pupdj.coeur.ia.ReglagesPilote.LIBRE) {
                Platine.Cote cj = t.crossfader > 0.05 ? Platine.Cote.B : Platine.Cote.A;
                if (joue.cote != cj) joue.cote = cj;
                suiv.cote = cj == Platine.Cote.A ? Platine.Cote.B : Platine.Cote.A;
            }
            // Drop calé : on entre juste ce qu'il faut avant le drop du suivant pour qu'il tombe à la fin du passage.
            // Avec les moments clés, l'IA choisit où entrer (début, break, montée vers le drop, drop direct) selon ce qu'elle a appris.
            boolean surDrop = false; derniereEntree = null;
            if (reglages.entreesMoments) {
                double[] mo = creatif.moments(ps);
                double avantDrop = reglages.calerSurDrops ? fr.piika.pupdj.coeur.analyse.Structure.entreeAvantDrop(ps, st.temps) : -1;
                List<MemoireGestes.Geste> ok = new ArrayList<>(); ok.add(MemoireGestes.Geste.ENTREE_DEBUT);
                if (mo[1] > 0 && reglages.coupesEnPleinMorceau) ok.add(MemoireGestes.Geste.ENTREE_BREAK);
                if (avantDrop >= 0) ok.add(MemoireGestes.Geste.ENTREE_MONTEE);
                if (mo[3] > 0 && reglages.coupesEnPleinMorceau && st != Enchaineur.Style.SUPERPOSITION) ok.add(MemoireGestes.Geste.ENTREE_DROP);
                MemoireGestes.Geste g = m.gestes.choisir(ok.toArray(new MemoireGestes.Geste[0]), hasard);
                derniereEntree = g;
                switch (g) {
                    case ENTREE_BREAK: suiv.pointEntree = mo[1]; break;
                    case ENTREE_MONTEE: suiv.pointEntree = avantDrop; surDrop = true; break;
                    case ENTREE_DROP: suiv.pointEntree = mo[3]; break;
                    default: suiv.pointEntree = ps.premierTemps;
                }
            } else if (reglages.calerSurDrops) {
                double e = fr.piika.pupdj.coeur.analyse.Structure.entreeAvantDrop(ps, st.temps);
                if (e >= 0) { suiv.pointEntree = e; surDrop = true; }
            }
            t.enchaineur.monteeAuDrop = surDrop && reglages.monteesAuto;
            String refus = t.enchaineur.lancer(joue, suiv, st);
            if (refus == null) pourquoi = raison(pj, ps, st, d, surDrop) + entreeDite();
            if (refus != null) { m.journal.attention(L.t("Pilote auto"), L.t("Enchaînement refusé :") + " " + refus); return; }
            arme = true;
            double reste = (joue.pointSortie - joue.position()) / joue.vitesse() / Piste.FE;
            m.journal.info(L.t("Pilote auto"), "→ « " + ps.titre + " » (" + st.name().toLowerCase(Locale.ROOT) + String.format(Locale.FRANCE, ", %.0f s)", reste));
        }
    }

    private String salleDite() { return m.salleActive ? " · 🎤 " + L.t(m.salle.dire()) : ""; }

    /** Comment l'IA est entrée dans le morceau suivant (appris de ses réussites et de tes avis). */
    public volatile MemoireGestes.Geste derniereEntree;
    private String entreeDite() {
        MemoireGestes.Geste g = derniereEntree; if (g == null) return "";
        switch (g) {
            case ENTREE_BREAK: return " " + L.t("J'entre sur son break.");
            case ENTREE_DROP: return " " + L.t("J'entre directement sur son drop.");
            case ENTREE_MONTEE: return "";
            default: return " " + L.t("J'entre depuis son début.");
        }
    }

    /** Les gestes finis (boucles, rouleaux, rappels) : l'IA les juge seule et les range dans le carnet. */
    private void jugerGestes(Table t) {
        for (var g : creatif.aJuger) {
            if (t.horloge < g.finHorloge && g.platine.piste == g.piste) continue;
            creatif.aJuger.remove(g);
            double q = fr.piika.pupdj.coeur.ia.PiloteCreatif.juger(g);
            if (m.avis != null) m.avis.gesteDuPilote(g, q);
        }
    }

    /**
     * Musique jamais coupée : si le morceau finit bientôt et que rien n'est prêt pour la suite,
     * l'IA boucle ses 4 dernières mesures (boucle de secours, chirurgicale) jusqu'à ce que la suite arrive.
     */
    private void filet(Table t, Platine joue) {
        if (joue == null || !reglages.boucles || t.enchaineur.actif() || arme) return;
        Piste pj = joue.piste; if (pj == null || pj.bpm <= 0 || t.gestes.occupe(joue)) return;
        double resteT = (pj.trames - joue.position()) / pj.tramesParTemps();
        if (resteT > 40 || resteT < 4) return;
        double debut = Math.ceil(t.horloge / 4) * 4;
        double[] an = t.gestes.maintenir(joue, debut, 16);
        var g = new fr.piika.pupdj.coeur.ia.PiloteCreatif.GesteJoue();
        g.geste = MemoireGestes.Geste.BOUCLE; g.platine = joue; g.piste = pj; g.position = joue.position(); g.ancre = an; g.longueur = 16; g.finHorloge = debut + 33;
        creatif.aJuger.add(g);
        m.journal.info(L.t("Pilote auto"), L.t("La suite n'est pas prête : je boucle les 4 dernières mesures, la musique ne s'arrête pas."));
    }

    private String phaseSet() {
        String plus = salleDite() + (m.battle.actif ? " · ⚔ " + L.t("tour de l'IA") + " · " + m.battle.score() : "");
        return phaseCourbe() + plus;
    }

    private String phaseCourbe() {
        if (!reglages.courbeActive) return "";
        var ph = reglages.courbe.phase(minutesDuSet());
        String n = ph == fr.piika.pupdj.coeur.ia.CourbeEnergie.Phase.ECHAUFFEMENT ? L.t("échauffement") : ph == fr.piika.pupdj.coeur.ia.CourbeEnergie.Phase.MONTEE ? L.t("montée") : ph == fr.piika.pupdj.coeur.ia.CourbeEnergie.Phase.PIC ? L.t("pic") : L.t("fin du set");
        return " · " + n + String.format(Locale.FRANCE, " (%.0f BPM visés)", reglages.courbe.bpm(minutesDuSet()));
    }

    private String raison(Piste pj, Piste ps, Enchaineur.Style st, int d, boolean surDrop) {
        String harmo = d == 0 ? L.t("même tonalité") : d == 1 ? L.t("tonalité voisine") : d == 2 ? L.t("tonalité assez proche") : L.t("tonalité éloignée");
        double note = m.memoire.note(fr.piika.pupdj.coeur.ia.MemoireMix.caracteristiques(pj.bpm, ps.bpm, d, st)) * 10;
        String s = String.format(Locale.FRANCE, L.t("« %s » : %.0f BPM pour %.0f, %s, note de ma mémoire %.1f/10, style %s"), ps.titre, ps.bpm, pj.bpm, harmo, note, st.name().toLowerCase(Locale.ROOT));
        if (surDrop) s += L.t(", et j'entre juste avant son drop pour qu'il tombe à la fin du passage");
        s += phaseCourbe();
        return s + ".";
    }

    /** La platine qui recevra le morceau suivant : libre, pas en geste, de préférence de l'autre côté. */
    private Platine suivante(Platine joue) {
        Table t = m.table; int mode = reglages.modePlatines;
        if (mode == fr.piika.pupdj.coeur.ia.ReglagesPilote.AB) {
            // A/B classique : seulement les platines 1 et 2, l'une après l'autre.
            for (Platine p : new Platine[]{t.platines[0], t.platines[1]}) if (p != joue && libre(p)) return p;
            return null;
        }
        if (mode == fr.piika.pupdj.coeur.ia.ReglagesPilote.ABCD) {
            // Les 4 platines à tour de rôle : 1 → 2 → 3 → 4 → 1…
            for (int k = 1; k < 4; k++) { Platine p = t.platines[(joue.numero - 1 + k) % 4]; if (libre(p)) return p; }
            return null;
        }
        for (Platine p : t.platines) if (p != joue && !p.lecture && !t.automate.occupe(p) && p.numero - 1 != chargementCouche && p.cote != joue.cote && p.cote != Platine.Cote.AUCUN) return p;
        for (Platine p : t.platines) if (p != joue && !p.lecture && !t.automate.occupe(p) && p.numero - 1 != chargementCouche) return p;
        return null;
    }
    private boolean libre(Platine p) { return !p.lecture && !m.table.automate.occupe(p) && p.numero - 1 != chargementCouche; }
    private boolean pourCouches(Platine p) { return reglages.modePlatines != fr.piika.pupdj.coeur.ia.ReglagesPilote.AB || p.numero > 2; }
    private Platine platineLibre(Platine joue, Platine suiv) {
        for (Platine p : m.table.platines) if (p != joue && p != suiv && pourCouches(p) && !p.lecture && !m.table.automate.occupe(p)) return p;
        return null;
    }
    /** Une platine libre (autre que la suivante) avec un morceau neuf prêt à superposer. */
    private Platine coucheCandidate(Platine joue) {
        Platine suiv = suivante(joue);
        for (Platine p : m.table.platines)
            if (p != joue && p != suiv && pourCouches(p) && !p.lecture && p.piste != null && !joues.contains(p.piste.source) && m.etatChargement[p.numero - 1] == null && !m.table.automate.occupe(p)) return p;
        return null;
    }

    /** Morceau rechargé exprès quand la liste est finie (permis même s'il a déjà été joué). */
    private volatile String relance;
    private void chargerSuivant(int platine, Piste reference) {
        List<PiloteChoix.Candidat> l = new ArrayList<>();
        for (PiloteChoix.Candidat c : bibliotheque) if (!enPanne.contains(c.source)) {
            CacheAnalyse.Info i = m.cache.lire(c.source);
            l.add(i == null ? c : new PiloteChoix.Candidat(c.source, i.bpm, i.camelot, i.mineur));
        }
        Set<String> exclus = new HashSet<>(joues);
        for (Platine p : m.table.platines) if (p.piste != null) exclus.add(p.piste.source);
        double vise = reglages.courbeActive && actif ? reglages.courbe.bpm(minutesDuSet()) : 0;
        PiloteChoix.Candidat c = PiloteChoix.suivant(m.memoire, reference == null ? 0 : reference.bpm, reference == null ? 0 : reference.tonaliteCamelot, reference != null && reference.mineur, l, exclus, hasard, vise);
        if (c == null) {
            // Liste finie : on repart pour un tour, sans attendre (seul le morceau qui joue est exclu, sauf s'il est le seul).
            joues.clear(); exclus.clear();
            for (Platine p : m.table.platines) if (p.piste != null && p.lecture) exclus.add(p.piste.source);
            c = PiloteChoix.suivant(m.memoire, reference == null ? 0 : reference.bpm, reference == null ? 0 : reference.tonaliteCamelot, reference != null && reference.mineur, l, exclus, hasard, vise);
            if (c == null) c = PiloteChoix.suivant(m.memoire, 0, 0, false, l, new HashSet<>(), hasard, 0);
            if (c == null) { etat = L.t("Aucun morceau lisible dans tes dossiers."); return; }
            m.journal.info(L.t("Pilote auto"), L.t("Tous les morceaux ont été joués : on recommence la liste, sans couper la musique."));
            relance = c.source;
        }
        chargementVers = platine;
        m.charger(platine, Uri.parse(c.source), 0, 0, 0, null);
    }

    /** Liste les fichiers audio des dossiers sauvegardés (3 niveaux de sous-dossiers, 3000 au plus). */
    private void lireBibliotheque() {
        derniereLecture = System.currentTimeMillis();
        List<PiloteChoix.Candidat> l = new ArrayList<>();
        for (String s : Session.dossiers(ctx)) {
            Uri arbre = Uri.parse(s);
            try { parcourir(arbre, DocumentsContract.getTreeDocumentId(arbre), 0, l); }
            catch (Exception e) { m.journal.attention(L.t("Pilote auto"), L.t("Dossier inaccessible : redonne l'accès avec « + Ajouter un dossier ».") + " (" + s + ")"); }
        }
        bibliotheque = l;
    }

    private void parcourir(Uri arbre, String id, int niveau, List<PiloteChoix.Candidat> l) {
        if (niveau > 3 || l.size() >= 3000) return;
        Uri enfants = DocumentsContract.buildChildDocumentsUriUsingTree(arbre, id);
        try (Cursor k = ctx.getContentResolver().query(enfants, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (k == null) return;
            while (k.moveToNext()) {
                String did = k.getString(0), type = k.getString(1);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(type)) parcourir(arbre, did, niveau + 1, l);
                else if (type != null && (type.startsWith("audio/") || type.equals("application/ogg")))
                    l.add(new PiloteChoix.Candidat(DocumentsContract.buildDocumentUriUsingTree(arbre, did).toString(), 0, 0, false));
            }
        }
    }
}
