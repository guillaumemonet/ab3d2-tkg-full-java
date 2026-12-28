package ab3d2.full.level;

import ab3d2.full.BinaryFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Lit les fichiers d'un niveau et en fait des objets.
 *
 * <p>Le fichier de niveau commence par dix messages, puis un en-tete donne des comptes et des
 * positions dans le fichier. Le fichier graphe porte le dessin, les portes et les ascenseurs, et
 * dit ou se trouve chaque secteur dans le fichier de niveau.
 */
public final class LevelReader {

    // --- le bloc de messages, en tete de fichier ---
    private static final int MESSAGE_LENGTH = 160;
    private static final int MESSAGE_COUNT = 10;
    private static final int HEADER = MESSAGE_LENGTH * MESSAGE_COUNT;

    // --- l'en-tete, relatif a la fin du bloc de messages ---
    private static final int PLR1_X = 0;
    private static final int PLR1_Z = 2;
    private static final int PLR1_ZONE = 4;
    private static final int PLR2_X = 6;
    private static final int PLR2_Z = 8;
    private static final int PLR2_ZONE = 10;
    private static final int NUM_CONTROL_POINTS = 12;
    private static final int NUM_POINTS = 14;
    private static final int NUM_ZONES = 16;
    private static final int OFFSET_POINTS = 22;
    /** Les aretes commencent la, et courent jusqu'aux entites. */
    private static final int OFFSET_EDGES = 26;
    private static final int NUM_OBJECTS = 20;
    private static final int OFFSET_OBJECTS = 30;
    private static final int OFFSET_OBJECT_POINTS = 42;

    /** Le premier emplacement de tir du joueur, puis celui des monstres. */
    private static final int OFFSET_SHOT_DATA = 34;
    private static final int OFFSET_ALIEN_SHOT_DATA = 38;
    /** La position de l'entite du joueur. */
    private static final int OFFSET_PLAYER1 = 46;

    /** La taille d'un enregistrement d'objet. */
    private static final int OBJECT_SIZE = 64;
    /** Juste apres l'en-tete commencent les coordonnees des points de controle. */
    private static final int HEADER_SIZE = 54;

    // --- l'enregistrement d'une entite : 64 octets ---
    private static final int ENTITY_SIZE = 64;
    private static final int ENT_POINT_INDEX = 0;
    private static final int ENT_BRIGHTNESS = 2;
    private static final int ENT_ZONE = 12;
    private static final int ENT_TYPE_ID = 16;
    private static final int ENT_MESSAGE = 24;
    private static final int ENT_HEIGHT = 4;
    private static final int ENT_HIT_POINTS = 18;
    private static final int ENT_MODE = 20;
    private static final int ENT_TEAM = 21;
    private static final int ENT_CONTROL_POINT = 28;
    private static final int ENT_ANGLE = 30;
    private static final int ENT_TARGET_CONTROL_POINT = 32;
    private static final int ENT_TIMER1 = 34;
    private static final int ENT_UNLOCKS = 50;
    private static final int ENT_DEF = 54;
    private static final int ENT_UPPER_ZONE = 63;

    // --- une arete : 16 octets ---
    private static final int EDGE_SIZE = 16;
    private static final int EDGE_DX = 4;
    private static final int EDGE_JOIN = 8;
    private static final int EDGE_DIVIDER = 10;
    private static final int EDGE_NORMAL = 12;

    // --- un secteur : 50 octets, dans le fichier de NIVEAU ---
    private static final int ZONE_FLOOR = 2;
    private static final int ZONE_CEILING = 6;
    private static final int ZONE_UPPER_FLOOR = 10;
    private static final int ZONE_UPPER_CEILING = 14;
    private static final int ZONE_WATER = 18;
    private static final int ZONE_BRIGHTNESS = 22;
    private static final int ZONE_UPPER_BRIGHTNESS = 24;
    private static final int ZONE_CONTROL_POINT = 26;
    private static final int ZONE_AMBIENT_MASK = 28;
    private static final int ZONE_EDGE_LIST = 32;
    private static final int ZONE_POINT_COUNT = 34;
    private static final int ZONE_BACKDROP = 36;
    private static final int ZONE_ECHO = 37;
    private static final int ZONE_TEL_ZONE = 38;
    private static final int ZONE_TEL_X = 40;
    private static final int ZONE_TEL_Z = 42;
    private static final int ZONE_FLOOR_SOUND = 44;
    private static final int ZONE_UPPER_FLOOR_SOUND = 46;

