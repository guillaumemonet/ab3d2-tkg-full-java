package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Une surface horizontale — sol, plafond ou plan d'eau — de la carte a l'ecran.
 *
 * <p>Un mur se projette colonne par colonne ; une surface horizontale, LIGNE par ligne : sur une
 * ligne d'ecran donnee, un sol est a distance CONSTANTE du point de vue. Toute la ligne partage
 * donc une seule distance, un seul eclairage, un seul pas de texture.
 *
 * <p>Le travail se fait en deux temps :
 *
 * <ol>
 *   <li>on <b>trace le contour</b> du polygone a l'ecran, pour remplir deux tables, une
 *       d'abscisses gauches et une d'abscisses droites, une case par ligne d'ecran. Chaque arete
 *       sait de quel cote elle borne : a droite si elle descend, a gauche si elle monte ;</li>
 *   <li>on <b>balaie les lignes</b> entre le haut et le bas ainsi obtenus. Pour chacune, la
 *       distance se lit dans une table d'inverses, et la position de depart dans la texture
 *       vient d'une rotation du regard.</li>
 * </ol>
 *
 * <p>Trois choses ne se devinent pas :
 *
 * <ul>
 *   <li>la hauteur du sol au-dessus de l'oeil est multipliee par <b>107</b> en plein ecran, la
 *       ou la vue encadree la multiplie par soixante-quatre. C'est la meme correction d'aspect
 *       que {@link View}, posee autrement ;</li>
 *   <li>cette hauteur corrigee est ensuite TRONQUEE a seize bits avant de rencontrer la table
 *       d'inverses : un sol tres haut au-dessus de la tete reboucle ;</li>
 *   <li>un polygone dont aucun sommet n'est devant la camera n'est pas forcement invisible : s'il
 *       a des sommets a gauche ET a droite de la fenetre, il la traverse.</li>
 * </ul>
 *
 * <p>Ce que cette classe rend n'est pas une image mais la <b>geometrie</b> : une tranche par
 * ligne d'ecran, avec ses deux bords, sa distance, son eclairage et ou lire la texture.
 * {@link FlatPaint} plaque les pixels ensuite.
 *
 * <p>Il y a DEUX eclairages, et {@link #gouraud} choisit. Le premier ne regarde que la distance :
 * toute la ligne prend la meme rangee d'ombrage. Le second part des luminosites des SOMMETS, les
 * interpole le long du contour en meme temps que les abscisses, puis le long de chaque ligne.
 *
 * <p>N'est pas porte le mode demi-hauteur.
 */
public final class Flat {

    /**
     * Une ligne d'ecran couverte par la surface.
     *
     * @param y        la ligne a l'ecran
     * @param left     l'abscisse ou la ligne commence, incluse
     * @param right    celle ou elle finit, exclue
     * @param distance la distance au point de vue, commune a toute la ligne
     * @param bright   le rang de la table d'ombrage, de 0 a 28
     * @param texture  ou lire la texture au depart de la ligne : l'ordonnee dans les seize bits
     *                 hauts, l'abscisse dans les bas, chacune en huit-huit
     * @param step     de combien avancer dans la texture a chaque pixel, range de meme
     * @param leftBright  le rang d'ombrage du rendu INTERPOLE, en huit-huit : il remplace
     *                    {@code bright}, qui reste a zero quand ce rendu-la est choisi
     * @param brightSpeed de combien ce rang avance a chaque pixel, de meme
     * @param toBottom    combien de lignes restent jusqu'au bord de l'image, du cote ou la
     *                    surface s'eloigne : l'EAU s'en sert pour borner son reflet
     */
    public record Span(int y, int left, int right, int distance, int bright,
            int texture, int step, int leftBright, int brightSpeed, int toBottom) {

        /** La largeur de la tranche, en pixels. */
        public int width() {
            return right - left;
        }
    }

    /** Le milieu de la table d'ombrage, le plus clair qu'une ligne puisse etre. */
    private static final int MAX_BRIGHT = 28;

    /** La meme borne pour le rendu interpole, qui atteint deux rangees de plus. */
    private static final int MAX_GOURAUD = 30;

    /** L'arrondi de l'avance du degrade quand la ligne est recadree : un pixel sur quatre. */
    private static final int ROUND = 256 * 4;

    /**
     * La correction d'aspect du plein ecran, en deux facteurs approches : la hauteur de l'oeil
     * au-dessus du sol prend le premier, l'abscisse de depart dans la texture le second, ramenee
     * ensuite de onze bits.
     */
    private static final int ASPECT_HEIGHT = 107;
    private static final int ASPECT_LEFT = 1229;

    /** Le facteur qui ramene le pas de texture a l'echelle du plein ecran. */
    private static final int ASPECT_STEP = 77;

    /**
     * Les tables d'abscisses puis de luminosites, bout a bout : mille vingt-quatre lignes
     * chacune.
     *
     * <p>Un contour ne s'inscrit jamais a plus de cinq cent douze lignes de l'horizon.
     */
    private static final int TABLE = 1024;
    private static final int LEFT = 0;
    private static final int RIGHT = TABLE;
    private static final int LEFT_BRIGHT = 2 * TABLE;
    private static final int RIGHT_BRIGHT = 3 * TABLE;
    private final int[] edges = new int[4 * TABLE];

    /** La table des inverses : 16384 divise par un nombre de lignes d'ecran. */
    private static final int[] ONE_OVER_N = new int[512];

    static {
        for (int n = 1; n < ONE_OVER_N.length; n++) {
            ONE_OVER_N[n] = 16384 / n;
        }
    }

    private final List<Span> spans = new ArrayList<>();

    // La pose, posee une fois par image.
    private View view;
    private int playerX;
    private int playerZ;
    private int floorYOff;
    private int wobbleX;
    private int wobbleZ;
    private int sin;
    private int cos;
    private int centreY;
    private int bottomY;
    private int topClip;
    private int bottomClip;

    // Le secteur en cours, pose une fois par secteur.
    private int topOfRoom;
    private int bottomOfRoom;
    private int zoneBright;
    private int leftClip;
    private int rightClip;
    private boolean ownZone;

    // L'etat d'une surface, du trace du contour au balayage des lignes.
    private int minZ;
    private int bottomLine;
    private int eyeToFloor;
    private int top;
    private int bottom;
    private boolean drawIt;
    private boolean anyClipping;
    /** Vrai quand la surface est AU-DESSUS de l'oeil. */
    private boolean above;
    /** Combien de lignes restent jusqu'au bord de l'image, pour la ligne en cours. */
    private int toBottom;
    // La ligne en cours : ses bords recadres, sa largeur avant recadrage, et combien de colonnes
    // le recadrage a retirees a gauche.
    private int leftEdge;
    private int rightEdge;
    private int fullWidth;
    private int skipped;
    private int offTable;

    /** La teinte d'eau plein ecran, que le balayage pose quand il renonce a dessiner. */
    private int waterTint;

    /** Vrai si le niveau a de l'eau du tout : sans cela, aucun plan d'eau ne se dessine. */
    private boolean anyWater = true;

    /** Vrai quand le joueur a choisi l'ombrage INTERPOLE des sols : un reglage, pas un etat. */
    private boolean gouraud;

    // D'ou le rendu interpole tire ses luminosites de coin : la table a plat de l'eclairage, et
    // le rang ou commence la surface en cours — secteur, etage et sol-ou-plafond compris.
    private int[] pointBrights;
    private int brightsAt;

    /**
     * Pose le point de vue, pour toute une image.
     *
     * @param playerY   la hauteur de l'oeil, au deux-cent-cinquante-sixieme
     * @param wobbleX   le balancement du pas, deja projete : il deplace le point de vue
     *                  PERPENDICULAIREMENT au regard, et c'est pourquoi il s'ajoute en croix
     * @param centreY   l'horizon, qui monte et descend quand le joueur leve les yeux
     * @param margin    les bandes noires en haut et en bas de l'image, un reglage du joueur
     */
    public void eye(View view, int playerX, int playerZ, int playerY,
            int wobbleX, int wobbleZ, int sin, int cos, int centreY, int margin) {
        this.view = view;
        this.playerX = playerX;
        this.playerZ = playerZ;
        this.floorYOff = (short) (playerY >> 6);
        this.wobbleX = wobbleX;
        this.wobbleZ = wobbleZ;
        this.sin = sin;
        this.cos = cos;
        this.centreY = centreY;
        this.bottomY = view.height();
        this.topClip = margin;
        this.bottomClip = bottomY - margin;
    }

    /**
     * Pose le secteur en cours de dessin.
     *
     * @param topOfRoom    le plafond et le plancher du secteur, qui bornent ce qu'il peut
     *                     montrer : une surface en dehors appartient a un autre etage
     * @param bright       la luminosite du secteur, qui s'ajoute a celle de la surface
     * @param leftClip     la fenetre de dessin du secteur, bornes de {@link ZoneClip}
     * @param ownZone      vrai si c'est le secteur ou le joueur se tient, ce qui decide seul de
     *                     la teinte d'eau plein ecran
     */
    public void room(int topOfRoom, int bottomOfRoom, int bright,
            int leftClip, int rightClip, boolean ownZone) {
        this.topOfRoom = topOfRoom;
        this.bottomOfRoom = bottomOfRoom;
        this.zoneBright = bright;
        this.leftClip = leftClip;
        this.rightClip = rightClip;
        this.ownZone = ownZone;
    }

    /** Dit si le niveau comporte de l'eau. Sinon, aucun plan d'eau n'est dessine. */
    public void water(boolean any) {
        this.anyWater = any;
    }

    /**
     * Choisit l'ombrage INTERPOLE des sols.
     *
     * <p>C'est un reglage du joueur, et il vaut pour toute l'image. L'eclairage ne se deduit
     * alors plus de la distance seule mais des luminosites des SOMMETS, interpolees le long du
     * contour puis le long de chaque ligne.
     */
    public void gouraud(boolean on) {
        this.gouraud = on;
    }

    /**
     * Ou le rendu interpole lit les luminosites des sommets.
     *
     * <p>{@code at} est un rang dans la table a plat de {@link Lights}, pose une fois par
     * surface : voir {@link Scene#flatBrightsAt}. Un sommet y ajoute son propre rang, quatre
     * valeurs par point de bord. Ce rang va jusqu'a QUINZE la ou un secteur n'a que dix points :
     * il deborde donc sur le secteur suivant, et c'est pourquoi la table est a plat.
     */
    public void brights(int[] table, int at) {
        this.pointBrights = table;
        this.brightsAt = at;
    }

    /** Les tranches de la derniere surface traitee, de haut en bas. */
    public List<Span> spans() {
        return spans;
    }

    /**
     * La teinte d'eau a passer sur toute l'image.
     *
     * <p>Zero sans teinte, quinze quand le joueur voit la surface de l'eau d'en dessous ou
     * d'au-dessus, et tout a un quand il a exactement les yeux dedans. Elle s'arme en RENONCANT
     * a dessiner le plan d'eau, et ne se remet a zero qu'au debut de l'image.
     */
    public int waterTint() {
        return waterTint;
    }

    /** Remet la teinte d'eau a zero, au debut d'une image. */
    public void clearWaterTint() {
        waterTint = 0;
    }

    /**
     * Combien de lectures de la derniere surface tombaient hors des tables. Zero attendu.
     */
    public int offTable() {
        return offTable;
    }

    /**
     * DIAG — l'etendue que le contour a prise, avant tout recadrage.
     *
     * <p>Une surface absente de l'image l'est pour l'une de deux raisons, et ces quatre
     * valeurs les separent : ou bien le contour ne s'est pas trace du tout, ou bien il s'est
     * trace et le recadrage n'en a rien laisse.
     */
    public int diagTop() {
        return top;
    }

    /** DIAG — voir {@link #diagTop()}. */
    public int diagBottom() {
        return bottom;
    }

    /** DIAG — vrai si une arete au moins s'est inscrite dans les tables. */
    public boolean diagDrawIt() {
        return drawIt;
    }

    /** DIAG — la premiere ligne balayee, apres recadrage. */
    public int diagFirst;

    /** DIAG — combien de lignes le balayage a parcourues. */
    public int diagCount;

    /** Projette une surface horizontale et en tire ses tranches. */
    public void draw(Level.Flat flat) {
        spans.clear();
        offTable = 0;

        boolean isWater = flat.kind() == Level.Surface.WATER;
        if (isWater && !anyWater) {
            return;
        }
        int y = (short) flat.y();
        // La hauteur du fichier se compte au soixante-quatrieme, celle du secteur au
        // deux-cent-cinquante-sixieme : six bits les mettent d'accord.
        if ((y << 6) < topOfRoom) {
            tint(isWater, 0x0F);
            return;
        }
        if ((y << 6) > bottomOfRoom) {
            return;
        }
        if (leftClip >= rightClip) {
            return;
        }

        // Combien de lignes d'ecran separent l'horizon du bord vers lequel la surface s'etend.
        int belowEye = (short) (y - floorYOff);
        int lines;
        if (belowEye > 0) {
            // La surface est SOUS l'oeil : on la verra vers le bas de l'image. Un plafond vu
            // d'au-dessus tourne le dos a la camera.
            if (flat.kind() == Level.Surface.CEILING) {
                return;
            }
            above = false;
            lines = bottomClip - centreY;
        } else if (belowEye < 0) {
            // Au-dessus de l'oeil. Un sol vu par en dessous n'existe pas.
            tint(isWater, 0x0F);
            if (flat.kind() == Level.Surface.FLOOR) {
                return;
            }
            above = true;
            lines = centreY - topClip;
            belowEye = (short) -belowEye;
        } else {
            // L'oeil est exactement dans le plan : on ne voit rien de la surface, mais si c'est
            // l'eau du secteur ou l'on se tient, on a la tete au ras de l'eau.
            tint(isWater, 0xFF);
            return;
        }
        if (lines <= 0) {
            return;
        }

        eyeToFloor = belowEye;
        minZ = ((belowEye & 0xFFFF) * oneOver(lines)) >>> 8;
        if (minZ == 0 || minZ > 32767) {
            return;                                    // la surface est au ras de l'horizon
        }
        bottomLine = lines;

        if (!facesUs(flat)) {
            return;
        }

        top = 300;
        bottom = -1;
        drawIt = false;
        outline(flat);
        sweep(flat);
    }

    /** Arme la teinte d'eau plein ecran, si cette surface est celle du secteur du joueur. */
    private void tint(boolean isWater, int value) {
        if (isWater && ownZone) {
            waterTint = value;
        }
    }

    /**
     * Le polygone a-t-il une chance de toucher la fenetre de dessin ?
     *
     * <p>On classe chaque sommet : devant la camera et dans la fenetre, trop a gauche, trop a
     * droite, ou derriere. Un seul sommet dans la fenetre suffit. Sinon, le polygone n'est
     * ecarte que si tous ses sommets sont du MEME cote — s'il en a des deux cotes, il traverse
     * la fenetre de part en part.
     *
     * <p>Au passage, on note si un sommet quelconque sortait de la fenetre : si aucun n'en
     * sortait, le balayage des lignes se passera de tout recadrage.
     */
    private boolean facesUs(Level.Flat flat) {
        boolean inside = false;
        boolean offLeft = false;
        boolean offRight = false;
        anyClipping = false;
        for (Level.FlatPoint corner : flat.corners()) {
            int p = corner.point();
            if ((short) view.rotZ(p) <= 0) {
                inside = true;                         // derriere : on ne peut rien en dire
                anyClipping = true;
                continue;
            }
            int x = view.screenX(p);
            if (x <= leftClip) {
                offLeft = true;
                anyClipping = true;
            } else if (x >= rightClip) {
                offRight = true;
                anyClipping = true;
            } else {
                inside = true;
            }
        }
        return inside || offLeft == offRight;
    }

    // ===== le contour =====

    /**
     * Trace le contour du polygone dans les deux tables d'abscisses.
     *
     * <p>Chaque arete joint deux sommets consecutifs du contour, qui est referme : le dernier
     * point repete le premier. Une arete dont les deux bouts sont devant la camera se projette
     * directement ; une arete dont un bout est derriere se coupe sur le plan de profondeur
     * minimale, et le bout coupe descend jusqu'au bas de l'image.
     */
    private void outline(Level.Flat flat) {
        List<Level.FlatPoint> points = flat.outline();
        for (int i = 0; i + 1 < points.size(); i++) {
            int a = points.get(i).point();
            int b = points.get(i + 1).point();
            int za = (short) view.rotZ(a);
            int zb = (short) view.rotZ(b);
            int brightA = gouraud ? cornerBright(points.get(i).slot()) : 0;
            int brightB = gouraud ? cornerBright(points.get(i + 1).slot()) : 0;
            if (za <= minZ && zb <= minZ) {
                continue;
            }

            int xa;
            int ya;
            int xb;
            int yb;
            if (za > minZ) {
                xa = view.screenX(a);
                ya = projectY(za);
            } else {
                xa = cutX(b, a, zb, za);
                ya = bottomLine;
                brightA = cutBright(brightB, brightA, zb, za);
            }
            if (zb > minZ) {
                xb = view.screenX(b);
                yb = projectY(zb);
            } else {
                xb = cutX(a, b, za, zb);
                yb = bottomLine;
                brightB = cutBright(brightA, brightB, za, zb);
            }
            segment(xa, ya, xb, yb, brightA, brightB);
        }
    }

    /** A combien de lignes de l'horizon la surface se projette, a une profondeur donnee. */
    private int projectY(int z) {
        return (eyeToFloor << 6) / z;
    }

    /**
     * La luminosite d'un sommet du contour, telle que le rendu interpole la prend.
     *
     * <p>On prend la VALEUR ABSOLUE, puis on retranche trois cents : le signe ne sert qu'a
     * l'eclairage, qui marque ainsi les points qu'une lumiere mobile a touches.
     */
    private int cornerBright(int slot) {
        int at = brightsAt + slot * SLOTS;
        if (pointBrights == null || at < 0 || at >= pointBrights.length) {
            offTable++;
            return 0;
        }
        return (short) (Math.abs((short) pointBrights[at]) - BIAS);
    }

    /** Combien de valeurs un point de bord occupe dans la table de l'eclairage. */
    private static final int SLOTS = 4;

    /** Le biais que l'eclairage ajoute a ses valeurs, et que le rendu retranche. */
    private static final int BIAS = 300;

    /**
     * L'abscisse d'ecran ou une arete coupe le plan de profondeur minimale.
     *
     * <p>La proportion se calcule sur seize bits, ce qui oblige a descendre l'ecart d'abscisse de
     * sept bits avant la multiplication et a le remonter apres.
     *
     * @param front le sommet qui est devant ce plan, a la profondeur {@code frontZ}
     * @param back  celui qui est derriere, a la profondeur {@code backZ}
     */
    private int cutX(int front, int back, int frontZ, int backZ) {
        int run = (short) ((view.rotX(back) - view.rotX(front)) >> 7);
        int cut = (short) Fixed.div(run * (minZ - frontZ), (short) (backZ - frontZ)) << 7;
        return (short) (Fixed.div(cut + view.rotX(front), minZ) + view.centreX());
    }

    /** La luminosite au meme endroit, sur la meme proportion. */
    private int cutBright(int front, int back, int frontZ, int backZ) {
        if (!gouraud) {
            return back;
        }
        int gap = (short) (back - front);
        return (short) (Fixed.div(gap * (minZ - frontZ), (short) (backZ - frontZ)) + front);
    }

    /**
     * Inscrit une arete projetee dans l'une des deux tables.
     *
     * <p>Le sens decide de la table : une arete qui descend vers la droite borne la surface a
     * droite, une arete qui descend vers la gauche la borne a gauche. Une arete horizontale ne
     * borne rien et ne s'inscrit nulle part.
     */
    private void segment(int xa, int ya, int xb, int yb, int brightA, int brightB) {
        if (ya == yb) {
            return;
        }
        drawIt = true;
        boolean onRight = yb > ya;
        int topX = onRight ? xa : xb;
        int topY = onRight ? ya : yb;
        int lowX = onRight ? xb : xa;
        int lowY = onRight ? yb : ya;
        top = Math.min(top, topY);
        bottom = Math.max(bottom, lowY);
        int dx = (short) (lowX - topX);
        // Le premier pas s'inscrit avant ou apres le deplacement selon le cote et le sens :
        // chaque table garde ainsi, sur une ligne traversee en biais, l'abscisse la plus a
        // l'exterieur.
        trace((onRight ? RIGHT : LEFT) + topY, topX, dx, lowY - topY, onRight == (dx < 0),
                (onRight ? RIGHT_BRIGHT : LEFT_BRIGHT) + topY,
                onRight ? brightA : brightB, onRight ? brightB : brightA);
    }

    /**
     * Trace un segment, une ligne d'ecran a la fois.
     *
     * <p>C'est un trace de segment ordinaire : le pas entier, et un accumulateur qui rattrape le
     * reste. Le rendu interpole y promene en plus la luminosite, qui s'inscrit TOUJOURS avant son
     * pas.
     *
     * @param storeFirst si la ligne courante s'inscrit avant le pas plutot qu'apres
     * @param brightAt   ou s'inscrit la luminosite ; {@code from} et {@code to} sont ses bouts
     */
    private void trace(int at, int x, int dx, int dy, boolean storeFirst,
            int brightAt, int from, int to) {
        int sign = dx < 0 ? -1 : 1;
        int run = (short) (dx * sign);
        int step = run / dy;
        int rest = run % dy;
        int acc = dy;

        // L'ecart de luminosite, porte a mille vingt-quatre fois sa valeur, ne garde que seize
        // bits en plus de son signe : au-dela de soixante-trois niveaux d'ecart entre les deux
        // bouts d'une arete, la pente se brouille. Les luminosites du jeu n'en comptent qu'une
        // quarantaine.
        int gap = (short) (to - from);
        int scaledGap = ((gap << 10) & 0xFFFF) - (gap < 0 ? 0x10000 : 0);
        int brightStep = (short) Fixed.div(scaledGap, dy) << 6;
        int bright = from << 16;
        for (int i = 0; i < dy; i++) {
            if (gouraud) {
                write(brightAt + i, bright >> 16);
                bright += brightStep;
            }
            if (storeFirst) {
                write(at + i, x);
            }
            acc = (short) (acc - rest);
            if (acc >= 0) {
                x = (short) (x + sign * step);
            } else {
                x = (short) (x + sign * (step + 1));
                acc += dy;
            }
            if (!storeFirst) {
                write(at + i, x);
            }
        }
    }

    private void write(int at, int value) {
        if (at < 0 || at >= edges.length) {
            offTable++;
            return;
        }
        edges[at] = value;
    }

    /** Une valeur des tables, ou zero si la ligne tombe en dehors. */
    private int read(int at) {
        if (at < 0 || at >= edges.length) {
            offTable++;
            return 0;
        }
        return edges[at];
    }

    /** L'inverse d'un ecart a l'horizon, ou zero si le rang sort de la table. */
    private int oneOver(int n) {
        if (n < 0 || n >= ONE_OVER_N.length) {
            offTable++;
            return 0;
        }
        return ONE_OVER_N[n];
    }

    // ===== le balayage des lignes =====

    /**
     * Balaie les lignes d'ecran entre le haut et le bas du contour.
     *
     * <p>C'est ici que la surface prend sa distance. La hauteur de l'oeil au-dessus d'elle est
     * fixe ; la distance d'une ligne n'est que cette hauteur divisee par son ecart a l'horizon,
     * et la division se lit dans une table.
     */
    private void sweep(Level.Flat flat) {
        if (!drawIt) {
            return;
        }
        int scale = flat.scale() + (flat.kind() == Level.Surface.WATER ? 2 : 1);
        int lightType = flat.light() + zoneBright;

        // L'origine de la texture, prise sous les pieds du joueur. Le balancement du pas s'y
        // ajoute EN CROIX : il deplace le point de vue perpendiculairement au regard.
        int startX = scaled((short) (playerX + wobbleZ) << 15, scale);
        int startZ = scaled((short) (playerZ + wobbleX) << 15, scale);

        // Combien de lignes restent jusqu'au bord, compte depuis le haut NON decoupe du
        // contour : l'eau s'en sert pour ne pas aller chercher son reflet hors de l'image.
        toBottom = (above ? centreY : bottomY - centreY) - 1 - top;

        int first = top;
        int last = bottom;
        if (above) {
            int farthest = centreY - topClip;
            int nearest = centreY - bottomClip;
            if (first >= farthest || last < nearest) {
                return;
            }
            first = Math.max(first, nearest);
            last = Math.min(last, farthest);
        } else {
            int farthest = bottomClip - centreY;
            int nearest = topClip - centreY;
            if (first >= farthest || last <= nearest) {
                return;
            }
            first = Math.max(first, nearest);
            last = Math.min(last, farthest);
        }
        int count = last - first;
        diagFirst = first;
        diagCount = count;
        if (count <= 0) {
            return;
        }

        // La hauteur de l'oeil au-dessus de la surface, corrigee de l'aspect de l'ecran, puis
        // tronquee a seize bits : au-dela elle reboucle. Le plus lointain des sols des seize
        // niveaux en est sept fois trop pres.
        int height = eyeToFloor * (view.fullScreen() ? ASPECT_HEIGHT : 64);
        height = (height >>> 4) & 0xFFFF;

        // L'ecart a l'horizon de la premiere ligne. Zero n'a pas d'inverse : le jeu le remplace
        // par un.
        int fromHorizon = first == 0 ? 1 : first;
        int y = above ? centreY - 1 - first : centreY + first;

        for (int line = first; line < last; line++) {
            if (bounds(line)) {
                int distance = (height * oneOver(fromHorizon)) >>> 8;
                spans.add(gouraud
                        ? gouraudLine(line, distance, scale, startX, startZ, y)
                        : line(distance, lightType, scale, startX, startZ, y));
            }
            y += above ? -1 : 1;
            toBottom--;
            fromHorizon++;
        }
    }

    /**
     * Les deux bords de la ligne, recadres sur la fenetre de dessin.
     *
     * <p>Le bord droit retenu est celui de la table PLUS UN : la table garde la derniere colonne
     * couverte, et le rendu veut la premiere qui ne l'est pas.
     *
     * @return vrai s'il reste quelque chose a dessiner sur cette ligne
     */
    private boolean bounds(int line) {
        int left = read(LEFT + line);
        int right = read(RIGHT + line);
        fullWidth = (short) (right - left + 1);
        skipped = 0;
        right = (short) (right + 1);
        if (anyClipping) {
            if (right <= leftClip || left >= rightClip) {
                return false;
            }
            right = Math.min(right, rightClip);
            if (left < leftClip) {
                skipped = (short) (leftClip - 1 - left);
                left = leftClip;
            }
            if (right <= left) {
                return false;
            }
        }
        leftEdge = left;
        rightEdge = right;
        return true;
    }

    /**
     * Une ligne : son eclairage, puis ou lire la texture.
     *
     * <p>L'eclairage ne depend que de la distance, parce que toute la ligne est a la meme.
     */
    private Span line(int distance, int lightType, int scale, int startX, int startZ, int y) {
        int bright = lightType + 5 + (distance >> 10);
        bright = Math.max(0, Math.min(bright, MAX_BRIGHT));
        return span(y, distance, scale, startX, startZ, bright, 0, 0);
    }

    /**
     * Une ligne du rendu INTERPOLE : les deux bouts de son degrade.
     *
     * <p>Quatre choses la separent de {@link #line} :
     *
     * <ul>
     *   <li>l'eclairage vient des deux tables que le contour a remplies ; la distance ne fait
     *       que s'y ajouter, deux fois plus vite ;</li>
     *   <li>la luminosite du secteur et celle de la surface sont IGNOREES : le rendu interpole
     *       ne connait que les sommets ;</li>
     *   <li>la borne est a TRENTE et non a vingt-huit ;</li>
     *   <li>quand la ligne est recadree a gauche, le degrade est avance d'autant de pixels, avec
     *       une pente QUADRUPLE et arrondie.</li>
     * </ul>
     *
     * <p>La pente se calcule de deux facons selon qu'il y a recadrage ou non, et elles peuvent
     * differer d'une rangee quand elle descend.
     */
    private Span gouraudLine(int line, int distance, int scale, int startX, int startZ, int y) {
        int withDistance = distance >> 9;
        int low = edgeBright(LEFT_BRIGHT + line, withDistance);
        int high = edgeBright(RIGHT_BRIGHT + line, withDistance);
        int leftBright = low << 8;
        int slope;
        if (anyClipping) {
            int steepSlope = Fixed.div((high - low) << 10, fullWidth);
            // La fraction de l'avance est jetee.
            int advance = ((short) (skipped * steepSlope + ROUND) >> 2) & ~0xFF;
            leftBright = Math.max(0, leftBright + advance);
            slope = steepSlope >> 2;
        } else {
            slope = (short) ((((high - low) << 16) / fullWidth) >> 8);
        }
        return span(y, distance, scale, startX, startZ, 0, leftBright, slope);
    }

    /** Ce qu'une des deux tables de luminosite dit de cette ligne, la distance comprise. */
    private int edgeBright(int at, int withDistance) {
        return Math.max(0, Math.min((short) (read(at) + withDistance), MAX_GOURAUD));
    }

    /**
     * Vrai si la derniere surface traitee etait au-dessus de l'oeil.
     *
     * <p>Le reflet de l'eau se decale vers le bas quand on la regarde d'en haut, et vers le
     * haut quand on la voit d'en dessous.
     */
    public boolean above() {
        return above;
    }

    /**
     * Ou la texture se lit sur cette ligne, et de combien elle avance.
     *
     * <p>C'est une rotation : le regard porte sur la surface deux directions perpendiculaires,
     * l'une qui avance avec la profondeur et l'autre qui balaie la ligne. Les trois quarts sont
     * le rapport de hauteur entre les deux axes de la texture.
     */
    private Span span(int y, int distance, int scale, int startX, int startZ,
            int bright, int leftBright, int brightSpeed) {
        // La distance reboucle sur seize bits : cela arrive tout pres de l'horizon.
        int alongX = scaled((short) distance * cos >> 2, scale);
        int alongZ = scaled(-((short) distance * sin) >> 2, scale);

        int u = -(alongZ + threeQuarters(alongX)) + startX;
        int v = (alongX - threeQuarters(alongZ)) + startZ;

        // Le premier pixel de la ligne n'est pas forcement au milieu de l'ecran : on avance
        // d'autant de pas qu'il y a de colonnes jusqu'a lui.
        int steps = view.fullScreen() ? (leftEdge * ASPECT_LEFT) >> 11 : leftEdge & 0xFFFF;
        u += (alongX * steps) >> 7;
        v += (alongZ * steps) >> 7;

        // Le masque empeche l'abscisse de deborder sur l'ordonnee.
        int texture = (((v << 8) & 0xFFFF0000) | ((u >> 8) & 0xFFFF)) & 0x3FFF3FFF;

        int stepX;
        int stepZ;
        if (view.fullScreen()) {
            stepX = ((alongX >> 6) * ASPECT_STEP) >> 8;
            stepZ = ((alongZ >> 6) * ASPECT_STEP) >> 8;
        } else {
            stepX = alongX >> 7;
            stepZ = alongZ >> 7;
        }
        int step = ((stepZ << 8) & 0xFFFF0000) | ((stepX >> 8) & 0xFFFF);

        return new Span(y, leftEdge, rightEdge, distance, bright, texture, step,
                leftBright, brightSpeed, toBottom);
    }

    /** Trois quarts d'une valeur, en deux decalages qui arrondissent chacun. */
    private static int threeQuarters(int v) {
        return (v + (v >> 1)) >> 1;
    }

    /** Le reglage de finesse de la texture : un decalage dans un sens ou dans l'autre. */
    private static int scaled(int v, int scale) {
        if (scale == 0) {
            return v;
        }
        return scale > 0 ? v << (scale & 31) : v >> (-scale & 31);
    }
}
