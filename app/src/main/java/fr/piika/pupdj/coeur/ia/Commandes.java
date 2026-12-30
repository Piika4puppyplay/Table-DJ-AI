package fr.piika.pupdj.coeur.ia;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Parler à l'IA DJ avec des mots, sans LLM : un petit interprète de commandes en français,
 * hors ligne et immédiat. « monte l'énergie », « calme le jeu », « fais un break »,
 * « plus vite », « ralentis de 2 », « passe au suivant », « 4 platines », « pause »,
 * « lumières », « strobo », « pourquoi ce morceau ? »… Il comprend des façons de dire
 * proches, ignore les accents et les fautes de frappe courantes.
 */
public final class Commandes {
    public enum Action { ENERGIE_PLUS, ENERGIE_MOINS, BREAK, TEMPO_PLUS, TEMPO_MOINS, SUIVANT, PAUSE, REPRENDRE, LANCER_SET, ARRETER_SET,
        MODE_LIBRE, MODE_AB, MODE_ABCD, STYLE_NORMAL, STYLE_AGRESSIF, STYLE_SUPERPOSITION, STYLE_IA,
        LUMIERES_ON, LUMIERES_OFF, STROBO_ON, STROBO_OFF, POURQUOI, AIDE, BOUCLE, SORTIR_BOUCLE, ROULEAU, RAPPEL, INCONNU }

    public static final class Ordre {
        public final Action action; public final double valeur;
        Ordre(Action a, double v) { action = a; valeur = v; }
    }

    private Commandes() {}

    public static String normaliser(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return " " + n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/+ ]", " ").replaceAll("\\s+", " ").trim() + " ";
    }

    private static boolean a(String t, String... mots) { for (String m : mots) if (t.contains(m)) return true; return false; }

    /** Comprend une phrase. Nombre éventuel (« de 3 ») dans valeur, sinon 0. */
    public static Ordre comprendre(String phrase) {
        String t = normaliser(phrase);
        double nb = 0; java.util.regex.Matcher m = java.util.regex.Pattern.compile(" (\\d{1,2}) ").matcher(t); if (m.find()) nb = Integer.parseInt(m.group(1));
        boolean non = a(t, " coupe ", " eteins ", " eteint ", " sans ", " arrete le strobo ", " stop strobo ", " desactive ", " off ");
        if (a(t, "pourquoi", "explique")) return new Ordre(Action.POURQUOI, 0);
        if (a(t, " aide ", "que sais tu", "tu sais faire", "commandes")) return new Ordre(Action.AIDE, 0);
        if (a(t, "rappel", "rewind", "rembobine", "pull up", "reload")) return new Ordre(Action.RAPPEL, 0);
        if (a(t, "rouleau", "loop roll", "roll")) return new Ordre(Action.ROULEAU, 0);
        if (a(t, "boucle", " loop ")) return new Ordre(non || a(t, "sors", "sort ", "lache", "relache", "stop", "fini", "enleve") ? Action.SORTIR_BOUCLE : Action.BOUCLE, nb > 0 ? nb : 4);
        if (a(t, "strobo")) return new Ordre(non ? Action.STROBO_OFF : Action.STROBO_ON, 0);
        if (a(t, "lumiere", " lights ", " rgb ", "disco")) return new Ordre(non ? Action.LUMIERES_OFF : Action.LUMIERES_ON, 0);
        if (a(t, " abcd ", " a b c d ", "4 platines", "quatre platines", "toutes les platines")) return new Ordre(Action.MODE_ABCD, 0);
        if (a(t, " a/b ", " ab ", " a b ", "deux platines", "2 platines")) return new Ordre(Action.MODE_AB, 0);
        if (a(t, " libre ")) return new Ordre(Action.MODE_LIBRE, 0);
        if (a(t, "agressi", "brutal", "coupe nette")) return new Ordre(Action.STYLE_AGRESSIF, 0);
        if (a(t, "superpos", "ensemble", "mashup", "melange")) return new Ordre(Action.STYLE_SUPERPOSITION, 0);
        if (a(t, " style normal", "enchainement normal", "fondu normal")) return new Ordre(Action.STYLE_NORMAL, 0);
        if (a(t, "choisis le style", "style ia", "tu choisis")) return new Ordre(Action.STYLE_IA, 0);
        if (a(t, " break ", "coupure", " cut ")) return new Ordre(Action.BREAK, 0);
        if (a(t, "suivant", "change de morceau", "morceau d apres", "next", "enchaine", "autre morceau", "zappe")) return new Ordre(Action.SUIVANT, 0);
        if (a(t, "arrete le set", "stop le set", "arrete tout", "j ai la main", "je reprends la main")) return new Ordre(Action.ARRETER_SET, 0);
        if (a(t, "reprend", " play ", "relance le mix", "continue")) return new Ordre(Action.REPRENDRE, 0);
        if (a(t, " pause ")) return new Ordre(Action.PAUSE, 0);
        if (a(t, "lance le set", "lire tout", "joue tout", "mixe pour moi", "a toi de jouer", "lance l ia")) return new Ordre(Action.LANCER_SET, 0);
        if (a(t, "plus vite", "accelere", "accelerer", "monte le tempo", "plus rapide", " bpm + ", "augmente le tempo")) return new Ordre(Action.TEMPO_PLUS, nb > 0 ? nb : 2);
        if (a(t, "ralenti", "moins vite", "baisse le tempo", "plus lent", "descend le tempo")) return new Ordre(Action.TEMPO_MOINS, nb > 0 ? nb : 2);
        if (a(t, "monte", "energie", "plus fort", "envoie", "lache", "fais peter", "fait peter", "plus de patate", "hard", "defonce", "plus dur", "boost"))
            return new Ordre(a(t, "moins d energie", "baisse l energie", "descend") ? Action.ENERGIE_MOINS : Action.ENERGIE_PLUS, 0);
        if (a(t, "calme", "doucement", "tranquille", "chill", "redescend", "moins fort", "plus doux", " pose ")) return new Ordre(Action.ENERGIE_MOINS, 0);
        return new Ordre(Action.INCONNU, 0);
    }

    public static final String AIDE_TEXTE = "Je comprends : « monte l'énergie », « calme le jeu », « fais un break », « plus vite » / « ralentis de 2 », « passe au suivant », « pause » / « reprends », « lance le set » / « arrête le set », « A/B », « 4 platines », « libre », « agressif », « superposition », « tu choisis le style », « lumières » / « coupe les lumières », « strobo » / « coupe le strobo », « boucle de 8 » / « sors de la boucle », « rouleau », « rappel », « pourquoi ce morceau ? ».";
}
