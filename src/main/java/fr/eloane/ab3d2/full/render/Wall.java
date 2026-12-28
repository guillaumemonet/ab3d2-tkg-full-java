package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Un pan de mur, de la carte a l'ecran.
 *
 * <p>Le pan est un segment vertical : deux sommets du plan, un haut et un bas communs. Le haut et
 * le bas d'un mur ne varient pas lineairement d'un bout a l'autre de l'ecran, et interpoler en
 * ligne droite entre les deux bouts tordrait les murs vus de biais.
 *
 * <p>Le jeu s'en tire sans diviser par colonne : il <b>coupe le pan en deux, puis encore en
 * deux</b>, jusqu'a ce que chaque morceau soit assez court pour qu'une droite y passe sans qu'on
 * le voie. Chaque coupe est une moyenne, et seuls les points de coupe coutent une division. Entre
 * eux, tout est interpole.
 *
 * <p>Combien de coupes ? Un mur large a l'ecran, tres oblique ou tres proche en demande
 * davantage. C'est un reglage, pas une formule : voir {@link #cuts}.
 *
 * <p>L'abscisse de texture et la luminosite sont moyennees <b>ensemble</b> : la retenue de la
 * luminosite passe dans l'abscisse, et le bit perdu par l'abscisse revient en tete de la
 * luminosite. Les deux valeurs sortent donc legerement liees. Seul le tout premier milieu y
 * echappe, calcule champ par champ.
 *
 * <p>Ce que cette classe rend n'est pas une image mais la <b>geometrie</b> : une bande par
 * colonne d'ecran, avec son haut, son bas, sa distance et ou lire la texture. {@link WallPaint}
 * plaque les pixels ensuite.
 */
public final class Wall {

    /**
     * Une colonne d'ecran couverte par le mur.
     *
     * <p>Toutes les valeurs sauf {@code x} sont en virgule fixe 16.16 : elles s'additionnent
     * d'une colonne a la suivante sans jamais arrondir.
     *
     * @param x        l'abscisse a l'ecran
     * @param u        ou lire la texture, en abscisse
     * @param distance la distance au point de vue, qui servira a l'eclairage
     * @param top      le haut du pan sur cette colonne
     * @param bottom   le bas du pan
     * @param bright   le double de la luminosite
     */
    public record Strip(int x, int u, int distance, int top, int bottom, int bright) {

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

    /** Combien de points de coupe au plus. */
    static final int MAX_POINTS = 600;

    /** Le zero de l'echelle des luminosites recues. */
    static final int BRIGHT_BIAS = 300;

    /**
     * Pour une largeur a l'ecran, en combien de pas la parcourir : le nombre de pas moins un dans
     * les seize bits hauts, son logarithme dans les seize bits bas.
     */
    private final int[] iterations;

    // Les points de coupe, et le tampon ou la passe suivante s'ecrit.
    private int[] pointX = new int[MAX_POINTS];
    private int[] pointZ = new int[MAX_POINTS];
    private int[] pointU = new int[MAX_POINTS];
    private int[] pointBright = new int[MAX_POINTS];
    private int[] nextX = new int[MAX_POINTS];
    private int[] nextZ = new int[MAX_POINTS];
    private int[] nextU = new int[MAX_POINTS];
    private int[] nextBright = new int[MAX_POINTS];

    private final List<Strip> strips = new ArrayList<>();
    private final List<Strip> pending = new ArrayList<>();

    /** Combien de morceaux du dernier pan debordaient de la table d'iterations. */
    private int outOfTable;
    private boolean onScreen;

    // La pose, une fois par mur.
    private int topOfWall;
    private int bottomOfWall;
    private int centreX;
    private int centreY;
    private int leftClip;
    private int rightClip;

    public Wall(int[] iterations) {
        this.iterations = iterations;
    }

    /** Les bandes du dernier mur traite, de gauche a droite. */
    public List<Strip> strips() {
        return strips;
    }

    /**
     * Combien de morceaux du dernier pan etaient plus larges que la table ne le prevoit.
     *
     * <p>Zero presque toujours : voir {@link #beyond}.
     */
    public int outOfTable() {
        return outOfTable;
    }

    /** Vrai si un morceau au moins du dernier pan tombe dans la fenetre : la carte le retient. */
    public boolean onScreen() {
        return onScreen;
    }

    /**
     * Projette un pan de mur et en tire ses bandes.
     *
     * @param playerY     la hauteur de l'oeil, a laquelle le haut et le bas du pan sont ramenes
     * @param centreY     l'horizon, qui descend ou monte quand le joueur leve les yeux
     * @param leftClip    la fenetre de dessin du secteur, bornes de {@link ZoneClip}
     * @param leftBright  la luminosite du coin gauche, puis celle du coin droit
     * @param goodRender  le reglage de finesse : il multiplie le nombre de coupes
     */
    public void draw(View view, Level.Wall wall, int playerY, int centreY,
            int leftClip, int rightClip, int leftBright, int rightBright, boolean goodRender) {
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

        if (facingAway(x1, z1, x2, z2, centreX, view.rightX())) {
            return;
        }

        Cuts cuts = cuts(x1, z1, x2, z2, goodRender);
        subdivide(x1, z1, x2, z2, wall.length(), leftBright, rightBright, cuts.passes());
        walk(cuts.steps());
    }

