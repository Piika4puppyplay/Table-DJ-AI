package fr.piika.pupdj.coeur.compo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Les sons choisis dans tes assets pour un morceau (de préférence du même style). null = son fabriqué par l'IA. */
public final class Kit {
    public float[] kick, caisse, charley, melodie; public double hauteurMelodie;
    public final List<Asset> boucles = new ArrayList<>();
    public final List<String> utilises = new ArrayList<>();

    public static Kit choisir(List<Asset> assets, Style s, double bpm, Random h) {
        Kit k = new Kit();
        if (assets == null || assets.isEmpty()) return k;
        Asset a;
        if ((a = un(assets, Asset.Type.KICK, s, h)) != null) { k.kick = a.son; k.utilises.add(a.nom); }
        if ((a = un(assets, Asset.Type.CAISSE, s, h)) != null) { k.caisse = a.son; k.utilises.add(a.nom); }
        if ((a = un(assets, Asset.Type.CHARLEY, s, h)) != null) { k.charley = a.son; k.utilises.add(a.nom); }
        List<Asset> mel = new ArrayList<>();
        for (Asset x : assets) if (x.type == Asset.Type.MELODIE && x.hauteurHz > 0 && x.secondes() < 4) mel.add(x);
        if (!mel.isEmpty()) { a = mel.get(h.nextInt(mel.size())); k.melodie = a.son; k.hauteurMelodie = a.hauteurHz; k.utilises.add(a.nom); }
        // boucles calables : tempo à ±8 % (ou à la moitié / au double)
        for (Asset x : assets) if (x.type == Asset.Type.BOUCLE && x.bpm > 0) {
            double r = bpm / x.bpm; if (r > 1.5) r /= 2; else if (r < 0.67) r *= 2;
            if (Math.abs(r - 1) < 0.08) k.boucles.add(x);
        }
        while (k.boucles.size() > 2) k.boucles.remove(h.nextInt(k.boucles.size()));
        for (Asset b : k.boucles) k.utilises.add(b.nom);
        return k;
    }

    private static Asset un(List<Asset> l, Asset.Type t, Style s, Random h) {
        List<Asset> meme = new ArrayList<>(), autres = new ArrayList<>();
        for (Asset a : l) if (a.type == t && a.son.length > 0) (a.style == s ? meme : autres).add(a);
        List<Asset> c = meme.isEmpty() ? autres : meme;
        return c.isEmpty() ? null : c.get(h.nextInt(c.size()));
    }
}
