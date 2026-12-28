package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.ShadeTable;
import fr.eloane.ab3d2.full.level.TextureMaps;

/**
 * Le REMPLISSAGE d'une face : les pixels.
 *
 * <p>Les bords ont laisse, pour chaque colonne, l'ordonnee du haut et celle du bas avec leurs
 * coordonnees de texture. Le remplissage descend chaque colonne en interpolant la texture ; le
 * decoupage, ici, est vertical.
 *
 * <h2>L'inverse approche</h2>
 *
 * <p>Pour diviser par la hauteur de la colonne, le jeu multiplie par {@code 16384 / N}, lu dans
 * une table, et ne garde que la partie entiere de l'ecart. Au-dela de cinq cent onze lignes la
 * hauteur est RAMENEE a cinq cent onze, ce qui fausse la texture en gros plan. C'est l'image du
 * jeu, on la garde.
 *
 * <h2>Les quatre boucles</h2>
 *
 * <ul>
 *   <li>{@link #PLAIN} pose chaque texel a travers la rangee d'ombrage choisie ;
 *   <li>{@link #HOLES} fait de meme mais laisse le fond quand le texel vaut zero ;
 *   <li>{@link #GOURAUD} change de rangee d'ombrage A CHAQUE LIGNE ;
 *   <li>{@link #GLARE} lit le pixel DEJA pose a l'ecran et s'en sert comme second index : le
 *       reflet depend de ce qu'il y a derriere.
 * </ul>
 *
 * <h2>Le degrade oublie la decoupe du haut</h2>
 *
 * <p>Quand une colonne est coupee en haut, la texture est avancee du nombre de lignes perdues,
 * mais pas la CLARTE. Le degrade est donc decale vers le bas, et peut passer SOUS ZERO : il lit
 * alors une rangee d'ombrage AVANT celles des modeles. Defaut du jeu, garde.
 */
public final class ModelPaint {

    /** Le texel passe par la rangee d'ombrage. */
    public static final int PLAIN = 0;

    /** Le texel zero ne pose rien. */
    public static final int HOLES = 1;

    /** La clarte change a chaque ligne. */
    public static final int GOURAUD = 2;

    /** Le pixel deja pose sert de second index. */
    public static final int GLARE = 3;

    /** Jusqu'ou la table des inverses va. */
    public static final int MAX_ONE_OVER_N = 511;

    /** {@code 16384 / rang}. */
    private static final int[] ONE_OVER_N = new int[MAX_ONE_OVER_N + 1];

    static {
        for (int n = 1; n <= MAX_ONE_OVER_N; n++) {
            ONE_OVER_N[n] = 16384 / n;
        }
    }

    /**
     * Ce qui reste d'une coordonnee de texture : six bits entiers et seize fractionnaires.
     *
     * <p>Le masque est applique a chaque ligne, de sorte qu'une texture se REPETE au lieu de
     * sortir de ses bornes — il n'y a aucun autre garde-fou.
     */
    private static final int WRAP = 0x3FFFFF;

    private int offTable;
    private int offScreen;
    private int top;
    private int clamped;
    private int columns;
    private int pixels;

    /** Combien de lectures sont tombees hors de la table d'ombrage. */
    public int offTable() {
        return offTable;
    }

    /** Combien d'ecritures seraient tombees hors du tampon. */
    public int offScreen() {
        return offScreen;
    }

    /** Combien de fois le diviseur a ete ramene a la longueur de la table. */
    public int clamped() {
        return clamped;
    }

    /** Combien de colonnes ont ete peintes. */
    public int columns() {
        return columns;
    }

    /** Combien de pixels ont ete poses. */
    public int pixels() {
        return pixels;
    }

    /** La premiere ligne qu'a couverte la derniere colonne peinte. */
    public int top() {
        return top;
    }

