package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Level;
import fr.eloane.ab3d2.full.level.WallTexture;

/**
 * La mise en couleurs d'un mur : d'une colonne d'ecran aux pixels.
 *
 * <p>{@link Wall} dit OU va chaque colonne ; cette classe dit ce qu'on y voit. Elle prend une
 * bande telle que la projection l'a laissee et ecrit les octets dans le {@link Screen}.
 *
 * <p><b>Trois colonnes par mot.</b> Une texture range ses pixels par groupes de trois colonnes,
 * trois valeurs de cinq bits serrees dans un meme mot de seize. La colonne demandee se divise
 * donc par trois : le quotient designe le groupe, le reste lequel des trois champs lire.
 *
 * <p><b>Deux rampes qui alternent.</b> Une texture porte trente-deux rampes d'ombrage et la
 * distance en reclame soixante-cinq niveaux. L'ecart se comble en damier : chaque pixel prend
 * tour a tour la rampe nommee par la luminosite et celle d'au-dessous. Le premier pixel d'une
 * colonne prend la rampe haute si la somme de son abscisse et de son ordonnee est paire. Sur les
 * rangs PAIRS les deux rampes sont la meme et le damier ne se voit pas.
 *
 * <p><b>Pas de division par colonne.</b> Le pas dans la texture et son depart se lisent dans
 * {@link ScaleTable}. Le PAS se lit au rang de la distance, mais le DEPART au rang de la distance
 * multipliee par trois en plein ecran, par deux en vue encadree.
 *
 * <p>Ne sont pas portes : le mode demi-hauteur, le mode double largeur et le dedoublonnage
 * d'abscisses de la vue encadree.
 */
public final class WallPaint {

    /**
     * Ce qu'une colonne a peint, et ce qui l'a decide : de quoi verifier le placage ailleurs
     * qu'a l'oeil.
     *
     * @param y        la premiere ligne peinte, apres decoupe
     * @param x        l'abscisse a l'ecran
     * @param height   combien de pixels
     * @param light    la rampe d'ombrage des pixels de parite paire, en octets depuis le debut
     * @param dim      celle des autres ; les deux se valent sur les rangs pairs
     * @param field    lequel des trois champs d'un mot porte le texel
     * @param chunk    ou commence la colonne de texture dans le fichier
     * @param position ou l'on entre dans cette colonne : partie entiere en bas, fraction en haut
     * @param step     de combien de lignes de texture on avance par pixel
     * @param fraction et de quelle fraction de ligne, dans les seize bits hauts
     */
    public record Column(int y, int x, int height, int light, int dim, int field, int chunk,
            int position, int step, int fraction) { }

    /**
     * L'echelle d'ombrage, en octets depuis la premiere rampe.
     *
     * <p>Chaque rampe y figure DEUX fois, de sorte qu'un rang impair et le rang pair qui le
     * precede nomment deux rampes voisines — c'est de la que vient le damier. Au-dela de la
     * trente et unieme rampe la table se repete, parce qu'il n'y en a pas d'autre.
     */
    private static final int[] SHADES = new int[65];

    static {
        for (int i = 1; i < SHADES.length; i++) {
            SHADES[i] = WallTexture.RAMP_SIZE * Math.min((i + 1) / 2, WallTexture.RAMP_COUNT - 1);
        }
    }

    /** Combien de colonnes de texture le jeu sait diviser par trois. */
    static final int TEXTURE_COLUMNS = 660;

    /** Les pas et les departs de lecture d'une colonne, par distance. */
    static final ScaleTable SCALES = new ScaleTable();

    private final Screen screen;

    // La vue, posee une fois par image.
    private int topClip;
    private int bottomClip;
    private int lookOffset;
    private boolean fullScreen = true;

    // Le pan en cours.
    private WallTexture texture;
    private int fromTile;
    private int totalYOffset;
    private int heightMask;
    private int heightShift;
    private int widthMask;

    private int offTable;

    public WallPaint(Screen screen) {
        this.screen = screen;
    }

    /**
     * La fenetre verticale et l'inclinaison du regard.
     *
     * @param topClip    la premiere ligne que l'on a le droit de peindre
     * @param bottomClip la premiere que l'on n'a plus le droit de peindre
     * @param lookOffset de combien de lignes le regard s'ecarte de l'horizontale
     * @param fullScreen vrai en plein ecran, faux pour la vue encadree
     */
    public void eye(int topClip, int bottomClip, int lookOffset, boolean fullScreen) {
        this.topClip = topClip;
        this.bottomClip = bottomClip;
        this.lookOffset = lookOffset;
        this.fullScreen = fullScreen;
    }

