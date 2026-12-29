package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Les projectiles : leur vol, leurs rebonds, ce qu'ils touchent, et les morceaux des monstres.
 *
 * <p>Le jeu garde vingt emplacements pour les tirs du joueur et vingt pour ceux des monstres. Un tir
 * prend le premier libre et le rend quand son animation d'impact est finie : c'est ce qui borne la
 * cadence reelle des armes rapides. {@link Gunfire} fait partir les tirs du joueur, {@link Blast}
 * les explosions.
 *
 * <p>Les positions et les vitesses horizontales sont en 16.16, les hauteurs en 1/128 d'unite, et la
 * hauteur croit vers le bas.
 */
public final class Shots {

    /** Les emplacements du joueur, puis ceux des monstres. */
    public static final int PLR_POOL = 20;
    public static final int ALIEN_POOL = 20;
    public static final int POOL = PLR_POOL + ALIEN_POOL;

    /** Ce que touche un tir, un bit par type d'entite : monstres, choses, joueur un, joueur deux. */
    static final int HITS_ALIENS = 1;
    static final int HITS_THINGS = 1 << 1;
    static final int HITS_PLAYER1 = 1 << 4;
    static final int HITS_PLAYER2 = 1 << 5;
    static final int FROM_PLAYER1 = HITS_ALIENS | HITS_THINGS | HITS_PLAYER2;
    static final int FROM_PLAYER2 = HITS_ALIENS | HITS_THINGS | HITS_PLAYER1;
    private static final int FROM_ALIEN = HITS_THINGS | HITS_PLAYER1 | HITS_PLAYER2;

    /** La demi-hauteur d'un projectile, et sa vitesse de chute la plus grande. */
    private static final int RADIUS = 10 * 128;
    private static final int MAX_FALL = 10 * 256;

    /** Au-dela de cette difference de hauteur, un tir en mouvement passe a cote. */
    private static final int HIT_HEIGHT = 50;

    /** L'ecart lateral tolere : les monstres et les choses sont deux fois plus larges que le joueur. */
    private static final int WIDE = 80;
    private static final int NARROW = 40;

    /** Un emplacement. */
    public static final class Shot {
        public boolean active;
        /** Un tir qui part garde les fractions de celui qui occupait sa place. */
        public int x, z;
        /** La hauteur, et la meme en unites entieres pour le dessin. */
        public int accY;
        public int heightWord;
        public int velX, velZ;
        public int velY;
        public int zone;
        public boolean upperZone;
        /** Le rang de sa definition de balle. */
        public int type;
        public int lifetime;
        /** Le pas d'animation courant. */
        public int anim;
        /** L'animation d'impact est en cours : le tir ne vole plus. */
        public boolean popping;
        public int gravity;
        public int power;
        public int enemyFlags;
        public boolean bounceHoriz;
        public boolean bounceVert;

        // --- ce que le dessin en montre ---
        public int sheet;
        public int frame;
        public boolean additive;
        /** La taille du halo, ou zero si ce n'en est pas un. */
        public int glareSize;
        /** La demi-taille du sprite, largeur et hauteur dans le meme mot. */
        public int size;
        /** La lumiere emise. */
        public int brightness;

        /** Son secteur, ou -1 s'il est libre. */
        int zoneIfActive() {
            return active ? zone : -1;
        }

        int worldX() {
            return Fixed.whole(x);
        }

        int worldZ() {
            return Fixed.whole(z);
        }

        /** Pose la hauteur, et celle du dessin avec. */
        void height(int y) {
            accY = y;
            heightWord = (short) (y >> 7);
        }

        /** Le vol s'arrete, l'animation d'impact commence. */
        void pop() {
            anim = 0;
            popping = true;
        }

        /** Un rebond coute la moitie de l'elan a ce qui pese. */
        private void halveSpeed() {
            velX >>= 1;
            velZ >>= 1;
        }
    }

    final LevelSim lvl;
    final Database glf;
    final Move move;
    final SinCos sinCos;
    final List<Shot> pool = new ArrayList<>();
    private final Blast blast;

