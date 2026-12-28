package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Le bloc de textures des modeles en relief : un seul fichier pour tout le jeu.
 *
 * <p>Il fait deux banques, chacune portant seize textures de 64 sur 64 entrelacees texel par texel.
 * Le texel {@code (u, v)} d'une texture se trouve a {@code texture + v * 1024 + u * 4}, ou {@code
 * texture} vaut {@code k * 256 + j}, {@code j} et {@code k} allant de zero a trois.
 *
 * @param bytes le fichier entier
 */
public record TextureMaps(byte[] bytes) {

    /** Combien d'octets par banque. */
    public static final int BANK = 65536;

    /** Combien d'octets par ligne de texture, les quatre entrelacements compris. */
    public static final int LINE = 1024;

    /** Combien de texels de cote. */
    public static final int SIDE = 64;

    /** Lit le bloc. */
    public static TextureMaps read(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        if (raw.length < 2 * BANK) {
            throw new IOException("bloc de textures trop court : " + file);
        }
        return new TextureMaps(raw);
    }

    /**
     * Un texel.
     *
     * @param at la texture : sa position dans le bloc, la seconde banque comprise
     * @param uv {@code v * 256 + u}
     */
    public int texel(int at, int uv) {
        return bytes[at + uv * 4] & 0xFF;
    }

    /** Combien de texels le bloc porte en tout. */
    public int size() {
        return bytes.length;
    }
}
