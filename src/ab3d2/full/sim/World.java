package ab3d2.full.sim;

import ab3d2.full.Data;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;

/**
 * Un niveau en train d'etre joue : toutes les pieces de la simulation, avancees ensemble.
 *
 * <p>Ce qui fait le jeu, c'est l'ORDRE des appels de {@link #frame} : les monstres jouent apres les
 * tirs, donc reagissent a un tir dans la meme image ; les portes et les ascenseurs bougent en
 * dernier, et emportent alors le joueur. Une image vaut un cinquantieme de seconde.
 *
 * <p>Rien ici ne dessine ni ne fait de bruit : les sons et les textes attendent dans deux files.
 */
public final class World {

    private static final int CRY_ID = 0xFFFA;
    private static final int CRY = 19;

    /** La dematerialisation dure neuf images. */
    private static final int TELEPORT_FRAMES = 9;

    /** Combien d'armes le jeu compte ; le joueur a toujours la premiere. */
    private static final int GUNS = 10;

    /** Ce que le joueur demande pendant une image. */
    public static final class Input {

        public boolean forward, backward, stepLeft, stepRight;
        /** Tourner au clavier : la rotation prend de l'elan. */
        public boolean turnLeft, turnRight;
        public boolean run, jump;
        /** Changer de posture, ou regarder devant soi : le front montant seulement. */
        public boolean duck;
        public boolean lookAhead;
        public boolean lookUp, lookDown;
        public boolean fire;
        /** Actionner ce qui est a portee. */
        public boolean action;
        /** La souris : tourner, en unites de la table de sinus, et lever les yeux, en lignes. */
        public int turn;
        public int look;
        /** La souris vise : l'option NO AUTO AIM prend effet. */
        public boolean noAutoAim;
        /** Pour {@link FreeAim} seulement : la pente du regard, en centiemes. */
        public int aim;

        public void copyFrom(Input in) {
            forward = in.forward;
            backward = in.backward;
            stepLeft = in.stepLeft;
            stepRight = in.stepRight;
            turnLeft = in.turnLeft;
            turnRight = in.turnRight;
            run = in.run;
            jump = in.jump;
            duck = in.duck;
            lookAhead = in.lookAhead;
            lookUp = in.lookUp;
            lookDown = in.lookDown;
            fire = in.fire;
            action = in.action;
            turn = in.turn;
            look = in.look;
            noAutoAim = in.noAutoAim;
            aim = in.aim;
        }
    }

    public final Level level;
    public final Database glf;
    public final LevelSim lvl;
    public final Nav nav;
    public final Los los;
    public final PlayerSim player;
    public final Shots shots;
    public final Aliens aliens;
    public final ObjectRuntime objects;
    public final Anims anims;
    public final SfxQueue sfx = new SfxQueue();
    public final Messages messages = new Messages();

    /** Le tir du joueur : la visee du jeu, ou {@link FreeAim} pour une vue libre. */
    public Gunfire gunfire;

    /** L'eclairage, ou null : rien ne clignote alors, et aucune source mobile n'eclaire. */
    public ZoneLight light;

    /** Le rang de l'arme en main, et l'objet du monde qui la montre. */
    public int gun;
    public final Weapon weapon = new Weapon();

    /** Le numero de l'image courante. */
    public int frame;

    /**
     * L'avancement de la dematerialisation. La zone de sortie y ajoute deux par image, un
     * teleporteur le pose a huit, et l'affichage en retire un par image : ressortir de la zone a
     * temps rematerialise donc le joueur.
     */
    public int teleportFrame;

    /** Le niveau est fini, par la sortie ou par la mort : {@link Campaign#endLevel()} tranche. */
    public boolean finished;

    private boolean previousAction;

    /** Monte un niveau, pret a etre joue. */
    public static World of(char letter) {
        return new World(Data.level(letter), Data.database());
    }

    public World(Level level, Database glf) {
        this.level = level;
        this.glf = glf;
        this.lvl = LevelSim.of(level);
        this.nav = new Nav(level);
        this.los = new Los(lvl, level);
        this.player = new PlayerSim(lvl, level, Data.sinCos());
        this.anims = new Anims(lvl, level);
        this.objects = new ObjectRuntime(lvl, level, glf);
        this.shots = new Shots(lvl, glf, Data.sinCos(), level);
        this.gunfire = new Gunfire(shots);
        this.aliens = new Aliens(lvl, level, glf, Data.sinCos(), nav, los);

        objects.inventory.defaultGame(glf);
        objects.sfx = sfx;
        objects.messages = messages;

        for (Database.FloorType f : glf.floors()) {
            player.floorDamage[f.index()] = f.damage();
            player.floorSfx[f.index()] = f.sfx();
        }
        player.sfx = sfx;
        player.inventory = objects.inventory;
        player.collide = new Collide(glf, objects);
        player.collide.setAliens(aliens);

        shots.los = los;
        shots.nav = nav;
        shots.sfx = sfx;
        shots.setTargets(aliens);
        shots.setObjects(objects);
        shots.setPlayer(player);

        aliens.shots = shots;
        aliens.sfx = sfx;
        aliens.messages = messages;
        aliens.setFire(shots::fireAtPlayer);

        anims.sfx = sfx;
        anims.nav = nav;
        anims.ambientSfx = glf.ambientSfx().stream().mapToInt(Integer::intValue).toArray();
        anims.run();                                   // pose les toits et les sols de depart
    }

