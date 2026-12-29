package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.level.Level;
import fr.eloane.ab3d2.full.render.Screen;

/**
 * Le joueur : ce qu'il demande, sa chute, puis son deplacement.
 *
 * <p>Les commandes produisent une INTENTION ({@code snap*}) ; {@link #control()} la fait passer par
 * la collision et arrete la position ({@code xOff}, {@code zOff}, {@code zone}).
 *
 * <p>{@code xOff} et {@code zOff} sont en 16.16. Une unite horizontale en vaut 128 de hauteur, et la
 * hauteur croit vers le bas. Un tour fait 8192 unites d'angle.
 */
public final class PlayerSim {

    /** La taille du joueur, debout et accroupi. */
    public static final int PLR_STAND_HEIGHT = 12 * 1024;
    public static final int PLR_CROUCH_HEIGHT = 8 * 1024;

    /** Le rang du jetpack parmi les objets, et de son carburant parmi les consommables. */
    private static final int JETPACK_ITEM = 1;
    private static final int JETPACK_FUEL = 1;
    private static final int MAX_JETPACK_FUEL = 250;

    /** Le regard vers le haut ou le bas : en lignes d'ecran, et en vitesse verticale de tir. */
    private static final int FULL_MAX_LOOK = Screen.FULL_HEIGHT / 2;
    private static final int SMALL_MAX_LOOK = Screen.SMALL_HEIGHT / 2;
    private static final int FULL_KEY_LOOK = 6;
    private static final int SMALL_KEY_LOOK = 4;
    private static final int KEY_AIM = 512;
    private static final int MOUSE_AIM = 85;
    private static final int MAX_AIM = 512 * 20;

    /** Les identifiants des bruits du joueur, et ceux de quelques sons. */
    private static final int FEET_ID = 0xFFF8;
    private static final int TELEPORT_ID = 0xFFF9;
    private static final int SPLASH = 6;
    private static final int TELEPORT = 26;

    private final LevelSim lvl;
    private final Move move;
    private final SinCos sinCos;
    private final boolean second;

    // --- la position arretee, et l'intention ---
    public int xOff, zOff;
    public int snapXOff, snapZOff;
    /** Ou il voulait aller a cette image, avant que les murs ne l'arretent. */
    int wantedX, wantedZ;
    /** La hauteur de l'oeil, balancement du pas compris ; puis sans lui ; puis celle du sol. */
    public int yOff;
    public int snapYOff;
    public int snapTYOff;
    public int snapYVel;
    public int xSpdVal, zSpdVal;
    public int angPos;
    /** La vitesse de rotation : les touches et les coups recus la changent, le frottement la tue. */
    public int angSpd;
    public int height = PLR_STAND_HEIGHT;
    public int bobble, walkSfxTime, addToBobble;
    public int bobbleY;

    /** De combien l'horizon est decale, en lignes : negatif quand on regarde vers le haut. */
    public int lookOffset;
    private int maxLook = FULL_MAX_LOOK;
    private int keyLook = FULL_KEY_LOOK;
    /** La vitesse verticale que le regard donne aux tirs, avant la mise a l'echelle de la balle. */
    public int aimSpeed;

    /**
     * Le balancement lateral du pas, ajoute a l'abscisse de tout ce qu'on dessine ; puis le meme
     * dans le plan du sol, pour la texture des sols.
     */
    public int wobble;
    public int wobbleX;
    public int wobbleZ;

    public int zone;
    public boolean stoodInTop;
    /** On controle ses mouvements : pose au sol, dans l'eau ou en vol. */
    public boolean decelerate = true;
    public int fallDamage;
    /** La vitesse du sol, quand un ascenseur l'emporte. */
    public int floorSpd;
    /** Vrai l'image ou un teleporteur vient d'agir. */
    public boolean teleported;
    /** Le bruit du dernier tir : il attire les monstres. */
    public int noiseVol;
    /** File de bruitages, ou null si muet. */
    public SfxQueue sfx;
    /** Les entites qui bloquent, ou null si rien ne bloque. */
    public Collide collide;
    /** Accroupi par la touche ; puis par un plafond trop bas. */
    public boolean ducked;
    public boolean squished;
    /** L'inventaire, pour le jetpack ; null = pas de jetpack. */
    public Inventory inventory;
    /** Le jetpack pousse. */
    public boolean jetpackOn;

    /** Par type de sol : les degats, et le bruit de pas plus un. */
    public int[] floorDamage = new int[16];
    public int[] floorSfx = new int[16];
    /** Les sols toxiques ne frappent qu'une image sur cent. */
    private int timeToDamage = 100;

