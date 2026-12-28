package fr.eloane.ab3d2.full.level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Une feuille de sprites, faite de trois fichiers du meme nom.
 *
 * <ul>
 *   <li>{@code .WAD} : les pixels ;</li>
 *   <li>{@code .PTR} : la table des bandes verticales. Les 24 bits bas d'une entree disent ou la
 *       bande commence dans les pixels, les huit bits hauts comment l'y lire. Une entree nulle est
 *       une bande vide ;</li>
 *   <li>{@code .256PAL} : les couleurs, une rampe de 64 octets par niveau de luminosite. Les
 *       feuilles qui en portent davantage servent au melange additif.</li>
 * </ul>
 *
 * <p>Un texel tient sur cinq bits, zero voulant dire transparent. Trois bandes voisines partagent
 * les memes seize bits, et le format de la bande dit laquelle des trois on lit. Les images
 * eclairees, elles, tiennent un octet entier par texel ({@link #litTexel}).
 *
 * @param wad    les pixels
 * @param strips la table des bandes
 * @param pal    les rampes de couleurs
 */
public record SpriteSheet(byte[] wad, int[] strips, byte[] pal) {

    /** Ce que pese une des quatre palettes eclairees. */
    public static final int LIT_PAL = 256;

    /** Ce que pese une rampe dans une palette eclairee : huit couleurs. */
    public static final int LIT_RAMP = 8;

    /** Lit les trois fichiers d'une feuille. */
    public static SpriteSheet read(Path wadFile, Path ptrFile, Path palFile) throws IOException {
        byte[] ptr = Files.readAllBytes(ptrFile);
        int[] strips = new int[ptr.length / 4];
        for (int i = 0; i < strips.length; i++) {
            strips[i] = ((ptr[i * 4] & 0xFF) << 24) | ((ptr[i * 4 + 1] & 0xFF) << 16)
                    | ((ptr[i * 4 + 2] & 0xFF) << 8) | (ptr[i * 4 + 3] & 0xFF);
        }
        return new SpriteSheet(Files.readAllBytes(wadFile), strips, Files.readAllBytes(palFile));
    }

    /** L'entree de la bande {@code i}, ou zero si elle tombe hors de la table. */
    public int strip(int i) {
        if (i < 0 || i >= strips.length) {
            return 0;
        }
        return strips[i];
    }

    /** Vrai si la bande {@code i} tombe hors de la table. */
    public boolean beyond(int i) {
        return i < 0 || i >= strips.length;
    }

    /**
     * Le texel de la bande, de zero a 31, ou {@code -1} si la lecture sort du fichier.
     *
     * @param format le format de la bande, signe : le troisieme tiers au-dela de un, le deuxieme a un, le premier sinon
     * @param at     ou commence la bande
     * @param row    la ligne dans la bande
     */
    public int texel(int format, int at, int row) {
        int i = at + row * 2;
        if (format > 1) {
            return i < 0 || i >= wad.length ? -1 : (wad[i] & 0xFF) >>> 2 & 0x1F;
        }
        if (format == 1) {
            if (i < 0 || i + 1 >= wad.length) {
                return -1;
            }
            return (((wad[i] & 0xFF) << 8 | (wad[i + 1] & 0xFF)) >>> 5) & 0x1F;
        }
        return i + 1 < 0 || i + 1 >= wad.length ? -1 : wad[i + 1] & 0x1F;
    }

    /**
     * Le melange additif d'une teinte avec ce qui est deja a l'ecran, ou {@code -1} hors de la
     * table. Il demande quatre fois plus de palette que les autres dessins ; seules la feuille des
     * gros projectiles et celle des explosions la portent.
     *
     * @param index la teinte fois 256, plus l'octet de l'ecran
     */
    public int blend(int index) {
        if (index < 0 || index >= pal.length) {
            return -1;
        }
        return pal[index] & 0xFF;
    }

    /**
     * Le texel d'une image eclairee, de zero a 255, ou {@code -1} hors du fichier.
     *
     * @param at  ou commence la bande : l'entree entiere de la table
     * @param row la ligne dans la bande
     */
    public int litTexel(int at, int row) {
        int i = at + row;
        return i < 0 || i >= wad.length ? -1 : wad[i] & 0xFF;
    }

    /**
     * Une des huit couleurs d'une rampe de la palette eclairee, ou {@code -1} hors de la table.
     *
     * @param lightPal laquelle des quatre palettes, que les drapeaux de la chose designent
     * @param bright   laquelle des 32 rampes
     * @param k        laquelle des huit couleurs
     */
    public int lit(int lightPal, int bright, int k) {
        int i = lightPal * LIT_PAL + bright * LIT_RAMP + k;
        return i < 0 || i >= pal.length ? -1 : pal[i] & 0xFF;
    }

    /** La couleur d'ecran que la rampe donne a cette teinte, ou {@code -1} hors de la table. */
    public int colour(int ramp, int texel) {
        int i = ramp + texel * 2;
        if (i < 0 || i >= pal.length) {
            return -1;
        }
        return pal[i] & 0xFF;
    }
}
