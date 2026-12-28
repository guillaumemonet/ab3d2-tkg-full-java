package ab3d2.full;

import ab3d2.full.boot.ProgramTables;
import ab3d2.full.defs.Database;
import ab3d2.full.defs.DatabaseReader;
import ab3d2.full.level.Backdrop;
import ab3d2.full.level.Level;
import ab3d2.full.level.Palette;
import ab3d2.full.level.LevelReader;
import ab3d2.full.level.FloorTexture;
import ab3d2.full.level.ShadeTable;
import ab3d2.full.level.SpriteSheet;
import ab3d2.full.level.TextureMaps;
import ab3d2.full.level.VectorModel;
import ab3d2.full.level.WaterFrames;
import ab3d2.full.level.WallTexture;
import ab3d2.full.render.EdgePvs;

import fr.eloane.kit.data.Saves;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ou trouver les donnees du jeu, et comment les ouvrir.
 *
 * <p>Une seule source, les disquettes du joueur, montees en memoire depuis leurs images ADF ({@link
 * ab3d2.full.boot.AdfVolume}). Les tables que le jeu portait dans son executable sont relues dans
 * celui-ci, sur la meme disquette ({@link ab3d2.full.boot.ProgramTables}).
 *
 * <p>Tout se lit une fois et se garde : rien ne modifie ces donnees.
 */
public final class Data {

    private static final Map<String, Level> LEVELS = new HashMap<>();
    private static final Map<String, EdgePvs> EDGE_PVS = new HashMap<>();
    private static final Map<String, List<WallTexture>> WALLS = new HashMap<>();
    private static final Map<String, FloorTexture> FLOORS = new HashMap<>();
    private static ShadeTable shades;
    private static TextureMaps textureMaps;
    private static byte[] guff;
    private static byte[] shimmer;
    private static final Map<String, byte[]> MENU = new HashMap<>();
    private static byte[] wellDone;
    private static WaterFrames water;
    private static Backdrop sky;
    private static final Map<Integer, SpriteSheet> SHEETS = new HashMap<>();
    private static final Map<Integer, VectorModel> MODELS = new HashMap<>();
    private static Database database;
    private static Palette palette;
    private static SinCos sinCos;
    private static int[] iterations;
    private static byte[] borderPacked;
    private static byte[] borderChars;
    private static byte[] scrollFont;
    private static byte[] glyphSpacing;

    private Data() {
    }

    /** Les disquettes montees en memoire ; null tant que rien ne les a montees. */
    private static volatile Path media;

    /**
     * La racine des donnees : un volume en memoire.
     *
     * <p>Le lanceur la pose par {@link #useMedia} ; a defaut (outils, verifications), les
     * disquettes sont cherchees et montees au premier appel.
     */
    public static Path media() {
        Path m = media;
        if (m == null) {
            synchronized (Data.class) {
                m = media;
                if (m == null) {
                    try {
                        m = ab3d2.full.boot.AdfVolume.find();
                    } catch (IOException e) {
                        throw new UncheckedIOException("donnees du jeu illisibles", e);
                    }
                    media = m;
                }
            }
        }
        return m;
    }

    /** Pose la racine des donnees : les disquettes montees par le lanceur. */
    public static void useMedia(Path root) {
        media = root;
    }

    /**
     * Ou le jeu ecrit ses sauvegardes et ses reglages. Le lanceur en decide : un bon dossier n'est
     * pas le meme sur un ordinateur et sur un telephone.
     */
    public static Saves saves() {
        return Saves.of(Path.of(System.getProperty("ab3d2.save", "run")));
    }

    /** Un niveau, designe par sa lettre. */
    public static Level level(char letter) {
        return LEVELS.computeIfAbsent(String.valueOf(Character.toLowerCase(letter)), k -> {
            try {
                return LevelReader.read(media(), k.charAt(0));
            } catch (IOException e) {
                throw new UncheckedIOException("niveau " + k + " illisible", e);
            }
        });
    }

    /**
     * Le decoupage de la visibilite par ouverture, pour un niveau. Il se deduit du niveau seul,
     * mais il est long a etablir.
     */
    public static EdgePvs edgePvs(char letter) {
        return EDGE_PVS.computeIfAbsent(String.valueOf(Character.toLowerCase(letter)),
                k -> new EdgePvs(level(k.charAt(0))));
    }