    /**
     * Peint une face dont les bords sont deja traces.
     *
     * @param edges   les deux tables de colonnes, et la plage que le decoupage a retenue
     * @param kind    {@link #PLAIN}, {@link #HOLES}, {@link #GOURAUD} ou {@link #GLARE}
     * @param texture le deplacement de la texture dans le bloc, seconde banque comprise
     * @param palette le deplacement de la rangee d'ombrage, qui vaut -512 pour le miroitement
     * @param topClip la premiere ligne qu'on a le droit de peindre
     * @param botClip la premiere ligne qu'on n'a PLUS le droit de peindre
     * @return combien de colonnes ont effectivement ete peintes
     */
    public int fill(ModelEdges edges, int kind, int texture, int palette,
            TextureMaps maps, ShadeTable shades, Screen screen, int topClip, int botClip) {
        int painted = 0;
        int first = edges.first();
        for (int x = first; x <= first + edges.span(); x++) {
            if (column(edges, x, kind, texture, palette, maps, shades, screen,
                    topClip, botClip) > 0) {
                painted++;
            }
        }
        return painted;
    }

    /**
     * Une colonne : le decoupage vertical, les pentes, puis la boucle de pixels.
     *
     * @return combien de lignes elle a couvertes, zero si le decoupage l'a ecartee ; la
     *         premiere ligne se lit alors dans {@link #top()}
     */
    public int column(ModelEdges edges, int x, int kind, int texture, int palette,
            TextureMaps maps, ShadeTable shades, Screen screen, int topClip, int botClip) {
        int edgeTop = edges.topY(x);
        int edgeBottom = edges.botY(x);
        top = edgeTop;
        if (edgeTop >= botClip || edgeBottom <= topClip) {
            return 0;
        }
        top = Math.max(edgeTop, topClip);
        int bottom = Math.min(edgeBottom, botClip);
        int count = bottom - top;
        if (count <= 0) {
            return 0;
        }

        int height = edgeBottom - edgeTop;
        int du = edges.botU(x) - edges.topU(x);
        int dv = edges.botV(x) - edges.topV(x);
        int pu = edges.topU(x);
        int pv = edges.topV(x);
        int hidden = top - edgeTop;
        if (hidden != 0) {
            int inverse = inverse(height);
            pu += scaled(du * hidden, inverse);
            pv += scaled(dv * hidden, inverse);
        }
        int inverse = inverse(height);
        int stepU = scaled(du, inverse);
        int stepV = scaled(dv, inverse);

        // La clarte, en huit bits de fraction : son octet haut est la rangee d'ombrage.
        int light = 0;
        int stepLight = 0;
        if (kind == GOURAUD) {
            light = edges.topBright(x) << 8;
            stepLight = ((edges.botBright(x) - edges.topBright(x)) * inverse) << 2 >> 8;
        }

        if (top < 0 || bottom > Screen.HEIGHT) {
            offScreen++;
            return 0;
        }
        int at = screen.line(top) + x;
        byte[] out = screen.pixels();
        byte[] rows = shades.bytes();
        columns++;

        for (int i = 0; i < count; i++) {
            pu &= WRAP;
            pv &= WRAP;
            int texel = maps.texel(texture, (pv >> 16 << 8) | (pu >> 16));
            pixels++;
            switch (kind) {
                case HOLES -> {
                    if (texel != 0) {
                        out[at] = shade(rows, palette + texel);
                    }
                }
                case GOURAUD -> {
                    out[at] = shade(rows, palette + ((light & ~0xFF) | texel));
                    light += stepLight;
                }
                case GLARE -> {
                    if (texel != 0) {
                        int below = out[at] & 0xFF;
                        out[at] = shade(rows, palette + (short) ((texel << 9) | below));
                    }
                }
                default -> out[at] = shade(rows, palette + texel);
            }
            pu += stepU;
            pv += stepV;
            at += Screen.WIDTH;
        }
        return count;
    }

    /** Un octet de la table d'ombrage, ou zero si le deplacement en sort. */
    private byte shade(byte[] rows, int at) {
        if (at < 0 || at >= rows.length) {
            offTable++;
            return 0;
        }
        return rows[at];
    }

    /** L'inverse approche d'une hauteur de colonne, toujours positive. */
    private int inverse(int height) {
        if (height > MAX_ONE_OVER_N) {
            clamped++;
            return ONE_OVER_N[MAX_ONE_OVER_N];
        }
        return ONE_OVER_N[height];
    }

    /** {@code value} divise par la hauteur dont on donne l'inverse ; la fraction est perdue. */
    private static int scaled(int value, int inverse) {
        return ((value >> 16) * inverse) << 2;
    }
}
