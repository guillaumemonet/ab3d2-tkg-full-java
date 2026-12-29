package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * Le tir du joueur : la cadence, les munitions, la cible et le depart des balles.
 *
 * <p>Le jeu vise pour le joueur : il retient ce qui est le plus proche parmi les monstres vivants, les
 * choses encore debout et l'autre joueur, en vue et dans l'axe, et regle la hauteur du tir dessus.
 * L'axe est celui de l'image precedente ({@link #aim}) : le jeu ne le mesure qu'en dessinant. Le regard vers le haut ou le bas ne
 * compte que sans cible, ou pour les balles qui pesent.
 *
 * <p>Les armes instantanees ne tracent pas de rayon vers la cible : chaque plomb la touche au
 * hasard, avec une chance qui baisse avec le carre de la distance et s'annule a 2048 unites.
 */
public class Gunfire {

    /** Le tir part dix unites sous l'oeil, un projectile vingt de plus. */
    private static final int MUZZLE = 10 * 128;
    private static final int LAUNCH = 20 * 128;

    /** La vitesse verticale la plus grande d'un projectile au depart. */
    private static final int MAX_CLIMB = 20 * 128;

    /** La demi-largeur du couloir de visee, et la plus grande profondeur. */
    private static final int AIM_WIDTH = 80;
    private static final int FAR = 0x7FFF;

    /** Un joueur qui tire s'entend : les monstres viennent vers lui. */
    private static final int NOISE = 100;

    private static final int EMPTY_CLICK = 12;

    protected final Shots shots;

    /** Les images restantes avant le prochain tir. */
    public int timeToShoot;

    /** L'adversaire d'une partie a deux, ou null, et vrai si celui qui tire est le second joueur. */
    private final PlayerSim rival;
    private final boolean second;
    /** L'autre joueur est un allie : on ne le blesse pas. */
    private final boolean coop;
    /** L'adversaire est en vue. */
    boolean rivalInSight;

    // --- l'axe du regard a l'image precedente, et ou l'adversaire se tenait ---
    private boolean aimed;
    private int aimX, aimZ, aimAngle;
    private int rivalX, rivalZ;

    /** Ce qui est vise : un monstre, une chose ou un joueur, et ou il se tient. */
    private record Target(Object what, int x, int z, int height, int zone) { }

    // --- la derniere cible cherchee ---
    private Target target;
    private int depth;
    private int rise;

    public Gunfire(Shots shots) {
        this(shots, null, false, false);
    }

    Gunfire(Shots shots, PlayerSim rival, boolean second, boolean coop) {
        this.shots = shots;
        this.rival = rival;
        this.second = second;
        this.coop = coop;
    }

    /** A la fin de l'image : retient l'axe dans lequel on visera a la suivante. */
    public void aim(PlayerSim player) {
        aimed = true;
        aimX = Fixed.whole(player.xOff);
        aimZ = Fixed.whole(player.zOff);
        aimAngle = player.angPos;
        if (rival != null) {
            rivalX = Fixed.whole(rival.xOff);
            rivalZ = Fixed.whole(rival.zOff);
        }
    }

    /**
     * Une image de detente.
     *
     * @return vrai si un tir est parti
     */
    public boolean fire(PlayerSim player, Inventory inv, int gun, boolean trigger) {
        if (timeToShoot != 0) {
            timeToShoot = Math.max(0, timeToShoot - shots.tempFrames);
            return false;
        }
        Database.Gun g = shots.glf.gun(gun);
        Database.BulletDef b = g == null ? null : shots.bullet(g.shoot().bulletType());
        if (b == null || !trigger) {
            return false;
        }
        int type = g.shoot().bulletType();
        int left = inv.ammo(type) - g.shoot().bulletCount();
        player.noiseVol = NOISE;
        if (left < 0) {
            sound(player, EMPTY_CLICK, 100);
            return false;
        }
        timeToShoot = g.shoot().delay();
        inv.setAmmo(type, left);
        sound(player, g.shoot().sfx(), 300);
        shoot(player, b, type, g.shoot().bulletCount());
        return true;
    }

    private void sound(PlayerSim player, int sample, int volume) {
        SfxQueue sfx = shots.sfx;
        if (sfx != null) {
            sfx.idHigh(0xFB);
            sfx.notIfPlaying = false;
            sfx.at(sample, volume, Fixed.whole(player.xOff), Fixed.whole(player.zOff));
        }
    }

    /** Le tir part : la cible, puis les balles. */
    protected void shoot(PlayerSim player, Database.BulletDef b, int type, int count) {
        findTarget(player);
        boolean instant = b.hitScan() != 0;
        if (instant && target == null) {
            shootAhead(player, type);
        } else if (instant) {
            for (int i = 0; i < Math.max(1, count); i++) {
                if (pelletHits(player)) {
                    hit(player, b, type);
                } else {
                    miss(player, type);
                }
            }
        } else {
            launch(player, b, type, count, climb(player, b));
        }
    }

    // ------------------------------------------------------------------ la cible

    /** La profondeur de la derniere cible cherchee ; la plus grande si aucune n'est retenue. */
    int depth() {
        return depth;
    }

    /** Le plus proche dans l'axe du regard, et pas trop au-dessus ni au-dessous. */
    private void findTarget(PlayerSim player) {
        target = null;
        depth = FAR;
        rise = 0;
        if (!aimed) {
            return;
        }
        for (Object o : shots.inOrder) {
            if (o instanceof Aliens.Alien a) {
                if ((a.seePlayer || coop) && a.zone >= 0 && a.hitPoints != 0) {
                    consider(player, a.x, a.z, new Target(a, a.x, a.z, a.height, a.zone), a.upperZone);
                }
            } else if (!second || coop) {                      // le jeu ne montre les choses qu'au premier joueur
                ObjectRuntime.Thing t = (ObjectRuntime.Thing) o;
                if ((t.seesPlayer || coop) && t.zone >= 0 && t.hitPoints != 0) {
                    consider(player, t.entity.x(), t.entity.z(),
                            new Target(t, t.entity.x(), t.entity.z(), t.height, t.zone),
                            t.entity.upperZone() != 0);
                }
            }
        }
        if (rival != null && rivalInSight && rival.alive()) {
            consider(player, rivalX, rivalZ, new Target(rival, Fixed.whole(rival.xOff),
                    Fixed.whole(rival.zOff), rival.middle(), rival.zone), rival.stoodInTop);
        }
    }

    /** Retient {@code t}, vu en ({@code x}, {@code z}) a l'image precedente, s'il est le mieux place. */
    private void consider(PlayerSim player, int x, int z, Target t, boolean top) {
        int sin = shots.sinCos.sin(aimAngle);
        int cos = shots.sinCos.cos(aimAngle);
        int dx = (short) (x - aimX);
        int dz = (short) (z - aimZ);
        int ahead = Fixed.whole(dx * sin + dz * cos << 2);
        int aside = (short) Fixed.whole(Math.abs(2 * (dx * cos - dz * sin))) >> 1;
        int dy = ((short) t.height << 7) - player.yOff;
        if (ahead > 0 && aside <= AIM_WIDTH && Math.abs(dy) / 44 <= ahead && ahead <= depth
                && (!coop || sees(player, t, top))) {
            target = t;
            depth = ahead;
            rise = dy;
        }
    }

    /**
     * En CO-OP un monstre n'en regarde qu'un, et le jeu ne montre les choses qu'au premier joueur :
     * chacun regarde donc lui-meme.
     */
    private boolean sees(PlayerSim player, Target t, boolean top) {
        Los los = shots.los;
        los.viewerX = Fixed.whole(player.xOff);
        los.viewerZ = Fixed.whole(player.zOff);
        los.viewerY = player.yOff >> 7;
        los.viewerZone = player.zone;
        los.viewerTop = player.stoodInTop;
        los.targetX = t.x;
        los.targetZ = t.z;
        los.targetY = t.height;
        los.targetZone = t.zone;
        los.targetTop = top;
        los.canItBeSeen();
        return los.canSee;
    }

    /** La vitesse verticale d'un projectile : vers la cible, ou selon le regard. */
    private int climb(PlayerSim player, Database.BulletDef b) {
        if (target == null || b.gravity() != 0) {
            return player.aimSpeed >> 8 - b.speed();
        }
        int flight = Math.max(1, depth >> b.speed());
        return (short) Fixed.div(rise - player.height + 18 * 256, flight);
    }

    // ------------------------------------------------------------------ les projectiles

    /** Les projectiles partent en eventail, tant qu'il reste des emplacements. */
    private void launch(PlayerSim player, Database.BulletDef b, int type, int count, int climb) {
        int angle = player.angPos - (count - 1 << 7);
        int climbing = Math.max(-MAX_CLIMB, Math.min(MAX_CLIMB, climb));
        for (int i = 0; i < Math.max(1, count); i++) {
            Shots.Shot s = shots.free();
            if (s == null) {
                return;
            }
            launch(s, player, b, type);
            s.velX = shots.sinCos.sin(angle) << b.speed();
            s.velZ = shots.sinCos.cos(angle) << b.speed();
            s.velY = climbing;
            angle += 256;
        }
    }

    /** Un projectile du joueur, a la bouche de l'arme ; reste a lui donner sa vitesse. */
    protected final void launch(Shots.Shot s, PlayerSim player, Database.BulletDef b, int type) {
        Shots.launch(s, b, type);
        s.enemyFlags = coop ? Shots.HITS_ALIENS | Shots.HITS_THINGS
                : second ? Shots.FROM_PLAYER2 : Shots.FROM_PLAYER1;
        s.x = Fixed.withWhole(s.x, Fixed.whole(player.xOff));
        s.z = Fixed.withWhole(s.z, Fixed.whole(player.zOff));
        s.zone = player.zone;
        s.upperZone = player.stoodInTop;
        s.height(player.yOff + MUZZLE + LAUNCH);
    }

    // ------------------------------------------------------------------ les armes instantanees

    /** Le de d'un plomb, contre le carre de la distance a plat. */
    private boolean pelletHits(PlayerSim player) {
        return pelletHits(player, target.x, target.z);
    }

    protected final boolean pelletHits(PlayerSim player, int x, int z) {
        int dx = (short) (x - Fixed.whole(player.xOff));
        int dz = (short) (z - Fixed.whole(player.zOff));
        int draw = shots.nav == null ? FAR : shots.nav.rand() & 0x7FFF;
        return 2 * draw > dx * dx + dz * dz >> 6;
    }

    /** Un plomb qui touche marque la cible ; sans emplacement pour la marque, il ne blesse pas. */
    private void hit(PlayerSim player, Database.BulletDef b, int type) {
        Shots.Shot s = shots.free();
        if (s == null) {
            return;
        }
        Shots.mark(s, type, target.x, target.z, (short) target.height << 7, target.zone);
        s.x = target.what == rival ? rival.xOff : target.x << 16;
        s.z = target.what == rival ? rival.zOff : target.z << 16;
        int damage = b.hitDamage() & 0xFF;
        int pushX = recoilX(player);
        int pushZ = recoilZ(player);
        if (target.what instanceof Aliens.Alien a) {
            shots.targets.hit(a, damage);
            a.impactX = pushX;
            a.impactZ = pushZ;
        } else if (target.what instanceof ObjectRuntime.Thing t) {
            Shots.damage(t, damage);
            t.impactX = pushX;
            t.impactZ = pushZ;
        } else {
            rival.damageTaken = rival.damageTaken + damage & 0xFF;
            rival.impactX = pushX;
            rival.impactZ = pushZ;
        }
    }

    /** Le recul d'un plomb : une pichenette dans la direction du tir. */
    protected final int recoilX(PlayerSim player) {
        return shots.sinCos.sin(player.angPos) >> 13;
    }

    protected final int recoilZ(PlayerSim player) {
        return shots.sinCos.cos(player.angPos) >> 13;
    }

    /**
     * Un plomb qui rate passe la cible et marque le mur derriere. Sa hauteur ne vient pas de la
     * cible : le jeu lit par erreur ce qui suit la table des entites du niveau.
     */
    private void miss(PlayerSim player, int type) {
        int x = Fixed.whole(player.xOff);
        int z = Fixed.whole(player.zOff);
        shots.aimRay(x, player.yOff + MUZZLE, z,
                (short) (x + ((short) (target.x - x) >> 1)), shots.missHeight << 7,
                (short) (z + ((short) (target.z - z) >> 1)), player.zone, player.stoodInTop);
        shots.castRay();
        Shots.Shot s = shots.free();
        if (s != null) {
            Move move = shots.move;
            Shots.mark(s, type, move.newx, move.newz, move.newy, move.zone);
        }
    }

    /** Sans cible, un seul rayon part a plat droit devant, un peu devie en hauteur. */
    private void shootAhead(PlayerSim player, int type) {
        int x = Fixed.whole(player.xOff);
        int y = player.yOff + MUZZLE;
        int z = Fixed.whole(player.zOff);
        int spread = shots.nav == null ? 0 : (shots.nav.rand() & 0xFFF) - 0x800;
        shots.aimRay(x, y, z,
                (short) (x + (shots.sinCos.sin(player.angPos) >> 7)), y + spread,
                (short) (z + (shots.sinCos.cos(player.angPos) >> 7)),
                player.zone, player.stoodInTop);
        shots.castRay();
        Shots.Shot s = shots.free();
        if (s != null) {
            Move move = shots.move;
            Shots.mark(s, type, move.newx, move.newz, move.wallhitheight, move.zone);
        }
    }
}
