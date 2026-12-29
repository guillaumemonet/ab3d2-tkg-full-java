package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Ce qui arrete le joueur en dehors des murs : les monstres vivants, le decor solide et les choses
 * cassables encore debout, dans son secteur et a son etage. Le jeu tient tout le monde pour un
 * carre de quatre-vingts unites de demi-cote, et ne regle la hauteur que sur deux tailles.
 *
 * <p>ECART VOULU. Le programme de 1996 cherche les obstacles dans le secteur d'une autre entite
 * (l'exe prend le numero de point du joueur pour un rang, $4108b6), si bien que le joueur traverse
 * les monstres. Ici ils l'arretent, et l'on se degage toujours de ce dont on s'eloigne. Une partie a
 * deux garde la regle de 1996 ({@link #passThrough}) : les deux programmes doivent dire pareil.
 */
public final class Collide {

    /** Les demi-hauteurs d'un monstre et d'une chose, et l'encombrement commun a plat. */
    private static final int ALIEN_HALF = 60;
    private static final int THING_HALF = 20;
    private static final int REACH = 160;

    /** Le comportement d'une chose cassable, puis au-dela le decor solide. */
    private static final int DESTRUCTIBLE = 2;

    private final List<ObjectRuntime.Thing> things;
    private final List<ObjectRuntime.Thing> solids = new ArrayList<>();

    /** Monstres et choses solides. */
    private List<Object> obstacles;
    private Aliens aliens;

    /** Le secteur ou le jeu de 1996 cherche les obstacles d'un joueur, ou null pour le sien. */
    private IntSupplier borrowedZone;

    // --- le deplacement en cours d'examen ---
    private int newx, newz, oldx, oldz;
    private int top, bottom;

    public Collide(Database glf, ObjectRuntime objects) {
        this.things = objects.things();
        for (ObjectRuntime.Thing t : things) {
            Database.ObjectDef def = glf == null ? null : glf.object(t.entity.def());
            if (def != null && def.behaviour() >= DESTRUCTIBLE) {
                solids.add(t);
            }
        }
        setAliens(null);
    }

    /** Branche les monstres. */
    public void setAliens(Aliens aliens) {
        this.aliens = aliens;
        obstacles = new ArrayList<>(solids);
        if (aliens != null) {
            obstacles.addAll(aliens.aliens());
        }
    }

    /**
     * La regle de 1996 : le numero de point du joueur est pris pour un rang, et l'on bute dans le
     * secteur de l'entite qui a ce rang. C'est presque toujours un tir qui n'est pas parti.
     */
    void passThrough(int playerRank, Level level, Shots shots) {
        int rank = level.entities().get(playerRank).point();
        int slot = Shots.poolSlot(level, rank);
        borrowedZone = () -> {
            if (slot >= 0) {
                return shots.shots().get(slot).zoneIfActive();
            }
            for (ObjectRuntime.Thing t : things) {
                if (t.rank == rank) {
                    return t.zone;
                }
            }
            return -1;
        };
    }

    public Aliens aliens() {
        return aliens;
    }

    /** Toutes les choses du niveau : les monstres butent dessus aussi. */
    public List<ObjectRuntime.Thing> things() {
        return things;
    }

    /**
     * Vrai si aller en ({@code newx}, {@code newz}) heurte quelque chose.
     *
     * @param y le haut du corps, et {@code height} sa taille
     */
    public boolean check(int newx, int newz, int oldx, int oldz, int y, int height,
                         int zone, boolean upper) {
        this.newx = newx;
        this.newz = newz;
        this.oldx = oldx;
        this.oldz = oldz;
        this.top = (short) (y >> 7);
        this.bottom = (short) (y + height >> 7);
        int storey = upper ? 0xFF : 0;
        int where = borrowedZone == null ? zone : borrowedZone.getAsInt();
        if (where < 0) {
            return false;
        }
        for (Object o : obstacles) {
            if (stands(o, where, storey) && near(o) && approaching(o)) {
                return true;
            }
        }
        return false;
    }

    /** L'obstacle est la, debout, et a l'etage voulu. */
    private static boolean stands(Object o, int zone, int storey) {
        if (o instanceof Aliens.Alien a) {
            return a.zone == zone && a.hitPoints != 0 && (a.upperZone ? 0xFF : 0) == storey;
        }
        ObjectRuntime.Thing t = (ObjectRuntime.Thing) o;
        return t.zone == zone && t.hitPoints != 0 && (t.entity.upperZone() & 0xFF) == storey;
    }

    private boolean near(Object o) {
        int height = o instanceof Aliens.Alien a ? a.height : ((ObjectRuntime.Thing) o).height;
        int half = o instanceof Aliens.Alien ? ALIEN_HALF : THING_HALF;
        return bottom >= (short) (height - half) && top <= (short) (height + half)
                && Math.abs((short) (Shots.xOf(o) - newx)) <= REACH
                && Math.abs((short) (Shots.zOf(o) - newz)) <= REACH;
    }

    private boolean approaching(Object o) {
        int dx = (short) (Shots.xOf(o) - newx);
        int dz = (short) (Shots.zOf(o) - newz);
        int fromX = (short) (Shots.xOf(o) - oldx);
        int fromZ = (short) (Shots.zOf(o) - oldz);
        return dx * dx + dz * dz <= fromX * fromX + fromZ * fromZ;
    }
}
