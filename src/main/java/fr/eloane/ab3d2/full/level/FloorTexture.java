package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Les textures de sol : seize tuiles de 64 sur 64 dans un seul bloc, un rang de palette par octet.
 *
 * <p>Les tuiles sont entrelacees quatre par quatre : chacune occupe un octet sur quatre d'un quart
 * du bloc. Le numero de tuile d'un sol est donc une position dans le bloc, {@code quart * 256 +
 * rang}, et une ligne fait 256 texels.
 */
public record FloorTexture(String name, byte[] bytes) {

    /** La taille du bloc. */
    public static final int SIZE = 16 * 64 * 64;

    /** Lit un bloc de textures de sol. */
    public static FloorTexture read(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        if (raw.length < SIZE) {
            throw new IOException("bloc de sols trop court : " + file);
        }
        return new FloorTexture(file.getFileName().toString(), raw);
    }

    /** L'octet a cet emplacement, ou {@code -1} s'il tombe hors du bloc. */
    public int texel(int at) {
        return at < 0 || at >= bytes.length ? -1 : bytes[at] & 0xFF;
    }
}