    /** Les monstres et le joueur, poses par le jeu. */
    Aliens targets;
    PlayerSim player;
    /** Le second d'une partie a deux, ou null. */
    PlayerSim second;
    ObjectRuntime objects;

    /**
     * Monstres et choses cassables, dans l'ordre du niveau : c'est la premiere entite rencontree
     * dans cet ordre qui prend le coup.
     */
    final List<Object> inOrder = new ArrayList<>();

    /** File de bruitages, ou null si muet. */
    public SfxQueue sfx;
    /** Un projectile lumineux eclaire la piece ; null = aucune lumiere. */
    public DynLight dynLight;
    public Los los;
    public Nav nav;

    /** Les images ecoulees depuis la precedente. */
    public int tempFrames = 1;

    /** Le point de chaque emplacement dans la table du niveau : c'est l'identifiant de ses sons. */
    private final int[] points = new int[POOL];

    /** Le rang du joueur dans la table : il y est touche a son tour, entre monstres et choses. */
    private final int playerRank;

    /** La hauteur que vise un plomb qui rate : voir {@link Gunfire}. */
    final int missHeight;

    /** Le tir voulait bouger cette image. Immobile, il touche a n'importe quelle hauteur. */
    boolean moving;

    public Shots(LevelSim lvl, Database glf, SinCos sinCos, Level data) {
        this.lvl = lvl;
        this.glf = glf;
        this.sinCos = sinCos;
        this.move = new Move(lvl);
        this.blast = new Blast(this);
        this.playerRank = data.playerEntity();
        this.missHeight = data.missHeight();
        for (int i = 0; i < POOL; i++) {
            pool.add(new Shot());
            int slot = i < PLR_POOL ? data.playerShotEntity() + i
                    : data.alienShotEntity() + (i - PLR_POOL);
            points[i] = slot >= 0 && slot < data.entities().size()
                    ? data.entities().get(slot).point() : i;
        }
    }

    public List<Shot> shots() {
        return pool;
    }

    /**
     * L'emplacement de tir que designe un rang de la table d'entites du niveau, ou -1 : le jeu
     * range les tirs avec le reste, et les trie avec le reste au dessin.
     */
    public static int poolSlot(Level lvl, int rang) {
        int plr = lvl.playerShotEntity();
        if (plr >= 0 && rang >= plr && rang < plr + PLR_POOL) {
            return rang - plr;
        }
        int ali = lvl.alienShotEntity();
        if (ali >= 0 && rang >= ali && rang < ali + ALIEN_POOL) {
            return PLR_POOL + (rang - ali);
        }
        return -1;
    }

    /**
     * Pour les verifications qui rejouent une explosion seule : les reglages de collision que le
     * dernier projectile en vol laisse aux flammes.
     */
    void bulletMoveDefaults() {
        move.wallFlags = 1024;
        move.stepUp = 0;
        move.stepDown = 16777216;
        move.thingHeight = RADIUS;
    }

    /** Branche les choses : ordinateurs et ventilateurs se cassent, et ouvrent des sorties. */
    public void setObjects(ObjectRuntime o) {
        this.objects = o;
        rebuildOrder();
    }

    /** Branche les monstres. */
    public void setTargets(Aliens a) {
        this.targets = a;
        rebuildOrder();
    }

    /** Branche le joueur : c'est la cible des tirs de monstre. */
    public void setPlayer(PlayerSim p) {
        this.player = p;
    }

    void setPlayers(PlayerSim first, PlayerSim second) {
        this.player = first;
        this.second = second;
    }

    private void rebuildOrder() {
        inOrder.clear();
        if (targets != null) {
            inOrder.addAll(targets.aliens());
        }
        if (objects != null) {
            inOrder.addAll(objects.destructibles());
        }
        inOrder.sort(Comparator.comparingInt(Shots::rankOf));
    }

    private static int rankOf(Object o) {
        return o instanceof Aliens.Alien a ? a.index : ((ObjectRuntime.Thing) o).rank;
    }

