package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.level.Level;

/**
 * La transformation de vue : du plan du niveau a l'ecran.
 *
 * <p>C'est le premier maillon du rendu : murs, sols et objets se placent a partir d'ici.
 *
 * <p>Le calcul tient en trois gestes par point. On le ramene d'abord dans le repere du joueur en
 * retranchant sa position ; on le TOURNE de l'angle de vue, ce qui donne une abscisse laterale
 * et une profondeur ; puis on divise l'une par l'autre, ce qui est toute la perspective. Le
 * resultat est une abscisse a l'ecran, et c'est la seule chose que le rendu gardera du plan.
 *
 * <p>Deux details qui n'en sont pas :
 *
 * <ul>
 *   <li>la profondeur subit une correction d'<b>aspect</b> en plein ecran — six cinquiemes,
 *       obtenus par une multiplication entiere plutot qu'une division — parce que les pixels de
 *       l'Amiga ne sont pas carres. La vue encadree s'en passe ;</li>
 *   <li>un point DERRIERE la camera ne se projette pas : le jeu le rabat sur un bord, a droite
 *       s'il etait a droite, a gauche sinon. Ce n'est pas un decoupage, c'est ce qui rend le
 *       decoupage possible plus tard.</li>
 * </ul>
 */
public final class View {

    /** La largeur de l'ecran, en plein ecran. */
    public static final int FULL_WIDTH = 320;
    /** La largeur de la vue encadree par le tableau de bord. */
    public static final int SMALL_WIDTH = 192;
    /** La hauteur de l'image, en plein ecran. */
    public static final int FULL_HEIGHT = 240;
    /** La hauteur de la vue encadree. */
    public static final int SMALL_HEIGHT = 160;

    /**
     * La correction d'aspect du plein ecran.
     *
     * <p>Six cinquiemes, en multipliant par 1229 et en retranchant des bits : 0,600097 au lieu de
     * 0,6. L'erreur fait partie de la geometrie de l'image.
     */
    private static final int ASPECT = 1229;

    private final SinCos sinCos;

    /** Largeur de la vue, et son milieu : l'abscisse ou se projette ce qui est droit devant. */
    private int rightX;
    private int centreX;
    private boolean fullScreen;

    /** Par point : son abscisse laterale et sa profondeur, apres rotation. */
    private int[] rotX = new int[0];
    private int[] rotZ = new int[0];
    /** Par point : son abscisse a l'ecran. */
    private int[] screenX = new int[0];

    public View(SinCos sinCos) {
        this.sinCos = sinCos;
        screen(true);
    }

    /** Choisit la vue : plein ecran, ou encadree par le tableau de bord. */
    public void screen(boolean plein) {
        this.fullScreen = plein;
        this.rightX = plein ? FULL_WIDTH : SMALL_WIDTH;
        this.centreX = rightX / 2;
    }

    public boolean fullScreen() {
        return fullScreen;
    }

    /** La hauteur de la vue courante. */
    public int height() {
        return fullScreen ? FULL_HEIGHT : SMALL_HEIGHT;
    }

    /** Le milieu de la vue : l'abscisse de ce qui est droit devant. */
    public int centreX() {
        return centreX;
    }

    /** Le bord droit de la vue. */
    public int rightX() {
        return rightX;
    }

    /** L'abscisse laterale du point apres rotation, avant perspective. */
    public int rotX(int point) {
        return rotX[point];
    }

    /** La profondeur du point : positive devant la camera, nulle ou negative derriere. */
    public int rotZ(int point) {
        return rotZ[point];
    }

    /** L'abscisse du point a l'ecran. */
    public int screenX(int point) {
        return screenX[point];
    }

    /** Vrai si le point est devant la camera, donc reellement projete. */
    public boolean inFront(int point) {
        return rotZ[point] > 0;
    }

    /**
     * Transforme tous les points du niveau pour une pose donnee.
     *
     * @param angle   l'orientation, sur un tour de 8192
     * @param xWobble le balancement lateral du pas, ajoute a l'abscisse de chaque point : c'est
     *                lui qui fait tanguer l'image quand on marche
     */
    public void update(Level level, int playerX, int playerZ, int angle, int xWobble) {
        pose(level, playerX, playerZ, angle, xWobble);
        for (int i = 0; i < level.points().size(); i++) {
            turn(level, i);
        }
    }

    /**
     * Ne transforme que les points du secteur ou l'on se tient et ceux des ouvertures visibles.
     *
     * <p>Les autres gardent la position de la derniere image qui les a tournes, et la decoupe
     * des secteurs la consulte : la liste fait donc partie de l'image, pas seulement de sa
     * vitesse.
     */
    public void update(Level level, Level.Zone from, VisibleEdges edges, int playerX, int playerZ,
            int angle, int xWobble) {
        pose(level, playerX, playerZ, angle, xWobble);
        for (int point : from.pointsToTurn()) {
            turn(level, point);
        }
        for (int i = 0; i < edges.visibleCount(); i++) {
            turn(level, edges.startPoint(i));
            turn(level, edges.endPoint(i));
        }
    }

    private int playerX;
    private int playerZ;
    private int sin;
    private int cos;
    private int xWobble;

    private void pose(Level level, int x, int z, int angle, int wobble) {
        int n = level.points().size();
        if (rotX.length < n) {
            rotX = new int[n];
            rotZ = new int[n];
            screenX = new int[n];
        }
        playerX = x;
        playerZ = z;
        sin = sinCos.sin(angle);
        cos = sinCos.cos(angle);
        xWobble = wobble;
    }

    private void turn(Level level, int i) {
        Level.Point p = level.points().get(i);
        int dx = (short) (p.x() - playerX);
        int dz = (short) (p.z() - playerZ);

        int x = ((dx * cos - dz * sin) >> 8) + xWobble;
        int z = dx * sin + dz * cos;
        if (fullScreen) {
            // Seize bits seulement passent la correction d'aspect.
            z = ((short) (z >> 14) * ASPECT) >> 12;
        } else {
            z >>= 15;
        }
        rotX[i] = x;
        rotZ[i] = z;

        // La perspective, et le rabattement de ce qui est derriere.
        if (z > 0) {
            screenX[i] = (short) (Fixed.div(x, (short) z) + centreX);
        } else {
            screenX[i] = x > 0 ? rightX : 0;
        }
    }
}