    /** Une image de jeu. */
    public void frame(Input in) {
        frame++;
        boolean tap = in.action && !previousAction;
        previousAction = in.action;

        movePlayer(in);
        if (light != null) {
            // Avant les monstres et les tirs, qui ajoutent leurs lueurs par-dessus.
            light.frame(player.zone);
        }
        player.floorDamage();
        if (player.applyDamage(objects.inventory, nav) != 0) {
            sfx.id = CRY_ID;
            sfx.notIfPlaying = false;
            sfx.here(CRY, 60, 0, 0);
        }

        player.noiseVol = 0;
        anims.playerZone = player.zone;
        anims.playerSpaceTap = tap;
        anims.tempFrames = 1;
        anims.ambience();                              // tire au hasard avant les tirs et les monstres

        shoot(in);
        int locks = objects.run(player, tap);
        shots.update();
        aliens.tempFrames = 1;
        aliens.run(player);
        locks |= aliens.doorLocks();

        // Un seul mot long porte les serrures : les portes en moitie haute, les ascenseurs en basse.
        anims.doorLocks = locks >>> 16;
        anims.liftLocks = locks & 0xFFFF;
        anims.doorsAndLifts();
        player.floorSpd = anims.playerFloorSpd;
        if (light != null) {
            light.tick();                              // les clignotements se voient a l'image suivante
        }

        weapon.place(player, glf, gun, health());
        weapon.animate(glf);

        // Ce qu'on voit maintenant reveille les monstres a l'image suivante.
        objects.markVisible(player.zone);
        aliens.seen = objects.seen();
        checkEnd();
    }

    private void movePlayer(Input in) {
        player.beginFrame(1);
        player.forward = in.forward;
        player.backward = in.backward;
        player.stepLeft = in.stepLeft;
        player.stepRight = in.stepRight;
        player.turnLeft = in.turnLeft;
        player.turnRight = in.turnRight;
        player.run = in.run;
        player.jump = in.jump;
        player.duckTap = in.duck;
        player.look(in.turn);
        if (in.look != 0) {
            player.lookMouse(in.look);
        }
        if (in.lookUp) {
            player.lookKey(-1);
        }
        if (in.lookDown) {
            player.lookKey(1);
        }
        if (in.lookAhead) {
            player.lookAhead();
        }
        player.keyboardControl();
        player.fall();
        player.control();
    }

    private void shoot(Input in) {
        shots.tempFrames = 1;
        gunfire.noAutoAim = in.noAutoAim;
        if (gunfire instanceof FreeAim free) {
            free.slope = in.aim / 100f;
        }
        if (gunfire.fire(player, objects.inventory, gun, in.fire)) {
            weapon.fire();
        }
    }

    private void checkEnd() {
        if (player.zone == level.exitZone()) {
            teleportFrame += 2;
            finished |= teleportFrame >= TELEPORT_FRAMES;
        }
        finished |= dead();
    }

    /**
     * Le pas de l'effet de dematerialisation, ou -1 s'il n'y en a pas. A appeler une fois par image
     * dessinee : c'est cet appel qui fait redescendre {@link #teleportFrame}.
     */
    public int shimmerStep() {
        if (player.teleported) {
            teleportFrame = TELEPORT_FRAMES - 1;
        }
        return teleportFrame == 0 ? -1 : --teleportFrame;
    }

    /** Prend une arme en main, son animation au repos. */
    public void selectGun(int number) {
        gun = number;
        weapon.step = 0;
    }

    /** Prend la suivante des armes tenues ; l'animation de l'ancienne se poursuit sur elle. */
    public void nextGun() {
        for (int i = 1; i <= GUNS; i++) {
            int next = (gun + i) % GUNS;
            if (objects.inventory.hasGun(next)) {
                gun = next;
                return;
            }
        }
    }

    public int health() {
        return objects.inventory.health();
    }

    public boolean dead() {
        return health() <= 0;
    }
}