    /** La liste des secteurs visibles, a la suite de l'enregistrement : tuples de 8 octets. */
    private static final int ZONE_VISIBLE = 48;
    private static final int VISIBLE_SIZE = 8;
    private static final int VISIBLE_CLIP = 2;
    private static final int VISIBLE_ORDER_MASK = 4;

    // --- dans le fichier GRAPHE ---
    private static final int GRAPH_DOORS = 0;
    private static final int GRAPH_LIFTS = 4;
    /** La table qui donne, par secteur, son offset dans le fichier de niveau. */
    private static final int GRAPH_SWITCHES = 8;
    private static final int GRAPH_ZONE_GRAPHICS = 12;
    private static final int GRAPH_ZONE_TABLE = 16;

    // --- un interrupteur : 14 octets, et toujours huit emplacements ---
    private static final int SWITCH_COUNT = 8;
    private static final int SWITCH_SIZE = 14;
    private static final int SWITCH_POINT = 4;
    private static final int SWITCH_WALL = 6;

    // --- le programme d'habillage d'un etage de secteur ---
    private static final int GRAPHICS_ENTRY = 8;
    private static final int PAINT_WALL = 0;
    private static final int PAINT_FLOOR = 1;
    private static final int PAINT_CEILING = 2;
    private static final int PAINT_OBJECTS = 4;
    private static final int PAINT_WATER = 7;
    private static final int PAINT_SKY = 12;
    /** A partir de ce code, le programme est fini. */
    private static final int PAINT_END = 128;

    // --- une porte ou un ascenseur : 36 octets, puis sa liste de murs ---
    private static final int LIFT_HEADER = 36;
    private static final int LIFT_WALL_SIZE = 10;
    /** Fin de la liste globale. */
    private static final int LIFT_END = 999;
    /** Le nombre d'animations d'eau, le meme dans tous les niveaux. */
    private static final int WATER_ANIMS = 21;
    /** Un secteur d'animation d'eau : son rang, puis la position de sa surface. */
    private static final int WATER_ZONE_SIZE = 6;

    /** Dix points de bord par secteur, quarante luminosites — quatre par point. */
    private static final int ZONE_BORDER = 10;
    private static final int ZONE_BRIGHTS = 40;

    private LevelReader() {
    }

    /**
     * Lit le niveau {@code letter} depuis les donnees du jeu.
     *
     * @param mediaRoot racine des donnees, celle qui contient {@code levels/}
     */
    public static Level read(Path mediaRoot, char letter) throws IOException {
        Path dir = mediaRoot.resolve("levels").resolve("LEVEL_" + Character.toUpperCase(letter));
        Path bin = dir.resolve("twolev.bin");
        Path graph = dir.resolve("twolev.graph.bin");
        Path clips = dir.resolve("twolev.clips");
        Path walk = dir.resolve("twolev.map");
        Path fly = dir.resolve("twolev.flymap");
        return parse(new BinaryFile(Files.readAllBytes(bin), bin.toString()),
                new BinaryFile(Files.readAllBytes(graph), graph.toString()),
                new BinaryFile(Files.readAllBytes(clips), clips.toString()),
                new BinaryFile(Files.readAllBytes(walk), walk.toString()),
                new BinaryFile(Files.readAllBytes(fly), fly.toString()), letter);
    }

    /** Un message fait deux lignes de quatre-vingts colonnes. */
    private static final int MESSAGE_LINE = 80;

    private static boolean printable(char c) {
        return c > 0x20 && c < 0x7F || c > 0xA0;
    }

