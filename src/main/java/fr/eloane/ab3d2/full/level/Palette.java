package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Les couleurs de l'ecran. Tout le rendu travaille en rangs dans cette table ; la couleur
 * n'apparait qu'au moment de montrer l'image.
 *
 * @param rgb une couleur par rang, en {@code 0xAARRGGBB} opaque
 */
public record Palette(int[] rgb) {

    /** Combien de couleurs. */
    public static final int SIZE = 256;

    /** Lit la table : chaque composante tient dans le second de deux octets. */
    public static Palette read(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        int[] out = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            int r = raw[i * 6 + 1] & 0xFF;
            int g = raw[i * 6 + 3] & 0xFF;
            int b = raw[i * 6 + 5] & 0xFF;
            out[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return new Palette(out);
    }

    /** La couleur d'un rang. */
    public int at(int index) {
        return rgb[index & 0xFF];
    }
}
