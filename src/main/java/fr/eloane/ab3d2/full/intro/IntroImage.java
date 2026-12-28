package fr.eloane.ab3d2.full.intro;

import java.util.Arrays;

/**
 * L'image que l'ecran montre : les deux logos en haut, le sol en bas.
 *
 * <p>Le sol etait affiche en HAM8, un mode qui ne change qu'UNE composante par pixel fin : quatre
 * pixels fins — rouge, vert, bleu, bleu — pour un pixel du sol, soit deux de cette image. Le
 * premier des deux garde donc du voisin de gauche son bleu et la moitie de son vert. Cette frange
 * fait partie de l'image d'origine, et on la garde.
 */
final class IntroImage {

    static final int WIDTH = 320;
    static final int HEIGHT = 256;

    /** Le mode HAM8 ne porte que les six bits hauts de chaque composante. */
    static final int SIX_BITS = 0xFCFCFC;

    private static final int OPAQUE = 0xFF000000;

    private static final int LOGO_WIDTH = 160;
    private static final int LOGO_HEIGHT = 48;
    private static final int LOGO_TOP = 24;

    private static final int FLOOR_TOP = 124;
    /** L'ecran se ferme une ligne avant la fin du sol. */
    private static final int FLOOR_LINES = FloorView.HEIGHT - 1;

    private final IntroTables tables;
    private final int[] argb = new int[WIDTH * HEIGHT];

    IntroImage(IntroTables tables) {
        this.tables = tables;
        clear();
    }

    void clear() {
        Arrays.fill(argb, OPAQUE);
    }

    void compose(int[] floor, int team17, int ocean) {
        logo(tables.team17, 0, 0, team17);
        logo(tables.ocean, LOGO_WIDTH, 64, ocean);
        for (int y = 0; y < FLOOR_LINES; y++) {
            int before = 0;
            for (int x = 0; x < FloorView.WIDTH; x++) {
                int rgb = floor[y * FloorView.WIDTH + x];
                int green = (rgb & 0xFF00) + (before & 0xFF00) >> 1 & 0xFF00;
                int at = (FLOOR_TOP + y) * WIDTH + 2 * x;
                argb[at] = OPAQUE | rgb & 0xFF0000 | green | before & 0xFF;
                argb[at + 1] = OPAQUE | rgb;
                before = rgb;
            }
        }
    }

    private void logo(byte[] pixels, int left, int firstColour, int strength) {
        int[] colours = new int[64];
        for (int i = 0; i < colours.length; i++) {
            colours[i] = OPAQUE | fade(tables.logoPalette[firstColour + i], strength);
        }
        for (int y = 0; y < LOGO_HEIGHT; y++) {
            for (int x = 0; x < LOGO_WIDTH; x++) {
                argb[(LOGO_TOP + y) * WIDTH + left + x] = colours[pixels[y * LOGO_WIDTH + x]];
            }
        }
    }

    private static int fade(int rgb, int strength) {
        int r = (rgb >> 16 & 255) * strength / 255;
        int g = (rgb >> 8 & 255) * strength / 255;
        int b = (rgb & 255) * strength / 255;
        return r << 16 | g << 8 | b;
    }

    int[] argb() {
        return argb;
    }
}
