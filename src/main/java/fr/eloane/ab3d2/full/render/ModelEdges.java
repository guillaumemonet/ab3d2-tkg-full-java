package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.VectorModel;

/**
 * Les BORDS d'une face : pour chaque colonne de l'ecran, ou le polygone commence et ou il
 * finit.
 *
 * <p>Un polygone est peint colonne par colonne, de gauche a droite, comme les murs et le ciel.
 * Les deux tables sont donc indexees par la COLONNE, et chaque entree porte le bord d'un trait
 * vertical : son ordonnee, ses deux coordonnees de texture, et sa clarte quand la face est en
 * degrade.
 *
 * <p>Le SENS de l'arete decide du bord : vers la DROITE elle nourrit la table du haut, vers la
 * gauche celle du bas, et une arete verticale ne nourrit rien. Le contour d'une face visible
 * tourne toujours dans le meme sens, cela suffit donc a separer les deux.
 *
 * <p>Avant la premiere arete, les deux bornes de l'objet sont posees a l'ENVERS, et chaque arete
 * les resserre.
 *
 * <p>Quand une arete deborde a droite, le jeu ecrit jusqu'a la colonne de decoupe INCLUSE, qu'il
 * ne relit jamais : les tables ont une colonne de rab pour la recevoir.
 */
public final class ModelEdges {

    /** Combien de colonnes les tables portent : une de plus que l'ecran. */
    public static final int COLUMNS = Screen.WIDTH + 1;

    /** La borne gauche avant toute arete : trois fois la largeur de l'ecran. */
    private static final int BEYOND_RIGHT = 960;

    /** La borne droite avant toute arete. */
    private static final int BEYOND_LEFT = -10;

    private final int[] topY = new int[COLUMNS];
    private final int[] topU = new int[COLUMNS];
    private final int[] topV = new int[COLUMNS];
    private final int[] topBright = new int[COLUMNS];
    private final int[] botY = new int[COLUMNS];
    private final int[] botU = new int[COLUMNS];
    private final int[] botV = new int[COLUMNS];
    private final int[] botBright = new int[COLUMNS];

    private int left;
    private int right;
    private boolean drawn;
    private int first;
    private int span;

    /** L'ordonnee du bord haut a la colonne donnee. */
    public int topY(int x) {
        return topY[x];
    }

    /** L'abscisse de texture du bord haut, en seize-seize. */
    public int topU(int x) {
        return topU[x];
    }

    /** L'ordonnee de texture du bord haut, en seize-seize. */
    public int topV(int x) {
        return topV[x];
    }

    /** La clarte du bord haut ; n'a de sens que si la face est en degrade. */
    public int topBright(int x) {
        return topBright[x];
    }

    /** L'ordonnee du bord bas a la colonne donnee. */
    public int botY(int x) {
        return botY[x];
    }

    /** L'abscisse de texture du bord bas, en seize-seize. */
    public int botU(int x) {
        return botU[x];
    }

    /** L'ordonnee de texture du bord bas, en seize-seize. */
    public int botV(int x) {
        return botV[x];
    }

    /** La clarte du bord bas ; n'a de sens que si la face est en degrade. */
    public int botBright(int x) {
        return botBright[x];
    }

    /** La colonne la plus a gauche qu'une arete ait touchee. */
    public int left() {
        return left;
    }

    /** La colonne la plus a droite qu'une arete ait touchee. */
    public int right() {
        return right;
    }

    /** Vrai si au moins une arete a nourri les tables. */
    public boolean drawn() {
        return drawn;
    }

    /** La premiere colonne a peindre, une fois le decoupage fait. */
    public int first() {
        return first;
    }

    /**
     * Combien de colonnes a peindre MOINS UNE, une fois le decoupage fait.
     */
    public int span() {
        return span;
    }

