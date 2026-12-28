package fr.eloane.ab3d2.full.intro;

/**
 * La vue rasante sur le sol, eclairee par une tache de lumiere.
 *
 * <p>La perspective ne change jamais : chaque pixel sait d'avance quelle case il regarde, a la
 * position de la camera pres.
 */
final class FloorView {

    static final int WIDTH = 160;
    static final int HEIGHT = 100;

    private static final int SIZE = FloorMap.SIZE;
    private static final int LIGHT_LEVELS = 64;
    private static final int SPOT = 256;

    /** Hauteur de l'oeil et recul du premier rang : ce qui fait la perspective. */
    private static final int EYE = 12800;
    private static final int SETBACK = 40;

    private final FloorMap map;

    /** Pour chaque pixel, la case de la carte et le point de la tache de lumiere. */
    private final int[] cell = new int[WIDTH * HEIGHT];
    private final int[] spotCell = new int[WIDTH * HEIGHT];

    /** La tache : la clarte, 0 a 63, selon la distance au centre. */
    private final byte[] spot = new byte[SPOT * SPOT];

    /** Les 256 couleurs du sol a chaque niveau de lumiere. */
    private final int[] lit = new int[LIGHT_LEVELS * 256];

    FloorView(IntroTables tables) {
        map = new FloorMap(tables);
        for (int y = 0; y < HEIGHT; y++) {
            int distance = EYE / (y + SETBACK);
            int row = distance - 128 & SIZE - 1;
            for (int x = 0; x < WIDTH; x++) {
                int column = (x - WIDTH / 2) * distance / 128 + 256 & SIZE - 1;
                cell[y * WIDTH + x] = row * SIZE + column;
                spotCell[y * WIDTH + x] = row / 2 * SPOT + column / 2;
            }
        }
        for (int row = 0; row < SPOT; row++) {
            for (int column = 0; column < SPOT; column++) {
                int dy = row - 127;
                int dx = column - 127;
                int distance = (int) Math.sqrt(2 * (dx * dx + dy * dy));
                spot[row * SPOT + column] = (byte) Math.max(0, LIGHT_LEVELS - 1 - distance);
            }
        }
        // Le coin oppose tombait juste apres la table des racines de l'original, sur un zero :
        // un point de pleine lumiere y brille, et on le voit passer sur le sol.
        spot[SPOT * SPOT - 1] = LIGHT_LEVELS - 1;
        for (int level = 0; level < LIGHT_LEVELS; level++) {
            for (int colour = 0; colour < 256; colour++) {
                lit[level * 256 + colour] = light(colour(tables, colour), (level - 32) * 8);
            }
        }
    }

    /** Les couleurs du titre ne sont pas dans la palette : c'est un degrade de rouge. */
    private static int colour(IntroTables tables, int index) {
        return index < tables.floorPalette.length ? tables.floorPalette[index] : (index - 240) * 0x110000;
    }

    /** Une couleur eclaircie ou assombrie, ramenee aux six bits par composante de l'ecran. */
    private static int light(int rgb, int amount) {
        int r = clamp((rgb >> 16 & 255) + amount);
        int g = clamp((rgb >> 8 & 255) + amount);
        int b = clamp((rgb & 255) + amount);
        return (r << 16 | g << 8 | b) & IntroImage.SIX_BITS;
    }

    private static int clamp(int component) {
        return Math.max(0, Math.min(255, component));
    }

    /** Dessine le sol dans {@code out}, WIDTH x HEIGHT pixels. */
    void render(int[] out, IntroScript script) {
        int camera = script.camera();
        int light = script.lightRow() * SPOT + script.lightColumn();
        for (int i = 0; i < out.length; i++) {
            int at = cell[i] + camera & SIZE * SIZE - 1;
            int seen = spotCell[i] - map.slope[at] + light & SPOT * SPOT - 1;
            out[i] = lit[spot[seen] * 256 + (map.texture[at] & 255)];
        }
    }
}