    /**
     * Les textes du niveau, dans la forme que le jeu leur donne au chargement : les deux lignes
     * recollees, et les blancs qui se suivent reduits a un seul.
     *
     * <p>Un message vide mange le dernier caractere de celui qui le precede, s'il remplit toute sa
     * place. C'est un defaut du jeu, et le message 3 du niveau e y perd son point final.
     */
    private static List<String> readMessages(BinaryFile f) {
        List<String> out = new ArrayList<>(MESSAGE_COUNT);
        for (int m = 0; m < MESSAGE_COUNT; m++) {
            String text = compact(splitWords(f.raw(m * MESSAGE_LENGTH, MESSAGE_LENGTH)));
            if (text.isEmpty() && m > 0 && out.get(m - 1).length() == MESSAGE_LENGTH) {
                out.set(m - 1, out.get(m - 1).substring(0, MESSAGE_LENGTH - 1));
            }
            out.add(text);
        }
        out.replaceAll(LevelReader::upToZero);
        return out;
    }

    /**
     * Quand un mot touche chaque cote de la coupure entre les lignes, le jeu les separe d'un blanc
     * et decale la seconde ligne. Son dernier caractere ne bouge pas : c'est l'avant-dernier qui se
     * perd.
     */
    private static String splitWords(String text) {
        if (!printable(text.charAt(MESSAGE_LINE - 1)) || !printable(text.charAt(MESSAGE_LINE))) {
            return text;
        }
        return text.substring(0, MESSAGE_LINE) + ' '
                + text.substring(MESSAGE_LINE, MESSAGE_LENGTH - 2)
                + text.charAt(MESSAGE_LENGTH - 1);
    }

    /** Ne garde qu'un blanc entre deux mots, et aucun aux deux bouts. */
    private static String compact(String text) {
        StringBuilder out = new StringBuilder();
        boolean blank = true;
        for (char c : text.toCharArray()) {
            if (printable(c) || !blank) {
                out.append(c);
            }
            blank = !printable(c);
        }
        if (blank && out.length() > 0) {
            out.setLength(out.length() - 1);
        }
        return out.toString();
    }

    private static String upToZero(String text) {
        int end = text.indexOf(0);
        return (end < 0 ? text : text.substring(0, end)).stripTrailing();
    }

