package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.level.VectorModel;

/**
 * Les points d'un modele en relief : tournes, projetes, et eclaires.
 *
 * <h2>La grille d'eclairage</h2>
 *
 * <p>{@link BrightRings} dit d'ou vient la lumiere en seize directions, au sol et au plafond.
 * On en fabrique une grille de seize elevations par seize azimuts, en interpolant entre les
 * deux anneaux. Les rangs trois a dix vont du sol vers le plafond. Les rangs deux a zero vont
 * vers la direction OPPOSEE du sol, parce qu'une face tournee vers le haut voit l'autre cote de
 * la piece ; les rangs onze a quatorze font de meme pour le plafond. Le rang quinze n'est
 * jamais ecrit : il vaut zero, et donne la pleine lumiere aux points dont la normale est
 * {@code $ff}.
 *
 * <h2>La rotation</h2>
 *
 * <p>L'objet tourne sur lui-meme par rapport a la vue ; la hauteur ne tourne pas, un modele ne
 * bascule jamais. L'abscisse et la hauteur gardent six bits de fraction, la profondeur est
 * divisee par deux : ces echelles differentes sont voulues.
 *
 * <h2>La projection</h2>
 *
 * <p>La profondeur est multipliee par TROIS, et les coordonnees par cinq tiers : c'est la
 * correction d'aspect du plein ecran. Au-dela d'un tiers de {@code 32767} la triple profondeur
 * deborderait, et le jeu retombe sur un facteur approche de trois virgule trois.
 *
 * <p>Un point derriere l'oeil recoit {@code 32767} dans les deux coordonnees. Un point au-dela
 * de {@link #MAX_Z} fait ABANDONNER l'objet entier, au milieu de la boucle : les points deja
 * projetes restent, les autres gardent ce que l'objet precedent y avait laisse.
 */
public final class ModelPoints {

    /** Seize elevations, seize azimuts. */
    public static final int RING = BrightRings.RING;

    /** Au-dela de cette profondeur, l'objet entier est abandonne. */
    public static final int MAX_Z = 16383;

    /** Le facteur approche de cinq tiers, double, sur mille vingt-quatre. */
    private static final int FAR_SCALE = 3413;

    /** La plus grande profondeur dont le triple tient sur seize bits signes. */
    private static final int NEAR_Z = 32767 / 3;

    /** La coordonnee d'ecran d'un point derriere l'oeil. */
    private static final int BEHIND = 32767;

    private final SinCos sinCos;

    /** Seize rangs de seize : l'elevation en quartet haut, l'azimut en quartet bas. */
    private final byte[] grid = new byte[RING * RING];

    /**
     * Les tables de points, a la taille que le jeu leur donne, et JAMAIS effacees.
     *
     * <p>Ce sont des tables de travail partagees par tous les objets de l'image : un modele
     * n'en remplit que le debut, et ce qui depasse reste de l'objet precedent. Cela compte,
     * parce que le tri des parties s'autorise a lire au-dela du compte de points du modele —
     * la guepe le fait sur quatre de ses parties — et lit alors ces restes-la. Les effacer
     * donnerait une autre image que le jeu.
     */
    private static final int MAX_3D = 300;
    private static final int MAX_2D = 250;

    private final int[] x3 = new int[MAX_3D];
    private final int[] y3 = new int[MAX_3D];
    private final int[] z3 = new int[MAX_3D];
    private final int[] screenX = new int[MAX_2D];
    private final int[] screenY = new int[MAX_2D];
    private final int[] bright = new int[MAX_2D];
    private int count;
    private boolean abandoned;
    private int oddAngles;

    public ModelPoints(SinCos sinCos) {
        this.sinCos = sinCos;
    }

    /** Combien de points ce modele porte. */
    public int count() {
        return count;
    }

    /** Jusqu'ou les tables de points vont, modele ou pas. */
    public int capacity() {
        return MAX_3D;
    }

    /** Vrai si l'objet a ete abandonne en cours de projection : trop loin. */
    public boolean abandoned() {
        return abandoned;
    }

    /** La grille d'eclairage, seize par seize. */
    public byte[] grid() {
        return grid;
    }

    /** L'abscisse tournee du point, avant perspective. */
    public int x3(int i) {
        return x3[i];
    }

    /** La hauteur tournee du point. */
    public int y3(int i) {
        return y3[i];
    }

    /** La profondeur du point, en mot : c'est elle qui sert au tri des faces. */
    public int z3(int i) {
        return z3[i];
    }

    /** La colonne du point a l'ecran, ou {@code 32767} s'il est derriere. */
    public int screenX(int i) {
        return screenX[i];
    }

    /** La ligne du point a l'ecran, ou {@code 32767} s'il est derriere. */
    public int screenY(int i) {
        return screenY[i];
    }

    /** La luminosite du point, de zero (pleine lumiere) a trente-et-un. */
    public int bright(int i) {
        return bright[i];
    }

    /**
     * Combien de fois l'angle de rotation est tombe sur un demi-pas de la table des sinus.
     */
    public int oddAngles() {
        return oddAngles;
    }