    /** La base de liaison. */
    public static synchronized Database database() {
        if (database == null) {
            try {
                database = DatabaseReader.read(media());
            } catch (IOException e) {
                throw new UncheckedIOException("base de liaison illisible", e);
            }
        }
        return database;
    }

    /**
     * Pour chaque largeur de bande de mur a l'ecran : dans la moitie basse, le decalage qui donne
     * le pas de texture (la puissance de deux immediatement superieure) ; dans la haute, le nombre
     * de pas moins un.
     */
    public static synchronized int[] iterations() {
        if (iterations == null) {
            byte[] raw = programTable("includes", "iterfile");
            iterations = new int[raw.length / 4];
            for (int i = 0; i < iterations.length; i++) {
                iterations[i] = ((raw[i * 4] & 0xFF) << 24) | ((raw[i * 4 + 1] & 0xFF) << 16)
                        | ((raw[i * 4 + 2] & 0xFF) << 8) | (raw[i * 4 + 3] & 0xFF);
            }
        }
        return iterations;
    }

    /**
     * Les textures de mur d'un niveau, dans l'ordre ou il y renvoie ; un emplacement sans nom reste
     * null. Un niveau peut remplacer une texture par un fichier range avec lui, ce qu'aucun ne
     * fait.
     */
    public static synchronized List<WallTexture> walls(char letter) {
        return WALLS.computeIfAbsent(String.valueOf(Character.toLowerCase(letter)), k -> {
            List<WallTexture> out = new ArrayList<>();
            for (Database.Resource r : database().wallTextures()) {
                Path override = asset("ab3:levels/level_" + k.charAt(0) + "/wall_"
                        + "0123456789ABCDEF".charAt(r.index()) + ".256wad");
                Path file = override != null ? override : asset(r.file());
                if (file == null) {
                    out.add(null);
                    continue;
                }
                try {
                    out.add(WallTexture.read(file));
                } catch (IOException e) {
                    throw new UncheckedIOException("texture illisible : " + file, e);
                }
            }
            return out;
        });
    }

    /** Le bloc des textures de sol d'un niveau, qu'il peut remplacer comme celles des murs. */
    public static synchronized FloorTexture floors(char letter) {
        return FLOORS.computeIfAbsent(String.valueOf(Character.toLowerCase(letter)), k -> {
            Path override = asset("ab3:levels/level_" + k.charAt(0) + "/floortile");
            Path file = override != null ? override : asset(database().floorFile());
            if (file == null) {
                throw new IllegalStateException("bloc de textures de sol introuvable");
            }
            try {
                return FloorTexture.read(file);
            } catch (IOException e) {
                throw new UncheckedIOException("bloc de sols illisible : " + file, e);
            }
        });
    }

    /** La table d'ombrage, commune a tout le jeu. */
    public static synchronized ShadeTable shades() {
        if (shades == null) {
            Path file = asset(database().texturePaletteFile());
            if (file == null) {
                throw new IllegalStateException("table d'ombrage introuvable");
            }
            try {
                shades = ShadeTable.read(file);
            } catch (IOException e) {
                throw new UncheckedIOException("table d'ombrage illisible : " + file, e);
            }
        }
        return shades;
    }

    /** Le bloc de textures des modeles en relief, commun a tout le jeu. */
    public static synchronized TextureMaps textureMaps() {
        if (textureMaps == null) {
            Path file = asset(database().textureFile());
            if (file == null) {
                throw new IllegalStateException("bloc de textures introuvable");
            }
            try {
                textureMaps = TextureMaps.read(file);
            } catch (IOException e) {
                throw new UncheckedIOException("bloc de textures illisible : " + file, e);
            }
        }
        return textureMaps;
    }