    public static Level parse(BinaryFile f, BinaryFile graph, BinaryFile clipData, BinaryFile walkMap, BinaryFile flyMap,
            char letter) {
        int h = HEADER;
        ClipAssigner clips = new ClipAssigner(clipData);

        List<String> messages = readMessages(f);

        Level.Start s1 = new Level.Start(f.s16(h + PLR1_X), f.s16(h + PLR1_Z), f.s16(h + PLR1_ZONE));
        Level.Start s2 = new Level.Start(f.s16(h + PLR2_X), f.s16(h + PLR2_Z), f.s16(h + PLR2_ZONE));

        // --- les sommets du decor ---
        int nPoints = f.u16(h + NUM_POINTS);
        int pointsAt = f.s32(h + OFFSET_POINTS);
        List<Level.Point> points = new ArrayList<>(nPoints);
        for (int i = 0; i < nPoints; i++) {
            points.add(new Level.Point(f.s16(pointsAt + i * 4), f.s16(pointsAt + i * 4 + 2)));
        }

        // --- le maillage de navigation, juste apres l'en-tete ---
        int nControl = f.u16(h + NUM_CONTROL_POINTS);
        int controlAt = h + HEADER_SIZE;
        List<Level.ControlPoint> control = new ArrayList<>(nControl);
        for (int i = 0; i < nControl; i++) {
            int o = controlAt + i * 8;
            control.add(new Level.ControlPoint(f.s16(o), f.s16(o + 2), f.s16(o + 4), f.s16(o + 6)));
        }

        int[] walk = routes(walkMap, nControl);
        int[] fly = routes(flyMap, nControl);

        List<Level.Entity> entities = readEntities(f, h);

        // Les luminosites de points, puis les points de bord, suivent les sommets du decor, qui
        // sont un de plus que le compte annonce.
        int zoneCount = f.u16(h + NUM_ZONES) + 1;
        int brightsAt = pointsAt + 4 + nPoints * 4;
        int borderAt = brightsAt + zoneCount * ZONE_BRIGHTS * 2;
        List<Level.Zone> zones =
                readZones(f, graph, zoneCount, clips, brightsAt, borderAt);

        // --- les aretes ---
        // Leur nombre n'est ecrit nulle part : elles vont jusqu'au premier secteur.
        int edgesAt = f.s32(h + OFFSET_EDGES);
        int firstZone = Integer.MAX_VALUE;
        for (Level.Zone z : zones) {
            firstZone = Math.min(firstZone, graph.s32(GRAPH_ZONE_TABLE + z.id() * 4));
        }
        int edgeCount = (firstZone - edgesAt) / EDGE_SIZE;
        List<Level.Edge> edges = new ArrayList<>(edgeCount);
        for (int i = 0; i < edgeCount; i++) {
            int e = edgesAt + i * EDGE_SIZE;
            edges.add(new Level.Edge(f.s16(e), f.s16(e + 2), f.s16(e + EDGE_DX),
                    f.s16(e + EDGE_DX + 2), f.s16(e + EDGE_JOIN), f.s16(e + EDGE_DIVIDER),
                    f.s8(e + EDGE_NORMAL), f.s8(e + EDGE_NORMAL + 1)));
        }
        // Le secteur de sortie du niveau se trouve juste avant les aretes.
        int exitZone = f.s16(edgesAt - 2);

        List<Level.Switch> switches = readSwitches(graph, graph.s32(GRAPH_SWITCHES));
        List<Level.Liftable> doors = readLiftables(graph, graph.s32(GRAPH_DOORS));
        List<Level.Liftable> lifts = readLiftables(graph, graph.s32(GRAPH_LIFTS));
        // Les eaux suivent les ascenseurs.
        List<Level.Water> waters = readWaters(graph, endOfLiftables(graph,
                graph.s32(GRAPH_LIFTS)) + 2);

        // La table de voisinage commence ou la distribution des decoupes s'est arretee.
        List<Level.Link> links = readLinks(clipData, clips.end());

        return new Level(Character.toLowerCase(letter), List.copyOf(messages), s1, s2,
                List.copyOf(points), List.copyOf(control), walk, fly, List.copyOf(entities),
                f.u16(h + NUM_OBJECTS) + 1, List.copyOf(edges), List.copyOf(zones), List.copyOf(doors), List.copyOf(lifts), waters,
                List.copyOf(switches), clips.groups(), links, exitZone,
                (f.s32(h + OFFSET_PLAYER1) - f.s32(h + OFFSET_OBJECTS)) / OBJECT_SIZE,
                (f.s32(h + OFFSET_SHOT_DATA) - f.s32(h + OFFSET_OBJECTS)) / OBJECT_SIZE,
                (f.s32(h + OFFSET_ALIEN_SHOT_DATA) - f.s32(h + OFFSET_OBJECTS)) / OBJECT_SIZE,
                f.s16(f.s32(h + OFFSET_OBJECTS) + entities.size() * ENTITY_SIZE + ENT_HEIGHT));
    }

    /** Les secteurs : le fichier graphe dit ou ils sont, le fichier de niveau ce qu'ils sont. */
    private static List<Level.Zone> readZones(BinaryFile f, BinaryFile graph, int count, ClipAssigner clips,
            int brightsAt, int borderAt) {
        List<Level.Zone> out = new ArrayList<>(count);
        for (int id = 0; id < count; id++) {
            int at = graph.s32(GRAPH_ZONE_TABLE + id * 4);
            if (at == 0) {
                continue;
            }
            List<Integer> edgeList = new ArrayList<>();
            int list = at + f.s16(at + ZONE_EDGE_LIST);
            for (int i = 0; i < 512; i++) {
                int e = f.s16(list + i * 2);
                edgeList.add(e);
                if (e == -2) {
                    break;
                }
            }
            out.add(new Level.Zone(
                    id,
                    f.s32(at + ZONE_FLOOR),
                    f.s32(at + ZONE_CEILING),
                    f.s32(at + ZONE_UPPER_FLOOR),
                    f.s32(at + ZONE_UPPER_CEILING),
                    f.s32(at + ZONE_WATER),
                    f.s16(at + ZONE_BRIGHTNESS),
                    f.s16(at + ZONE_UPPER_BRIGHTNESS),
                    f.u8(at + ZONE_CONTROL_POINT),
                    f.u8(at + ZONE_CONTROL_POINT + 1),
                    f.s16(at + ZONE_AMBIENT_MASK),
                    f.s16(at + ZONE_AMBIENT_MASK + 2),
                    f.u8(at + ZONE_BACKDROP) != 0,
                    f.u8(at + ZONE_ECHO),
                    f.s16(at + ZONE_TEL_ZONE),
                    f.s16(at + ZONE_TEL_X),
                    f.s16(at + ZONE_TEL_Z),
                    f.s16(at + ZONE_FLOOR_SOUND),
                    f.s16(at + ZONE_UPPER_FLOOR_SOUND),
                    f.u16(at + ZONE_POINT_COUNT),
                    List.copyOf(edgeList),
                    readVisible(f, at, clips),
                    words(f, borderAt + id * ZONE_BORDER * 2, ZONE_BORDER),
                    words(f, brightsAt + id * ZONE_BRIGHTS * 2, ZONE_BRIGHTS),
                    readGraphics(graph, id, 0),
                    readGraphics(graph, id, 4)));
        }
        return out;
    }

