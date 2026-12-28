package fr.eloane.ab3d2.full.menu;

/**
 * La palette du menu, calculee a partir de trois petites : quatre couleurs pour le fond, huit pour
 * le feu, huit pour le texte.
 *
 * <p>Le texte l'emporte sur tout ce qu'il recouvre. Une flamme, elle, est la somme de deux teintes
 * du feu, l'une choisie par la flamme et l'autre par le fond qu'elle recouvre. La premiere n'y met
 * que les trois quarts de son vert, et c'est ce qui la fait virer a l'orange plutot qu'au jaune.
 */
public final class MenuPalette {

    /** Les couleurs, en {@code 0xRRGGBB}. */
    private final int[] colours = new int[256];

    /** Chaque palette tient une couleur sur quatre octets : un vide, rouge, vert, bleu. */
    public MenuPalette(byte[] back, byte[] fire, byte[] text) {
        for (int i = 0; i < colours.length; i++) {
            int inText = i >> 5;
            int inFire = i >> 2 & 7;
            int inBack = i & 3;
            if (inText != 0) {
                colours[i] = rgb(text, inText);
            } else if (inFire != 0) {
                colours[i] = flame(rgb(fire, inFire), rgb(fire, inBack));
            } else {
                colours[i] = rgb(back, inBack);
            }
        }
    }

    private static int rgb(byte[] palette, int i) {
        return (palette[i * 4 + 1] & 0xFF) << 16 | (palette[i * 4 + 2] & 0xFF) << 8
                | palette[i * 4 + 3] & 0xFF;
    }

    private static int flame(int flame, int under) {
        int red = Math.min(255, (flame >> 16) + (under >> 16));
        int green = Math.min(255, (flame >> 8 & 0xFF) * 3 / 4 + (under >> 8 & 0xFF));
        int blue = Math.min(255, (flame & 0xFF) + (under & 0xFF));
        return red << 16 | green << 8 | blue;
    }

    /** La couleur du rang {@code i}, en {@code 0xRRGGBB}. */
    public int at(int i) {
        return colours[i & 0xFF];
    }

    /**
     * La couleur du rang {@code i}, assombrie. C'est la palette qui fond, jamais l'image.
     *
     * @param fade de zero (noir) a 255 (couleur pleine)
     */
    public int at(int i, int fade) {
        int colour = at(i);
        if (fade >= 255) {
            return colour;
        }
        int red = (colour >> 16) * fade / 255;
        int green = (colour >> 8 & 0xFF) * fade / 255;
        int blue = (colour & 0xFF) * fade / 255;
        return red << 16 | green << 8 | blue;
    }
}
