package fr.piika.pupdj.appli;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import fr.piika.pupdj.coeur.ia.CarnetAvis;
import fr.piika.pupdj.coeur.ia.JugeTransition;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Enchaineur;
import fr.piika.pupdj.coeur.platine.Piste;
import fr.piika.pupdj.coeur.platine.Platine;
import java.io.File;

/**
 * Module des avis : ce que l'IA a joué seule (enchaînements, pads), ce qu'elle
 * en pense, et ce que TU en penses. Il range chaque moment dans le carnet
 * (à écouter / j'ai appris seule / tu m'as appris), demande ton avis par une
 * petite fenêtre quand elle doute, et fait apprendre les IA de tes réponses.
 * Ne pas répondre ne change rien : le moment reste dans « à écouter ».
 */
public final class AvisIA {
    /** L'écran qui affiche la petite fenêtre d'avis (posé par MainActivity). */
    public interface Demandeur { void demander(CarnetAvis.Entree e); }

    public final CarnetAvis carnet = new CarnetAvis();
    public volatile Demandeur demandeur;
    /** Moment où l'IA a enchaîné ou joué un pad pour la dernière fois (pour la fête à l'écran). */
    public volatile long dernierGesteIA;
    private final Moteur m; private final File fichier; private final Handler ui = new Handler(Looper.getMainLooper());
    private long derniereDemandePad;
    private static long compteur = System.currentTimeMillis();

    AvisIA(Moteur m, File dossier) {
        this.m = m; fichier = new File(dossier, "avis.txt");
        try {
            if (fichier.exists()) {
                byte[] b = java.nio.file.Files.readAllBytes(fichier.toPath());
                int abimees = carnet.depuisTexte(new String(b, "UTF-8"));
                if (abimees > 0) m.journal.attention(L.t("Avis"), abimees + " " + L.t("ligne(s) abîmée(s) dans le carnet d'avis : ignorées."));
            }
        } catch (Exception e) { m.journal.attention(L.t("Avis"), L.t("Carnet d'avis illisible : on repart d'un carnet vide.") + " " + e.getMessage()); }
    }

    private static synchronized long nouvelId() { return ++compteur; }

    public void sauver() { try { m.ecrireSur(fichier, carnet.versTexte().getBytes("UTF-8")); } catch (Exception e) { m.journal.attention(L.t("Avis"), L.t("Carnet d'avis non sauvegardé :") + " " + e.getMessage()); } }

    /** Fin d'un enchaînement joué par le pilote : le juge a parlé. */
    void enchainementDuPilote(Platine s, Platine c, Enchaineur.Style st, boolean annule, float[] x, JugeTransition.Verdict v) {
        Piste ps = s.piste, pc = c.piste; if (ps == null || pc == null) return;
        dernierGesteIA = System.currentTimeMillis();
        CarnetAvis.Entree e = new CarnetAvis.Entree();
        e.id = nouvelId(); e.quand = System.currentTimeMillis(); e.genre = CarnetAvis.Genre.ENCHAINEMENT;
        e.sourceA = ps.source; e.titreA = ps.titre; e.sortieA = s.pointSortie >= 0 ? s.pointSortie : s.position();
        e.sourceB = pc.source; e.titreB = pc.titre; e.entreeB = c.pointEntree >= 0 ? c.pointEntree : pc.premierTemps;
        e.style = st.name(); e.x = x; e.score = v.score; e.raisons = v.raisons;
        if (annule) {
            // Tu as annulé pendant le pilote : c'est ton avis, déjà appris (pas aimé).
            e.liste = CarnetAvis.Liste.TU_M_AS_APPRIS; e.avis = 0; e.raisons = L.t("annulé par toi");
            carnet.ajouter(e); sauver(); return;
        }
        switch (v.categorie) {
            case PARFAITE:
                e.liste = CarnetAvis.Liste.APPRIS_SEULE; e.avis = 1;
                m.memoire.apprendre(x, 0.9); break;
            case ERREUR:
                // Elle apprend de son erreur : elle évitera ce genre d'enchaînement.
                e.liste = CarnetAvis.Liste.APPRIS_SEULE; e.avis = 0; e.raisons = L.t("erreur repérée :") + " " + v.raisons;
                m.memoire.apprendre(x, 0.1); break;
            default:
                e.liste = CarnetAvis.Liste.A_ECOUTER;
                Demandeur d = demandeur; if (d != null) ui.post(() -> d.demander(e));
        }
        carnet.ajouter(e); sauver(); m.sauverIA();
    }

