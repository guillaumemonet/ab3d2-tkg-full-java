package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.SpriteSheet;

/**
 * Les pixels d'un sprite place par {@link Bitmap} : la boucle simple, le melange additif et
 * l'image eclairee. Le miroitement est dans {@link GlarePaint}.
 *
 * <p>Le sprite ne se deforme pas : chaque colonne de l'ecran prend une BANDE de la feuille. Une
 * bande dont la table donne zero est entierement transparente, et la colonne est sautee. La
 * teinte zero est aussi la transparence au niveau du texel : ce qui est dessous reste, c'est
 * pourquoi les sprites se dessinent apres le decor, du plus loin au plus proche.
 */
public final class BitmapPaint {

    private final Screen screen;
    private int offSheet;
    private int offStrip;

    public BitmapPaint(Screen screen) {
        this.screen = screen;
    }

    /** Combien de lectures sont sorties de la feuille ou de sa palette. */
    public int offSheet() {
        return offSheet;
    }

    /** Combien de bandes sont tombees hors de la table des bandes. */
    public int offStrip() {
        return offStrip;
    }

    /** Remet ces comptes a zero. */
    public void clearOffSheet() {
        offSheet = 0;
        offStrip = 0;
    }

    /**
     * L'accumulateur vertical : la ligne dans les bits 32 a 47, sa fraction sur les trente-deux
     * bits du dessous.
     *
     * <p>{@link Bitmap} range la partie entiere en bas et la fraction en haut. Le jeu additionne
     * la valeur ENTIERE a la fraction : la partie entiere y traine donc une seconde fois, tout en
     * bas, et finit par deborder dans la fraction. L'image en depend.
     */
    static long rowAccumulator(int texture) {
        return ((long) texture << 32) | (texture & 0xFFFFFFFFL);
    }

    /**
     * Pose les pixels d'un sprite deja place.
     *
     * @param p     ce que {@link Bitmap} a decide
     * @param sheet la feuille de sprites
     */
    public void paint(Bitmap.Placed p, SpriteSheet sheet) {
        byte[] pixels = screen.pixels();
        int stripAt = 0;                               // la bande, en seize-seize
        long rowStep = rowAccumulator(p.texStep());

        for (int column = 0; column < p.columns(); column++) {
            int strip = p.strip() + (stripAt >> 16);
            stripAt += p.stripStep();
            int to = screen.line(p.top()) + p.left() + column;

            int entry = sheet.strip(strip);
            if (sheet.beyond(strip)) {
                offStrip++;
            }
            if (entry == 0) {
                continue;                              // colonne transparente
            }
            int format = (byte) (entry >>> 24);
            int at = entry & 0xFFFFFF;

            long row = rowAccumulator(p.texStart());
            for (int r = 0; r < p.rows(); r++) {
                int texel = sheet.texel(format, at, (int) (row >>> 32) & 0xFFFF);
                if (texel < 0) {
                    offSheet++;
                } else if (texel != 0) {
                    int colour = sheet.colour(p.ramp(), texel);
                    if (colour < 0) {
                        offSheet++;
                    } else {
                        pixels[to] = (byte) colour;
                    }
                }
                to += Screen.WIDTH;
                row += rowStep;
            }
        }
    }

    /**
     * Pose les pixels d'un sprite qui se MELANGE a ce qui est dessous.
     *
     * <p>Deux differences avec {@link #paint} : la teinte zero ne se saute plus, le sprite couvre
     * donc TOUT son rectangle et les explosions eclaircissent le decor autour d'elles ; et
     * l'octet pose vient d'une table a deux entrees, la teinte et l'octet deja present. Un feu ne
     * s'assombrit pas avec la distance.
     *
     * @param p     ce que {@link Bitmap} a decide
     * @param sheet la feuille de sprites, dont la palette doit faire huit mille cent
     *              quatre-vingt-douze octets
     */
    public void paintAdditive(Bitmap.Placed p, SpriteSheet sheet) {
        byte[] pixels = screen.pixels();
        int stripAt = 0;                               // la bande, en seize-seize
        long rowStep = rowAccumulator(p.texStep());

        for (int column = 0; column < p.columns(); column++) {
            int strip = p.strip() + (stripAt >> 16);
            stripAt += p.stripStep();
            int to = screen.line(p.top()) + p.left() + column;

            int entry = sheet.strip(strip);
            if (sheet.beyond(strip)) {
                offStrip++;
            }
            if (entry == 0) {
                continue;                              // colonne transparente
            }
            int format = (byte) (entry >>> 24);
            int at = entry & 0xFFFFFF;

            long row = rowAccumulator(p.texStart());
            for (int r = 0; r < p.rows(); r++) {
                int texel = sheet.texel(format, at, (int) (row >>> 32) & 0xFFFF);
                if (texel < 0) {
                    offSheet++;
                } else {
                    int mixed = sheet.blend((texel << 8) | (pixels[to] & 0xFF));
                    if (mixed < 0) {
                        offSheet++;
                    } else {
                        pixels[to] = (byte) mixed;
                    }
                }
                to += Screen.WIDTH;
                row += rowStep;
            }
        }
    }

    /**
     * Pose les pixels d'un sprite ECLAIRE.
     *
     * <p>Sa feuille porte un octet PLEIN par ligne, sans format ni bandes partagees, et sa
     * couleur vient de la palette que {@link LitPalette} a construite pour CE sprite-la. La
     * teinte zero reste la transparence.
     *
     * @param p     ce que {@link Bitmap} a decide
     * @param sheet la feuille de sprites
     * @param pals  la palette construite pour ce sprite
     */
    public void paintLit(Bitmap.Placed p, SpriteSheet sheet, LitPalette pals) {
        byte[] pixels = screen.pixels();
        int stripAt = 0;                               // la bande, en seize-seize
        long rowStep = rowAccumulator(p.texStep());

        for (int column = 0; column < p.columns(); column++) {
            int strip = p.strip() + (stripAt >> 16);
            stripAt += p.stripStep();
            int to = screen.line(p.top()) + p.left() + column;

            int entry = sheet.strip(strip);
            if (sheet.beyond(strip)) {
                offStrip++;
            }
            if (entry == 0) {
                continue;                              // colonne transparente
            }
            long row = rowAccumulator(p.texStart());
            for (int r = 0; r < p.rows(); r++) {
                // La ligne est SIGNEE : une ligne negative lit AVANT la bande.
                int texel = sheet.litTexel(entry, (short) (row >>> 32));
                if (texel < 0) {
                    offSheet++;
                } else if (texel != 0) {
                    pixels[to] = (byte) pals.at(texel);
                }
                to += Screen.WIDTH;
                row += rowStep;
            }
        }
    }
}
