package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Les huit images de l'ondulation de l'eau, entrelacees dans un quadrillage range comme {@link
 * FloorTexture}.
 *
 * <p>Une case ne porte pas une couleur mais une rangee : celle ou l'on ira lire dans les rampes de
 * miroitement de {@link ShadeTable}. Son octet bas est toujours vide.
 *
 * @param bytes le fichier entier
 */
public record WaterFrames(byte[] bytes) {

    /** Ou commence chaque image, dans l'ordre de l'animation. */
    public static final int[] STARTS = {0, 2, 256, 258, 512, 514, 768, 770};

    public static WaterFrames of(byte[] bytes) {
        return new WaterFrames(bytes);
    }

    /** Les seize bits a cet emplacement, ou {@code -1} s'il tombe hors du fichier. */
    public int word(int at) {
        if (at < 0 || at + 1 >= bytes.length) {
            return -1;
        }
        return ((bytes[at] & 0xFF) << 8) | (bytes[at + 1] & 0xFF);
    }
}
