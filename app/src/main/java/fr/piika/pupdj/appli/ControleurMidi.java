package fr.piika.pupdj.appli;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.midi.*;
import android.os.Handler;
import android.os.Looper;
import fr.piika.pupdj.coeur.langue.L;
import fr.piika.pupdj.coeur.platine.Platine;
import java.util.*;

/**
 * Contrôleur DJ USB (ou Bluetooth) en MIDI : de vrais boutons et potards pour la table.
 * Chaque fonction s'apprend : on touche la fonction dans les Réglages, puis on bouge le
 * bouton du contrôleur. Sans contrôleur branché, tout est grisé.
 * Pas encore essayé avec du vrai matériel.
 */
public final class ControleurMidi {
    public enum Fonction {
        CROSSFADER("Crossfader", true), VOLUME_1("Volume platine 1", true), VOLUME_2("Volume platine 2", true), VOLUME_3("Volume platine 3", true), VOLUME_4("Volume platine 4", true),
        LECTURE_1("Lecture / pause platine 1", false), LECTURE_2("Lecture / pause platine 2", false), LECTURE_3("Lecture / pause platine 3", false), LECTURE_4("Lecture / pause platine 4", false),
        ENCHAINER("Passer au suivant (IA)", false), PAUSE_IA("Pause du mix de l'IA", false), SET_IA("Lire tout avec l'IA", false),
        PAD_1("Pad 1", false), PAD_2("Pad 2", false), PAD_3("Pad 3", false), PAD_4("Pad 4", false), PAD_5("Pad 5", false), PAD_6("Pad 6", false), PAD_7("Pad 7", false), PAD_8("Pad 8", false);
        public final String nom; public final boolean continu;
        Fonction(String n, boolean c) { nom = n; continu = c; }
    }

    private final Moteur m; private final Context ctx; private final MidiManager mm; private final Handler h = new Handler(Looper.getMainLooper());
    private final Map<String, Fonction> carte = new HashMap<>();
    private final List<MidiDevice> ouverts = new ArrayList<>(); private final List<MidiOutputPort> ports = new ArrayList<>();
    public volatile String nomControleur;
    /** Fonction en attente d'apprentissage (le prochain bouton bougé lui est attribué). */
    public volatile Fonction apprendre; public volatile Runnable apresApprentissage;
    /** Appelé (fil de l'écran) quand un contrôleur arrive ou part, pour dégriser ou griser. */
    public volatile Runnable surChangement;

    ControleurMidi(Moteur m, Context c) {
        this.m = m; ctx = c.getApplicationContext();
        mm = ctx.getPackageManager().hasSystemFeature("android.software.midi") ? (MidiManager) ctx.getSystemService(Context.MIDI_SERVICE) : null;
        lire();
        if (mm != null) {
            for (MidiDeviceInfo i : mm.getDevices()) ouvrir(i);
            mm.registerDeviceCallback(new MidiManager.DeviceCallback() {
                @Override public void onDeviceAdded(MidiDeviceInfo i) { ouvrir(i); }
                @Override public void onDeviceRemoved(MidiDeviceInfo i) { fermerTout(); for (MidiDeviceInfo j : mm.getDevices()) ouvrir(j); Runnable r = surChangement; if (r != null) h.post(r); }
            }, h);
        }
    }

    public boolean disponible() { return mm != null; }
    public boolean branche() { return nomControleur != null; }
    public String touche(Fonction f) { for (Map.Entry<String, Fonction> e : carte.entrySet()) if (e.getValue() == f) return e.getKey(); return null; }
    public void oublier(Fonction f) { carte.values().removeIf(x -> x == f); sauver(); }

