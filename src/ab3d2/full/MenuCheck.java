package ab3d2.full;

import ab3d2.full.menu.MenuFire;
import ab3d2.full.menu.MenuPalette;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Le menu, calque par calque : le bruit, le fond, le texte d'une chaine connue, puis le feu a six
 * instants ; et sa palette, calculee et non lue.
 *
 * <p>Le texte et le bruit nourrissent le feu : un octet faux chez eux le fausse tout entier.
 *
 * <p>Le releve range chaque calque en images d'un bit par pixel, le fond en double exemplaire ;
 * {@link #planes} remet ceux du jeu sous cette forme.
 */
public final class MenuCheck {

    private MenuCheck() {
    }

    private static int ecarts;
    private static int octets;

    public static void main(String[] args) throws Exception {
        Path ref = Path.of(System.getProperty("ab3d2.menufx", "menufx.json"));
        JsonObject racine;
        try (Reader r = Files.newBufferedReader(ref)) {
            racine = JsonParser.parseReader(r).getAsJsonObject();
        }
        Base64.Decoder d = Base64.getDecoder();

        MenuFire feu = new MenuFire(Data.menu("back2.raw"), Data.menu("font16x16.raw2"), Data.menuSines());

        comparer("la source de bruit", d.decode(racine.get("noise").getAsString()), planes(feu.noise(), 1, 1));
        comparer("le fond", d.decode(racine.get("background").getAsString()),
                planes(feu.background(), 2, 2));

        MenuPalette pal = new MenuPalette(Data.menu("back.pal"), Data.menu("firepal.pal2"),
                Data.menu("font16x16.pal2"));
        JsonArray couleurs = racine.getAsJsonArray("palette");
        for (int c = 0; c < couleurs.size(); c++) {
            octets++;
            long attendu = couleurs.get(c).getAsLong() & 0xFFFFFF;
            if (attendu != (pal.at(c) & 0xFFFFFF)) {
                if (ecarts < 10) {
                    System.out.printf("  ECART palette rang %d : attendu %06X, obtenu %06X%n",
                            c, attendu, pal.at(c) & 0xFFFFFF);
                }
                ecarts++;
            }
        }

        feu.clearText();
        feu.print(racine.get("text").getAsString(), racine.get("textX").getAsInt(),
                racine.get("textY").getAsInt());
        comparer("le texte", d.decode(racine.get("fontPlanes").getAsString()),
                planes(feu.text(), 3, 1));

        int courant = 0;
        for (var e : racine.getAsJsonArray("steps")) {
            JsonObject pas = e.getAsJsonObject();
            int cible = pas.get("frame").getAsInt();
            while (courant < cible) {
                feu.frame();
                courant++;
            }
            if (feu.counter() != pas.get("counter").getAsLong()) {
                System.out.printf("  ECART compteur a l'image %d : attendu %d, obtenu %d%n",
                        cible, pas.get("counter").getAsLong(), feu.counter());
                ecarts++;
            }
            if (feu.scrollLine() != (pas.get("screenpos").getAsInt() & 255)) {
                System.out.printf("  ECART defilement a l'image %d : attendu %d, obtenu %d%n",
                        cible, pas.get("screenpos").getAsInt() & 255, feu.scrollLine());
                ecarts++;
            }
            comparer("le feu a l'image " + cible,
                    d.decode(pas.get("firePlanes").getAsString()), planes(feu.fire(), 3, 1));
        }

        System.out.printf("menuCheck : %d octets compares, %d ecarts%n", octets, ecarts);
        if (ecarts != 0) {
            System.exit(1);
        }
        System.out.println("PASS");
    }

    /**
     * Separe une image en {@code count} images d'un bit par pixel, chacune ecrite {@code copies}
     * fois de suite.
     */
    private static byte[] planes(byte[] image, int count, int copies) {
        int size = image.length / 8;
        byte[] out = new byte[count * copies * size];
        for (int i = 0; i < image.length; i++) {
            for (int plane = 0; plane < count; plane++) {
                int bit = (image[i] >> plane & 1) << 7 - (i & 7);
                for (int copy = 0; copy < copies; copy++) {
                    out[(plane * copies + copy) * size + (i >> 3)] |= (byte) bit;
                }
            }
        }
        return out;
    }

    private static void comparer(String quoi, byte[] attendu, byte[] obtenu) {
        if (attendu.length != obtenu.length) {
            System.out.printf("  ECART %s : %d octets attendus, %d obtenus%n",
                    quoi, attendu.length, obtenu.length);
            ecarts++;
            return;
        }
        int premiers = 0;
        for (int i = 0; i < attendu.length; i++) {
            octets++;
            if (attendu[i] != obtenu[i]) {
                if (premiers < 4 && ecarts < 20) {
                    System.out.printf("  ECART %s, octet %d : attendu %02X, obtenu %02X%n",
                            quoi, i, attendu[i] & 0xFF, obtenu[i] & 0xFF);
                    premiers++;
                }
                ecarts++;
            }
        }
    }
}