    /** Combien de tirs de monstre sont en vol. */
    public int alienShotsActive() {
        int n = 0;
        for (int i = PLR_POOL; i < POOL; i++) {
            if (pool.get(i).active) {
                n++;
            }
        }
        return n;
    }

    Database.BulletDef bullet(int type) {
        return glf == null ? null : glf.bullet(type);
    }

    /** Le premier emplacement libre du joueur, ou null. */
    Shot free() {
        return free(0, PLR_POOL);
    }

    private Shot free(int from, int to) {
        for (int i = from; i < to; i++) {
            if (!pool.get(i).active) {
                return pool.get(i);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ les rayons

    /** Les reglages de collision d'un projectile : il n'a pas de largeur et s'arrete au mur. */
    void setupBulletMove() {
        noWidth();
        inFlight();
    }

    private void inFlight() {
        move.exitFirst = true;
        move.wallBounce = false;
        move.wallFlags = 0b0000010000000000;
        move.stepUp = 0;
        move.stepDown = 0x1000000;
        move.thingHeight = RADIUS;
    }

    private void noWidth() {
        move.extLen = 0;
        move.awayFromWall = 0xFF;
    }

    /** Prepare un tir instantane : un premier pas, que {@link #castRay} repete jusqu'au mur. */
    void aimRay(int x, int y, int z, int nextX, int nextY, int nextZ, int zone, boolean upper) {
        move.oldx = x;
        move.oldz = z;
        move.oldy = y;
        move.newx = nextX;
        move.newz = nextZ;
        move.newy = nextY;
        move.zone = zone;
        move.stoodInTop = upper;
        setupBulletMove();
        move.thingHeight = 0;
    }

    /** Fait avancer le rayon du meme pas jusqu'au premier mur. */
    void castRay() {
        move.moveObject();
        for (int step = 0; !move.hitwall && step < 64; step++) {
            advanceRay();
            move.moveObject();
        }
    }

    void advanceRay() {
        int dx = move.newx - move.oldx;
        int dy = move.newy - move.oldy;
        int dz = move.newz - move.oldz;
        move.oldx = (short) (move.oldx + dx);
        move.newx = (short) (move.newx + dx);
        move.oldz = (short) (move.oldz + dz);
        move.newz = (short) (move.newz + dz);
        move.oldy += dy;
        move.newy += dy;
    }

    /** La marque d'un tir instantane : un projectile qui nait en pleine animation d'impact. */
    static void mark(Shot s, int type, int x, int z, int y, int zone) {
        s.active = true;
        s.x = Fixed.withWhole(s.x, x);
        s.z = Fixed.withWhole(s.z, z);
        s.pop();
        s.gravity = 0;
        s.type = type;
        s.zone = zone;
        s.height(y);
    }

    /**
     * Un monstre a tire sur le joueur et l'a rate : le rayon part de travers et marque le mur.
     *
     * @return faux s'il ne reste pas d'emplacement pour la marque
     */
    public boolean shootPlayer1(Aliens.Alien a, PlayerSim p) {
        int targetX = Fixed.whole(p.snapXOff);
        int targetZ = Fixed.whole(p.snapZOff);
        int dx = (short) (targetX - a.x);
        int dz = (short) (targetZ - a.z);
        int spread = nav == null ? 0 : (short) nav.rand() >> 4;
        int y = (short) (p.snapYOff + 15 * 128 >> 7);
        y = (short) (y + (spread * y >> 16));
        aimRay(a.x, (short) a.height << 7, a.z,
                (short) (targetX - (spread * dz >> 16)), y << 7,
                (short) (targetZ + (spread * dx >> 16)), a.zone, a.upperZone);
        castRay();
        Shot s = free();
        if (s == null) {
            return false;
        }
        mark(s, 0, move.newx, move.newz, move.wallhitheight, move.zone);
        s.upperZone = move.stoodInTop;
        return true;
    }

    // ------------------------------------------------------------------ les tirs des monstres

    /**
     * Un monstre lance un projectile la ou le joueur sera : sa vitesse, multipliee par la duree du
     * vol. {@code offMult} decale le depart sur le cote (les gros monstres tirent d'une epaule), et
     * la vitesse verticale amene le tir a la tete du joueur.
     */
    public void fireAtPlayer(Aliens.Alien a, PlayerSim p, int bulletType, int shotSpeed,
                             int shotShift, int yOff, int offMult) {
        Shot s = free(PLR_POOL, POOL);
        Database.BulletDef b = bullet(bulletType);
        if (s == null || b == null) {
            return;
        }
        if (sfx != null) {
            sfx.id = a.point;
            sfx.notIfPlaying = false;
            sfx.again(100, a.x, a.z);                  // le monstre reprend le dernier son joue
        }
        int fromX = a.x;
        int fromZ = a.z;
        int dist = distance(fromX, fromZ, Fixed.whole(p.xOff), Fixed.whole(p.zOff));
        int futureX = (short) (Fixed.whole(p.xOff) + lead(p.xDiff, dist, shotSpeed));
        int futureZ = (short) (Fixed.whole(p.zOff) + lead(p.zDiff, dist, shotSpeed));

        int[] next = headTowards(fromX, fromZ, futureX, futureZ, shotSpeed);
        if (offMult != 0) {
            int sideX = (short) (next[0] - fromX) * offMult >> 8;
            int sideZ = (short) (next[1] - fromZ) * offMult >> 8;
            fromX = (short) (fromX + sideZ);
            fromZ = (short) (fromZ - sideX);
            next = headTowards(fromX, fromZ, futureX, futureZ, shotSpeed);
        }

        launch(s, b, bulletType);
        s.enemyFlags = FROM_ALIEN;
        s.x = Fixed.withWhole(s.x, next[0]);
        s.z = Fixed.withWhole(s.z, next[1]);
        s.velX = (short) (next[0] - fromX) << 16;
        s.velZ = (short) (next[1] - fromZ) << 16;
        s.zone = a.zone;
        s.upperZone = a.upperZone;
        s.accY = ((short) a.height << 7) + yOff;
        s.heightWord = (short) a.height;
        int head = (short) ((p.yOff + (p.height >> 1) >> 7) - 20) << 7;
        int flight = Math.max(1, dist >> shotShift);
        s.velY = (short) Fixed.div(2 * (head - s.accY), flight);
    }

    /** Ce que tout projectile prend a sa definition quand il part. */
    static void launch(Shot s, Database.BulletDef b, int type) {
        s.active = true;
        s.popping = false;
        s.anim = 0;
        s.lifetime = 0;
        s.type = type;
        s.power = b.hitDamage() & 0xFF;
        s.gravity = b.gravity();
        s.bounceHoriz = b.bounceHoriz() != 0;
        s.bounceVert = b.bounceVert() != 0;
    }

    /** L'avance a prendre sur un axe ; la vitesse du joueur compte en seiziemes. */
    private static int lead(int speed, int dist, int shotSpeed) {
        return shotSpeed == 0 ? 0 : (short) Fixed.div(speed * dist, shotSpeed) >> 4;
    }

    private static int distance(int x0, int z0, int x1, int z1) {
        int dx = (short) (x1 - x0);
        int dz = (short) (z1 - z0);
        int square = dx * dx + dz * dz;
        return square == 0 ? 0 : Fixed.sqrt(square, 2);
    }

    /** Avance de {@code speed} vers un point, sans le depasser. */
    private static int[] headTowards(int x, int z, int toX, int toZ, int speed) {
        int dist = distance(x, z, toX, toZ);
        if (dist == 0) {
            return new int[] {toX, toZ};
        }
        int step = Math.min((short) speed, dist);
        return new int[] {
            (short) (x + Fixed.div((short) (toX - x) * step, dist)),
            (short) (z + Fixed.div((short) (toZ - z) * step, dist)),
        };
    }

    // ------------------------------------------------------------------ le vol

    /** Une image pour tous les tirs. */
    public void update() {
        for (Shot s : pool) {
            if (s.active) {
                step(s);
            }
        }
    }

    private void step(Shot s) {
        Database.BulletDef b = bullet(s.type);
        if (b == null || s.zone < 0 || s.zone >= lvl.zones.length) {
            s.active = false;
        } else if (s.popping) {
            stepImpact(s, b);
        } else {
            stepFlight(s, b);
        }
    }

    /** Une image de l'animation d'impact, au bout de laquelle l'emplacement est rendu. */
    private void stepImpact(Shot s, Database.BulletDef b) {
        drawStep(s, b.popData(), s.anim, b.impactGraphicType());
        if (s.anim + 1 > b.popFrames()) {
            s.active = false;
            s.popping = false;
            s.anim = 0;
            return;
        }
        s.anim = s.anim + 1 & 0xFF;
        glow(s, s.worldX(), s.worldZ(), s.zone, s.heightWord << 7);
    }

    private void stepFlight(Shot s, Database.BulletDef b) {
        boolean expired = false;
        if (s.lifetime >= 0 && b.lifetime() >= 0) {
            if (s.lifetime <= b.lifetime()) {
                s.lifetime = (short) (s.lifetime + tempFrames);
            } else {
                expired = true;
            }
        }

        // En vol, le jeu double le pas d'animation avant d'avancer : 0, 1, 3, 7...
        drawStep(s, b.animData(), s.anim, b.graphicType());
        int nextStep = s.anim * 2 + 1;
        s.anim = nextStep > b.animFrames() ? 0 : nextStep & 0xFF;

        // S'il eclate au sol, il finit son pas avec la largeur et le secteur de sa derniere flamme.
        noWidth();
        move.zone = s.zone;
        hitRoofOrFloor(s, b);

        int fromX = s.x;
        int fromZ = s.z;
        int fromY = s.accY;
        int fall = s.velY * tempFrames;
        if (b.gravity() != 0) {
            int pull = b.gravity() * tempFrames;
            fall += pull;
            s.velY = (short) Math.min(s.velY + pull, MAX_FALL);
        }
        s.height(s.accY + fall);
        int toX = fromX + s.velX * tempFrames;
        int toZ = fromZ + s.velZ * tempFrames;

        move.oldx = Fixed.whole(fromX);
        move.oldz = Fixed.whole(fromZ);
        move.newx = Fixed.whole(toX);
        move.newz = Fixed.whole(toZ);
        move.oldy = fromY;
        move.newy = s.accY - RADIUS / 2;
        move.stoodInTop = s.upperZone;
        inFlight();
        move.wallBounce = b.bounceHoriz() != 0;
        move.exitFirst = !move.wallBounce;
        move.hitwall = false;
        moving = move.oldx != move.newx || move.oldz != move.newz;
        if (moving) {
            if (move.oldx == move.newx) {
                move.wallLength = 1;
            }
            move.moveObject();
            glow(s, move.newx, move.newz, move.zone, move.newy);
            toX = Fixed.withWhole(toX, move.newx);
            toZ = Fixed.withWhole(toZ, move.newz);
        }
        s.upperZone = move.stoodInTop;

        boolean stopped = expired;
        if (move.hitwall) {
            if (move.wallBounce) {
                bounceOffWall(s, b);
            } else {
                s.height(move.wallhitheight);
                stopped = true;
            }
        }
        if (stopped) {
            s.pop();
            impact(s, b, move.newx, move.newz);
            // Son explosion a pu semer des flammes : le tir finit ou la derniere est tombee.
            toX = Fixed.withWhole(toX, move.newx);
            toZ = Fixed.withWhole(toZ, move.newz);
        }
        s.zone = move.zone;
        s.x = toX;
        s.z = toZ;
        // Meme arrete par un mur, le tir touche encore ce qu'il a traverse dans l'image.
        if (s.enemyFlags != 0) {
            hitEnemies(s, move.oldx, move.oldz);
        }
    }

    /** Le plafond et le sol : on y rebondit, ou l'on y eclate. */
    private void hitRoofOrFloor(Shot s, Database.BulletDef b) {
        LevelSim.Zone z = lvl.zones[s.zone];
        int roof = s.upperZone ? z.upperRoofH : z.roofH;
        int floor = s.upperZone ? z.upperFloorH : z.floorH;
        boolean heavy = b.gravity() != 0;
        if (roof - s.accY >= RADIUS) {
            if (s.bounceVert) {
                s.velY = (short) -s.velY;
                s.accY = roof + RADIUS;
                if (heavy) {
                    s.halveSpeed();
                }
            } else {
                s.pop();
                impact(s, b, s.worldX(), s.worldZ());
            }
        }
        if (floor - s.accY <= RADIUS) {
            if (b.bounceVert() == 0) {
                s.pop();
                impact(s, b, s.worldX(), s.worldZ());
            } else if (s.velY >= 0) {
                s.velY = -(s.velY >> 1);
                s.accY = floor - RADIUS;
                if (heavy) {
                    s.halveSpeed();
                }
            }
        }
    }

    /** Reflechit la vitesse sur le mur touche ; le jeu ne calcule que sur sa partie entiere. */
    private void bounceOffWall(Shot s, Database.BulletDef b) {
        int alongX = Fixed.whole(s.velX);
        int alongZ = Fixed.whole(s.velZ);
        int across = Fixed.div(alongZ * (short) move.wallXSize - alongX * (short) move.wallZSize,
                (short) move.wallLength);
        int kickX = Fixed.div((short) (2 * move.wallZSize) * (short) across, (short) move.wallLength);
        int kickZ = Fixed.div((short) (2 * move.wallXSize) * (short) across, (short) move.wallLength);
        s.velX = Fixed.withWhole(s.velX, alongX + kickX);
        s.velZ = Fixed.withWhole(s.velZ, alongZ - kickZ);
        if (b.gravity() != 0) {
            s.halveSpeed();
        }
    }

    private void glow(Shot s, int x, int z, int zone, int y) {
        if (dynLight != null && s.brightness != 0) {
            dynLight.brighten(-(s.brightness & 0xFF), x, z, zone, y);
        }
    }

    /** Pose ce que le dessin montre d'un pas d'animation : sprite, halo ou sprite additif. */
    private static void drawStep(Shot s, List<Database.AnimStep> data, int index, int graphicType) {
        if (data == null || index < 0 || index >= data.size()) {
            return;
        }
        Database.AnimStep st = data.get(index);
        s.glareSize = graphicType == 1 ? -(byte) st.gfx() : 0;
        s.additive = graphicType > 1;
        s.size = st.word2();
        s.frame = st.frame();
        if (graphicType != 1) {
            s.sheet = st.gfx();
        }
        s.brightness = st.next();
    }

    // ------------------------------------------------------------------ ce qu'un tir touche

    /** Cherche, dans l'ordre du niveau, la premiere entite que le tir a traversee dans l'image. */
    private void hitEnemies(Shot s, int fromX, int fromZ) {
        boolean playerDone = false;
        for (Object target : inOrder) {
            if (!playerDone && rankOf(target) > playerRank) {
                playerDone = true;
                if (hitPlayers(s, fromX, fromZ)) {
                    return;
                }
            }
            boolean hit = target instanceof Aliens.Alien a ? hitAlien(s, a, fromX, fromZ)
                    : hitThing(s, (ObjectRuntime.Thing) target, fromX, fromZ);
            if (hit) {
                return;
            }
        }
        if (!playerDone) {
            hitPlayers(s, fromX, fromZ);
        }
    }

    private boolean hitPlayers(Shot s, int fromX, int fromZ) {
        return hitPlayer(s, player, HITS_PLAYER1, fromX, fromZ)
                || hitPlayer(s, second, HITS_PLAYER2, fromX, fromZ);
    }

    private boolean hitAlien(Shot s, Aliens.Alien a, int fromX, int fromZ) {
        if ((s.enemyFlags & HITS_ALIENS) == 0 || !a.alive || a.zone < 0
                || a.upperZone != s.upperZone || a.hitPoints == 0
                || !crosses(s, fromX, fromZ, a.x, a.z, (short) a.height, WIDE)) {
            return false;
        }
        targets.hit(a, s.power);
        a.impactX = Fixed.whole(s.velX);
        a.impactZ = Fixed.whole(s.velZ);
        explode(s);
        return true;
    }

    private boolean hitThing(Shot s, ObjectRuntime.Thing t, int fromX, int fromZ) {
        if ((s.enemyFlags & HITS_THINGS) == 0 || t.zone < 0 || t.hitPoints == 0
                || !sameStorey(t, s.upperZone)
                || !crosses(s, fromX, fromZ, t.entity.x(), t.entity.z(), (short) t.height, WIDE)) {
            return false;
        }
        damage(t, s.power);
        t.impactX = Fixed.whole(s.velX);
        t.impactZ = Fixed.whole(s.velZ);
        explode(s);
        return true;
    }

    private boolean hitPlayer(Shot s, PlayerSim player, int flag, int fromX, int fromZ) {
        if (player == null || (s.enemyFlags & flag) == 0 || !player.alive()
                || player.zone < 0 || player.stoodInTop != s.upperZone
                || !crosses(s, fromX, fromZ, Fixed.whole(player.snapXOff),
                        Fixed.whole(player.snapZOff), player.middle(), NARROW)) {
            return false;
        }
        player.damageTaken = player.damageTaken + s.power & 0xFF;
        player.impactX = Fixed.whole(s.velX);
        player.impactZ = Fixed.whole(s.velZ);
        explode(s);
        return true;
    }

    private void explode(Shot s) {
        s.pop();
        impact(s, bullet(s.type), move.newx, move.newz);
    }

    /** Une chose porte son etage sur un octet : ni 0 ni 255, elle n'est d'aucun des deux. */
    static boolean sameStorey(ObjectRuntime.Thing t, boolean upper) {
        return (t.entity.upperZone() & 0xFF) == (upper ? 0xFF : 0);
    }

    /** Les degats s'accumulent sur un octet, et debordent. */
    static void damage(ObjectRuntime.Thing t, int power) {
        t.damageTaken = t.damageTaken + power & 0xFF;
    }

    private boolean crosses(Shot s, int fromX, int fromZ, int x, int z, int height, int width) {
        return crosses(fromX, fromZ, s.worldX(), s.worldZ(), s.heightWord, x, z, height, width);
    }

    /**
     * Un segment passe-t-il sur une entite ? Il faut etre a sa hauteur, a moins de {@code width} de
     * la droite, et que l'entite soit a portee des deux bouts.
     */
    boolean crosses(int x0, int z0, int x1, int z1, int height,
                    int x, int z, int entityHeight, int width) {
        if (moving && Math.abs((short) (entityHeight - height)) > HIT_HEIGHT) {
            return false;
        }
        int dx = (short) (x1 - x0);
        int dz = (short) (z1 - z0);
        int square = dx * dx + dz * dz;
        int length = square == 0 ? 1 : Fixed.sqrt(square, 3);
        int reach = (short) (length + 80);
        int fromX = (short) (x - x0);
        int fromZ = (short) (z - z0);
        int toX = (short) (x - x1);
        int toZ = (short) (z - z1);
        int away = (short) Fixed.div(Math.abs(fromX * dz - fromZ * dx), length);
        return away <= width
                && fromX * fromX + fromZ * fromZ <= reach * reach
                && toX * toX + toZ * toZ <= reach * reach;
    }

    /** La premiere entite que traverse le dernier pas d'un rayon, dans l'ordre du niveau, ou null. */
    Object firstCrossed(Move ray, int fromZone, boolean upper) {
        int height = (short) (ray.newy >> 7);
        for (Object target : inOrder) {
            boolean open;
            int zone;
            int y;
            if (target instanceof Aliens.Alien a) {
                open = a.alive && a.upperZone == upper && a.hitPoints != 0;
                zone = a.zone;
                y = a.height;
            } else {
                ObjectRuntime.Thing t = (ObjectRuntime.Thing) target;
                open = t.zone >= 0 && t.hitPoints != 0 && sameStorey(t, upper);
                zone = t.zone;
                y = t.height;
            }
            if (open && (zone == fromZone || zone == ray.zone)
                    && crosses(ray.oldx, ray.oldz, ray.newx, ray.newz, height,
                            xOf(target), zOf(target), (short) y, WIDE)) {
                return target;
            }
        }
        return null;
    }

    static int xOf(Object o) {
        return o instanceof Aliens.Alien a ? a.x : ((ObjectRuntime.Thing) o).entity.x();
    }

    static int zOf(Object o) {
        return o instanceof Aliens.Alien a ? a.z : ((ObjectRuntime.Thing) o).entity.z();
    }

    /**
     * Le bruit de l'impact, puis le souffle, parti de ({@code x}, {@code z}), si la balle explose. Au
     * sol et au plafond, 1996 le faisait partir de la derniere chose deplacee ou dessinee.
     */
    private void impact(Shot s, Database.BulletDef b, int x, int z) {
        if (b == null) {
            return;
        }
        if (sfx != null) {
            sfx.id = points[pool.indexOf(s)];
            sfx.at(b.impactSfx() - 1, 200, s.worldX(), s.worldZ());
        }
        if (b.explosiveForce() != 0) {
            blast.explode(b.explosiveForce(), x, z, s.worldX(), s.worldZ(), s.heightWord,
                    s.zone, s.upperZone, s.type);
        }
    }

    /** Une explosion : voir {@link Blast}. */
    public void computeBlast(int force, int x, int z, int height, int zone, boolean upper,
                             int bulletType) {
        blast.explode(force, x, z, x, z, height, zone, upper, bulletType);
    }

    // ------------------------------------------------------------------ les morceaux

    /**
     * La gerbe de morceaux d'un monstre qui meurt : chacun part au hasard, avec la moitie de l'elan
     * du coup mortel. Leur fraction de position et leur pas d'animation restent ceux du tir
     * precedent dans l'emplacement.
     */
    public void explodeIntoBits(int splatType, int count, int x, int z, int height, int zone,
                                boolean upper, int impactX, int impactZ) {
        if (nav == null) {
            return;
        }
        int left = Math.min(count, 7) + 1;
        for (int k = PLR_POOL; k < POOL && left > 0; k++) {
            Shot s = pool.get(k);
            if (s.active) {
                continue;
            }
            left--;
            s.power = 0;
            s.x = Fixed.withWhole(s.x, x);
            s.z = Fixed.withWhole(s.z, z);
            strayWrite(k + 2);
            int angle = nav.rand() & SinCos.MASK;
            int sin = sinCos.value(angle);
            int cos = sinCos.value(angle + SinCos.COSINE_OFFSET);
            int speed = (nav.rand() & 3) + 1;
            s.velZ = Fixed.withWhole(s.velZ, Fixed.whole(cos << speed) + ((short) impactZ >> 1));
            s.velX = Fixed.withWhole(s.velX, Fixed.whole(sin << speed) + ((short) impactX >> 1));
            s.velY = -((nav.rand() & 1023) + 2 * 128);
            s.enemyFlags = 0;
            s.zone = zone;
            s.active = zone >= 0;
            s.heightWord = (short) height;
            s.accY = (short) (height + 6) << 7;
            s.type = splatType & 0xFF;
            s.bounceHoriz = false;
            s.bounceVert = false;
            s.lifetime = 0;
            s.popping = false;
            s.upperZone = upper;
        }
    }

    /**
     * Une faute du jeu d'origine : en voulant noter le type du morceau, il ecrase l'abscisse du
     * projectile situe deux rangs plus loin, qui se retrouve entre 512 et 767.
     */
    private void strayWrite(int slot) {
        if (slot < POOL) {
            Shot s = pool.get(slot);
            s.x = s.x & 0x00FFFFFF | 2 << 24;
        }
    }
}
