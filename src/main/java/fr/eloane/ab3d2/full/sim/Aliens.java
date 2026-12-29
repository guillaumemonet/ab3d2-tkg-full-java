package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Les MONSTRES : entites, animation et intelligence artificielle.
 *
 * <p>Chaque monstre a trois conduites prises dans sa definition : PAR DEFAUT (il patrouille), EN
 * REPONSE (il a vu le joueur) et DE SUITE (apres son attaque), chacune etant un numero de
 * routine : charger, charger en biais, tirer, approcher, attendre.
 *
 * <p><b>Navigation</b> : pas de recherche de chemin. Chaque zone porte un POINT DE CONTROLE et le
 * niveau embarque la table « prochain saut » ({@link Nav}) ; un monstre qui patrouille tire un
 * point au hasard et suit la table. Voir le joueur, c'est {@link Los}.
 *
 * <p><b>Un etat partage</b> : les bouts du deplacement en cours ({@link #newx} et les suivants)
 * et le cap ({@link #heading}) ne sont PAS remis a zero d'un monstre au suivant. Le jeu lit
 * parfois ce que le monstre precedent y a laisse, donc l'ordre des ecritures compte.
 */
public final class Aliens {

    // Ce que fait un monstre ({@link Alien#mode}).
    private static final int PROWL = 0;
    private static final int RESPOND = 1;
    private static final int FOLLOW_UP = 2;
    private static final int HURT = 4;
    /** Le bit que penser n'efface pas. */
    private static final int ALWAYS_AWAKE = 0x80;
    private static final int DYING = 5;

    // L'animation qu'il joue ({@link Alien#whichAnim}).
    private static final int ANIM_WALK = 0;
    private static final int ANIM_ATTACK = 1;
    private static final int ANIM_HURT = 2;
    private static final int ANIM_DIE = 3;
    /** Rang, dans la definition, de chacune de ces animations ; la marche occupe 0, 2, 4 et 6. */
    private static final int[] ANIM_OPTION = {0, 8, 9, 10};

    // Conduites en reponse qui tirent au lieu de charger.
    private static final int RESPONSE_GUN = 2;
    private static final int RESPONSE_GUN_FLYING = 5;

    /** Pas d'image imposee par le pilote d'animation. */
    private static final int NO_FORCED_FRAME = 0xFF;
    /** Les animations n'avancent qu'une image de jeu sur cinq. */
    private static final int ANIM_PERIOD = 5;
    /** Type de dessin d'un modele en relief : une seule vue, et un angle par image. */
    private static final int VECTOR = 1;

    /** Marches franchissables vers le bas, a pied et en vol. */
    private static final int STEP_DOWN_WALKING = 30 * 256;
    private static final int STEP_DOWN_FLYING = 1000 * 256;
    /** Bit que le contact d'un monstre pose dans une arete : c'est lui qui ouvre les portes. */
    private static final int WALL_FLAG = 0b1000000000;
    /** Rayon de collision selon la carrure. */
    private static final int[] RADIUS = {40, 80, 160};

    /** Emplacements gardes pour les monstres engendres a la mort d'un gros. */
    private static final int SPAWN_POOL = 10;
    /** Combien un gros en engendre. */
    private static final int SPAWN_COUNT = 3;
    /** Entrees de la table d'objets reservees aux tirs des monstres. */
    private static final int NUM_ALIEN_SHOT_DATA = 20;
    /** Au-dela de ce rang, le « splat » d'une mort designe un monstre et non des morceaux. */
    private static final int NUM_BULLET_DEFS = 20;
    private static final int NUM_TEAMS = 30;

    /** Un monstre. */
    public static final class Alien {
        /** Son rang dans la table d'objets. */
        public int index;
        /**
         * Son numero de POINT, different de son rang pour tous les monstres de tous les niveaux.
         * C'est l'identifiant de sa source sonore : les confondre ferait couper un grognement par
         * l'impact d'une balle.
         */
        public int point = -1;
        /** Position dans le monde, sur seize bits signes. */
        public int x, z;
        /** Hauteur de dessin et de collision. */
        public int height;
        /** Zone ; negative : mort, emplacement libre. */
        public int zone;
        public boolean upperZone;
        /** Rang de sa definition. */
        public int type;
        public int hitPoints;
        /** Degats recus depuis sa derniere pensee, sur un octet. */
        public int damageTaken;
        /** 0 patrouille, 1 reponse, 2 suite, 4 touche, 5 mourant. */
        public int mode;
        /** 0 marche, 1 attaque, 2 touche, 3 mort. */
        public int whichAnim;
        /** Delai de reaction ou d'attente. */
        public int timer1;
        /** Image d'animation. */
        public int timer2;
        /** Orientation, en unites de la table de sinus. */
        public int angle;
        public int currentCPt, targetCPt;
        /** Il ne pense que si ce drapeau est pose ; penser le consomme. */
        public int worry;
        /** Equipe, negative s'il n'en a pas. */
        public int team;
        /** Vitesse verticale, en vol. */
        public int velocityY;
        /**
         * La poussee du dernier coup recu. Elle ne le deplace jamais : elle ne sert qu'a sa mort,
         * pour que la gerbe de morceaux parte du cote du tir.
         */
        public int impactX, impactZ;
        public boolean seePlayer;
        /** Portes et ascenseurs qu'il tient verrouilles tant qu'il vit. */
        public int doorsHeld;
        /** Message affiche a sa mort, negatif s'il n'y en a pas. */
        public int displayText = -1;
        /**
         * Un second graphique accroche au monstre, comme l'eclat de tir des gardes armes : le pas
         * d'animation de la definition auxiliaire a afficher, negatif si l'image n'en a pas.
         */
        public int auxFrame = -1;
        /** Decalage a l'ecran du graphique auxiliaire. */
        public int auxX, auxY;
        /**
         * Zone de l'entite auxiliaire qui le precede dans la table, -1 quand elle est libre. La
         * collision la lit quand le point d'un autre monstre tombe sur ce rang.
         */
        int auxZone = -1;

        // Ce que le pilote d'animation laisse a l'IA.
        /** Actions demandees (mordre, tirer) depuis la derniere pensee. */
        int wsAction;
        /** Image imposee, ou {@code 0xFF}. */
        int wsSpecial = -1;
        /** Rang de l'animation dans la definition. */
        int wsView;
        /** L'animation vient de boucler. */
        boolean wsFinished;
        /** Compteur des commandes speciales. */
        int wsCount;

        /** Ennui : depuis combien de temps il tourne en rond autour de ce point. */
        int borTimer, borX, borZ;

        // --- dessin ---
        public int sheet, frame;
        public boolean flip;
        public int drawWord2;
        /** Luminosite propre : zero tant qu'il dort. */
        public int ownBright;
        /** Il a pense au moins une fois ; avant, le dessin n'a rien a montrer. */
        public boolean drawn;
        /** Vrai tant que l'entite existe. */
        public boolean alive = true;

        /** Ce qu'il se rappelle du joueur. */
        private final Memory memory = new Memory();
        /**
         * Le CUMUL des degats encaisses depuis le debut du niveau. Il meurt quand ses points de
         * vie ne depassent plus le QUART de ce cumul.
         */
        private int damageSum;
    }

    /** Ce qu'un monstre ou une equipe se rappelle du joueur. */
    private static final class Memory {
        int lastX, lastZ;
        int lastZone = -1;
        int lastCPt = -1;
        /** Point du monstre qui l'a vu, negatif si personne. */
        int seenBy = -1;
        int damageDone = -1;
        int damageTaken;

        void copyFrom(Memory other) {
            lastX = other.lastX;
            lastZ = other.lastZ;
            lastZone = other.lastZone;
            lastCPt = other.lastCPt;
            seenBy = other.seenBy;
            damageDone = other.damageDone;
            damageTaken = other.damageTaken;
        }
    }

    /** Branchement du tir des monstres. */
    public interface AlienFire {
        void fireAtPlayer(Alien a, PlayerSim p, int bulletType, int speed, int shift,
                          int yOff, int offMult);
    }

    private final LevelSim lvl;
    private final Level data;
    private final Database glf;
    private final Nav nav;
    private final Los los;
    private final Move move;
    private final SinCos sinCos;

    private final List<Alien> list = new ArrayList<>();
    /** Les emplacements des monstres engendres, dans l'ordre de la table. */
    private final List<Alien> pool = new ArrayList<>();
    /** Les monstres par rang dans la table d'objets. */
    private final Alien[] alienAtRank;
    /** Les objets par rang, construits a la premiere collision. */
    private ObjectRuntime.Thing[] thingAtRank;
    private final Memory[] teams = new Memory[NUM_TEAMS];

    /** Zones potentiellement visibles depuis chaque zone. */
    private final int[][] pvs;
    /** Point de controle de chaque zone, en bas et a l'etage. */
    private final int[] zoneCPt;
    private final int[] zoneUpperCPt;
    private final int[][] zoneBrights;
    private final int[][] zoneBorder;
    private final List<String> levelMessages;

    /**
     * L'etat du drapeau « s'arreter au premier mur » quand la boucle arrive aux monstres. L'IA ne
     * le pose pas avant de se deplacer : vrai, un monstre s'arrete au premier mur au lieu de
     * glisser. Un tir du joueur le met a vrai. A poser avant {@link #run}.
     */
    public boolean exitFirstIn;
    /** Le meme drapeau pendant la passe : un tir de monstre rate le met a vrai. */
    private boolean exitFirst;

    /** Nombre d'images ecoulees (1 a cadence nominale). */
    public int tempFrames = 1;
    /** File de bruitages ({@code null} : muet). */
    public SfxQueue sfx;
    /** Pool de tirs, pour les morceaux projetes a la mort et les impacts des tirs rates. */
    public Shots shots;
    /** Lumieres dynamiques, pour la torche de certains gardes ({@code null} : aucune). */
    public DynLight dynLight;
    /** File de messages ({@code null} : muet). */
    public Messages messages;
    private AlienFire fire;

    /**
     * Les secteurs vus, releves par la boucle de jeu a la FIN de l'image precedente. {@code null} :
     * pas de boucle de jeu, et l'on recalcule depuis le secteur courant du joueur.
     */
    public boolean[] seen;
    /** Tampon de {@link #visibleZones} quand {@link #seen} n'est pas fourni. */
    private final boolean[] visibleBuffer;

    /** Validation : tirs rates dont l'impact a ete trace. */
    public int missedShots;
    /** Validation : coups au but encaisses par les monstres. */
    public int hits;

    private int animCountdown = ANIM_PERIOD;

    // ---- le monstre qui pense : sa definition, et ce que son image d'animation demande ----
    private Database.AlienDef def;
    private int thingHeight;
    private int vecObj, auxObj;
    private int doAction, animFacing;
    private boolean finishedAnim;

    // ---- le deplacement en cours ; ces champs SURVIVENT d'un monstre au suivant ----
    private int newx, newz, oldx, oldz, newy, oldy;
    private int zone;
    private boolean stoodInTop;
    /** Cap calcule par {@link #headTowards}. */
    private int heading;
    /** On est arrive a portee de la cible. */
    private boolean gotThere;

    public Aliens(LevelSim lvl, Level data, Database glf, SinCos sinCos, Nav nav, Los los) {
        this.lvl = lvl;
        this.data = data;
        this.glf = glf;
        this.sinCos = sinCos;
        this.nav = nav;
        this.los = los;
        this.move = new Move(lvl);
        this.levelMessages = data.messages();
        for (int i = 0; i < teams.length; i++) {
            teams[i] = new Memory();
        }

        int zones = lvl.zones.length;
        visibleBuffer = new boolean[zones];
        pvs = new int[zones][];
        zoneCPt = new int[zones];
        zoneUpperCPt = new int[zones];
        zoneBrights = new int[zones][];
        zoneBorder = new int[zones][];
        for (Level.Zone z : data.zones()) {
            pvs[z.id()] = z.visible().stream().mapToInt(Level.Visible::zone).toArray();
            zoneCPt[z.id()] = z.controlPoint();
            zoneUpperCPt[z.id()] = z.upperControlPoint();
            zoneBrights[z.id()] = toArray(z.litPointBrights());
            zoneBorder[z.id()] = toArray(z.border());
        }

        List<Level.Entity> entities = data.entities();
        alienAtRank = new Alien[entities.size() + 1];
        for (int rank = 0; rank < entities.size(); rank++) {
            if (entities.get(rank).kind() == Level.Kind.ALIEN) {
                add(fromLevel(entities.get(rank)), rank);
            }
        }
        // Les emplacements des engendres suivent le pool de tir des monstres, un rang sur deux :
        // chacun est precede de son auxiliaire.
        for (int i = 0; i < SPAWN_POOL; i++) {
            int rank = data.alienShotEntity() + NUM_ALIEN_SHOT_DATA + 1 + 2 * i;
            if (rank < 0 || rank >= entities.size()) {
                break;
            }
            Alien a = new Alien();
            a.point = entities.get(rank).point();
            a.zone = -1;
            a.hitPoints = entities.get(rank).hitPoints();
            a.alive = false;
            add(a, rank);
            pool.add(a);
        }
    }

    private void add(Alien a, int rank) {
        a.index = rank;
        alienAtRank[rank] = a;
        list.add(a);
    }

    private static Alien fromLevel(Level.Entity o) {
        Alien a = new Alien();
        a.point = o.point();
        a.x = o.x();
        a.z = o.z();
        a.zone = o.zone();
        a.upperZone = o.upperZone() != 0;
        a.type = o.def();
        a.hitPoints = o.hitPoints();
        a.mode = o.mode();
        a.angle = o.angle();
        a.currentCPt = o.controlPoint();
        a.targetCPt = o.targetControlPoint();
        a.team = o.team();
        a.height = o.height();
        a.doorsHeld = o.unlocks();
        a.displayText = o.message();
        a.worry = o.awake() ? ALWAYS_AWAKE : 0;
        return a;
    }

    private static int[] toArray(List<Integer> l) {
        return l == null ? new int[0] : l.stream().mapToInt(Integer::intValue).toArray();
    }

    public void setFire(AlienFire f) {
        this.fire = f;
    }

    public List<Alien> aliens() {
        return list;
    }

    /** Le cumul des degats d'un monstre : il meurt quand pv &lt;= cumul/4. */
    public int damageAccum(Alien a) {
        return a.damageSum;
    }

    /** Le joueur touche un monstre ; le coup s'applique a sa prochaine pensee. */
    public void hit(Alien a, int power) {
        a.damageTaken = (a.damageTaken + power) & 0xFF;
        hits++;
    }

    /**
     * Le souvenir de l'EQUIPE 0, vu comme une suite de mots de seize bits. {@link Collide} s'en
     * sert comme table d'etendues verticales : c'est un heritage accidentel du jeu.
     *
     * @param off position en octets dans ce bloc de seize
     */
    public int teamZeroWord(int off) {
        Memory m = teams[0];
        return (short) switch (off) {
            case 0 -> m.lastX;
            case 2 -> m.lastZ;
            case 4 -> m.lastZone;
            case 6 -> m.lastCPt;
            case 8 -> m.seenBy;
            case 10 -> m.damageDone;
            case 12 -> m.damageTaken;
            default -> 0;
        };
    }

    /** La zone {@code to} figure-t-elle dans la liste des visibles depuis {@code from} ? */
    public boolean seesZone(int from, int to) {
        if (from < 0 || from >= pvs.length || pvs[from] == null) {
            return false;
        }
        for (int z : pvs[from]) {
            if (z == to) {
                return true;
            }
        }
        return false;
    }

    /**
     * Les serrures tenues par les monstres encore en vie : les portes dans les seize bits hauts, les
     * ascenseurs dans les seize bits bas.
     */
    public int doorLocks() {
        int locks = 0;
        for (Alien a : list) {
            if (a.alive && a.zone >= 0 && a.hitPoints != 0) {
                locks |= a.doorsHeld;
            }
        }
        return locks;
    }

    // ================================================================== image

    /**
     * Une partie a deux n'a pas de monstres : chacun s'efface des qu'un joueur pourrait le voir.
     * Ceux qui restent tiennent encore leurs portes et arretent les tirs. Le jeu croit effacer avec
     * lui son auxiliaire, et emporte ce qui le precede dans la table, quoi que ce soit.
     */
    void vanish(boolean[] seen, ObjectRuntime objects) {
        for (Alien a : list) {
            if (a.alive && a.zone >= 0 && (a.worry != 0 || seen[a.zone])) {
                remove(a);
                Alien before = a.index == 0 ? null : alienAtRank[a.index - 1];
                if (before != null) {
                    remove(before);
                } else {
                    objects.remove(a.index - 1);
                }
            }
        }
    }

    private static void remove(Alien a) {
        a.alive = false;
        a.zone = -1;
    }

    /** Le joueur dont on montre la vue, ou {@code null} pour celui que chaque monstre poursuit. */
    PlayerSim camera;

    /**
     * Une image : on reveille, on anime, puis chaque monstre reveille pense.
     *
     * @param players ceux qu'il peut poursuivre : il s'en prend au plus proche
     */
    public void run(PlayerSim... players) {
        wakeUp(players[0]);
        exitFirst = exitFirstIn;
        advanceAnims();
        for (Alien a : list) {
            if (a.alive && a.zone >= 0) {
                think(a, nearest(a, players));
            }
        }
    }

    private static PlayerSim nearest(Alien a, PlayerSim[] players) {
        PlayerSim best = players[0];
        for (PlayerSim p : players) {
            if (distance(a, p) < distance(a, best)) {
                best = p;
            }
        }
        return best;
    }

    private static long distance(Alien a, PlayerSim p) {
        long dx = a.x - (p.xOff >> 16);
        long dz = a.z - (p.zOff >> 16);
        return dx * dx + dz * dz;
    }

    /**
     * REVEILLE les monstres. Un monstre ne pense que si sa zone est potentiellement visible depuis
     * celle du JOUEUR, ou si quelqu'un de son EQUIPE a deja repere le joueur. Les autres restent
     * geles, au lieu de partir tous des la premiere image.
     */
    private void wakeUp(PlayerSim player) {
        boolean[] visible = visibleZones(player);
        for (Alien a : list) {
            if (!a.alive || a.zone < 0) {
                continue;
            }
            Memory team = teamOf(a);
            if (visible[a.zone] || team != null && team.seenBy >= 0) {
                a.worry |= 127;
            }
        }
    }

    private boolean[] visibleZones(PlayerSim player) {
        if (seen != null && seen.length == lvl.zones.length) {
            return seen;
        }
        Arrays.fill(visibleBuffer, false);
        if (player != null && player.zone >= 0 && player.zone < pvs.length
                && pvs[player.zone] != null) {
            for (int z : pvs[player.zone]) {
                if (z >= 0 && z < visibleBuffer.length) {
                    visibleBuffer[z] = true;
                }
            }
        }
        return visibleBuffer;
    }

    /** Le souvenir de son equipe, ou {@code null} s'il n'en a pas. */
    private Memory teamOf(Alien a) {
        return a.team >= 0 ? teams[a.team] : null;
    }

    // ============================================================== animation

    /** Une image de jeu sur CINQ, avance l'animation de chaque monstre reveille. */
    private void advanceAnims() {
        if (--animCountdown > 0) {
            return;
        }
        animCountdown = ANIM_PERIOD;
        for (Alien a : list) {
            if (a.alive && a.zone >= 0 && a.worry != 0) {
                advanceAnim(a);
            }
        }
    }

    /**
     * Passe a l'image suivante, et laisse a l'IA l'action de celle-ci (mordre, tirer) et la fin de
     * boucle.
     */
    private void advanceAnim(Alien a) {
        a.wsView = ANIM_OPTION[a.whichAnim];
        List<Database.AlienFrame> frames = animFrames(a.type, a.wsView);
        if (frames.isEmpty()) {
            return;
        }
        int current = a.timer2;
        Database.AlienFrame f = frameAt(frames, current);
        if (f.sfx() != 0 && sfx != null) {
            sfx.id = a.point;
            sfx.notIfPlaying = false;
            sfx.at(f.sfx() - 1, 80, a.x, a.z);
        }
        if (f.action() != 0) {
            a.wsAction = (a.wsAction + 1) & 0xFF;
            a.wsSpecial = current;
        }
        int next = f.special() == 0 ? current + 1 : afterSpecial(a, f.special(), current + 1);
        if (next >= frames.size() || frames.get(next).isEnd()) {
            a.wsFinished = true;
            next = 0;
        }
        a.timer2 = next;
    }

    /**
     * La commande speciale d'une image : poser le compteur, le tirer au hasard, ou le decompter en
     * revenant en arriere tant qu'il en reste. Rend l'image suivante.
     */
    private int afterSpecial(Alien a, int special, int next) {
        int operand = special & 63;
        int command = special >>> 6;
        if (command < 2) {
            a.wsCount = operand;
        } else if (command == 2) {
            int r = nav.rand();
            a.wsCount = operand == 0 ? 0 : r % operand;
        } else {
            a.wsCount = (a.wsCount - 1) & 0xFF;
            if (a.wsCount != 0) {
                return operand;
            }
        }
        return next;
    }

    private List<Database.AlienFrame> animFrames(int type, int option) {
        Database.AlienDef d = glf.alien(type);
        return d == null || option >= d.anims().size() ? List.of() : d.anims().get(option);
    }

    private static Database.AlienFrame frameAt(List<Database.AlienFrame> frames, int i) {
        return frames.get(Math.max(0, Math.min(i, frames.size() - 1)));
    }

    /**
     * Choisit l'image a dessiner et releve l'action qu'elle demande.
     *
     * @param p {@code null} pour un mourant : on ne choisit pas sa vue selon la camera
     */
    private void animate(Alien a, PlayerSim p) {
        int option = a.wsView;
        if (option == 0 && vecObj != VECTOR && p != null) {
            option = viewSeenBy(a, camera != null ? camera : p) * 2;
        }
        int image = (a.wsSpecial & 0x80) == 0 ? a.wsSpecial : a.timer2;
        a.wsSpecial = NO_FORCED_FRAME;
        doAction = a.wsAction;
        a.wsAction = 0;
        finishedAnim = a.wsFinished;
        a.wsFinished = false;

        List<Database.AlienFrame> frames = animFrames(a.type, option);
        if (frames.isEmpty()) {
            return;
        }
        Database.AlienFrame f = frameAt(frames, image);
        a.drawn = true;
        a.sheet = f.gfx();
        a.flip = f.frame() <= 0;                       // negatif : image retournee
        a.frame = Math.abs(f.frame()) - 1;
        if (vecObj == VECTOR) {
            animFacing = f.word2();
        } else {
            animFacing = 0;
            a.drawWord2 = f.word2();
        }
        // L'auxiliaire est libere a chaque passage, et repris seulement si l'image en a un.
        a.auxFrame = -1;
        a.auxZone = -1;
        if (auxObj >= 0 && f.aux() >= 0) {
            a.auxZone = a.zone;
            a.auxFrame = f.aux();
            a.auxX = f.auxX() * 2;
            a.auxY = f.auxY() * 2;
        }
    }

    /** Quelle vue du monstre montrer a la camera : 0 face, 1 et 3 profils, 2 dos. */
    private int viewSeenBy(Alien a, PlayerSim p) {
        return viewSeenBy(sinCos, a.angle, p.angPos);
    }

    /** La meme, d'une orientation et de celle de la camera. */
    public static int viewSeenBy(SinCos sinCos, int angle, int camera) {
        int relative = angle - camera;
        int sin = sinCos.sin(relative);
        int cos = sinCos.cos(relative);
        if (Math.abs(sin) > Math.abs(cos)) {
            return sin > 0 ? 1 : 3;
        }
        return cos < 0 ? 0 : 2;
    }

    /**
     * Pour les verifications : pose ce que {@link #think} aurait pose pour ce monstre, puis joue
     * la fin de l'animation seule.
     */
    void animateForCheck(Alien a, PlayerSim p, int quelAux) {
        vecObj = glf.alien(a.type).gfxType();
        auxObj = quelAux;
        animate(a, p);
    }

    /** Le type de dessin du monstre en cours. */
    int vecObj() {
        return vecObj;
    }

    /** L'increment d'angle que l'image d'un modele impose. */
    int animFacing() {
        return animFacing;
    }

    /** L'action que l'image reclame (mordre, tirer). */
    int doAction() {
        return doAction;
    }

    /** Vrai si l'animation vient de boucler. */
    boolean finishedAnim() {
        return finishedAnim;
    }

    // ================================================================= pensee

    /** Charge la definition du monstre et suit sa conduite du moment. */
    private void think(Alien a, PlayerSim p) {
        if (a.worry == 0) {
            return;
        }
        a.worry &= ALWAYS_AWAKE;
        def = glf.alien(a.type);
        if (def == null) {
            return;
        }
        zone = a.zone;
        thingHeight = def.height() << 7;
        auxObj = def.auxiliary();
        vecObj = def.gfxType();
        move.awayFromWall = def.girth();
        move.extLen = RADIUS[def.girth()];
        move.stepUp = 32 * 256;

        a.ownBright = -20;
        if (a.mode == DYING) {
            die(a);
        } else if (a.mode == HURT) {
            recover(a, p);
        } else if (a.damageTaken != 0) {
            takeDamage(a, p);
        } else {
            switch (a.mode) {
                case PROWL -> prowl(a, p, def.defaultBehaviour() == 1);
                case RESPOND -> respond(a, p);
                case FOLLOW_UP -> followUp(a, p);
                default -> { }
            }
        }
    }

    private void respond(Alien a, PlayerSim p) {
        switch (def.responseBehaviour()) {
            case 0 -> charge(a, p, false, false);
            case 1 -> charge(a, p, true, false);
            case RESPONSE_GUN, RESPONSE_GUN_FLYING -> attackWithGun(a, p);
            case 3 -> charge(a, p, false, true);
            case 4 -> charge(a, p, true, true);
            default -> { }
        }
    }

    private void followUp(Alien a, PlayerSim p) {
        switch (def.followupBehaviour()) {
            case 0 -> pauseBriefly(a, p);
            case 1 -> approach(a, p, false, false);
            case 2 -> approach(a, p, true, false);
            case 3 -> approach(a, p, false, true);
            case 4 -> approach(a, p, true, true);
            default -> { }
        }
    }

    // ============================================================= patrouille

    private void prowl(Alien a, PlayerSim p, boolean flying) {
        move.stepUp = 20 * 256;
        move.stepDown = flying ? STEP_DOWN_FLYING : STEP_DOWN_WALKING;
        animate(a, p);
        checkBoredom(a, flying);

        // Le bruit du joueur attire : on vise SON point de controle.
        if (p.noiseVol != 0) {
            int hop = nav.nextCPt(a.currentCPt, playerCPt(p), flying);
            a.targetCPt = hop == Nav.NO_WAY ? a.currentCPt : hop;
        }
        recallPlayer(a);

        int hop = nav.nextCPt(a.currentCPt, a.targetCPt, flying);
        if (hop == Nav.NO_WAY || !flying && nav.onlySee) {
            hop = randomReachableCPt(a, flying);
        }
        // Chacun vise un peu a cote du point, selon son numero : ils ne marchent pas en file.
        int wobble = (hop * 4 + a.point) * 0x1347 * 2;
        newx = (short) (nav.x(hop) + (sinCos.sin(wobble) >> 12));
        newz = (short) (nav.z(hop) + (sinCos.cos(wobble) >> 12));
        startFrom(a);
        headTowards((short) (doAction * 4 * def.defaultSpeed()), 40);
        a.angle = heading;
        if (gotThere) {
            a.currentCPt = hop;
            if (hop == a.targetCPt) {
                a.targetCPt = randomCPt();
            }
        }

        if (collides(a, p)) {
            newx = oldx;
            newz = oldz;
        } else {
            moveAlien(a);
        }
        moveAux(a);
        settle(a, flying);
        if (flying) {
            flyTowards(a, nav.y(hop));
        }
        carryTorch(a);

        a.mode = PROWL;
        a.whichAnim = ANIM_WALK;
        if (seesPlayerAhead(a, p)) {
            if (!timeOut(a)) {
                turnWithFrame(a);
                return;
            }
            if (!hiddenInDark(a, p)) {
                if (flying || def.responseBehaviour() == RESPONSE_GUN
                        || def.responseBehaviour() == RESPONSE_GUN_FLYING
                        || canWalkToPlayer(a, p)) {
                    a.timer2 = 0;
                    startAttack(a);
                    return;
                }
                rememberPlayer(a, p);                  // il le voit mais ne peut pas l'atteindre
            }
        }
        a.timer1 = def.reactionTime();
        turnWithFrame(a);
    }

    /** S'il tourne en rond autour du meme endroit, il finit par changer de but. */
    private void checkBoredom(Alien a, boolean flying) {
        int dx = Math.abs((short) (a.x - a.borX));
        int dz = Math.abs((short) (a.z - a.borZ));
        int distance = (short) (dx + dz);
        if (distance >= 50) {
            a.borX = a.x;
            a.borZ = a.z;
            a.borTimer = 100;
        } else if (--a.borTimer <= 0) {
            updateCPt(a);
            randomReachableCPt(a, flying);
            a.borTimer = 50;
        }
    }

    /** « Le joueur etait par la » : le souvenir de l'equipe d'abord, puis le sien. */
    private void recallPlayer(Alien a) {
        Memory own = a.memory;
        Memory team = teamOf(a);
        if (team != null && team.seenBy >= 0) {
            if (team.seenBy != a.point) {
                own.copyFrom(team);
                a.targetCPt = own.lastCPt;
                own.lastZone = -1;
                return;
            }
            team.seenBy = -1;                          // c'est lui qui avait donne l'alerte
        }
        own.damageDone = 0;
        own.damageTaken = 0;
        if (own.lastZone >= 0) {
            a.targetCPt = own.lastCPt;
            own.lastZone = -1;
        }
    }

    /** Memorise ou est le joueur, pour soi et pour l'equipe. */
    private void rememberPlayer(Alien a, PlayerSim p) {
        Memory own = a.memory;
        own.lastX = p.xOff >> 16;
        own.lastZ = p.zOff >> 16;
        own.lastZone = p.zone;
        own.lastCPt = playerCPt(p);
        Memory team = teamOf(a);
        if (team != null) {
            team.lastX = own.lastX;
            team.lastZ = own.lastZ;
            team.lastZone = own.lastZone;
            team.lastCPt = own.lastCPt;
            team.seenBy = a.point;
        }
    }

    /**
     * Vise un point de controle au hasard, en cherchant jusqu'a huit fois un but ATTEIGNABLE. Au
     * bout de huit echecs le but reste le dernier essaye.
     *
     * @return le premier saut vers ce but : apres huit echecs, le point courant ou
     *         {@link Nav#NO_WAY}
     */
    private int randomReachableCPt(Alien a, boolean flying) {
        int candidate = randomCPt();
        int hop = 0;
        for (int tries = 0; tries < 8; tries++) {
            a.targetCPt = candidate;
            hop = nav.nextCPt(a.currentCPt, candidate, flying);
            if (hop != a.currentCPt && hop != Nav.NO_WAY) {
                break;
            }
            candidate++;
            if (candidate >= nav.count) {
                candidate = 0;
            }
        }
        return hop;
    }

    private int randomCPt() {
        int r = nav.rand();
        return nav.count == 0 ? 0 : r % nav.count;
    }

    private int playerCPt(PlayerSim p) {
        return p.stoodInTop ? zoneUpperCPt[p.zone] : zoneCPt[p.zone];
    }

    /** Son point de controle devient celui de la zone ou il se trouve. */
    private void updateCPt(Alien a) {
        a.currentCPt = a.upperZone ? zoneUpperCPt[zone] : zoneCPt[zone];
    }

    // ================================================================ reponse

    /** Il fonce sur le joueur et le mord au contact. */
    private void charge(Alien a, PlayerSim p, boolean sideways, boolean flying) {
        move.stepDown = flying ? STEP_DOWN_FLYING : STEP_DOWN_WALKING;
        animate(a, p);

        if (!teleport(a, p)) {
            chase(a, p, sideways, (short) (def.responseSpeed() * tempFrames));
            if (!flying) {
                moveAux(a);
            }
            if (gotThere && doAction != 0) {
                bite(p, !flying);
            }
        }

        rememberPlayer(a, p);
        settle(a, flying);
        updateCPt(a);
        if (flying) {
            flyTowards(a, (short) (p.yOff >> 7));
        }
        carryTorch(a);
        a.mode = PROWL;
        if (seesPlayerAhead(a, p) && (flying || canWalkToPlayer(a, p))) {
            startAttack(a);
            return;
        }
        a.whichAnim = ANIM_WALK;
        a.timer2 = 0;
        turnWithFrame(a);
    }

    /** Seule la morsure au SOL pousse le joueur. */
    private void bite(PlayerSim p, boolean push) {
        p.damageTaken = (p.damageTaken + doAction * 2) & 0xFF;
        if (push) {
            p.impactX = (short) (p.impactX + Fixed.div((short) (newx - oldx), tempFrames));
            p.impactZ = (short) (p.impactZ + Fixed.div((short) (newz - oldz), tempFrames));
        }
    }

    /** Un pas vers le joueur, ou vers son flanc. */
    private void chase(Alien a, PlayerSim p, boolean sideways, int speed) {
        aimAtPlayer(p);
        startFrom(a);
        if (sideways) {
            aimAtFlank(a, p);
        }
        headTowards(speed, 160);
        if (collides(a, p)) {                          // quelque chose est la : le joueur, dit-on
            newx = oldx;
            newz = oldz;
            gotThere = true;
        } else {
            moveAlien(a);
            a.angle = heading;
        }
    }

    /** Decale la cible sur le cote du joueur ou le monstre se trouve deja. */
    private void aimAtFlank(Alien a, PlayerSim p) {
        int halfX = (short) (oldx - newx) >> 1;
        int halfZ = (short) (oldz - newz) >> 1;
        int side = (short) (a.x - (p.snapXOff >> 16)) * sinCos.cos(p.angPos)
                - (short) (a.z - (p.snapZOff >> 16)) * sinCos.sin(p.angPos);
        if (side >= 0) {
            newx = (short) (newx + halfZ);
            newz = (short) (newz - halfX);
        } else {
            newx = (short) (newx - halfZ);
            newz = (short) (newz + halfX);
        }
    }

    private void attackWithGun(Alien a, PlayerSim p) {
        Database.BulletDef bullet = glf.bullet(def.bulletType());
        if (bullet == null) {
            return;
        }
        animate(a, p);
        facePlayer(a, p, 20);
        a.angle = heading;
        rememberPlayer(a, p);
        if (bullet.isHitScan()) {
            shootInstantly(a, p, bullet);
        } else {
            shootProjectile(a, p, bullet);
        }
    }

    /** Il tire un trait instantane, avec une chance de toucher. */
    private void shootInstantly(Alien a, PlayerSim p, Database.BulletDef bullet) {
        a.mode = PROWL;
        if (!seesPlayerAhead(a, p)) {
            loseTarget(a);
            return;
        }
        startAttack(a);
        if (doAction != 0) {
            // La chance baisse avec le carre de la distance.
            int luck = (nav.rand() & 0x7fff) << 2;
            int dx = (short) (a.x - (p.xOff >> 16));
            int dz = (short) (a.z - (p.zOff >> 16));
            if (luck > (dx * dx + dz * dz) >> 6) {
                woundPlayer(a, p, bullet.hitDamage());
            } else {
                if (shots != null && shots.shootPlayer1(a, p)) {
                    missedShots++;
                }
                exitFirst = true;
            }
        }
        newx = a.x;
        newz = a.z;
        carryTorch(a);
        if (finishedAnim) {
            startFollowUp(a);
        }
    }

    /** Le tir a touche : des degats, et une poussee dans l'axe du tir. */
    private void woundPlayer(Alien a, PlayerSim p, int power) {
        p.damageTaken = (p.damageTaken + power) & 0xFF;
        int dx = (short) (a.x - (p.snapXOff >> 16));
        int dz = (short) (a.z - (p.snapZOff >> 16));
        int distance = sqrt(dx * dx + dz * dz) * 2;
        int divisor = distance == 0 ? 1 : (short) distance;
        p.impactX = (short) (p.impactX - Fixed.div(dx * power, divisor));
        p.impactZ = (short) (p.impactZ - Fixed.div(dz * power, divisor));
    }

    /** Il crache un projectile. */
    private void shootProjectile(Alien a, PlayerSim p, Database.BulletDef bullet) {
        if (doAction != 0 && fire != null) {
            Database.Shoot shoot = glf.alienShot(a.type);
            // La hauteur de depart est faite de DEUX mots voisins lus comme un seul nombre.
            int yOff = shoot == null ? 0
                    : ((shoot.bulletType() << 16) | (shoot.delay() & 0xFFFF)) << 7;
            int sideOffset = shoot == null ? 0 : -shoot.sfx() * 4;
            fire.fireAtPlayer(a, p, def.bulletType(), 1 << bullet.speed(), bullet.speed() - 1,
                    yOff, sideOffset);
        }
        newx = a.x;
        newz = a.z;
        carryTorch(a);
        if (finishedAnim) {
            startFollowUp(a);
            return;
        }
        a.mode = PROWL;
        if (seesPlayerAhead(a, p)) {
            startAttack(a);
        } else {
            loseTarget(a);
        }
    }

    private void startAttack(Alien a) {
        a.mode = RESPOND;
        a.whichAnim = ANIM_ATTACK;
        turnWithFrame(a);
    }

    /** L'attaque est finie : place a la conduite de suite. */
    private void startFollowUp(Alien a) {
        a.whichAnim = ANIM_WALK;
        a.mode = FOLLOW_UP;
        a.timer1 = def.followupTimeout();
        a.timer2 = 0;
        turnWithFrame(a);
    }

    private void loseTarget(Alien a) {
        a.whichAnim = ANIM_WALK;
        a.timer2 = 0;
        a.timer1 = def.followupTimeout();
        turnWithFrame(a);
    }

    // ================================================================== suite

    /** Il souffle un instant apres son attaque. */
    private void pauseBriefly(Alien a, PlayerSim p) {
        a.timer2 = 0;
        animate(a, p);
        if (!timeOut(a)) {
            turnWithFrame(a);
            return;
        }
        newx = a.x;
        newz = a.z;
        carryTorch(a);
        a.mode = PROWL;
        if (seesPlayerAhead(a, p) && !hiddenInDark(a, p)) {
            startAttack(a);
            return;
        }
        a.whichAnim = ANIM_WALK;
        turnWithFrame(a);
    }

    /** Il revient vers le joueur sans charger. */
    private void approach(Alien a, PlayerSim p, boolean sideways, boolean flying) {
        move.stepDown = flying ? STEP_DOWN_FLYING : STEP_DOWN_WALKING;
        animate(a, p);
        if (!teleport(a, p)) {
            chase(a, p, sideways, (short) (doAction * 4 * def.followupSpeed()));
            moveAux(a);
        }

        rememberPlayer(a, p);
        if (flying) {
            flyTowards(a, (short) (p.yOff >> 7));
        }
        settle(a, flying);
        updateCPt(a);
        carryTorch(a);
        a.mode = PROWL;
        if ((flying || canWalkToPlayer(a, p)) && seesPlayerAhead(a, p)) {
            a.mode = FOLLOW_UP;
            if (timeOut(a) && !hiddenInDark(a, p)) {
                a.timer2 = 0;
                startAttack(a);
                return;
            }
        }
        a.whichAnim = ANIM_WALK;
        turnWithFrame(a);
    }

    // ========================================================= degats et mort

    /** Il accuse le coup, tourne vers le joueur, puis repart. */
    private void recover(Alien a, PlayerSim p) {
        animate(a, p);
        settleInPlace(a, def.defaultBehaviour() >= 1);
        if (finishedAnim) {
            a.mode = PROWL;
            a.whichAnim = ANIM_WALK;
            a.timer2 = 0;
        }
        carryTorch(a);                                 // au point laisse par le monstre precedent
        moveAux(a);
        facePlayer(a, p, 20);
        a.angle = (short) (heading + animFacing);
    }

    /** Il joue sa mort, puis l'emplacement est rendu. */
    private void die(Alien a) {
        animate(a, null);
        settleInPlace(a, false);
        if (finishedAnim) {
            a.alive = false;
            a.zone = -1;
        }
        a.hitPoints = 0;
        moveAux(a);
    }

    /** Il encaisse : il meurt, il riposte (trois fois sur quatre) ou il recule. */
    private void takeDamage(Alien a, PlayerSim p) {
        a.damageSum = (short) (a.damageSum + a.damageTaken);
        a.damageTaken = 0;
        a.timer2 = 0;
        a.wsSpecial = NO_FORCED_FRAME;
        if (a.hitPoints <= a.damageSum >> 2) {
            startDying(a);
            return;
        }
        a.timer1 = 0;
        if ((nav.rand() & 3) != 0) {
            a.mode = RESPOND;
            a.whichAnim = ANIM_ATTACK;
            facePlayer(a, p, 100);
            a.angle = heading;
        } else {
            a.mode = HURT;
            a.whichAnim = ANIM_HURT;
        }
    }

    /**
     * Il meurt et laisse, selon sa definition, une GERBE DE MORCEAUX ou des monstres PLUS PETITS
     * qui prennent sa place.
     */
    private void startDying(Alien a) {
        a.hitPoints = 0;
        if (messages != null && a.displayText >= 0 && levelMessages != null
                && a.displayText < levelMessages.size()) {
            messages.push(levelMessages.get(a.displayText));
        }
        int splat = def.splatType() & 0xFF;
        if (splat >= NUM_BULLET_DEFS) {
            spawnSmaller(a, splat - NUM_BULLET_DEFS);
        } else if (shots != null) {
            shots.explodeIntoBits(splat, 8, a.x, a.z, a.height, a.zone, a.upperZone,
                    a.impactX, a.impactZ);
        }
        // Apres l'engendrement : un engendre qui meurt peut reprendre sa PROPRE place, et il joue
        // alors tout de meme sa mort.
        a.mode = DYING;
        a.whichAnim = ANIM_DIE;
        a.timer2 = 0;
    }

    /**
     * Les trois monstres plus petits qu'un gros laisse en mourant : memes position, zone et angle,
     * points de vie de LEUR definition, sans equipe. Moins, si le pool n'a plus de place.
     */
    private void spawnSmaller(Alien parent, int type) {
        Database.AlienDef child = glf.alien(type);
        if (child == null) {
            return;
        }
        int slot = 0;
        for (int n = 0; n < SPAWN_COUNT; n++) {
            // Un engendre en train de mourir rend deja sa place. L'emplacement qu'on vient de
            // remplir est reexamine : si l'engendre n'a pas de points de vie, il est ecrase.
            while (slot < pool.size() && pool.get(slot).zone >= 0
                    && pool.get(slot).hitPoints != 0) {
                slot++;
            }
            if (slot >= pool.size()) {
                return;
            }
            spawn(pool.get(slot), parent, type, child.hitPoints() & 0xFF);
        }
    }

    /**
     * Remplit un emplacement. Il garde de son occupant precedent le cumul de degats, l'etat
     * d'animation et la vitesse verticale : le jeu ne les efface pas.
     */
    private static void spawn(Alien a, Alien parent, int type, int hitPoints) {
        a.alive = true;
        a.hitPoints = hitPoints;
        a.type = type;
        a.displayText = -1;
        a.x = parent.x;
        a.z = parent.z;
        a.height = parent.height;
        a.zone = parent.zone;
        a.upperZone = parent.upperZone;
        a.auxZone = -1;
        a.currentCPt = parent.currentCPt;
        a.targetCPt = parent.currentCPt;
        a.team = -1;
        a.angle = parent.angle;
        a.mode = PROWL;
        a.whichAnim = ANIM_WALK;
        a.timer1 = 0;
        a.timer2 = 0;
        a.damageTaken = 0;
        a.impactX = 0;
        a.impactZ = 0;
        a.doorsHeld = parent.doorsHeld;
    }

    // ============================================================= perception

    /** Voit-il le joueur, et devant lui ? */
    private boolean seesPlayerAhead(Alien a, PlayerSim p) {
        los.viewerTop = a.upperZone;
        los.targetTop = p.stoodInTop;
        los.viewerZone = zone;
        los.targetZone = p.zone;
        los.viewerX = newx;
        los.viewerZ = newz;
        los.targetX = p.xOff >> 16;
        los.targetZ = p.zOff >> 16;
        los.targetY = (short) (p.yOff >> 7);
        los.viewerY = a.height;
        los.canItBeSeen();
        a.seePlayer = los.canSee;
        return a.seePlayer && isAhead(a, p);
    }

    /** Le joueur est-il dans le demi-plan devant le monstre ? */
    private boolean isAhead(Alien a, PlayerSim p) {
        newx = a.x;
        newz = a.z;
        int dx = (short) ((p.snapXOff >> 16) - a.x);
        int dz = (short) ((p.snapZOff >> 16) - a.z);
        return dx * sinCos.sin(a.angle) + dz * sinCos.cos(a.angle) > 0;
    }

    /**
     * Dans une piece sombre, le joueur peut passer inapercu.
     *
     * <p>Le jeu voulait en dispenser un monstre qui est dans la meme zone que le joueur, mais il
     * compare le numero de POINT du monstre a cette zone (exe $418606) : le tirage a donc lieu
     * presque toujours.
     */
    private boolean hiddenInDark(Alien a, PlayerSim p) {
        return a.point != p.zone && (nav.rand() & 31) < roomBright(p);
    }

    /** Luminosite moyenne de la piece du joueur ; plus elle est grande, plus il fait sombre. */
    private int roomBright(PlayerSim p) {
        int[] brights = zoneBrights[p.zone];
        int[] border = zoneBorder[p.zone];
        int count = 0;
        int sum = 0;
        while (count < 10 && count < border.length && border[count] >= 0) {
            // Des valeurs CONSECUTIVES, et non la premiere de chaque point du contour : c'est ce
            // que fait le jeu.
            if (count < brights.length) {
                sum += Math.abs(brights[count]);
            }
            count++;
        }
        return count == 0 ? 0 : sum / count - 300;
    }

    /** Le joueur est-il au meme point de controle, ou au suivant ? */
    private boolean canWalkToPlayer(Alien a, PlayerSim p) {
        int target = playerCPt(p);
        return a.currentCPt == target || nav.nextCPt(a.currentCPt, target, false) == target;
    }

    /** Fait tourner le delai du monstre ; vrai quand il est ecoule. */
    private boolean timeOut(Alien a) {
        a.timer1 = (short) (a.timer1 - tempFrames);
        return a.timer1 <= 0;
    }

    /**
     * Le monstre PORTE une lumiere si la luminosite de sa definition est strictement positive.
     * Elle est orientee par son angle.
     */
    private void carryTorch(Alien a) {
        if (dynLight != null && def.bright() > 0) {
            dynLight.brightenAngle(-def.bright(), newx, newz, a.zone, a.angle & SinCos.MASK,
                    a.height << 7);
        }
    }

    // ============================================================ deplacement

    /** L'image d'un modele en relief porte un increment d'angle. */
    private void turnWithFrame(Alien a) {
        a.angle = (short) (a.angle + animFacing);
    }

    private void aimAtPlayer(PlayerSim p) {
        newx = p.xOff >> 16;
        newz = p.zOff >> 16;
    }

    /** Pose le depart du deplacement : le point, la hauteur et l'etage du monstre. */
    private void startFrom(Alien a) {
        oldx = a.x;
        oldz = a.z;
        newy = (a.height << 7) - (thingHeight >> 1);
        oldy = newy;
        stoodInTop = a.upperZone;
    }

    /** Calcule le cap vers le joueur, sans bouger. */
    private void facePlayer(Alien a, PlayerSim p, int speed) {
        aimAtPlayer(p);
        oldx = a.x;
        oldz = a.z;
        headTowards(speed, -20);
    }

    /**
     * Ramene le point vise a {@code speed} unites du depart, et calcule le {@link #heading}. Si
     * l'on est deja sur la cible, le cap reste celui du calcul precedent.
     *
     * @param range distance de la cible a laquelle on est arrive
     */
    private void headTowards(int speed, int range) {
        int dx = (short) (newx - oldx);
        int dz = (short) (newz - oldz);
        int squared = dx * dx + dz * dz;
        if (squared == 0) {
            gotThere = true;
            return;
        }
        int distance = sqrt(squared);
        gotThere = distance <= range;
        if (gotThere) {
            newx = oldx;
            newz = oldz;
        } else {
            int step = (short) (speed + range);
            if (step >= distance) {
                step = distance;
                gotThere = true;
            }
            step = (short) (step - range);
            newx = (short) (oldx + Fixed.div(dx * step, distance));
            newz = (short) (oldz + Fixed.div(dz * step, distance));
        }
        int divisor = (short) (distance + 1);
        heading = angleOf((short) Fixed.div(dx << 15, divisor),
                (short) Fixed.div(dz << 15, divisor));
    }

    /**
     * L'angle dont on donne le sinus et le cosinus, par quatre pas de dichotomie dans la table :
     * il est donc arrondi a un seizieme de tour pres, et c'est ce que le jeu utilise.
     */
    private int angleOf(int sin, int cos) {
        int angle = 0;
        for (int step = SinCos.COSINE_OFFSET * 2; step >= SinCos.COSINE_OFFSET / 4; step >>= 1) {
            boolean further = sinCos.cos(angle) * sin - sinCos.sin(angle) * cos >= 0;
            angle = (angle + (further ? step : -step)) & SinCos.MASK;
        }
        return angle;
    }

    /** Racine entiere, par trois iterations de Newton : ses erreurs font partie du jeu. */
    private static int sqrt(int n) {
        if (n == 0) {
            return 0;
        }
        int highestBit = 31 - Integer.numberOfLeadingZeros(n);
        int root = 1 << (highestBit >> 1);
        for (int i = 0; i < 3; i++) {
            int divisor = (short) root;                // 32768 y devient negatif
            int excess = (divisor * divisor - n) >> 1;
            root = Math.max((short) (root - Fixed.div(excess, divisor)), 1);
        }
        return root;
    }

    /** Deplace le monstre contre le decor, et ouvre les portes qu'il touche. */
    private void moveAlien(Alien a) {
        move.oldx = oldx;
        move.oldz = oldz;
        move.newx = newx;
        move.newz = newz;
        move.oldy = oldy;
        move.newy = newy;
        move.zone = zone;
        move.stoodInTop = stoodInTop;
        move.exitFirst = exitFirst;
        move.wallBounce = false;
        move.thingHeight = thingHeight;
        move.wallFlags = WALL_FLAG;
        move.moveObject();
        newx = move.newx;
        newz = move.newz;
        zone = move.zone;
        stoodInTop = move.stoodInTop;
        a.upperZone = move.stoodInTop;
    }

    /** L'entite auxiliaire suit le monstre d'une zone a l'autre tant qu'elle n'est pas libre. */
    private static void moveAux(Alien a) {
        if (a.auxZone >= 0) {
            a.auxZone = a.zone;
        }
    }

    /** Commet la position, puis {@link #settleInPlace}. */
    private void settle(Alien a, boolean flying) {
        a.x = newx;
        a.z = newz;
        settleInPlace(a, flying);
    }

    /** Commet la zone et pose le monstre sur le sol, sauf s'il vole. */
    private void settleInPlace(Alien a, boolean flying) {
        a.zone = zone;
        if (!flying) {
            a.height = (short) ((floorOf(a) - (thingHeight >> 1)) >> 7);
        }
    }

    private int floorOf(Alien a) {
        LevelSim.Zone z = lvl.zones[zone];
        return a.upperZone ? z.upperFloorH : z.floorH;
    }

    private int roofOf(Alien a) {
        LevelSim.Zone z = lvl.zones[zone];
        return a.upperZone ? z.upperRoofH : z.roofH;
    }

    /** Approche l'altitude voulue, en accelerant, sans sortir de la zone. */
    private void flyTowards(Alien a, int target) {
        a.velocityY = target > a.height
                ? Math.min(a.velocityY + 2, 32)
                : Math.max(a.velocityY - 2, -32);
        a.height = (short) (a.height + a.velocityY);

        int half = thingHeight >> 8;
        int top = (short) (a.height - half);
        int bottom = (short) (a.height + half);
        int floor = (short) (floorOf(a) >> 7);
        int roof = (short) (roofOf(a) >> 7);
        if (bottom >= floor) {
            bottom = floor;
            top = (short) (bottom - 2 * half);
        }
        if (top <= roof) {
            bottom = (short) (roof + 2 * half);
        }
        a.height = (short) (bottom - half);
    }

    /**
     * Si sa zone teleporte et que la place est libre a l'arrivee, il y passe.
     *
     * <p>La place est eprouvee avec la hauteur, l'etage et le depart laisses par le monstre
     * PRECEDENT : ceux de celui-ci ne sont pas encore poses.
     */
    private boolean teleport(Alien a, PlayerSim p) {
        LevelSim.Zone from = lvl.zones[a.zone];
        if (from.telZone < 0) {
            return false;
        }
        int rise = lvl.zones[from.telZone].floorH - from.floorH;
        newx = from.telX;
        newz = from.telZ;
        newy += rise;
        boolean blocked = collides(a, p);
        newy -= rise;
        if (blocked) {
            return false;
        }
        zone = from.telZone;
        a.height = (short) (a.height + (rise >> 7));
        return true;
    }

    // ================================================= collision entre entites

    /** Demi-hauteur et hauteur de la boite d'un monstre, puis d'un objet (exe $410a16). */
    private static final int ALIEN_ABOVE = 60;
    private static final int ALIEN_SPAN = 120;
    private static final int THING_ABOVE = 20;
    private static final int THING_SPAN = 40;
    /** Rayon de contact entre deux entites. */
    private static final int CONTACT = 80;

    /**
     * Y a-t-il une entite la ou l'on veut aller ?
     *
     * <p>Seuls les monstres et les objets cassables ou solides comptent, ni le joueur ni les
     * projectiles. Trois bizarreries du jeu (exe $4108b0) :
     *
     * <ul>
     *   <li>la zone de reference n'est PAS celle du monstre, mais celle de l'entree de la table
     *       dont le RANG vaut son numero de POINT : toujours une autre entree ;</li>
     *   <li>quand l'ecart en Z domine, la proximite suffit ; en X, il faut en plus que le
     *       mouvement rapproche ;</li>
     *   <li>un refus en X ECRASE l'etage de reference par l'octet bas du carre de l'ecart, ce qui
     *       fait sauter presque toutes les entites suivantes.</li>
     * </ul>
     */
    private boolean collides(Alien self, PlayerSim p) {
        int room = tableZone(self.point, p);
        int stage = stoodInTop ? 0xFF : 0;
        int top = (short) (newy >> 7);
        int bottom = (short) ((newy + thingHeight) >> 7);
        int count = data.entities().size();
        for (int rank = 0; rank < count; rank++) {
            int x;
            int z;
            Alien other = alienAtRank[rank];
            if (other != null) {
                if (other.point == self.point || other.zone < 0 || other.zone != room
                        || other.hitPoints == 0 || (other.upperZone ? 0xFF : 0) != stage
                        || !overlaps(top, bottom, other.height - ALIEN_ABOVE, ALIEN_SPAN)) {
                    continue;
                }
                x = other.x;
                z = other.z;
            } else {
                ObjectRuntime.Thing thing = thingAt(rank, p);
                if (thing == null || thing.entity.point() == self.point || thing.zone < 0
                        || thing.zone != room || thing.entity.upperZone() != stage
                        || !isSolid(thing)
                        || !overlaps(top, bottom, thing.height - THING_ABOVE, THING_SPAN)) {
                    continue;
                }
                x = thing.entity.x();
                z = thing.entity.z();
            }
            int dx = (short) (x - newx);
            int dz = (short) (z - newz);
            int absX = (short) Math.abs(dx);
            int absZ = (short) Math.abs(dz);
            if (absZ > absX) {
                if (absZ - CONTACT <= CONTACT) {
                    return true;
                }
            } else if ((short) (absX - CONTACT) <= CONTACT) {
                int fromX = (short) (x - oldx);
                int fromZ = (short) (z - oldz);
                if (dx * dx + dz * dz <= fromX * fromX + fromZ * fromZ) {
                    return true;
                }
                stage = (dx * dx) & 0xFF;
            }
        }
        return false;
    }

    private static boolean overlaps(int top, int bottom, int boxTop, int boxSpan) {
        return bottom >= (short) boxTop && top <= (short) (boxTop + boxSpan);
    }

    /** Un decor plein, ou un cassable encore debout. */
    private boolean isSolid(ObjectRuntime.Thing t) {
        if ((t.hitPoints & 0xFF) == 0) {
            return false;
        }
        Database.ObjectDef object = glf.object(t.entity.def());
        int behaviour = object == null ? 0 : object.behaviour();
        return behaviour > 2 || behaviour == 2 && (byte) t.hitPoints > 0;
    }

    /**
     * La zone d'une entree de la TABLE D'OBJETS, par rang. Le jeu y range monstres, objets,
     * auxiliaires, projectiles et joueurs dans une seule table ; ici ils sont dans des listes
     * separees, qu'on interroge tour a tour.
     */
    private int tableZone(int rank, PlayerSim p) {
        List<Level.Entity> entities = data.entities();
        if (rank < 0 || rank >= entities.size()) {
            return -1;
        }
        if (alienAtRank[rank] != null) {
            return alienAtRank[rank].zone;
        }
        ObjectRuntime.Thing thing = thingAt(rank, p);
        if (thing != null) {
            return thing.zone;
        }
        if (alienAtRank[rank + 1] != null) {
            // Un accessoire depend de la vue : en CO-OP, chaque programme montre la sienne.
            return camera != null ? -1 : alienAtRank[rank + 1].auxZone;
        }
        int slot = Shots.poolSlot(data, rank);
        if (slot >= 0 && shots != null) {
            Shots.Shot s = shots.shots().get(slot);
            return s.active ? s.zone : -1;
        }
        if (rank == data.playerEntity() && p != null) {
            return p.zone;
        }
        return entities.get(rank).zone();
    }

    /** L'objet de ce rang, ou {@code null} ; les objets viennent du decor solide du joueur. */
    private ObjectRuntime.Thing thingAt(int rank, PlayerSim p) {
        if (thingAtRank == null) {
            if (p == null || p.collide == null) {
                return null;
            }
            thingAtRank = new ObjectRuntime.Thing[data.entities().size()];
            for (ObjectRuntime.Thing t : p.collide.things()) {
                if (t.rank >= 0 && t.rank < thingAtRank.length) {
                    thingAtRank[t.rank] = t;
                }
            }
        }
        return thingAtRank[rank];
    }
}