    /**
     * Le pan que les prochaines bandes habillent.
     *
     * @param yOffset le decalage vertical propre au pan, celui qu'une porte ou un ascenseur
     *                fait varier pendant que le mur bouge
     */
    public void wall(Level.Wall wall, WallTexture texture, int yOffset) {
        this.texture = texture;
        this.fromTile = wall.textureX();
        this.heightMask = wall.heightMask();
        this.heightShift = wall.heightShift();
        this.widthMask = wall.widthMask();
        this.totalYOffset = (wall.textureY() + yOffset) & heightMask;
    }

    /**
     * Combien de colonnes ont ete abandonnees faute de pouvoir lire une table.
     *
     * <p>Zero presque toujours, mais pas toujours : le DEPART se lit au rang de la distance
     * multipliee par trois, et au-dela de deux mille sept cent trente le jeu lit ce qui SUIT la
     * table en memoire. Ce n'est pas reproductible : on renonce a peindre la colonne et on la
     * compte.
     */
    public int offTable() {
        return offTable;
    }

    /** Remet ce compte a zero. */
    public void clearOffTable() {
        offTable = 0;
    }

    /**
     * Peint une colonne, et rend le compte rendu de ce qu'elle a fait.
     *
     * <p>{@code null} quand la colonne ne peint rien : hors de la fenetre verticale, reduite a
     * rien par la decoupe, ou lisant hors d'une table.
     */
    public Column paint(Wall.Strip strip) {
        int x = strip.x();

        // --- la colonne de texture, et ou la lire ---
        int column = (strip.textureX() & widthMask) + fromTile;
        if (column < 0 || column >= TEXTURE_COLUMNS) {
            offTable++;
            return null;
        }
        int field = column % 3;
        int chunk = WallTexture.CHUNK + ((column / 3 * 2) << heightShift);

        // --- l'ombrage : la distance, puis la luminosite propre au pan ---
        // La luminosite n'arrive ici que sur un OCTET, ce qui efface ce que la subdivision y a
        // fait deborder.
        int depth = strip.depth();
        int shade = (depth >> 7) + (byte) (strip.bright() >> 16);
        shade = Math.max(0, Math.min(shade, SHADES.length - 1));
        int light = SHADES[shade];
        int dim = SHADES[shade & ~1];

        // --- le decoupage vertical ---
        int top = strip.topY();
        int bottom = (short) (strip.bottomY() + 1);
        if (bottom < topClip || top > bottomClip) {
            return null;
        }
        int y = Math.max(top, topClip);
        int height = Math.min(bottom, bottomClip) - y;
        if (height <= 0) {
            return null;
        }
        if (((x ^ y) & 1) != 0) {
            int swap = light;
            light = dim;
            dim = swap;
        }

        // --- le pas dans la texture, et ou l'on y entre ---
        int startRank = depth * (fullScreen ? 3 : 2);
        if (depth < 0 || startRank >= ScaleTable.SIZE) {
            offTable++;
            return null;
        }
        // La position dans la texture, en 16.16 ; sa partie entiere reboucle sur la hauteur.
        int step = SCALES.step(depth);
        int position = step * (y + lookOffset) + SCALES.start(startRank);
        int wrap = (heightMask << 16) | 0xFFFF;
        position = (position + (totalYOffset << 16)) & wrap;
        int entry = (position << 16) | (position >>> 16);

        // --- la boucle texel ---
        byte[] pixels = screen.pixels();
        int to = screen.line(y) + x;
        for (int n = 0; n < height; n++) {
            int word = texture.word(chunk + (position >>> 16) * 2);
            if (word < 0) {
                offTable++;
                return null;
            }
            // Le troisieme champ garde SIX bits, non cinq : le jeu ne masque pas le seizieme bit
            // du mot, qui est nul partout.
            int texel = switch (field) {
                case 0 -> word & 31;
                case 1 -> (word >>> 5) & 31;
                default -> (word >>> 10) & 63;
            };
            pixels[to] = (byte) texture.ramp(((n & 1) == 0 ? light : dim) + texel * 2);
            to += Screen.WIDTH;
            position = (position + step) & wrap;
        }
        return new Column(y, x, height, light, dim, field, chunk, entry, step >>> 16, step << 16);
    }
}
