package fr.piika.pupdj.appli;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import fr.piika.pupdj.coeur.lumiere.ReglagesLumiere;
import fr.piika.pupdj.coeur.lumiere.Spectacle;

/**
 * Les lumières du téléphone et du matériel : torche, écran (discothèque),
 * écran vidéo en plus, boîtier DMX (projecteur RGB, fumée). Le chef lumière
 * (Spectacle, dans le cœur) décide ; ici on ne fait qu'appliquer.
 * Tout est éteint par défaut ; le fil ne tourne vite que si une lumière est allumée.
 */
public final class Lumieres {
    public final ReglagesLumiere reglages = new ReglagesLumiere();
    public final Spectacle spectacle = new Spectacle();
    private final Moteur m; private final Context ctx;
    private final CameraManager cam; private String idTorche; private boolean torcheAllumee;
    final BoitierDmx dmx;
    /** Le plein écran discothèque ou l'écran vidéo sont visibles (ils lisent la scène). */
    public volatile int spectateurs;
    private long dernierDmx, derniereRecherche;

    Lumieres(Moteur m, Context c) {
        this.m = m; ctx = c.getApplicationContext();
        cam = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        try { if (cam != null) for (String id : cam.getCameraIdList()) { Boolean f = cam.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE); if (Boolean.TRUE.equals(f)) { idTorche = id; break; } } }
        catch (Exception e) { idTorche = null; }
        dmx = new BoitierDmx(ctx);
        lire();
        Thread t = new Thread(this::boucle, "lumieres"); t.setDaemon(true); t.start();
    }

    public boolean torcheDispo() { return idTorche != null; }
    public boolean dmxBranche() { return dmx.branche(); }
    public String etatDmx() { return dmx.etat(); }
    public void chercherMateriel() { dmx.chercher(); spectacle.materiel = dmx.branche(); }

    private SharedPreferences pr() { return ctx.getSharedPreferences("lumieres", Context.MODE_PRIVATE); }
    private void lire() {
        var p = pr(); var r = reglages;
        r.torche = p.getBoolean("torche", false); r.ecran = p.getBoolean("ecran", false); r.rgb = p.getBoolean("rgb", false);
        r.strobo = p.getBoolean("strobo", false); r.iaGere = p.getBoolean("ia", true); r.fumee = p.getBoolean("fumee", false);
        r.intensite = p.getFloat("intensite", 0.8f); r.stroboMax = p.getFloat("stroboMax", 3);
        // 1.8 proposait 6 par défaut : on revient au seuil sûr de 3 tant que l'avertissement n'a pas été accepté
        if (!p.getBoolean("stroboAccepte", false) && r.stroboMax > ReglagesLumiere.STROBO_SUR) r.stroboMax = ReglagesLumiere.STROBO_SUR;
        r.adresseRgb = p.getInt("adrRgb", 1); r.adresseFumee = p.getInt("adrFumee", 10);
    }
    public void accepterStroboRapide() { pr().edit().putBoolean("stroboAccepte", true).apply(); }
    public void sauver() {
        var r = reglages;
        pr().edit().putBoolean("torche", r.torche).putBoolean("ecran", r.ecran).putBoolean("rgb", r.rgb).putBoolean("strobo", r.strobo)
                .putBoolean("ia", r.iaGere).putBoolean("fumee", r.fumee).putFloat("intensite", (float) r.intensite).putFloat("stroboMax", (float) r.stroboMax)
                .putInt("adrRgb", r.adresseRgb).putInt("adrFumee", r.adresseFumee).apply();
    }

    private void boucle() {
        long avant = System.nanoTime();
        while (true) {
            boolean utile = reglages.quelqueChose() || spectateurs > 0;
            fr.piika.pupdj.appli.vues.Fete.ecranActif = reglages.ecran;
            try { Thread.sleep(utile ? 10 : 250); } catch (InterruptedException e) { return; }
            long now = System.nanoTime(); double dt = (now - avant) / 1e9; avant = now;
            try {
                if (now / 1_000_000 - derniereRecherche > 3000 && (reglages.rgb || reglages.fumee)) { derniereRecherche = now / 1_000_000; chercherMateriel(); }
                if (!utile) { torche(false); continue; }
                var t = m.table;
                Spectacle.Scene s = spectacle.avancer(dt, t.oreille, t.horloge, t.bpmGeneral(), m.pilote.actif && !m.pilote.enPause,
                        t.enchaineur.demarre() ? t.enchaineur.progression() : -1, reglages);
                torche(s.torche && reglages.torche);
                fr.piika.pupdj.appli.vues.Fete.couleurScene = android.graphics.Color.rgb(s.r, s.g, s.b);
                fr.piika.pupdj.appli.vues.Fete.flash = s.flash;
                if (dmx.branche() && now / 1_000_000 - dernierDmx >= 33) { dernierDmx = now / 1_000_000; dmx.envoyer(s.dmx); }
            } catch (Throwable e) { m.journal.attention("Lumières", String.valueOf(e)); try { Thread.sleep(2000); } catch (InterruptedException x) { return; } }
        }
    }

    private void torche(boolean on) {
        if (on == torcheAllumee || idTorche == null || cam == null) return;
        try { cam.setTorchMode(idTorche, on); torcheAllumee = on; } catch (Exception e) { torcheAllumee = on; /* caméra occupée : on réessaiera */ }
    }
}
