package ab3d2.full.sim;

import static ab3d2.full.M68k.divs;
import static ab3d2.full.M68k.divsRem;
import static ab3d2.full.M68k.muls;
import static ab3d2.full.M68k.s16;
import static ab3d2.full.M68k.setw;

import ab3d2.full.M68k;
import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Les ALIENS : entités, animation et intelligence artificielle.
 *
 * <p>Port de {@code ItsAnAlien} (Newaliencontrol.java:67), du pilote d'animation
 * {@code DOALLANIMS}/{@code JUMPALIENANIM} (Hires.java:4180-4285) et du module d'IA
 * {@code modules/Ai.java} (AI_MainRoutine et ses modes).
 *
 * <p><b>Modèle d'origine</b> — chaque alien a trois « comportements » pris dans sa définition
 * GLF : DEFAUT (il patrouille), RÉPONSE (il a vu le joueur) et SUIVI (après son attaque), chacun
 * étant un numéro de routine : charger, charger en biais, tirer, approcher, attendre… Le mode
 * courant est {@code EntT_CurrentMode_b} ; l'animation jouée est {@code EntT_WhichAnim_b}
 * (0 marche, 1 attaque, 2 touché, 3 mort).
 *
 * <p><b>Navigation</b> : pas de pathfinding. Chaque zone porte un POINT DE CONTRÔLE et le niveau
 * embarque la table « prochain saut » ({@link Nav}) ; un alien qui patrouille tire un point au
 * hasard et suit la table. Voir le joueur, c'est {@link Los} (PVS + découpe de portail +
 * hauteur de franchissement).
 *
 * <p>Tout est porté : les dégâts reçus, la gerbe de morceaux et le ré-engendrement d'aliens plus
 * petits à la mort, les sons, le tir (projectile et hitscan, impact des tirs ratés compris),
 * l'éclairage porté ({@code ai_DoTorch}) et le graphique auxiliaire des animations.
 */
public final class Aliens {

    /** Une entité alien (ObjT/EntT de 64 octets côté original). */
    public static final class Alien {
        public int index;                // son rang dans la table d'objets — clé des workspaces
        /**
         * Son POINT dans la table des points d'objets, {@code (a0)}.
         *
         * <p>Ce n'est pas son rang : les deux different pour TOUS les monstres de tous les
         * niveaux. Le jeu s'en sert comme identifiant de source sonore ({@code IDNUM}), et
         * c'est lui qui decide si un nouveau bruit REMPLACE celui qui joue deja ou lui prend
         * une voie. Confondre les deux fait couper un grognement par l'impact d'une balle.
         */
        public int point = -1;
        public int x, z;                 // Lvl_ObjectPoints : position monde (mots)
        public int height;               // 4(a0) : hauteur de dessin/collision
        public int zone;                 // ObjT_ZoneID_w (< 0 : mort, emplacement libre)
        public boolean upperZone;        // ShotT_InUpperZone_b
        public int type;                 // EntT_Type_b : définition d'alien
        public int hitPoints;            // EntT_HitPoints_b
        public int damageTaken;          // EntT_DamageTaken_b
        public int mode;                 // EntT_CurrentMode_b
        public int whichAnim;            // EntT_WhichAnim_b
        public int timer1, timer2;       // EntT_Timer1_w (réaction) / EntT_Timer2_w (frame d'anim)
        public int angle;                // EntT_CurrentAngle_w
        public int currentCPt, targetCPt;
        /** ShotT_Worry_b : l'alien ne pense que si ce drapeau est pose (il se consomme). */
        public int worry;
        public int team;                 // EntT_TeamNumber_b (< 0 = sans équipe)
        public int velocityY;            // EntT_VelocityY_w (vol)
        /**
         * EntT_ImpactX_w / ImpactZ_w : la poussee du dernier coup recu.
         *
         * <p>Un monstre ne s'en sert JAMAIS pour bouger — rien dans son controle ne les lit.
         * Elles ne sortent qu'a sa mort : {@code Anim_ExplodeIntoBits} en donne la MOITIE a
         * chaque morceau, et c'est tout ce qui fait qu'une gerbe part du cote du tir.
         */
        public int impactX, impactZ;
        public boolean seePlayer;        // ObjT_SeePlayer_b
        public int doorsHeld;            // EntT_DoorsAndLiftsHeld_l
        /** EntT_DisplayText_w : message affiche a sa mort (< 0 = aucun). */
        public int displayText = -1;
        /**
         * Objet AUXILIAIRE de la frame courante (ai.s:1938) : un second graphique accroche au
         * monstre — l'eclat de tir des gardes armes (GunGlares). C'est le pas d'animation de
         * la definition {@code AlienT_Auxiliary} a afficher ; &lt; 0 = rien cette frame.
         */
        public int auxFrame = -1;
        /** ShotT_AuxOffsetX_w / AuxOffsetY_w : decalage ECRAN (x2) du graphique auxiliaire. */
        public int auxX, auxY;
        /**
         * {@code ObjT_ZoneID_w+ENT_PREV(a0)} : la zone de l'entite AUXILIAIRE qui precede le
         * monstre dans la table. {@code ai_DoAttackAnim} la libere (-1) puis la remet a celle du
         * monstre si l'image porte un auxiliaire ; les {@code .no_copy_in} la recopient tant
         * qu'elle n'est pas negative. Obj_DoCollision la lit quand le point d'un autre monstre
         * tombe sur ce rang.
         */
        int auxZone = -1;

        // Workspace d'animation (ObjectWorkspace, 8 octets par entité) :
        int wsAction;                    // (a5)   : action de la frame (mordre / tirer)
        int wsSpecial = -1;              // 1(a5)  : frame forcée ($FF = aucune)
        int wsView;                      // 2(a5)  : option d'animation (0 marche, 8/9/10)
        boolean wsFinished;              // 3(a5)  : l'animation vient de boucler
        int wsCount;                     // 4(a5)  : compteur de la commande « spéciale »

        // Ennui (AI_BoredomSpace) : depuis combien de temps il tourne en rond.
        int borTimer, borX, borZ;

        // --- dessin (posé par ai_DoAttackAnim) ---
        public int sheet, frame;
        public boolean flip;
        public int drawWord2;
        /**
         * {@code 2(a0)} : la luminosite propre de l'entite, posee par {@code AI_MainRoutine}.
         * Elle vaut moins vingt pour tout monstre qui PENSE, et reste a zero tant qu'il dort.
         */
        public int ownBright;
        /**
         * Vrai des que {@code ai_DoAttackAnim} a ecrit les octets de dessin.
         *
         * <p>Dans le fichier de niveau ils sont a ZERO, et un monstre qui n'a pas encore pense
         * n'a donc pas de demi-largeur : le dessin l'ecarte de lui-meme. Sans ce drapeau on
         * donnerait a un modele en relief sa marque avant qu'il ait vecu.
         */
        public boolean drawn;
        /** Vrai tant que l'entité existe (l'emplacement est rendu quand l'anim de mort finit). */
        public boolean alive = true;
    }

    /** AI_WorkT : ce qu'un alien (ou une équipe) se rappelle du joueur. */
    private static final class Work {
        int lastX, lastY;                // AI_WorkT_LastX_w / LastY_w (= X et Z du joueur)
        int lastZone = -1;
        int lastCPt = -1;
        int seenBy = -1;
        // ai_ResetAliens ecrit move.l #-1,8(a0) : SeenBy ET DamageDone valent -1 au depart.
        int damageDone = -1;
        int damageTaken;
    }

    private final LevelSim lvl;
    /** Le niveau : la table d'objets (rangs, points, types) que parcourt Obj_DoCollision. */
    private final Level data;
    /** Les monstres par RANG dans la table d'objets (ceux du niveau et le pool des engendres). */
    private final Alien[] alienAtRank;
    /** Les objets par rang, construits a la premiere collision (cf. {@link #thingAt}). */
    private ObjectRuntime.Thing[] thingAtRank;
    /** ZoneT_PotVisibleZoneList_vw, par zone. */
    private final int[][] pvs;
    /** Tampon reutilise par {@link #updateWorry} : les zones visibles cette frame. */
    private boolean[] visible;
    private final Database glf;
    private final Nav nav;
    private final Los los;
    private final Move move;
    private final SinCos sinCos;
    private final List<Alien> list = new ArrayList<>();
    private final Work[] work;
    /**
     * AI_Damaged_vw : le CUMUL des degats encaisses, un mot par emplacement d'objet. C'est un
     * tableau A PART du workspace {@link Work} — le jeu n'en efface les mots qu'au chargement du
     * niveau (CLRDAM, Hires.java:2236), alors qu'il remet {@code AI_WorkT_DamageTaken_w} a zero
     * A CHAQUE FRAME pendant la ronde (ai_ProwlFly, Ai.java:536/554). Les confondre rendait les
     * monstres increvables : seuls mouraient ceux qui encaissaient 4 x leurs points de vie dans
     * UNE seule frame (un Red Alien a 2 PV tombait, un Guard a 4 PV jamais).
     */
    private final int[] damageAccum;
    private final Work[] teamWork = new Work[30];
    private final int[] zoneCPt;         // ZoneT_ControlPoint_w (bas)
    private final int[] zoneUpperCPt;
    private final int[][] zoneBrights;   // pointBrights par zone (pour ai_CheckForDark)
    private final int[][] zoneBorder;    // borderPoints par zone

    /**
     * {@code exitfirst} (objectmove.s:867) tel que la boucle le laisse en entrant dans
     * ObjectHandler. C'est une GLOBALE que MoveObject lit et que l'IA ne pose jamais avant le
     * MoveObject d'un alien : vraie, l'alien s'arrete au premier mur au lieu de glisser.
     * Plr1_Control la remet a zero (hires.s:2969) sauf quand le joueur bute sur une entite, et
     * Plr1_Shot la met a vrai quand il tire (newplayershoot.s:288, 620). C'est a la boucle de
     * jeu de la poser avant {@link #run} ; faux par defaut (le joueur n'a pas tire).
     */
    public boolean exitFirstIn;
    /** La globale {@code exitfirst} pendant ObjectHandler : SHOOTPLAYER1 la met a vrai. */
    private boolean exitFirst;

    /** Anim_TempFrames_w : pas fixe, donc 1. */
    public int tempFrames = 1;
    /** File de bruitages (null = muet). */
    public SfxQueue sfx;
    /** Pool de tirs : sert aux morceaux projetes a la mort (Anim_ExplodeIntoBits). */
    public Shots shots;
    /** Lumieres dynamiques : la TORCHE que portent certains gardes (null = aucune). */
    public DynLight dynLight;
    /** File de messages (null = muet) et textes du niveau. */
    public Messages messages;
    private final List<String> levelMessages;
    /** Nombre d'emplacements gardes pour les aliens engendres a la mort d'un gros. */
    private static final int SPAWN_POOL = 10;
    /** NUM_ALIEN_SHOT_DATA (defs.i:364) : les entrees du pool de tir des aliens. */
    private static final int NUM_ALIEN_SHOT_DATA = 20;
    /** AI_OtherAlienDataPtrs_vl : les emplacements des engendres, dans l'ordre de la table. */
    private final List<Alien> pool = new ArrayList<>();

