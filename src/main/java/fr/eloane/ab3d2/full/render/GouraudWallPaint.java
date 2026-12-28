package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Level;
import fr.eloane.ab3d2.full.level.WallTexture;

/**
 * La mise en couleurs d'un mur degrade : d'une colonne d'ecran aux pixels.
 *
 * <p>{@link WallPaint} alterne deux rampes voisines en damier sur toute la colonne. Ici, pas de
 * damier : la colonne part d'une rampe en haut et arrive a une autre en bas, et le rendu
 * PARCOURT les rampes au fil des pixels. Cela coute une division par colonne, celle du pas de
 * degrade.
 *
 * <p>La luminosite ne passe pas par une table : elle est bornee a SOIXANTE-DEUX, non a
 * soixante-quatre, et divisee par deux. Trente-deux rampes, de zero a trente et un.
 *
 * <p>Ne sont pas portes, comme dans {@link WallPaint} : le mode demi-hauteur, le mode double
 * largeur, et le dedoublonnage d'abscisses de la vue encadree.
 */
public final class GouraudWallPaint {

    /**
     * Ce qu'une colonne a peint, et ce qui l'a decide.
     *
     * @param y        la premiere ligne peinte, apres decoupe
     * @param x        l'abscisse a l'ecran
     * @param height   combien de pixels
     * @param start    ou commence le degrade, en rampes multipliees par trente-deux
     * @param step     de combien il avance par pixel
     * @param field    lequel des trois champs d'un mot porte le texel
     * @param chunk    ou commence la colonne de texture dans le fichier
     * @param position ou l'on entre dans cette colonne, en 16.16
     * @param vstep    de combien on avance dans la texture par pixel
     */
    public record Column(int y, int x, int height, int start, int step, int field, int chunk,
            int position, int vstep) { }

    /** La luminosite la plus forte que ce rendu accepte : voir l'ecart avec {@link WallPaint}. */
    private static final int MAX_SHADE = 62;

    /**
     * Trente-deux couleurs dans une rampe, donc un decalage de cinq bits. Chaque couleur occupe
     * deux octets, dont le rendu ne lit que le premier.
     */
    private static final int RAMP_SHIFT = 5;

    /** Garde la rampe du degrade et jette la fraction qui se loge sous elle. */
    private static final int RAMP_MASK = 0xFFFF & -(1 << RAMP_SHIFT);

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

    public GouraudWallPaint(Screen screen) {
        this.screen = screen;
    }

    /** La fenetre verticale et l'inclinaison du regard ; voir {@link WallPaint#eye}. */
    public void eye(int topClip, int bottomClip, int lookOffset, boolean fullScreen) {
        this.topClip = topClip;
        this.bottomClip = bottomClip;
        this.lookOffset = lookOffset;
        this.fullScreen = fullScreen;
    }

    /** Le pan que les prochaines bandes habillent ; voir {@link WallPaint#wall}. */
    public void wall(Level.Wall wall, WallTexture texture, int yOffset) {
        this.texture = texture;
        this.fromTile = wall.textureX();
        this.heightMask = wall.heightMask();
        this.heightShift = wall.heightShift();
        this.widthMask = wall.widthMask();
        this.totalYOffset = (wall.textureY() + yOffset) & heightMask;
    }

    /** Combien de colonnes ont ete abandonnees faute de pouvoir lire une table. */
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
     * rien par la decoupe, de hauteur nulle avant decoupe, ou lisant hors d'une table.
     */
    public Column paint(GouraudWall.Strip strip) {
        int x = strip.x();

        // --- la colonne de texture, et ou la lire ---
        int column = (strip.textureX() & widthMask) + fromTile;
        if (column < 0 || column >= WallPaint.TEXTURE_COLUMNS) {
            offTable++;
            return null;
        }
        int field = column % 3;
        int chunk = WallTexture.CHUNK + ((column / 3 * 2) << heightShift);

        // --- les deux bouts du degrade ---
        // Les luminosites n'arrivent ici que sur un OCTET, comme dans WallPaint.
        int depth = strip.depth();
        int fromDistance = depth >> 7;
        int lower = ramp(fromDistance + (byte) (strip.bright() >> 16));
        int upper = ramp(fromDistance + (byte) (strip.upperBright() >> 16));

        // --- le decoupage vertical ---
        int top = strip.topY();
        int bottom = (short) (strip.bottomY() + 1);
        int fullHeight = (short) (bottom - top);
        if (fullHeight == 0) {
            return null;
        }
        if (bottom < topClip || top > bottomClip) {
            return null;
        }
        // Le degrade, en 16.16 : une rampe par unite.
        int shade = upper << 16;
        int shadeStep = ((lower - upper) << 16) / fullHeight;
        int y = top;
        if (y < topClip) {
            shade += shadeStep * (short) (topClip - y);
            y = topClip;
        }
        int height = Math.min(bottom, bottomClip) - y;
        if (height <= 0) {
            return null;
        }

        // --- le pas dans la texture, et ou l'on y entre ---
        int startRank = depth * (fullScreen ? 3 : 2);
        if (depth < 0 || startRank >= ScaleTable.SIZE) {
            offTable++;
            return null;
        }
        // La position dans la texture, en 16.16 ; sa partie entiere reboucle sur la hauteur.
        int step = WallPaint.SCALES.step(depth);
        int entry = step * (y + lookOffset) + WallPaint.SCALES.start(startRank);
        int wrap = (heightMask << 16) | 0xFFFF;
        entry = (entry + (totalYOffset << 16)) & wrap;

        // Le degrade compte en rampes multipliees par trente-deux : c'est l'unite dans laquelle
        // la couleur s'indexe.
        shade <<= RAMP_SHIFT;
        shadeStep <<= RAMP_SHIFT;

        // --- la boucle texel ---
        byte[] pixels = screen.pixels();
        int to = screen.line(y) + x;
        int position = entry;
        int accumulator = shade;
        for (int n = 0; n < height; n++) {
            int word = texture.word(chunk + (position >>> 16) * 2);
            if (word < 0) {
                offTable++;
                return null;
            }
            int texel = switch (field) {
                case 0 -> word & 31;
                case 1 -> (word >>> 5) & 31;
                default -> (word >>> 10) & 31;
            };
            int index = ((accumulator >>> 16) & RAMP_MASK) + texel;
            if (index * 2 >= WallTexture.CHUNK) {
                offTable++;
                return null;
            }
            pixels[to] = (byte) texture.ramp(index * 2);
            to += Screen.WIDTH;
            accumulator += shadeStep;
            position = (position + step) & wrap;
        }
        return new Column(y, x, height, shade, shadeStep, field, chunk, entry, step);
    }

    /** Une luminosite bornee puis ramenee a un rang de rampe. */
    private static int ramp(int shade) {
        return Math.max(0, Math.min(shade, MAX_SHADE)) >> 1;
    }
}
