package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * La visee libre du remake en trois dimensions : le tir suit le regard a n'importe quelle pente, et
 * touche ce qui se trouve sur son trajet, sans visee automatique. La cadence, les munitions, les
 * degats et le de de precision restent ceux du jeu.
 */
public final class FreeAim extends Gunfire {

    /** Decolle un impact du mur, pour que le panneau d'explosion n'y soit pas a moitie enfonce. */
    private static final int IMPACT_BACKOFF = 24;

    /** La pente du regard : positive vers le haut. */
    public float slope;

    public FreeAim(Shots shots) {
        super(shots);
    }

    @Override
    protected void shoot(PlayerSim player, Database.BulletDef b, int type, int count) {
        if (b.hitScan() != 0) {
            instant(player, b, type, Math.max(1, count));
            return;
        }
        // On fait tourner la vitesse au lieu de l'incliner : sa norme ne change pas. Une unite
        // horizontale en vaut 128 de hauteur, et la hauteur croit vers le bas.
        double level = 1 / Math.sqrt(1 + (double) slope * slope);
        int climb = (int) Math.round(-64.0 * (1 << b.speed()) * slope * level);
        int angle = player.angPos - (count - 1 << 7);
        for (int i = 0; i < Math.max(1, count); i++) {
            Shots.Shot s = shots.free();
            if (s == null) {
                return;
            }
            launch(s, player, b, type);
            s.velX = (int) Math.round((shots.sinCos.sin(angle) << b.speed()) * level);
            s.velZ = (int) Math.round((shots.sinCos.cos(angle) << b.speed()) * level);
            s.velY = (short) climb;
            angle += 256;
        }
    }

    private void instant(PlayerSim player, Database.BulletDef b, int type, int pellets) {
        int x = Fixed.whole(player.xOff);
        int y = player.yOff + 10 * 128;
        int z = Fixed.whole(player.zOff);
        int dx = shots.sinCos.sin(player.angPos) >> 7;
        int dz = shots.sinCos.cos(player.angPos) >> 7;
        int step = (int) Math.round(Math.hypot(dx, dz));
        shots.aimRay(x, y, z, (short) (x + dx), y - Math.round(slope * 128f * step),
                (short) (z + dz), player.zone, player.stoodInTop);

        Move move = shots.move;
        shots.moving = true;
        Object struck = null;
        for (int i = 0; i <= 64; i++) {
            int from = move.zone;
            move.moveObject();
            struck = shots.firstCrossed(move, from, player.stoodInTop);
            if (struck != null || move.hitwall) {
                break;
            }
            shots.advanceRay();
        }
        if (struck != null && !strike(player, b, struck, pellets)) {
            struck = null;                             // tout a rate : la marque va au mur derriere
            for (int i = 0; !move.hitwall && i < 64; i++) {
                shots.advanceRay();
                move.moveObject();
            }
        }
        Shots.Shot s = shots.free();
        if (s == null) {
            return;
        }
        if (struck != null) {
            Shots.mark(s, type, Shots.xOf(struck), Shots.zOf(struck), move.wallhitheight, move.zone);
        } else {
            int bx = (short) (move.newx - move.oldx);
            int bz = (short) (move.newz - move.oldz);
            int length = Math.max(1, (int) Math.hypot(bx, bz));
            Shots.mark(s, type, move.newx - bx * IMPACT_BACKOFF / length,
                    move.newz - bz * IMPACT_BACKOFF / length, move.wallhitheight, move.zone);
        }
        s.upperZone = move.stoodInTop;
    }

    /** Jette le de de chaque plomb. Rend faux si tous ont rate. */
    private boolean strike(PlayerSim player, Database.BulletDef b, Object struck, int pellets) {
        int hits = 0;
        for (int i = 0; i < pellets; i++) {
            if (pelletHits(player, Shots.xOf(struck), Shots.zOf(struck))) {
                hits++;
            }
        }
        if (hits == 0) {
            return false;
        }
        int damage = (b.hitDamage() & 0xFF) * hits & 0xFF;
        if (struck instanceof Aliens.Alien a) {
            shots.targets.hit(a, damage);
            a.impactX = recoilX(player);
            a.impactZ = recoilZ(player);
        } else {
            ObjectRuntime.Thing t = (ObjectRuntime.Thing) struck;
            Shots.damage(t, damage);
            t.impactX = recoilX(player);
            t.impactZ = recoilZ(player);
        }
        return true;
    }
}
