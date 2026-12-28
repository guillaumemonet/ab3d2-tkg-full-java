package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.level.SpriteSheet;

/**
 * La palette qu'une image ECLAIREE se fabrique, a chaque fois qu'on la dessine.
 *
 * <p>Les autres sprites lisent une palette toute faite. Celle-ci pose sur l'image une tache de
 * lumiere, qui se deplace selon l'endroit d'ou la lumiere vient et selon la direction du regard :
 * c'est ce qui donne aux aliens leur relief.
 *
 * <ol>
 *   <li>on parcourt les SEIZE directions des deux premiers anneaux d'eclairage, en retenant la
 *       plus claire de chacun et en cumulant un vecteur pondere, qui dit d'ou vient la lumiere ;
 *       </li>
 *   <li>{@link #roughAngle} ramene ce vecteur a l'une des seize directions ;</li>
 *   <li>l'ecart entre les deux anneaux dit a quelle hauteur du fichier {@code guff} puiser ;</li>
 *   <li>on y lit une grille de sept sur sept, decalee de l'angle du regard moins celui de la
 *       lumiere : c'est la tache ;</li>
 *   <li>on y ajoute un noyau fixe, {@link #HALO}, puis on en tire vingt-neuf rampes de huit
 *       couleurs.</li>
 * </ol>
 *
 * <p>Ces rampes ne remplissent que deux cent trente-deux octets, alors qu'une teinte va jusqu'a
 * deux cent cinquante-cinq. Les dernieres teintes lisent ce qui traine dans le tampon, comme
 * dans le jeu : on ne l'efface donc jamais.
 */
public final class LitPalette {

    /** Les seize directions d'un anneau d'eclairage. */
    public static final int RING = BrightRings.RING;

    /** Le cote de la grille de lumiere. */
    public static final int SIDE = 7;

    /** Les quarante-neuf cases de la grille. */
    public static final int CELLS = SIDE * SIDE;

    /** Les rampes que la palette construite porte. */
    public static final int RAMPS = 29;

    /** Ce que pese le tampon du jeu, au-dela de ce qu'on y ecrit. */
    public static final int SIZE = 2 * CELLS * 4;

    /** La marque du RIEN dans un anneau : pas une luminosite nulle, une absence. */
    private static final byte EMPTY = (byte) 0x80;

    /** Ce dont on retranche une luminosite pour en faire une clarte. */
    private static final int FULL = 48;

    /** Un tour complet d'angle. */
    private static final int TURN = 8192;

    /** Un DEMI-tour. */
    private static final int HALF_TURN = TURN / 2;

    /** Une ligne du fichier {@code guff}. */
    private static final int LINE = 16;

    /** Ce que pese une rangee du fichier {@code guff} : sept lignes. */
    private static final int BAND = SIDE * LINE;

    /**
     * Les seize vecteurs {x, z} des directions d'un anneau.
     *
     * <p>Ils ne sont pas sur un cercle : c'est une rosace grossiere, qui suffit pour savoir de
     * quel cote la lumiere penche.
     */
    private static final int[] XZ = {
        0, 23, 10, 20, 16, 16, 20, 10,
        23, 0, 20, -10, 16, -16, 10, -20,
        0, -23, -10, -20, -16, -16, -20, -10,
        -23, 0, -20, 10, -16, 16, -10, 20,
    };

    /**
     * Du chemin parcouru dans les comparaisons de {@link #roughAngle} vers la direction.
     */
    private static final int[] MAP_TO_ANG = {
        3, 2, 0, 1, 4, 5, 7, 6,
        12, 13, 15, 14, 11, 10, 8, 9,
    };

    /**
     * Le noyau fixe qu'on ajoute a la tache.
     *
     * <p>Une valeur basse veut dire CLAIR : ce creux est un point brillant, qui ne bouge jamais.
     */
    private static final int[] HALO = {
        30, 30, 30, 30, 30, 30, 30,
        30, 20, 20, 20, 20, 20, 30,
        30, 20, 6, 3, 6, 20, 30,
        30, 20, 6, 0, 6, 20, 30,
        30, 20, 6, 6, 6, 20, 30,
        30, 20, 20, 20, 20, 20, 30,
        30, 30, 30, 30, 30, 30, 30,
    };

    /**
     * Quelles cases de la grille donnent les vingt-neuf rampes : un disque dans le carre de sept
     * sur sept.
     */
    private static final int[] BRIGHTS = {
        3,
        8, 9, 10, 11, 12,
        15, 16, 17, 18, 19,
        21, 22, 23, 24, 25, 26, 27,
        29, 30, 31, 32, 33,
        36, 37, 38, 39, 40,
        45,
    };

    /** La meme chose pour une image RETOURNEE : chaque groupe a l'envers. */
    private static final int[] BRIGHTS_FLIPPED = {
        3,
        12, 11, 10, 9, 8,
        19, 18, 17, 16, 15,
        27, 26, 25, 24, 23, 22, 21,
        33, 32, 31, 30, 29,
        40, 39, 38, 37, 36,
        45,
    };

    private final byte[] guff;

    /** La grille de lumiere, refaite a chaque appel. */
    private final int[] grid = new int[CELLS];

    /** La palette construite, JAMAIS effacee entre deux appels. */
    private final byte[] pals = new byte[SIZE];

    /** Les vingt-neuf clartes retenues, une par rampe. */
    private final int[] ramps = new int[RAMPS];

    private int base;
    private int offGuff;
    private int offPal;
    private int clamped;

    public LitPalette(byte[] guff) {
        this.guff = guff;
    }

    /** Ou, dans le fichier de la grille, la tache a ete puisee. */
    public int base() {
        return base;
    }

