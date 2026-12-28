package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.level.Level;

import java.util.Arrays;
import java.util.List;

/**
 * D'ou vient la lumiere : seize directions, quatre anneaux.
 *
 * <p>Les murs, les sols et les sprites ordinaires prennent leur luminosite a l'endroit ou ils
 * sont. Un objet en relief ne le peut pas : ses faces regardent chacune ailleurs, et c'est de
 * cela qu'on le voit rond. Il lui faut donc savoir non pas combien il y a de lumiere, mais de
 * quel COTE elle est — et c'est ce que cette classe repond.
 *
 * <h2>La boussole</h2>
 *
 * <p>Le tour est coupe en seize, et l'on tient quatre rangs de seize octets. Les deux premiers
 * sont la lumiere du secteur ou l'on se tient, au sol et au plafond. Les deux autres sont celle
 * des secteurs VOISINS, vus par les ouvertures — plus un mur plein, qui n'eclaire rien et
 * s'inscrit a quarante-huit, la valeur du noir dans cette echelle.
 *
 * <p>Chaque point de bord d'un secteur est une source : on prend l'angle sous lequel on le voit
 * depuis l'objet, on le ramene a l'un des seize rangs, et l'on y ecrit sa luminosite. Deux
 * points tombant dans le meme rang, le dernier gagne — le jeu ne moyenne rien.
 *
 * <h2>Les trous, et comment on les bouche</h2>
 *
 * <p>Seize rangs pour une poignee de points : la plupart restent vides, marques moins cent
 * vingt-huit. {@link #tween} les remplit en interpolant d'un rang connu au suivant, EN ROND —
 * c'est un anneau, pas une ligne, et le dernier connu rejoint le premier par l'autre bout.
 *
 * <h2>La soustraction finale</h2>
 *
 * <p>Les quatre rangs ne font pas quatre resultats. Les deux derniers — les voisins — sont
 * RETOURNES (quarante-huit moins leur valeur, de moitie) puis retranches des deux premiers, et
 * le reste est garde seulement s'il est negatif. Autrement dit : un cote n'est clair que si
 * l'on y voit clair ET que rien n'y fait obstacle. Un mur plein, inscrit a quarante-huit,
 * donne zero une fois retourne : il ne retranche rien, mais il n'ajoute rien non plus, et le
 * cote reste aussi sombre que le secteur.
 *
 * <p>Le resultat tient dans les deux premiers rangs, en octets SIGNES : plus la valeur est
 * basse, plus ce cote-la est clair.
 */
public final class BrightRings {

    /** En combien de directions le tour est coupe. */
    public static final int RING = 16;

    /** Combien d'anneaux : sol et plafond du secteur, puis sol et plafond des voisins. */
    public static final int RINGS = 4;

    /**
     * Le jeu ne sait designer que ce nombre d'aretes en parcourant le contour d'un secteur.
     */
    private static final int MAX_EDGES = 2048;

    /** Le rang du sol, celui du plafond. */
    public static final int FLOOR = 0;
    public static final int ROOF = 1;

    /** Ce qu'un rang vaut tant que personne n'y a ecrit. */
    private static final byte EMPTY = (byte) -128;

    /** Ce qu'inscrit un mur plein : le noir de cette echelle. */
    private static final int SOLID = 48;

    /** Dix points de bord par secteur, quatre luminosites chacun. */
    private static final int POINTS = Lights.POINTS;
    private static final int SLOTS = Lights.SLOTS;

    /** 16384 divise par N : le pas d'une interpolation, sans division. */
    private static final int[] ONE_OVER_N = new int[RING + 1];

    static {
        for (int n = 1; n < ONE_OVER_N.length; n++) {
            ONE_OVER_N[n] = 16384 / n;
        }
    }

    private final Level level;
    private final Lights lights;
    private final SinCos sinCos;

    /** Les points de bord, a plat : un debordement retombe sur le secteur suivant. */
    private final int[] border;

    /** Les quatre anneaux, bout a bout. */
    private final byte[] ring = new byte[RINGS * RING];

    /**
     * Le dernier angle trouve.
     *
     * <p>Il PERSISTE d'un point a l'autre et d'un appel a l'autre : un point de bord qui tombe
     * exactement sur l'objet ne calcule aucun angle et laisse ecrire sa luminosite dans le rang
     * du point PRECEDENT.
     */
    private int lastAngle;

    private int offTable;
    private int emptyRings;
    private int stale;