    /** Les degats de l'image, sur un octet, et l'elan des coups recus. */
    public int damageTaken;
    public int impactX, impactZ;
    /** L'elan vertical : seul le souffle d'une explosion en donne. */
    public int impactY;

    /** Le deplacement de la derniere image, en seiziemes : les monstres visent en avant de lui. */
    public int xDiff, zDiff;
    private int lastX, lastZ;

    // --- les commandes de l'image ---
    public boolean forward, backward, stepLeft, stepRight, turnLeft, turnRight, run, jump;
    /** Front montant : chaque appui change d'etat. */
    public boolean duckTap;

    public PlayerSim(LevelSim lvl, Level data, SinCos sinCos) {
        this(lvl, data.start1(), sinCos, 0b100000000, false);
    }

    /** L'un des deux joueurs, la ou le niveau le fait partir. */
    static PlayerSim of(LevelSim lvl, Level data, SinCos sinCos, boolean second) {
        return second ? new PlayerSim(lvl, data.start2(), sinCos, 0b100000000000, true)
                : new PlayerSim(lvl, data, sinCos);
    }

    /** @param wallFlags le bit que ce joueur pose sur les aretes qu'il touche */
    private PlayerSim(LevelSim lvl, Level.Start start, SinCos sinCos, int wallFlags, boolean second) {
        this.second = second;
        this.lvl = lvl;
        this.sinCos = sinCos;
        this.move = new Move(lvl);
        this.move.wallFlags = wallFlags;
        this.move.extLen = 40;
        this.move.stepDown = 0x1000000;
        zone = start.zone();
        xOff = snapXOff = start.x() << 16;
        zOff = snapZOff = start.z() << 16;
        int floor = lvl.zones[zone] != null ? lvl.zones[zone].floorH : 0;
        yOff = snapYOff = snapTYOff = floor - PLR_STAND_HEIGHT;
    }

    /** Au debut de l'image : mesure le deplacement de la precedente. */
    public void beginFrame(int tempFrames) {
        int frames = Math.max(1, tempFrames);
        int x = Fixed.whole(xOff);
        int z = Fixed.whole(zOff);
        xDiff = (short) ((x - lastX << 4) / frames);
        zDiff = (short) ((z - lastZ << 4) / frames);
        lastX = x;
        lastZ = z;
    }

    /** Le milieu du corps, sans le balancement du pas : c'est la que les tirs le touchent. */
    public int middle() {
        return (short) (snapYOff + (height >> 1) >> 7);
    }

    /** Vrai s'il est encore la pour prendre un coup. */
    boolean alive() {
        return inventory == null || inventory.health() > 0;
    }

    // ------------------------------------------------------------------ les commandes

    /** Tourne d'un coup, comme le fait la souris. */
    public void look(int delta) {
        angPos = angPos + delta & SinCos.MASK;
    }

    /** Le regard se compte en lignes de la vue : il change d'echelle avec elle. */
    public void fullView(boolean on) {
        maxLook = on ? FULL_MAX_LOOK : SMALL_MAX_LOOK;
        keyLook = on ? FULL_KEY_LOOK : SMALL_KEY_LOOK;
        lookOffset = on ? lookOffset + (lookOffset >> 1) : lookOffset * 2 / 3;
    }

    /** Une touche leve ou baisse les yeux ; {@code way} vaut -1 vers le haut, 1 vers le bas. */
    public void lookKey(int way) {
        tilt(way * keyLook, way * KEY_AIM);
    }

    /** La souris leve ou baisse les yeux, de tant de lignes. */
    public void lookMouse(int lines) {
        tilt(lines, lines * MOUSE_AIM);
    }

    /** Le tir et l'image ont chacun leur echelle ; ils ne se recalent qu'en butee. */
    private void tilt(int lines, int aim) {
        aimSpeed += aim;
        lookOffset += lines;
        if (lookOffset <= -maxLook) {
            lookOffset = -maxLook;
            aimSpeed = -MAX_AIM;
        } else if (lookOffset >= maxLook) {
            lookOffset = maxLook;
            aimSpeed = MAX_AIM;
        }
    }

    public void lookAhead() {
        lookOffset = 0;
        aimSpeed = 0;
    }

    /** La taille : la touche la choisit, un plafond bas l'impose, et on y va par pas de 1024. */
    private void duckControl() {
        if (duckTap) {
            ducked = !ducked;
        }
        LevelSim.Zone z = lvl.zones[zone];
        int headroom = stoodInTop ? z.upperFloorH - z.upperRoofH : z.floorH - z.roofH;
        squished = headroom <= PLR_STAND_HEIGHT + 3 * 1024;
        int target = low() ? PLR_CROUCH_HEIGHT : PLR_STAND_HEIGHT;
        height += Integer.signum(target - height) * 1024;
    }

