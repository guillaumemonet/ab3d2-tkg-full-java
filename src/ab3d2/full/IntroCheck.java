package ab3d2.full;

import ab3d2.full.intro.Intro;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

/**
 * L'INTRO, confrontee au portage image par image.
 *
 * <p>L'intro ne depend de rien, ni du joueur ni du hasard : elle se joue toujours pareille. Toutes
 * ses images sont donc comparees, de la premiere a la derniere, par l'empreinte de leurs couleurs
 * ; leur nombre dit la duree. La musique convertie et l'image ou elle part le sont aussi.
 *
 * <p>Le portage est lui-meme verifie contre le code d'origine execute.
 */
public final class IntroCheck {

    private IntroCheck() {
    }

    public static void main(String[] args) throws Exception {
        JsonObject ref;
        try (Reader r = Files.newBufferedReader(Path.of(System.getProperty("ab3d2.intro", "intro.json")))) {
            ref = JsonParser.parseReader(r).getAsJsonObject();
        }
        JsonArray frames = ref.getAsJsonArray("frames");
        Intro intro = new Intro();
        int faults = 0;
        faults += compare("largeur", ref.get("width").getAsInt(), intro.width());
        faults += compare("hauteur", ref.get("height").getAsInt(), intro.height());

        int count = 0;
        int wrong = 0;
        int musicStart = 0;
        while (intro.frame(false)) {
            count++;
            if (intro.musicStarts()) {
                musicStart = count;
            }
            if (count > frames.size()) {
                break;
            }
            String expected = frames.get(count - 1).getAsString();
            String found = hex(colours(intro.argb()));
            if (!expected.equals(found) && ++wrong <= 10) {
                System.out.println("  image " + count + " : " + found + " au lieu de " + expected);
            }
        }
        faults += wrong;
        faults += compare("nombre d'images", frames.size(), count);
        faults += compare("depart de la musique", ref.get("musicStart").getAsInt(), musicStart);
        faults += compare("taille de la musique", ref.get("musicBytes").getAsInt(), intro.music().length);
        if (!ref.get("musicCrc").getAsString().equals(hex(intro.music()))) {
            System.out.println("  la musique convertie differe");
            faults++;
        }

        // Le tir : l'intro s'arrete aussitot et ne reprend pas.
        Intro skipped = new Intro();
        for (int i = 0; i < 100; i++) {
            skipped.frame(false);
        }
        if (skipped.frame(true) || skipped.showing() || skipped.frame(false)) {
            System.out.println("  le tir ne passe pas l'intro");
            faults++;
        }

        System.out.printf("intro : %d images comparees, %d differentes%n", count, wrong);
        if (faults > 0) {
            System.out.println("INTRO : " + faults + " ECARTS");
            System.exit(1);
        }
        System.out.println("INTRO IDENTIQUE AU PORTAGE");
    }

    private static int compare(String what, int expected, int found) {
        if (expected == found) {
            return 0;
        }
        System.out.println("  " + what + " : " + found + " au lieu de " + expected);
        return 1;
    }

    /** Les couleurs de l'image, trois octets par pixel. */
    private static byte[] colours(int[] argb) {
        byte[] bytes = new byte[argb.length * 3];
        int at = 0;
        for (int c : argb) {
            bytes[at++] = (byte) (c >> 16);
            bytes[at++] = (byte) (c >> 8);
            bytes[at++] = (byte) c;
        }
        return bytes;
    }

    private static String hex(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data);
        return String.format("%08x", crc.getValue());
    }
}