    /**
     * Le registre a2 qu'{@code Obj_DoCollision} herite de son appelant sans jamais l'initialiser
     * (cf. {@link Collide}) : dans la boucle de jeu c'est {@code AI_AlienTeamWorkspace_vl}, donc
     * le bloc de 16 octets de l'EQUIPE 0. Renvoie le MOT a l'octet {@code off} de ce bloc.
     */
    public int teamZeroWord(int off) {
        Work w = teamWork[0];
        return switch (off) {
            case 0 -> s16(w.lastX);
            case 2 -> s16(w.lastY);
            case 4 -> s16(w.lastZone);
            case 6 -> s16(w.lastCPt);
            case 8 -> s16(w.seenBy);
            case 10 -> s16(w.damageDone);
            case 12 -> s16(w.damageTaken);
            default -> 0;                              // 14 : le remplissage du bloc, jamais ecrit
        };
    }

    /** Compteur de validation : tirs rates dont l'impact a ete trace (SHOOTPLAYER1). */
    public int missedShots;

    /** thistime : DOALLANIMS n'avance les animations qu'une frame sur cinq. */
    private int thisTime = 5;

    // ---- globaux de l'IA, rechargés par ItsAnAlien pour chaque alien ----
    private int reactionTime, defaultMode, responseMode, retreatMode, followupMode;
    private int prowlSpeed, responseSpeed, retreatSpeed, followupSpeed, followupTimer;
    private int thingHeight, alienBright, vecObj, auxObj;
    private int shotType, shotPower, shotSpeed, shotShift;
    private boolean flyABit, toSide, getOut, finishedAnim;
    private int doAction, animFacing, middleCPt;
    private int awayFromWall, extLen;
    private int stepUp, stepDown;
    /** ai_ToSide_w, mais aussi la sortie de HeadTowardsAng. */
    private int angRet, sinRet, cosRet;
    private boolean gotThere;
    private int newx, newz, oldx, oldz, newy, oldy, speed, range;
    private boolean stoodInTop;
    private boolean hitwall;
    private int zonePtr;                 // Obj_ZonePtr_l -> index de zone
    private boolean okTel;
    private int floorTemp;

    public Aliens(LevelSim lvl, Level data, Database glf, SinCos sinCos, Nav nav, Los los) {
        this.levelMessages = data.messages();
        this.data = data;
        // Liste des zones POTENTIELLEMENT VISIBLES depuis chaque zone : c'est elle qui reveille
        // les aliens (cf. updateWorry).
        pvs = new int[lvl.zones.length][];
        for (Level.Zone z : data.zones()) {
            if (z.id() < 0 || z.id() >= pvs.length) {
                continue;
            }
            List<Level.Visible> vis = z.visible();
            int[] v = new int[vis.size()];
            for (int i = 0; i < v.length; i++) {
                v[i] = vis.get(i).zone();
            }
            pvs[z.id()] = v;
        }
        this.lvl = lvl;
        this.glf = glf;
        this.sinCos = sinCos;
        this.nav = nav;
        this.los = los;
        this.move = new Move(lvl);
        zoneCPt = new int[lvl.zones.length];
        zoneUpperCPt = new int[lvl.zones.length];
        zoneBrights = new int[lvl.zones.length][];
        zoneBorder = new int[lvl.zones.length][];
        for (Level.Zone z : data.zones()) {
            zoneCPt[z.id()] = z.controlPoint();
            zoneUpperCPt[z.id()] = z.upperControlPoint();
            zoneBrights[z.id()] = toArray(z.litPointBrights());
            zoneBorder[z.id()] = toArray(z.border());
        }
        int idx = 0;
        for (Level.Entity o : data.entities()) {
            if (o.kind() != Level.Kind.ALIEN) {
                idx++;
                continue;
            }
            Alien a = new Alien();
            a.index = idx++;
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
            list.add(a);
        }
        // AI_OtherAlienDataPtrs_vl : les emplacements des aliens ENGENDRES a la mort d'un gros
        // (SplatType >= NUM_BULLET_DEFS). hires.s:398 le pose VINGT entrees apres le debut du pool
        // de tir des aliens (NUM_ALIEN_SHOT_DATA), et ai_JustDied commence par NEXT_OBJ puis
        // avance de deux entrees (ENT_NEXT_2) : chaque emplacement est precede de son auxiliaire.
        // Ce sont donc les rangs alienShotEntity + 21, 23, ... 39 ; leurs points sont les leurs.
        for (int i = 0; i < SPAWN_POOL; i++) {
            int slot = data.alienShotEntity() + NUM_ALIEN_SHOT_DATA + 1 + 2 * i;
            if (slot < 0 || slot >= data.entities().size()) {
                break;
            }
            Level.Entity o = data.entities().get(slot);
            Alien a = new Alien();
            a.index = slot;                            // son rang dans la table
            a.point = o.point();
            a.zone = -1;                               // libre au depart
            a.hitPoints = o.hitPoints() & 0xFF;
            a.alive = false;
            list.add(a);
            pool.add(a);
            idx = Math.max(idx, slot + 1);
        }
        alienAtRank = new Alien[Math.max(idx, data.entities().size()) + 1];
        for (Alien a : list) {
            alienAtRank[a.index] = a;
        }
        work = new Work[idx + 1];
        damageAccum = new int[idx + 1];                // CLRDAM : a zero au chargement, et la
        for (int i = 0; i < work.length; i++) {
            work[i] = new Work();
        }
        for (int i = 0; i < teamWork.length; i++) {
            teamWork[i] = new Work();
        }
    }