    boolean low() {
        return ducked || squished;
    }

    /** Transforme les commandes en rotation et en vitesse. */
    public void keyboardControl() {
        duckControl();
        turn();

        int pace = run ? 3 : 2;
        if (low()) {
            pace >>= 1;
        }
        // Avant et arriere ensemble avancent : la marche avant a deja retourne l'allure.
        int ahead = forward ? pace : backward ? -pace : 0;
        int aside = 0;
        if (stepLeft) {
            aside = pace;
        }
        if (stepRight) {
            aside = -(aside + 2 * pace >> 1);
        }
        addToBobble = -ahead << 6;

        if (decelerate) {
            int sin = sinCos.sin(angPos);
            int cos = sinCos.cos(angPos);
            xSpdVal += friction(xSpdVal) + sin * ahead - cos * aside;
            zSpdVal += friction(zSpdVal) + cos * ahead + sin * aside;
        }
        snapXOff += xSpdVal;
        snapZOff += zSpdVal;
    }

    /** Les touches poussent la vitesse de rotation, le frottement en retire un quart. */
    private void turn() {
        if (decelerate) {
            angSpd = 3 * angSpd >> 2;
            if (angSpd < 0) {
                angSpd++;
            }
            int push = run ? 14 : 10;
            int max = run ? 60 : 35;
            if (turnLeft) {
                angSpd -= push;
            }
            if (turnRight) {
                angSpd += push;
            }
            angSpd = Math.max(-max, Math.min(max, angSpd));
        }
        look(2 * angSpd);
    }

    /**
     * Un mort dans une partie a deux : il tombe, glisse encore un peu, et regarde le sol, a genoux.
     */
    void deadControl() {
        addToBobble = 0;
        height = PLR_CROUCH_HEIGHT;
        lookOffset = -maxLook;                         // sur le dos, les yeux au plafond
        fall();
        if (decelerate) {
            xSpdVal += friction(xSpdVal);
            zSpdVal += friction(zSpdVal);
        }
        snapXOff += xSpdVal;
        snapZOff += zSpdVal;
        if (decelerate) {
            angSpd >>= 2;
            if (angSpd < 0) {
                angSpd++;
            }
        }
        look(2 * angSpd);
    }

    /** Un huitieme de la vitesse, repris a chaque image ; l'arrondi va toujours vers l'arret. */
    private static int friction(int speed) {
        return speed < 0 ? (-speed >> 3) + 1 : -speed >> 3;
    }

    // ------------------------------------------------------------------ la chute

    /** La pesanteur, le saut, le jetpack, l'eau, le sol et le plafond. */
    public void fall() {
        if (snapTYOff < snapYOff) {                    // sous le sol : il nous remonte
            decelerate = true;
            settle(snapYOff + Math.max(snapTYOff - snapYOff, -512), snapYVel);
        } else if (snapTYOff == snapYOff) {
            stand();
        } else {
            drop();
        }
    }

    private void stand() {
        decelerate = true;
        land();
        bobble = bobble + addToBobble & SinCos.MASK;
        int walked = (short) (addToBobble + walkSfxTime);
        walkSfxTime = walked & 4095;
        if ((walked & ~4095) != 0) {
            footstep();
        }
        int speed = (short) floorSpd << 6;
        if (jump && (inventory == null || inventory.health() > 0)) {
            speed = snapYOff >= lvl.zones[zone].water ? -512 : -1024;
        }
        speed = Math.min(speed, 0);
        settle(snapYOff + speed, speed);
    }

    private void drop() {
        int speed = snapYVel;
        decelerate = snapTYOff - snapYOff <= 16 * 64;  // presque au sol, on garde le controle
        jetpackOn = false;
        if (inventory != null && inventory.items[JETPACK_ITEM] != 0
                && inventory.consumables[JETPACK_FUEL] != 0) {
            inventory.consumables[JETPACK_FUEL] =
                    Math.min(inventory.consumables[JETPACK_FUEL], MAX_JETPACK_FUEL);
            decelerate = true;
            if (jump) {
                inventory.consumables[JETPACK_FUEL]--;
                speed -= 128;
                fallDamage = 0;
                bobble = bobble + 40 & SinCos.MASK;
                jetpackOn = true;
            }
        }
        int y = snapYOff + speed;
        if (snapTYOff <= y) {
            land();
            settle(y, (short) floorSpd << 6);
            return;
        }
        speed += 64;
        fallDamage++;
        int water = lvl.zones[zone].water;
        if (y >= water) {
            if (water >= 0) {                          // le jeu ne fait « plouf » que si l'eau est a zero ou plus bas
                feetSound(SPLASH);
            }
            decelerate = true;
            fallDamage = 0;
            speed = Math.min(speed, 512);
        }
        settle(y, speed);
    }

