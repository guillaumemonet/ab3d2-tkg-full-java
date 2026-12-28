package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;

import java.util.ArrayList;
import java.util.List;

/**
 * La collision du jeu avec le decor.
 *
 * <p>Tout ce qui se deplace horizontalement y passe : le joueur, chaque balle, chaque monstre,
 * chaque flamme d'explosion. Elle fait trois choses d'affilee :
 *
 * <ul>
 *   <li>{@link #checkWall} — le CONTOUR de la zone (premier groupe de la liste d'aretes). Selon
 *       les reglages, ou bien le point est PROJETE sur la ligne du mur et l'on glisse le long, ou
 *       bien on s'arrete au point de contact exact ;</li>
 *   <li>{@link #checkOtherWall} — le meme travail avec un RAYON ({@link #extLen}) et sur TOUS les
 *       groupes, pas seulement le contour : c'est ce qui empeche de raser un angle ;</li>
 *   <li>{@link #crossPortal} — la marche de portails, qui change {@link #zone} et
 *       {@link #stoodInTop} et RECOMMENCE tout depuis la nouvelle zone, jusqu'a cinquante fois ;
 *       au-dela elle renonce et remet l'objet ou il etait.</li>
 * </ul>
 *
 * <p>Tout passe par des champs que l'appelant pose avant {@link #moveObject}. Une balle a un
 * {@link #awayFromWall} NEGATIF (pas de rayon du tout), un joueur zero, une flamme un.
 *
 * <p>Le contact pose le bit {@link #wallFlags} dans {@code edgeFlags} : c'est le seul signal qui
 * declenche les portes. Il est pose aussi quand on ne touche pas mais qu'on EFFLEURE — a moins de
 * trente-deux unites de l'arete.
 *
 * <p>Unites : coordonnees du monde sur seize bits signes, qui bouclent ; hauteurs en virgule fixe,
 * vers le bas.
 */
public final class Move {

    /** Hauteurs d'un mur plein : pas d'ouverture. */
    private static final int SOLID_H = 0xFF000000;
    /** Nombre de zones qu'un seul deplacement peut traverser. */
    private static final int MAX_CROSSINGS = 50;
    /** Distance a une arete en deca de laquelle on l'effleure. */
    private static final int BRUSH = 32;
    /** Debord tolere aux deux bouts d'une arete. */
    private static final int END_MARGIN = 4;

    private final LevelSim lvl;

    // ---- le deplacement : l'appelant pose les deux bouts, le nouveau est corrige ----
    public int newx, newz, oldx, oldz;
    public int newy, oldy;
    public int zone;
    public boolean hitwall;
    /** A l'etage superieur de la zone. */
    public boolean stoodInTop;
    /** Hauteur du dernier contact. */
    public int wallhitheight;
    /** Zones traversees dans l'ordre, puis -1. */
    public final List<Integer> roomPath = new ArrayList<>();

    // ---- reglages de l'appelant ----
    /** Rayon de ce qui bouge ; zero : pas de seconde passe. */
    public int extLen = 40;
    public int thingHeight;
    /** Marche franchissable vers le haut (moindre si l'on est accroupi). */
    public int stepUp = 40 * 256;
    public int stepDown = 0x1000000;
    /** Bit pose dans les aretes touchees : 0x100 le joueur, 0x200 un monstre, 0x400 le reste. */
    public int wallFlags = 0b100000000;
    /**
     * De combien on ecarte les murs, sur un octet signe : negatif, l'arete est prise telle
     * quelle ; sinon elle est decalee de sa normale, multipliee par deux a cette puissance.
     */
    public int awayFromWall;
    /** S'arreter au PREMIER mur touche, au point d'impact exact. */
    public boolean exitFirst;
    /** Meme calcul du point d'impact, en relevant de quoi rebondir. */
    public boolean wallBounce;

    /** Vecteur et longueur du mur touche, releves quand {@link #wallBounce}. */
    public int wallXSize;
    public int wallZSize;
    public int wallLength;

    /** {@link #exitFirst} a coupe court apres le premier mur touche. */
    private boolean stopped;

    // ---- l'arete examinee, ecartee du rayon de ce qui bouge ----
    /** Decalage du a la normale. */
    private int offsetX, offsetZ;
    /** Vecteur de l'arete ecartee. */
    private int wallDx, wallDz;
    /** Longueur de l'arete, rayon compris. */
    private int length;

    public Move(LevelSim lvl) {
        this.lvl = lvl;
    }

    /** Deplace l'objet de l'ancien point vers le nouveau, et corrige ce dernier. */
    public void moveObject() {
        roomPath.clear();
        hitwall = false;
        stopped = false;
        if ((short) (newx - oldx) == 0 && (short) (newz - oldz) == 0) {
            return;
        }
        wallhitheight = newy;

        int startZone = zone;
        int crossings = 0;
        while (true) {
            int[] edges = lvl.zones[zone].edgeList;
            checkWalls(edges);
            if (stopped || !crossPortal(edges)) {
                roomPath.add(-1);
                return;
            }
            roomPath.add(zone);
            if (++crossings == MAX_CROSSINGS) {        // il tourne en rond : on le remet en place
                newx = oldx;
                newz = oldz;
                newy = oldy;
                zone = startZone;
                hitwall = true;
                return;
            }
        }
    }

