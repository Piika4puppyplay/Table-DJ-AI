package fr.piika.pupdj.appli.vues;

/**
 * La fête à l'écran quand l'IA mixe : les boutons allumés pulsent sur le temps
 * et la lueur du fond change de couleur. Seulement avec le thème avancé ET les
 * animations ; sinon rien ne bouge (aucun coût).
 */
public final class Fete {
    private Fete() { }
    private static volatile boolean active; private static volatile double phase; private static volatile long tempsPhase;

    /** Appelée ~25 fois par seconde par l'écran principal. phaseTemps : 0..1 dans le temps courant (NaN si pas de tempo). */
    public static void maj(boolean iaJoue, double phaseTemps) {
        active = iaJoue && Theme.avance() && Theme.animations();
        if (!Double.isNaN(phaseTemps)) { phase = phaseTemps; tempsPhase = android.os.SystemClock.uptimeMillis(); }
    }
    public static boolean active() { return active; }
    /** « Écran qui clignote » (réglage lumières) : la lueur du fond prend la couleur du chef lumière et flashe avec le strobo. */
    public static volatile boolean ecranActif, flash; public static volatile int couleurScene;
    /** 1 juste sur le temps, puis descend vers 0 avant le temps suivant. */
    public static float battement() {
        if (!active) return 0;
        double p = phase + (android.os.SystemClock.uptimeMillis() - tempsPhase) / 500.0; // estimation entre deux mises à jour
        p -= Math.floor(p);
        return (float) Math.pow(1 - p, 3);
    }
    /** Teinte qui tourne lentement (0..1), pour la lueur du fond. */
    public static float teinte() { return (android.os.SystemClock.uptimeMillis() % 16000) / 16000f; }
}
