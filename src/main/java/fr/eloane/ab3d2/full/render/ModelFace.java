package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.VectorModel;

/**
 * Une FACE d'un modele : faut-il la peindre, et de quelle couleur.
 *
 * <h2>Le garde-fou</h2>
 *
 * <p>Un point qui se projette loin hors de l'ecran donne des pentes enormes. Le jeu jette la face
 * entiere des qu'un seul de ses points sort de {@link #GUARDBAND}. C'est brutal — une face qui
 * traverse l'ecran de part en part disparait d'un coup — mais c'est aussi ce qui ecarte les
 * points DERRIERE l'oeil, a qui la projection a donne {@code 32767}.
 *
 * <h2>Le dos tourne</h2>
 *
 * <p>Produit en croix des trois premiers points a l'ecran : la face s'en va si l'aire est nulle
 * ou negative.
 *
 * <h2>La teinte</h2>
 *
 * <p>La face porte sa propre clarte, en pourcentage, convertie en rang de palette : cent pour
 * cent donne la pleine lumiere, zero le noir. A cela s'ajoute l'eclairage du secteur :
 *
 * <ul>
 *   <li>une face a TROUS puise dans les anneaux, et interpole entre sol et plafond ;
 *   <li>une face en DEGRADE n'a pas de teinte propre : chaque sommet porte la sienne ;
 *   <li>une face qui MIROITE lit une palette a elle, sans teinte ;
 *   <li>toutes les autres lisent la grille seize par seize, comme les points.
 * </ul>
 */
public final class ModelFace {

    /** Au-dela, le trace deborderait : la face entiere s'en va. */
    public static final int GUARDBAND = 8191;

    /** Jetee par le garde-fou. */
    public static final int GUARDED = 0;

    /** Elle tourne le dos. */
    public static final int TURNED = 1;

    /** Gardee. */
    public static final int SHOWN = 2;

    /** Combien de rangs la palette ombree a. */
    public static final int ROWS = 32;

    /** Ou commence la palette ombree, depuis la palette des textures. */
    public static final int SHADED = 256 * ROWS;

    /** Ou commence la palette du miroitement, depuis la meme. */
    public static final int GLARE = -512;

    /** Quarante-et-un sur quatre mille quatre-vingt-seize tient lieu de un sur cent. */
    private static final int PERCENT = 41;

    /** Soixante-treize sur mille vingt-quatre tient lieu de un sur quatorze. */
    private static final int SLOPE = 73;

    private int guarded;
    private int turned;
    private int holed;
    private int smooth;
    private int shiny;
    private int plain;

    /** Combien de faces le garde-fou a jetees. */
    public int guarded() {
        return guarded;
    }

    /** Combien de faces tournaient le dos. */
    public int turned() {
        return turned;
    }

    /** Combien de faces a trous ont ete teintees. */
    public int holed() {
        return holed;
    }

    /** Combien de faces en degrade. */
    public int smooth() {
        return smooth;
    }

    /** Combien de faces qui miroitent. */
    public int shiny() {
        return shiny;
    }

    /** Combien de faces ordinaires. */
    public int plain() {
        return plain;
    }

    /**
     * La face est-elle a peindre.
     *
     * @param face la face
     * @param pts  les points du modele, deja projetes
     */
    public boolean visible(VectorModel.Face face, ModelPoints pts) {
        return sort(face, pts) == SHOWN;
    }

    /**
     * Le meme verdict, mais dit : {@link #GUARDED}, {@link #TURNED} ou {@link #SHOWN}.
     *
     * @param face la face
     * @param pts  les points du modele, deja projetes
     */
    public int sort(VectorModel.Face face, ModelPoints pts) {
        int[] at = face.point();
        for (int i = 0; i < face.lines(); i++) {
            int x = pts.screenX(at[i]);
            int y = pts.screenY(at[i]);
            if (x < -GUARDBAND || x > GUARDBAND || y < -GUARDBAND || y > GUARDBAND) {
                guarded++;
                return GUARDED;
            }
        }
        int x1 = pts.screenX(at[1]);
        int y1 = pts.screenY(at[1]);
        int area = (pts.screenX(at[2]) - x1) * (pts.screenY(at[0]) - y1)
                - (pts.screenX(at[0]) - x1) * (pts.screenY(at[2]) - y1);
        if (area <= 0) {
            turned++;
            return TURNED;
        }
        return SHOWN;
    }

    /** Lequel des quatre remplisseurs de {@link ModelPaint} cette face demande. */
    public static int kind(VectorModel.Face face) {
        if (face.holes()) {
            return ModelPaint.HOLES;
        }
        if (face.gouraud()) {
            return ModelPaint.GOURAUD;
        }
        if (face.glare()) {
            return ModelPaint.GLARE;
        }
        return ModelPaint.PLAIN;
    }

    /** Ou commence la texture de la face, depuis le debut de la premiere banque. */
    public int texture(VectorModel.Face face) {
        return face.secondBank() ? 65536 + face.texture() : face.texture();
    }

    /**
     * Quelle palette la face prend, depuis la palette des textures.
     *
     * @param face        la face
     * @param faceAngles  la table d'orientations de la pose, une par face du modele
     * @param objectAngle l'orientation de l'objet
     * @param pts         les points, pour leur grille d'eclairage
     * @param rings       les anneaux, dont seules les faces a trous se servent
     */
    public int palette(VectorModel.Face face, int[] faceAngles, int objectAngle,
            ModelPoints pts, BrightRings rings) {
        int rank = ROWS - 1 - ((face.light() * ROWS * PERCENT) >> 12);
        if (face.holes()) {
            holed++;
            return SHADED + (row(rank + tween(face, faceAngles, objectAngle, rings)) << 8);
        }
        if (face.gouraud()) {
            smooth++;
            return SHADED;
        }
        if (face.glare()) {
            shiny++;
            return GLARE;
        }
        plain++;
        return SHADED + (row(rank + grid(face, faceAngles, objectAngle, pts)) << 8);
    }

    /** Le rang de palette, borne aux deux bouts. */
    private static int row(int rank) {
        return Math.min(ROWS - 1, Math.max(0, rank));
    }

    /**
     * Ce que la grille d'eclairage dit de l'orientation de la face : quartet haut l'elevation,
     * quartet bas l'azimut, qui tourne avec l'objet.
     */
    private static int grid(VectorModel.Face face, int[] faceAngles, int objectAngle,
            ModelPoints pts) {
        int turn = (short) objectAngle >> 9;
        int normal = faceAngles[face.normal()];
        return pts.grid()[(normal & 0xF0) + ((normal + turn) & 0xF)] & 0xFF;
    }

    /**
     * Ce que les anneaux disent de l'orientation d'une face a trous.
     *
     * <p>Defaut du jeu : l'elevation est AJOUTEE au facteur d'un quatorzieme au lieu d'etre
     * multipliee par lui. L'interpolation reste donc a un quatorzieme du chemin entre sol et
     * plafond, quelle que soit l'elevation.
     */
    private static int tween(VectorModel.Face face, int[] faceAngles, int objectAngle,
            BrightRings rings) {
        int turn = (short) objectAngle >> 9;
        int normal = faceAngles[face.normal()];
        int elevation = normal >>> 4;
        int direction = (normal + turn) & 0xF;
        int floor = rings.bright(BrightRings.FLOOR, direction) & 0xFF;
        int roof = rings.bright(BrightRings.ROOF, direction) & 0xFF;
        return floor + (((roof - floor) * (elevation + SLOPE)) >> 10);
    }
}