    /** Le contour, puis toutes les aretes avec le rayon ; s'interrompt si {@link #stopped}. */
    private void checkWalls(int[] edges) {
        for (int edge : edges) {
            if (edge < 0) {
                break;
            }
            checkWall(edge);
            if (stopped) {
                return;
            }
        }
        if (extLen == 0) {
            return;
        }
        for (int edge : edges) {
            if (edge == -2) {
                break;
            }
            if (edge >= 0) {
                checkOtherWall(edge);
                if (stopped) {
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------- geometrie

    /** Ecarte l'arete du mur, selon {@link #awayFromWall}. */
    private void loadEdge(int edge) {
        if ((byte) awayFromWall >= 0) {
            offsetX = (short) (lvl.edgeB12[edge] << awayFromWall);
            offsetZ = (short) (lvl.edgeB13[edge] << awayFromWall);
        } else {
            offsetX = 0;
            offsetZ = 0;
        }
        wallDx = (short) (lvl.edgeDx[edge] - offsetX - offsetZ);
        wallDz = (short) (lvl.edgeDz[edge] + offsetX - offsetZ);
        length = (short) (lvl.edgeW5[edge] + extLen);
    }

    /**
     * De quel cote de l'arete chargee se trouve un point : positif dehors, negatif derriere le
     * mur. Divise par {@link #length}, c'est la distance a l'arete.
     */
    private int side(int edge, int x, int z) {
        return (short) (x - lvl.edgeX[edge] - offsetX) * wallDz
                - (short) (z - lvl.edgeZ[edge] - offsetZ) * wallDx;
    }

    /** Meme chose sur l'arete brute, sans rayon. */
    private int rawSide(int edge, int x, int z) {
        return (short) (x - lvl.edgeX[edge]) * lvl.edgeDz[edge]
                - (short) (z - lvl.edgeZ[edge]) * lvl.edgeDx[edge];
    }

    /** De quel cote de la trajectoire se trouve un point : c'est le signe qui compte. */
    private int pathSide(int x, int z) {
        return (short) (newz - oldz) * (short) (x - oldx)
                - (short) (newx - oldx) * (short) (z - oldz);
    }

    // ------------------------------------------------------- marche de portails

    /** Entre dans la zone voisine si l'on a franchi une arete du contour. */
    private boolean crossPortal(int[] edges) {
        for (int edge : edges) {
            if (edge < 0) {
                break;
            }
            int next = lvl.edgeJoin[edge];
            if (next < 0) {
                continue;
            }
            int newSide = rawSide(edge, newx, newz);
            int x = lvl.edgeX[edge];
            int z = lvl.edgeZ[edge];
            if (newSide >= 0 || pathSide(x, z) > 0
                    || pathSide(x + lvl.edgeDx[edge], z + lvl.edgeDz[edge]) < 0) {
                continue;
            }
            // La hauteur au point de franchissement dit a quel etage on arrive.
            int newDist = Fixed.div(newSide, lvl.edgeW5[edge]);
            int oldDist = Fixed.div(rawSide(edge, oldx, oldz), lvl.edgeW5[edge]);
            stoodInTop = heightAtWall(newDist, oldDist) < lvl.zones[next].roofH;
            zone = next;
            return true;
        }
        return false;
    }

    /** Distance parcourue a travers le mur, au moins un. */
    private static int travelled(int newDist, int oldDist) {
        return Math.max((short) (oldDist - newDist), 1);
    }

    /** Hauteur de l'objet quand il coupe le mur, d'apres les distances de ses deux bouts. */
    private int heightAtWall(int newDist, int oldDist) {
        int slope = Fixed.div(newy - oldy, travelled(newDist, oldDist));
        return (short) slope * (short) newDist + newy;
    }

    // ------------------------------------------------------------------ murs

    /** Teste une arete du contour. */
    private void checkWall(int edge) {
        loadEdge(edge);
        int newSide = side(edge, newx, newz);
        int newDist = Fixed.div(newSide, length);
        if (newSide > 0) {
            if ((short) newDist < BRUSH) {
                lvl.edgeFlags[edge] |= wallFlags;      // on effleure
            }
            return;
        }

        int oldDist = Fixed.div(side(edge, oldx, oldz), length);
        int height = heightAtWall(newDist, oldDist);
        if (!blocks(lvl.edgeJoin[edge], height)) {
            return;
        }
        wallhitheight = height;

        if (wallBounce) {
            wallXSize = wallDx;
            wallZSize = wallDz;
            wallLength = length;
        }
        if (wallBounce || exitFirst) {
            stopAtWall(edge, newDist, travelled(newDist, oldDist));
        } else {
            slideAlong(edge, newDist);
        }
    }

    /** L'ouverture vers cette zone (negative : mur plein) arrete-t-elle l'objet a ce niveau ? */
    private boolean blocks(int join, int height) {
        int floor = SOLID_H;
        int roof = SOLID_H;
        int upperFloor = SOLID_H;
        int upperRoof = SOLID_H;
        if (join >= 0) {
            LevelSim.Zone z = lvl.zones[join];
            floor = z.floorH;
            roof = z.roofH;
            upperFloor = z.upperFloorH;
            upperRoof = z.upperRoofH;
        }
        int feet = height + thingHeight - stepUp;
        if (feet >= floor) {
            return true;
        }
        return height <= roof && (height < upperRoof || feet >= upperFloor);
    }

    /** Remonte la trajectoire jusqu'au point de contact, si elle traverse vraiment le segment. */
    private void stopAtWall(int edge, int newDist, int travelled) {
        int startX = lvl.edgeX[edge] + offsetX;
        int startZ = lvl.edgeZ[edge] + offsetZ;
        if (pathSide(startX, startZ) > 0
                || pathSide(startX + wallDx, startZ + wallDz) < 0) {
            return;
        }
        int backX = Fixed.div((short) (newx - oldx) * (short) newDist, travelled);
        int backZ = Fixed.div((short) (newz - oldz) * (short) newDist, travelled);
        hitTheWall(edge, (short) (newx + backX), (short) (newz + backZ));
    }

    /** Projette le nouveau point sur la ligne du mur, s'il tombe dans le segment. */
    private void slideAlong(int edge, int newDist) {
        int x = projectX(newDist);
        int z = projectZ(newDist);
        boolean along = Math.abs(wallDz) > Math.abs(wallDx)
                ? inSegment((short) (z - lvl.edgeZ[edge] - offsetZ), wallDz)
                : inSegment((short) (x - lvl.edgeX[edge] - offsetX), wallDx);
        if (along) {
            hitTheWall(edge, x, z);
        }
    }

    /** Le nouveau point, recule de {@code dist} perpendiculairement au mur charge. */
    private int projectX(int dist) {
        return (short) (newx - Fixed.div((short) dist * wallDz, length));
    }

    private int projectZ(int dist) {
        return (short) (newz + Fixed.div((short) dist * wallDx, length));
    }

    /** {@code pos} est-il entre zero et {@code extent}, a la marge pres ? */
    private static boolean inSegment(int pos, int extent) {
        if (pos <= 0) {
            return extent <= END_MARGIN && pos >= extent - END_MARGIN;
        }
        return extent >= -END_MARGIN && pos <= extent + END_MARGIN;
    }

    /** Pose le point de contact et previent la porte qu'on l'a touchee. */
    private void hitTheWall(int edge, int x, int z) {
        newx = x;
        newz = z;
        lvl.edgeFlags[edge] |= wallFlags;
        hitwall = true;
        stopped = exitFirst;
    }

    // ------------------------------------------------------- murs, avec rayon

    /** Teste une arete quelconque de la zone, avec le rayon de ce qui bouge. */
    private void checkOtherWall(int edge) {
        int join = lvl.edgeJoin[edge];
        if (join >= 0) {
            LevelSim.Zone z = lvl.zones[join];
            if (passable(z.floorH, z.roofH) || passable(z.upperFloorH, z.upperRoofH)) {
                return;
            }
        }
        loadEdge(edge);
        int newSide = side(edge, newx, newz);
        if (newSide >= 0 || !pathCutsEdge(edge)) {
            return;
        }
        // Le point recule de trois unites de plus que la profondeur atteinte.
        int depth = Fixed.div(newSide, length) - 3;
        if (side(edge, oldx, oldz) >= 0) {
            hitTheWall(edge, projectX(depth), projectZ(depth));
        }
    }

    /** L'objet tient-il dans cette ouverture, marche comprise ? */
    private boolean passable(int floor, int roof) {
        if (floor - roof <= thingHeight || newy < roof) {
            return false;
        }
        int below = newy + thingHeight - floor;
        return below > 0 ? below < stepUp : -below < stepDown;
    }

    /** La trajectoire coupe-t-elle l'arete chargee entre ses deux bouts ? */
    private boolean pathCutsEdge(int edge) {
        int moveX = (short) (newx - oldx);
        int moveZ = (short) (newz - oldz);
        int position = (short) (oldx - lvl.edgeX[edge] - offsetX) * moveZ
                + (short) (lvl.edgeZ[edge] + offsetZ - oldz) * moveX;
        int extent = moveZ * wallDx - moveX * wallDz;
        if (extent > 0) {
            return position >= 0 && position <= extent;
        }
        return extent < 0 && position <= 0 && position >= extent;
    }
}
