package fr.piika.pupdj.appli;

import android.view.View;

/** Une page de l'appli (un onglet). Chaque page est un module à part. */
public interface Page {
    View vue();
    /** Appelée ~25 fois par seconde quand la page est visible. */
    default void rafraichir() { }
}