    public BrightRings(Level level, Lights lights, SinCos sinCos) {
        this.level = level;
        this.lights = lights;
        this.sinCos = sinCos;
        border = new int[POINTS * level.zones().size()];
        for (Level.Zone z : level.zones()) {
            List<Integer> pts = z.borderPoints();
            for (int i = 0; i < pts.size(); i++) {
                border[z.id() * POINTS + i] = pts.get(i);
            }
        }
    }

    /** Les soixante-quatre octets, tels que le rendu les lit. */
    public byte[] rings() {
        return ring;
    }

    /** La luminosite d'une direction, dans l'un des quatre anneaux. */
    public int bright(int ringNo, int direction) {
        return ring[ringNo * RING + direction];
    }

    /**
     * Combien de fois un point de bord a designe hors des tables.
     *
     * <p>Le jeu ne verifie rien et lirait la memoire voisine ; ce n'est pas ce qu'il y a ici.
     */
    public int offTable() {
        return offTable;
    }

    /**
     * Combien d'anneaux entierement vides ont ete rencontres.
     *
     * <p>Le jeu boucle alors sans fin. Un anneau vide n'a rien a interpoler : on sort.
     */
    public int emptyRings() {
        return emptyRings;
    }

    /**
     * Combien de points sont tombes EXACTEMENT sur l'objet.
     *
     * <p>C'est le seul cas ou l'angle precedent sert : aucun n'est calcule, et la luminosite du
     * point s'inscrit dans la direction du point d'avant. Compte pour savoir si cela arrive.
     */
    public int stale() {
        return stale;
    }

    public void clearOffTable() {
        offTable = 0;
        emptyRings = 0;
        stale = 0;
    }

    /**
     * Efface les quatre anneaux, et n'eclaire que le secteur ou l'objet se tient.
     *
     * <p>Les SPRITES ECLAIRES s'arretent ici : ils ne voient ni les secteurs voisins, ni les murs
     * pleins, ni le lissage, ni la fusion des quatre anneaux en deux. Leur eclairage est donc bien
     * plus pauvre que celui des modeles en relief, et c'est le jeu qui le veut.
     *
     * @param zone  le secteur ou l'objet est dessine
     * @param upper vrai s'il est a l'etage haut
     * @param x     sa position
     * @param z     sa position
     */
    public void reset(int zone, boolean upper, int x, int z) {
        Arrays.fill(ring, EMPTY);
        zoneRing(zone, upper, x, z, 0);
    }

    /**
     * Refait les quatre anneaux pour un objet.
     *
     * @param zone  le secteur ou l'objet est dessine
     * @param upper vrai s'il est a l'etage haut : les luminosites de points changent de moitie
     * @param x     sa position
     * @param z     sa position
     */
    public void calc(int zone, boolean upper, int x, int z) {
        reset(zone, upper, x, z);
        int neighbours = 2 * RING;

        for (int e : level.zones().get(zone).outline()) {
            if (e >= MAX_EDGES || e >= level.edges().size()) {
                offTable++;
                continue;
            }
            Level.Edge edge = level.edges().get(e);
            if (edge.joinZone() >= 0) {
                zoneRing(edge.joinZone(), upper, x, z, neighbours);
                continue;
            }
            // Un mur plein : on regarde perpendiculairement a lui.
            lookAt(x, z, x - edge.dz(), z + edge.dx());
            int direction = direction();
            ring[neighbours + direction] = SOLID;
            ring[neighbours + RING + direction] = SOLID;
        }

        for (int ringNo = 0; ringNo < RINGS; ringNo++) {
            tween(ringNo * RING);
        }
        sum();
    }

    /**
     * La part d'un secteur : chacun de ses points de bord ecrit sa luminosite dans la direction
     * ou on le voit.
     *
     * <p>Les deux tables — les numeros de points et les luminosites — sont parcourues A PLAT : un
     * secteur dont la liste n'a pas de fin continue dans le suivant, comme dans le jeu.
     */
    private void zoneRing(int zone, boolean upper, int x, int z, int at) {
        int[] brights = lights.pointBrights();
        int floorSlot = upper ? Lights.UPPER_FLOOR : Lights.FLOOR;
        for (int i = zone * POINTS; ; i++) {
            if (i >= border.length) {
                offTable++;
                return;
            }
            int point = border[i];
            if (point < 0) {
                return;
            }
            if (point >= level.points().size()) {
                offTable++;
                continue;
            }
            int bright = i * SLOTS + floorSlot;
            Level.Point p = level.points().get(point);
            lookAt(x, z, p.x(), p.z());
            int direction = direction();
            ring[at + direction] = shade(brights[bright]);
            ring[at + RING + direction] = shade(brights[bright + 1]);
        }
    }