    /**
     * Ou se trouve un fichier que le jeu designe a la mode Amiga, comme {@code
     * TKG1:WALLINC/STONEWALL.256WAD}. Le nom du volume ne compte pas, la casse non plus. Rend
     * {@code null} si le nom est vide ou si rien ne correspond.
     */
    public static Path asset(String amigaPath) {
        String rest = amigaPath.trim();
        int colon = rest.indexOf(':');
        if (colon >= 0) {
            rest = rest.substring(colon + 1);
        }
        if (rest.isEmpty()) {
            return null;
        }
        Path at = media();
        for (String step : rest.split("/")) {
            Path exact = at.resolve(step);
            if (Files.exists(exact)) {
                at = exact;
                continue;
            }
            Path found = null;
            try (var entries = Files.list(at)) {
                found = entries.filter(p -> p.getFileName().toString().equalsIgnoreCase(step))
                        .findFirst().orElse(null);
            } catch (IOException e) {
                return null;
            }
            if (found == null) {
                return null;
            }
            at = found;
        }
        return at;
    }

    /**
     * La grille d'eclairage des sprites, d'ou sort la tache de lumiere qu'une image eclairee porte
     * sur elle : sept lignes de sept valeurs dans des lignes de seize octets, pour seize positions
     * du point le plus clair.
     */
    public static synchronized byte[] guff() {
        if (guff == null) {
            guff = programTable("includes", "guff");
        }
        return guff;
    }

    /**
     * La table de la dematerialisation : huit blocs de 1024 decalages, un par octet ({@link
     * ab3d2.full.render.Shimmer}).
     */
    public static synchronized byte[] shimmer() {
        if (shimmer == null) {
            shimmer = programTable("includes", "shimmerfile");
        }
        return shimmer;
    }

    /** Le morceau qui salue un niveau termine. */
    public static synchronized byte[] wellDone() {
        if (wellDone == null) {
            wellDone = module("quietwelldone");
        }
        return wellDone;
    }

    /**
     * Le morceau de la mort du joueur : en 1996, le meme que {@link #wellDone()}. Celui de Rebuilt
     * est un ajout.
     */
    public static byte[] gameOver() {
        return wellDone();
    }

    private static byte[] module(String nom) {
        return programTable("includes", nom);
    }

    /** Un fichier du menu : son fond, sa police, ses credits, ses palettes. */
    public static synchronized byte[] menu(String nom) {
        return MENU.computeIfAbsent(nom, k -> programTable("menu", k));
    }

    /** Le sinus qui promene les etincelles du menu : un tour en 512 pas, d'amplitude 1023. */
    public static short[] menuSines() {
        short[] t = new short[512];
        java.nio.ByteBuffer.wrap(menu("sines")).asShortBuffer().get(t);
        return t;
    }

    /**
     * Le texte qui ouvre les niveaux, seize lignes chacun, ou {@code null} s'il manque : on s'en
     * passe alors.
     */
    public static synchronized byte[] story() {
        if (story == null) {
            Path file = asset("ab3:includes/TEXT_FILE");
            if (file == null) {
                return null;
            }
            try {
                story = Files.readAllBytes(file);
            } catch (IOException e) {
                return null;
            }
        }
        return story;
    }

    private static byte[] story;

    /**
     * La police du recit et de l'epilogue : seize lignes de seize pixels par caractere, a partir de
     * l'espace.
     */
    public static synchronized byte[] endFont() {
        if (endFont == null) {
            endFont = programTable("endfont0");
        }
        return endFont;
    }

    /** La largeur propre de chaque caractere de {@link #endFont()}. */
    public static synchronized byte[] charWidths() {
        if (charWidths == null) {
            charWidths = programTable("charwidths0");
        }
        return charWidths;
    }

    private static byte[] endFont;
    private static byte[] charWidths;

    /** Les huit images de l'ondulation de l'eau. */
    public static synchronized WaterFrames water() {
        if (water == null) {
            water = WaterFrames.of(programTable("waterfile"));
        }
        return water;
    }

    /** L'image du ciel. Son fichier dit « packed » et ne l'est pas. */
    public static synchronized Backdrop sky() {
        if (sky == null) {
            Path file = asset("ab3:includes/rawbackpacked");
            if (file == null) {
                throw new IllegalStateException("image du ciel introuvable");
            }
            try {
                sky = Backdrop.read(file);
            } catch (IOException e) {
                throw new UncheckedIOException("image du ciel illisible : " + file, e);
            }
        }
        return sky;
    }

