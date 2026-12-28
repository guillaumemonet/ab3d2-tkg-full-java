package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * L'image du ciel, que le rendu pose en fond avant toute autre chose.
 *
 * <p>Elle est rangee colonne par colonne : une colonne de l'image donne une colonne de l'ecran, et
 * tourner sur soi-meme revient a glisser dans le fichier. Elle fait deux tours quand le joueur en
 * fait un, et sa derniere colonne est suivie de la premiere.
 *
 * <p>Chaque octet est un rang dans la palette de l'ecran : le ciel ne s'ombre pas.
 *
 * @param bytes le fichier entier
 */
public record Backdrop(byte[] bytes) {

    /** Combien de colonnes. */
    public static final int WIDTH = 648;

    /** La hauteur d'une colonne, en pixels. */
    public static final int HEIGHT = 240;

    /** Lit le fichier. */
    public static Backdrop read(Path file) throws IOException {
        return new Backdrop(Files.readAllBytes(file));
    }

    /** L'octet a cet emplacement, ou {@code -1} s'il tombe hors de l'image. */
    public int at(int i) {
        if (i < 0 || i >= bytes.length) {
            return -1;
        }
        return bytes[i] & 0xFF;
    }
}
