package fr.piika.pupdj.appli;

import fr.piika.pupdj.coeur.ia.Commandes;
import fr.piika.pupdj.coeur.ia.ReglagesPilote;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Platine;
import fr.piika.pupdj.coeur.platine.Table;

/** Exécute les commandes en mots sur la table et répond en une phrase. */
public final class AgentCommandes {
    private final Moteur m;
    AgentCommandes(Moteur m) { this.m = m; }

    public String executer(String phrase) {
        Commandes.Ordre o = Commandes.comprendre(phrase);
        var p = m.pilote; var r = p.reglages; Table t = m.table; var lu = m.lumieres.reglages;
        String rep;
        switch (o.action) {
            case ENERGIE_PLUS:
                r.audace = Math.min(1, r.audace + 0.2); r.couchesMax = Math.min(4, r.couchesMax + 1); p.decalageMinutes += r.courbe.minutes * 0.1;
                rep = String.format(L.t("On monte ! Audace %.1f, jusqu'à %d platines ensemble, et je pousse la courbe vers le pic."), r.audace, r.couchesEffectives()); break;
            case ENERGIE_MOINS:
                r.audace = Math.max(0, r.audace - 0.2); r.couchesMax = Math.max(1, r.couchesMax - 1); p.decalageMinutes -= r.courbe.minutes * 0.1;
                rep = String.format(L.t("Je calme le jeu : audace %.1f, %d platine(s) ensemble au plus."), r.audace, r.couchesEffectives()); break;
            case BOUCLE: {
                Platine pr = t.meneuse(); double lg = fr.piika.pupdj.coeur.platine.Boucleur.longueurProche(o.valeur);
                if (pr == null || !fr.piika.pupdj.coeur.platine.Boucleur.boucle(pr, lg)) { rep = L.t("Rien ne joue en rythme : pas de boucle possible."); break; }
                rep = String.format(L.t("Boucle de %s temps sur la platine %d, calée au temps près."), lg >= 1 ? String.valueOf((int) lg) : String.valueOf(lg), pr.numero); break;
            }
            case SORTIR_BOUCLE: {
                int n = 0; for (Platine x : t.platines) if (x.boucle) { x.boucle = false; t.gestes.relacher(x); n++; }
                rep = n == 0 ? L.t("Aucune boucle en cours.") : L.t("Boucle relâchée : le morceau continue."); break;
            }
            case ROULEAU: {
                Platine pr = t.meneuse();
                if (pr == null || pr.piste == null || pr.piste.bpm <= 0) { rep = L.t("Rien ne joue en rythme : pas de rouleau possible."); break; }
                t.gestes.rouleau(pr, Math.ceil((t.horloge + 0.5) / 4) * 4);
                rep = L.t("Rouleau de boucles dès la prochaine mesure (4, 2, 1, ½ temps)."); break;
            }
            case RAPPEL: {
                Platine pr = t.meneuse();
                if (pr == null || pr.piste == null) { rep = L.t("Rien ne joue : pas de rappel possible."); break; }
                double vers = pr.moments[2] >= 0 ? pr.moments[2] : pr.moments[0] >= 0 ? pr.moments[0] : pr.piste.premierTemps;
                rep = pr.rappel(vers) ? L.t("Rappel ! Je rembobine et je relance pile sur la mesure.") : L.t("Rappel impossible : tempo encore inconnu."); break;
            }
            case BREAK: {
                Platine pr = t.meneuse();
                if (pr == null || pr.piste == null || pr.piste.bpm <= 0) { rep = L.t("Rien ne joue en rythme : pas de break possible."); break; }
                double fin = Math.ceil((t.horloge + 1) / 16) * 16;
                t.automate.coupure(t, pr, fin - 2, 2);
                rep = L.t("Break de 2 temps à la fin de la phrase."); break;
            }
            case TEMPO_PLUS: case TEMPO_MOINS: {
                double d = o.action == Commandes.Action.TEMPO_PLUS ? o.valeur : -o.valeur; Platine pr = t.meneuse();
                if (pr == null || pr.bpmJoue() <= 0) { rep = L.t("Rien ne joue en rythme."); break; }
                if (!t.enchaineur.actif() && t.automate.vide()) { double f = (pr.bpmJoue() + d) / pr.bpmJoue(); for (Platine x : t.platines) if (x.lecture) x.tempo *= f; }
                r.courbe.bpmDepart += d; r.courbe.bpmPic += d;
                rep = String.format(L.t("Tempo %+.0f BPM : %.1f BPM."), d, pr.bpmJoue()); break;
            }
            case SUIVANT: if (!p.actif) { rep = L.t("Le set de l'IA ne tourne pas : dis « lance le set »."); break; } p.passerAuSuivant(); rep = L.t("J'enchaîne dès la prochaine mesure."); break;
            case PAUSE: if (!p.actif) { rep = L.t("Ce n'est pas l'IA qui joue."); break; } p.pause(); rep = L.t("Mix de l'IA en pause."); break;
            case REPRENDRE: if (!p.enPause) { rep = L.t("Le mix n'est pas en pause."); break; } p.reprendre(); rep = L.t("C'est reparti !"); break;
            case LANCER_SET: if (p.actif) { rep = L.t("Je mixe déjà."); break; } if (Session.dossiers(m.ctx()).isEmpty()) { rep = L.t("Aucun morceau : ajoute ton dossier dans l'onglet MUSIQUE."); break; } p.demarrer(); rep = L.t("À moi de jouer !"); break;
            case ARRETER_SET: if (!p.actif) { rep = L.t("Le set de l'IA ne tourne pas."); break; } p.arreter(); rep = L.t("Tu reprends la main."); break;
            case MODE_LIBRE: r.modePlatines = ReglagesPilote.LIBRE; p.sauverReglages(); rep = L.t("Platines en mode libre."); break;
            case MODE_AB: r.modePlatines = ReglagesPilote.AB; p.sauverReglages(); rep = L.t("Mode A/B : platines 1 et 2 au crossfader."); break;
            case MODE_ABCD: r.modePlatines = ReglagesPilote.ABCD; p.sauverReglages(); rep = L.t("Mode A B C D : les 4 platines, jusqu'à 4 morceaux ensemble."); break;
            case STYLE_NORMAL: r.styleImpose = 1; p.sauverReglages(); rep = L.t("Enchaînements normaux."); break;
            case STYLE_AGRESSIF: r.styleImpose = 0; p.sauverReglages(); rep = L.t("Enchaînements agressifs."); break;
            case STYLE_SUPERPOSITION: r.styleImpose = 2; p.sauverReglages(); rep = L.t("Enchaînements en superposition."); break;
            case STYLE_IA: r.styleImpose = -1; p.sauverReglages(); rep = L.t("Je choisis le style à chaque enchaînement."); break;
            case LUMIERES_ON: lu.rgb = true; lu.ecran = true; lu.iaGere = true; m.lumieres.sauver(); rep = L.t("Lumières allumées, je les gère."); break;
            case LUMIERES_OFF: lu.rgb = false; lu.ecran = false; lu.strobo = false; lu.torche = false; m.lumieres.sauver(); rep = L.t("Lumières éteintes."); break;
            case STROBO_ON: lu.strobo = true; m.lumieres.sauver(); rep = String.format(L.t("Strobo permis (%.0f flashs/s au plus)."), lu.stroboHz()); break;
            case STROBO_OFF: lu.strobo = false; m.lumieres.sauver(); rep = L.t("Strobo coupé."); break;
            case POURQUOI: rep = p.pourquoi.isEmpty() ? L.t("Je n'ai encore rien choisi pendant ce set.") : p.pourquoi; break;
            case AIDE: rep = L.t(Commandes.AIDE_TEXTE); break;
            default: rep = L.t("Je n'ai pas compris. Dis « aide » pour voir ce que je sais faire.");
        }
        m.journal.info(L.t("Commande"), "« " + phrase + " » → " + rep);
        return rep;
    }
}