    /** L'IA vient de jouer un pad seule (fil audio). On te demande, une fois toutes les 45 s au plus. */
    void padDeLIA(int pad, int pas) {
        dernierGesteIA = System.currentTimeMillis();
        long t = System.currentTimeMillis();
        if (t - derniereDemandePad < 45_000) return;
        derniereDemandePad = t;
        ui.post(() -> {
            CarnetAvis.Entree e = new CarnetAvis.Entree();
            e.id = nouvelId(); e.quand = System.currentTimeMillis(); e.genre = CarnetAvis.Genre.PAD; e.liste = CarnetAvis.Liste.A_ECOUTER;
            e.pad = pad; e.pas = pas; String n = m.table.launchpad.noms[pad];
            e.titreA = L.t("Pad") + " " + (pad + 1) + (n == null ? "" : " · " + n);
            e.raisons = String.format(L.t("joué au pas %d de la mesure"), pas + 1);
            carnet.ajouter(e); sauver();
            Demandeur d = demandeur; if (d != null) d.demander(e);
        });
    }

    /** Ta réponse (dans la petite fenêtre ou plus tard dans l'onglet SET IA). */
    public void repondre(CarnetAvis.Entree e, boolean kiffe) {
        e.avis = kiffe ? 1 : 0; e.liste = CarnetAvis.Liste.TU_M_AS_APPRIS;
        if (e.genre == CarnetAvis.Genre.PAD) m.table.launchpad.ia.renforcer(e.pad, e.pas, kiffe);
        else if (e.x.length == fr.piika.pupdj.coeur.ia.MemoireMix.N) { m.memoire.apprendre(e.x, kiffe ? 1 : 0); m.memoire.apprendre(e.x, kiffe ? 1 : 0); }
        sauver(); m.sauverIA();
    }

    /**
     * Réécouter un enchaînement : le pilote s'arrête, le morceau A part 16 temps
     * avant sa sortie sur la platine 1, B attend sur la platine 2, et l'IA refait le même passage.
     */
    public void reecouter(CarnetAvis.Entree e, java.util.function.Consumer<String> message) {
        if (e.genre != CarnetAvis.Genre.ENCHAINEMENT) { message.accept(L.t("Un pad ne se réécoute pas : son moment est passé. Tu peux quand même donner ton avis.")); return; }
        if (m.pilote.actif) m.pilote.arreter();
        if (m.table.enchaineur.actif()) m.table.enchaineur.annuler();
        for (Platine p : m.table.platines) p.lecture = false;
        message.accept(L.t("Préparation de la réécoute…"));
        m.charger(0, Uri.parse(e.sourceA), Math.max(1, e.sortieA), 0, 0, () -> m.charger(1, Uri.parse(e.sourceB), Math.max(1, e.entreeB), 0, 0, () -> ui.post(() -> {
            Platine a = m.table.platines[0], b = m.table.platines[1];
            if (a.piste == null || b.piste == null || a.piste.bpm <= 0) { message.accept(L.t("Réécoute impossible : un des morceaux n'a plus de tempo ou n'est plus là.")); return; }
            a.gainAuto = 1; a.cote = Platine.Cote.A; b.cote = Platine.Cote.B; m.table.crossfader = -1;
            a.pointSortie = e.sortieA; b.pointEntree = e.entreeB;
            a.sauter(Math.max(0, e.sortieA - 16 * a.piste.tramesParTemps())); a.lecture = true;
            Enchaineur.Style st; try { st = Enchaineur.Style.valueOf(e.style); } catch (RuntimeException x) { st = Enchaineur.Style.NORMAL; }
            String refus = m.table.enchaineur.lancer(a, b, st);
            message.accept(refus == null ? L.t("Réécoute : le passage arrive dans environ 16 temps.") : L.t("Réécoute impossible :") + " " + refus);
        })));
    }
}
