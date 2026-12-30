package fr.piika.pupdj.appli.vues;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Sépare « je règle ce bouton » de « je fais défiler la page ».
 * Au toucher, rien ne change. Le réglage ne commence que si le doigt part
 * dans l'axe du réglage (sur le côté pour un bouton rotatif ou un fader
 * horizontal, en haut/bas pour un fader vertical). Un doigt qui part dans
 * l'autre axe est rendu à la page, qui défile, et la valeur ne bouge pas.
 * Double appui rapide = valeur par défaut.
 */
public final class Geste {
    public interface Cible {
        /** Le réglage commence (on peut mémoriser la valeur de départ). */
        void debut();
        /** Déplacement depuis le début du réglage, en pixels, dans l'axe choisi. */
        void deplacement(float dx, float dy);
        /** Double appui : revenir à la valeur par défaut. */
        void parDefaut();
        /** Le doigt est-il posé sur la poignée ? Sur la poignée, on la tient tout de suite (utile pour les faders verticaux, que la page défilante volerait sinon). */
        default boolean surPoignee(float x, float y) { return false; }
    }

    private final View v; private final Cible cible; private final boolean axeVertical;
    private final int seuil; private float x0, y0; private int etat; // 0 attente, 1 réglage, 2 rendu à la page
    private long dernierAppui; private boolean tenu;

    public Geste(View v, boolean axeVertical, Cible cible) {
        this.v = v; this.axeVertical = axeVertical; this.cible = cible;
        seuil = ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
    }

    public boolean reglageEnCours() { return etat == 1; }

    public boolean toucher(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX(); y0 = e.getY(); etat = 0; tenu = cible.surPoignee(x0, y0);
                if (tenu) v.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - x0, dy = e.getY() - y0;
                if (etat == 0) {
                    float dans = axeVertical ? Math.abs(dy) : Math.abs(dx), hors = axeVertical ? Math.abs(dx) : Math.abs(dy);
                    if (!tenu && hors > seuil && hors > dans) { etat = 2; v.getParent().requestDisallowInterceptTouchEvent(false); return false; }
                    if (dans > seuil && dans >= hors) {
                        etat = 1; v.getParent().requestDisallowInterceptTouchEvent(true);
                        x0 = e.getX(); y0 = e.getY(); cible.debut(); v.setPressed(true);
                    }
                    return true;
                }
                if (etat == 1) { cible.deplacement(e.getX() - x0, e.getY() - y0); return true; }
                return false;
            }
            case MotionEvent.ACTION_UP: {
                if (etat == 0) {
                    long t = e.getEventTime();
                    if (t - dernierAppui < ViewConfiguration.getDoubleTapTimeout()) { cible.parDefaut(); dernierAppui = 0; }
                    else dernierAppui = t;
                }
                fin(); return true;
            }
            case MotionEvent.ACTION_CANCEL: fin(); return true;
        }
        return false;
    }

    private void fin() { etat = 0; tenu = false; v.setPressed(false); v.getParent().requestDisallowInterceptTouchEvent(false); }
}