    /**
     * Un modele en relief, par son rang dans la base de liaison. Plusieurs rangs peuvent nommer le
     * meme fichier.
     */
    public static synchronized VectorModel model(int index) {
        return MODELS.computeIfAbsent(index, k -> {
            String nom = database().vectorModels().get(k).file().trim();
            Path f = asset(nom);
            if (f == null) {
                throw new IllegalStateException("modele introuvable : " + nom);
            }
            try {
                return VectorModel.read(f, database().vectorModels().get(k).name());
            } catch (IOException e) {
                throw new UncheckedIOException("modele illisible : " + nom, e);
            }
        });
    }

    /**
     * Une feuille de sprites, par son rang dans la base de liaison : trois fichiers du meme nom.
     */
    public static synchronized SpriteSheet sheet(int index) {
        return SHEETS.computeIfAbsent(index, k -> {
            String nom = database().spriteSheets().get(k).file().trim();
            Path wad = asset(nom + ".wad");
            Path ptr = asset(nom + ".ptr");
            Path pal = asset(nom + ".256pal");
            if (wad == null || ptr == null || pal == null) {
                throw new IllegalStateException("feuille de sprites incomplete : " + nom);
            }
            try {
                return SpriteSheet.read(wad, ptr, pal);
            } catch (IOException e) {
                throw new UncheckedIOException("feuille illisible : " + nom, e);
            }
        });
    }

    /** Les 256 couleurs de l'ecran. */
    public static synchronized Palette palette() {
        if (palette == null) {
            Path file = asset("EDIT/Includes/256pal");
            if (file == null) {
                throw new IllegalStateException("palette d'ecran introuvable");
            }
            try {
                palette = Palette.read(file);
            } catch (IOException e) {
                throw new UncheckedIOException("palette illisible : " + file, e);
            }
        }
        return palette;
    }

    /** La table de sinus. */
    public static synchronized SinCos sinCos() {
        if (sinCos == null) {
            sinCos = SinCos.of(programTable("bigsine"));
        }
        return sinCos;
    }

    /** L'image de la bordure, 320 sur 256, huit images d'un bit par pixel l'une apres l'autre. */
    public static synchronized byte[] borderPacked() {
        if (borderPacked == null) {
            borderPacked = programTable("includes", "newborderpacked");
        }
        return borderPacked;
    }

    /**
     * Les chiffres du tableau de bord : trois jeux de dix chiffres de huit pixels sur cinq pour les
     * cases d'armes, puis deux de huit sur sept pour les compteurs.
     */
    public static synchronized byte[] borderChars() {
        if (borderChars == null) {
            borderChars = programTable("includes", "bordercharsraw");
        }
        return borderChars;
    }

    /** La police des messages : deux cent cinquante-six glyphes de huit sur huit, un bit par pixel. */
    public static synchronized byte[] scrollFont() {
        if (scrollFont == null) {
            scrollFont = programTable("includes", "scrollfont");
        }
        return scrollFont;
    }

    /**
     * L'espacement de chaque caractere de {@link #scrollFont()} : quatre bits hauts pour avancer
     * apres lui, quatre bits bas pour reculer avant de le poser.
     */
    public static synchronized byte[] glyphSpacing() {
        if (glyphSpacing == null) {
            glyphSpacing = programTable("includes", "glyph_spacing.bin");
        }
        return glyphSpacing;
    }

    /** Un texte que le jeu portait dans son executable. */
    public static String text(String nom) {
        return new String(programTable(nom), java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    /** L'un des messages de reglage, qui se suivent par cent soixante caracteres. */
    public static String screenText(String nom, int rang) {
        return text("textes/" + nom).substring(rang * 160, (rang + 1) * 160);
    }

    /** Une table que le jeu portait dans son executable ({@link ProgramTables}). */
    static synchronized byte[] programTable(String... parts) {
        String chemin = String.join("/", parts);
        Path volume = media();
        if (program == null || programVolume != volume) {
            try {
                program = ProgramTables.read(volume);
                programVolume = volume;
            } catch (IOException e) {
                throw new UncheckedIOException("tables du programme illisibles", e);
            }
        }
        byte[] table = program.get(chemin);
        if (table == null) {
            throw new IllegalStateException("table absente de l'executable : " + chemin);
        }
        return table;
    }

    private static ProgramTables program;
    private static Path programVolume;
}
