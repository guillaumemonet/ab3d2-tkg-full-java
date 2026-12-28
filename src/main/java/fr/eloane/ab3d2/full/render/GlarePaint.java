package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.ShadeTable;
import fr.eloane.ab3d2.full.level.SpriteSheet;

/**
 * Les pixels d'un MIROITEMENT : la lueur qui teinte ce qu'elle couvre sans le cacher.
 *
 * <p>Le parcours est celui de {@link BitmapPaint}. Mais la couleur vient de la table d'ombrage des
 * TEXTURES, a deux entrees : la teinte et l'octet DEJA POSE. Voila pourquoi une lueur colore le
 * decor au lieu de le remplacer.
 *
 * <p>La teinte zero reste transparente : une lueur a une forme.
 */
public final class GlarePaint {

    /** De combien la table recule : la rangee de la teinte zero, qui ne sert jamais. */
    private static final int BACK = 512;

    private final Screen screen;
    private int offSheet;
    private int offStrip;

    public GlarePaint(Screen screen) {
        this.screen = screen;
    }

    /** Combien de lectures sont sorties du fichier de pixels de la feuille. */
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
     * Pose les pixels d'un miroitement deja place.
     *
     * @param p      ce que {@link Glare} a decide
     * @param sheet  la feuille de sprites, dont seuls les PIXELS servent — pas la palette
     * @param shades la table d'ombrage des textures, celle du niveau
     */
    public void paint(Glare.Placed p, SpriteSheet sheet, ShadeTable shades) {
        byte[] pixels = screen.pixels();
        int stripAt = 0;                               // la bande, en seize-seize
        long rowStep = BitmapPaint.rowAccumulator(p.texStep());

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

            long row = BitmapPaint.rowAccumulator(p.texStart());
            for (int r = 0; r < p.rows(); r++) {
                int texel = sheet.texel(format, at, (int) (row >>> 32) & 0xFFFF);
                if (texel < 0) {
                    offSheet++;
                } else if (texel != 0) {
                    // Une teinte vaut au plus trente-et-un : l'index tient toujours dans la table.
                    int below = pixels[to] & 0xFF;
                    pixels[to] = (byte) shades.colour(((texel << 9) | below) - BACK);
                }
                to += Screen.WIDTH;
                row += rowStep;
            }
        }
    }
}
