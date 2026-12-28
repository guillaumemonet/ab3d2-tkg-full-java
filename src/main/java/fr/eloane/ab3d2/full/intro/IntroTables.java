package fr.eloane.ab3d2.full.intro;

import fr.eloane.ab3d2.full.boot.ProgramTables;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;

/**
 * Ce que l'intro porte dans son executable : palettes, sinus, titre, logos et musique.
 *
 * <p>{@code intro.exe} est un programme a part, sur la disquette de demarrage ; ses tables sont
 * relues la-dedans comme celles du moteur ({@link ProgramTables}).
 */
final class IntroTables {

    /** Les couleurs du sol, {@code 0xRRGGBB} ; le programme calcule les seize dernieres. */
    final int[] floorPalette;

    /** Les 128 couleurs des logos : 64 pour Team17, 64 pour Ocean. */
    final int[] logoPalette;

    /** Le degrade de l'eclat, du bord au coeur. */
    final int[] flarePalette;

    /** Un tour de sinus en 512 pas, amplitude 1023. */
    private final short[] sines = new short[512];

    /** Le titre a graver, colonne par colonne ; 0 : rien, 1 a 15 : hauteur. */
    final byte[] title;

    /** Les logos, un octet par pixel. */
    final byte[] team17;
    final byte[] ocean;

    /** La musique, au format ProRunner. */
    final byte[] music;

    private IntroTables(ProgramTables exe) {
        floorPalette = colours(exe.get("floor.pal"));
        logoPalette = colours(exe.get("logos.pal"));
        flarePalette = colours(exe.get("flare.pal"));
        ByteBuffer.wrap(exe.get("sines")).asShortBuffer().get(sines);
        title = exe.get("title");
        team17 = exe.get("team17");
        ocean = exe.get("ocean");
        music = exe.get("music.pru");
    }

    static IntroTables read(Path volume) throws IOException {
        return new IntroTables(ProgramTables.readIntro(volume));
    }

    /** Le sinus d'un angle en 512es de tour. */
    int sine(int angle) {
        return sines[angle & 511];
    }

    private static int[] colours(byte[] data) {
        int[] rgb = new int[data.length / 4];
        ByteBuffer.wrap(data).asIntBuffer().get(rgb);
        return rgb;
    }
}
