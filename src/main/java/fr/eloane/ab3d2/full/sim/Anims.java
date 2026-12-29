package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Les PORTES, les ASCENSEURS et les EAUX, plus les bruits d'ambiance : tout ce qui bouge dans le
 * decor, une fois par image.
 *
 * <p>Une porte est une zone dont le TOIT descend, un ascenseur une zone dont le SOL monte. La
 * collision ({@link Move}) lit ces memes hauteurs : une porte qui s'ouvre ne coute rien a la
 * physique, elle lui retire un plafond.
 *
 * <p>Le declenchement est un RENDEZ-VOUS d'aretes : {@link Move} pose le bit de qui touche dans
 * {@code edgeFlags} ; ici on lit ce drapeau, on le DESARME et on applique la vitesse s'il a un
 * bit commun avec le masque du mecanisme. Le bit {@link #ARMED}, que le desarmement laisse, est
 * donc toujours present : un masque qui le contient declenche sans que personne ne touche rien.
 *
 * <p>Une porte dont la seconde condition est armee ne se referme JAMAIS d'elle-meme — voir
 * {@link #closeMask}.
 *
 * <p>Les bruitages passent par {@link SfxQueue} ; les murs que ces
 * mecanismes deforment sont recalcules au dessin, par {@link #deformBottom},
 * {@link #deformTexture} et {@link #deformSurface}.
 */
public final class Anims {

    /** La valeur d'un drapeau d'arete desarme. */
    private static final int ARMED = 0x8000;
    /** Le joueur a touche l'arete. */
    private static final int PLAYER = 0x100;
    /** Le second joueur, et l'un ou l'autre. */
    private static final int SECOND = 0x800;
    private static final int ANY_PLAYER = PLAYER | SECOND;
    private static final int ALIEN = 0x200;
    private static final int SHOT = 0x400;

    /** Vitesse a laquelle une porte remonte quand le joueur est dessous. */
    private static final int BACK_UP_SPEED = -16;
    /** Identifiant et volume des bruits de portes et d'ascenseurs. */
    private static final int DOOR_SFX_ID = 0xFFFD;
    private static final int DOOR_SFX_VOLUME = 50;
    /** Identifiant des bruits d'ambiance. */
    private static final int AMBIENT_SFX_ID = 0xFFF0;

    private final LevelSim lvl;
    private final List<Level.Liftable> doors;
    private final List<Level.Liftable> lifts;

    /** Etat courant de chaque porte et de chaque ascenseur. */
    private final int[] doorPos, doorSpd, doorTimer;
    private final int[] liftPos, liftSpd;
    /** Les eaux : bornes, niveau, vitesse et secteurs pousses. */
    private final int[] waterTop, waterBottom, waterPos, waterSpd;
    private final List<int[]> waterZones = new ArrayList<>();

    /** Ouverture de chaque porte, de zero a un. */
    public final float[] doorOpenRatio;
    /** Hauteur courante du sol de chaque ascenseur, en unites de zone. */
    public final int[] liftFloorH;
    /** Hauteur courante du plafond de chaque zone-porte : le DESSOUS du battant. */
    public final int[] doorRoofH;

    // ---- entrees, posees a chaque image ----
    /** Nombre d'images ecoulees (1 a cadence nominale). */
    public int tempFrames = 1;
    /** Zone du joueur. */
    public int playerZone = -1;
    /** Touche action enfoncee a cette image. */
    public boolean playerSpaceTap;
    /** Les memes pour le second d'une partie a deux ; -1 s'il n'y en a pas. */
    public int secondZone = -1;
    public boolean secondSpaceTap;
    /** Le joueur d'ici est le second : c'est l'ambiance de son secteur qu'on entend. */
    public boolean hearSecond;
    /** Bit i : la porte i est verrouillee par une cle. */
    public int doorLocks;
    /** Bit i : l'ascenseur i est verrouille. */
    public int liftLocks;

    // ---- sorties ----
    /**
     * Le joueur est sur le DERNIER ascenseur de la liste : chaque ascenseur repose ce drapeau,
     * et un niveau sans ascenseur ne le touche jamais.
     */
    public boolean playerStoodOnLift;
    /** Vitesse du sol mobile sous le joueur, zero s'il n'est sur aucun ascenseur. */
    public int playerFloorSpd;
    /** Les memes pour le second joueur. */
    public boolean secondStoodOnLift;
    public int secondFloorSpd;
    /**
     * Un bit par porte, arme tant qu'elle n'est pas FERMEE, sur seize bits. Le rendu le lit pour
     * savoir si ce qu'une chaine de portes cache est visible ; entrouverte compte comme ouverte.
     */
    public int doorState;

    /** File de bruitages ({@code null} : muet). */
    public SfxQueue sfx;
    /** Generateur du jeu, pour les bruits d'ambiance ({@code null} : pas d'ambiance). */
    public Nav nav;
    /** Les seize bruits d'ambiance possibles. */
    public int[] ambientSfx;

    /** Diagnostic : rang d'une porte a POSER DE FORCE a chaque image, ou -1. */
    public int forceDoor = -1;
    /** La position imposee a {@link #forceDoor}. */
    public int forceDoorPos;

    /**
     * Le bruit du declenchement. Il RESTE d'un mecanisme a l'autre : une porte qui remonte parce
     * que le joueur est dessous ne le pose pas, et joue donc celui du precedent.
     */
    private int triggerSfx;
    /** Images avant le prochain bruit d'ambiance. */
    private int timeToNoise;
    /** Le prochain bruit d'ambiance vient de l'etage. */
    private boolean ambienceFromUpper;

    public Anims(LevelSim lvl, Level data) {
        this.lvl = lvl;
        this.doors = data.doors() == null ? List.of() : data.doors();
        this.lifts = data.lifts() == null ? List.of() : data.lifts();

        doorPos = new int[doors.size()];
        doorSpd = new int[doors.size()];
        doorTimer = new int[doors.size()];
        doorOpenRatio = new float[doors.size()];
        doorRoofH = new int[doors.size()];
        for (int i = 0; i < doors.size(); i++) {
            doorPos[i] = doors.get(i).position();
            doorSpd[i] = doors.get(i).speed();
        }
        liftPos = new int[lifts.size()];
        liftSpd = new int[lifts.size()];
        liftFloorH = new int[lifts.size()];
        for (int i = 0; i < lifts.size(); i++) {
            liftPos[i] = lifts.get(i).position();
            liftSpd[i] = lifts.get(i).speed();
        }
        List<Level.Water> waters = data.waters() == null ? List.of() : data.waters();
        waterTop = new int[waters.size()];
        waterBottom = new int[waters.size()];
        waterPos = new int[waters.size()];
        waterSpd = new int[waters.size()];
        for (int i = 0; i < waters.size(); i++) {
            Level.Water w = waters.get(i);
            waterTop[i] = w.top();
            waterBottom[i] = w.bottom();
            waterPos[i] = w.position();
            waterSpd[i] = w.speed();
            waterZones.add(w.zones().stream().mapToInt(Integer::intValue).toArray());
        }
    }

    // ----------------------------------------------------- ce que lit le dessin

    /** LE BAS que ce mecanisme impose aux murs qu'il emporte, en unites de zone. */
    public static int deformBottom(int position) {
        return ((short) position >> 2) * 256;
    }

    /**
     * CE QUE ce mecanisme retranche au decalage de texture des murs qu'il emporte : c'est ce qui
     * fait monter le dessin de la porte AVEC elle, au lieu de le laisser glisser sur un battant
     * qui bouge.
     */
    public static int deformTexture(int position) {
        return -(position >> 2) & 255;
    }

    /**
     * LA HAUTEUR que ce mecanisme impose a la SURFACE qu'il deplace.
     *
     * <p>Une porte y met sa position BRUTE, un ascenseur la sienne arrondie au multiple de quatre
     * inferieur. Rien ne justifie cette asymetrie ailleurs dans le jeu.
     */
    public static int deformSurface(int position, boolean porte) {
        return porte ? position : position & ~3;
    }

    /** Position brute d'une porte. */
    public int doorPosition(int i) {
        return at(doorPos, i);
    }

    /** Position brute d'un ascenseur. */
    public int liftPosition(int i) {
        return at(liftPos, i);
    }

    /** Vitesse courante d'une porte. */
    public int doorSpeedOf(int i) {
        return at(doorSpd, i);
    }

    /** Vitesse courante d'un ascenseur. */
    public int liftSpeedOf(int i) {
        return at(liftSpd, i);
    }

    /** Depuis combien d'images la porte est grande ouverte. */
    public int doorTimerOf(int i) {
        return at(doorTimer, i);
    }

    /** Niveau courant d'une animation d'eau. */
    public int waterPositionOf(int i) {
        return at(waterPos, i);
    }

    /** Vitesse courante d'une animation d'eau — elle change de SIGNE a chaque butee. */
    public int waterSpeedOf(int i) {
        return at(waterSpd, i);
    }

    private static int at(int[] values, int i) {
        return i >= 0 && i < values.length ? values[i] : 0;
    }

    /**
     * Pour les verifications : pose une animation d'eau VIVANTE a la place d'une des vingt et une
     * inertes que portent tous les niveaux du jeu.
     */
    void planterEau(int i, int top, int bottom, int position, int speed, int[] zones) {
        waterTop[i] = top;
        waterBottom[i] = bottom;
        waterPos[i] = position;
        waterSpd[i] = speed;
        waterZones.set(i, zones);
    }

    // ------------------------------------------------------------------ image

    /** Une image entiere : l'ambiance, puis les mecanismes. */
    public void run() {
        ambience();
        doorsAndLifts();
    }

    /**
     * Toutes les {@code 100 + hasard} images, un bruit d'ambiance tire parmi ceux que la ZONE
     * autorise. Sans position : c'est l'atmosphere.
     *
     * <p>La boucle l'appelle AVANT les tirs du joueur et les objets (exe $41170e), et son tirage
     * au hasard avec lui.
     */
    public void ambience() {
        if (sfx == null || nav == null || ambientSfx == null) {
            return;
        }
        timeToNoise -= tempFrames;
        if (timeToNoise > 0) {
            return;
        }
        timeToNoise = ((nav.rand() >>> 3) & 127) + 100;
        LevelSim.Zone zone = zoneOf(hearSecond ? secondZone : playerZone);
        if (zone == null) {
            return;
        }
        int mask = ambienceFromUpper ? zone.upperBackSfxMask : zone.backSfxMask;
        ambienceFromUpper = !ambienceFromUpper;
        if ((mask & 0xFFFF) == 0) {
            return;
        }
        int luck = nav.state();
        int rank = nav.rand() >>> 3;
        do {                                           // le premier permis apres celui tire
            rank = (rank + 1) & 15;
        } while ((mask & (1 << rank)) == 0);
        int volume = (nav.rand() & 15) + 32;
        if (rank < ambientSfx.length) {
            sfx.id = AMBIENT_SFX_ID;
            sfx.notIfPlaying = true;                   // deux ambiances ne se superposent pas
            sfx.here(ambientSfx[rank], volume, 0, 0);
        }
        if (secondZone >= 0) {
            nav.seed(luck);                            // l'autre joueur, ailleurs, n'a pas tire les memes des
        }
    }

    /** Les portes, les ascenseurs, puis les eaux, dans cet ordre. */
    public void doorsAndLifts() {
        for (int i = 0; i < doors.size(); i++) {
            runDoor(i);
        }
        playerFloorSpd = 0;
        secondFloorSpd = 0;
        for (int i = 0; i < lifts.size(); i++) {
            runLift(i);
        }
        for (int i = 0; i < waterPos.length; i++) {
            runWater(i);
        }
    }

    // ----------------------------------------------------------------- portes

    private void runDoor(int i) {
        Level.Liftable door = doors.get(i);
        if (i == forceDoor) {
            doorPos[i] = forceDoorPos;
            doorSpd[i] = 0;
        }
        int speed = doorSpd[i];
        int position = (short) (doorPos[i] + speed * tempFrames);

        // En bas elle claque, mais n'est PAS ramenee sur sa butee ; en haut, si.
        boolean closed = position >= door.bottom();
        if (closed) {
            if (speed != 0) {
                doorNoise(door, door.closedSound() - 1);
            }
            speed = 0;
            doorState &= ~(1 << i);
        } else {
            doorState |= 1 << i;
        }
        doorState &= 0xFFFF;

        boolean open = position <= door.top();
        if (open) {
            if (speed != 0) {
                doorTimer[i] = 0;                      // le compte a rebours repart de zero
                doorNoise(door, door.openedSound() - 1);
            }
            position = door.top();
            speed = 0;
        }
        doorPos[i] = position;
        doorSpd[i] = speed;

        int roof = deformBottom(position);
        LevelSim.Zone zone = zoneOf(door.zone());
        if (zone != null) {
            zone.roofH = roof;
        }
        doorRoofH[i] = roof;
        int travel = door.bottom() - door.top();
        // Pas de Math.clamp : il n'existe qu'a partir de Java 21, et ce code tourne aussi sur
        // un telephone.
        doorOpenRatio[i] = travel == 0 ? 0f
                : Math.max(0f, Math.min(1f, (door.bottom() - (float) position) / travel));

        if ((door.zone() == playerZone || door.zone() == secondZone) && !open && speed >= 0) {
            applyToWalls(door, ARMED, doorSpd, i, BACK_UP_SPEED);
        } else if ((doorLocks & (1 << i)) != 0) {
            clearWalls(door);
        } else if (open) {
            applyToWalls(door, closeMask(i, door), doorSpd, i, door.closeSpeed());
        } else if (closed) {
            triggerSfx = door.openingSound() - 1;
            applyToWalls(door, openMask(door.openBits()), doorSpd, i, -door.openSpeed());
        } else {
            applyToWalls(door, 0, doorSpd, i, 0);
        }
    }

    /** Qui peut ouvrir cette porte. */
    private int openMask(int openBits) {
        return switch (openBits) {
            case 0 -> (playerSpaceTap ? PLAYER : 0) | (secondSpaceTap ? SECOND : 0); // a la main
            case 1 -> ANY_PLAYER;
            case 2 -> SHOT;
            case 3 -> ALIEN;
            case 4 -> ARMED;                           // toute seule
            default -> 0;
        };
    }

    /**
     * Le compte a rebours de refermeture.
     *
     * <p>Une porte dont la seconde condition est armee <b>ne se referme jamais d'elle-meme</b>,
     * quelles que soient sa duree d'ouverture et sa vitesse de fermeture. C'est le cas de
     * soixante-dix-neuf portes du jeu.
     */
    private int closeMask(int i, Level.Liftable door) {
        doorTimer[i] = (short) (doorTimer[i] + tempFrames);
        // Une porte OUVERTE reclame le bruit de fermeture, qu'elle se referme ou non.
        triggerSfx = door.closingSound() - 1;
        boolean stayOpen = doorTimer[i] < door.openDuration() || door.closeBits() != 0;
        return stayOpen ? 0 : ARMED;
    }

    // ------------------------------------------------------------- ascenseurs

    private void runLift(int i) {
        Level.Liftable lift = lifts.get(i);
        int startSpeed = liftSpd[i];
        int speed = startSpeed;
        int position = (short) (liftPos[i] + speed * tempFrames);
        boolean atBottom = position >= lift.bottom();
        if (atBottom) {
            position = lift.bottom();
            speed = 0;
        }
        boolean atTop = position <= lift.top();
        if (atTop) {
            position = lift.top();
            speed = 0;
        }
        liftPos[i] = position;
        liftSpd[i] = speed;

        int floor = deformBottom(position);
        LevelSim.Zone zone = zoneOf(lift.zone());
        if (zone != null) {
            zone.floorH = floor;
        }
        liftFloorH[i] = floor;

        playerStoodOnLift = lift.zone() == playerZone;
        if (playerStoodOnLift) {
            playerFloorSpd = startSpeed;
        }
        secondStoodOnLift = lift.zone() == secondZone;
        if (secondStoodOnLift) {
            secondFloorSpd = startSpeed;
        }

        if ((liftLocks & (1 << i)) != 0) {
            clearWalls(lift);
        } else if (atTop) {
            triggerSfx = lift.closingSound() - 1;
            applyToWalls(lift, liftMask(lift.closeBits()), liftSpd, i, lift.closeSpeed());
        } else if (atBottom) {
            triggerSfx = lift.openingSound() - 1;
            applyToWalls(lift, liftMask(lift.openBits()), liftSpd, i, -lift.openSpeed());
        } else {
            applyToWalls(lift, 0, liftSpd, i, 0);
        }
    }

    /** Qui peut faire partir l'ascenseur : celui qui se tient dessus n'a pas a toucher un mur. */
    private int liftMask(int bits) {
        return switch (bits) {
            case 0 -> playerSpaceTap && playerStoodOnLift || secondSpaceTap && secondStoodOnLift ? ARMED
                    : (playerSpaceTap ? PLAYER : 0) | (secondSpaceTap ? SECOND : 0);
            case 1 -> playerStoodOnLift || secondStoodOnLift ? ARMED : ANY_PLAYER;
            case 2 -> ARMED;                           // tout seul
            default -> 0;
        };
    }

    // ------------------------------------------------------------------- eaux

    /**
     * Un niveau d'eau va et vient entre deux bornes, en changeant le SIGNE de sa vitesse a
     * chacune. Les seize niveaux du jeu n'en portent que des inertes : bornes a zero, aucun
     * secteur.
     */
    private void runWater(int i) {
        int level = waterPos[i] + waterSpd[i] * tempFrames;
        if (level <= waterTop[i]) {
            level = waterTop[i];
            waterSpd[i] = -waterSpd[i];
        } else if (level >= waterBottom[i]) {
            level = waterBottom[i];
            waterSpd[i] = -waterSpd[i];
        }
        waterPos[i] = level;
        for (int id : waterZones.get(i)) {
            LevelSim.Zone zone = zoneOf(id);
            if (zone != null) {
                zone.water = level;
            }
        }
    }

    // ----------------------------------------------------------------- commun

    /**
     * Lit puis DESARME le drapeau de chaque arete du panneau, et lance le mecanisme si l'un d'eux
     * a un bit du masque.
     */
    private void applyToWalls(Level.Liftable panel, int mask, int[] speeds, int index, int speed) {
        for (Level.Liftable.Wall w : panel.walls()) {
            int edge = w.edge();
            if (edge < 0 || edge >= lvl.edgeFlags.length) {
                continue;
            }
            int flags = lvl.edgeFlags[edge];
            lvl.edgeFlags[edge] = ARMED;
            if ((flags & mask) != 0) {
                speeds[index] = speed;
                if (triggerSfx >= 0) {
                    doorNoise(panel, triggerSfx);
                }
            }
        }
    }

    /** Mecanisme verrouille : le contact est oublie, sans reponse. */
    private void clearWalls(Level.Liftable panel) {
        for (Level.Liftable.Wall w : panel.walls()) {
            int edge = w.edge();
            if (edge >= 0 && edge < lvl.edgeFlags.length) {
                lvl.edgeFlags[edge] = 0;
            }
        }
    }

    private void doorNoise(Level.Liftable source, int sound) {
        if (sfx != null) {
            sfx.id = DOOR_SFX_ID;
            sfx.notIfPlaying = false;
            sfx.door(sound, DOOR_SFX_VOLUME, source.x(), source.z());
        }
    }

    private LevelSim.Zone zoneOf(int id) {
        return id >= 0 && id < lvl.zones.length ? lvl.zones[id] : null;
    }
}