    /** Remet les bornes a l'envers, avant la premiere arete d'une face. */
    public void start() {
        left = BEYOND_RIGHT;
        right = BEYOND_LEFT;
        drawn = false;
    }

    /**
     * Pose dans les tables tous les bords d'une face.
     *
     * @param face      la face, dont le contour se ferme sur une copie de son premier point
     * @param pts       les points du modele, projetes et eclaires
     * @param leftClip  la premiere colonne qu'on a le droit de peindre
     * @param rightClip la premiere colonne qu'on n'a PLUS le droit de peindre
     * @param gouraud   vrai si la face est en degrade, auquel cas les clartes sont interpolees
     */
    public void lines(VectorModel.Face face, ModelPoints pts, int leftClip, int rightClip,
            boolean gouraud) {
        int[] at = face.point();
        int[] u = face.u();
        int[] v = face.v();
        for (int i = 0; i < face.lines(); i++) {
            int a = at[i];
            int b = at[i + 1];
            int xa = pts.screenX(a);
            int ya = pts.screenY(a);
            int xb = pts.screenX(b);
            int yb = pts.screenY(b);
            if (xb > xa) {
                edge(topY, topU, topV, topBright,
                        xa, ya, u[i], v[i], pts.bright(a),
                        xb, yb, u[i + 1], v[i + 1], pts.bright(b),
                        leftClip, rightClip, gouraud);
            } else if (xb < xa) {
                edge(botY, botU, botV, botBright,
                        xb, yb, u[i + 1], v[i + 1], pts.bright(b),
                        xa, ya, u[i], v[i], pts.bright(a),
                        leftClip, rightClip, gouraud);
            }
        }
    }

    /**
     * Une arete, deja retournee pour aller de la gauche vers la droite : {@code xLo < xHi}.
     *
     * <p>Le garde-fou de {@link ModelFace} a borne les coordonnees d'ecran a
     * {@link ModelFace#GUARDBAND} : aucun ecart ne deborde.
     */
    private void edge(int[] y, int[] u, int[] v, int[] bright,
            int xLo, int yLo, int uLo, int vLo, int bLo,
            int xHi, int yHi, int uHi, int vHi, int bHi,
            int leftClip, int rightClip, boolean gouraud) {
        if (xLo >= rightClip || xHi <= leftClip) {
            return;
        }
        int from = Math.max(xLo, leftClip);
        int to = Math.min(xHi, rightClip);             // incluse : voir la colonne de rab
        left = Math.min(left, from);
        right = xHi >= rightClip ? rightClip - 1 : Math.max(right, xHi);
        drawn = true;

        int width = xHi - xLo;
        int hidden = from - xLo;
        int stepY = ((yHi - yLo) << 16) / width;
        int stepU = ((uHi - uLo) << 16) / width;
        int stepV = ((vHi - vLo) << 16) / width;
        int py = (yLo << 16) + stepY * hidden;
        int pu = (uLo << 16) + stepU * hidden;
        int pv = (vLo << 16) + stepV * hidden;
        for (int x = from; x <= to; x++) {
            y[x] = py >> 16;
            u[x] = pu;
            v[x] = pv;
            py += stepY;
            pu += stepU;
            pv += stepV;
        }
        if (gouraud) {
            int stepBright = ((bHi - bLo) << 16) / width;
            int light = (bLo << 16) + stepBright * hidden;
            for (int x = from; x <= to; x++) {
                bright[x] = light >> 16;
                light += stepBright;
            }
        }
    }

    /**
     * Ramene les bornes laissees par les aretes dans la fenetre, et en tire la plage de colonnes
     * a peindre. Rend faux quand il n'en reste rien ; une face large d'une seule colonne est
     * jetee aussi.
     */
    public boolean clip(int leftClip, int rightClip) {
        int from = Math.max(left, leftClip);
        int to = Math.min(right, rightClip);
        if (!drawn || to <= from) {
            return false;
        }
        first = from;
        span = to - from;
        return true;
    }
}
