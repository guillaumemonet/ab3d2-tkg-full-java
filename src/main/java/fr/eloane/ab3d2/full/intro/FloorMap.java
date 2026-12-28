package fr.eloane.ab3d2.full.intro;

/**
 * Le sol de l'intro : une carte de 512 x 512 cases qui se rejoint a ses bords, calculee au
 * lancement. Le relief est une somme de sinus, et le titre du jeu y est grave.
 */
final class FloorMap {

    static final int SIZE = 512;

    /** Les indices de couleur du sol s'arretent la ; au-dela, ce sont ceux du titre. */
    private static final int FIRST_TITLE_COLOUR = 0xF0;

    private static final int TITLE_LENGTH = 320;
    private static final int TITLE_HEIGHT = 40;

    /** La case ou commence le titre. */
    private static final int TITLE_ROW = 400;

    /** La couleur de chaque case. */
    final byte[] texture = new byte[SIZE * SIZE];

    /**
     * La pente de chaque case, en decalage dans la tache de lumiere : ligne dans l'octet haut,
     * colonne dans l'octet bas. Un sol en pente voit la lumiere un peu a cote.
     */
    final short[] slope = new short[SIZE * SIZE];

    FloorMap(IntroTables tables) {
        int[] height = new int[SIZE * SIZE];
        for (int row = 0; row < SIZE; row++) {
            for (int column = 0; column < SIZE; column++) {
                int at = row * SIZE + column;
                height[at] = relief(tables, SIZE - 1 - row, SIZE - 1 - column);
                texture[at] = (byte) Math.min(height[at], FIRST_TITLE_COLOUR - 1);
            }
        }
        engrave(tables.title, height);
        for (int row = 0; row < SIZE; row++) {
            for (int column = 0; column < SIZE; column++) {
                int down = height(height, row + 1, column) - height(height, row - 1, column);
                // La case du dessus, et non celle de gauche : l'original se trompe ici, et le
                // relief tel qu'on l'a connu en depend.
                int across = height(height, row, column + 1) - height(height, row - 1, column);
                slope[row * SIZE + column] = (short) (down * 2 << 8 | across * 2 & 255);
            }
        }
    }

    /** La hauteur du sol nu, 0 a 255. */
    private static int relief(IntroTables t, int row, int column) {
        int bend = (t.sine(3 * row) & 1022) >> 1;       // l'onde lente ondule elle-meme
        int sum = t.sine(3 * column + bend) + t.sine(column + 5 * row)
                + t.sine(column) + t.sine(4 * column);
        return Math.max(0, sum + 512) >> 4 & 255;
    }

    /**
     * Grave le titre en diagonale. Chaque point couvre deux cases, pour ne pas laisser de trou
     * entre deux diagonales ; il ne creuse jamais : la ou le sol est plus haut, il disparait.
     */
    private void engrave(byte[] title, int[] height) {
        for (int along = 0; along < TITLE_LENGTH; along++) {
            for (int up = 0; up < TITLE_HEIGHT; up++) {
                int ink = title[along * TITLE_HEIGHT + up];
                int at = (TITLE_ROW - along + up) * SIZE + along + up;
                int level = ink * 16 + 15;
                if (ink != 0 && level >= height[at]) {
                    height[at] = height[at + 1] = level;
                    texture[at] = texture[at + 1] = (byte) (FIRST_TITLE_COLOUR + ink);
                }
            }
        }
    }

    private static int height(int[] height, int row, int column) {
        return height[(row & SIZE - 1) * SIZE + (column & SIZE - 1)];
    }
}