    /** Une chute de plus de cent images blesse. */
    private void land() {
        if (fallDamage > 100) {
            damageTaken = damageTaken + fallDamage - 100 & 0xFF;
        }
        fallDamage = 0;
    }

    /** Arrete la hauteur et la vitesse, la tete sous le plafond. */
    private void settle(int y, int speed) {
        LevelSim.Zone z = lvl.zones[zone];
        int ceiling = (stoodInTop ? z.upperRoofH : z.roofH) + 10 * 256;
        boolean bumped = ceiling >= y;
        snapYOff = bumped ? ceiling : y;
        snapYVel = bumped ? Math.max(speed, 0) : speed;
    }

    /** Le bruit de pas, selon le sol, ou l'eau si l'on patauge. */
    private void footstep() {
        if (zone < 0 || zone >= lvl.zones.length) {
            return;
        }
        LevelSim.Zone z = lvl.zones[zone];
        if (z.water < z.floorH && z.water >= yOff && !stoodInTop) {
            feetSound(SPLASH);
            return;
        }
        int floor = stoodInTop ? z.upperFloorNoise : z.floorNoise;
        if (floor >= 0 && floor < floorSfx.length && floorSfx[floor] > 0) {
            feetSound(floorSfx[floor] - 1);
        }
    }

    /** Un bruit pose cent unites devant le joueur. */
    private void feetSound(int sample) {
        if (sfx != null) {
            sfx.id = FEET_ID;
            sfx.notIfPlaying = false;
            sfx.here(sample, 80, 0, 100);
        }
    }

    // ------------------------------------------------------------------ le deplacement

    /** Fait passer l'intention par la collision, et arrete la position. */
    public void control() {
        teleported = false;
        int oldx = Fixed.whole(xOff);
        int oldz = Fixed.whole(zOff);
        xOff = snapXOff;
        zOff = snapZOff;
        wantedX = Fixed.whole(xOff);
        wantedZ = Fixed.whole(zOff);
        sway();

        int bodyHeight = height - bobbleY;
        int newx = Fixed.whole(xOff);
        int newz = Fixed.whole(zOff);
        if (!teleport(oldx, oldz, bodyHeight)) {
            if (blocked(newx, newz, oldx, oldz, bodyHeight)) {
                commit(oldx, oldz);
            } else {
                walk(oldx, oldz, newx, newz, bodyHeight);
            }
        }
        LevelSim.Zone z = lvl.zones[zone];
        snapTYOff = (stoodInTop ? z.upperFloorH : z.floorH) - height;
    }

    /** Le balancement du pas : la tete rebondit, et roule d'un cote a l'autre. */
    private void sway() {
        int swing = sinCos.value(bobble);
        bobbleY = 16384 - Math.abs(swing) >> 4;
        if (!low()) {
            bobbleY *= 2;
        }
        yOff = snapYOff + bobbleY;
        wobble = swing >> 6;
        wobbleX = sinCos.sin(angPos) * wobble >> 22;
        wobbleZ = -(sinCos.cos(angPos) * wobble >> 22);
    }

    /** Un secteur teleporteur agit tout de suite, sauf si l'arrivee est occupee. */
    private boolean teleport(int oldx, int oldz, int bodyHeight) {
        LevelSim.Zone here = lvl.zones[zone];
        if (here.telZone < 0 || blocked(here.telX, here.telZ, oldx, oldz, bodyHeight)) {
            return false;
        }
        zone = here.telZone;
        commit(here.telX, here.telZ);
        yOff += lvl.zones[zone].floorH - here.floorH;
        snapYOff = snapTYOff = yOff;
        teleported = true;
        if (sfx != null) {
            sfx.id = TELEPORT_ID;
            sfx.here(TELEPORT, 100, 0, 0);
        }
        return true;
    }

    private void walk(int oldx, int oldz, int newx, int newz, int bodyHeight) {
        move.oldx = oldx;
        move.oldz = oldz;
        move.newx = newx;
        move.newz = newz;
        move.newy = yOff;
        move.oldy = yOff;
        move.zone = zone;
        move.stoodInTop = stoodInTop;
        move.thingHeight = bodyHeight;
        move.stepUp = low() ? 10 * 256 : 40 * 256;
        move.moveObject();
        stoodInTop = move.stoodInTop;
        zone = move.zone;
        commit(move.newx, move.newz);
    }

