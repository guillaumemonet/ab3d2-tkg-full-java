package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Une texture de mur. Son fichier porte des rampes d'ombrage, puis les pixels, puis sa hauteur ;
 * ses autres dimensions sont dans le pan de mur, et le rendu les prend de la.
 *
 * <p>Un texel est un rang dans une rampe, et c'est la distance qui choisit la rampe. Trois colonnes
 * voisines partagent les memes seize bits, cinq chacune. Les hauteurs d'un groupe de trois colonnes
 * se suivent, puis vient le groupe suivant ; un groupe de garde termine le fichier.
 *
 * <p>Il y a 32 rampes de 32 couleurs, de la plus sombre a la plus claire. Une couleur occupe deux
 * octets dont seul le premier sert.
 *
 * @param name  le nom du fichier, sans chemin ni extension
 * @param bytes le fichier entier
 */
public record WallTexture(String name, byte[] bytes) {

    /** Ou commencent les rampes d'ombrage : au tout debut. */
    public static final int RAMPS = 0;

    /** Combien de rampes, et combien d'octets chacune. */
    public static final int RAMP_COUNT = 32;
    public static final int RAMP_SIZE = 64;

    /** Ou commencent les pixels. */
    public static final int CHUNK = RAMP_COUNT * RAMP_SIZE;

    /** La hauteur, a la fin du fichier. */
    private static final int FOOTER = 2;

    /** Lit un fichier {@code .256wad}. */
    public static WallTexture read(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        if (raw.length < CHUNK + FOOTER) {
            throw new IOException("texture trop courte : " + file);
        }
        String base = file.getFileName().toString();
        int dot = base.lastIndexOf('.');
        return new WallTexture(dot < 0 ? base : base.substring(0, dot), raw);
    }

    /**
     * La hauteur de la texture, lue a la fin du fichier. Le rendu ne s'en sert pas ; elle sert a
     * verifier.
     */
    public int height() {
        return ((bytes[bytes.length - 2] & 0xFF) << 8) | (bytes[bytes.length - 1] & 0xFF);
    }

    /** Combien de groupes de trois colonnes, groupe de garde compris. */
    public int groups() {
        int h = height();
        return h <= 0 ? 0 : (bytes.length - CHUNK - FOOTER) / (h * 2);
    }

    /** Les seize bits a cet emplacement, ou {@code -1} s'il tombe hors du fichier. */
    public int word(int at) {
        if (at < 0 || at + 1 >= bytes.length) {
            return -1;
        }
        return ((bytes[at] & 0xFF) << 8) | (bytes[at + 1] & 0xFF);
    }

    /** L'octet de couleur a cet emplacement des rampes. */
    public int ramp(int at) {
        return bytes[at] & 0xFF;
    }
}
