package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Un pan de mur dont la luminosite varie du haut en bas, de la carte a l'ecran.
 *
 * <p>Un mur a QUATRE coins, et donc quatre luminosites. {@link Wall} n'en connait que deux : des
 * que le haut et le bas d'un meme bout different, le jeu passe ici.
 *
 * <p>La geometrie est la meme et les deux classes se la partagent : le tri de face
 * ({@link Wall#facingAway}), le nombre de coupes ({@link Wall#cuts}), le debordement de la
 * table d'iterations ({@link Wall#beyond}). Une seule valeur de plus voyage avec chaque point de
 * coupe : la luminosite du HAUT, moyennee avec la profondeur comme celle du bas l'est avec
 * l'abscisse de texture. Elle garde quinze bits et n'en recoit aucun de la profondeur.
 *
 * <p>Les quatre luminosites arrivent decalees de trois cents, comme l'eclairage les depose, et
 * ne gardent qu'un octet au moment de servir.
 */
public final class GouraudWall {

    /**
     * Une colonne d'ecran couverte par le mur, avec ses deux luminosites.
     *
     * <p>Les memes champs que {@link Wall.Strip}, plus celle du haut, toutes deux en virgule
     * fixe 16.16 : le placage en tire les deux bouts du degrade vertical.
     *
     * @param x           l'abscisse a l'ecran
     * @param u           ou lire la texture, en abscisse
     * @param distance    la distance au point de vue
     * @param top         le haut du pan sur cette colonne
     * @param bottom      le bas du pan
     * @param bright      le double de la luminosite du BAS
     * @param upperBright le double de celle du HAUT
     */
    public record Strip(int x, int u, int distance, int top, int bottom, int bright,
            int upperBright) {

        public int topY() {
            return top >> 16;
        }

        public int bottomY() {
            return bottom >> 16;
        }

        public int textureX() {
            return u >> 16;
        }

        public int depth() {
            return distance >> 16;
        }
    }

    private final int[] iterations;

    // Les points de coupe, et le tampon ou la passe suivante s'ecrit.
    private int[] pointX = new int[Wall.MAX_POINTS];
    private int[] pointZ = new int[Wall.MAX_POINTS];
    private int[] pointU = new int[Wall.MAX_POINTS];
    private int[] pointBright = new int[Wall.MAX_POINTS];
    private int[] pointUpper = new int[Wall.MAX_POINTS];
    private int[] nextX = new int[Wall.MAX_POINTS];
    private int[] nextZ = new int[Wall.MAX_POINTS];
    private int[] nextU = new int[Wall.MAX_POINTS];
    private int[] nextBright = new int[Wall.MAX_POINTS];
    private int[] nextUpper = new int[Wall.MAX_POINTS];

    private final List<Strip> strips = new ArrayList<>();
    private final List<Strip> pending = new ArrayList<>();

    private int outOfTable;
    private boolean onScreen;

    // La pose, une fois par mur.
    private int topOfWall;
    private int bottomOfWall;
    private int centreX;
    private int centreY;
    private int leftClip;
    private int rightClip;

    public GouraudWall(int[] iterations) {
        this.iterations = iterations;
    }

    /** Les bandes du dernier mur traite, de gauche a droite. */
    public List<Strip> strips() {
        return strips;
    }

    /** Combien de morceaux debordaient de la table d'iterations ; voir {@link Wall#beyond}. */
    public int outOfTable() {
        return outOfTable;
    }

    /** Vrai si un morceau au moins du dernier pan tombe dans la fenetre. */
    public boolean onScreen() {
        return onScreen;
    }

    /**
     * Projette un pan de mur et en tire ses bandes.
     *
     * @param leftBright       la luminosite du coin BAS gauche
     * @param rightBright      celle du coin bas droit
     * @param leftUpperBright  celle du coin HAUT gauche
     * @param rightUpperBright celle du coin haut droit
     */
    public void draw(View view, Level.Wall wall, int playerY, int centreY,
            int leftClip, int rightClip, int leftBright, int rightBright,
            int leftUpperBright, int rightUpperBright, boolean goodRender) {
        strips.clear();
        outOfTable = 0;
        onScreen = false;

        this.topOfWall = wall.top() - playerY;
        this.bottomOfWall = wall.bottom() - playerY;
        if (topOfWall >= bottomOfWall) {
            return;
        }
        this.centreX = view.centreX();
        this.centreY = centreY;
        this.leftClip = leftClip;
        this.rightClip = rightClip;

        int left = wall.leftPoint();
        int right = wall.rightPoint();
        int x1 = view.rotX(left);
        int z1 = (short) view.rotZ(left);
        int x2 = view.rotX(right);
        int z2 = (short) view.rotZ(right);

        if (Wall.facingAway(x1, z1, x2, z2, centreX, view.rightX())) {
            return;
        }

        Wall.Cuts cuts = Wall.cuts(x1, z1, x2, z2, goodRender);
        subdivide(x1, z1, x2, z2, wall.length(), leftBright, rightBright,
                leftUpperBright, rightUpperBright, cuts.passes());
        walk(cuts.steps());
    }

    // ===== la subdivision =====

    /**
     * Coupe le pan en deux, puis chaque moitie en deux, et ainsi de suite.
     *
     * <p>On part de trois points — les deux bouts et leur milieu — et chaque passe en intercale
     * un entre chaque paire. Voir {@link Wall} pour les retenues d'un champ a l'autre.
     */
    private void subdivide(int x1, int z1, int x2, int z2, int length,
            int bright1, int bright2, int upper1, int upper2, int passes) {
        point(0, x1, z1, 0, bright1, upper1);
        point(1, (x1 + x2) >> 1, Wall.middle(z1, z2), length >> 1,
                Wall.middle(bright1, bright2), Wall.middle(upper1, upper2));
        point(2, x2, z2, length, bright2, upper2);
        int count = 3;

        for (int pass = 0; pass <= passes; pass++) {
            for (int i = 0; i < count; i++) {
                nextX[2 * i] = pointX[i];
                nextZ[2 * i] = pointZ[i];
                nextU[2 * i] = pointU[i];
                nextBright[2 * i] = pointBright[i];
                nextUpper[2 * i] = pointUpper[i];
            }
            for (int i = 0; i + 1 < count; i++) {
                int between = 2 * i + 1;
                nextX[between] = (pointX[i] + pointX[i + 1]) >> 1;
                int upper = pointUpper[i] + pointUpper[i + 1];
                nextZ[between] = (short) (pointZ[i] + pointZ[i + 1] + (upper >> 16)) >> 1;
                nextUpper[between] = (upper & 0xFFFF) >> 1;
                int bright = pointBright[i] + pointBright[i + 1];
                int u = (short) (pointU[i] + pointU[i + 1] + (bright >> 16));
                nextU[between] = u >> 1;
                nextBright[between] = (u & 1) << 15 | (bright & 0xFFFF) >> 1;
            }
            count = 2 * count - 1;

            int[] swap = pointX;
            pointX = nextX;
            nextX = swap;
            swap = pointZ;
            pointZ = nextZ;
            nextZ = swap;
            swap = pointU;
            pointU = nextU;
            nextU = swap;
            swap = pointBright;
            pointBright = nextBright;
            nextBright = swap;
            swap = pointUpper;
            pointUpper = nextUpper;
            nextUpper = swap;
        }
    }

    private void point(int i, int x, int z, int u, int bright, int upper) {
        pointX[i] = x;
        pointZ[i] = z;
        pointU[i] = u;
        pointBright[i] = bright & 0xFFFF;
        pointUpper[i] = upper & 0xFFFF;
    }

    // ===== du plan a l'ecran, morceau par morceau =====

    /**
     * Parcourt les points de coupe et emet une bande d'ecran pour chaque morceau.
     *
     * <p>Comme {@link Wall}, a une bizarrerie pres : des la premiere bande emise, les abscisses
     * sont comparees aux bords du cadre sur seize bits. Cela ne se voit que sur un pan dont un
     * bout se projette au-dela de trente-deux mille colonnes.
     */
    private void walk(int steps) {
        int at = 0;
        while (pointZ[at] <= 0) {
            at++;
            if (at >= steps) {
                return;                                // pas deux points devant : rien a voir
            }
        }
        int leftZ = pointZ[at];
        int leftX = pointX[at] / leftZ + centreX;
        int leftU = pointU[at];
        int leftBright = pointBright[at];
        int leftUpper = pointUpper[at];
        int leftTop = (short) (Fixed.div(topOfWall, leftZ) + centreY);
        int leftBottom = (short) (Fixed.div(bottomOfWall, leftZ) + centreY);

        for (at++; at <= steps; at++) {
            int rightX = pointX[at];
            int rightZ = pointZ[at];
            int rightU = pointU[at];
            int rightBright = pointBright[at];
            int rightUpper = pointUpper[at];
            if (rightZ > 0) {
                rightX = rightX / rightZ + centreX;
                int rightTop = (short) (Fixed.div(topOfWall, rightZ) + centreY);
                int rightBottom = (short) (Fixed.div(bottomOfWall, rightZ) + centreY);
                if ((onScreen ? (short) rightX : rightX) >= leftClip) {
                    if ((onScreen ? (short) leftX : leftX) >= rightClip) {
                        return;                        // tout le reste est hors du cadre
                    }
                    onScreen = true;
                    band((short) leftX, (short) rightX, leftU, rightU, leftZ, rightZ,
                            leftTop, rightTop, leftBottom, rightBottom,
                            (byte) (leftBright - Wall.BRIGHT_BIAS),
                            (byte) (rightBright - Wall.BRIGHT_BIAS),
                            (byte) (leftUpper - Wall.BRIGHT_BIAS),
                            (byte) (rightUpper - Wall.BRIGHT_BIAS));
                }
                leftTop = rightTop;
                leftBottom = rightBottom;
            }
            leftX = rightX;
            leftZ = rightZ;
            leftU = rightU;
            leftBright = rightBright;
            leftUpper = rightUpper;
        }
    }

    /**
     * Un morceau de mur : une bande d'ecran a remplir colonne par colonne.
     *
     * <p>Voir {@link Wall}, dont c'est le calcul avec une luminosite de plus.
     */
    private void band(int leftX, int rightX, int leftU, int rightU, int leftDist, int rightDist,
            int leftTop, int rightTop, int leftBottom, int rightBottom,
            int leftBright, int rightBright, int leftUpper, int rightUpper) {
        int width = (short) (rightX - leftX);
        if (width < 0) {
            return;
        }

        int iteration;
        if (width < iterations.length) {
            iteration = iterations[width];
        } else {
            iteration = Wall.beyond(width);
            outOfTable++;
        }
        int shift = (short) iteration;
        int steps = iteration >> 16;

        int x = leftX << 16;
        int xStep = (width << 16) >> shift;
        int u = leftU << 16;
        int uStep = ((rightU - leftU) << 16) >> shift;
        int dist = leftDist << 16;
        int distStep = ((rightDist - leftDist) << 16) >> shift;
        int top = leftTop << 16;
        int topStep = ((rightTop - leftTop) << 16) >> shift;
        int bottom = leftBottom << 16;
        int bottomStep = ((rightBottom - leftBottom) << 16) >> shift;
        // Les luminosites sont portees au double, pour garder un demi-niveau de precision.
        int bright = leftBright << 17;
        int brightStep = ((rightBright - leftBright) << 17) >> shift;
        int upper = leftUpper << 17;
        int upperStep = ((rightUpper - leftUpper) << 17) >> shift;

        pending.clear();
        int last = leftClip - 1;
        boolean drawn = false;
        for (int step = 0; step <= steps; step++) {
            int column = x >> 16;
            drawn = column > last;
            if (drawn) {
                last = column;
                if (column >= rightClip) {
                    strips.addAll(pending);            // on garde ce qui precede le bord
                    return;
                }
                pending.add(new Strip(column, u, dist, top, bottom, bright, upper));
            }
            x += xStep;
            u += uStep;
            dist += distStep;
            top += topStep;
            bottom += bottomStep;
            bright += brightStep;
            upper += upperStep;
        }
        if (drawn) {
            strips.addAll(pending);
        }
    }
}