    private void ouvrir(MidiDeviceInfo info) {
        if (info.getOutputPortCount() == 0) return;
        mm.openDevice(info, dev -> {
            if (dev == null) return;
            MidiOutputPort p = dev.openOutputPort(0);
            if (p == null) { try { dev.close(); } catch (Exception ignore) { } return; }
            p.connect(new MidiReceiver() { @Override public void onSend(byte[] msg, int off, int n, long t) { recevoir(msg, off, n); } });
            synchronized (this) { ouverts.add(dev); ports.add(p); }
            android.os.Bundle pr = info.getProperties();
            nomControleur = pr.getString(MidiDeviceInfo.PROPERTY_NAME, L.t("Contrôleur MIDI"));
            m.journal.info(L.t("Contrôleur MIDI"), L.t("Branché :") + " " + nomControleur);
            Runnable r = surChangement; if (r != null) h.post(r);
        }, h);
    }

    private synchronized void fermerTout() {
        for (MidiOutputPort p : ports) try { p.close(); } catch (Exception ignore) { }
        for (MidiDevice d : ouverts) try { d.close(); } catch (Exception ignore) { }
        ports.clear(); ouverts.clear(); nomControleur = null;
    }

    private void recevoir(byte[] b, int off, int n) {
        for (int i = off; i < off + n; ) {
            int st = b[i] & 0xFF; if (st < 0x80) { i++; continue; }
            int type = st & 0xF0, canal = st & 0x0F;
            if ((type == 0x90 || type == 0x80 || type == 0xB0) && i + 2 < off + n) {
                int num = b[i + 1] & 0x7F, val = b[i + 2] & 0x7F; i += 3;
                boolean note = type != 0xB0; boolean appui = type == 0x90 && val > 0;
                String cle = (note ? "n" : "c") + canal + ":" + num;
                Fonction a = apprendre;
                if (a != null && (appui || !note)) {
                    carte.values().removeIf(x -> x == a); carte.put(cle, a); apprendre = null; sauver();
                    Runnable r = apresApprentissage; if (r != null) h.post(r);
                    continue;
                }
                Fonction f = carte.get(cle); if (f == null) continue;
                if (f.continu) { if (!note) continu(f, val / 127.0); }
                else if (appui || (!note && val > 63)) h.post(() -> action(f));
            } else i++;
        }
    }

    private void continu(Fonction f, double v) {
        var t = m.table;
        switch (f) {
            case CROSSFADER: t.crossfader = v * 2 - 1; break;
            case VOLUME_1: t.platines[0].volume = v; break; case VOLUME_2: t.platines[1].volume = v; break;
            case VOLUME_3: t.platines[2].volume = v; break; case VOLUME_4: t.platines[3].volume = v; break;
            default:
        }
    }

    private void action(Fonction f) {
        var t = m.table;
        switch (f) {
            case LECTURE_1: case LECTURE_2: case LECTURE_3: case LECTURE_4: {
                Platine p = t.platines[f.ordinal() - Fonction.LECTURE_1.ordinal()]; if (p.piste != null) p.lecture = !p.lecture; break; }
            case ENCHAINER: if (m.pilote.actif) m.pilote.passerAuSuivant(); break;
            case PAUSE_IA: if (m.pilote.actif) { if (m.pilote.enPause) m.pilote.reprendre(); else m.pilote.pause(); } break;
            case SET_IA: if (m.pilote.actif) m.pilote.arreter(); else m.pilote.demarrer(); break;
            default:
                if (f.ordinal() >= Fonction.PAD_1.ordinal()) t.launchpad.frapper(f.ordinal() - Fonction.PAD_1.ordinal());
        }
    }

    private SharedPreferences pr() { return ctx.getSharedPreferences("midi", Context.MODE_PRIVATE); }
    private void lire() {
        for (Map.Entry<String, ?> e : pr().getAll().entrySet()) {
            try { carte.put(e.getKey(), Fonction.valueOf(String.valueOf(e.getValue()))); } catch (RuntimeException ignore) { }
        }
    }
    private void sauver() { var e = pr().edit().clear(); for (Map.Entry<String, Fonction> x : carte.entrySet()) e.putString(x.getKey(), x.getValue().name()); e.apply(); }
}