    private static int[] toArray(List<Integer> l) {
        int[] a = new int[l == null ? 0 : l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    public List<Alien> aliens() {
        return list;
    }

    // ================================================================== frame

    /**
     * Une frame : le pilote d'animation ({@code DOALLANIMS}, une fois sur cinq) puis
     * {@code ItsAnAlien} sur chaque alien vivant.
     */
    public void run(PlayerSim player) {
        // L'ordre compte : le drapeau d'inquietude se CONSOMME dans itsAnAlien, donc il faut le
        // poser avant, et DOALLANIMS le teste lui aussi (Objectloop2, hires.s:6029).
        updateWorry(player);
        exitFirst = exitFirstIn;
        doAllAnims();
        for (Alien a : list) {
            if (a.alive && a.zone >= 0) {
                itsAnAlien(a, player);
            }
        }
    }

    /**
     * plr1only (hires.s:2015) : REVEILLE les aliens. Un alien ne pense que si sa zone figure
     * dans la liste des zones potentiellement visibles depuis celle du JOUEUR, ou si son EQUIPE
     * a deja repere le joueur ({@code AI_WorkT_SeenBy_w >= 0}) — auquel cas toute l'equipe est
     * alertee. Les autres restent geles.
     *
     * <p>Sans cette porte, les trente-deux aliens d'un niveau reflechissaient des la premiere
     * frame : ils partaient tous vers un point de controle et s'entassaient, au lieu d'attendre
     * qu'on les approche.
     */
    /**
     * Le releve des secteurs vus, pose par la boucle de jeu a la FIN de l'image precedente —
     * c'est le moment ou l'original le fait. {@code null} : pas de boucle de jeu (les harnais),
     * et l'on recalcule alors depuis le secteur courant du joueur.
     */
    public boolean[] seen;

    private void updateWorry(PlayerSim player) {
        if (seen != null && seen.length == lvl.zones.length) {
            visible = seen;
        } else {
            if (visible == null || visible.length != lvl.zones.length) {
                visible = new boolean[lvl.zones.length];
            }
            java.util.Arrays.fill(visible, false);
            int pz = player == null ? -1 : player.zone;
            if (pz >= 0 && pz < pvs.length && pvs[pz] != null) {
                for (int z : pvs[pz]) {
                    if (z >= 0 && z < visible.length) {
                        visible[z] = true;
                    }
                }
            }
        }
        for (Alien a : list) {
            if (!a.alive || a.zone < 0 || a.zone >= visible.length) {
                continue;
            }
            boolean wake = visible[a.zone];
            if (!wake && a.team >= 0) {                 // .worryobj par l'equipe alertee
                wake = a.team < teamWork.length && teamWork[a.team].seenBy >= 0;
            }
            if (wake) {
                a.worry |= 127;                        // or.b #127,ShotT_Worry_b(a0)
            }
        }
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

    /** Verrous de portes tenus par les aliens encore en vie (Anim_DoorAndLiftLocks_l). */
    public int doorLocks() {
        long locks = 0;
        for (Alien a : list) {
            if (a.alive && a.zone >= 0 && a.hitPoints != 0) {
                locks |= a.doorsHeld & 0xFFFFFFFFL;
            }
        }
        return (int) ((locks >>> 16) & 0xFFFF);        // DoorRoutine lit le long en MOT
    }

    /**
     * DOALLANIMS + JUMPALIENANIM : avance la frame d'animation de chaque alien une frame sur
     * CINQ, déclenche l'action (morsure/tir) et signale la fin de boucle.
     */
    private void doAllAnims() {
        thisTime--;                                    // subq.b #1,thistime
        if (thisTime > 0) {
            return;
        }
        thisTime = 5;                                  // move.b #5,thistime
        for (Alien a : list) {
            // tst.b ShotT_Worry_b(a0) ; beq.s doneobj2 — un alien qui ne pense pas ne s'anime
            // pas non plus.
            if (!a.alive || a.zone < 0 || a.worry == 0) {
                continue;
            }
            int which = a.whichAnim;
            if (which > 3) {
                continue;
            }
            int opt = switch (which) {                 // 0 marche, 1 attaque, 2 touché, 3 mort
                case 1 -> 8;
                case 2 -> 9;
                case 3 -> 10;
                default -> 0;
            };
            a.wsView = opt;                            // move.b d0,2(a5)
            List<Database.AlienFrame> frames = animFrames(a.type, opt);
            if (frames == null || frames.isEmpty()) {
                continue;
            }
            int d1 = a.timer2;
            Database.AlienFrame f = frames.get(Math.min(Math.max(d1, 0), frames.size() - 1));
            if (f.sfx() != 0 && sfx != null) {       // move.b 5(a6,d1.w),d0 ; subq #1 ; Aud_SampleNum_w
                // hires.s:6109 : volume 80, identifiant = le POINT du monstre, et non son
                // rang — les deux different pour tous les monstres du jeu.
                sfx.id = a.point;                  // move.w (a0),IDNUM
                sfx.notIfPlaying = false;          // clr.b notifplaying
                sfx.at(f.sfx() - 1, 80, a.x, a.z);
            }
            if (f.action() != 0) {                       // action sur cette frame
                a.wsAction = (a.wsAction + 1) & 0xFF;  // add.b #1,(a5)
                a.wsSpecial = d1 & 0xFF;               // move.b d2,1(a5)
            }
            int d2 = s16(d1 + 1);                      // addq #1,d2
            if (f.special() != 0) {                      // commande « spéciale » de la frame
                int d3 = f.special() & 63;               // and.w #63,d3
                int cmd = (f.special() & 0xFFFF) >>> 6;  // lsr.w #6,d0
                if (cmd < 2) {                         // .storeval
                    a.wsCount = d3 & 0xFF;
                } else if (cmd == 2) {                 // .randval : saute d'un nombre au hasard
                    int r = nav.rand();
                    d3 = d3 == 0 ? 0 : (r % d3) & 0xFFFF;
                    a.wsCount = d3 & 0xFF;
                } else {                               // décompte : reboucle tant qu'il reste
                    a.wsCount = (a.wsCount - 1) & 0xFF;
                    if (a.wsCount != 0) {
                        d2 = d3 & 0xFFFF;
                    }
                }
            }
            // Terminateur : le gfx négatif clôt l'animation, on repart à 0.
            if (d2 >= frames.size() || frames.get(d2).gfx() < 0) {
                a.wsFinished = true;                   // st 3(a5)
                d2 = 0;
            }
            a.timer2 = d2;
        }
    }

    private List<Database.AlienFrame> animFrames(int type, int opt) {
        Database.AlienDef def = glf == null ? null : glf.alien(type);
        if (def == null || def.anims() == null || opt < 0 || opt >= def.anims().size()) {
            return null;
        }
        return def.anims().get(opt);
    }

    // ============================================================ ItsAnAlien

    /** ItsAnAlien : charge les paramètres de la définition puis lance l'IA. */
    private void itsAnAlien(Alien a, PlayerSim player) {
        // ItsAnAlien (newaliencontrol.s:131) : rien a faire tant que l'alien n'est pas INQUIET.
        // Le drapeau se CONSOMME — seuls les bits bas sont effaces — et updateWorry le repose a
        // chaque frame tant que le joueur est en vue de la zone ou que l'equipe est alertee.
        if (a.worry == 0) {                            // tst.b ShotT_Worry_b(a0) ; bne .worry_about
            return;                                    // rts
        }
        a.worry &= 0x80;                               // and.b #$80,ShotT_Worry_b(a0)
        stepUp = 32 * 256;                             // move.l #32*256,StepUpVal
        stepDown = 32 * 256;
        if (a.zone < 0 || a.zone >= lvl.zones.length) {
            return;
        }
        zonePtr = a.zone;                              // Obj_ZonePtr_l
        Database.AlienDef def = glf == null ? null : glf.alien(a.type);
        if (def == null) {
            return;
        }
        // ALIENBRIGHT (newaliencontrol.s:36) : la table est lue puis NEGEE. Seul un resultat
        // strictement negatif (donc un GLFT_AlienBrights positif) allume la torche.
        alienBright = s16(-def.bright());
        Database.Shoot sh = glf.alienShot(a.type);
        shotYOff = sh == null ? 0 : (((sh.bulletType() << 16) | (sh.delay() & 0xFFFF)) << 7);
        shotOffMult = sh == null ? 0 : s16(s16(-sh.sfx()) << 2);
        thingHeight = def.height() << 7;                 // asl.l #7 ; thingheight
        auxObj = def.auxiliary();
        vecObj = def.gfxType() & 0xFF;              // AI_VecObj_w = octet bas de AlienT_GFXType_w
        reactionTime = def.reactionTime();
        defaultMode = def.defaultBehaviour();
        responseMode = def.responseBehaviour();
        retreatMode = def.retreatBehaviour();
        followupMode = def.followupBehaviour();
        prowlSpeed = def.defaultSpeed();
        responseSpeed = def.responseSpeed();
        retreatSpeed = def.retreatSpeed();
        followupSpeed = def.followupSpeed();
        followupTimer = def.followupTimeout();
        // diststowall (NewaliencontrolData.java:18) : {0,40} {1,80} {2,160} indexé par la carrure.
        int girth = Math.max(0, Math.min(2, def.girth()));
        awayFromWall = girth;
        extLen = girth == 0 ? 40 : (girth == 1 ? 80 : 160);
        aiMainRoutine(a, player);
    }

    private int shotYOff, shotOffMult;

    /** AI_MainRoutine : dispatch selon EntT_CurrentMode_b. */
    private void aiMainRoutine(Alien a, PlayerSim p) {
        a.ownBright = -20;                             // move.w #-20,2(a0)
        int mode = (byte) a.mode;
        if (mode < 1) {
            doDefault(a, p);
        } else if (mode == 1) {
            doResponse(a, p);
        } else if (mode < 3) {
            doFollowup(a, p);
        } else if (mode == 3) {
            // ai_DoRetreat : rts (la retraite n'existe pas dans le jeu final)
        } else if (mode == 5) {
            doDie(a);
        } else {
            doTakeDamage(a, p);
        }
    }

    private void doDefault(Alien a, PlayerSim p) {
        if (defaultMode < 1) {
            prowlRandom(a, p);
        } else if (defaultMode == 1) {
            prowlRandomFlying(a, p);
        }
    }

    private void doResponse(Alien a, PlayerSim p) {
        if (responseMode < 1) {
            charge(a, p, false);
        } else if (responseMode == 1) {
            charge(a, p, true);
        } else if (responseMode < 3) {
            attackWithGun(a, p, false);
        } else if (responseMode == 3) {
            chargeFlying(a, p, false);
        } else if (responseMode < 5) {
            chargeFlying(a, p, true);
        } else if (responseMode == 5) {
            attackWithGun(a, p, true);
        }
    }

    private void doFollowup(Alien a, PlayerSim p) {
        if (followupMode < 1) {
            pauseBriefly(a, p);
        } else if (followupMode == 1) {
            approach(a, p, false, false);
        } else if (followupMode < 3) {
            approach(a, p, true, false);
        } else if (followupMode == 3) {
            approach(a, p, false, true);
        } else if (followupMode < 5) {
            approach(a, p, true, true);
        }
    }

    // ============================================================ patrouille

    private void prowlRandomFlying(Alien a, PlayerSim p) {
        stepDown = 1000 * 256;
        flyABit = true;
        prowlFly(a, p);
    }

    private void prowlRandom(Alien a, PlayerSim p) {
        flyABit = false;
        stepDown = 30 * 256;
        prowlFly(a, p);
    }

    /** ai_ProwlFly (Ai.java:423) : le coeur de la patrouille. */
    private void prowlFly(Alien a, PlayerSim p) {
        stepUp = 20 * 256;
        if (a.damageTaken != 0) {
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        doWalkAnim(a, p);

        // Ennui : si l'alien ne s'éloigne pas de l'endroit mémorisé, il finit par changer de but.
        int d1 = a.borX;
        int d2 = a.borZ;
        int d3 = s16(a.x);
        int d4 = s16(a.z);
        int d5 = d3;
        int d6 = d4;
        d3 = s16(d3 - d1);
        if (s16(d3) < 0) {
            d3 = s16(-s16(d3));
        }
        d4 = s16(d4 - d2);
        if (s16(d4) < 0) {
            d4 = s16(-s16(d4));
        }
        d4 = s16(d4 + d3);
        if (s16(d4) >= 50) {                           // il a bougé : on mémorise
            a.borX = d5;
            a.borZ = d6;
            a.borTimer = 100;
        } else {
            a.borTimer = s16(a.borTimer - 1);
            if (a.borTimer <= 0) {                     // il tourne en rond : nouveau but au hasard
                getRoomCPt(a);
                randomReachableCPt(a);                 // pose EntT_TargetControlPoint_w
                a.borTimer = 50;                       // .okaway2 : move.w #50,(a1)
            }
        }

        // Le bruit du joueur attire : on vise SON point de contrôle.
        if (p.noiseVol != 0) {
            int d1b = playerCPt(p);
            int d0 = nav.nextCPt(a.currentCPt, d1b, flyABit);
            if ((byte) d0 == Nav.NO_WAY) {
                d0 = a.currentCPt;
            }
            a.targetCPt = d0;
        }

        // Souvenir d'équipe, puis souvenir personnel : « le joueur était par là ».
        boolean seen = false;
        if ((byte) a.team >= 0 && a.team < teamWork.length) {
            Work tw = teamWork[a.team];
            if (tw.seenBy >= 0) {
                if (s16(a.point) == s16(tw.seenBy)) {      // move.w (a0),d0 ; cmp.w AI_WorkT_SeenBy_w(a2),d0
                    tw.seenBy = -1;
                } else {
                    Work w = work[a.index];
                    w.damageDone = 0;                  // move.w #0,AI_WorkT_DamageDone_w(a1)
                    w.damageTaken = 0;                 // move.w #0,AI_WorkT_DamageTaken_w(a1)
                    // move.l (a2),(a1) ... move.l 12(a2),12(a1) : le bloc d'equipe ENTIER, ce qui
                    // recouvre aussi SeenBy et les deux mots de degats juste remis a zero.
                    w.lastX = tw.lastX;
                    w.lastY = tw.lastY;
                    w.lastZone = tw.lastZone;
                    w.lastCPt = tw.lastCPt;
                    w.seenBy = tw.seenBy;
                    w.damageDone = tw.damageDone;
                    w.damageTaken = tw.damageTaken;
                    a.targetCPt = w.lastCPt;
                    w.lastZone = -1;
                    seen = true;
                }
            }
        }
        if (!seen) {
            Work w = work[a.index];
            w.damageDone = 0;
            w.damageTaken = 0;
            if (w.lastZone >= 0) {
                a.targetCPt = w.lastCPt;
                w.lastZone = -1;
            }
        }

        // .not_seen : prochain saut vers le but
        int d0 = nav.nextCPt(a.currentCPt, a.targetCPt, flyABit);
        boolean yesRand;
        if ((byte) d0 == Nav.NO_WAY) {
            yesRand = true;
        } else if (flyABit) {
            yesRand = false;
        } else {
            yesRand = nav.onlySee;
        }
        if (yesRand) {
            d0 = randomReachableCPt(a);                // .yes_rand : d0 = le dernier GetNextCPt
        }
        middleCPt = d0;

        newx = nav.x(d0);
        newz = nav.z(d0);
        // Frétillement pseudo-aléatoire autour du point (pour ne pas marcher en file indienne),
        // tire du POINT de l'alien ; le cosinus est lu 2048 OCTETS plus loin, un quart de tour
        // (source_4000/airoutine.s:565-580, exe $4176ac-$4176de ; ai.s:527-542).
        int w = setw(0, s16(d0 << 2) + s16(a.point)); // asl.w #2,d0 ; add.w (a0),d0
        w = muls(w, 0x1347) & 4095;                    // muls #$1347,d0 ; and.w #4095,d0
        int wobX = sinCos.value(w * 2) << 4;           // move.w (a1,d0.w*2),d1 ; ext.l ; asl.l #4
        int wobZ = sinCos.value(w * 2 + 2048) << 4;    // move.l #SineTable+2048,a1 ; move.w (a1,d0.w*2),d2
        newx = s16(newx + (wobX >> 16));
        newz = s16(newz + (wobZ >> 16));

        oldx = a.x;
        oldz = a.z;
        speed = 0;
        if (doAction != 0) {
            int d2b = setw(0, doAction & 0xFF);
            d2b = setw(d2b, d2b << 2);
            speed = s16(muls(d2b, prowlSpeed));
        }
        range = 40;
        int y = s16(a.height) << 7;
        y -= thingHeight >> 1;
        newy = y;
        oldy = y;
        stoodInTop = a.upperZone;
        gotThere = false;
        headTowardsAng();
        a.angle = angRet;

        if (gotThere) {
            a.currentCPt = middleCPt;
            if ((short) middleCPt == (short) a.targetCPt) {
                a.targetCPt = randomCPt();             // arrivé : nouveau but au hasard
            }
        }

        // .notnextcpt : une entite sur le chemin et il ne bouge pas (source_4000/airoutine.s:639-655,
        // exe $4177aa-$4177f6 ; ai.s:598-613).
        if (doCollision(a, p)) {                       // jsr Collision ; tst.b hitwall  exe $4177bc
            newx = oldx;                               // move.w oldx,newx
            newz = oldz;                               // move.w oldz,newz ; bra .hitathing
        } else {
            moveAlien(a);                              // clr.b wallbounce ; jsr MoveObject  exe $4177ec
        }
        copyAuxZone(a);                                // .hitathing                    exe $4177fe
        // Un volant garde son altitude : elle est sauvee AVANT ai_GetRoomStats, qui la recale
        // sur le sol, et rendue avant ai_FlyToCPTHeight (source_4000/airoutine.s:665-672,
        // exe $417810-$417826 ; ai.s:624-631).
        int saved = a.height;                          // move.w 4(a0),-(a7)            exe $417810
        getRoomStats(a);                               // bsr GETROOMSTATS              exe $417814
        int d0h = saved;                               // move.w (a7)+,d0               exe $417818
        if (flyABit) {                                 // tst.b FLYABIT ; beq.s .noflymove
            a.height = d0h;                            // move.w d0,4(a0)               exe $417822
            flyToCPtHeight(a);                         // bsr FLYTOCPTHEIGHT            exe $417826
        }
        doTorch(a);

        a.mode = 0;
        lookForPlayer(a, p);
        a.whichAnim = 0;
        if (a.seePlayer && checkInFront(a, p) != 0) {
            a.timer1 = s16(a.timer1 - tempFrames);     // sub.w d0,ObjTimer(a0) ; bgt.s .notreacted
            if (a.timer1 > 0) {
                a.angle = s16(a.angle + animFacing);   // .notreacted
                return;
            }
            // Dans le noir, retour a .nosee, qui REARME le delai de reaction : un seul tirage par
            // periode (source_4000/airoutine.s:689-691, exe $417858-$41785e ; ai.s:649-651).
            if (checkForDark(a, p) != 0) {             // bsr CHECKFORDARK ; tst.b d0 ; beq.s .nosee
                boolean attack;
                if (flyABit || responseMode == 2 || responseMode == 5) {
                    attack = true;
                } else {
                    attack = checkAttackOnGround(a, p) != 0;
                }
                if (attack) {
                    a.timer2 = 0;
                    a.mode = 1;
                    a.whichAnim = 1;
                    a.angle = s16(a.angle + animFacing);
                    return;
                }
                storePlayerPosition(a, p);             // il le voit mais ne peut pas l'atteindre
            }
        }
        a.timer1 = reactionTime;                       // .nosee : move.w REACTIONTIME,ObjTimer(a0)
        a.angle = s16(a.angle + animFacing);
    }

    /**
     * Tire un point de contrôle au hasard, en cherchant jusqu'à 8 fois un but ATTEIGNABLE
     * (.try_again, source_4000/airoutine.s ; ai.s:376-410 et 491-519, = exe).
     *
     * <p>Le but est ecrit dans {@code EntT_TargetControlPoint_w} a chaque essai, et la boucle
     * rend dans d0 le resultat du DERNIER GetNextCPt. Apres huit echecs le but reste donc le
     * dernier point essaye (le « + 1 » n'est calcule que pour l'essai suivant) et d0 vaut le
     * point courant ou $7f.
     */
    private int randomReachableCPt(Alien a) {
        int d1 = randomCPt();                          // jsr GetRand ; divs ; swap d1
        int d0 = 0;
        for (int d7 = 7; d7 >= 0; d7--) {              // move.w #7,d7
            a.targetCPt = d1;                          // .try_again : move.w d1,TargCPt(a0)
            d0 = nav.nextCPt(a.currentCPt, d1, flyABit); // jsr GetNextCPt
            if ((short) d0 != (short) a.currentCPt && (byte) d0 != Nav.NO_WAY) {
                return d0;                             // bne.s .okaway2
            }
            d1 = s16(a.targetCPt + 1);                 // .plus_again
            if (d1 >= nav.count) {                     // cmp.w NumCPts,d1 ; blt .no_bin
                d1 = 0;
            }
        }                                              // dbra d7,.try_again
        return d0;
    }

    /**
     * Un point de controle au hasard (ai.s:590) : {@code GetRand}, puis le RESTE de la division
     * par le nombre de points — l'original le lit par {@code divs.w} + {@code swap}.
     *
     * <p>Ce reste etait pris sur le resultat de {@link M68k#divs}, qui ne rend QUE le quotient :
     * le mot fort valait donc toujours zero et TOUS les aliens visaient le point 0. De la leur
     * regroupement au meme endroit, et les embuscades derriere une porte.
     */
    private int randomCPt() {
        int d0 = nav.rand();
        int d1 = setw(0, d0);                          // moveq #0,d1 ; move.w d0,d1
        return divsRem(d1, nav.count == 0 ? 1 : nav.count) & 0xFFFF;
    }

    private int playerCPt(PlayerSim p) {
        if (p.zone < 0 || p.zone >= zoneCPt.length) {
            return 0;
        }
        return p.stoodInTop ? zoneUpperCPt[p.zone] : zoneCPt[p.zone];
    }

    // =============================================================== réponse

    private void charge(Alien a, PlayerSim p, boolean side) {
        flyABit = false;
        toSide = side;
        stepDown = 30 * 256;
        chargeCommon(a, p, false);
    }

    private void chargeFlying(Alien a, PlayerSim p, boolean side) {
        flyABit = true;
        toSide = side;
        stepDown = 1000 * 256;
        chargeCommon(a, p, true);
    }

    /** ai_ChargeCommon / ai_ChargeFlyingCommon : il fonce sur le joueur et le mord au contact. */
    private void chargeCommon(Alien a, PlayerSim p, boolean flying) {
        if (a.damageTaken != 0) {
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        doAttackAnim(a, p);

        boolean noMunch = checkTeleport(a, p);
        if (!noMunch) {
            newx = s16(p.xOff >> 16);
            newz = s16(p.zOff >> 16);
            oldx = a.x;
            oldz = a.z;
            if (toSide) {
                runAround(a, p);
            }
            speed = s16(muls(responseSpeed, tempFrames));
            range = 160;
            int y = (s16(a.height) << 7) - (thingHeight >> 1);
            newy = y;
            oldy = y;
            stoodInTop = a.upperZone;
            gotThere = false;
            headTowardsAng();
            // 1er test : a-t-on touché quelque chose (= le joueur) ? 2e : un obstacle ?
            if (doCollision(a, p)) {
                newx = oldx;
                newz = oldz;
                gotThere = true;
            } else if (doCollision(a, p)) {
                newx = oldx;
                newz = oldz;
            } else {
                moveAlien(a);
                a.angle = angRet;
            }
            if (!flying) {
                copyAuxZone(a);                        // .hit_something (ai.s:794) ; pas en vol
            }
        }

        if (!noMunch && gotThere && doAction != 0) {   // .no_munch : la morsure
            int d0 = setw(0, (doAction & 0xFF) << 1);
            p.damageTaken = (p.damageTaken + d0) & 0xFF;   // add.b : un octet qui deborde
        }
        // Seule la charge au SOL pousse le joueur : la charge volante s'arrete a l'add.b
        // (ai.s:809-818 contre ai.s:1231-1238, = exe).
        if (!flying && !noMunch && gotThere && doAction != 0) {
            int dx = divs(s16(s16(newx) - s16(oldx)), tempFrames);
            p.impactX = s16(p.impactX + dx);
            int dz = divs(s16(s16(newz) - s16(oldz)), tempFrames);
            p.impactZ = s16(p.impactZ + dz);
        }

        storePlayerPosition(a, p);
        if (flying) {
            int saved = a.height;
            getRoomStats(a);
            a.height = saved;
            getRoomCPt(a);
            flyToPlayerHeight(a, p);
        } else {
            getRoomStats(a);
            getRoomCPt(a);
        }
        doTorch(a);
        lookForPlayer(a, p);
        a.mode = 0;
        if (a.seePlayer && checkInFront(a, p) != 0) {
            boolean attack = flyABit || checkAttackOnGround(a, p) != 0;
            if (attack) {
                a.angle = s16(a.angle + animFacing);
                a.mode = 1;
                a.whichAnim = 1;
                return;
            }
        }
        a.whichAnim = 0;
        a.timer2 = 0;
        a.angle = s16(a.angle + animFacing);
    }

    /** RunAround (Newaliencontrol.java:790) : décale la cible sur le côté du joueur. */
    private void runAround(Alien a, PlayerSim p) {
        int d0 = s16(s16(oldx) - s16(newx));
        d0 = M68k.asrw(d0, 1);
        int d1 = s16(s16(oldz) - s16(newz));
        d1 = M68k.asrw(d1, 1);
        int d2 = s16(a.x - s16(p.snapXOff >> 16));
        int d3 = s16(a.z - s16(p.snapZOff >> 16));
        d2 = muls(d2, sinCos.cos(p.angPos));
        d3 = muls(d3, sinCos.sin(p.angPos));
        if (d2 - d3 >= 0) {
            d0 = s16(-s16(d0));
            d1 = s16(-s16(d1));
        }
        newx = s16(newx - s16(d1));
        newz = s16(newz + s16(d0));
    }

    /** ai_AttackWithGun(Flying) + ai_AttackCommon : prépare le tir puis attaque. */
    private void attackWithGun(Alien a, PlayerSim p, boolean flying) {
        flyABit = flying;
        Database.AlienDef def = glf.alien(a.type);
        Database.BulletDef b = def == null ? null : glf.bullet(def.bulletType());
        shotType = def == null ? 0 : def.bulletType();
        if (b == null) {
            return;
        }
        shotPower = b.hitDamage() & 0xFF;
        shotSpeed = 1 << (b.speed() & 31);               // bset d0,d1
        shotShift = s16(b.speed() - 1);
        if (b.hitScan() == 0) {
            attackWithProjectile(a, p, b);
        } else {
            attackWithHitScan(a, p, b);
        }
    }

    /** ai_AttackWithHitScan : il tire « instantanément », avec une chance de toucher. */
    private void attackWithHitScan(Alien a, PlayerSim p, Database.BulletDef b) {
        if (a.damageTaken != 0) {
            a.mode = 4;
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        doAttackAnim(a, p);

        newx = s16(p.xOff >> 16);
        newz = s16(p.zOff >> 16);
        oldx = a.x;
        oldz = a.z;
        range = -20;
        speed = 20;
        headTowardsAng();
        a.angle = angRet;

        storePlayerPosition(a, p);
        lookForPlayer(a, p);
        a.mode = 0;
        boolean canSee = false;
        if (a.seePlayer && checkInFront(a, p) != 0) {
            a.mode = 1;
            a.whichAnim = 1;
            a.angle = s16(a.angle + animFacing);
            canSee = true;
        }
        if (!canSee) {
            a.whichAnim = 0;
            a.timer2 = 0;
            a.timer1 = followupTimer;
            a.angle = s16(a.angle + animFacing);
            return;
        }

        if (doAction != 0) {
            // Chance de toucher : aléatoire pondéré par le carré de la distance à l'écran.
            int d0 = nav.rand() & 0x7fff;
            int dx = s16(a.x - s16(p.xOff >> 16));
            int dz = s16(a.z - s16(p.zOff >> 16));
            int d1 = muls(dx, dx) + muls(dz, dz);
            d1 = d1 >> 6;
            int d0l = ((short) d0) << 2;
            if (d0l > d1) {                            // touché
                p.damageTaken = (p.damageTaken + shotPower) & 0xFF; // add.b
                int ddx = s16(a.x - s16(p.snapXOff >> 16));
                int ddz = s16(a.z - s16(p.snapZOff >> 16));
                int d2 = muls(ddx, ddx) + muls(ddz, ddz);
                d2 = sqrt(d2) * 2;
                if (d2 == 0) {
                    d2 = 1;
                }
                p.impactX = s16(p.impactX - divs(muls(ddx, shotPower), d2));
                p.impactZ = s16(p.impactZ - divs(muls(ddz, shotPower), d2));
            } else {                                   // jsr SHOOTPLAYER1 ; .missed_player
                if (shots != null && shots.shootPlayer1(a, p)) { // l'impact part derriere
                    missedShots++;
                }
                exitFirst = true;                      // SHOOTPLAYER1 : st exitfirst (newaliencontrol.s:1076)
            }
        }

        newx = a.x;                                    // .no_shooty_thang
        newz = a.z;
        doTorch(a);
        if (finishedAnim) {
            a.whichAnim = 0;
            a.mode = 2;
            a.timer1 = followupTimer;
            a.timer2 = 0;
            a.angle = s16(a.angle + animFacing);
        }
    }

    /** ai_AttackWithProjectile : il crache un projectile (via le pool de tirs). */
    private void attackWithProjectile(Alien a, PlayerSim p, Database.BulletDef b) {
        if (a.damageTaken != 0) {
            a.mode = 4;
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        doAttackAnim(a, p);

        newx = s16(p.xOff >> 16);
        newz = s16(p.zOff >> 16);
        oldx = a.x;
        oldz = a.z;
        range = -20;
        speed = 20;
        headTowardsAng();
        a.angle = angRet;
        storePlayerPosition(a, p);

        if (doAction != 0 && fire != null) {
            fire.fireAtPlayer(a, p, shotType, shotSpeed, shotShift, shotYOff, shotOffMult);
        }

        newx = a.x;                                    // .no_shooty_thang
        newz = a.z;
        doTorch(a);
        if (finishedAnim) {
            a.whichAnim = 0;
            a.mode = 2;
            a.timer1 = followupTimer;
            a.timer2 = 0;
            a.angle = s16(a.angle + animFacing);
            return;
        }
        lookForPlayer(a, p);
        a.mode = 0;
        if (a.seePlayer && checkInFront(a, p) != 0) {
            a.whichAnim = 1;
            a.mode = 1;
            a.angle = s16(a.angle + animFacing);
            return;
        }
        a.whichAnim = 0;
        a.timer2 = 0;
        a.timer1 = followupTimer;
        a.angle = s16(a.angle + animFacing);
    }

    /** Branchement du tir d'alien (pool de projectiles) — posé par le jeu. */
    public interface AlienFire {
        void fireAtPlayer(Alien a, PlayerSim p, int bulletType, int speed, int shift,
                          int yOff, int offMult);
    }

    private AlienFire fire;

    public void setFire(AlienFire f) {
        this.fire = f;
    }

    // ================================================================= suivi

    /** ai_PauseBriefly : il souffle un instant après son attaque. */
    private void pauseBriefly(Alien a, PlayerSim p) {
        if (a.damageTaken != 0) {
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        a.timer2 = 0;
        doWalkAnim(a, p);
        a.timer1 = s16(a.timer1 - tempFrames);
        if (a.timer1 > 0) {
            a.angle = s16(a.angle + animFacing);
            return;
        }
        newx = a.x;
        newz = a.z;
        doTorch(a);
        lookForPlayer(a, p);
        a.mode = 0;
        if (a.seePlayer && checkInFront(a, p) != 0 && checkForDark(a, p) != 0) {
            a.whichAnim = 1;
            a.mode = 1;
            a.angle = s16(a.angle + animFacing);
            return;
        }
        a.whichAnim = 0;
        a.angle = s16(a.angle + animFacing);
    }

    /** ai_ApproachCommon : il revient vers le joueur sans charger. */
    private void approach(Alien a, PlayerSim p, boolean side, boolean flying) {
        flyABit = flying;
        toSide = side;
        stepDown = flying ? 1000 * 256 : 30 * 256;
        if (a.damageTaken != 0) {
            takeDamage(a, p);
            if (getOut) {
                return;
            }
        }
        doWalkAnim(a, p);

        boolean tel = checkTeleport(a, p);
        if (!tel) {
            oldx = a.x;
            oldz = a.z;
            newx = s16(p.xOff >> 16);
            newz = s16(p.zOff >> 16);
            if (toSide) {
                runAround(a, p);
            }
            speed = 0;
            if (doAction != 0) {
                int d2 = setw(0, (doAction & 0xFF) << 2);
                speed = s16(muls(d2, followupSpeed));
            }
            range = 160;
            int y = (s16(a.height) << 7) - (thingHeight >> 1);
            newy = y;
            oldy = y;
            stoodInTop = a.upperZone;
            gotThere = false;
            headTowardsAng();
            if (doCollision(a, p)) {
                newx = oldx;
                newz = oldz;
                gotThere = true;
            } else if (doCollision(a, p)) {
                newx = oldx;
                newz = oldz;
            } else {
                moveAlien(a);
                a.angle = angRet;
            }
            copyAuxZone(a);                            // .hit_something (ai.s:1460)
        }

        storePlayerPosition(a, p);
        if (flyABit) {
            flyToPlayerHeight(a, p);
        }
        int saved = a.height;
        getRoomStats(a);
        if (flyABit) {
            a.height = saved;
        }
        getRoomCPt(a);
        doTorch(a);
        a.mode = 0;
        if (!flyABit && checkAttackOnGround(a, p) == 0) {
            a.whichAnim = 0;
            a.angle = s16(a.angle + animFacing);
            return;
        }
        lookForPlayer(a, p);
        if (a.seePlayer && checkInFront(a, p) != 0) {
            a.mode = 2;
            a.timer1 = s16(a.timer1 - tempFrames);
            if (a.timer1 <= 0 && checkForDark(a, p) != 0) {
                a.mode = 1;
                a.timer2 = 0;
                a.whichAnim = 1;
                a.angle = s16(a.angle + animFacing);
                return;
            }
        }
        a.whichAnim = 0;
        a.angle = s16(a.angle + animFacing);
    }

    // =========================================================== dégâts/mort

    /** ai_DoTakeDamage : il encaisse, tourné vers le joueur, puis repart. */
    private void doTakeDamage(Alien a, PlayerSim p) {
        doWalkAnim(a, p);
        int saved = a.height;
        getRoomStatsStill(a);
        if (defaultMode >= 1) {
            a.height = saved;                          // les volants gardent leur altitude
        }
        if (finishedAnim) {
            a.mode = 0;
            a.whichAnim = 0;
            a.timer2 = 0;
        }
        doTorch(a);                                    // .still_hurting
        copyAuxZone(a);                                // ai.s:60
        newx = s16(p.xOff >> 16);
        newz = s16(p.zOff >> 16);
        oldx = a.x;
        oldz = a.z;
        range = -20;
        speed = 20;
        headTowardsAng();
        a.angle = s16(angRet + animFacing);
    }

    /** ai_DoDie : il joue sa mort, puis l'emplacement est rendu. */
    private void doDie(Alien a) {
        doWalkAnimNoPlayer(a);
        getRoomStatsStill(a);
        if (finishedAnim) {
            a.alive = false;                           // FREE_ENT
            a.zone = -1;
        }
        a.hitPoints = 0;
        copyAuxZone(a);                                // .still_dying (ai.s:104)
    }

    /**
     * {@code .no_copy_in} : tant que l'auxiliaire n'est pas libre, il suit la zone du monstre
     * ({@code tst.w 12-64(a0) ; blt.s .nocopyin ; move.w 12(a0),12-64(a0)}).
     */
    private static void copyAuxZone(Alien a) {
        if (a.auxZone >= 0) {
            a.auxZone = a.zone;
        }
    }

    /**
     * ai_TakeDamage : les dégâts encaissés depuis la dernière frame. Trois issues : il meurt,
     * il riposte (3 fois sur 4) ou il recule en jouant l'animation « touché ».
     */
    private void takeDamage(Alien a, PlayerSim p) {
        getOut = false;
        int d0 = a.damageTaken & 0xFF;
        // add.w d0,(a2) : a2 = AI_DamagePtr_l, le cumul PERMANENT — surtout pas le workspace
        // de ronde, que ai_ProwlFly efface a chaque frame.
        damageAccum[a.index] = s16(damageAccum[a.index] + d0);
        d0 = M68k.asrw(setw(0, damageAccum[a.index]), 2); // asr.w #2 : divisé par 4
        int d1 = a.hitPoints & 0xFF;
        a.damageTaken = 0;
        if (s16(d1) <= s16(d0)) {
            justDied(a);
            return;
        }
        a.timer1 = 0;
        a.timer2 = 0;
        if ((nav.rand() & 3) != 0) {                   // riposte : il charge le joueur
            a.wsSpecial = 0xFF;
            a.mode = 1;
            a.timer2 = 0;
            a.timer1 = 0;
            a.whichAnim = 1;
            oldx = a.x;
            oldz = a.z;
            newx = s16(p.xOff >> 16);
            newz = s16(p.zOff >> 16);
            speed = 100;
            range = -20;
            headTowardsAng();
            a.angle = angRet;
            getOut = true;
            return;
        }
        a.mode = 4;                                    // il accuse le coup
        a.whichAnim = 2;
        a.wsSpecial = 0xFF;
        getOut = true;
    }

    /**
     * ai_JustDied : l'alien meurt. Son {@code SplatType} dit ce qu'il laisse — soit une GERBE DE
     * MORCEAUX (une definition de projectile « Splutch », qui retombe avec sa gravite), soit,
     * au-dela de NUM_BULLET_DEFS, des aliens PLUS PETITS qui prennent sa place.
     */
    private void justDied(Alien a) {
        a.hitPoints = 0;
        if (messages != null && a.displayText >= 0 && levelMessages != null
                && a.displayText < levelMessages.size()) {
            messages.push(levelMessages.get(a.displayText));   // ai_JustDied : .no_text
        }
        Database.AlienDef def = glf == null ? null : glf.alien(a.type);
        int splat = def == null ? -1 : (def.splatType() & 0xFF);
        if (splat >= 0 && splat < 20) {                // cmp.b #NUM_BULLET_DEFS ; blt .go_splutch
            if (shots != null) {
                shots.explodeIntoBits(splat, 8, a.x, a.z, a.height, a.zone, a.upperZone,
                        a.impactX, a.impactZ);      // move.l EntT_ImpactX_w(a0),d0
            }
        } else if (splat >= 20) {
            spawnSmaller(a, splat - 20);               // sub.b #NUM_BULLET_DEFS
        }
        a.mode = 5;
        a.whichAnim = 3;
        a.timer2 = 0;
        a.wsSpecial = 0xFF;
        getOut = true;
    }

    /** Nombre de coups au but encaisses par les monstres (diagnostic/validation). */
    public int hits;

    /**
     * Les trois aliens plus petits qu'un gros laisse en mourant (ai_JustDied, .spawn_loop) :
     * memes position, zone et angle, points de vie de LEUR definition, sans equipe.
     */
    private void spawnSmaller(Alien parent, int type) {
        Database.AlienDef def = glf == null ? null : glf.alien(type);
        if (def == null) {
            return;
        }
        // ai.s:208-259 (= exe) : trois essais d'engendrement (d7 = 2), mais DIX emplacements
        // examines au total (d3 = 9, jamais remis) et SEULEMENT dans le pool. Un emplacement
        // est libre si sa zone est negative OU si ses points de vie sont nuls (un engendre en
        // train de mourir). Apres un engendrement on reteste le MEME emplacement.
        int k = 0;                                     // move.l AI_OtherAlienDataPtrs_vl,a2 ; NEXT_OBJ a2
        int d3 = 9;                                    // move.w #9,d3
        for (int d7 = 2; d7 >= 0; d7--) {              // move.w #2,d7 ... dbra d7,.spawn_loop
            while (true) {                             // .find_one_free
                if (k >= pool.size()) {
                    return;                            // (au-dela du pool : rien n'est porte)
                }
                Alien a = pool.get(k);
                if (a.zone < 0 || (a.hitPoints & 0xFF) == 0) {
                    break;                             // blt.s / beq.s .found_one_free
                }
                k++;                                   // adda.w #ENT_NEXT_2,a2
                if (--d3 < 0) {                        // dbra d3,.find_one_free
                    return;                            // bra .cant_shoot
                }
            }
            Alien a = pool.get(k);                     // .found_one_free
            a.alive = true;
            a.hitPoints = def.hitPoints() & 0xFF;      // move.b AlienT_HitPoints_w+1(a4),EntT_HitPoints_b(a2)
            a.type = type;                             // move.b Anim_SplatType_w,EntT_Type_b(a2)
            a.displayText = -1;                        // move.b #-1,EntT_DisplayText_w(a2) : mot negatif
            a.x = parent.x;                            // move.l d0,(a1,d4.w*8)
            a.z = parent.z;                            // move.l d1,4(a1,d4.w*8)
            a.height = parent.height;                  // move.w 4(a0),4(a2)
            a.zone = parent.zone;                      // move.w ObjT_ZoneID_w(a0),ObjT_ZoneID_w(a2)
            a.auxZone = -1;                            // move.w #-1,ObjT_ZoneID_w+ENT_PREV(a2)
            a.currentCPt = parent.currentCPt;
            a.targetCPt = parent.currentCPt;
            a.team = -1;                               // move.b #-1,EntT_TeamNumber_b
            a.angle = parent.angle;
            a.mode = 0;
            a.whichAnim = 0;
            a.timer2 = 0;
            a.damageTaken = 0;
            a.timer1 = 0;
            a.impactX = 0;                             // move.w #0,EntT_ImpactX_w(a2)
            a.impactZ = 0;                             // move.w #0,EntT_ImpactZ_w(a2)
            a.doorsHeld = parent.doorsHeld;
            a.upperZone = parent.upperZone;            // move.b ShotT_InUpperZone_b(a0),...(a2)
            // Ni AI_Damaged_vw, ni le workspace d'animation, ni ObjT_SeePlayer_b, ni
            // EntT_VelocityY_w ne sont touches : l'emplacement garde ceux de son occupant precedent.
        }
    }

    /** Dégâts infligés par le joueur (appelé par le vol des balles). */
    /** Le cumul permanent d'un monstre (AI_Damaged_vw) : il meurt quand pv &lt;= cumul/4. */
    public int damageAccum(Alien a) {
        return a.index >= 0 && a.index < damageAccum.length ? damageAccum[a.index] : 0;
    }

    public void hit(Alien a, int power) {
        a.damageTaken = (a.damageTaken + power) & 0xFF;
        hits++;
    }

    // ============================================================== services

    /** ai_DoAttackAnim (= ai_DoWalkAnim) : choisit la frame à dessiner et son action. */
    private void doWalkAnim(Alien a, PlayerSim p) {
        doAttackAnim(a, p);
    }

    private void doWalkAnimNoPlayer(Alien a) {
        doAttackAnim(a, null);
    }

    /**
     * Harnais : pose ce que {@link #itsAnAlien} aurait pose pour ce monstre, puis joue la
     * queue d'animation seule.
     *
     * <p>Le jeu n'appelle jamais ceci ; l'oracle {@code alienanim} s'en sert pour eprouver la
     * routine image par image, sans avoir a faire vivre tout un niveau.
     */
    void animateForCheck(Alien a, PlayerSim p, int quelAux) {
        Database.AlienDef def = glf.alien(a.type);
        vecObj = def.gfxType() & 0xFF;
        auxObj = quelAux;
        doAttackAnim(a, p);
    }

    /** Le type de dessin du monstre en cours ({@code AI_VecObj_w}). */
    int vecObj() {
        return vecObj;
    }

    /** La definition d'objet accrochee au monstre en cours ({@code AUXOBJ}). */
    int auxObj() {
        return auxObj;
    }

    /** {@code ai_AnimFacing_w} : l'increment d'angle que l'image d'un modele impose. */
    int animFacing() {
        return animFacing;
    }

    /** {@code ai_DoAction_b} : l'action que l'image reclame (mordre, tirer). */
    int doAction() {
        return doAction;
    }

    /** {@code ai_FinishedAnim_b} : vrai si l'animation vient de boucler. */
    boolean finishedAnim() {
        return finishedAnim;
    }

    void doAttackAnim(Alien a, PlayerSim p) {
        int opt = a.wsView;
        if (opt == 0 && vecObj != 1 && p != null) {
            opt = viewpointToDraw(a, p) * 2;           // marche : 4 vues (face, droite, dos, gauche)
        }
        List<Database.AlienFrame> frames = animFrames(a.type, opt);
        int d1 = a.timer2;
        if ((byte) a.wsSpecial >= 0) {                 // frame forcée par le pilote d'animation
            d1 = a.wsSpecial & 0xFF;
        }
        a.wsSpecial = 0xFF;                            // st 1(a5)
        doAction = a.wsAction;                         // move.b (a5),ai_DoAction_b
        a.wsAction = 0;
        finishedAnim = a.wsFinished;
        a.wsFinished = false;
        if (frames == null || frames.isEmpty()) {
            return;
        }
        Database.AlienFrame f = frames.get(Math.min(Math.max(d1, 0), frames.size() - 1));
        a.drawn = true;                                  // les octets de dessin existent
        a.sheet = f.gfx();
        int d0 = f.frame();                              // octet signé : négatif = image miroir
        a.flip = d0 <= 0;
        if (d0 <= 0) {
            d0 = -d0;
        }
        a.frame = d0 - 1;
        animFacing = 0;
        if (vecObj == 1) {
            animFacing = f.word2();                      // modèle vectoriel : incrément d'angle
        } else {
            a.drawWord2 = f.word2();
        }
        // FREE_ENT_2 a0,ENT_PREV : l'entite auxiliaire est LIBEREE a chaque passage, et remplie
        // seulement si la definition en a une (AUXOBJ >= 0) et que la frame la demande (octet 8).
        a.auxFrame = -1;
        a.auxZone = -1;                                  // FREE_ENT_2 a0,ENT_PREV
        if (auxObj >= 0 && f.aux() >= 0) {               // move.w AUXOBJ,d3 ; blt .noaux
            a.auxZone = a.zone;                          // move.w 12(a0),12-64(a0)
            a.auxFrame = f.aux();
            a.auxX = s16(f.auxX()) * 2;                  // add.w d4,d4
            a.auxY = s16(f.auxY()) * 2;                  // add.w d5,d5
        }
    }

    /** ViewpointToDraw : quelle vue du monstre présenter à la caméra. */
    private int viewpointToDraw(Alien a, PlayerSim p) {
        int d3 = s16(a.angle - p.angPos) & SinCos.MASK;
        int d2 = sinCos.value(d3);
        d3 = sinCos.value(d3 + SinCos.COSINE_OFFSET);
        int d0 = -d3;
        int d4 = d2;
        if (d0 > 0) {                                  // face à la caméra
            if (d4 <= 0) {
                d4 = -d4;
                return d4 > d0 ? 3 : 0;
            }
            return d4 > d0 ? 1 : 0;
        }
        if (d4 <= 0) {
            return d0 > d4 ? 3 : 2;
        }
        d0 = -d0;
        return d4 > d0 ? 1 : 2;
    }

    /** AI_LookForPlayer1 : ligne de vue vers le joueur. */
    private void lookForPlayer(Alien a, PlayerSim p) {
        a.seePlayer = false;
        los.viewerTop = a.upperZone;
        los.targetTop = p.stoodInTop;
        los.viewerZone = zonePtr;
        los.targetZone = p.zone;
        los.viewerX = newx;
        los.viewerZ = newz;
        los.targetX = s16(p.xOff >> 16);
        los.targetZ = s16(p.zOff >> 16);
        los.targetY = s16(p.yOff >> 7);
        los.viewerY = s16(a.height);
        los.canItBeSeen();
        a.seePlayer = los.canSee;
    }

    /**
     * ai_DoTorch (ai.s:1867) : le monstre PORTE une lumiere. Elle n'existe que si
     * {@code GLFT_AlienBrights} de sa definition est STRICTEMENT POSITIF — le jeu fait
     * {@code neg.w d1} au chargement puis {@code bge .nobright}, donc un 0 ou un negatif
     * n'eclaire rien. Dans les donnees du jeu, seuls le « Droid » (10) et le « well ard
     * guard » (50) en portent une, et seul le second est pose dans les niveaux.
     *
     * <p>C'est la variante a CONE : la lumiere est orientee par l'angle courant du monstre.
     */
    private void doTorch(Alien a) {
        if (dynLight == null || alienBright >= 0) {    // move.w ALIENBRIGHT,d0 ; bge .nobright
            return;
        }
        dynLight.brightenAngle(alienBright, newx, newz, a.zone, a.angle & SinCos.MASK,
                s16(a.height) << 7);                   // move.w 4(a0),d3 ; ext.l ; asl.l #7
    }

    /** ai_CheckInFront : le joueur est-il dans le demi-plan devant l'alien ? */
    private int checkInFront(Alien a, PlayerSim p) {
        newx = a.x;
        newz = a.z;
        int d0 = s16(s16(p.snapXOff >> 16) - s16(newx));
        int d1 = s16(s16(p.snapZOff >> 16) - s16(newz));
        int d2 = a.angle & SinCos.MASK;
        int d3 = sinCos.value(d2);
        int d4 = sinCos.value(d2 + SinCos.COSINE_OFFSET);
        return muls(d0, d3) + muls(d1, d4) > 0 ? 0xFF : 0;
    }

    /**
     * ai_CheckForDark : dans une pièce sombre, le joueur peut passer inaperçu.
     *
     * <p>Le jeu compare le NUMERO DE POINT de l'alien, {@code (a0)}, au numero de zone du
     * joueur, {@code (a3)} avec a3 = Plr1_ZonePtr_l (source_4000/airoutine.s:1791-1795, exe
     * $418606-$418612 ; ai.s:1667-1671) : le tirage « noir » a donc lieu presque toujours, meme
     * dans la zone du joueur. C'est la regle de 1996.
     */
    private int checkForDark(Alien a, PlayerSim p) {
        if (s16(a.point) != s16(p.zone)) {            // move.w (a0),d0 ; cmp.w d1,d0 ; beq.s NOTINDARK
            int d0 = nav.rand() & 31;
            if (s16(d0) < s16(roomBright(p))) {
                return 0;                              // il est dans le noir
            }
        }
        return -1;
    }

    /** Plr1_RoomBright_w (Hires.java:2519) : luminosité moyenne de la pièce du joueur - 300. */
    private int roomBright(PlayerSim p) {
        if (p.zone < 0 || p.zone >= zoneBrights.length) {
            return 0;
        }
        int[] br = zoneBrights[p.zone];
        int[] border = zoneBorder[p.zone];
        if (br == null || border == null || border.length == 0) {
            return 0;
        }
        int n = 0;
        int sum = 0;
        for (int i = 0; i < 10 && i < border.length; i++) {
            if (border[i] < 0) {
                break;
            }
            n++;
            // move.w (a1)+,d2 : des mots CONSECUTIFS a partir du debut du secteur (quatre par
            // point dans CurrentPointBrights), et non le premier mot de chaque point
            // (source_4000/hires.s:2505-2518, findaverage).
            int v = i < br.length ? br[i] : 0;
            if (v < 0) {
                v = -v;
            }
            sum = s16(sum + v);
        }
        if (n == 0) {
            return 0;
        }
        return s16(sum / n - 300);
    }

    /** ai_CheckAttackOnGround : le joueur est-il accessible par le maillage de navigation ? */
    private int checkAttackOnGround(Alien a, PlayerSim p) {
        int d1 = playerCPt(p);
        int d3 = d1;
        int d0 = a.currentCPt;
        if ((short) d1 == (short) d0) {
            return 0xFF;
        }
        d0 = nav.nextCPt(d0, d1, flyABit);
        return (short) d3 == (short) d0 ? 0xFF : 0;
    }

    /** ai_GetRoomCPT : le point de contrôle de la zone où l'alien se trouve. */
    private void getRoomCPt(Alien a) {
        if (zonePtr < 0 || zonePtr >= zoneCPt.length) {
            return;
        }
        a.currentCPt = a.upperZone ? zoneUpperCPt[zonePtr] : zoneCPt[zonePtr];
    }

    /** ai_StorePlayerPosition : mémorise où était le joueur (perso et équipe). */
    private void storePlayerPosition(Alien a, PlayerSim p) {
        Work w = work[a.index];
        w.lastX = s16(p.xOff >> 16);
        w.lastY = s16(p.zOff >> 16);
        w.lastZone = p.zone;
        w.lastCPt = playerCPt(p);
        if ((byte) a.team >= 0 && a.team < teamWork.length) {
            Work tw = teamWork[a.team];
            tw.lastX = w.lastX;
            tw.lastY = w.lastY;
            tw.lastZone = p.zone;
            tw.lastCPt = w.lastCPt;
            tw.seenBy = a.point;                       // move.w (a0),AI_WorkT_SeenBy_w(a2)
        }
    }

    /** ai_GetRoomStats : commet la position puis recale la hauteur sur le sol. */
    private void getRoomStats(Alien a) {
        a.x = s16(newx);
        a.z = s16(newz);
        getRoomStatsStill(a);
    }

    private void getRoomStatsStill(Alien a) {
        if (zonePtr < 0 || zonePtr >= lvl.zones.length) {
            return;
        }
        a.zone = zonePtr;
        LevelSim.Zone z = lvl.zones[zonePtr];
        int d0 = a.upperZone ? z.upperFloorH : z.floorH;
        d0 -= thingHeight >> 1;
        a.height = s16(d0 >> 7);
    }

    /** ai_FlyToCPTHeight / ai_FlyToPlayerHeight / ai_FlyToHeightCommon. */
    private void flyToCPtHeight(Alien a) {
        flyToHeight(a, nav.y(middleCPt));
    }

    private void flyToPlayerHeight(Alien a, PlayerSim p) {
        flyToHeight(a, p.yOff >> 7);
    }

    private void flyToHeight(Alien a, int target) {
        int d0 = s16(a.height);
        int d2 = s16(a.velocityY);
        if (s16(target) > d0) {                        // descendre
            d2 = s16(d2 + 2);
            if (d2 >= 32) {
                d2 = 32;
            }
        } else {                                       // monter
            d2 = s16(d2 - 2);
            if (d2 <= -32) {
                d2 = -32;
            }
        }
        a.velocityY = d2;
        a.height = s16(a.height + d2);
        checkFloorCeiling(a);
    }

    /** ai_CheckFloorCeiling : coince l'altitude entre sol et plafond de la zone. */
    private void checkFloorCeiling(Alien a) {
        if (zonePtr < 0 || zonePtr >= lvl.zones.length) {
            return;
        }
        int d2 = s16(a.height);
        int d4 = thingHeight >> 8;
        int d3 = s16(d2);
        d2 = s16(d2 - d4);
        d3 = s16(d3 + d4);
        LevelSim.Zone z = lvl.zones[zonePtr];
        int d0 = a.upperZone ? z.upperFloorH : z.floorH;
        int d1 = a.upperZone ? z.upperRoofH : z.roofH;
        d0 >>= 7;
        d1 >>= 7;
        if (s16(d3) >= s16(d0)) {
            d3 = s16(d0);
            d2 = s16(s16(d3) - d4 - d4);
        }
        if (s16(d2) <= s16(d1)) {
            d2 = s16(d1);
            d3 = s16(s16(d2) + d4 + d4);
        }
        a.height = s16(d3 - d4);
    }

    /**
     * CheckTeleport (source_4000/objectmove, exe $410ac4 ; objectmove.s:1792-1834) : la zone de
     * depart teleporte-t-elle, et la place est-elle libre a l'arrivee ?
     *
     * <p>L'arrivee est eprouvee par Collision, avec ce que les globales contiennent a ce
     * moment : {@code newy} (plus l'ecart des sols), {@code StoodInTop}, {@code oldx}/{@code oldz}
     * sont ceux du dernier qui les a poses — ici l'alien precedent, l'appelant ne les ayant pas
     * encore reecrits. Reussie, elle laisse newx/newz sur l'arrivee et Obj_ZonePtr_l sur la zone
     * cible ; c'est ai_GetRoomStats qui les commettra. L'appelant ajoute l'ecart a 4(a0).
     */
    private boolean checkTeleport(Alien a, PlayerSim p) {
        okTel = false;                                 // clr.b OKTEL
        if (a.zone < 0 || a.zone >= lvl.zones.length) {
            return false;
        }
        LevelSim.Zone z = lvl.zones[a.zone];           // move.w ObjT_ZoneID_w(a0),FromZone
        if (z.telZone < 0) {                           // tst.w ZoneT_TelZone_w(a2) ; bge.s ITSATEL
            return false;                              // rts
        }
        floorTemp = z.floorH;                          // move.l ZoneT_Floor_l(a2),floortemp
        LevelSim.Zone to = lvl.zones[z.telZone];
        floorTemp = to.floorH - floorTemp;             // sub.l floortemp,d0 ; move.l d0,floortemp
        newy += floorTemp;                             // add.l d0,newy
        newx = s16(z.telX);                            // move.w ZoneT_TelX_w(a2),newx
        newz = s16(z.telZ);                            // move.w ZoneT_TelZ_w(a2),newz
        boolean hit = doCollision(a, p);               // bsr Collision
        newy -= floorTemp;                             // sub.l d0,newy
        okTel = !hit;                                  // tst.b hitwall ; seq OKTEL
        if (hit) {
            return false;                              // rts
        }
        zonePtr = z.telZone;                           // .teleport : move.l a2,Obj_ZonePtr_l
        a.height = s16(a.height + (floorTemp >> 7));   // appelant : asr.l #7,d0 ; add.w d0,4(a0)
        return true;
    }

    /** HeadTowardsAng (Objectmove.java:810) : avance vers (newx,newz) et renvoie l'angle. */
    private void headTowardsAng() {
        int d1 = s16(s16(newx) - s16(oldx));
        int xdiff = d1;
        int d2 = s16(s16(newz) - s16(oldz));
        int zdiff = d2;
        d1 = muls(d1, d1);
        d2 = muls(d2, d2);
        int d0 = 0;
        d2 += d1;
        gotThere = d2 == 0;
        if (d2 != 0) {
            d0 = sqrt(d2);
            gotThere = s16(d0) <= s16(range);
            if (s16(d0) <= s16(range)) {
                newx = oldx;
                newz = oldz;
            } else {
                int d3 = s16(speed + range);
                if (s16(d3) >= s16(d0)) {
                    d3 = s16(d0);
                    gotThere = true;
                }
                d3 = s16(d3 - range);
                d1 = divs(muls(xdiff, d3), d0);
                d2 = divs(muls(zdiff, d3), d0);
                newx = s16(d1 + s16(oldx));
                newz = s16(d2 + s16(oldz));
            }
        }
        if (s16(d0) == 0) {
            return;
        }
        d0 = s16(d0 + 1);
        sinRet = s16(divs((xdiff << 16) >> 1, d0));
        cosRet = s16(divs((zdiff << 16) >> 1, d0));
        // Recherche dichotomique de l'angle dans la table sinus (4 pas).
        int d2a = 0;
        int d6 = SinCos.COSINE_OFFSET;
        for (int d5 = 3; d5 >= 0; d5--) {
            int d3 = sinCos.value(d2a * 2);
            int d4 = sinCos.value(d2a * 2 + SinCos.COSINE_OFFSET);
            d4 = muls(d4, sinRet);
            d3 = muls(d3, cosRet);
            if (d4 - d3 >= 0) {
                d2a = s16(d2a + d6);
                d2a = s16(d2a + d6);
            }
            d2a = s16(d2a - d6);
            d2a = d2a & 4095;
            d6 = M68k.asrw(setw(0, d6), 1);
        }
        angRet = s16(d2a + d2a);
    }

    /** ai_CalcSqrt : racine entière par 3 itérations de Newton (identique au jeu). */
    private static int sqrt(int d2) {
        if (d2 == 0) {
            return 0;
        }
        int d0 = 31;
        while (d0 >= 0 && (d2 & (1 << d0)) == 0) {
            d0--;
        }
        d0 = d0 >> 1;
        d0 = 1 << d0;
        for (int i = 0; i < 3; i++) {
            int d1 = s16(d0);
            d1 = muls(d1, d1);
            d1 -= d2;
            d1 >>= 1;
            d1 = divs(d1, d0);
            d0 = s16(d0 - d1);
            if (s16(d0) <= 0) {
                d0 = 1;
            }
        }
        return s16(d0);
    }

    /**
     * Déplacement effectif : MoveObject avec les réglages de l'alien (rayon selon sa carrure,
     * bit 0x200 dans les drapeaux d'arête — c'est lui qui ouvre les portes sur son passage).
     */
    private void moveAlien(Alien a) {
        move.oldx = s16(oldx);
        move.oldz = s16(oldz);
        move.newx = s16(newx);
        move.newz = s16(newz);
        move.oldy = oldy;
        move.newy = newy;
        move.zone = zonePtr;
        move.stoodInTop = stoodInTop;
        move.awayFromWall = awayFromWall;
        // L'IA ne pose pas exitfirst : MoveObject prend ce que la boucle a laisse
        // (source_4000/airoutine.s:652-653, exe $4177e6-$4177ec : seul wallbounce est efface).
        move.exitFirst = exitFirst;
        move.wallBounce = false;                       // clr.b wallbounce
        move.extLen = extLen;
        move.stepUp = stepUp;
        move.stepDown = stepDown;
        move.thingHeight = thingHeight;
        move.wallFlags = 0b1000000000;                 // %1000000000 : contact « alien »
        move.moveObject();
        newx = move.newx;
        newz = move.newz;
        zonePtr = move.zone;
        stoodInTop = move.stoodInTop;
        a.upperZone = move.stoodInTop;
        hitwall = move.hitwall;
    }

    /**
     * ColBoxTable (source_4000/objectmove:1987, exe $410a16) : les boites de collision, quatre
     * mots par {@code ObjT_TypeID_b}. Seuls les types 0 (monstre) et 1 (objet) atteignent
     * {@code .ycol}, et seules leurs deux premieres lignes comptent.
     *
     * <p>L'exe de 1996 charge lui-meme {@code move.l #ColBoxTable,a2} (exe $4108d6) avant de
     * lire {@code 2(a2,d3.w*8)} et {@code 4(a2,d3.w*8)}. C'est Rebuilt qui a retire cette ligne
     * et laisse a2 herite de l'appelant (la table des sinus apres HeadTowardsAng) : le registre
     * herite n'existe pas dans l'exe.
     */
    private static final int[][] COL_BOX = {
        {40, 60, 120, 0},                              // red scurrying alien (type 0)
        {40, 20, 40, 0},                               // Medipack (type 1)
    };

    /**
     * La zone d'une entree de la TABLE D'OBJETS, par rang : ce que lit
     * {@code move.w 12(a0,d0.w),MYROOM} (exe $4108be).
     *
     * <p>Le jeu y range monstres, objets, auxiliaires, projectiles et joueurs dans une seule
     * table ; ce portage les tient dans des listes separees, qu'on interroge ici dans l'ordre :
     * monstre, objet, auxiliaire d'un monstre, projectile, joueur, puis la valeur du fichier.
     */
    private int tableZone(int rank, PlayerSim p) {
        List<Level.Entity> es = data.entities();
        if (rank < 0 || rank >= es.size()) {
            return -1;                                 // au-dela : la fin de table, -1
        }
        Alien al = alienAtRank[rank];
        if (al != null) {
            return al.zone;
        }
        ObjectRuntime.Thing t = thingAt(rank, p);
        if (t != null) {
            return t.zone;
        }
        if (rank + 1 < alienAtRank.length && alienAtRank[rank + 1] != null) {
            return alienAtRank[rank + 1].auxZone;      // l'auxiliaire, ENT_PREV du monstre
        }
        int slot = Shots.poolSlot(data, rank);
        if (slot >= 0 && shots != null) {
            Shots.Shot s = shots.shots().get(slot);
            return s.active ? s.zone : -1;
        }
        if (rank == data.playerEntity() && p != null) {
            return p.zone;                             // Plr1_Use : move.w (a1),ObjT_ZoneID_w(a0)
        }
        return es.get(rank).zone();
    }

    /** Les objets du niveau par rang, pris au decor solide du joueur (null : aucun branche). */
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
        return rank >= 0 && rank < thingAtRank.length ? thingAtRank[rank] : null;
    }

    /**
     * Collision (source_4000/objectmove:1862-1985, exe $4108b0 ; Obj_DoCollision,
     * objectmove.s:1665) : y a-t-il une entite la ou l'on veut aller ?
     *
     * <p>Ligne a ligne, avec ce qu'en fait l'exe :
     * <ul>
     *   <li>la zone de reference n'est PAS celle de l'alien : c'est celle de l'entree de la table
     *       dont le RANG vaut {@code CollId}, c'est-a-dire le numero de POINT de l'alien. Pour tous
     *       les monstres des seize niveaux c'est une autre entree (son auxiliaire, un monstre ou un
     *       objet qui le precede) ;</li>
     *   <li>la table est parcourue dans l'ordre, en sautant soi-meme (meme point), les zones
     *       negatives ou differentes, les points de vie nuls, l'autre etage ; seuls les monstres
     *       (type 0) et les objets de comportement &gt;= 2 (cassable debout, decor) sont testes —
     *       ni joueurs, ni projectiles ;</li>
     *   <li>bornes verticales : {@link #COL_BOX} ;</li>
     *   <li>quand l'ecart en Z domine, {@code hitwall} est pose sans autre test ; en X, seulement
     *       si le mouvement rapproche, et un refus ECRASE d6 (l'etage de reference) par le carre
     *       de l'ecart en X, ce qui fait sauter presque toutes les entites suivantes ;</li>
     *   <li>le premier choc arrete la boucle. Le drapeau {@code CollideFlags} n'est jamais lu
     *       (son {@code btst} est en commentaire) : deux appels de suite rendent la meme chose.</li>
     * </ul>
     */
    private boolean doCollision(Alien self, PlayerSim p) {
        int collId = self.point;                       // ItsAnAlien : move.w (a0),CollId
        int myRoom = tableZone(collId, p);             // move.w 12(a0,d0.w),MYROOM      exe $4108be
        int d6 = stoodInTop ? 0xFF : 0;                // move.b StoodInTop,d6           exe $4108e6
        int d4 = newy;                                 // move.l newy,d4
        int d5 = d4;                                   // move.l d4,d5
        d5 += thingHeight;                             // add.l thingheight,d5
        d4 >>= 7;                                      // asr.l #7,d4
        d5 >>= 7;                                      // asr.l #7,d5
        hitwall = false;                               // clr.b hitwall
        List<Level.Entity> es = data.entities();
        for (int rank = 0; rank < es.size(); rank++) { // checkcol : add.w #64,a0
            Alien al = alienAtRank[rank];
            ObjectRuntime.Thing t = al == null ? thingAt(rank, p) : null;
            if (al == null && t == null) {
                continue;                              // ni monstre ni objet : type ni 0 ni 1
            }
            int point = al != null ? al.point : t.entity.point();
            if (point == collId) {                     // cmp.w CollId,d0 ; beq.s checkcol
                continue;
            }
            int zone = al != null ? al.zone : t.zone;
            if (zone < 0) {                            // tst.w 12(a0) ; blt.s checkcol
                continue;
            }
            if (s16(myRoom) != s16(zone)) {            // cmp.w 12(a0),d1 ; bne.s checkcol
                continue;
            }
            int hp = al != null ? al.hitPoints & 0xFF : t.hitPoints & 0xFF;
            if (hp == 0) {                             // tst.b numlives(a0) ; beq.s checkcol
                continue;
            }
            int top = al != null ? (al.upperZone ? 0xFF : 0) : t.entity.upperZone() & 0xFF;
            if (((top ^ d6) & 0xFF) != 0) {            // move.b ObjInTop(a0),d1 ; eor.b d6,d1 ; bne
                continue;
            }
            int d3 = al != null ? 0 : 1;               // move.b 16(a0),d3 ; beq .ycol
            if (d3 == 1) {
                Database.ObjectDef def = glf == null ? null : glf.object(t.entity.def());
                int behaviour = def == null ? 0 : def.behaviour();
                if (behaviour < 2) {                   // cmp.w #2,O_Behaviour(a4,d1.w) ; blt checkcol
                    continue;
                }
                if (behaviour == 2 && (byte) hp <= 0) { // bgt .ycol ; tst.b numlives(a0) ; ble
                    continue;
                }
            }
            // .ycol
            int height = al != null ? al.height : t.height;
            int d1 = s16(height - COL_BOX[d3][1]);     // move.w 4(a0),d1 ; sub.w 2(a2,d3.w*8),d1
            if (s16(d5) < d1) {                        // cmp.w d1,d5 ; blt checkcol
                continue;
            }
            d1 = s16(d1 + COL_BOX[d3][2]);             // add.w 4(a2,d3.w*8),d1
            if (s16(d4) > d1) {                        // cmp.w d1,d4 ; bgt checkcol
                continue;
            }
            int ox = al != null ? al.x : t.entity.x(); // move.w (a1,d0.w*8),d1
            int oz = al != null ? al.z : t.entity.z(); // move.w 4(a1,d0.w*8),d2
            int dx = s16(ox - s16(newx));              // sub.w newx,d1
            if (dx < 0) {
                dx = s16(-dx);                         // neg.w d1
            }
            int dz = s16(oz - s16(newz));              // sub.w newz,d2
            if (dz < 0) {
                dz = s16(-dz);                         // neg.w d2
            }
            if (dz > dx) {                             // cmp.w d1,d2 ; ble.s .checkx
                if (s16(dz - 80) > 80) {               // sub.w #80,d2 ; cmp.w #80,d2 ; bgt checkcol
                    continue;
                }
                hitwall = true;                        // st hitwall ; bra checkedallcol
                return true;
            }
            if (s16(dx - 80) > 80) {                   // .checkx : sub.w #80,d1 ; cmp.w #80,d1 ; bgt
                continue;
            }
            int nx = s16(ox - s16(newx));              // move.w d1,d6 ; sub.w newx,d6
            int nz = s16(oz - s16(newz));              // move.w d2,d7 ; sub.w newz,d7
            d6 = muls(nx, nx);                         // muls d6,d6
            int d7 = muls(nz, nz) + d6;                // muls d7,d7 ; add.l d6,d7
            int ux = s16(ox - s16(oldx));              // sub.w oldx,d1
            int uz = s16(oz - s16(oldz));              // sub.w oldz,d2
            int d2 = muls(ux, ux) + muls(uz, uz);      // muls d1,d1 ; muls d2,d2 ; add.l d1,d2
            if (d7 > d2) {                             // cmp.l d2,d7 ; bgt checkcol (d6 reste ecrase)
                continue;
            }
            hitwall = true;                            // st hitwall ; bra checkedallcol
            return true;
        }
        return false;                                  // checkedallcol : rts
    }
}