    // ===== le mur est-il face a nous ? =====

    /**
     * Le pan tourne-t-il le dos a la camera, ou tombe-t-il entierement hors du cadre ?
     *
     * <p>{@link GouraudWall} s'en remet au meme tri.
     */
    static boolean facingAway(int x1, int z1, int x2, int z2, int centreX, int rightX) {
        if (z1 > 0) {
            return z2 > 0
                    ? crossedOver(x1, z1, x2, z2, centreX, rightX)
                    : rightBehind(x1, z1, x2, z2);
        }
        return z2 <= 0 || leftBehind(x1, z1, x2, z2);
    }

    /**
     * Le bout gauche est derriere la camera : on coupe le segment sur le plan de la camera et
     * l'on regarde de quel cote le morceau restant tombe.
     */
    static boolean leftBehind(int x1, int z1, int x2, int z2) {
        int slope = (x1 - x2) / (short) (z1 - z2);
        return x2 - slope * z2 >= x2 / z2;
    }

    /** Le bout droit est derriere la camera : la meme chose, de l'autre cote. */
    static boolean rightBehind(int x1, int z1, int x2, int z2) {
        int slope = (x2 - x1) / (short) (z2 - z1);
        return x1 - slope * z1 <= x1 / z1;
    }

    /**
     * Les deux bouts sont devant : le mur ne compte que si son bout gauche se projette bien a
     * gauche du droit, et dans l'ecran.
     *
     * <p>Un bout gauche a droite du bout droit veut dire qu'on voit le mur par derriere.
     */
    static boolean crossedOver(int x1, int z1, int x2, int z2, int centreX, int rightX) {
        int screenLeft = x1 / z1 + centreX;
        int screenRight = x2 / z2 + centreX;
        return screenLeft >= rightX || screenLeft >= screenRight || screenRight < 0;
    }

    // ===== combien de coupes =====

    /**
     * Ce que {@link #cuts} decide.
     *
     * @param passes combien de fois le pan est recoupe, une fois le premier milieu pris et une
     *               premiere passe faite ; moins un quand cette passe-la est de trop
     * @param steps  combien de morceaux en sortent
     */
    record Cuts(int passes, int steps) { }

    /**
     * Combien de fois couper le pan en deux.
     *
     * <p>La finesse monte quand le mur est large a l'ecran, tres oblique ou tres proche, et
     * baisse quand il est loin. {@code steps} vaut toujours deux puissance {@code passes + 2}.
     */
    static Cuts cuts(int x1, int z1, int x2, int z2, boolean goodRender) {
        int passes = 2;
        if (goodRender) {
            passes = 4;
        } else {
            int width = Math.abs(x2 - x1);
            if (width >= 256 * 128) {
                passes++;
            }
            if (width >= 512 * 128) {
                passes++;
            }
        }

        int slant = (short) (z2 - z1);
        if (slant < 0) {
            slant = (short) -slant;
        }
        if (slant >= 512 && goodRender) {
            passes++;
        } else {
            if (slant <= 256) {
                passes--;
            }
            if (slant <= 128) {
                passes--;
            }
        }

        int near = Math.max(z1, z2);
        if (near <= 32) {
            passes++;
        }
        if (near <= 64) {
            passes++;
        }
        // Chaque palier d'eloignement retire une coupe, jusqu'a moins une.
        for (int far = 128; far <= 512 && near >= far && passes >= 0; far *= 2) {
            passes--;
        }
        passes = Math.min(passes, 5);
        return new Cuts(passes, 1 << (passes + 2));
    }

    // ===== la subdivision =====

    /** La moyenne de deux valeurs de seize bits ; leur somme reboucle si elle deborde. */
    static int middle(int a, int b) {
        return (short) (a + b) >> 1;
    }