    /** Les places ou se mettre a cote d'un autre, de la meilleure a la moins bonne : ses cotes, derriere, devant. */
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, -1}, {0, 1}, {1, -1}, {-1, -1}, {1, 1}, {-1, 1}};
    private static final int[] GAPS = {96, 64, 40};

    /** Se place tout pres d'un autre joueur, dans le meme secteur et sans mur ni obstacle ; au pire, sur lui. */
    void beside(PlayerSim other) {
        int x = Fixed.whole(other.xOff);
        int z = Fixed.whole(other.zOff);
        int flags = move.wallFlags;
        move.wallFlags = 0;                            // on essaie : aucune porte ne doit le sentir
        boolean found = false;
        for (int gap : GAPS) {
            for (int[] side : SIDES) {
                if (!found) {
                    found = stands(other, x, z, x + side[0] * gap, z + side[1] * gap);
                }
            }
        }
        if (!found) {
            join(other, x, z);
        }
        move.wallFlags = flags;
    }

    private boolean stands(PlayerSim other, int x, int z, int toX, int toZ) {
        join(other, x, z);
        if (blocked(toX, toZ, x, z, height)) {
            return false;
        }
        walk(x, z, toX, toZ, height);
        return zone == other.zone && Fixed.whole(xOff) == toX && Fixed.whole(zOff) == toZ;
    }

    private void join(PlayerSim other, int x, int z) {
        zone = other.zone;
        stoodInTop = other.stoodInTop;
        yOff = snapYOff = snapTYOff = other.yOff;
        commit(x, z);
    }

    private void commit(int x, int z) {
        xOff = snapXOff = Fixed.withWhole(xOff, x);
        zOff = snapZOff = Fixed.withWhole(zOff, z);
    }

    private boolean blocked(int newx, int newz, int oldx, int oldz, int bodyHeight) {
        return collide != null
                && collide.check(newx, newz, oldx, oldz, yOff, bodyHeight, zone, stoodInTop);
    }

    public boolean hitWall() {
        return move.hitwall;
    }

    // ------------------------------------------------------------------ les coups

    /**
     * Encaisse les degats de l'image : l'elan entre dans les vitesses, un coup lateral secoue la
     * vue au hasard, et la sante baisse. Le jeu oublie de lancer le second joueur en l'air, et garde
     * l'elan de son dernier coup.
     *
     * @return les degats appliques
     */
    public int applyDamage(Inventory inv, Nav rand) {
        int damage = damageTaken & 0xFF;
        if (damage == 0) {
            return 0;
        }
        int twist = impactX != 0 || impactZ != 0 ? damage : 0;
        xSpdVal += impactX << 16;
        zSpdVal += impactZ << 16;
        if (!second) {
            snapYVel += impactY << 8;
            impactX = 0;
            impactY = 0;
            impactZ = 0;
        }
        angSpd = (short) (angSpd + ((short) rand.rand() * twist >> 12));
        inv.consumables[0] = (short) (inv.consumables[0] - damage);
        damageTaken = 0;
        return damage;
    }

    /**
     * Le type de sol du secteur ronge le joueur une image sur cent, qu'il le touche ou non : c'est
     * la regle de 1996 (exe $43ae8c), Rebuilt exigeait le contact.
     */
    public void floorDamage() {
        if (--timeToDamage > 0) {
            return;
        }
        timeToDamage = 100;
        if (zone < 0 || zone >= lvl.zones.length) {
            return;
        }
        LevelSim.Zone z = lvl.zones[zone];
        int floor = stoodInTop ? z.upperFloorNoise : z.floorNoise;
        if (floor >= 0 && floor < floorDamage.length) {
            damageTaken = damageTaken + floorDamage[floor] & 0xFF;
        }
    }

    // ------------------------------------------------------------------ pour une vue en metres

    /** La position de l'oeil, en metres (64 unites), Z et hauteur retournes. */
    public float worldX() {
        return (xOff / 65536f) / 64f;
    }

    public float worldZ() {
        return -(zOff / 65536f) / 64f;
    }

    public float worldY() {
        return -yOff / 8192f;
    }

    /** L'angle de la vue pour un repere dont l'axe Z est retourne. */
    public float yawRadians() {
        return (float) (Math.PI - angPos / 8192.0 * Math.PI * 2.0);
    }
}
