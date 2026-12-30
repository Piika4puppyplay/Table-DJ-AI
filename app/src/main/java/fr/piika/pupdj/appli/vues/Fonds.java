package fr.piika.pupdj.appli.vues;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** Fonds de l'appli : panneaux de la table et fond à pattes (thème PUP MIX). */
public final class Fonds {
    private Fonds() { }

    /** Fond d'un panneau. Thème avancé : dégradé + contour néon + pointillé intérieur ; sinon un simple cadre. */
    public static Drawable panneau(Context c, int couleur) {
        if (!Theme.avance()) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(Neon.PANNEAU); g.setCornerRadius(Neon.dp(c, 10)); g.setStroke(Neon.dpi(c, 1), Neon.BORD);
            return g;
        }
        return new Panneau(c, couleur);
    }

    /** Fond général : nuit violette, lueur en haut, pattes discrètes. Uni en mode simple. */
    public static Drawable general(Context c) {
        if (!Theme.avance()) return new android.graphics.drawable.ColorDrawable(Neon.FOND);
        return new General(c);
    }

    private static final class Panneau extends Drawable {
        private final Paint fond = new Paint(Paint.ANTI_ALIAS_FLAG), bord, pointille;
        private final float rayon, d; private final RectF r = new RectF(); private final int couleur;
        Panneau(Context c, int couleur) {
            this.couleur = couleur; rayon = Neon.dp(c, 18); d = Neon.dp(c, 5);
            bord = Neon.trait(Neon.melange(Neon.BORD, couleur, 0.45f), Neon.dp(c, 1));
            pointille = Neon.trait(Neon.alpha(couleur, 0.28f), Neon.dp(c, 1));
            pointille.setStrokeCap(Paint.Cap.BUTT);
            pointille.setPathEffect(new DashPathEffect(new float[]{Neon.dp(c, 4), Neon.dp(c, 3)}, 0));
        }
        @Override protected void onBoundsChange(Rect b) {
            fond.setShader(new LinearGradient(0, b.top, 0, b.bottom, Neon.PANNEAU2, Neon.PANNEAU, Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); r.set(b); r.inset(1, 1);
            c.drawRoundRect(r, rayon, rayon, fond); c.drawRoundRect(r, rayon, rayon, bord);
            r.inset(d, d); c.drawRoundRect(r, rayon - d, rayon - d, pointille);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public boolean getPadding(Rect p) { int i = (int) (d * 2); p.set(i, i, i, i); return true; }
    }

    private static final class General extends Drawable {
        private final Paint fete = new Paint();
        private final Paint lueur = new Paint(), pattes = new Paint(Paint.ANTI_ALIAS_FLAG); private final float pas;
        private Bitmap motif;
        General(Context c) { pas = Neon.dp(c, 64); }
        @Override protected void onBoundsChange(Rect b) {
            lueur.setShader(new RadialGradient(b.centerX(), b.top, Math.max(1, b.width() * 0.9f), Neon.alpha(Neon.VIOLET, 0.30f), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            if (motif == null) {
                int t = Math.max(8, (int) pas); motif = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
                Canvas m = new Canvas(motif); Paint p = Neon.plein(Neon.alpha(Neon.VIOLET, 0.07f));
                Neon.patte(m, t * 0.28f, t * 0.3f, t * 0.26f, p);
                m.save(); m.rotate(-18, t * 0.75f, t * 0.76f); Neon.patte(m, t * 0.75f, t * 0.76f, t * 0.2f, p); m.restore();
                pattes.setShader(new BitmapShader(motif, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            }
        }
        @Override public void draw(Canvas c) {
            c.drawColor(Neon.FOND); Rect b = getBounds();
            c.drawRect(b, pattes); c.drawRect(b, lueur);
            if (Fete.ecranActif) {
                // Écran qui clignote : la couleur du chef lumière, flash blanc avec le stroboscope.
                int col = Fete.couleurScene | 0xFF000000;
                fete.setColor(0xFFFFFFFF); fete.setShader(new RadialGradient(b.centerX(), b.exactCenterY(), Math.max(1, b.width() * 0.9f), Neon.alpha(col, 0.55f), Neon.alpha(col, 0.12f), Shader.TileMode.CLAMP));
                c.drawRect(b, fete); fete.setShader(null);
                if (Fete.flash) { fete.setColor(0x99FFFFFF); c.drawRect(b, fete); }
                invalidateSelf();
            } else if (Fete.active()) {
                // Néons de fête : une lueur dont la couleur tourne et qui bat sur le temps.
                int col = Color.HSVToColor(new float[]{260 + 120 * (float) Math.sin(Fete.teinte() * 2 * Math.PI), 0.8f, 1f});
                fete.setColor(0xFFFFFFFF); fete.setShader(new RadialGradient(b.centerX(), b.bottom, Math.max(1, b.width() * 0.8f), Neon.alpha(col, 0.10f + 0.22f * Fete.battement()), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawRect(b, fete);
                invalidateSelf();
            }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
