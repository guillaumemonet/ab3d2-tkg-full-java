package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.defs.Database;
import fr.eloane.ab3d2.full.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * La vie des choses posees dans le niveau : ramassables, interrupteurs, cassables et decor.
 *
 * <p>Le niveau ne dit d'une chose que son genre et sa place. L'image qu'elle montre, sa hauteur et
 * les portes qu'elle tient fermees se refont a chaque image.
 *
 * <p><b>Les serrures</b> fonctionnent a l'envers de ce qu'on attend : une porte est verrouillee
 * TANT QU'une chose la tient. La ramasser, l'enclencher ou la casser l'ouvre.
 *
 * <p><b>Rien ne vit sans avoir ete vu.</b> A la fin de chaque image, {@link #markVisible} eveille ce
 * qui se trouve dans un secteur visible depuis celui du joueur ; l'image suivante l'anime. Un
 * ramassable et un interrupteur se rendorment aussitot, alors que le decor et les cassables restent
 * eveilles pour toute la partie.
 */
public final class ObjectRuntime {

    // Les genres de choses (Database.ObjectDef#behaviour).
    private static final int COLLECTABLE = 0;
    private static final int ACTIVATABLE = 1;
    private static final int DESTRUCTIBLE = 2;
    private static final int DECORATION = 3;

    private static final int PICKUP_VOLUME = 80;

    private final LevelSim lvl;
    private final Database glf;

    /** Toutes les choses, dans l'ordre du niveau : c'est celui ou la boucle les visite. */
    private final List<Thing> all = new ArrayList<>();
    private final List<Thing> collectables = new ArrayList<>();
    private final List<Thing> activatables = new ArrayList<>();
    private final List<Thing> destructibles = new ArrayList<>();
    private final List<Thing> decorations = new ArrayList<>();
    private final List<Thing> collectedThisFrame = new ArrayList<>();

    /** Une chose du niveau et ce qu'il en advient. */
    public static final class Thing {

        /** Ce que le fichier de niveau dit de cette chose. */
        public final Level.Entity entity;
        /** Son rang parmi les entites du niveau : l'ordre ou les balles la rencontrent. */
        public final int rank;
        /** Son secteur ; -1 quand elle est ramassee. */
        public int zone;
        /** L'interrupteur est enclenche. */
        public boolean activated;
        /** Depuis combien d'images, sous les yeux du joueur. */
        public int activeTimer;
        /** Le prochain pas d'animation. */
        public int animStep;
        /** Le pas qu'on voit a l'image. */
        public int shownStep;
        /** Vrai si ce pas vient du script d'activation et non de celui du repos. */
        public boolean shownActive;
        /** Le decalage de hauteur de ce pas, que le dessin compte double. */
        public int animDelta;
        /** L'orientation d'un modele ; chaque pas d'animation y ajoute la sienne. */
        public int angle;
        /** Sa hauteur de dessin et de collision. */
        public int height;
        /** Un tant qu'un cassable tient debout, zero ensuite et pour toutes les autres choses. */
        public int hitPoints;
        /** Les degats cumules, de zero a 255. */
        public int damageTaken;
        /** La poussee du dernier coup recu. */
        public int impactX;
        public int impactZ;
        /** La chose a ete vue : sans quoi elle ne s'anime pas et ne se ramasse pas. */
        public boolean awake;
        /** Vrai si l'animation a tourne au moins une fois : sinon il n'y a rien a montrer. */
        public boolean drawn;

        Thing(Level.Entity entity, int rank) {
            this.entity = entity;
            this.rank = rank;
            this.zone = entity.zone();
            this.animStep = entity.animStart();
            this.shownStep = entity.animStart();
            this.angle = entity.angle();
            this.height = entity.height();
        }

        /** Vrai si cette chose est un cassable encore debout. */
        public boolean standing() {
            return hitPoints != 0;
        }
    }

    public final Inventory inventory = new Inventory();
    /** File de bruitages (null = muet). */
    public SfxQueue sfx;
    /** File de messages (null = muet). */
    public Messages messages;
    private final List<String> levelMessages;

    /** Pour chaque secteur, ceux qu'on peut voir depuis lui. */
    private final int[][] visibleFrom;
    private final boolean[] seen;

    public ObjectRuntime(LevelSim lvl, Level data, Database glf) {
        this.lvl = lvl;
        this.glf = glf;
        this.levelMessages = data.messages();
        this.visibleFrom = new int[lvl.zones.length][];
        this.seen = new boolean[lvl.zones.length];
        for (Level.Zone z : data.zones()) {
            visibleFrom[z.id()] = z.visible().stream().mapToInt(Level.Visible::zone).toArray();
        }
        List<Level.Entity> entities = data.entities();
        for (int rank = 0; rank < entities.size(); rank++) {
            Level.Entity e = entities.get(rank);
            Database.ObjectDef def = e.kind() == Level.Kind.OBJECT ? glf.object(e.def()) : null;
            List<Thing> family = def == null ? null : family(def.behaviour());
            if (family != null) {
                Thing t = new Thing(e, rank);
                all.add(t);
                family.add(t);
            }
        }
    }

    private List<Thing> family(int behaviour) {
        return switch (behaviour) {
            case COLLECTABLE -> collectables;
            case ACTIVATABLE -> activatables;
            case DESTRUCTIBLE -> destructibles;
            case DECORATION -> decorations;
            default -> null;
        };
    }

    /** Toutes les choses du niveau, dans l'ordre ou la boucle les visite. */
    public List<Thing> things() {
        return all;
    }

    public List<Thing> collectables() {
        return collectables;
    }

    public List<Thing> activatables() {
        return activatables;
    }

    public List<Thing> destructibles() {
        return destructibles;
    }

    public List<Thing> decorations() {
        return decorations;
    }

    /** Les choses ramassees a la derniere image. */
    public List<Thing> collected() {
        return collectedThisFrame;
    }

    /** Eveille tout ce qui se trouve dans un secteur visible depuis celui du joueur. */
    public void markVisible(int playerZone) {
        Arrays.fill(seen, false);
        if (playerZone >= 0 && playerZone < visibleFrom.length && visibleFrom[playerZone] != null) {
            for (int z : visibleFrom[playerZone]) {
                seen[z] = true;
            }
        }
        for (Thing t : all) {
            t.awake |= t.zone >= 0 && seen[t.zone];
        }
    }

    /** Les secteurs vus a la fin de l'image precedente. */
    public boolean[] seen() {
        return seen;
    }

    /** Eveille tout, pour les verifications qui n'ont pas de boucle de jeu. */
    public void worryAll() {
        for (Thing t : all) {
            t.awake = true;
        }
    }

    /**
     * Une image de la vie de toutes les choses.
     *
     * @param actionTap le joueur vient d'appuyer sur la touche d'action
     * @return les portes que ces choses tiennent verrouillees, un bit chacune
     */
    public int run(PlayerSim player, boolean actionTap) {
        collectedThisFrame.clear();
        int locks = 0;
        for (Thing t : all) {
            if (t.zone < 0) {
                continue;
            }
            Database.ObjectDef def = glf.object(t.entity.def());
            boolean holds = switch (def.behaviour()) {
                case COLLECTABLE -> collectable(t, def, player);
                case ACTIVATABLE -> activatable(t, def, player, actionTap);
                case DESTRUCTIBLE -> destructible(t, def);
                default -> decoration(t, def);
            };
            if (holds) {
                locks |= t.entity.unlocks();
            }
        }
        return locks >>> 16;                           // les portes sont dans la moitie haute
    }

    // Une image de chaque genre de chose. Chacune dit si elle tient encore ses serrures.

    private boolean collectable(Thing t, Database.ObjectDef def, PlayerSim player) {
        if (t.awake) {
            t.awake = false;
            animate(t, def, false);
            if (touches(player, t, def)) {
                collect(t, def);
                t.zone = -1;
                collectedThisFrame.add(t);
            }
        }
        return true;
    }

    /**
     * Un interrupteur se releve quand son delai expire, s'il en a un, ou quand on le touche de
     * nouveau.
     */
    private boolean activatable(Thing t, Database.ObjectDef def, PlayerSim player,
            boolean actionTap) {
        boolean pressed = t.activated;
        if (!t.awake) {
            return !pressed;
        }
        t.awake = false;
        animate(t, def, pressed);
        boolean touched = actionTap && touches(player, t, def);
        if (!pressed) {
            if (touched) {
                collect(t, def);
                t.activated = true;
                t.activeTimer = 0;
                t.animStep = 0;
            }
            return true;
        }
        t.activeTimer++;
        boolean expired = def.activeTimeout() >= 0 && t.activeTimer >= def.activeTimeout();
        if (expired || touched) {
            t.activated = false;
            t.animStep = 0;
        }
        return false;
    }

    /**
     * Un cassable intact s'anime comme du decor ; casse, il joue son animation d'activation. Rien ne
     * verrouille cet etat : il revivrait si ses degats redescendaient.
     */
    private boolean destructible(Thing t, Database.ObjectDef def) {
        boolean whole = t.damageTaken < def.hitPoints();
        if (!whole && t.standing()) {
            String message = messageOf(t);
            if (messages != null && message != null) {
                messages.push(message);
            }
            t.animStep = 0;
        }
        t.hitPoints = whole ? 1 : 0;
        if (t.awake) {
            animate(t, def, !whole);
        }
        return whole;
    }

    private boolean decoration(Thing t, Database.ObjectDef def) {
        if (t.awake) {
            animate(t, def, false);
        }
        return false;
    }

    /** Montre le pas d'animation courant, a la hauteur qu'il veut, puis passe au suivant. */
    private void animate(Thing t, Database.ObjectDef def, boolean active) {
        List<Database.AnimStep> script = active ? def.activeAnim() : def.idleAnim();
        Database.AnimStep step = script.get(t.animStep);
        t.shownStep = t.animStep;
        t.shownActive = active;
        t.animDelta = step.delta();
        t.height = (restHeight(t, def) >> 7) + 2 * step.delta();
        if (def.isVector()) {
            t.angle = t.angle + step.word2() & 0xFFFF;
        }
        t.animStep = step.next();
        t.drawn = true;
    }

    /** Le sol de son secteur, ou le plafond pour ce qui y pend. */
    private int restHeight(Thing t, Database.ObjectDef def) {
        LevelSim.Zone z = lvl.zones[t.zone];
        boolean upper = t.entity.upperZone() != 0;
        if (def.onCeiling()) {
            return upper ? z.upperRoofH : z.roofH;
        }
        return upper ? z.upperFloorH : z.floorH;
    }

    private static boolean touches(PlayerSim player, Thing t, Database.ObjectDef def) {
        // Une chose dont l'etage ne vaut ni 0 ni 255 n'est d'aucun des deux : le niveau n en a une,
        // que personne ne ramassera jamais.
        int storey = player.stoodInTop ? 0xFF : 0;
        if (player.zone != t.zone || t.entity.upperZone() != storey) {
            return false;
        }
        int middle = player.yOff + (player.height >> 1) >> 7;
        if (Math.abs(middle - t.height) > def.collideHeight()) {
            return false;
        }
        int dx = t.entity.x() - Fixed.whole(player.xOff);
        int dz = t.entity.z() - Fixed.whole(player.zOff);
        return dx * dx + dz * dz < def.collideRadius() * def.collideRadius();
    }

    /** Le joueur prend ce que la chose donne, avec son bruit et son message. */
    private void collect(Thing t, Database.ObjectDef def) {
        inventory.add(def.ammoGive(), def.gunGive());
        if (sfx != null) {
            sfx.id = t.entity.point();
            sfx.notIfPlaying = false;
            sfx.at(def.sfx(), PICKUP_VOLUME, t.entity.x(), t.entity.z());
        }
        String message = messageOf(t);
        if (messages == null) {
            return;
        }
        if (message == null) {
            messages.pushName(def.name());
        } else {
            messages.push(message);
        }
    }

    /** Le texte du niveau que porte cette chose, ou null. */
    private String messageOf(Thing t) {
        int i = t.entity.message();
        return i >= 0 && i < levelMessages.size() ? levelMessages.get(i) : null;
    }
}