    /** La clarte retenue pour une rampe, deja bornee entre zero et trente et un. */
    public int ramp(int i) {
        return ramps[i];
    }

    /** Combien de fois la tache a ete cherchee hors du fichier {@code guff}. */
    public int offGuff() {
        return offGuff;
    }

    /** Combien de fois une couleur a ete cherchee hors de la palette de la feuille. */
    public int offPal() {
        return offPal;
    }

    /** Combien de fois une clarte a du etre ramenee entre zero et trente et un. */
    public int clamped() {
        return clamped;
    }

    public void clearCounts() {
        offGuff = 0;
        offPal = 0;
        clamped = 0;
    }

    /** L'octet que cette teinte pose a l'ecran. */
    public int at(int texel) {
        return pals[texel] & 0xFF;
    }

    /** Les deux cent trente-deux octets utiles, plus la trainee ; le tableau INTERNE. */
    public byte[] bytes() {
        return pals;
    }

    /**
     * Refait la palette pour une image eclairee.
     *
     * <p>Les anneaux doivent avoir ete refaits par {@link BrightRings#reset}, non par
     * {@code calc} : voir la raison la-bas.
     *
     * @param ring        les soixante-quatre octets des quatre anneaux
     * @param viewAngle   l'angle du regard
     * @param flip        vrai si l'image est retournee : la tache l'est aussi
     * @param brightToAdd la luminosite de distance, AVANT qu'elle ne soit ramenee a zero
     * @param lightPal    laquelle des quatre palettes eclairees de la feuille
     * @param sheet       la feuille de sprites, dont la palette doit faire mille vingt-quatre
     *                    octets au moins
     */
    public void build(byte[] ring, int viewAngle, boolean flip, int brightToAdd,
            int lightPal, SpriteSheet sheet) {
        // La direction d'ou vient la lumiere, et la plus claire de chaque anneau.
        int lightX = 0;
        int lightZ = 0;
        int bestFloor = 0;
        int bestRoof = 0;
        for (int i = 0; i < RING; i++) {
            if (ring[RING + i] != EMPTY) {
                int light = FULL - (ring[RING + i] & 0xFF);
                bestRoof = Math.max(bestRoof, (byte) light);
                lightX += XZ[i * 2] * light;
                lightZ += XZ[i * 2 + 1] * light;
            }
            if (ring[i] != EMPTY) {
                int light = FULL - (ring[i] & 0xFF);
                bestFloor = Math.max(bestFloor, (byte) light);
                lightX += XZ[i * 2] * light;
                lightZ += XZ[i * 2 + 1] * light;
            }
        }
        int angle = roughAngle(lightX, lightZ);

        // De quelle HAUTEUR on puise dans la grille : le milieu si les anneaux s'equilibrent.
        int band = SIDE;
        if (bestRoof != bestFloor) {
            // Sans lumiere au plafond, le dividende du jeu vaut 65535 et non moins un.
            band = (short) Fixed.div((bestRoof * 16 - 1) & 0xFFFF, bestFloor + bestRoof);
        }
        int dark = FULL - Math.max(bestFloor, bestRoof);
        base = band * BAND;

        // La tache : sept lignes de sept cases, prises en rond dans des lignes de seize.
        int turn = ((HALF_TURN - viewAngle) & (TURN - 1)) >> 9;
        int start = turn - 3 + angle;
        for (int line = 0; line < SIDE; line++) {
            int from = base + line * LINE;
            for (int k = 0; k < SIDE; k++) {
                int value = guff(from + ((start + k) & (LINE - 1)));
                grid[line * SIDE + k] = (byte) (value + dark);
            }
        }

        // Le noyau fixe et la distance : ils ne peuvent qu'eclaircir.
        for (int i = 0; i < CELLS; i++) {
            int added = Math.min(0, (short) (brightToAdd + HALO[i]));
            grid[i] = (short) (grid[i] + added);
        }

        // Vingt-neuf rampes, huit couleurs chacune ; la premiere est la transparence.
        int[] which = flip ? BRIGHTS_FLIPPED : BRIGHTS;
        for (int i = 0; i < RAMPS; i++) {
            int bright = grid[which[i]];
            if (bright < 0) {
                bright = 0;
                clamped++;
            } else if (bright >= 31) {
                bright = 31;
                clamped++;
            }
            ramps[i] = bright;
            for (int k = 0; k < SpriteSheet.LIT_RAMP; k++) {
                int colour = sheet.lit(lightPal, bright, k);
                if (colour < 0) {
                    offPal++;
                } else {
                    pals[i * SpriteSheet.LIT_RAMP + k] = (byte) colour;
                }
            }
            pals[i * SpriteSheet.LIT_RAMP] = 0;
        }
    }

    /** Un octet de la grille, ou zero hors du fichier. */
    private int guff(int at) {
        if (at < 0 || at >= guff.length) {
            offGuff++;
            return 0;
        }
        return guff[at] & 0xFF;
    }

    /**
     * Laquelle des seize directions, pour un vecteur quelconque.
     *
     * <p>Ni division ni table de tangentes : on replie le plan en huit par trois comparaisons,
     * puis une quatrieme, a la demi-pente, coupe chaque octant en deux. Les seize secteurs ne
     * sont donc pas tout a fait egaux.
     */
    private static int roughAngle(int x, int z) {
        int path = 0;
        int across = x;
        int up = -z;
        if (across < 0) {
            path += 8;
            across = -across;
        }
        if (up < 0) {
            path += 4;
            up = -up;
        }
        int large = across;
        int small = up;
        if (across < up) {
            path += 2;
            large = up;
            small = across;
        }
        if (large >> 1 < small) {
            path += 1;
        }
        return MAP_TO_ANG[path];
    }
}
