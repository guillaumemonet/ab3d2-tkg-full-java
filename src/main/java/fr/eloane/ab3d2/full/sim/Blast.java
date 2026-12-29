package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * Le souffle d'une explosion.
 *
 * <p>Il blesse et repousse les monstres et le joueur qui sont en vue, pousse les projectiles qui
 * pesent, et seme six flammes en trois couronnes de plus en plus larges. Les choses du decor n'y
 * sont pas sensibles.
 */
final class Blast {

    /** Le recul vertical le plus fort d'une entite, et celui d'un projectile. */
    private static final int MAX_LIFT = 8;
    private static final int MAX_SHOT_LIFT = 8 * 256;

    /** Ce que le souffle fait a un point. */
    private record Push(int damage, int x, int z, int lift, int shotLift) { }

    private final Shots shots;

    // --- l'explosion en cours ---
    private int force;
    private int x;
    private int z;
    private int height;
    private int zone;
    private boolean upper;

    Blast(Shots shots) {
        this.shots = shots;
    }

    /** Le souffle part de ({@code x}, {@code z}), ou le tir arrive ; ses flammes, d'ou il venait. */
    void explode(int force, int x, int z, int flamesX, int flamesZ, int height, int zone, boolean upper,
                 int bulletType) {
        this.force = (short) force;
        this.x = x;
        this.z = z;
        this.height = height;
        this.zone = zone;
        this.upper = upper;
        pushAliens();
        pushPlayer(shots.player);
        pushPlayer(shots.second);
        pushShots();
        if (shots.nav != null) {
            this.x = flamesX;
            this.z = flamesZ;
            flames(bulletType);
        }
    }

    private void pushAliens() {
        if (shots.targets == null) {
            return;
        }
        for (Aliens.Alien a : shots.targets.aliens()) {
            if (!a.alive || a.zone < 0 || a.hitPoints == 0) {
                continue;
            }
            Push push = at(a.x, a.z, (short) a.height, a.zone, a.upperZone);
            if (push != null) {
                shots.targets.hit(a, push.damage);
                a.impactX = push.x;
                a.impactZ = push.z;
            }
        }
    }

    private void pushPlayer(PlayerSim p) {
        if (p == null || p.zone < 0 || !p.alive()) {
            return;
        }
        Push push = at(Fixed.whole(p.snapXOff), Fixed.whole(p.snapZOff), p.middle(), p.zone,
                p.stoodInTop);
        if (push != null) {
            p.damageTaken += push.damage;
            p.impactX = push.x;
            p.impactZ = push.z;
            p.impactY = push.lift;
        }
    }

    /**
     * Les projectiles qui pesent prennent la poussee dans leur vitesse. Le jeu y ajoute aussi les
     * degats, par megarde : ils entrent dans l'octet bas de la vitesse horizontale.
     */
    private void pushShots() {
        for (Shots.Shot s : shots.pool) {
            Database.BulletDef b = shots.bullet(s.type);
            if (!s.active || s.zone < 0 || b == null || b.gravity() == 0) {
                continue;
            }
            Push push = at(s.worldX(), s.worldZ(), s.heightWord, s.zone, s.upperZone);
            if (push == null) {
                continue;
            }
            int speedX = Fixed.whole(s.velX);
            speedX = speedX & ~0xFF | speedX + push.damage & 0xFF;
            s.velX = Fixed.withWhole(s.velX, speedX + push.x);
            s.velZ = Fixed.withWhole(s.velZ, Fixed.whole(s.velZ) + push.z);
            s.velY = (short) (s.velY + push.shotLift);
        }
    }

    /** Ce que recoit un point, ou null s'il est hors de portee ou derriere un mur. */
    private Push at(int tx, int tz, int th, int tzone, boolean tupper) {
        if (!sees(tx, tz, th, tzone, tupper)) {
            return null;
        }
        int dx = (short) (tx - x);
        int dz = (short) (tz - z);
        int dist = distance(dx * dx + dz * dz, dz);
        int steps = Math.max(0, (dist >> 3) - 4);
        if (steps > 64) {
            return null;
        }
        int damage = Math.min(force * (64 - steps) >> 5, force);
        int away = Math.max(dist, 256);
        return new Push(damage & 0xFF,
                (short) Fixed.div(dx * force, away),
                (short) Fixed.div(dz * force, away),
                Math.max(-MAX_LIFT, (short) -Fixed.div(force << 4, away)),
                Math.max(-MAX_SHOT_LIFT, (short) -Fixed.div(force << 12, away)));
    }

    private boolean sees(int tx, int tz, int th, int tzone, boolean tupper) {
        Los los = shots.los;
        if (los == null) {
            return true;
        }
        los.viewerX = x;
        los.viewerZ = z;
        los.viewerY = height;
        los.viewerZone = zone;
        los.viewerTop = upper;
        los.targetX = tx;
        los.targetZ = tz;
        los.targetY = th;
        los.targetZone = tzone;
        los.targetTop = tupper;
        los.canItBeSeen();
        return los.canSee;
    }

    /**
     * La distance du souffle, a peu pres : le jeu se trompe au deuxieme pas du calcul et multiplie
     * la racine par l'ecart en Z au lieu d'elle-meme. Le troisieme rattrape presque tout.
     */
    private static int distance(int square, int dz) {
        if (square == 0) {
            return 1;
        }
        int root = Fixed.firstRoot(square);
        root = Fixed.refine(root, root * root, square);
        root = Fixed.refine(root, root * dz, square);
        return Fixed.refine(root, root * root, square);
    }

    /**
     * Six flammes, posees au hasard autour du centre et arretees par les murs. Elles heritent
     * certains reglages de collision du dernier projectile qui a vole, et la gravite du tir
     * precedent dans leur emplacement. Un emplacement qui se libere derriere la derniere flamme
     * n'est pas repris.
     */
    private void flames(int bulletType) {
        int slot = 0;
        for (int spread = 2; spread <= 6; spread += 2) {
            for (int i = 0; i < 2; i++) {
                while (slot < Shots.PLR_POOL && shots.pool.get(slot).active) {
                    slot++;
                }
                if (slot == Shots.PLR_POOL) {
                    return;
                }
                flame(shots.pool.get(slot++), spread, bulletType);
            }
        }
    }

    private void flame(Shots.Shot f, int spread, int bulletType) {
        Move move = shots.move;
        int y = (short) height << 7;
        move.oldx = x;
        move.oldz = z;
        move.oldy = y;
        move.newx = (short) (x + scatter(spread));
        move.newz = (short) (z + scatter(spread));
        move.newy = y + ((short) shots.nav.rand() * spread >> 3);
        move.zone = zone;
        move.stoodInTop = upper;
        move.extLen = 80;
        move.awayFromWall = 1;
        move.wallBounce = true;
        move.exitFirst = false;
        move.moveObject();

        LevelSim.Zone landed = shots.lvl.zones[move.zone];
        int floor = upper ? landed.upperFloorH : landed.floorH;
        int roof = upper ? landed.upperRoofH : landed.roofH;
        f.active = true;
        f.zone = move.zone;
        f.upperZone = move.stoodInTop;
        f.height(Math.max(roof, Math.min(floor, move.newy)));
        f.pop();
        f.type = bulletType;
        f.x = Fixed.withWhole(f.x, move.newx);
        f.z = Fixed.withWhole(f.z, move.newz);
    }

    /** Un ecart au hasard, jamais nul. */
    private int scatter(int spread) {
        int d = (byte) shots.nav.rand() * spread >> 1;
        return d == 0 ? 2 : d;
    }
}
