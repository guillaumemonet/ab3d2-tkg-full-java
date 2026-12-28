package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * La table d'ombrage des sols, des plafonds et des modeles en relief.
 *
 * <p>Une rangee est une palette entiere vue a une certaine lumiere : eclairer un texel, c'est
 * changer de rangee. Les trente-deux premieres servent aux sprites, a la carte et aux modeles, les
 * suivantes aux sols.
 *
 * <p>Le rendu plat des sols avance de deux rangees par niveau d'eclairage, le rendu en degrade
 * d'une seule. Le premier sort donc de la table des que sa luminosite depasse quinze.
 */
public record ShadeTable(byte[] bytes) {

    /** Combien de rangees, et combien d'octets chacune. */
    public static final int ROWS = 64;
    public static final int ROW = 256;

    /** Ou commencent les rangees des sols. */
    public static final int FLOOR = 32 * ROW;

    /**
     * Ou commencent les rangees de miroitement de l'eau. Elles chevauchent celles des sols : l'eau
     * monte jusque vers la quarante-cinquieme.
     */
    public static final int GLARE = 16 * ROW;

    /** Lit la table. */
    public static ShadeTable read(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        if (raw.length < ROWS * ROW) {
            throw new IOException("table d'ombrage trop courte : " + file);
        }
        return new ShadeTable(raw);
    }

    /** Le rang de palette a cet emplacement, ou {@code -1} s'il tombe hors de la table. */
    public int colour(int at) {
        return at < 0 || at >= bytes.length ? -1 : bytes[at] & 0xFF;
    }
}