    /** Fabrique la grille d'eclairage a partir des anneaux. */
    public void buildGrid(BrightRings rings) {
        byte[] ring = rings.rings();
        int direction = RING / 2;
        for (int column = 0; column < RING; column++) {
            int opposite = direction ^ (RING / 2);
            int floor = Math.max(0, ring[direction]);
            int roof = Math.max(0, ring[RING + direction]);
            int oppositeFloor = Math.max(0, ring[opposite]);
            int oppositeRoof = Math.max(0, ring[RING + opposite]);
            ramp(column, 3, 1, 8, floor, roof, 3);
            // Vers la direction d'en face, de demi-pas : on n'en parcourt que le quart.
            ramp(column, 3, -1, 4, floor, oppositeFloor, 4);
            ramp(column, 11, 1, 4, roof, oppositeRoof, 4);
            direction = (direction - 1) & (RING - 1);
        }
        // Le rang quinze n'est jamais ecrit : il reste a zero, la pleine lumiere.
    }

    /**
     * Interpole une colonne de la grille.
     *
     * @param row     le premier rang ecrit
     * @param rowStep le sens de parcours des rangs
     * @param rows    combien de rangs ecrire
     * @param shift   l'ecart entre {@code from} et {@code to} est couvert en {@code 2^shift} pas
     */
    private void ramp(int column, int row, int rowStep, int rows, int from, int to, int shift) {
        int value = from << 16;
        int step = ((to - from) << 16) >> shift;
        for (int i = 0; i < rows; i++) {
            grid[row * RING + column] = (byte) (value >> 16);
            value += step;
            row += rowStep;
        }
    }

    /**
     * Tourne, projette et eclaire tous les points d'une pose, pour le plein ecran.
     *
     * @param model       le modele
     * @param frameIndex  la pose
     * @param objectAngle l'orientation de l'objet dans le monde
     * @param viewAngle   l'orientation du regard
     * @param worldX      l'abscisse de l'objet vue du regard, a l'echelle du decor
     * @param depth       la profondeur de l'objet vue du regard
     * @param objY        la hauteur de l'objet dans le monde
     * @param eyeY        la hauteur de l'oeil, a son echelle de seize bits
     * @param centreX     le milieu de l'ecran
     * @param centreY     le milieu de l'ecran, celui des modeles
     * @return vrai si l'objet tient en entier ; faux s'il a fallu l'abandonner
     */
    public boolean project(VectorModel model, int frameIndex, int objectAngle, int viewAngle,
            int worldX, int depth, int objY, int eyeY, int centreX, int centreY) {
        VectorModel.Frame frame = model.frames().get(frameIndex);
        count = model.pointCount();
        abandoned = false;

        rotate(frame, objectAngle, viewAngle);
        if (!toScreen(worldX, depth, objY, eyeY, centreX, centreY)) {
            abandoned = true;
            return false;
        }
        light(frame, objectAngle);
        return true;
    }

    /** Tourne les points autour de l'axe vertical de l'objet. */
    private void rotate(VectorModel.Frame frame, int objectAngle, int viewAngle) {
        // Un quart de tour separe l'angle de l'objet de celui de son modele.
        int angle = (objectAngle - 2048 - viewAngle) & (SinCos.MASK | 1);
        if ((angle & 1) != 0) {
            oddAngles++;
        }
        int sin = sinCos.value(angle);
        int cos = sinCos.value(angle + SinCos.COSINE_OFFSET);
        for (int i = 0; i < count; i++) {
            int x = frame.x()[i];
            int z = frame.z()[i];
            x3[i] = (x * sin - z * cos) >> 9;
            y3[i] = frame.y()[i] << 6;
            z3[i] = (z * sin + x * cos) >> 16;
        }
    }

    /** Vrai pour la grande vue, dont l'image est elargie ; la vue reduite ne l'est pas. */
    public void fullView(boolean on) {
        fullView = on;
    }

    private boolean fullView = true;

    /** Projette les points ; rend faux des que l'un d'eux est trop loin. */
    private boolean toScreen(int worldX, int depth, int objY, int eyeY, int centreX,
            int centreY) {
        int objectDepth = (short) ((fullView ? 3 : 2) * depth);
        int dy = (((short) objY << 7) - eyeY) * 2;
        int dx = worldX * 2;

        for (int i = 0; i < count; i++) {
            int x = x3[i] + dx;
            int y = y3[i] + dy;
            x3[i] = x;
            y3[i] = y;
            int z = (short) (z3[i] + objectDepth);
            if (z <= 0) {
                z3[i] = z;
                screenX[i] = BEHIND;
                screenY[i] = BEHIND;
                continue;
            }
            if (z > MAX_Z) {
                return false;
            }
            z3[i] = z;
            if (!fullView) {
                x = Fixed.div(x, z);
                y = Fixed.div(y, z);
            } else if (z <= NEAR_Z) {
                x = Fixed.div(x * 5, 3 * z);
                y = Fixed.div(y * 5, 3 * z);
            } else {
                x = Fixed.div(((x >> 2) * FAR_SCALE) >> 8, 2 * z);
                y = Fixed.div(((y >> 2) * FAR_SCALE) >> 8, 2 * z);
            }
            screenX[i] = (short) (x + centreX);
            screenY[i] = (short) (y + centreY);
        }
        return true;
    }

    /** Lit la luminosite de chaque point dans la grille, l'azimut tournant avec l'objet. */
    private void light(VectorModel.Frame frame, int objectAngle) {
        int turn = (short) objectAngle >> 9;
        for (int i = 0; i < count; i++) {
            int normal = frame.normals()[i];
            int cell = (normal & 0xF0) + ((normal + turn) & 0xF);
            bright[i] = Math.min(31, Math.max(0, grid[cell]));
        }
    }
}
