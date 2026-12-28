package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Level;

/**
 * Les murs deja vus d'un niveau : la memoire de la carte.
 *
 * <p>Un mur y entre la premiere fois qu'il se dessine, et n'en sort plus avant la fin du niveau.
 * Chaque secteur dispose de dix emplacements, et c'est le niveau qui dit lequel prend un mur :
 * plusieurs pans d'une meme cloison partagent le leur, et le dernier dessine y laisse ses bouts.
 */
public final class SeenWalls {

    /** Les emplacements d'un secteur. */
    public static final int SLOTS = 10;

    /** Ce qu'un emplacement contient. */
    public enum Kind { UNSEEN, WALL, DOOR }

    private final Kind[] kinds;
    private final int[] leftPoints;
    private final int[] rightPoints;

    public SeenWalls(Level level) {
        int count = level.zones().size() * SLOTS;
        kinds = new Kind[count];
        leftPoints = new int[count];
        rightPoints = new int[count];
        clear();
    }

    /** Oublie tout. */
    public void clear() {
        java.util.Arrays.fill(kinds, Kind.UNSEEN);
    }

    /**
     * Retient un mur qui vient d'entrer dans l'image.
     *
     * @param zone le secteur en cours de dessin, celui dont le mur fait partie
     */
    public void mark(int zone, Level.Wall wall) {
        if (!wall.onMap() || wall.mapSlot() >= SLOTS) {
            return;
        }
        int at = zone * SLOTS + wall.mapSlot();
        // Une porte le reste, meme si un pan ordinaire prend ensuite son emplacement.
        if (wall.mapDoor()) {
            kinds[at] = Kind.DOOR;
        } else if (kinds[at] == Kind.UNSEEN) {
            kinds[at] = Kind.WALL;
        }
        leftPoints[at] = wall.leftPoint();
        rightPoints[at] = wall.rightPoint();
    }

    /** Combien d'emplacements en tout ; celui du secteur {@code z} commence a {@code z * SLOTS}. */
    public int size() {
        return kinds.length;
    }

    public Kind kind(int at) {
        return kinds[at];
    }

    public int leftPoint(int at) {
        return leftPoints[at];
    }

    public int rightPoint(int at) {
        return rightPoints[at];
    }
}
