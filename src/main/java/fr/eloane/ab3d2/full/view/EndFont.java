package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.Data;

/**
 * La police du recit et de l'epilogue, dans un ecran deux fois plus fin que celui du jeu.
 *
 * <p>Un glyphe fait seize lignes d'au plus seize pixels, cale a droite sur sa largeur propre.
 */
final class EndFont {

    /** La hauteur d'un glyphe. */
    static final int HEIGHT = 16;

    private static final int FIRST = ' ';
    private static final int LAST = 127;

    private final byte[] glyphs = Data.endFont();
    private final byte[] widths = Data.charWidths();

    /** La largeur d'un caractere ; ce que la police n'a pas vaut un blanc. */
    int width(int c) {
        return widths[c < FIRST || c > LAST ? 0 : c - FIRST] & 0xFF;
    }

    /**
     * Peint un caractere dans un ecran d'un octet par pixel, et rend sa largeur.
     *
     * @param wide la largeur de l'ecran ; ce qui en sort a droite est rogne
     */
    int draw(byte[] screen, int wide, int c, int x, int y) {
        int width = width(c);
        if (c <= FIRST || c > LAST) {
            return width;
        }
        int from = (c - FIRST) * HEIGHT * 2;
        for (int row = 0; row < HEIGHT; row++) {
            int bits = (glyphs[from + row * 2] & 0xFF) << 8 | glyphs[from + row * 2 + 1] & 0xFF;
            int to = (y + row) * wide + x;
            for (int i = 0; i < width && x + i < wide; i++) {
                if ((bits >> width - 1 - i & 1) != 0) {
                    screen[to + i] = 1;
                }
            }
        }
        return width;
    }
}
