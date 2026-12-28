package fr.eloane.ab3d2.full.menu;

/**
 * LES TOUCHES du jeu, par le code du clavier de l'Amiga : c'est sous ce code que le menu les
 * range, et sa police a un dessin pour chacune. La plateforme traduit son clavier vers ces codes.
 */
public final class Keys {

    private Keys() {
    }

    public static final int NONE = -1;

    public static final int GRAVE = 0x00;
    /** Les chiffres : {@code DIGIT_1 + n} pour les neuf premiers, puis zero. */
    public static final int DIGIT_1 = 0x01;
    public static final int DIGIT_0 = 0x0A;
    public static final int MINUS = 0x0B;
    public static final int EQUAL = 0x0C;
    public static final int BACKSLASH = 0x0D;

    /** Les lettres et la ponctuation, rangee par rangee, selon leur PLACE sur un clavier QWERTY. */
    private static final String TOP_ROW = "QWERTYUIOP[]";
    private static final String HOME_ROW = "ASDFGHJKL;'";
    private static final String BOTTOM_ROW = "ZXCVBNM,./";

    public static final int NUM_0 = 0x0F;
    public static final int NUM_1 = 0x1D;
    public static final int NUM_2 = 0x1E;
    public static final int NUM_3 = 0x1F;
    public static final int NUM_4 = 0x2D;
    public static final int NUM_5 = 0x2E;
    public static final int NUM_6 = 0x2F;
    public static final int NUM_7 = 0x3D;
    public static final int NUM_8 = 0x3E;
    public static final int NUM_9 = 0x3F;
    public static final int NUM_DOT = 0x3C;
    public static final int NUM_ENTER = 0x43;
    public static final int NUM_MINUS = 0x4A;
    public static final int NUM_PLUS = 0x5E;

    public static final int SPACE = 0x40;
    public static final int BACKSPACE = 0x41;
    public static final int TAB = 0x42;
    public static final int ENTER = 0x44;
    public static final int ESCAPE = 0x45;
    public static final int DELETE = 0x46;
    public static final int UP = 0x4C;
    public static final int DOWN = 0x4D;
    public static final int RIGHT = 0x4E;
    public static final int LEFT = 0x4F;

    /** F1 a F10 : {@code F1 + n}. */
    public static final int F1 = 0x50;
    public static final int HELP = 0x5F;

    public static final int LEFT_SHIFT = 0x60;
    public static final int RIGHT_SHIFT = 0x61;
    public static final int CAPS_LOCK = 0x62;
    public static final int CONTROL = 0x63;
    public static final int ALT = 0x64;

    /** Un code tient sur sept bits. */
    public static final int COUNT = 0x80;

    /** Le code d'une lettre ou d'une ponctuation, nommee comme sur un clavier QWERTY. */
    public static int of(char key) {
        int at = TOP_ROW.indexOf(key);
        if (at >= 0) {
            return 0x10 + at;
        }
        at = HOME_ROW.indexOf(key);
        if (at >= 0) {
            return 0x20 + at;
        }
        at = BOTTOM_ROW.indexOf(key);
        return at >= 0 ? 0x31 + at : NONE;
    }

    /** Le dessin d'une touche dans la police du menu. */
    public static char glyph(int code) {
        return (char) (code + 132 & 0xFF);
    }
}
