package fr.eloane.ab3d2.full;

import java.nio.charset.StandardCharsets;

/**
 * Un fichier de donnees du jeu, lu a la position qu'on veut. Ses nombres ont l'octet fort en tete.
 */
public final class BinaryFile {

    private final byte[] b;
    private final String nom;

    public BinaryFile(byte[] bytes, String nom) {
        this.b = bytes;
        this.nom = nom;
    }

    public int size() {
        return b.length;
    }

    public String name() {
        return nom;
    }

    private void check(int off, int len) {
        if (off < 0 || off + len > b.length) {
            throw new IndexOutOfBoundsException(
                    String.format("%s : lecture de %d octets en 0x%X, hors du fichier (%d octets)",
                            nom, len, off, b.length));
        }
    }

    /** Des caracteres tels quels, un par octet. */
    public String raw(int off, int len) {
        check(off, len);
        return new String(b, off, len, StandardCharsets.ISO_8859_1);
    }

    /** Octet non signe. */
    public int u8(int off) {
        check(off, 1);
        return b[off] & 0xFF;
    }

    /** Octet signe. */
    public int s8(int off) {
        check(off, 1);
        return b[off];
    }

    /** Entier de 16 bits, non signe. */
    public int u16(int off) {
        check(off, 2);
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    /** Entier de 16 bits, signe. */
    public int s16(int off) {
        return (short) u16(off);
    }

    /** Entier de 32 bits. */
    public int s32(int off) {
        check(off, 4);
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    /**
     * Un texte de longueur fixe, coupe au premier zero et debarrasse des espaces de fin. Le jeu
     * ecrit en Latin-1.
     */
    public String text(int off, int len) {
        check(off, len);
        int fin = 0;
        while (fin < len && b[off + fin] != 0) {
            fin++;
        }
        return new String(b, off, fin, StandardCharsets.ISO_8859_1).stripTrailing();
    }
}
