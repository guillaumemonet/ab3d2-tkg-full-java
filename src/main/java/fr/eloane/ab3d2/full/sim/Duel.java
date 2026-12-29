package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.level.Level;

/**
 * Une partie a deux : chaque programme joue les DEUX joueurs, et n'echange que ce qu'ils demandent.
 *
 * <p>Une image se fait en trois temps. {@link #tick} avance le joueur d'ici d'autant de cinquantiemes
 * de seconde qu'il s'en est ecoule ; {@link #words} dit a l'autre programme ou il en est ; les mots
 * de l'autre arrives, {@link #frame} joue l'image, la meme des deux cotes. Le premier joueur donne le
 * temps ecoule et le hasard.
 *
 * <p>Les regles sont celles de 1996 : pas de monstres, les portes ouvertes, toutes les armes, des munitions tirees
 * au hasard. Une mort n'arrete pas la partie : c'est Echap, d'un cote ou de l'autre.
 */
public final class Duel {

    /** Combien de mots s'echangent a chaque image. */
    public static final int WORDS = 10;

    private static final int START_HEALTH = 200;
    private static final int JETPACK = 1;
    private static final int MOST_FRAMES = 15;
    private static final int ON = 0xFF;

    /** Combien de messages salue une victoire. */
    private static final int VICTORIES = 9;
    private static final int BITS = 7;

    public final World world;
    public final Fighter first;
    public final Fighter second;
    /** Le joueur d'ici, et l'autre. */
    public final Fighter mine;
    public final Fighter his;

    /** Les cinquantiemes de seconde ecoules depuis la derniere image. */
    private int frames;
    private boolean saluted;

    private boolean pauseKey;
    private boolean quitKey;
    private boolean paused;
    private boolean over;

    /**
     * @param second vrai si le joueur d'ici est le second
     * @param seed   le hasard de depart, que donne le premier joueur
     */
    public Duel(Level level, Database glf, boolean second, int seed) {
        world = new World(level, glf, second);
        mine = new Fighter(world.player, world.objects.inventory, second);
        his = new Fighter(PlayerSim.of(world.lvl, level, Data.sinCos(), !second), new Inventory(), !second);
        first = second ? his : mine;
        this.second = second ? mine : his;

        world.rival = his;
        mine.gunfire = new Gunfire(world.shots, his.body, second);
        his.gunfire = new Gunfire(world.shots, mine.body, !second);
        world.gunfire = mine.gunfire;
        world.arm(his.body, his.inventory);
        world.shots.setPlayers(first.body, this.second.body);
        world.objects.messages = null;                 // le jeu ne nomme ce qu'on ramasse qu'en solo
        for (Fighter f : new Fighter[] {first, this.second}) {
            f.body.collide.passThrough(f.second ? level.playerEntity() + 1 : level.playerEntity(), level,
                    world.shots);
        }
        world.nav.seed(seed);
        equip(glf);
    }

    /** Toutes les armes, le jetpack sans carburant, et les memes munitions au hasard. */
    private void equip(Database glf) {
        int bullets = Inventory.NUM_CONSUMABLES - Inventory.AMMO_START;
        for (Fighter f : new Fighter[] {first, second}) {
            f.inventory.clear();
            f.inventory.consumables[Inventory.HEALTH] = START_HEALTH;
            f.inventory.items[JETPACK] = ON;
            java.util.Arrays.fill(f.inventory.items, Inventory.WEAPON_START, Inventory.NUM_ITEMS, ON);
        }
        for (int i = 0; i < bullets; i++) {
            int ammo = (world.nav.rand() & 63) + 5;
            first.inventory.setAmmo(i, ammo);
            second.inventory.setAmmo(i, ammo);
        }
    }

    // ------------------------------------------------------------------ avant l'echange

    /** Un cinquantieme de seconde des commandes du joueur d'ici. */
    public void tick(World.Input in) {
        frames++;
        boolean tap = world.freshAction(in);
        if (!mine.alive()) {
            mine.fire = false;
            mine.body.deadControl();
            return;
        }
        mine.tap |= tap;
        mine.fire = in.fire;
        world.command(in);
    }

    /** La touche de pause est tenue. */
    public void pauseKey(boolean held) {
        pauseKey = held;
    }

    /** Le joueur d'ici veut quitter la partie. */
    public void quit() {
        quitKey = true;
    }