    /**
     * Coupe le pan en deux, puis chaque moitie en deux, et ainsi de suite.
     *
     * <p>On part de trois points — les deux bouts et leur milieu — et chaque passe en intercale
     * un entre chaque paire.
     */
    private void subdivide(int x1, int z1, int x2, int z2, int length,
            int bright1, int bright2, int passes) {
        point(0, x1, z1, 0, bright1);
        point(1, (x1 + x2) >> 1, middle(z1, z2), length >> 1, middle(bright1, bright2));
        point(2, x2, z2, length, bright2);
        int count = 3;

        for (int pass = 0; pass <= passes; pass++) {
            for (int i = 0; i < count; i++) {
                nextX[2 * i] = pointX[i];
                nextZ[2 * i] = pointZ[i];
                nextU[2 * i] = pointU[i];
                nextBright[2 * i] = pointBright[i];
            }
            for (int i = 0; i + 1 < count; i++) {
                int between = 2 * i + 1;
                nextX[between] = (pointX[i] + pointX[i + 1]) >> 1;
                nextZ[between] = middle(pointZ[i], pointZ[i + 1]);
                // La luminosite, non signee ici, prete sa retenue a l'abscisse de texture et
                // recoit en tete le bit que la moitie de celle-ci laisse tomber.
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
        }
    }

    private void point(int i, int x, int z, int u, int bright) {
        pointX[i] = x;
        pointZ[i] = z;
        pointU[i] = u;
        pointBright[i] = bright & 0xFFFF;
    }

    /**
     * Ce que la table d'iterations dirait si elle allait plus loin.
     *
     * <p>Elle ne porte que cinq cent douze largeurs, et un morceau de mur peut en depasser : il
     * suffit qu'un de ses bouts se projette tres loin a gauche pendant que l'autre reste dans le
     * cadre. Le jeu lit alors au-dela de sa table, ce qui n'est pas reproductible. On prolonge
     * donc la regle qu'elle suit partout ailleurs — la puissance de deux immediatement
     * superieure a la largeur. C'est le SEUL endroit du rendu des murs ou l'on s'ecarte, et
     * {@link #outOfTable()} le compte.
     */
    static int beyond(int width) {
        int shift = 0;
        while ((1 << shift) < width) {
            shift++;
        }
        return (((1 << shift) - 1) << 16) | shift;
    }

    // ===== du plan a l'ecran, morceau par morceau =====

    /**
     * Parcourt les points de coupe et emet une bande d'ecran pour chaque morceau.
     *
     * <p>Les points derriere la camera sont sautes jusqu'au premier qui soit devant ; apres
     * quoi chaque paire de points consecutifs devient un morceau. Un morceau qui tombe
     * entierement a gauche de la fenetre est saute, et le premier qui commence au-dela du bord
     * droit arrete tout, les suivants etant plus a droite encore.
     *
     * <p>Un point derriere la camera ne se projette pas : le morceau qui le suit garde son
     * abscisse du plan et la compare a une borne d'ecran, comme le jeu.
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
        int leftTop = (short) (Fixed.div(topOfWall, leftZ) + centreY);
        int leftBottom = (short) (Fixed.div(bottomOfWall, leftZ) + centreY);

        for (at++; at <= steps; at++) {
            int rightX = pointX[at];
            int rightZ = pointZ[at];
            int rightU = pointU[at];
            int rightBright = pointBright[at];
            if (rightZ > 0) {
                rightX = rightX / rightZ + centreX;
                int rightTop = (short) (Fixed.div(topOfWall, rightZ) + centreY);
                int rightBottom = (short) (Fixed.div(bottomOfWall, rightZ) + centreY);
                if (rightX >= leftClip) {
                    if (leftX >= rightClip) {
                        return;                        // tout le reste est hors du cadre
                    }
                    onScreen = true;
                    // La luminosite ne garde qu'un octet, ce qui efface ce que la subdivision
                    // y a fait deborder.
                    band((short) leftX, (short) rightX, leftU, rightU, leftZ, rightZ,
                            leftTop, rightTop, leftBottom, rightBottom,
                            (byte) (leftBright - BRIGHT_BIAS),
                            (byte) (rightBright - BRIGHT_BIAS));
                }
                leftTop = rightTop;
                leftBottom = rightBottom;
            }
            leftX = rightX;
            leftZ = rightZ;
            leftU = rightU;
            leftBright = rightBright;
        }
    }

    /**
     * Un morceau de mur : une bande d'ecran a remplir colonne par colonne.
     *
     * <p>Rien n'y est divise : la table d'iterations donne pour chaque largeur la puissance de
     * deux immediatement superieure, et chaque pas est un simple decalage.
     *
     * <p>Plusieurs pas peuvent tomber dans la meme colonne quand le morceau est etroit : ceux-la
     * sont sautes. Et si le DERNIER pas y tombe, le jeu perd le morceau entier.
     */
    private void band(int leftX, int rightX, int leftU, int rightU, int leftDist, int rightDist,
            int leftTop, int rightTop, int leftBottom, int rightBottom,
            int leftBright, int rightBright) {
        int width = (short) (rightX - leftX);
        if (width < 0) {
            return;
        }

        int iteration;
        if (width < iterations.length) {
            iteration = iterations[width];
        } else {
            iteration = beyond(width);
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
        // La luminosite est portee au double, pour garder un demi-niveau de precision.
        int bright = leftBright << 17;
        int brightStep = ((rightBright - leftBright) << 17) >> shift;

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
                pending.add(new Strip(column, u, dist, top, bottom, bright));
            }
            x += xStep;
            u += uStep;
            dist += distStep;
            top += topStep;
            bottom += bottomStep;
            bright += brightStep;
        }
        if (drawn) {
            strips.addAll(pending);
        }
    }
}