    /**
     * Ce qu'une luminosite de point vaut dans un anneau.
     *
     * <p>Une valeur NEGATIVE est d'abord repliee — c'est la part que l'eclairage a poussee
     * au-dela de sa butee. Puis trois cents sont otes, le plancher est a zero, et le tout est
     * augmente de MOITIE pour que l'ecart entre deux cotes d'un objet se voie.
     */
    private static byte shade(int raw) {
        int bright = (short) raw;
        if (bright < 0) {
            bright = 332 - ((bright + 332) >> 2);
        }
        int dark = (byte) Math.max(0, bright - 300);
        return (byte) (dark + (dark >> 1));
    }

    /** Le dernier angle trouve, ramene a l'un des seize rangs. */
    private int direction() {
        return (-lastAngle & 8191) >> 9;
    }

    /**
     * Bouche les trous d'un anneau, en rond.
     *
     * <p>Le pas se calcule en virgule fixe, avec la table des inverses.
     */
    private void tween(int at) {
        int first = 0;
        while (first < RING && ring[at + first] == EMPTY) {
            first++;
        }
        if (first == RING) {
            emptyRings++;
            return;
        }

        int from = first;
        do {
            int to = from;
            int gap = 0;
            do {
                to = (to + 1) % RING;
                gap++;
            } while (ring[at + to] == EMPTY);

            int start = ring[at + from] & 0xFF;
            int end = ring[at + to] & 0xFF;
            int value = start << 16;
            int step = ((((end - start) << 16) >> 7) * ONE_OVER_N[gap]) >> 7;
            for (int i = 0; i < gap; i++) {
                ring[at + (from + i) % RING] = (byte) (value >> 16);
                value += step;
            }
            from = to;
        } while (from != first);
    }

    /**
     * Les deux rangs des voisins sont retranches des deux premiers.
     *
     * <p>Tout s'y fait sur un OCTET, y compris la comparaison : une valeur qui deborde revient
     * par l'autre bout.
     */
    private void sum() {
        for (int i = 0; i < RING; i++) {
            subtract(i, 2 * RING + i);
            subtract(RING + i, 3 * RING + i);
        }
    }

    private void subtract(int at, int neighbour) {
        int hidden = (SOLID - (ring[neighbour] & 0xFF)) >> 1;
        ring[at] = (byte) -Math.min(0, (byte) (hidden - ring[at]));
    }

    /**
     * Trouve l'angle sous lequel on voit un point, par dichotomie sur la table de sinus.
     *
     * <p>Si le point est exactement sur l'objet, aucun angle n'est calcule et le precedent
     * reste.
     */
    private void lookAt(int fromX, int fromZ, int toX, int toZ) {
        int dx = (short) (toX - fromX);
        int dz = (short) (toZ - fromZ);
        int distance = sqrt(dx * dx + dz * dz);
        if (distance == 0) {
            stale++;
            return;
        }
        int divisor = (short) (distance + 1);
        int sin = (short) Fixed.div(dx << 15, divisor);
        int cos = (short) Fixed.div(dz << 15, divisor);

        // L'angle se compte ici sur un tour de 4096, et le pas se divise par deux a chaque fois.
        int angle = 0;
        for (int step = 2048; step >= 256; step /= 2) {
            int side = sinCos.cos(angle * 2) * sin - sinCos.sin(angle * 2) * cos;
            angle = (side >= 0 ? angle + step : angle - step) & 4095;
        }
        lastAngle = angle * 2;
    }

    /**
     * La racine carree entiere du jeu : trois pas de Newton depuis une puissance de deux voisine.
     *
     * <p>La racine tient sur seize bits signes.
     */
    private static int sqrt(int square) {
        if (square == 0) {
            return 0;
        }
        int highestBit = 31 - Integer.numberOfLeadingZeros(square);
        int root = (short) (1 << (highestBit >> 1));
        for (int i = 0; i < 3; i++) {
            root = (short) (root - Fixed.div((root * root - square) >> 1, root));
            if (root <= 0) {
                root = 1;
            }
        }
        return root;
    }
}
