package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * Ou se pose un sprite, a quelle echelle, et par quel bout de sa texture commencer.
 *
 * <p>C'est la geometrie ; les pixels sont dans {@link BitmapPaint}. Le sprite est une image plate
 * toujours face a l'oeil : il faut trouver le rectangle qu'elle occupe a l'ecran, le rogner, et
 * dire de combien avancer dans la texture par colonne et par ligne.
 *
 * <p>La profondeur sert trois fois : elle donne la hauteur a l'ecran du haut et du bas de la
 * PIECE, qui borne le sprite verticalement ; la position et la demi-taille du sprite ; et, avec
 * la taille de l'image, l'entree de {@link ScaleTable} d'ou vient le pas de texture. En plein
 * ecran elle recoit d'abord une correction d'aspect.
 *
 * <p>La rampe de couleurs se choisit par {@code profondeur/64 + luminosite propre}. Le jeu ne
 * borne pas l'index par le haut et lirait la memoire voisine ; ici on prend la derniere rampe et
 * {@link #offTable()} compte l'evenement, frequent pour un sprite lointain.
 */
public final class Bitmap {

    /** En deca de cette profondeur, le sprite est derriere l'oeil. */
    public static final int NEAR = 25;

    /** La correction d'aspect du plein ecran, en mille vingt-quatriemes. */
    private static final int ASPECT = 927;

    /**
     * La table des rampes de luminosite : un zero, deux entrees pour chacun des trente niveaux,
     * puis vingt au dernier.
     */
    private static final int[] RAMPS = ramps();

    private static int[] ramps() {
        int[] out = new int[81];
        int at = 0;
        out[at++] = 0;
        for (int n = 1; n <= 30; n++) {
            out[at++] = 64 * n;
            out[at++] = 64 * n;
        }
        while (at < out.length) {
            out[at++] = 64 * 31;
        }
        return out;
    }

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
    private int offTable;
    private int offScale;

    public Bitmap(Database glf, ScaleTable scale) {
        this.glf = glf;
        this.scale = scale;
    }

    /**
     * Pose la vue : ce qui ne change pas d'un sprite a l'autre.
     *
     * @param full       plein ecran, ou vue encadree
     * @param centreX    le milieu de l'ecran
     * @param centreY    l'horizon
     * @param eyeY       la hauteur de l'oeil, en virgule fixe comme le jeu la tient
     * @param roomTop    le haut de la piece, en hauteur du monde
     * @param roomBottom le bas de la piece
     * @param topClip    la fenetre verticale du secteur
     * @param bottomClip la fenetre verticale du secteur
     * @param leftClip   la fenetre horizontale
     * @param rightClip  la fenetre horizontale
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

    /** Combien de fois la luminosite est sortie de sa table. */
    public int offTable() {
        return offTable;
    }

    /** Combien de fois le rapport d'echelle est sorti de sa table. */
    public int offScale() {
        return offScale;
    }

    /** Remet les deux comptes a zero. */
    public void clearOffTable() {
        offTable = 0;
        offScale = 0;
    }

    /**
     * Ce qu'il faut savoir d'une chose pour la poser a l'ecran.
     *
     * <p>Rien ici ne vient du fichier de niveau seul : la feuille, l'image et les drapeaux sont
     * de l'etat d'animation, et la demi-largeur et la demi-profondeur viennent de la definition
     * de l'objet. C'est la simulation qui les fournit.
     *
     * @param point      le rang du point, pour y prendre la profondeur et l'abscisse
     * @param bright     la luminosite propre, ajoutee a celle de la distance
     * @param height     la hauteur au-dessus du sol
     * @param halfWidth  la demi-largeur dans le monde, en octet
     * @param halfDepth  la demi-hauteur dans le monde, en octet
     * @param sheet      la feuille de sprites. Son bit de poids fort marque un sprite de
     *                   MIROITEMENT, qui se dessine tout autrement
     * @param flags      bit sept : image retournee. Les sept autres, moins deux : zero a trois
     *                   designent une palette eclairee, quatre et au-dela un melange additif
     * @param frame      l'image en cours dans la feuille
     * @param auxX       l'ecart d'une chose auxiliaire, zero sinon
     * @param auxY       l'ecart d'une chose auxiliaire, zero sinon
     */
    public record Thing(int point, int bright, int height, int halfWidth, int halfDepth,
            int sheet, int flags, int frame, int auxX, int auxY) {

        /** Vrai si la chose est un sprite de miroitement, dessine par une autre voie. */
        public boolean glare() {
            return (sheet & 0x8000) != 0;
        }
    }

    /**
     * Ou le sprite se pose, une fois rogne.
     *
     * @param left      la colonne de depart a l'ecran
     * @param top       la ligne de depart
     * @param columns   combien de colonnes, apres rognage
     * @param rows      combien de lignes, apres rognage
     * @param strip     le rang de la premiere bande a lire
     * @param stripStep de combien avancer dans les bandes par colonne, en virgule fixe
     * @param texStart  ou commencer dans la colonne de texture
     * @param texStep   de combien avancer par ligne, les deux moities echangees
     * @param ramp      le decalage de rampe dans la palette de la feuille
     * @param flip      l'image est retournee
     * @param light     l'image prend une palette eclairee
     * @param additive  l'image se melange a ce qui est dessous
     * @param lightPal  laquelle des quatre palettes eclairees
     * @param bright    la luminosite retenue, AVANT d'etre bornee a zero
     */
    public record Placed(int left, int top, int columns, int rows, int strip, int stripStep,
            int texStart, int texStep, int ramp, boolean flip, boolean light, boolean additive,
            int lightPal, int bright) { }

    /**
     * Pose un sprite, ou rend {@code null} s'il ne se voit pas.
     *
     * @param t    la chose
     * @param view la rotation, qui donne profondeur et abscisse
     */
    public Placed place(Thing t, ObjectView view) {
        int depth = view.rotZ(t.point());
        if (depth <= NEAR) {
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

        // La rampe : la distance d'abord, la luminosite propre ensuite.
        int bright = (short) ((depth >> 6) + t.bright());
        int ramp = ramp(Math.max(0, bright));

        // Le centre a l'ecran.
        int height = ((short) (t.height() + t.auxY()) << 7) - eyeY;
        int middleY = (short) (Fixed.div(height, depth) + centreY);
        int worldX = view.worldX(t.point()) + ((short) t.auxX() << 7);
        int middleX = (short) (Fixed.div(worldX, depth) + centreX);

        Database.Frame image = glf.frames().get(t.sheet() & 0x7FFF).get(t.frame());
        boolean flip = (t.flags() & 0x80) != 0;
        // Zero a trois : une palette eclairee ; au-dela : un melange additif.
        int kind = (t.flags() & 0x7F) - 2;
        boolean light = kind >= 0 && kind < 4;
        boolean additive = kind >= 4;
        int lightPal = light ? kind : 0;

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
        // La bande de depart : l'autre bout de l'image si elle est retournee.
        int strip = image.strip();
        if (flip) {
            strip += (short) (image.half() * 2 - 1);
        }

        // Les pas de texture, horizontal et vertical.
        int hStep = step(ratio(depth, image.half(), t.halfWidth()));
        int vStep = step(ratio(depth, image.halfH(), t.halfDepth()));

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
            // Le jeu perd ici les deux bits hauts du compte de bandes.
            int skipped = (short) (stripsOver(hStep, -outside) << 2) >> 2;
            strip += flip ? -skipped : skipped;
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

        return new Placed(left, top, columns + 1, rows, strip, flip ? -hStep : hStep, texStart,
                texStep, ramp, flip, light, additive, lightPal, bright);
    }

    /** Combien de bandes entieres couvrent {@code columns} colonnes, sur seize bits. */
    static int stripsOver(int stripStep, int columns) {
        return (short) (((long) stripStep * (columns & 0xFFFF)) >> 16);
    }

    /**
     * Le pas de la table, ou son dernier quand l'index la depasse.
     *
     * <p>Avec une image large et un objet etroit le rapport passe la fin de la table, et le jeu
     * lirait la memoire voisine. On compte l'evenement.
     */
    private int step(int at) {
        if (at >= ScaleTable.SIZE) {
            offScale++;
            return scale.step(ScaleTable.SIZE - 1);
        }
        return scale.step(at);
    }

    /** La rampe de la table, ou sa derniere quand l'index la depasse. */
    private int ramp(int at) {
        if (at >= RAMPS.length) {
            offTable++;
            return RAMPS[RAMPS.length - 1];
        }
        return RAMPS[at];
    }

    /**
     * L'entree de la table des pas : profondeur fois taille de l'image, sur la demi-taille de
     * l'objet.
     *
     * <p>Une image de demi-taille NULLE est une case inutilisee de la table des images : sa taille
     * moins une vaut {@code 65535} lue sans signe. Quand le quotient ne tient alors pas sur seize
     * bits, le jeu garde le mot bas du PRODUIT.
     */
    static int ratio(int depth, int halfImage, int halfSize) {
        int product = depth * ((halfImage * 2 - 1) & 0xFFFF);
        int quotient = product / halfSize;
        return quotient > 0xFFFF ? product & 0xFFFF : quotient;
    }
}
