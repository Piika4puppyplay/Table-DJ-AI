import fr.piika.pupdj.coeur.analyse.*;
import fr.piika.pupdj.coeur.ia.*;
import fr.piika.pupdj.coeur.platine.*;
import fr.piika.pupdj.coeur.analyse.Structure;
import java.nio.file.*;
import java.util.*;

/** Tests du cœur (sans Android). Lancer : voir tests/lancer.sh */
public class TestsCoeur {
    static int echecs = 0;
    static void verifier(boolean ok, String quoi) { System.out.println((ok ? "OK    " : "ÉCHEC ") + quoi); if (!ok) echecs++; }

    public static void main(String[] a) throws Exception {
        Path sortie = Paths.get(a.length > 0 ? a[0] : "/tmp/pupdj-tests"); Files.createDirectories(sortie);
        // 1. Morceau de synthèse : 128 BPM, la mineur, mélodie connue
        int[] melodie = new int[16 * 16]; Random r = new Random(4);
        int[] gamme = {57, 59, 60, 62, 64, 65, 67, 69};
        for (int i = 0; i < melodie.length; i++) melodie[i] = (i % 2 == 0) ? Melodie.jetonNote(gamme[(i / 2 * 3) % 8] + ((i / 2) % 5 == 0 ? 0 : 0)) : Melodie.TENUE;
        Piste p = Synthe.rendre(melodie, 128, true, "test");
        float[] mono = p.mono();
        Tempo.Resultat t = Tempo.analyser(mono, Piste.FE);
        verifier(Math.abs(t.bpm - 128) < 0.6, "tempo détecté " + t.bpm + " (attendu 128), 1er temps " + t.premierTemps);
        double tpt = Piste.FE * 60.0 / 128, ph = (t.premierTemps % tpt) / tpt;
        verifier(ph < 0.08 || ph > 0.92, "phase du premier temps " + String.format("%.3f", ph));
        Tonalite.Resultat k = Tonalite.analyser(mono, Piste.FE);
        verifier((k.tonique == 9 && k.mineur) || (k.tonique == 0 && !k.mineur), "tonalité " + k.nom() + " " + k.code() + " (attendu la mineur ou do majeur, relatif)");
        int[] ext = Melodie.jetons(mono, Piste.FE, 128, 0);
        int bons = 0, total = 0;
        for (int i = 0; i < Math.min(ext.length, melodie.length); i++) if (melodie[i] >= 2) { total++; if (ext[i] == melodie[i] || (ext[i] >= 2 && Math.abs(Melodie.midiDuJeton(ext[i]) - Melodie.midiDuJeton(melodie[i])) % 12 == 0)) bons++; }
        verifier(bons > total * 0.7, "mélodie extraite : " + bons + "/" + total + " attaques justes");
        // 2. MIDI aller-retour
        byte[] mid = Midi.ecrire(melodie, 128); Files.write(sortie.resolve("melodie.mid"), mid);
        Midi.Lu lu = Midi.lire(mid);
        boolean egal = true; for (int i = 0; i < melodie.length; i++) if (lu.jetons[i] != melodie[i]) { egal = false; System.out.println("  diff " + i + " " + lu.jetons[i] + " vs " + melodie[i]); break; }
        verifier(egal && Math.abs(lu.bpm - 128) < 0.1, "MIDI écrit puis relu à l'identique (" + lu.bpm + " BPM)");
        // 3. Apprentissage : amorçage + la mélodie
        List<int[]> corpus = Amorcage.generer(400, 1); corpus.add(melodie);
        ReseauMelodie ia = new ReseauMelodie(7);
        long t0 = System.currentTimeMillis();
        double e0 = Double.NaN;
        double e = ia.apprendre(corpus, 6, 0.02, 3, (pa, ps, err) -> { System.out.printf("  passe %d/%d erreur %.3f%n", pa, ps, err); return true; });
        System.out.println("  apprentissage " + (System.currentTimeMillis() - t0) + " ms, " + ia.exemplesVus + " exemples");
        verifier(e < Math.log(50) * 0.6, "l'erreur baisse sous 60 % du hasard (" + String.format("%.3f", e) + " vs " + String.format("%.3f", Math.log(50)) + ")");
        int[] idee = ia.inventer(null, 64, 0.8, 9, true, 11);
        int hors = 0; int[] gm = {0, 2, 3, 5, 7, 8, 10};
        for (int j : idee) if (j >= 2) { int pc = ((Melodie.midiDuJeton(j) - 9) % 12 + 12) % 12; boolean ok = false; for (int g : gm) ok |= g == pc; if (!ok) hors++; }
        verifier(hors == 0, "mélodie inventée dans la gamme de la mineur (" + Arrays.toString(Arrays.copyOf(idee, 16)) + ")");
        Files.write(sortie.resolve("idee.mid"), Midi.ecrire(idee, 128));
        // 4. ONNX : export, relecture, et contexte de test pour ONNX Runtime
        byte[] onnx = ia.versOnnx(); Files.write(sortie.resolve("melodie.onnx"), onnx);
        ReseauMelodie relu = ReseauMelodie.depuisOnnx(onnx);
        int[] ctx = Arrays.copyOfRange(melodie, 0, 16);
        float[] p1 = ia.predire(ctx), p2 = relu.predire(ctx); double d = 0; for (int i = 0; i < p1.length; i++) d = Math.max(d, Math.abs(p1[i] - p2[i]));
        verifier(d < 1e-6, "ONNX relu à l'identique (écart " + d + ")");
        StringBuilder sb = new StringBuilder(); for (int x : ctx) sb.append(x).append(' '); sb.append('\n');
        for (float x : p1) sb.append(x).append(' '); Files.write(sortie.resolve("reference.txt"), sb.toString().getBytes());
        MemoireMix mm = new MemoireMix();
        Files.write(sortie.resolve("memoire_mix.onnx"), mm.versOnnx());
        float[] x = MemoireMix.caracteristiques(128, 126, 1, Enchaineur.Style.NORMAL);
        Files.write(sortie.resolve("reference_mix.txt"), (Arrays.toString(x) + "\n" + mm.note(x)).getBytes());
        verifier(mm.meilleurStyle(128, 128, 0) != null, "style conseillé tempo égal : " + mm.meilleurStyle(128, 128, 0) + " ; écart 6 % : " + mm.meilleurStyle(128, 120, 3));
        try { ReseauMelodie.depuisOnnx(mm.versOnnx()); verifier(false, "refus d'un modèle d'un autre type"); }
        catch (java.io.IOException ex) { verifier(true, "refus d'un modèle d'un autre type : " + ex.getMessage()); }
        try { Onnx.lire(Arrays.copyOf(onnx, 1000)); verifier(false, "refus d'un ONNX tronqué"); }
        catch (Exception ex) { verifier(ex instanceof java.io.IOException, "refus d'un ONNX tronqué : " + ex.getMessage()); }
        // 5. Table : 4 platines, enchaînement normal, enregistrement
        Table tb = new Table();
        Piste p2b = Synthe.rendre(Melodie.transposer(melodie, 7), 124, true, "test2"); p2b.bpm = 124;
        p.bpm = 128; p.premierTemps = 0;
        tb.platines[0].piste = p; tb.platines[1].piste = p2b; tb.platines[0].lecture = true;
        tb.enregistreur.demarrer(sortie.resolve("mix.wav").toFile());
        float[] l = new float[Table.BLOC], rr = new float[Table.BLOC];
        String refus = tb.enchaineur.lancer(tb.platines[0], tb.platines[1], Enchaineur.Style.NORMAL);
        verifier(refus == null, "enchaînement lancé " + (refus == null ? "" : refus));
        final boolean[] fini = {false}; tb.enchaineur.ecouteur = (s, c, st, an) -> fini[0] = !an;
        double max = 0;
        for (int b = 0; b < 44100 * 20 / Table.BLOC; b++) { tb.calculer(l, rr, Table.BLOC); for (int i = 0; i < Table.BLOC; i++) max = Math.max(max, Math.abs(l[i])); }
        tb.enregistreur.arreter();
        verifier(fini[0] && !tb.platines[0].lecture && tb.platines[1].lecture, "enchaînement fini : platine 1 arrêtée, platine 2 joue");
        verifier(Math.abs(tb.platines[1].bpmJoue() - 128) < 0.01, "platine 2 calée à " + tb.platines[1].bpmJoue() + " BPM");
        verifier(max <= 1.0, "limiteur : crête " + max);
        verifier(Files.size(sortie.resolve("mix.wav")) > 44 + 44100 * 4 * 15, "enregistrement WAV écrit (" + Files.size(sortie.resolve("mix.wav")) + " octets)");
        // 5 bis. IA du launchpad : apprend « pad 0 sur chaque temps, pad 1 sur les contretemps », puis joue pareil
        Launchpad lpd = new Launchpad();
        Piste clic = Synthe.rendre(new int[]{Melodie.jetonNote(60)}, 128, false, "clic");
        lpd.sons[0] = clic; lpd.sons[1] = clic; lpd.sons[2] = clic;
        for (long pas = 0; pas < 16 * 8; pas++) {
            lpd.horloge(pas + 0.1);
            if (pas % 4 == 0) lpd.frapper(0);
            if (pas % 4 == 2) lpd.frapper(1);
        }
        lpd.horloge(16 * 8 + 0.1);
        verifier(lpd.ia.probabilite(0, 4) > 0.9 && lpd.ia.probabilite(1, 6) > 0.9 && lpd.ia.probabilite(0, 6) == 0 && lpd.ia.probabilite(2, 0) == 0,
                "IA launchpad : apprend pad 1 sur les temps, pad 2 sur les contretemps (" + lpd.ia.mesuresEcoutees + " mesures)");
        java.util.Random rh = new java.util.Random(1); boolean[] dispo = {true, true, true, false, false, false, false, false, false, false, false, false, false, false, false, false};
        int faux = 0, justes = 0;
        for (int rep = 0; rep < 64; rep++) for (int st = 0; st < 16; st++) {
            int m = lpd.ia.choisir(st, 1.0, dispo, rh);
            if ((m & 1) != 0) { if (st % 4 == 0) justes++; else faux++; }
            if ((m & 2) != 0) { if (st % 4 == 2) justes++; else faux++; }
            if ((m & 4) != 0) faux++;
        }
        verifier(faux == 0 && justes > 400, "Jam IA : joue seulement aux pas appris (" + justes + " frappes justes, " + faux + " fausses)");
        LaunchpadIA lpr = LaunchpadIA.depuisOnnx(lpd.ia.versOnnx());
        verifier(Math.abs(lpr.probabilite(0, 4) - lpd.ia.probabilite(0, 4)) < 1e-6, "IA launchpad : ONNX relu à l'identique");
        Files.write(sortie.resolve("launchpad.onnx"), lpd.ia.versOnnx());

        // 5 ter. Apprentissage protégé : un bon apprentissage est gardé, un apprentissage qui fait tout oublier est refusé
        Corpus co = new Corpus(); for (int[] sx : Amorcage.generer(200, 5)) co.ajouter(sx);
        ReseauMelodie reseauBase = ia.copie();
        ApprentissageSur.Resultat bon = ApprentissageSur.apprendre(reseauBase, co, Corpus.decouper(melodie), 4, 1, null);
        verifier(bon.accepte && bon.garde != reseauBase, "apprentissage normal accepté (erreur de contrôle " + String.format("%.2f → %.2f", bon.avant, bon.apres) + ")");
        List<int[]> bruit = new ArrayList<>(); Random rb = new Random(3);
        for (int k2 = 0; k2 < 40; k2++) { int[] bx = new int[128]; for (int q = 0; q < 128; q++) bx[q] = 2 + rb.nextInt(48); bruit.add(bx); }
        // on force l'oubli : beaucoup de passes sur du bruit, peu de révision
        Corpus petit = new Corpus(); for (int[] sx : Amorcage.generer(64, 5)) petit.ajouter(sx);
        ApprentissageSur.Resultat mauvais = ApprentissageSur.apprendre(reseauBase, petit, bruit, 12, 2, null);
        verifier(!mauvais.accepte && mauvais.garde == reseauBase, "apprentissage qui fait oublier : refusé, IA d'avant gardée (" + mauvais.raison + String.format(" %.2f→%.2f", mauvais.avant, mauvais.apres) + ")");
        ReseauMelodie casse = reseauBase.copie();
        java.lang.reflect.Field fw = ReseauMelodie.class.getDeclaredField("w2"); fw.setAccessible(true); ((float[]) fw.get(casse))[5] = Float.NaN;
        verifier(!casse.sain() && reseauBase.sain(), "poids abîmés détectés (NaN)");
        // Pilote : choisit le morceau compatible, jamais un déjà joué ; point de sortie avant la fin
        List<PiloteChoix.Candidat> cands = new ArrayList<>();
        cands.add(new PiloteChoix.Candidat("loin", 100, 2, false)); cands.add(new PiloteChoix.Candidat("proche", 127, 8, true)); cands.add(new PiloteChoix.Candidat("joue", 128, 8, true));
        int bons2 = 0; for (int k2 = 0; k2 < 50; k2++) { PiloteChoix.Candidat c = PiloteChoix.suivant(new MemoireMix(), 128, 8, true, cands, Set.of("joue"), new Random(k2)); if (c.source.equals("proche")) bons2++; }
        verifier(bons2 == 50, "pilote : choisit le morceau compatible (" + bons2 + "/50), jamais celui déjà joué");
        double tpt2 = Piste.FE * 60.0 / 128, tr2 = tpt2 * 400;
        double ps2 = PiloteChoix.pointSortie(tr2, 0, tpt2, tpt2 * 10, Enchaineur.Style.NORMAL);
        verifier(ps2 > tpt2 * 10 && ps2 + 16 * tpt2 <= tr2 && Math.abs(((ps2 + 16 * tpt2) / tpt2) % 32) < 1e-6, "pilote : sortie sur fin de phrase avant la fin (temps " + Math.round(ps2 / tpt2) + "/400)");
        fr.piika.pupdj.coeur.journal.Journal jn = new fr.piika.pupdj.coeur.journal.Journal();
        jn.panne("Fichier", "test\tavec tab"); jn.info("IA", "ok"); fr.piika.pupdj.coeur.journal.Journal jn2 = new fr.piika.pupdj.coeur.journal.Journal(); jn2.depuisTexte(jn.enTexte());
        verifier(jn2.liste().size() == 2 && jn2.liste().get(1).niveau == fr.piika.pupdj.coeur.journal.Journal.Niveau.PANNE, "journal : écrit puis relu");

        // 5 quater. Mix créatif : superposition en plein morceau sur le temps, sans graves, puis sortie ; coupure et reprise
        int[] longue = new int[16 * 16 * 12]; for (int q = 0; q < longue.length; q++) longue[q] = melodie[q % melodie.length];
        Piste principaleP = Synthe.rendre(longue, 128, true, "principale"); principaleP.bpm = 128; principaleP.premierTemps = 0; principaleP.tonaliteCamelot = 8; principaleP.mineur = true;
        Piste coucheP = Synthe.rendre(Melodie.transposer(longue, 0), 126, true, "couche"); coucheP.bpm = 126; coucheP.premierTemps = 0; coucheP.tonaliteCamelot = 8; coucheP.mineur = true;
        Table tc = new Table(); tc.platines[0].piste = principaleP; tc.platines[0].lecture = true; tc.platines[2].piste = coucheP; tc.reference = tc.platines[0]; tc.fonduEntree = 8; tc.fonduSortie = 8;
        ReglagesPilote rp = new ReglagesPilote(); rp.audace = 1; rp.pausesReprises = true; rp.couchesMax = 2; rp.rappels = false; rp.rouleaux = false; // rappel et rouleau ont leur propre test
        PiloteCreatif pc = new PiloteCreatif(); Random hr = new Random(2);
        double debutCouche = -1, finCouche = -1, gravesCouche = 0; int coupures = 0; boolean enPhase = true; boolean etaitArretee = false;
        for (int b = 0; b < 44100 * 120 / Table.BLOC; b++) {
            tc.calculer(l, rr, Table.BLOC);
            if (b % 86 == 0) { pc.decider(tc, tc.platines[0], tc.platines[2].lecture ? null : tc.platines[2], rp, hr); if (pc.derniereAction.startsWith("coupure")) coupures++; pc.derniereAction = ""; }
            Platine c3 = tc.platines[2];
            if (c3.lecture && debutCouche < 0) { debutCouche = tc.horloge; gravesCouche = c3.eq.gravesDb; }
            if (c3.lecture && debutCouche >= 0) { double dph = Math.abs(c3.phaseTemps() - tc.platines[0].phaseTemps()); if (Math.min(dph, 1 - dph) > 0.05 && c3.gainAuto > 0.5) enPhase = false; }
            if (!c3.lecture && debutCouche >= 0 && finCouche < 0) finCouche = tc.horloge;
            if (!tc.platines[0].lecture) etaitArretee = true;
        }
        verifier(debutCouche >= 0 && Math.abs(debutCouche - Math.round(debutCouche / 16) * 16) < 0.2, "superposition entrée sur un quart de phrase (temps " + String.format("%.2f", debutCouche) + ")");
        verifier(gravesCouche <= -26, "superposition sans graves (une seule basse à la fois)");
        verifier(enPhase, "superposition calée en phase sur la principale");
        verifier(finCouche > debutCouche, "superposition ressortie en fondu (temps " + String.format("%.1f", finCouche) + ")");
        verifier(coupures > 0 && etaitArretee && tc.platines[0].lecture, "coupure sur le temps puis reprise (" + coupures + ", arrêt " + etaitArretee + ", rejoue " + tc.platines[0].lecture + ")");

        // 6. Fichiers hostiles : octets abîmés au hasard → refus propre (IOException), jamais de plantage
        Random h = new Random(99); int plantages = 0; String premier = "";
        for (int essai = 0; essai < 3000; essai++) {
            byte[] base = essai % 3 == 0 ? mid : essai % 3 == 1 ? (essai % 2 == 0 ? onnx : lpd.ia.versOnnx()) : "# nom: X\nLecture = Play\n".getBytes();
            byte[] b = Arrays.copyOf(base, h.nextInt(base.length + 1));
            for (int q = 0, n = 1 + h.nextInt(8); q < n && b.length > 0; q++) b[h.nextInt(b.length)] = (byte) h.nextInt(256);
            try {
                if (essai % 3 == 0) Midi.lire(b);
                else if (essai % 3 == 1) { if (essai % 2 == 0) ReseauMelodie.depuisOnnx(b); else LaunchpadIA.depuisOnnx(b); }
                else fr.piika.pupdj.coeur.langue.L.lire(new java.io.ByteArrayInputStream(b), "x");
            } catch (java.io.IOException ok) { }
            catch (Throwable th) { plantages++; if (premier.isEmpty()) premier = (essai % 3) + " " + th; }
        }
        verifier(plantages == 0, "3000 fichiers MIDI/ONNX/langue abîmés : " + plantages + " plantage(s) " + premier);
        // 6. Coups de platine et roll (1.4)
        {
            short[] pcm = new short[2 * 44100 * 20]; for (int i = 0; i < pcm.length / 2; i++) { short v = (short) (8000 * Math.sin(i * 0.05)); pcm[2 * i] = v; pcm[2 * i + 1] = v; }
            Piste ps = new Piste(pcm, "test", "t"); ps.bpm = 120; ps.premierTemps = 0;
            Platine pf = new Platine(0); pf.piste = ps; pf.lecture = true; float[] l6 = new float[512], r6 = new float[512];
            for (int k6 = 0; k6 < 20; k6++) pf.calculer(l6, r6, 512);
            pf.coup(Platine.Coup.FREIN); int blocs = 0;
            while (pf.lecture && blocs < 400) { pf.calculer(l6, r6, 512); blocs++; }
            double sec = blocs * 512 / 44100.0;
            verifier(!pf.lecture && sec > 0.9 && sec < 1.4, String.format("frein : arrêt en %.2f s", sec));
            pf.lecture = true; pf.sauter(44100 * 5); pf.calculer(l6, r6, 512); double avant = pf.position();
            pf.coup(Platine.Coup.RETOUR); blocs = 0;
            while (pf.lecture && blocs < 400) { pf.calculer(l6, r6, 512); blocs++; }
            verifier(!pf.lecture && pf.position() < avant, String.format("retour arrière : recule (%.0f → %.0f) puis s'arrête", avant, pf.position()));
            pf.lecture = true; pf.sauter(44100 * 2); pf.calculer(l6, r6, 512); double p0 = pf.position();
            pf.rollTemps = 0.25; double maxRoll = 0;
            for (int k6 = 0; k6 < 100; k6++) { pf.calculer(l6, r6, 512); maxRoll = Math.max(maxRoll, pf.position()); }
            pf.rollTemps = 0; pf.calculer(l6, r6, 512);
            double attendu = p0 + 101 * 512, quart = 0.25 * ps.tramesParTemps();
            verifier(maxRoll <= p0 + 512 + quart + 2 && Math.abs(pf.position() - attendu) < 2, String.format("roll ¼ : reste dans ¼ de temps puis reprend en place (écart %.1f trames)", pf.position() - attendu));
        }
        // 7. Juge des enchaînements, carnet d'avis, avis sur les pads (1.5)
        {
            JugeTransition j = new JugeTransition();
            for (int k7 = 0; k7 < 50; k7++) j.avant(0.3);
            for (int k7 = 0; k7 < 300; k7++) j.pendant(0.25, 0.26, 0.3, 0);
            JugeTransition.Verdict bon7 = j.verdict(0, 1, 0.8);
            verifier(bon7.categorie == JugeTransition.Categorie.PARFAITE, "juge : passage calé sans trou = parfait (" + String.format("%.2f", bon7.score) + ", " + bon7.raisons + ")");
            j.reinitialiser(); for (int k7 = 0; k7 < 50; k7++) j.avant(0.3);
            for (int k7 = 0; k7 < 300; k7++) j.pendant(0.1, 0.45, k7 > 100 && k7 < 200 ? 0.02 : 0.3, -6);
            JugeTransition.Verdict rate = j.verdict(4, 9, 0.3);
            verifier(rate.categorie == JugeTransition.Categorie.ERREUR && rate.raisons.contains("décalé") && rate.raisons.contains("trou"), "juge : décalé + trou de son + saturation = erreur (" + rate.raisons + ")");
            j.reinitialiser(); for (int k7 = 0; k7 < 50; k7++) j.avant(0.3);
            for (int k7 = 0; k7 < 300; k7++) j.pendant(0.2, 0.28, 0.3, 0);
            JugeTransition.Verdict doute = j.verdict(2, 3, 0.5);
            verifier(doute.categorie == JugeTransition.Categorie.DOUTE, "juge : cas limite = elle demande ton avis (" + String.format("%.2f", doute.score) + ")");

            CarnetAvis ca = new CarnetAvis();
            CarnetAvis.Entree e1 = new CarnetAvis.Entree(); e1.id = 1; e1.titreA = "A\ttab\nligne"; e1.titreB = "B"; e1.sourceA = "content://x/a"; e1.x = new float[]{1, 0.5f, 0, 1, 0, 0, -0.5f}; e1.raisons = "décalé";
            CarnetAvis.Entree e2 = new CarnetAvis.Entree(); e2.id = 2; e2.genre = CarnetAvis.Genre.PAD; e2.pad = 3; e2.pas = 7; e2.liste = CarnetAvis.Liste.TU_M_AS_APPRIS; e2.avis = 1;
            ca.ajouter(e1); ca.ajouter(e2);
            CarnetAvis cb = new CarnetAvis(); int ab = cb.depuisTexte(ca.versTexte() + "ligne abîmée\n1\t2\n");
            CarnetAvis.Entree r1 = cb.trouver(1), r2 = cb.trouver(2);
            verifier(ab == 2 && r1 != null && r1.titreA.equals(e1.titreA) && r1.x.length == 7 && r1.x[6] == -0.5f && r2 != null && r2.pad == 3 && r2.liste == CarnetAvis.Liste.TU_M_AS_APPRIS
                    && cb.nombre(CarnetAvis.Liste.A_ECOUTER) == 1, "carnet d'avis : relu à l'identique, lignes abîmées sautées (" + ab + ")");

            LaunchpadIA li = new LaunchpadIA();
            for (long me = 0; me < 8; me++) { li.apprendre(2, 4, me); li.apprendre(5, 8, me); }
            double avantPad = li.probabilite(5, 8);
            li.renforcer(5, 8, false);
            boolean[] dispo7 = new boolean[16]; Arrays.fill(dispo7, true); int jouesPad5 = 0; Random rr7 = new Random(3);
            for (int k7 = 0; k7 < 500; k7++) if ((li.choisir(8, 1, dispo7, rr7) & (1 << 5)) != 0) jouesPad5++;
            li.renforcer(2, 4, true);
            verifier(avantPad > 0.9 && li.probabilite(5, 8) < 0.35 && li.probabilite(2, 4) >= avantPad - 1e-9, String.format("pad : « erreur » le fait reculer (%.2f → %.2f), « kiffé » le garde", avantPad, li.probabilite(5, 8)));
        }
        // 8. 1.6 : enchaînement au crossfader (A/B), durées réglables, 4 platines ensemble, remake, labo
        {
            Table td = new Table(); td.crossfader = -1;
            Piste a8 = Synthe.rendre(longue, 128, true, "a8"); a8.bpm = 128; a8.premierTemps = 0;
            Piste b8 = Synthe.rendre(Melodie.transposer(longue, 5), 128, true, "b8"); b8.bpm = 128; b8.premierTemps = 0;
            td.platines[0].piste = a8; td.platines[1].piste = b8; td.platines[0].lecture = true;
            Enchaineur.Style.NORMAL.regler(32);
            float[] l8 = new float[Table.BLOC], r8 = new float[Table.BLOC];
            String rf8 = td.enchaineur.lancer(td.platines[0], td.platines[1], Enchaineur.Style.NORMAL);
            boolean viaXf = td.enchaineur.auCrossfader; double debut8 = -1, fin8 = -1, milieu8 = 9; boolean cotesGardes = true;
            for (int b = 0; b < 44100 * 30 / Table.BLOC && fin8 < 0; b++) {
                td.calculer(l8, r8, Table.BLOC);
                if (td.enchaineur.demarre() && debut8 < 0) debut8 = td.horloge;
                if (td.enchaineur.demarre()) { if (td.enchaineur.progression() > 0.45 && td.enchaineur.progression() < 0.55) milieu8 = td.crossfader; if (td.platines[0].cote != Platine.Cote.A || td.platines[1].cote != Platine.Cote.B) cotesGardes = false; }
                if (debut8 >= 0 && !td.enchaineur.actif()) fin8 = td.horloge;
            }
            verifier(rf8 == null && viaXf && Math.abs(milieu8) < 0.15 && Math.abs(td.crossfader - 1) < 1e-9 && cotesGardes && !td.platines[0].lecture && td.platines[1].lecture,
                    String.format("A/B : l'IA enchaîne en bougeant le crossfader (milieu %.2f, fin %.2f), côtés A/B gardés", milieu8, td.crossfader));
            verifier(Math.abs((fin8 - debut8) - 32) < 1.5, String.format("durée réglable : enchaînement normal réglé à 32 temps → %.1f temps", fin8 - debut8));
            Enchaineur.Style.NORMAL.regler(1000); boolean borne = Enchaineur.Style.NORMAL.temps == 64; Enchaineur.Style.NORMAL.regler(16);
            verifier(borne && Enchaineur.Style.NORMAL.temps == 16, "durée réglable : bornée (64 temps max pour « normal »)");

            // 4 platines ensemble (mode ABCD)
            Table te = new Table(); te.platines[0].piste = principaleP; te.platines[0].lecture = true; te.reference = te.platines[0];
            for (int k8 = 1; k8 < 4; k8++) { Piste c8 = Synthe.rendre(Melodie.transposer(longue, 0), 128, true, "c" + k8); c8.bpm = 128; c8.premierTemps = 0; c8.tonaliteCamelot = 8; c8.mineur = true; te.platines[k8].piste = c8; }
            ReglagesPilote r4 = new ReglagesPilote(); r4.audace = 1; r4.pausesReprises = false; r4.coupesEnPleinMorceau = false; r4.modePlatines = ReglagesPilote.ABCD;
            PiloteCreatif p4 = new PiloteCreatif(); Random h4 = new Random(5); int maxEnsemble = 0;
            for (int b = 0; b < 44100 * 150 / Table.BLOC; b++) {
                te.calculer(l8, r8, Table.BLOC);
                if (b % 86 == 0) { Platine cand = null; for (int k8 = 1; k8 < 4; k8++) if (!te.platines[k8].lecture && !te.automate.occupe(te.platines[k8])) { cand = te.platines[k8]; break; }
                    p4.decider(te, te.platines[0], cand, r4, h4); p4.derniereAction = ""; }
                int n = 0; for (Platine q : te.platines) if (q.lecture) n++; maxEnsemble = Math.max(maxEnsemble, n);
            }
            verifier(r4.couchesEffectives() == 4 && maxEnsemble == 4, "ABCD : l'IA superpose jusqu'à 4 platines en même temps (max " + maxEnsemble + ")");

            // Refaire une mélodie
            ReseauMelodie pre = ReseauMelodie.depuisOnnx(Files.readAllBytes(Paths.get(System.getProperty("pupdj.racine", System.getProperty("user.dir")), "app/src/main/assets/melodie-preapprise.onnx")));
            int[] orig = Arrays.copyOf(longue, 256);
            int[] fidele = Remake.refaire(pre, orig, 1, 0.8, 9, true, 11), libre = Remake.refaire(pre, orig, 0, 1.0, 9, true, 11);
            boolean rythme = true, gamme8 = true; int proches = 0, notes = 0, differentes = 0;
            for (int q = 0; q < orig.length; q++) {
                boolean no = orig[q] >= Melodie.PREMIERE_NOTE;
                if (no != (fidele[q] >= Melodie.PREMIERE_NOTE) || no != (libre[q] >= Melodie.PREMIERE_NOTE)) rythme = false;
                if (no) { notes++; if (Math.abs(fidele[q] - orig[q]) <= 2) proches++; if (libre[q] != orig[q]) differentes++;
                    for (int x8 : new int[]{fidele[q], libre[q]}) { int pc8 = ((Melodie.midiDuJeton(x8) - 9) % 12 + 12) % 12; if (pc8 == 1 || pc8 == 4 || pc8 == 6 || pc8 == 9 || pc8 == 11) gamme8 = false; } }
            }
            verifier(rythme && gamme8 && notes > 0 && proches >= notes * 0.7 && differentes > 0,
                    String.format("remake : rythme gardé, notes dans la gamme, fidèle = proche (%d/%d), libre = différent (%d)", proches, notes, differentes));

            // LABO : l'IA compose un morceau à partir d'une mélodie existante
            long t08 = System.nanoTime();
            Compositeur.Partition pa = Compositeur.composer(pre, longue, 128, 9, true, Compositeur.Genre.TECHNO, 64, 0.5, 42);
            Compositeur.Partition pb = Compositeur.composer(pre, longue, 128, 9, true, Compositeur.Genre.TECHNO, 64, 0.5, 42);
            Piste morceau = RenduMorceau.rendre(pa, "labo", null);
            double ms = (System.nanoTime() - t08) / 1e6;
            short[] pcm8 = morceau.pcm; int crete = 0; double somme8 = 0;
            for (short v : pcm8) { crete = Math.max(crete, Math.abs(v)); somme8 += (double) v * v; }
            double rms8 = Math.sqrt(somme8 / pcm8.length) / 32768;
            String plan = pa.plan();
            int notesLead = 0; for (int x8 : pa.lead) if (x8 >= Melodie.PREMIERE_NOTE) notesLead++;
            verifier(pa.mesures() == 64 && plan.contains("drop") && plan.contains("montée") && plan.startsWith("intro") && notesLead > 50 && Arrays.equals(pa.lead, pb.lead),
                    "labo : morceau arrangé (" + plan + "), " + notesLead + " notes de lead, même graine = même morceau");
            double secondes = pcm8.length / 2.0 / 44100;
            verifier(secondes > 115 && secondes < 125 && crete < 32767 && rms8 > 0.05 && rms8 < 0.6,
                    String.format("labo : rendu %.0f s, crête %d, niveau RMS %.2f, calculé en %.0f ms", secondes, crete, rms8, ms));
            byte[] wav = new byte[pcm8.length * 2]; java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm8);
            Files.write(sortie.resolve("labo.wav"), concat(Enregistreur.entete(wav.length), wav));
        }
        // 9. Pause du mix de l'IA : tout attend, puis reprend en phase (1.6)
        {
            Table tp = new Table(); tp.crossfader = -1;
            Piste a9 = Synthe.rendre(longue, 128, true, "a9"); a9.bpm = 128; a9.premierTemps = 0; a9.tonaliteCamelot = 8; a9.mineur = true;
            Piste b9 = Synthe.rendre(longue, 128, true, "b9"); b9.bpm = 128; b9.premierTemps = 0;
            Piste c9 = Synthe.rendre(longue, 128, true, "c9"); c9.bpm = 128; c9.premierTemps = 0;
            Piste u9 = Synthe.rendre(longue, 97, true, "u9"); u9.bpm = 97; u9.premierTemps = 0;
            tp.platines[0].piste = a9; tp.platines[1].piste = b9; tp.platines[2].piste = c9; tp.platines[3].piste = u9;
            tp.platines[0].lecture = true; tp.reference = tp.platines[0];
            float[] l9 = new float[Table.BLOC], r9 = new float[Table.BLOC];
            for (int b = 0; b < 200; b++) tp.calculer(l9, r9, Table.BLOC);
            double t9 = Math.ceil(tp.horloge / 4) * 4 + 16, attendu9 = t9 - (tp.horloge - tp.platines[0].tempsEcoules()), entree9 = -1;
            tp.automate.fonduEntree(tp, tp.platines[2], t9, 8, 0, true);
            tp.enchaineur.lancer(tp.platines[0], tp.platines[1], Enchaineur.Style.SUPERPOSITION);
            while (tp.enchaineur.progression() < 0.1) tp.calculer(l9, r9, Table.BLOC);
            double prog = tp.enchaineur.progression(); boolean couchePartie = tp.platines[2].lecture;
            // pause : comme PiloteAuto.pause()
            tp.pilotageGele = true; List<Platine> gel = new ArrayList<>(); for (Platine q : tp.platines) if (q.lecture) { gel.add(q); q.lecture = false; }
            tp.platines[3].lecture = true;                          // tu écoutes autre chose pendant la pause
            for (int b = 0; b < 44100 * 6 / Table.BLOC; b++) tp.calculer(l9, r9, Table.BLOC);
            boolean fige = Math.abs(tp.enchaineur.progression() - prog) < 1e-9 && !tp.platines[2].lecture;
            tp.platines[3].lecture = false;
            for (Platine q : gel) q.lecture = true; tp.pilotageGele = false;
            boolean couche = false, phase = true;
            for (int b = 0; b < 44100 * 40 / Table.BLOC; b++) {
                tp.calculer(l9, r9, Table.BLOC);
                Platine m9 = tp.platines[1].lecture ? tp.platines[1] : tp.platines[0];
                if (tp.platines[2].lecture && entree9 < 0) entree9 = tp.platines[0].lecture ? tp.platines[0].tempsEcoules() : -99;
                if (tp.platines[2].lecture && tp.platines[2].gainAuto > 0.3) { couche = true; double d9 = Math.abs(tp.platines[2].phaseTemps() - m9.phaseTemps()); if (Math.min(d9, 1 - d9) > 0.05) phase = false; }
            }
            verifier(!couchePartie && fige && couche && phase && Math.abs(entree9 - attendu9) < 0.3 && !tp.enchaineur.actif() && tp.platines[1].lecture,
                    "pause du mix de l'IA : enchaînement et couche programmée figés, puis reprise en phase (entrée au temps " + String.format("%.2f/%.2f ", entree9, attendu9) + couchePartie + fige + couche + phase + tp.enchaineur.actif() + tp.platines[1].lecture + ")");
        }
        // 10. Lumières : oreille (grosse caisse, drops) et chef lumière (strobo plafonné, fumée sage)
        {
            ReseauMelodie pre10 = ReseauMelodie.depuisOnnx(Files.readAllBytes(Paths.get(System.getProperty("pupdj.racine", System.getProperty("user.dir")), "app/src/main/assets/melodie-preapprise.onnx")));
            Compositeur.Partition pt = Compositeur.composer(pre10, longue, 128, 9, true, Compositeur.Genre.TECHNO, 96, 0.5, 7);
            Piste mo = RenduMorceau.rendre(pt, "lum", null);
            int kicks = 0; for (byte k10 : pt.kick) if (k10 > 0) kicks++;
            fr.piika.pupdj.coeur.lumiere.Oreille o10 = new fr.piika.pupdj.coeur.lumiere.Oreille(44100);
            fr.piika.pupdj.coeur.lumiere.Spectacle sp = new fr.piika.pupdj.coeur.lumiere.Spectacle(); sp.materiel = true;
            fr.piika.pupdj.coeur.lumiere.ReglagesLumiere rl = new fr.piika.pupdj.coeur.lumiere.ReglagesLumiere();
            rl.rgb = true; rl.strobo = true; rl.fumee = true; rl.stroboMax = 50; rl.fumeePause = 90;
            int blocL = 441; float[] l10 = new float[blocL], r10 = new float[blocL];
            int flashs = 0, maxParSeconde = 0, fumees = 0, torches = 0; boolean avantFlash = false, avantFumee = false; int[] parSeconde = new int[400]; boolean couleur = false;
            java.util.Set<fr.piika.pupdj.coeur.lumiere.Spectacle.Ambiance> vues = new java.util.HashSet<>();
            int n10 = mo.pcm.length / 2;
            for (int d10 = 0; d10 + blocL <= n10; d10 += blocL) {
                for (int i = 0; i < blocL; i++) { l10[i] = mo.pcm[2 * (d10 + i)] / 32768f; r10[i] = mo.pcm[2 * (d10 + i) + 1] / 32768f; }
                o10.ecouter(l10, r10, blocL);
                double horl = (d10 + blocL) / 44100.0 * 128 / 60;
                fr.piika.pupdj.coeur.lumiere.Spectacle.Scene sc = sp.avancer(blocL / 44100.0, o10, horl, 128, true, -1, rl);
                vues.add(sc.ambiance);
                if (sc.flash && !avantFlash) { flashs++; parSeconde[d10 / 44100]++; } avantFlash = sc.flash;
                if (sc.fumee > 0 && !avantFumee) fumees++; avantFumee = sc.fumee > 0;
                if (sc.torche) torches++;
                if (!sc.flash && (sc.dmx[0] != 0 || sc.dmx[1] != 0 || sc.dmx[2] != 0)) couleur = true;
            }
            for (int x10 : parSeconde) maxParSeconde = Math.max(maxParSeconde, x10);
            double secondes10 = n10 / 44100.0;
            verifier(Math.abs(o10.coups - kicks) < kicks * 0.15, "oreille : " + o10.coups + " coups de grosse caisse entendus pour " + kicks + " joués");
            verifier(o10.drops >= 1 && o10.drops <= 3, "oreille : " + o10.drops + " drop(s) repéré(s) (" + pt.plan() + ")");
            verifier(flashs > 0 && maxParSeconde <= 8 && fumees >= 1 && fumees <= 1 + (int) (secondes10 / 90) && torches == 0 && couleur && vues.contains(fr.piika.pupdj.coeur.lumiere.Spectacle.Ambiance.DROP),
                    "chef lumière : strobo au drop (" + flashs + " flashs, " + maxParSeconde + "/s au plus, plafond 8), " + fumees + " bouffée(s) de fumée, torche éteinte si non permise, ambiances " + vues);
            fr.piika.pupdj.coeur.lumiere.Spectacle sp2 = new fr.piika.pupdj.coeur.lumiere.Spectacle(); rl.strobo = false; rl.fumee = true; boolean flash2 = false, fum2 = false;
            fr.piika.pupdj.coeur.lumiere.Oreille o11 = new fr.piika.pupdj.coeur.lumiere.Oreille(44100);
            for (int d10 = 0; d10 + blocL <= n10; d10 += blocL) {
                for (int i = 0; i < blocL; i++) { l10[i] = mo.pcm[2 * (d10 + i)] / 32768f; r10[i] = mo.pcm[2 * (d10 + i) + 1] / 32768f; }
                o11.ecouter(l10, r10, blocL);
                var sc = sp2.avancer(blocL / 44100.0, o11, (d10 + blocL) / 44100.0 * 128 / 60, 128, true, -1, rl);
                if (sc.flash) flash2 = true; if (sc.fumee > 0) fum2 = true;
            }
            verifier(!flash2 && !fum2, "chef lumière : strobo coupé = aucun flash ; sans matériel = aucune fumée");
        }
        // 11. 1.9 : strobo sûr par défaut, courbe d'énergie, drops, montée, commandes, liste du set
        {
            verifier(new fr.piika.pupdj.coeur.lumiere.ReglagesLumiere().stroboHz() == 3, "strobo : 3 flashs/s par défaut (seuil WCAG)");
            CourbeEnergie ce = new CourbeEnergie(); ce.minutes = 60; ce.bpmDepart = 124; ce.bpmPic = 132;
            boolean forme = ce.bpm(5) == 124 && Math.abs(ce.bpm(24) - 128) < 0.01 && ce.bpm(45) == 132 && ce.bpm(59) < 132 && ce.energie(45) > ce.energie(5) && ce.energie(59) < ce.energie(45)
                    && ce.phase(5) == CourbeEnergie.Phase.ECHAUFFEMENT && ce.phase(45) == CourbeEnergie.Phase.PIC;
            double bpm11 = 124; for (int s11 = 0; s11 < 60; s11++) bpm11 *= ce.facteur(bpm11, 40, 1);
            verifier(forme && Math.abs(bpm11 - 124.6) < 0.05, String.format("courbe d'énergie : échauffement 124 → pic 132 BPM, glisse de 0,6 BPM/min au plus (%.2f après 1 min)", bpm11));

            // drop repéré dans un morceau du labo, entrée calée pour qu'il tombe à la fin d'un enchaînement
            ReseauMelodie pre11 = ReseauMelodie.depuisOnnx(Files.readAllBytes(Paths.get(System.getProperty("pupdj.racine", System.getProperty("user.dir")), "app/src/main/assets/melodie-preapprise.onnx")));
            Compositeur.Partition pd = Compositeur.composer(pre11, longue, 128, 9, true, Compositeur.Genre.TECHNO, 96, 0.5, 3);
            Piste md = RenduMorceau.rendre(pd, "drops", null);
            double[] dr = Structure.drops(md); int premierDrop = -1; for (int m11 = 0; m11 < pd.mesures(); m11++) if (pd.sections[m11] == Compositeur.Section.DROP) { premierDrop = m11; break; }
            double attenduDrop = premierDrop * 4 * md.tramesParTemps();
            double e11 = Structure.entreeAvantDrop(md, 16);
            verifier(dr.length >= 1 && Math.abs(dr[0] - attenduDrop) < md.tramesParTemps() * 0.5 && Math.abs(e11 - (attenduDrop - 16 * md.tramesParTemps())) < 1,
                    String.format("drops : premier drop trouvé mesure %.0f (vraie : %d), entrée 16 temps avant", dr.length == 0 ? -1 : dr[0] / md.tramesParTemps() / 4, premierDrop));

            // montée : bruit pendant 8 temps, impact pile au drop
            Table tm = new Table(); tm.platines[0].piste = principaleP; tm.platines[0].lecture = true; tm.platines[0].volume = 0; tm.reference = tm.platines[0];
            float[] l11 = new float[Table.BLOC], r11 = new float[Table.BLOC];
            for (int b = 0; b < 20; b++) tm.calculer(l11, r11, Table.BLOC);
            double finM = Math.ceil(tm.horloge) + 12; tm.montee.lancer(finM, 8);
            double avantM = 0, pendant = 0, impact = 0; double hImpact = -1, maxBloc = 0;
            for (int b = 0; b < 44100 * 9 / Table.BLOC; b++) {
                double h0 = tm.horloge; tm.calculer(l11, r11, Table.BLOC);
                double en11 = 0; for (int i = 0; i < Table.BLOC; i++) en11 += l11[i] * l11[i];
                if (h0 < finM - 8.1) avantM += en11; else if (h0 < finM - 8) { } else if (h0 < finM - 0.06) pendant += en11; else if (h0 < finM + 1) { impact += en11; }
                if (h0 > finM - 1 && h0 < finM + 1 && en11 > maxBloc) { maxBloc = en11; hImpact = h0; }
            }
            verifier(avantM < 1e-6 && pendant > 1 && impact > 1 && hImpact >= finM - 0.06 && hImpact < finM + 0.1, String.format("montée : silence avant, souffle + roulement pendant, impact pile sur le drop (temps %.2f pour %.0f ; %.2g %.2g %.2g)", hImpact, finM, avantM, pendant, impact));

            String[][] cas = {{"Monte l'énergie !", "ENERGIE_PLUS"}, {"calme un peu le jeu", "ENERGIE_MOINS"}, {"fais un break", "BREAK"}, {"ralentis de 3", "TEMPO_MOINS"},
                    {"passe au suivant", "SUIVANT"}, {"je reprends la main", "ARRETER_SET"}, {"reprends", "REPRENDRE"}, {"4 platines", "MODE_ABCD"}, {"coupe le strobo", "STROBO_OFF"},
                    {"allume les lumières", "LUMIERES_ON"}, {"pourquoi ce morceau ?", "POURQUOI"}, {"superpose", "STYLE_SUPERPOSITION"}, {"lance le set", "LANCER_SET"}, {"blabla", "INCONNU"},
                    {"boucle de 8", "BOUCLE"}, {"sors de la boucle", "SORTIR_BOUCLE"}, {"fais un rappel", "RAPPEL"}, {"un rouleau", "ROULEAU"}};
            int bons11 = 0; String rates = "";
            for (String[] c11 : cas) { Commandes.Ordre o = Commandes.comprendre(c11[0]); if (o.action.name().equals(c11[1])) bons11++; else rates += " [" + c11[0] + " → " + o.action + "]"; }
            verifier(bons11 == cas.length && Commandes.comprendre("ralentis de 3").valeur == 3, "commandes en mots : " + bons11 + "/" + cas.length + " comprises" + rates);

            ListeDuSet ld = new ListeDuSet(); ld.ajouter("a", "Morceau A", 128, "8A", "IA", 0); ld.ajouter("a", "Morceau A", 128, "8A", "IA", 1); ld.ajouter("b", "Morceau B", 130, "", "", 2);
            verifier(ld.taille() == 2 && ld.enTexte().contains("Morceau B") && ld.enTexte().contains("128.0 BPM") || ld.enTexte().contains("128,0 BPM"), "liste du set : pas de doublon, export lisible");
        }
        // 12. 2.0 : boucles chirurgicales, rappel, rouleau, moments clés, gestes appris, découpe et chant de la voix
        {
            double tp12 = principaleP.tramesParTemps();
            Table tb12 = new Table(); Platine p12 = tb12.platines[0]; p12.piste = principaleP; p12.lecture = true; tb12.reference = p12;
            float[] l12 = new float[Table.BLOC], r12 = new float[Table.BLOC];
            p12.sauter(10.3 * tp12);
            for (int b = 0; b < 4; b++) tb12.calculer(l12, r12, Table.BLOC);
            boolean pose = Boucleur.boucle(p12, 4);
            double lg12 = Boucleur.longueur(p12), d12 = p12.boucleDebut;
            double hAvant = tb12.horloge, hMin = hAvant; boolean dedans = true, monotone = true;
            int blocs12 = (int) (12 * tp12 / Table.BLOC);
            for (int b = 0; b < blocs12; b++) {
                double h0 = tb12.horloge; tb12.calculer(l12, r12, Table.BLOC);
                if (tb12.horloge < h0) monotone = false;
                if (p12.position() < p12.boucleDebut - 1 || p12.position() > p12.boucleFin + 1) dedans = false;
            }
            double ecoule12 = tb12.horloge - hAvant, attendu12 = blocs12 * Table.BLOC / tp12;
            verifier(pose && Math.abs(lg12 - 4) < 0.003 && Math.abs(d12 - 10 * tp12) < 70 && dedans && monotone && Math.abs(ecoule12 - attendu12) < 0.05,
                    String.format("boucle chirurgicale : 4 temps à %.4f près, posée sur le temps 10, la lecture reste dedans, l'horloge ne recule jamais (%.2f temps pour %.2f)", Math.abs(lg12 - 4), ecoule12, attendu12));

            // jointure : le plus gros saut d'échantillon à la jointure n'est pas plus fort que dans le morceau
            Platine pj12 = new Platine(1); pj12.piste = principaleP; pj12.lecture = true; pj12.verrouTonalite = false;
            pj12.sauter(33.37 * tp12); Boucleur.boucle(pj12, 0.25 + 0.0); // boucle d'un quart de temps posée n'importe où : la pire des jointures
            Boucleur.poser(pj12, 33.37 * tp12, 33.37 * tp12 + 0.25 * tp12);
            double sautMax = 0, prec = 0; boolean prem = true;
            for (int b = 0; b < 60; b++) { pj12.calculer(l12, r12, Table.BLOC); for (int i = 0; i < Table.BLOC; i++) { if (!prem) sautMax = Math.max(sautMax, Math.abs(l12[i] - prec)); prec = l12[i]; prem = false; } }
            double sautMorceau = 0; for (int i = (int) (33 * tp12); i < (int) (37 * tp12); i++) sautMorceau = Math.max(sautMorceau, Math.abs(principaleP.pcm[2 * i + 2] - principaleP.pcm[2 * i]) / 32768.0);
            verifier(sautMax <= sautMorceau * 1.3 + 0.01, String.format("jointure sans claquement : saut max %.3f (le morceau seul : %.3f)", sautMax, sautMorceau));

            // A puis B : longueur arrondie à 3 temps entiers, puis ½ et ×2, déplacement
            Platine pa12 = new Platine(2); pa12.piste = principaleP; pa12.sauter(20.02 * tp12); pa12.calculer(l12, r12, 1);
            Boucleur.poserA(pa12); pa12.lecture = true;
            for (int b = 0; b < (int) (3.1 * tp12 / Table.BLOC); b++) pa12.calculer(l12, r12, Table.BLOC);
            boolean b12 = Boucleur.poserB(pa12); double lAB = Boucleur.longueur(pa12);
            Boucleur.changer(pa12, 2); double l2 = Boucleur.longueur(pa12); Boucleur.changer(pa12, 0.5); Boucleur.changer(pa12, 0.5); double l3 = Boucleur.longueur(pa12);
            double avantDep = pa12.boucleDebut; Boucleur.deplacer(pa12, 4);
            verifier(b12 && Math.abs(lAB - 3) < 0.003 && Math.abs(l2 - 6) < 0.003 && Math.abs(l3 - 1.5) < 0.003 && Math.abs(pa12.boucleDebut - avantDep - 4 * tp12) < 140,
                    String.format("boucle A-B : %.3f temps (3 attendus), ×2 = %.3f, ½ ½ = %.3f, déplacée de 4 temps", lAB, l2, l3));

            // rappel : spinback puis reprise pile sur le premier temps d'une mesure, toujours calée sur une platine qui continue
            Table tr12 = new Table(); Platine ra12 = tr12.platines[0], rb12 = tr12.platines[1];
            ra12.piste = principaleP; rb12.piste = principaleP; ra12.sauter(64 * tp12); rb12.sauter(64 * tp12); ra12.lecture = rb12.lecture = true; tr12.reference = rb12;
            for (int b = 0; b < 30; b++) tr12.calculer(l12, r12, Table.BLOC);
            boolean lance12 = ra12.rappel(32.4 * tp12);
            int garde = 0; while (ra12.coupEnCours() != Platine.Coup.AUCUN && garde++ < 2000) tr12.calculer(l12, r12, Table.BLOC);
            for (int b = 0; b < 4; b++) tr12.calculer(l12, r12, Table.BLOC);
            double tA = ra12.tempsEcoules(), tB = rb12.tempsEcoules();
            double dPhase = ((tA - tB) % 4 + 4) % 4; if (dPhase > 2) dPhase -= 4;
            verifier(lance12 && ra12.lecture && garde < 2000 && Math.abs(dPhase) < 0.02 && tA >= 32 && tA < 36,
                    String.format("rappel : rembobine puis repart de la mesure 32 (temps %.2f), calé sur l'autre platine à %.3f temps près", tA, Math.abs(dPhase)));

            // rouleau de boucles : 4 → 2 → 1 → ½ temps, puis relâché sur le temps
            Table tq = new Table(); Platine q12 = tq.platines[0]; q12.piste = principaleP; q12.lecture = true; tq.reference = q12; q12.sauter(40 * tp12);
            for (int b = 0; b < 4; b++) tq.calculer(l12, r12, Table.BLOC);
            double debQ = Math.ceil(tq.horloge / 4) * 4 + 4; double[] an12 = tq.gestes.rouleau(q12, debQ);
            java.util.TreeSet<Double> vues12 = new java.util.TreeSet<>(); boolean monoQ = true;
            for (int b = 0; b < (int) (24 * tp12 / Table.BLOC); b++) {
                double h0 = tq.horloge; tq.calculer(l12, r12, Table.BLOC); if (tq.horloge < h0) monoQ = false;
                if (q12.boucle) vues12.add(Math.round(Boucleur.longueur(q12) * 8) / 8.0);
            }
            verifier(vues12.equals(new java.util.TreeSet<>(List.of(0.5, 1.0, 2.0, 4.0))) && !q12.boucle && !tq.gestes.occupe(q12) && monoQ && an12[0] >= 0,
                    "rouleau de boucles : longueurs " + vues12 + ", relâché à la fin, horloge continue");

            // moments clés : drop et montée d'un morceau du labo ; break dans le creux
            ReseauMelodie pre12 = ReseauMelodie.depuisOnnx(Files.readAllBytes(Paths.get(System.getProperty("pupdj.racine", System.getProperty("user.dir")), "app/src/main/assets/melodie-preapprise.onnx")));
            Compositeur.Partition pm12 = Compositeur.composer(pre12, longue, 128, 9, true, Compositeur.Genre.TECHNO, 96, 0.5, 3);
            Piste mm12 = RenduMorceau.rendre(pm12, "moments", null);
            double[] mo12 = Moments.trouver(mm12); double mes = 4 * mm12.tramesParTemps();
            int premierDrop12 = -1; for (int m = 0; m < pm12.mesures(); m++) if (pm12.sections[m] == Compositeur.Section.DROP) { premierDrop12 = m; break; }
            int barBreak = (int) Math.round(mo12[Moments.BREAK] / mes);
            boolean breakCalme = barBreak >= 0 && barBreak < pm12.mesures() && pm12.sections[barBreak] != Compositeur.Section.DROP;
            verifier(mo12[0] == 0 && Math.abs(mo12[Moments.DROP] / mes - premierDrop12) < 0.1 && Math.abs(mo12[Moments.MONTEE] - (mo12[Moments.DROP] - 8 * mes)) < 1 && breakCalme,
                    String.format("moments clés : drop mesure %.0f (vrai : %d), montée 8 mesures avant, break mesure %d (%s)", mo12[3] / mes, premierDrop12, barBreak, barBreak >= 0 && barBreak < pm12.mesures() ? pm12.sections[barBreak] : "?"));

            // gestes appris : un geste souvent raté devient rare, ton avis compte triple, sauvegarde relue
            MemoireGestes mg12 = new MemoireGestes(); double avant12 = mg12.envie(MemoireGestes.Geste.RAPPEL);
            for (int k12 = 0; k12 < 4; k12++) mg12.apprendre(MemoireGestes.Geste.RAPPEL, false, 1);
            double apres12 = mg12.envie(MemoireGestes.Geste.RAPPEL);
            mg12.apprendre(MemoireGestes.Geste.ROULEAU, true, 3);
            MemoireGestes rel12 = new MemoireGestes(); rel12.depuisTexte(mg12.versTexte()); rel12.depuisTexte("ROULEAU\tNaN\t1\nINCONNU\t1\t1\n");
            verifier(apres12 < avant12 * 0.7 && apres12 >= 0.1 && Math.abs(rel12.confiance(MemoireGestes.Geste.RAPPEL) - mg12.confiance(MemoireGestes.Geste.RAPPEL)) < 1e-3
                    && rel12.confiance(MemoireGestes.Geste.ROULEAU) > new MemoireGestes().confiance(MemoireGestes.Geste.ROULEAU),
                    String.format("gestes appris : envie de rappel %.2f → %.2f après 4 ratés, sauvegarde relue, ligne abîmée ignorée", avant12, apres12));

            // voix de test : 6 syllabes chantées (220 Hz + harmoniques, petit vibrato), séparées par des silences
            int fe = 44100; int nbSyl = 6; int lgSyl = (int) (0.22 * fe), blanc = (int) (0.09 * fe);
            short[] voix = new short[2 * (nbSyl * (lgSyl + blanc) + blanc)];
            for (int s12 = 0; s12 < nbSyl; s12++) {
                int o = blanc + s12 * (lgSyl + blanc); double phs = 0, f0 = 196 + 12 * s12;
                for (int i = 0; i < lgSyl; i++) {
                    double env = Math.min(1, Math.min(i / (0.01 * fe), (lgSyl - i) / (0.02 * fe)));
                    phs += 2 * Math.PI * f0 * (1 + 0.006 * Math.sin(2 * Math.PI * 5 * i / fe)) / fe;
                    double v = 0.5 * Math.sin(phs) + 0.25 * Math.sin(2 * phs) + 0.15 * Math.sin(3 * phs) + 0.08 * Math.sin(5 * phs);
                    short xs = (short) (v * env * 20000); voix[2 * (o + i)] = xs; voix[2 * (o + i) + 1] = xs;
                }
            }
            float[] mono12 = new float[voix.length / 2]; for (int i = 0; i < mono12.length; i++) mono12[i] = (voix[2 * i] + voix[2 * i + 1]) / 65536f;
            List<fr.piika.pupdj.coeur.voix.Decoupeur.Bout> bouts = fr.piika.pupdj.coeur.voix.Decoupeur.decouper(mono12, fe, 0.5);
            boolean bords = bouts.size() == nbSyl;
            for (int s12 = 0; bords && s12 < nbSyl; s12++) { int o = blanc + s12 * (lgSyl + blanc); bords = Math.abs(bouts.get(s12).debut - o) < fe * 0.015 && Math.abs(bouts.get(s12).fin - (o + lgSyl)) < fe * 0.05; }
            verifier(bords, "découpeur : " + bouts.size() + " bouts trouvés (6 syllabes), coupes à moins de 15 ms des vraies attaques");
            int[] ordre12 = fr.piika.pupdj.coeur.voix.Decoupeur.lireOrdre("3 3 - 1 99 x 6", bouts.size());
            short[] asm = fr.piika.pupdj.coeur.voix.Decoupeur.assembler(voix, bouts, ordre12, 0, fe);
            int attenduAsm = bouts.size() == nbSyl ? 2 * bouts.get(2).longueur() + fe / 8 + bouts.get(0).longueur() + bouts.get(5).longueur() : -1;
            short[] grille = fr.piika.pupdj.coeur.voix.Decoupeur.assembler(voix, bouts, new int[]{0, 1, -1, 2}, fe * 60.0 / 128 / 2, fe);
            int debutPas3 = (int) Math.round(3 * fe * 60.0 / 128 / 2); double ePas3 = 0, eAvant = 0;
            for (int i = debutPas3; i < debutPas3 + 2000; i++) ePas3 += Math.abs(grille[2 * i]);
            for (int i = debutPas3 - 3000; i < debutPas3 - 10; i++) eAvant += Math.abs(grille[2 * i]);
            verifier(Arrays.equals(ordre12, new int[]{2, 2, -1, 0, 5}) && asm.length / 2 == attenduAsm && ePas3 > 100 * 2000 && eAvant < ePas3 * 0.05,
                    "découpeur : ordre « 3 3 - 1 99 x 6 » compris, voix réassemblée ; calée sur la grille, chaque bout tombe pile sur son pas");

            // PSOLA : une syllabe à 220 Hz devient 330 Hz et 1,5 fois plus longue
            float[] syl = new float[(int) (0.3 * fe)]; double ph12 = 0;
            for (int i = 0; i < syl.length; i++) { ph12 += 2 * Math.PI * 220 / fe; syl[i] = (float) (0.4 * Math.sin(ph12) + 0.2 * Math.sin(2 * ph12) + 0.1 * Math.sin(3 * ph12)); }
            float[] ps12 = fr.piika.pupdj.coeur.voix.Psola.transformer(syl, fe, 330, (int) (0.45 * fe));
            double hz12 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(ps12, fe), hz0 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(syl, fe);
            float[] st12 = fr.piika.pupdj.coeur.voix.Psola.transformer(syl, fe, 0, (int) (0.6 * fe));
            double hzSt = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(st12, fe);
            verifier(Math.abs(hz0 - 220) < 4 && Math.abs(hz12 - 330) < 330 * 0.03 && ps12.length == (int) (0.45 * fe) && Math.abs(hzSt - 220) < 220 * 0.03,
                    String.format("voix accordée (PSOLA) : 220 Hz → %.1f Hz (330 voulus), durée ×1,5 ; étirée ×2 sans changer la hauteur : %.1f Hz", hz12, hzSt));

            // la voix chante une mélodie : la 1re note (la 3 = 220 Hz… placée près de la voix) se retrouve dans le son
            int[] mel12 = new int[32]; Arrays.fill(mel12, Melodie.SILENCE);
            mel12[0] = Melodie.jetonNote(57); mel12[1] = mel12[2] = mel12[3] = Melodie.TENUE; mel12[8] = Melodie.jetonNote(60); mel12[9] = mel12[10] = Melodie.TENUE;
            Piste ch12 = fr.piika.pupdj.coeur.voix.Chanteur.chanter(voix, bouts, mel12, 128, "chant");
            float[] n1 = new float[(int) (0.3 * fe)], n2 = new float[(int) (0.25 * fe)]; int deb2 = (int) Math.round(8 * fe * 60.0 / 128 / 4);
            for (int i = 0; i < n1.length; i++) n1[i] = ch12.pcm[2 * i] / 32768f;
            for (int i = 0; i < n2.length; i++) n2[i] = ch12.pcm[2 * (deb2 + i)] / 32768f;
            double h1 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(n1, fe), h2 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(n2, fe);
            verifier(Math.abs(h1 - 220) < 220 * 0.04 && Math.abs(h2 - 261.6) < 261.6 * 0.04 && ch12.bpm == 128,
                    String.format("la voix chante la mélodie : 1re note %.1f Hz (la, 220), 2e note %.1f Hz (do, 262)", h1, h2));
        }
        // 13. 2.1 : IA compositrice à part, styles, assets reconnus, découpe d'un morceau, apprentissage libre seulement, paroles
        {
            ReseauMelodie pre13 = ReseauMelodie.depuisOnnx(Files.readAllBytes(Paths.get(System.getProperty("pupdj.racine", System.getProperty("user.dir")), "app/src/main/assets/melodie-preapprise.onnx")));
            fr.piika.pupdj.coeur.compo.CompositriceIA ci = new fr.piika.pupdj.coeur.compo.CompositriceIA(pre13);
            // chaque style : tempo dans sa plage, grosse caisse sur ses temps, rendu non vide et sans saturation brute
            String rapport13 = ""; boolean styles13 = true;
            for (fr.piika.pupdj.coeur.compo.Style st13 : fr.piika.pupdj.coeur.compo.Style.values()) {
                Compositeur.Partition pt = fr.piika.pupdj.coeur.compo.Compositrice.composer(ci, st13, null, 0, -1, true, 64, 0.5, 7);
                int kicksTemps = 0, kicksDrop = 0;
                for (int m = 0; m < pt.mesures(); m++) if (pt.sections[m] == Compositeur.Section.DROP) for (int i = 0; i < 16; i++) if (pt.kick[m * 16 + i] > 0) { kicksDrop++; if (i % 4 == 0 || st13 == fr.piika.pupdj.coeur.compo.Style.SYNTHWAVE_80) kicksTemps++; }
                boolean ok = pt.bpm >= st13.bpmMin && pt.bpm <= st13.bpmMax && kicksDrop > 0 && kicksTemps >= kicksDrop * 0.8;
                if (st13 == fr.piika.pupdj.coeur.compo.Style.HARDCORE || st13 == fr.piika.pupdj.coeur.compo.Style.TECHNO || st13 == fr.piika.pupdj.coeur.compo.Style.SYNTHWAVE_80) {
                    Piste rd = fr.piika.pupdj.coeur.compo.RenduStyle.rendre(pt, st13, null, "t", null);
                    double e13 = 0; int clip = 0; for (int i = 0; i < rd.pcm.length; i += 7) { e13 += Math.abs(rd.pcm[i]); if (Math.abs(rd.pcm[i]) >= 32760) clip++; }
                    ok &= e13 / (rd.pcm.length / 7.0) > 800 && clip == 0 && Math.abs(rd.secondes() - 64 * 4 * 60 / pt.bpm) < 1.5;
                }
                if (!ok) { styles13 = false; rapport13 += " [" + st13 + " " + pt.bpm + " BPM]"; }
            }
            verifier(styles13, "compositrice : 10 styles pré-réglés, tempo dans le style, grosse caisse sur ses temps, rendu propre" + rapport13);

            // un faux pack d'assets : grosse caisse, charley, caisse claire, basse tenue, boucle techno
            int fe = 44100;
            float[] kick13 = new float[(int) (0.4 * fe)]; for (int i = 0; i < kick13.length; i++) { double tt = i / (double) fe; kick13[i] = (float) (Math.sin(2 * Math.PI * (50 * tt + 120 * (1 - Math.exp(-tt * 30)) / 30)) * Math.exp(-tt * 8) * 0.9); }
            java.util.Random hb13 = new java.util.Random(3);
            float[] hat13 = new float[(int) (0.1 * fe)]; double hp = 0; for (int i = 0; i < hat13.length; i++) { double n = hb13.nextDouble() * 2 - 1; hp += 0.5 * (n - hp); hat13[i] = (float) ((n - hp) * Math.exp(-i / (double) fe * 50) * 0.7); }
            float[] caisse13 = new float[(int) (0.25 * fe)]; double b1 = 0, b2 = 0; for (int i = 0; i < caisse13.length; i++) { double n = hb13.nextDouble() * 2 - 1; b1 += 0.3 * (n - b1); b2 += 0.05 * (b1 - b2); double tt = i / (double) fe; caisse13[i] = (float) (((b1 - b2) * 1.5 + 0.3 * Math.sin(2 * Math.PI * 190 * tt)) * Math.exp(-tt * 14)); }
            float[] basse13 = new float[(int) (1.0 * fe)]; for (int i = 0; i < basse13.length; i++) { double tt = i / (double) fe; basse13[i] = (float) ((Math.sin(2 * Math.PI * 55 * tt) * 0.6 + Math.sin(4 * Math.PI * 55 * tt) * 0.25) * Math.min(1, tt * 50) * Math.exp(-tt * 1.2)); }
            fr.piika.pupdj.coeur.compo.Asset.Type[] attendu13 = {fr.piika.pupdj.coeur.compo.Asset.Type.KICK, fr.piika.pupdj.coeur.compo.Asset.Type.CHARLEY, fr.piika.pupdj.coeur.compo.Asset.Type.CAISSE, fr.piika.pupdj.coeur.compo.Asset.Type.BASSE};
            float[][] sons13 = {kick13, hat13, caisse13, basse13}; String classes = ""; int bons13 = 0;
            for (int k13 = 0; k13 < 4; k13++) { fr.piika.pupdj.coeur.compo.Asset as = new fr.piika.pupdj.coeur.compo.Asset(); as.son = sons13[k13]; fr.piika.pupdj.coeur.compo.ClasseurSons.ranger(as, fe); classes += as.type + " "; if (as.type == attendu13[k13]) bons13++; }
            // boucle : 4 mesures de techno (le morceau de test), reconnue comme boucle, avec son tempo
            fr.piika.pupdj.coeur.compo.Asset boucle13 = new fr.piika.pupdj.coeur.compo.Asset(); boucle13.son = Arrays.copyOfRange(principaleP.mono(), 0, (int) (16 * principaleP.tramesParTemps()));
            fr.piika.pupdj.coeur.compo.ClasseurSons.ranger(boucle13, fe);
            verifier(bons13 == 4 && boucle13.type == fr.piika.pupdj.coeur.compo.Asset.Type.BOUCLE && Math.abs(boucle13.bpm - 128) < 1.5,
                    "assets reconnus seuls : " + classes + "· boucle " + boucle13.type + String.format(" à %.1f BPM", boucle13.bpm));

            // découpe d'un morceau (labo techno) en assets : coups + boucles au drop et au break
            Compositeur.Partition pd13 = Compositeur.composer(pre13, longue, 128, 9, true, Compositeur.Genre.TECHNO, 96, 0.5, 3);
            Piste md13 = RenduMorceau.rendre(pd13, "morceau", null);
            List<fr.piika.pupdj.coeur.compo.Asset> dec13 = fr.piika.pupdj.coeur.compo.DecoupeurAssets.decouper(md13, "morceau");
            int nk = 0, nb13 = 0, nh = 0; for (var x13 : dec13) { if (x13.type == fr.piika.pupdj.coeur.compo.Asset.Type.KICK) nk++; if (x13.type == fr.piika.pupdj.coeur.compo.Asset.Type.BOUCLE) nb13++; if (x13.type == fr.piika.pupdj.coeur.compo.Asset.Type.CHARLEY) nh++; }
            fr.piika.pupdj.coeur.compo.Asset k1 = null; for (var x13 : dec13) if (x13.type == fr.piika.pupdj.coeur.compo.Asset.Type.KICK) { k1 = x13; break; }
            var mk = k1 == null ? null : fr.piika.pupdj.coeur.compo.ClasseurSons.mesurer(k1.son, fe);
            verifier(nk == 2 && nh == 2 && nb13 >= 2 && mk != null && mk.graves > 0.4, "MP3 découpé : " + dec13.size() + " assets (" + nk + " grosses caisses bien graves, " + nh + " charleys, " + nb13 + " boucles)");

            // apprentissage : refusé sur un son pas libre, accepté sur une boucle libre, qui rapproche le style du rythme entendu
            boucle13.style = fr.piika.pupdj.coeur.compo.Style.HOUSE; boucle13.libre = false;
            String refus13 = ci.apprendreBoucle(boucle13);
            float[] avant13 = ci.rythme(fr.piika.pupdj.coeur.compo.Style.HOUSE);
            boucle13.libre = true; String ok13 = ci.apprendreBoucle(boucle13);
            float[] apres13 = ci.rythme(fr.piika.pupdj.coeur.compo.Style.HOUSE);
            float[] lu13 = fr.piika.pupdj.coeur.compo.Rythmes.lire(boucle13.son, fe, 128);
            double dAv = 0, dAp = 0; for (int i = 0; i < lu13.length; i++) { dAv += Math.abs(avant13[i] - lu13[i]); dAp += Math.abs(apres13[i] - lu13[i]); }
            verifier(refus13 != null && ok13 == null && dAp < dAv && lu13[0] > 0.9 && ci.experience(fr.piika.pupdj.coeur.compo.Style.HOUSE) == 1,
                    "apprentissage : son non libre refusé, boucle libre apprise (rythme rapproché, grosse caisse au 1er temps lue)");

            // ONNX de la compositrice : relu à l'identique ; ta mélodie à toi n'est pas touchée
            byte[] ox = ci.versOnnx(); var ci2 = fr.piika.pupdj.coeur.compo.CompositriceIA.depuisOnnx(ox, pre13);
            boolean pareil13 = Arrays.equals(ci.rythme(fr.piika.pupdj.coeur.compo.Style.HOUSE), ci2.rythme(fr.piika.pupdj.coeur.compo.Style.HOUSE)) && ci2.experience(fr.piika.pupdj.coeur.compo.Style.HOUSE) == 1;
            Files.write(sortie.resolve("compositrice.onnx"), ox); StringBuilder rf13 = new StringBuilder(fr.piika.pupdj.coeur.compo.Style.HOUSE.ordinal() + "\n"); for (float v : ci.rythme(fr.piika.pupdj.coeur.compo.Style.HOUSE)) rf13.append(v).append(' '); Files.writeString(sortie.resolve("compositrice_ref.txt"), rf13.toString().trim());
            boolean refuseAutre = false; try { fr.piika.pupdj.coeur.compo.CompositriceIA.depuisOnnx(new LaunchpadIA().versOnnx(), pre13); } catch (java.io.IOException e13) { refuseAutre = true; }
            verifier(pareil13 && refuseAutre, "compositrice exportée en ONNX puis relue à l'identique ; un autre modèle est refusé");

            // kit : les assets remplacent les sons de l'IA dans le rendu
            List<fr.piika.pupdj.coeur.compo.Asset> pack = new ArrayList<>();
            for (int k13 = 0; k13 < 3; k13++) { var as = new fr.piika.pupdj.coeur.compo.Asset(); as.son = sons13[k13]; as.nom = "s" + k13; fr.piika.pupdj.coeur.compo.ClasseurSons.ranger(as, fe); pack.add(as); }
            Compositeur.Partition pk = fr.piika.pupdj.coeur.compo.Compositrice.composer(ci, fr.piika.pupdj.coeur.compo.Style.TECHNO, null, 0, -1, true, 64, 0.3, 9);
            var kit13 = fr.piika.pupdj.coeur.compo.Kit.choisir(pack, fr.piika.pupdj.coeur.compo.Style.TECHNO, pk.bpm, new java.util.Random(1));
            Piste avecKit = fr.piika.pupdj.coeur.compo.RenduStyle.rendre(pk, fr.piika.pupdj.coeur.compo.Style.TECHNO, kit13, "kit", null);
            Piste sansKit = fr.piika.pupdj.coeur.compo.RenduStyle.rendre(pk, fr.piika.pupdj.coeur.compo.Style.TECHNO, null, "ia", null);
            long diff13 = 0; for (int i = 0; i < Math.min(avecKit.pcm.length, sansKit.pcm.length); i += 11) diff13 += Math.abs(avecKit.pcm[i] - sansKit.pcm[i]);
            verifier(kit13.kick == kick13 && kit13.charley == hat13 && kit13.caisse == caisse13 && diff13 > 1_000_000, "kit d'assets : la grosse caisse, le charley et la caisse claire du pack remplacent ceux de l'IA");

            // paroles : comptage des syllabes, partie chantée seulement dans la pause et le 2e drop, voix mixée
            int syl = fr.piika.pupdj.coeur.compo.Paroles.syllabes("Ce soir on danse jusqu'au matin");
            int[] chantee = fr.piika.pupdj.coeur.compo.Paroles.partieChantee(pk);
            boolean place = true; int drops13 = 0; Compositeur.Section prec13 = null;
            for (int m = 0; m < pk.mesures(); m++) {
                Compositeur.Section s13 = pk.sections[m]; if (s13 == Compositeur.Section.DROP && prec13 != Compositeur.Section.DROP) drops13++; prec13 = s13;
                boolean doit = s13 == Compositeur.Section.PAUSE || (s13 == Compositeur.Section.DROP && drops13 >= 2);
                for (int i = 0; i < 16; i++) if (!doit && chantee[m * 16 + i] != Melodie.SILENCE) place = false;
            }
            short[] voix13 = new short[2 * 6 * (int) (0.31 * fe)];
            for (int s = 0; s < 6; s++) { int o = (int) (0.09 * fe) + s * (int) (0.31 * fe); double ph13 = 0; for (int i = 0; i < (int) (0.2 * fe) && o + i < voix13.length / 2; i++) { ph13 += 2 * Math.PI * (200 + 10 * s) / fe; double env = Math.min(1, Math.min(i / 441.0, ((int) (0.2 * fe) - i) / 882.0)); short v = (short) ((0.5 * Math.sin(ph13) + 0.25 * Math.sin(2 * ph13) + 0.1 * Math.sin(3 * ph13)) * env * 20000); voix13[2 * (o + i)] = v; voix13[2 * (o + i) + 1] = v; } }
            Piste chante13 = fr.piika.pupdj.coeur.compo.Paroles.chanter(sansKit, pk, voix13, 0.5);
            long dv = 0; for (int i = 0; i < sansKit.pcm.length; i += 5) dv += Math.abs(chante13.pcm[i] - sansKit.pcm[i]);
            verifier(syl == 9 && place && chante13 != null && dv > 100_000, "paroles : " + syl + " syllabes comptées (9), la voix chante seulement dans la pause et le 2e drop, mixée sur le morceau");

            // WAV d'une voix de synthèse (22 050 Hz mono) relu en 44,1 kHz stéréo
            int n22 = 22050; java.nio.ByteBuffer w = java.nio.ByteBuffer.allocate(44 + n22 * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            w.putInt(0x46464952).putInt(36 + n22 * 2).putInt(0x45564157).putInt(0x20746d66).putInt(16).putShort((short) 1).putShort((short) 1).putInt(22050).putInt(44100).putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(n22 * 2);
            for (int i = 0; i < n22; i++) w.putShort((short) (Math.sin(2 * Math.PI * 300 * i / 22050.0) * 10000));
            short[] wv = fr.piika.pupdj.coeur.voix.Wav.lire(w.array());
            float[] wm = new float[wv.length / 2]; for (int i = 0; i < wm.length; i++) wm[i] = wv[2 * i] / 32768f;
            float[] ref44 = new float[44100]; for (int i = 0; i < ref44.length; i++) ref44[i] = (float) (0.3 * Math.sin(2 * Math.PI * 300 * i / 44100.0)); double ref13 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(ref44, 44100);
            verifier(Math.abs(wv.length / 2 - 44100) <= 2 && Math.abs(fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(wm, 44100) - ref13) < 2, "voix du téléphone : WAV 22 kHz mono relu en 44,1 kHz stéréo, même hauteur");
        }
        // 14. 2.1 : battle, micro de salle, entraînement, chapitres, mashup
        {
            Battle bt = new Battle(); bt.demarrer(10.5);
            boolean tours = bt.qui(11) == Battle.Joueur.IA && bt.qui(12) == Battle.Joueur.TOI && bt.qui(75.9) == Battle.Joueur.TOI && bt.qui(76) == Battle.Joueur.IA && bt.qui(140) == Battle.Joueur.TOI
                    && Math.abs(bt.reste(20) - 56) < 1e-9 && bt.nouveauTour(12.1) && !bt.nouveauTour(30) && bt.nouveauTour(77);
            bt.noter(Battle.Joueur.TOI, 0.9); bt.noter(Battle.Joueur.TOI, 0.7); bt.noter(Battle.Joueur.IA, 0.75);
            verifier(tours && bt.score().equals("Toi 80 · IA 75"), "battle : 16 mesures chacun, calé sur la mesure, score « " + bt.score() + " »");

            MicroSalle ms = new MicroSalle(); java.util.Random rs = new java.util.Random(5); double c0, c1, c2;
            for (int i = 0; i < 600; i++) { double so = 0.2 + 0.05 * rs.nextDouble(); ms.mesurer(so * 0.5 * (0.9 + 0.2 * rs.nextDouble()), so, 0.1); } c0 = ms.chaleur;
            for (int i = 0; i < 200; i++) { double so = 0.2 + 0.05 * rs.nextDouble(); ms.mesurer(so * 0.5 * 2.6 * (0.9 + 0.2 * rs.nextDouble()), so, 0.1); } c1 = ms.chaleur;
            for (int i = 0; i < 600; i++) { double so = 0.2 + 0.05 * rs.nextDouble(); ms.mesurer(so * 0.5 * 0.5 * (0.9 + 0.2 * rs.nextDouble()), so, 0.1); } c2 = ms.chaleur;
            ms.mesurer(0.9, 0.0001, 0.1); boolean ignore = ms.chaleur == c2;
            verifier(Math.abs(c0) < 0.15 && c1 > 0.5 && c2 < -0.3 && ignore, String.format("micro de salle : normale %.2f, la foule crie %.2f, salle calme %.2f (musique coupée : ignoré)", c0, c1, c2));

            Chapitres ch = new Chapitres(); ch.ajouter(0.5, "Intro", null); ch.ajouter(125.3, "B", "128 BPM"); ch.ajouter(125.4, "B2", ""); ch.ajouter(3725, "C", null);
            String tx = ch.enTexte(), cue = ch.enCue("mix.wav", "Mon set");
            verifier(tx.equals("00:00 Intro\n02:05 B2\n1:02:05 C\n") && cue.contains("TRACK 02 AUDIO\n    TITLE \"B2\"\n    INDEX 01 02:05:30") && cue.contains("FILE \"mix.wav\" WAVE") && ch.taille() == 3,
                    "set enregistré : chapitres « 00:00 Titre » + fichier .cue (repères à 1/75 s)");

            // entraînement : un passage propre, puis un passage décalé d'un demi-temps
            int[] notes14 = new int[2]; String conseils14 = "";
            for (int essai = 0; essai < 2; essai++) {
                Table tx14 = new Table(); tx14.crossfader = -1; tx14.entrainement.actif = true; tx14.mainHumaine = true;
                Piste pa = Synthe.rendre(longue, 128, true, "A"); pa.bpm = 128; pa.premierTemps = 0; pa.tonaliteCamelot = 8; pa.mineur = true;
                Piste pb = Synthe.rendre(Melodie.transposer(longue, 7), 128, true, "B"); pb.bpm = 128; pb.premierTemps = 0; pb.tonaliteCamelot = 9; pb.mineur = true;
                tx14.platines[0].piste = pa; tx14.platines[1].piste = pb; tx14.platines[0].lecture = true;
                float[] l14 = new float[Table.BLOC], r14 = new float[Table.BLOC]; int fe14 = 44100;
                for (int bb = 0; bb < fe14 * 30 / Table.BLOC; bb++) {
                    double s = bb * Table.BLOC / (double) fe14;
                    if (s >= 7.5 && !tx14.platines[1].lecture) { double pos = tx14.platines[0].position() + (essai == 1 ? 0.5 * pb.tramesParTemps() : 0); tx14.platines[1].sauter(pos); tx14.platines[1].lecture = true; }
                    if (s >= 7.5 && s < 15.5) tx14.crossfader = -1 + 2 * (s - 7.5) / 8;
                    if (s >= 17.5) tx14.platines[0].lecture = false;
                    tx14.calculer(l14, r14, Table.BLOC);
                }
                Entrainement.Bilan bi = tx14.entrainement.dernier;
                notes14[essai] = bi == null ? -1 : bi.note; if (essai == 1 && bi != null) conseils14 = String.join(" | ", bi.conseils);
            }
            verifier(notes14[0] >= 75 && notes14[1] >= 0 && notes14[1] < notes14[0] - 15 && conseils14.contains("temps ne tombaient pas"),
                    "entraînement : passage propre " + notes14[0] + "/100, décalé d'un demi-temps " + notes14[1] + "/100 avec le bon conseil");

            // mashup : séparation centre/reste, étirement sans changer la hauteur, transposition, assemblage
            int fe = 44100; java.util.Random rm = new java.util.Random(8);
            int na = fe * 12; short[] pcmA = new short[2 * na]; float[] voixPure = new float[na];
            double tA = fe * 60 / 120.0;
            for (int i = 0; i < na; i++) {
                double beat = i / tA, fb = beat - Math.floor(beat);
                double v = (Math.floor(beat) % 2 == 0 && fb < 0.9) ? 0.3 * (Math.sin(2 * Math.PI * 220 * i / fe) + 0.5 * Math.sin(4 * Math.PI * 220 * i / fe) + 0.25 * Math.sin(6 * Math.PI * 220 * i / fe)) * Math.min(1, Math.min(fb * 40, (0.9 - fb) * 40)) : 0;
                double env = Math.exp(-fb * 30) * 0.5;
                voixPure[i] = (float) v;
                pcmA[2 * i] = (short) ((v + (rm.nextDouble() * 2 - 1) * env) * 16000); pcmA[2 * i + 1] = (short) ((v + (rm.nextDouble() * 2 - 1) * env) * 16000);
            }
            Piste A = new Piste(pcmA, "Voix", "a"); A.bpm = 120; A.premierTemps = 0; A.tonaliteCamelot = 8; A.mineur = true;
            short[] vA = Mashup.separer(A, true, null, null, 0, 0);
            // dans les temps chantés : la voix est gardée ; dans les temps sans voix : la batterie (large) est retirée
            double eChant = 0, eTrouIn = 0, eTrouOut = 0, eChantIn = 0;
            for (int i = 0; i < na; i++) { double beat = i / tA, fb = beat - Math.floor(beat); if (beat < 1 || beat > 22) continue; boolean chant = Math.floor(beat) % 2 == 0 && fb > 0.1 && fb < 0.8; boolean trou = Math.floor(beat) % 2 == 1;
                double mid14 = (pcmA[2 * i] + pcmA[2 * i + 1]) / 2.0; if (chant) { eChant += vA[i] * (double) vA[i]; eChantIn += mid14 * mid14; } if (trou) { eTrouOut += vA[i] * (double) vA[i]; eTrouIn += mid14 * mid14; } }
            double garde = 10 * Math.log10(eChant / eChantIn), rejet = 10 * Math.log10(eTrouOut / eTrouIn);
            // étirement : 120 → 128 BPM (plus court), transposé de −5 demi-tons ; la hauteur et le tempo suivent
            float[] et = Mashup.etirer(Arrays.copyOf(vA, na), 120 / 128.0, -5);
            float[] et0 = Arrays.copyOfRange(et, (int) (fe * 128 / 60.0 * 0) + 2000, et.length - 2000);
            double h14 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(et0, fe);
            float[] ref14 = new float[fe]; for (int i = 0; i < fe; i++) ref14[i] = (float) Math.sin(2 * Math.PI * 220 * Math.pow(2, -5 / 12.0) * i / fe);
            double href = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(ref14, fe);
            Tempo.Resultat te14 = Tempo.analyser(et, fe);
            boolean etireOk = Math.abs(et.length - na * 120 / 128.0) < 10 && Math.abs(h14 - href) < 4 && (Math.abs(te14.bpm - 128) < 2 || Math.abs(te14.bpm - 64) < 1 || Math.abs(te14.bpm - 256) < 4);
            // instru : grosse caisse au centre (gardée) + nappe large ; mashup complet
            int nb14 = fe * 10; short[] pcmB = new short[2 * nb14]; double tB = fe * 60 / 128.0;
            for (int i = 0; i < nb14; i++) { double fb = i / tB - Math.floor(i / tB); double k14 = Math.sin(2 * Math.PI * 55 * fb * tB / fe) * Math.exp(-fb * 8) * 0.5;
                pcmB[2 * i] = (short) ((k14 + (rm.nextDouble() * 2 - 1) * 0.05) * 16000); pcmB[2 * i + 1] = (short) ((k14 + (rm.nextDouble() * 2 - 1) * 0.05) * 16000); }
            Piste B = new Piste(pcmB, "Instru", "b"); B.bpm = 128; B.premierTemps = 0; B.tonaliteCamelot = 9; B.mineur = true;
            short[] instB = new short[pcmB.length]; Mashup.separer(B, false, instB, null, 0, 0);
            double eK0 = 0, eK1 = 0; for (int i = 0; i < nb14; i += 3) { eK0 += pcmB[2 * i] * (double) pcmB[2 * i]; eK1 += instB[2 * i] * (double) instB[2 * i]; }
            Mashup.Resultat mr = Mashup.creer(A, B, null);
            float[] mo14 = mr.piste.mono(); double hm14 = fr.piika.pupdj.coeur.voix.Psola.hauteurMediane(Arrays.copyOfRange(mo14, fe, fe * 9), fe);
            verifier(garde > -3 && rejet < garde - 12 && eK1 / eK0 > 0.85, String.format("mashup : voix au centre gardée (%.1f dB), batterie large retirée (%.1f dB), grosse caisse de l'instru gardée (%.0f %%)", garde, rejet, 100 * eK1 / eK0));
            verifier(etireOk, String.format("mashup : voix étirée 120 → 128 BPM sans changer de hauteur puis transposée −5 (%.1f Hz pour %.1f attendus, tempo lu %.1f)", h14, href, te14.bpm));
            verifier(mr.demiTons == -5 && mr.piste.trames == nb14 && mr.piste.bpm == 128 && Math.abs(hm14 - href) < 5, "mashup : voix de 8A posée sur l'instru en 9A (" + mr.remarque + ")");
        }
        System.out.println(echecs == 0 ? "TOUS LES TESTS PASSENT" : echecs + " ÉCHEC(S)");
        System.exit(echecs == 0 ? 0 : 1);
    }
    static byte[] concat(byte[] a, byte[] b) { byte[] c = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, c, a.length, b.length); return c; }
}
