package fr.piika.pupdj.appli;

import android.app.Activity;
import android.app.Presentation;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.view.Display;
import fr.piika.pupdj.appli.vues.VueLumiere;
import fr.piika.pupdj.coeur.platine.Platine;
import fr.piika.pupdj.coeur.lumiere.Spectacle;

/**
 * L'écran vidéo du festival : un deuxième écran (télé ou vidéoprojecteur en HDMI / USB-C,
 * ou écran sans fil) affiche les visuels qui suivent le mix pendant que le téléphone
 * reste la table. Sans deuxième écran, le bouton est grisé.
 */
public final class EcranFestival {
    private final Activity a; private final Moteur m; private final DisplayManager dm;
    private Presentation pres; public volatile boolean voulu;
    private final DisplayManager.DisplayListener ecoute = new DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) { majAffichage(); }
        public void onDisplayRemoved(int id) { majAffichage(); }
        public void onDisplayChanged(int id) { }
    };

    EcranFestival(Activity a, Moteur m) {
        this.a = a; this.m = m; dm = (DisplayManager) a.getSystemService(Activity.DISPLAY_SERVICE);
        if (dm != null) dm.registerDisplayListener(ecoute, null);
    }

    public Display ecran() {
        if (dm == null) return null;
        Display[] d = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        return d.length > 0 ? d[0] : null;
    }
    public boolean disponible() { return ecran() != null; }
    public boolean affiche() { return pres != null && pres.isShowing(); }

    public void basculer() { voulu = !voulu; majAffichage(); }

    void majAffichage() {
        Display d = voulu ? ecran() : null;
        if (pres != null && (d == null || pres.getDisplay().getDisplayId() != d.getDisplayId())) { pres.dismiss(); pres = null; m.lumieres.spectateurs--; }
        if (d != null && pres == null) {
            pres = new Presentation(a, d) {
                @Override protected void onCreate(Bundle b) {
                    super.onCreate(b);
                    setContentView(new VueLumiere(getContext(), source(m), true));
                }
            };
            try { pres.show(); m.lumieres.spectateurs++; } catch (RuntimeException e) { pres = null; m.journal.attention("Écran vidéo", String.valueOf(e)); }
        }
    }

    void fermer() { if (dm != null) dm.unregisterDisplayListener(ecoute); if (pres != null) { pres.dismiss(); pres = null; m.lumieres.spectateurs--; } }

    /** Ce que lisent les écrans-lumière. */
    public static VueLumiere.Source source(Moteur m) {
        return new VueLumiere.Source() {
            public Spectacle.Scene scene() { return m.lumieres.spectacle.scene; }
            public int coups() { return m.table.oreille.coups; }
            public String titre() { Platine p = m.table.meneuse(); return p == null || p.piste == null ? null : p.piste.titre; }
            public double bpm() { return m.table.bpmGeneral(); }
        };
    }
}
