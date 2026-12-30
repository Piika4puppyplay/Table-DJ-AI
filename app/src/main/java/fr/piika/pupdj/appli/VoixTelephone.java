package fr.piika.pupdj.appli;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import fr.piika.pupdj.coeur.voix.Wav;
import java.io.File;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Les voix fournies : la synthèse vocale du téléphone lit tes paroles (en français si la
 * voix est installée), puis la table les fait chanter. Hors ligne quand le moteur de voix
 * du téléphone le permet (l'appli, elle, n'a aucun accès à Internet).
 */
public final class VoixTelephone {
    private VoixTelephone() { }

    /** Lit le texte dans un fichier, puis rend la voix (stéréo 44,1 kHz) ou null + raison. */
    public static void lire(Context c, String texte, float hauteur, Consumer<short[]> fini, Consumer<String> erreur) {
        final TextToSpeech[] t = new TextToSpeech[1];
        t[0] = new TextToSpeech(c.getApplicationContext(), etat -> {
            if (etat != TextToSpeech.SUCCESS) { erreur.accept("Aucune voix de synthèse sur ce téléphone."); return; }
            TextToSpeech tts = t[0];
            int l = tts.setLanguage(Locale.FRENCH);
            if (l == TextToSpeech.LANG_MISSING_DATA || l == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.getDefault());
            tts.setPitch(hauteur); tts.setSpeechRate(0.9f);
            File f = new File(c.getCacheDir(), "voix-paroles.wav");
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) {
                    try { fini.accept(Wav.lire(Moteur.lire(f))); } catch (Exception e) { erreur.accept("Voix illisible : " + e.getMessage()); }
                    finally { f.delete(); tts.shutdown(); }
                }
                @Override public void onError(String id) { erreur.accept("La synthèse vocale a échoué."); tts.shutdown(); }
            });
            Bundle p = new Bundle();
            if (tts.synthesizeToFile(texte, p, f, "paroles") != TextToSpeech.SUCCESS) { erreur.accept("La synthèse vocale a refusé le texte."); tts.shutdown(); }
        });
    }
}
