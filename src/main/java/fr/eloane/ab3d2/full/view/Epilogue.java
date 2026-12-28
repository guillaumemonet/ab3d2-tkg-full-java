package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.render.Screen;

/**
 * L'epilogue de 1996, apres la musique de victoire du dernier niveau : le recit et le generique
 * montent, avec la musique du niveau. Le texte recommence sans fin ; seul Echap en sort.
 *
 * <p>Il se dessine deux fois, la seconde decalee d'une ligne vers le haut. Les deux dessins
 * echangent leurs gris pendant sept images, puis tout monte d'une ligne : c'est ce fondu qui rend
 * la montee, d'une ligne toutes les huit images, si douce.
 *
 * <p>L'ecran est deux fois plus fin que celui du jeu.
 */
final class Epilogue {

    /** Les gris du fondu. */
    private static final int[] SHADES = {0x00, 0x33, 0x66, 0x88, 0xAA, 0xCC, 0xDD, 0xEE};
    /** Un pixel que les deux dessins allument. */
    private static final int WHITE = 0xFF;

    /** Combien d'images entre deux montees, et pendant combien la musique avance. */
    private static final int PERIOD = 8;
    private static final int MUSIC = 7;

    private static final int WIDE = Screen.WIDTH * 2;
    /** Les lignes montrees ; en dessous, hors de vue, se dessine la ligne de texte suivante. */
    private static final int SHOWN = 240;
    private static final int ROWS = SHOWN + EndFont.HEIGHT;

    /** Une ligne du texte : deux octets, dont le second dit de centrer, puis quatre-vingts lettres. */
    private static final int RECORD = 82;
    private static final int HEADER = 2;

    private final String text = Data.text("textes/epilogue");
    private final EndFont font = new EndFont();
    /** Le texte qui monte, un octet par pixel fin. */
    private final byte[] wide = new byte[WIDE * ROWS];
    private final byte[] pixels = new byte[WIDE * Screen.HEIGHT];

    /** Le gris du dessin, et celui de son double decale d'une ligne. */
    private int own;
    private int shifted;

    private int step;
    /** Les montees depuis la derniere ligne de texte. */
    private int climbed;
    private int nextLine;

    /**
     * Une image de l'epilogue.
     *
     * @return vrai si la musique du niveau doit avancer d'un pas a cette image
     */
    boolean frame() {
        int fade = Math.min(step, MUSIC - 1);
        shifted = SHADES[fade];
        own = SHADES[SHADES.length - 1 - fade];
        boolean music = step < MUSIC;
        compose();
        step = (step + 1) % PERIOD;
        if (step == 0) {
            climb();
        }
        return music;
    }

    /** Tout monte d'une ligne ; quand la place est libre en bas, la ligne de texte suivante entre. */
    private void climb() {
        System.arraycopy(wide, WIDE, wide, 0, wide.length - WIDE);
        climbed++;
        if (climbed == EndFont.HEIGHT) {
            climbed = 0;
            write(text.substring(nextLine * RECORD + HEADER, (nextLine + 1) * RECORD).stripTrailing());
            nextLine = (nextLine + 1) % (text.length() / RECORD);
        }
    }

    private void write(String line) {
        int x = WIDE / 2 - line.chars().map(font::width).sum() / 2;
        for (int i = 0; i < line.length(); i++) {
            x += font.draw(wide, WIDE, line.charAt(i), x, SHOWN);
        }
    }

    /** L'ecran : un bit pour le dessin, un pour son double decale d'une ligne. */
    private void compose() {
        for (int i = 0; i < SHOWN * WIDE; i++) {
            pixels[i] = (byte) (wide[i] | wide[i + WIDE] << 1);
        }
    }

    /** L'ecran, un rang par pixel. */
    byte[] pixels() {
        return pixels;
    }

    /** La couleur d'un rang. */
    int argb(int rang) {
        return 0xFF000000 | 0x010101 * switch (rang) {
            case 1 -> own;
            case 2 -> shifted;
            case 3 -> WHITE;
            default -> 0;
        };
    }
}
