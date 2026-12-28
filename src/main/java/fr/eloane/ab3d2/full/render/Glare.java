package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * Ou se pose un MIROITEMENT — la lueur que porte un tir, une flamme, une lampe.
 *
 * <p>Un miroitement se reconnait a son rang de feuille NEGATIF : {@link Appearance} nie ce rang
 * pour poser la marque, et {@link #sheetOf} le retrouve.
 *
 * <p>La pose est celle de {@link Bitmap}, moins trois choses : une lueur ne s'assombrit pas en
 * s'eloignant, elle n'est jamais retournee, et elle ne prend pas la palette de sa feuille (voir
 * {@link GlarePaint}).
 *
 * <p>Deux details changent sans tomber : les drapeaux et l'image se lisent comme un seul nombre,
 * de sorte que des drapeaux non nuls designeraient une image d'une autre feuille ; et le compte
 * de bandes sautees a gauche ne perd pas ses deux bits hauts.
 */
public final class Glare {

    /** Combien d'images par feuille, dans la table de la base de liaison. */
    private static final int FRAMES_PER_SHEET = 32;

    /** La correction d'aspect du plein ecran, en mille vingt-quatriemes. */
    private static final int ASPECT = 927;

    private final Database glf;
    private final ScaleTable scale;

    private boolean full = true;
    private int centreX;
    private int centreY;
    private int eyeY;
    private int roomTop;
    private int roomBottom;
    private int topClip;
    private int bottomClip;
    private int leftClip;
    private int rightClip;
    private int offScale;
    private int offFrame;

    public Glare(Database glf, ScaleTable scale) {
        this.glf = glf;
        this.scale = scale;
    }

    /**
     * Pose la vue : ce qui ne change pas d'un miroitement a l'autre.
     *
     * <p>Les memes bornes que {@link Bitmap#view}, et pour cause : les deux routines les lisent
     * aux memes endroits.
     */
    public void view(boolean full, int centreX, int centreY, int eyeY, int roomTop,
            int roomBottom, int topClip, int bottomClip, int leftClip, int rightClip) {
        this.full = full;
        this.centreX = centreX;
        this.centreY = centreY;
        this.eyeY = eyeY;
        this.roomTop = roomTop;
        this.roomBottom = roomBottom;
        this.topClip = topClip;
        this.bottomClip = bottomClip;
        this.leftClip = leftClip;
        this.rightClip = rightClip;
    }

    /** Combien de fois le rapport d'echelle est sorti de sa table. */
    public int offScale() {
        return offScale;
    }

    /** Combien de fois l'image designee est sortie de la table des images. */
    public int offFrame() {
        return offFrame;
    }

    /** Remet ces comptes a zero. */
    public void clearOffTable() {
        offScale = 0;
        offFrame = 0;
    }

    /**
     * Ou le miroitement se pose, une fois rogne.
     *
     * <p>Les memes valeurs que {@link Bitmap.Placed}, moins les six qui n'ont pas de sens ici :
     * la rampe, le retournement, les deux palettes, le melange, la luminosite.
     *
     * @param left      la colonne de depart a l'ecran
     * @param top       la ligne de depart
     * @param columns   combien de colonnes, apres rognage
     * @param rows      combien de lignes, apres rognage
     * @param strip     le rang de la premiere bande a lire
     * @param stripStep de combien avancer dans les bandes par colonne, en virgule fixe
     * @param texStart  ou commencer dans la colonne de texture
     * @param texStep   de combien avancer par ligne, les deux moities echangees
     */
    public record Placed(int left, int top, int columns, int rows, int strip, int stripStep,
            int texStart, int texStep) { }

    /** Le rang de feuille d'un miroitement, tel que l'enregistrement le porte : nie. */
    public static int sheetOf(int sheet) {
        return -sheet & 0xFFFF;
    }

    /**
     * Pose un miroitement, ou rend {@code null} s'il ne se voit pas.
     *
     * @param t    la chose, dont le rang de feuille doit etre negatif
     * @param view la rotation, qui donne profondeur et abscisse
     */
    public Placed place(Bitmap.Thing t, ObjectView view) {
        int depth = view.rotZ(t.point());
        if (depth <= Bitmap.NEAR) {
            return null;
        }
        if (full) {
            depth = (depth * ASPECT) >> 10;
        }

        // Le haut et le bas de la PIECE a cette profondeur : la fenetre verticale du sprite.
        int clipTop = (short) (Fixed.div(roomTop - eyeY, depth) + centreY);
        if (clipTop >= bottomClip) {
            return null;
        }
        clipTop = Math.max(clipTop, topClip);
        int clipBottom = (short) (Fixed.div(roomBottom - eyeY, depth) + centreY);
        if (clipBottom <= topClip) {
            return null;
        }
        clipBottom = Math.min(clipBottom, bottomClip);

        // Le centre a l'ecran.
        int height = ((short) (t.height() + t.auxY()) << 7) - eyeY;
        int middleY = (short) (Fixed.div(height, depth) + centreY);
        int worldX = view.worldX(t.point()) + ((short) t.auxX() << 7);
        int middleX = (short) (Fixed.div(worldX, depth) + centreX);

        Database.Frame image = frame(sheetOf(t.sheet()),
                ((t.flags() & 0xFF) << 8) | (t.frame() & 0xFF));
        if (image == null) {
            return null;
        }

        // La demi-taille a l'ecran, puis le coin haut gauche.
        int halfColumns = (t.halfWidth() << 7) / depth;
        int halfRows = (t.halfDepth() << 7) / depth;
        int left = (short) (middleX - halfColumns);
        int top = (short) (middleY - halfRows);
        if (left >= rightClip || top >= clipBottom) {
            return null;
        }
        int columns = 2 * halfColumns;
        int rows = 2 * halfRows;

        if (t.halfWidth() == 0 || t.halfDepth() == 0) {
            return null;
        }
        int strip = image.strip();

        // Les pas de texture, horizontal et vertical.
        int hStep = step(Bitmap.ratio(depth, image.half(), t.halfWidth()));
        int vStep = step(Bitmap.ratio(depth, image.halfH(), t.halfDepth()));

        // Le rognage par le haut et par le bas.
        int skippedRows = 0;
        if (top < clipTop) {
            int above = (short) (top - clipTop);
            rows = (short) (rows + above);
            if (rows <= 0) {
                return null;
            }
            skippedRows = (short) -above;
            top = clipTop;
        }
        rows = Math.min(rows, clipBottom - top);
        if (rows <= 0) {
            return null;
        }

        // Le rognage par la gauche : on saute d'autant de BANDES que de colonnes perdues.
        if (left < leftClip) {
            int outside = (short) (left - leftClip);
            columns = (short) (columns + outside);
            if (columns <= 0) {
                return null;
            }
            strip += Bitmap.stripsOver(hStep, -outside);
            left = leftClip;
        }

        // La derniere colonne est comprise, d'ou une colonne de plus que la largeur calculee.
        if (left + columns >= rightClip) {
            columns = rightClip - left - 1;
        }

        // Ou commencer dans la colonne de texture : le pas multiplie par les lignes sautees,
        // plus le decalage propre a l'image. Le mot haut sert de fraction, il part d'une demie.
        int whole = (vStep >> 16) * skippedRows;
        int firstRow = whole
                + (((vStep & 0xFFFF) * (skippedRows & 0xFFFF)) >>> 16) + image.down();
        int texStart = ((whole & 0xFFFF0000) + 0x80000000) | (firstRow & 0xFFFF);
        int texStep = Integer.rotateLeft(vStep, 16);

        return new Placed(left, top, columns + 1, rows, strip, hStep, texStart, texStep);
    }

    /**
     * L'image designee, ou {@code null} si elle tombe hors de la table, ou le jeu lirait la
     * memoire voisine.
     */
    private Database.Frame frame(int sheet, int frame) {
        int flat = sheet * FRAMES_PER_SHEET + frame;
        if (flat >= glf.frames().size() * FRAMES_PER_SHEET) {
            offFrame++;
            return null;
        }
        return glf.frames().get(flat / FRAMES_PER_SHEET).get(flat % FRAMES_PER_SHEET);
    }

    /** Le pas de la table, ou son dernier quand l'index la depasse — voir {@link Bitmap}. */
    private int step(int at) {
        if (at >= ScaleTable.SIZE) {
            offScale++;
            return scale.step(ScaleTable.SIZE - 1);
        }
        return scale.step(at);
    }
}
