package fr.eloane.ab3d2.full.menu;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Un menu : son texte, et ou son curseur se promene.
 *
 * <p>Les deux se placent separement. Le texte part de {@code (x, y)} et descend de vingt pixels par
 * ligne ; le curseur part de {@code (curX, curY)} et descend de {@code spread}. Les lignes vides en
 * tete d'un menu sont donc un calage : elles amenent le premier item la ou le curseur l'attend.
 */
public final class MenuDef {

    /** Le nombre de caracteres d'une ligne, et la taille de l'en-tete d'un menu. */
    public static final int LINE = 20;
    private static final int HEADER = 16;

    /** L'abscisse du texte, en huitaines de pixels. */
    public final int x;

    /** L'ordonnee de la premiere ligne de texte, en pixels. */
    public final int y;

    /** L'abscisse du curseur, en huitaines de pixels. */
    public final int curX;

    /** L'ordonnee du premier item, en pixels. */
    public final int curY;

    /** De combien de pixels on descend d'un item au suivant. */
    public final int spread;

    /** Combien d'items le curseur peut atteindre. */
    public final int items;

    /** Les lignes de texte ; certaines sont reecrites en cours de route. */
    private final List<String> lignes;

    private MenuDef(int x, int y, int curX, int curY, int spread, int items,
            List<String> lignes) {
        this.x = x;
        this.y = y;
        this.curX = curX;
        this.curY = curY;
        this.spread = spread;
        this.items = items;
        this.lignes = lignes;
    }

    /**
     * Un menu tel que l'executable le range : huit nombres, dont la place du texte, puis des zeros,
     * puis des lignes de vingt caracteres separees par un octet, nul apres la derniere.
     */
    static MenuDef read(byte[] block) {
        ByteBuffer b = ByteBuffer.wrap(block);
        int at = HEADER;
        while (block[at] == 0) {
            at++;
        }
        List<String> lignes = new ArrayList<>();
        for (; at + LINE < block.length; at += LINE + 1) {
            lignes.add(new String(block, at, LINE, StandardCharsets.ISO_8859_1));
        }
        return new MenuDef(b.getShort(0), b.getShort(2), b.getShort(8), b.getShort(10),
                b.getShort(12), b.getShort(14), lignes);
    }

    /** Le meme menu, un item de plus. */
    MenuDef with(int i, String texte) {
        List<String> plus = new ArrayList<>(lignes);
        plus.add(i, texte);
        return new MenuDef(x, y, curX, curY, spread, items + 1, plus);
    }

    /** Les lignes, dans l'ordre. */
    public List<String> lines() {
        return lignes;
    }

    /** Reecrit une ligne : c'est ainsi que le nom du niveau courant arrive dans le menu. */
    public void line(int i, String texte) {
        if (i >= 0 && i < lignes.size()) {
            lignes.set(i, texte);
        }
    }

    /** La ligne {@code i}, ou la chaine vide. */
    public String line(int i) {
        return i >= 0 && i < lignes.size() ? lignes.get(i) : "";
    }

    /**
     * Le texte tel que {@link MenuFire#print} le prend : un caractere en dessous de l'espace va a
     * la ligne.
     */
    public String text() {
        return String.join("\u0001", lignes);
    }
}