    /** Ce que l'autre programme doit savoir de cette image ; rien ne bouge ensuite avant {@link #frame}. */
    public int[] words() {
        salute();
        frames = Math.min(frames, MOST_FRAMES);
        mine.gun = world.gun;
        paused |= pauseKey;
        over |= quitKey;
        PlayerSim p = mine.body;
        int time = mine.second ? 0 : frames;
        int luck = mine.second ? 0 : world.nav.state();
        return new int[] {
            p.aimSpeed,
            p.snapXOff,
            p.snapZOff,
            p.snapYOff,
            p.height,
            p.angPos << 16 | p.bobble & 0xFFFF,
            time << 16 | octet(mine.tap) << 8,
            luck << 16 | octet(p.low()) << 8 | mine.gun,
            octet(mine.fire) << 24 | octet(quitKey) << 16 | octet(pauseKey),
            mine.inventory.health() & 0xFFFF,
        };
    }

    private static int octet(boolean on) {
        return on ? ON : 0;
    }

    /** L'autre vient de mourir : il eclate, et le jeu se moque de lui. */
    private void salute() {
        if (saluted || his.alive()) {
            return;
        }
        saluted = true;
        world.messages.push(Data.screenText("victoire", world.nav.rand() % VICTORIES));
        PlayerSim p = his.body;
        world.shots.explodeIntoBits(look(his).splatType() & 0xFF, BITS, whole(p.xOff), whole(p.zOff),
                p.middle(), p.zone, p.stoodInTop, p.impactX, p.impactZ);
    }

    private static int whole(int fixed) {
        return fixed >> 16;
    }

    /** L'apparence d'un joueur : le jeu les range parmi les monstres. */
    public Database.AlienDef look(Fighter f) {
        return world.glf.alien(f.second ? world.glf.player2Graphic() : world.glf.player1Graphic());
    }

    // ------------------------------------------------------------------ apres l'echange

    /** Joue l'image, les mots de l'autre arrives. */
    public void frame(int[] words) {
        move(words);
        act();
    }

    /** Les deux joueurs a leur nouvelle place. */
    public void move(int[] words) {
        PlayerSim p = his.body;
        p.aimSpeed = words[0];
        p.snapXOff = words[1];
        p.snapZOff = words[2];
        p.snapYOff = words[3];
        p.height = words[4];
        p.angPos = words[5] >>> 16;
        p.bobble = words[5] & 0xFFFF;
        p.ducked = (words[7] >> 8 & 0xFF) != 0;
        his.tap = (words[6] >> 8 & 0xFF) != 0;
        his.gun = words[7] & 0xFF;
        his.fire = words[8] >>> 24 != 0;
        his.inventory.consumables[Inventory.HEALTH] = (short) words[9];
        over |= (words[8] >> 16 & 0xFF) != 0;
        paused |= (words[8] & 0xFF) != 0;
        if (mine.second) {
            frames = words[6] >>> 16;
            world.nav.seed(words[7] >>> 16);
        }
        for (int i = 0; i < frames; i++) {
            first.body.floorDamage();
            second.body.floorDamage();
        }
        first.body.control();
        second.body.control();
    }

    /** Le reste de l'image : les coups, les tirs, les choses, les portes. */
    public void act() {
        world.frame++;
        world.lights();
        boolean inSight = sight();
        hurt(mine);
        hurt(his);
        his.animStep = nextStep(his);
        world.fight(this, frames, inSight);
        frames = 0;
        mine.tap = false;
    }

    /** Se voient-ils ? Le jeu ne vise que ce qui est en vue. */
    private boolean sight() {
        Los los = world.los;
        PlayerSim a = first.body;
        PlayerSim b = second.body;
        los.viewerX = a.wantedX;
        los.viewerZ = a.wantedZ;
        los.viewerY = a.snapYOff >> 7;
        los.viewerZone = a.zone;
        los.viewerTop = a.stoodInTop;
        los.targetX = b.wantedX;
        los.targetZ = b.wantedZ;
        los.targetY = b.snapYOff >> 7;
        los.targetZone = b.zone;
        los.targetTop = b.stoodInTop;
        los.canItBeSeen();
        return los.canSee;
    }

    private void hurt(Fighter f) {
        if (f.body.applyDamage(f.inventory, world.nav) != 0 && f == mine) {
            world.cry();
        }
    }

    private int nextStep(Fighter f) {
        var frames = look(f).anims().get(0);
        int next = f.animStep + 1;
        return next >= frames.size() || frames.get(next).isEnd() ? 0 : next;
    }

    /** Un des deux joueurs demande la pause ; chacun la quitte de son cote, puis l'on s'attend. */
    public boolean paused() {
        return paused;
    }

    public void resume() {
        paused = false;
        frames = 0;
    }

    /** Un des deux joueurs a quitte. */
    public boolean over() {
        return over;
    }
}