    /**
     * Les secteurs visibles depuis celui-ci. Une ouverture dit seulement si elle a un groupe de
     * decoupe, et pas lequel : c'est {@link ClipAssigner} qui le distribue.
     */
    private static List<Level.Visible> readVisible(BinaryFile f, int zoneAt, ClipAssigner clips) {
        List<Level.Visible> out = new ArrayList<>();
        for (int at = zoneAt + ZONE_VISIBLE; ; at += VISIBLE_SIZE) {
            int zone = f.s16(at);
            if (zone < 0) {
                return List.copyOf(out);
            }
            out.add(new Level.Visible(zone,
                    f.s16(at + VISIBLE_CLIP) < 0 ? null : clips.next(),
                    f.s32(at + VISIBLE_ORDER_MASK)));
        }
    }

    /** La table de voisinage : deux nombres par sommet du decor, jusqu'a la fin du fichier. */
    private static List<Level.Link> readLinks(BinaryFile f, int at) {
        int count = (f.size() - at) / 4;
        List<Level.Link> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(new Level.Link(f.s16(at + i * 4), f.s16(at + i * 4 + 2)));
        }
        return List.copyOf(out);
    }

    /**
     * Distribue les groupes de decoupe aux ouvertures qui en reclament un.
     *
     * <p>Le fichier ne dit pas qui a lequel, tout est dans l'ordre : les secteurs par numero, et
     * leurs ouvertures dans l'ordre de leur liste. Chacune prend le groupe suivant. Un groupe donne
     * les points qui bornent la vue a gauche, puis ceux qui la bornent a droite.
     */
    private static final class ClipAssigner {

        /** Ferme un groupe entier. */
        private static final int GROUP_END = -2;

        private final BinaryFile f;
        private final List<Level.Clip> groups = new ArrayList<>();
        /** Position du prochain groupe, en octets. */
        private int cursor;

        ClipAssigner(BinaryFile f) {
            this.f = f;
        }

        /** Le groupe suivant, attribue a l'ouverture courante. */
        Level.Clip next() {
            int start = cursor;
            int end = start;
            while (f.s16(end) != GROUP_END) {
                end += 2;
            }
            cursor = end + 2;

            List<Integer> left = new ArrayList<>();
            int at = start;
            while (at < end && f.s16(at) >= 0) {
                left.add(f.s16(at));
                at += 2;
            }
            List<Integer> right = new ArrayList<>();
            at += 2;
            while (at < end && f.s16(at) >= 0) {
                right.add(f.s16(at));
                at += 2;
            }

            Level.Clip g = new Level.Clip(start / 2, List.copyOf(left), List.copyOf(right));
            groups.add(g);
            return g;
        }

        List<Level.Clip> groups() {
            return List.copyOf(groups);
        }

        /** Ou le curseur s'est arrete : la table de voisinage commence la. */
        int end() {
            return cursor;
        }
    }

    /**
     * Une table de chemins. Le fichier est toujours prevu pour cent points de controle ; on ne
     * garde que ce que le niveau utilise.
     */
    private static int[] routes(BinaryFile f, int controlPoints) {
        int[] out = new int[controlPoints * Level.ROUTE_STRIDE];
        for (int i = 0; i < out.length; i++) {
            out[i] = f.u8(i);
        }
        return out;
    }

    /** Une suite d'entiers de seize bits signes. */
    private static List<Integer> words(BinaryFile f, int at, int count) {
        List<Integer> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(f.s16(at + i * 2));
        }
        return List.copyOf(out);
    }

    /** Les huit interrupteurs ; un emplacement vide commence par une valeur negative. */
    private static List<Level.Switch> readSwitches(BinaryFile graph, int at) {
        List<Level.Switch> out = new ArrayList<>(SWITCH_COUNT);
        for (int i = 0; i < SWITCH_COUNT; i++) {
            int o = at + i * SWITCH_SIZE;
            out.add(new Level.Switch(i, graph.s16(o) >= 0, graph.s16(o + SWITCH_POINT),
                    graph.s32(o + SWITCH_WALL)));
        }
        return out;
    }

    /**
     * L'habillage d'un etage de secteur, ou {@code null} s'il n'y en a pas.
     *
     * @param half 0 pour l'etage bas, 4 pour l'etage haut
     */
    private static Level.Graphics readGraphics(BinaryFile graph, int zoneId, int half) {
        int table = graph.s32(GRAPH_ZONE_GRAPHICS);
        int at = graph.s32(table + zoneId * GRAPHICS_ENTRY + half);
        if (at == 0) {
            return null;
        }
        return new Level.Graphics(graph.s16(at), at, readProgram(graph, at + 2));
    }

    /** Les commandes d'un habillage. Un code inconnu se passe, comme dans le jeu. */
    private static List<Level.Paint> readProgram(BinaryFile graph, int at) {
        List<Level.Paint> out = new ArrayList<>();
        while (true) {
            int tag = graph.u16(at);
            at += 2;
            int op = tag & 0xFF;
            if (op >= PAINT_END) {
                return List.copyOf(out);
            }
            switch (op) {
                case PAINT_WALL -> {
                    out.add(readWall(graph, at, tag, at - 2));
                    at += Level.Wall.SIZE;
                }
                case PAINT_FLOOR, PAINT_CEILING, PAINT_WATER -> {
                    // Le contour est referme : autant de mots que de cotes, plus un.
                    int sides = graph.s16(at + 2) + 1;
                    out.add(readFlat(graph, at, tag, at - 2, op, sides));
                    at += 4 + (sides + 1) * 2 + 6;
                }
                case PAINT_OBJECTS -> {
                    out.add(new Level.Objects(tag, Level.Objects.Moment.of(graph.s16(at))));
                    at += 2;
                }
                case PAINT_SKY -> out.add(new Level.Sky(tag));
                default -> out.add(new Level.Unknown(tag));
            }
        }
    }

    private static Level.Wall readWall(BinaryFile g, int at, int tag, int offset) {
        return new Level.Wall(tag, offset,
                g.s16(at), g.s16(at + 2),
                g.u8(at + 4), g.u8(at + 5),
                g.s16(at + 6),
                g.u16(at + 8),
                g.u16(at + 10),
                g.s16(at + 12),
                g.u8(at + 14), g.u8(at + 15), g.u8(at + 16), g.u8(at + 17),
                g.s32(at + 18), g.s32(at + 22),
                g.s8(at + 26), g.u8(at + 27));
    }

    /** Une surface horizontale, dont la taille depend du nombre de cotes. */
    private static Level.Flat readFlat(BinaryFile g, int at, int tag, int offset, int op, int sides) {
        List<Level.FlatPoint> outline = new ArrayList<>(sides + 1);
        for (int i = 0; i <= sides; i++) {
            int w = g.u16(at + 4 + i * 2);
            outline.add(new Level.FlatPoint(w & 0x0FFF, w >>> 12));
        }
        int tail = at + 4 + (sides + 1) * 2;
        return new Level.Flat(tag, offset, Level.Surface.of(op), g.s16(at),
                List.copyOf(outline), g.s16(tail), g.s16(tail + 2), g.s16(tail + 4));
    }

    /**
     * Les portes ou les ascenseurs, chacun suivi de sa liste de murs qu'une arete negative ferme.
     */
    private static List<Level.Liftable> readLiftables(BinaryFile graph, int at) {
        List<Level.Liftable> out = new ArrayList<>();
        if (at <= 0) {
            return out;
        }
        while (true) {
            int bottom = graph.s16(at);
            if (bottom == LIFT_END) {
                return List.copyOf(out);
            }
            List<Level.Liftable.Wall> walls = new ArrayList<>();
            int w = at + LIFT_HEADER;
            while (true) {
                int edge = graph.s16(w);
                if (edge < 0) {
                    break;
                }
                walls.add(new Level.Liftable.Wall(edge, graph.s32(w + 2), graph.s32(w + 6)));
                w += LIFT_WALL_SIZE;
            }
            out.add(new Level.Liftable(
                    out.size(), bottom, graph.s16(at + 2), graph.s16(at + 4), graph.s16(at + 6),
                    graph.s16(at + 8), graph.s16(at + 10), graph.s16(at + 12),
                    graph.s16(at + 14), graph.s16(at + 16), graph.s16(at + 18),
                    graph.s16(at + 20), graph.s16(at + 22), graph.s16(at + 24),
                    graph.s16(at + 30), graph.u8(at + 34), graph.u8(at + 35),
                    graph.s32(at + 26),
                    List.copyOf(walls)));
            at = w + 2;
        }
    }

    /** Ou la liste des portes ou des ascenseurs finit. */
    private static int endOfLiftables(BinaryFile graph, int at) {
        if (at <= 0) {
            return at;
        }
        while (graph.s16(at) != LIFT_END) {
            int w = at + LIFT_HEADER;
            while (graph.s16(w) >= 0) {
                w += LIFT_WALL_SIZE;
            }
            at = w + 2;
        }
        return at;
    }

    /**
     * Les animations d'eau, chacune suivie de sa liste de secteurs qu'une valeur negative ferme.
     */
    private static List<Level.Water> readWaters(BinaryFile graph, int at) {
        List<Level.Water> out = new ArrayList<>(WATER_ANIMS);
        for (int i = 0; i < WATER_ANIMS; i++) {
            int top = graph.s32(at);
            int bottom = graph.s32(at + 4);
            int position = graph.s32(at + 8);
            int speed = graph.s16(at + 12);
            List<Integer> zones = new ArrayList<>();
            List<Integer> graphics = new ArrayList<>();
            int z = at + 14;
            while (graph.s16(z) >= 0) {
                zones.add(graph.s16(z));
                graphics.add(graph.s32(z + 2));
                z += WATER_ZONE_SIZE;
            }
            out.add(new Level.Water(i, top, bottom, position, speed, List.copyOf(zones),
                    List.copyOf(graphics)));
            at = z + 2;
        }
        return List.copyOf(out);
    }

    /**
     * Les entites, jusqu'a la premiere dont le rang de point est negatif. Leur position est dans
     * une table a part, que ce rang designe.
     */
    private static List<Level.Entity> readEntities(BinaryFile f, int h) {
        int at = f.s32(h + OFFSET_OBJECTS);
        int positionsAt = f.s32(h + OFFSET_OBJECT_POINTS);
        List<Level.Entity> out = new ArrayList<>();
        for (int o = at; ; o += ENTITY_SIZE) {
            int pointIndex = f.s16(o + ENT_POINT_INDEX);
            if (pointIndex < 0) {
                break;
            }
            int p = positionsAt + (pointIndex & 0xFFFF) * 8;
            out.add(new Level.Entity(
                    Level.Kind.of(f.u8(o + ENT_TYPE_ID)),
                    f.u8(o + ENT_DEF),
                    f.s16(p),
                    f.s16(p + 4),
                    f.s16(o + ENT_ZONE),
                    f.u8(o + ENT_UPPER_ZONE),
                    f.s16(o + ENT_BRIGHTNESS),
                    f.s32(o + ENT_UNLOCKS),
                    f.s16(o + ENT_MESSAGE),
                    f.u16(o + ENT_ANGLE),
                    f.u8(o + ENT_HIT_POINTS),
                    f.s8(o + ENT_TEAM),
                    f.s8(o + ENT_MODE),
                    f.s16(o + ENT_CONTROL_POINT),
                    f.s16(o + ENT_TARGET_CONTROL_POINT),
                    f.s16(o + ENT_HEIGHT),
                    f.u16(o + ENT_TIMER1),
                    pointIndex));
        }
        return out;
    }
}
