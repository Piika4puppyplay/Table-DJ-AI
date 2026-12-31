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
    /** Au plus une question sur les pads toutes les N secondes (réglable). */
    public volatile int intervallePads = 45;
    private static long compteur = System.currentTimeMillis();

    AvisIA(Moteur m, File dossier) {
        this.m = m; fichier = new File(dossier, "avis.txt");
        intervallePads = m.ctx().getSharedPreferences("pilote", android.content.Context.MODE_PRIVATE).getInt("avisPads", 45);
        try {
            if (fichier.exists()) {
                byte[] b = Moteur.lire(fichier);   // (Files.readAllBytes n'existe pas avant Android 8)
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
        // le style, plus la façon d'entrer dans le morceau (pour que tes avis l'apprennent aussi)
        var entree = m.pilote == null ? null : m.pilote.derniereEntree;
        e.style = st.name() + (entree == null ? "" : "|" + entree.name()); e.x = x; e.score = v.score; e.raisons = v.raisons;
        if (entree != null && !annule && v.categorie != JugeTransition.Categorie.DOUTE) m.gestes.apprendre(entree, v.categorie == JugeTransition.Categorie.PARFAITE, 1);
        if (entree != null && annule) m.gestes.apprendre(entree, false, 1);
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

    /**
     * Fin d'un geste de l'IA (boucle de secours, rouleau, rappel). Elle le juge seule :
     * sûr de lui → elle l'apprend seule ; dans le doute → elle te demande.
     */
    void gesteDuPilote(fr.piika.pupdj.coeur.ia.PiloteCreatif.GesteJoue g, double q) {
        Piste p = g.piste; if (p == null) return;
        dernierGesteIA = System.currentTimeMillis();
        CarnetAvis.Entree e = new CarnetAvis.Entree();
        e.id = nouvelId(); e.quand = System.currentTimeMillis(); e.genre = CarnetAvis.Genre.GESTE;
        e.sourceA = p.source; e.titreA = p.titre; e.sortieA = g.position; e.entreeB = g.vers >= 0 ? g.vers : (g.ancre != null ? g.ancre[0] : -1);
        e.style = g.geste.name(); e.score = q;
        String nom = nomGeste(e.style);
        if (q >= 0.75) { e.liste = CarnetAvis.Liste.APPRIS_SEULE; e.avis = 1; e.raisons = nom + " · " + L.t("jointure propre"); m.gestes.apprendre(g.geste, true, 1); }
        else if (q < 0.35) { e.liste = CarnetAvis.Liste.APPRIS_SEULE; e.avis = 0; e.raisons = nom + " · " + L.t("erreur repérée : ça s'entendait"); m.gestes.apprendre(g.geste, false, 1); }
        else {
            e.liste = CarnetAvis.Liste.A_ECOUTER; e.raisons = nom;
            Demandeur d = demandeur; if (d != null) ui.post(() -> d.demander(e));
        }
        carnet.ajouter(e); sauver(); m.sauverIA();
    }

    /** Nom lisible d'un geste (BOUCLE, ROULEAU, RAPPEL…). */
    public static String nomGeste(String g) {
        switch (g) {
            case "BOUCLE": return L.t("boucle de secours");
            case "ROULEAU": return L.t("rouleau de boucles");
            case "RAPPEL": return L.t("rappel (rewind)");
            default: return g.toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** L'IA vient de jouer un pad seule (fil audio). On te demande, une fois toutes les 45 s au plus. */
    void padDeLIA(int pad, int pas) {
        dernierGesteIA = System.currentTimeMillis();
        long t = System.currentTimeMillis();
        if (t - derniereDemandePad < intervallePads * 1000L) return;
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
        else if (e.genre == CarnetAvis.Genre.GESTE) { try { m.gestes.apprendre(fr.piika.pupdj.coeur.ia.MemoireGestes.Geste.valueOf(e.style), kiffe, 3); } catch (RuntimeException ignore) { } }
        else if (e.x.length == fr.piika.pupdj.coeur.ia.MemoireMix.N) {
            m.memoire.apprendre(e.x, kiffe ? 1 : 0); m.memoire.apprendre(e.x, kiffe ? 1 : 0);
            int k = e.style.indexOf('|');
            if (k > 0) { try { m.gestes.apprendre(fr.piika.pupdj.coeur.ia.MemoireGestes.Geste.valueOf(e.style.substring(k + 1)), kiffe, 3); } catch (RuntimeException ignore) { } }
        }
        sauver(); m.sauverIA();
    }

    /**
     * Réécouter un enchaînement : le pilote s'arrête, le morceau A part 16 temps
     * avant sa sortie sur la platine 1, B attend sur la platine 2, et l'IA refait le même passage.
     */
    public void reecouter(CarnetAvis.Entree e, java.util.function.Consumer<String> message) {
        if (e.genre == CarnetAvis.Genre.GESTE) { reecouterGeste(e, message); return; }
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
            Enchaineur.Style st; try { st = Enchaineur.Style.valueOf(e.style.split("\\|")[0]); } catch (RuntimeException x) { st = Enchaineur.Style.NORMAL; }
            String refus = m.table.enchaineur.lancer(a, b, st);
            message.accept(refus == null ? L.t("Réécoute : le passage arrive dans environ 16 temps.") : L.t("Réécoute impossible :") + " " + refus);
        })));
    }

    /** Réécouter un geste : le morceau repart 8 temps avant, sur la platine 1, et l'IA refait le même geste. */
    private void reecouterGeste(CarnetAvis.Entree e, java.util.function.Consumer<String> message) {
        if (m.pilote.actif) m.pilote.arreter();
        if (m.table.enchaineur.actif()) m.table.enchaineur.annuler();
        for (Platine p : m.table.platines) p.lecture = false;
        message.accept(L.t("Préparation de la réécoute…"));
        m.charger(0, Uri.parse(e.sourceA), Math.max(1, e.sortieA), 0, 0, () -> ui.post(() -> {
            Platine a = m.table.platines[0]; Piste p = a.piste;
            if (p == null || p.bpm <= 0) { message.accept(L.t("Réécoute impossible : le morceau n'a plus de tempo ou n'est plus là.")); return; }
            double tp = p.tramesParTemps();
            a.gainAuto = 1; a.cote = Platine.Cote.AUCUN; a.boucle = false;
            a.sauter(Math.max(0, e.sortieA - 8 * tp)); a.lecture = true;
            var t = m.table; double debut = Math.ceil((t.horloge + 8) / 4) * 4;
            switch (e.style) {
                case "ROULEAU": t.gestes.rouleau(a, debut); break;
                case "BOUCLE": t.gestes.maintenir(a, debut, 16); ui.postDelayed(() -> t.gestes.relacher(a), (long) (32 * tp / Piste.FE * 1000) + 8000); break;
                case "RAPPEL": ui.postDelayed(() -> a.rappel(e.entreeB), (long) (8 * tp / Piste.FE * 1000)); break;
                default: break;
            }
            message.accept(L.t("Réécoute : le geste arrive dans environ 8 temps."));
        }));
    }
}
