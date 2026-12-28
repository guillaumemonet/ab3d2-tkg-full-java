package ab3d2.full.boot;

import fr.eloane.kit.amiga.pack.SbPack;
import fr.eloane.kit.amiga.pack.StoneCracker;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

/**
 * Les tables que le jeu portait dans son executable (tables du rendu, polices, bordure, images du
 * menu, module de fin), relues dans celui de la disquette du joueur.
 *
 * <p>Aucune n'est livree en fichier separe ni versionnee ici : le depot ne note que leur place,
 * dans {@code data/ab3d2/full/tkg-exe.properties}.
 */
public final class ProgramTables {

    private static final String LAYOUT = "/ab3d2/full/tkg-exe.properties";
    private static final String INTRO_LAYOUT = "/ab3d2/full/intro-exe.properties";
    private static final String GLYPH_SPACING = "includes/glyph_spacing.bin";

    private final Properties layout;
    private final byte[] program;

    private ProgramTables(Properties layout, byte[] program) {
        this.layout = layout;
        this.program = program;
    }

    /** Les tables du moteur, dans {@code TKG}. */
    public static ProgramTables read(Path volume) throws IOException {
        return read(volume, "TKG", LAYOUT);
    }

    /** Celles de l'intro, qui est un programme a part ({@code intro.exe}). */
    public static ProgramTables readIntro(Path volume) throws IOException {
        return read(volume, "intro.exe", INTRO_LAYOUT);
    }

    /** Depaquete un executable du volume et verifie que c'est l'edition decrite. */
    private static ProgramTables read(Path volume, String name, String resource) throws IOException {
        Properties layout = new Properties();
        try (InputStream in = ProgramTables.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("ressource absente : " + resource);
            }
            layout.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        byte[] program;
        try {
            program = StoneCracker.unpackExeStream(Files.readAllBytes(volume.resolve(name)));
        } catch (RuntimeException e) {
            throw new IOException("executable " + name + " illisible", e);
        }
        int expected = Integer.decode(layout.getProperty("unpacked").trim());
        if (program.length != expected) {
            throw new IOException("executable " + name + " d'une autre edition : " + program.length
                    + " octets depackes au lieu de " + expected);
        }
        return new ProgramTables(layout, program);
    }

    /** Une table, par son nom, ou {@code null} si l'executable ne l'a pas. */
    public byte[] get(String path) {
        if (path.equals(GLYPH_SPACING)) {
            return glyphSpacing(get("includes/scrollfont"));
        }
        String place = path.equals("unpacked") ? null : layout.getProperty(path);
        if (place == null) {
            return null;
        }
        String[] f = place.trim().split("\\s+");
        int at = Integer.decode(f[0]);
        int length = Integer.decode(f[1]);
        if (f.length < 3) {
            return Arrays.copyOfRange(program, at, at + length);
        }
        byte[] data = SbPack.unpack(Arrays.copyOfRange(program, at,
                at + 12 + s32(program, at + 8)));   // sa taille est au bout de l'en-tete
        if (data.length != length) {
            throw new IllegalStateException(path + " : " + data.length + " octets au lieu de " + length);
        }
        return data;
    }

    /** L'avance et la marge gauche de chaque caractere, deduites du dessin de la police. */
    private static byte[] glyphSpacing(byte[] font) {
        byte[] spacing = new byte[256];
        for (int i = 0; i < 256; ++i) {
            int left = 0;
            int width = 4;
            int mask = 0;
            for (int row = 0; row < 8; ++row) {
                mask |= font[i * 8 + row] & 0xFF;
            }
            if (mask != 0) {
                left = Integer.numberOfLeadingZeros(mask) - 24;
                width = 9 - left - Integer.numberOfTrailingZeros(mask);
            }
            spacing[i] = (byte) (width << 4 | left);
        }
        return spacing;
    }

    private static int s32(byte[] b, int o) {
        return (b[o] & 0xFF) << 24 | (b[o + 1] & 0xFF) << 16 | (b[o + 2] & 0xFF) << 8 | b[o + 3] & 0xFF;
    }
}
