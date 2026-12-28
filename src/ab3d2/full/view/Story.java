package ab3d2.full.view;

import ab3d2.full.Data;
import ab3d2.full.render.Screen;

import java.util.Arrays;

/**
 * Le texte qui ouvre un niveau : seize lignes de recit.
 *
 * <p>En 1996 il s'affichait pendant que la disquette chargeait. Ici le chargement ne prend rien :
 * l'ecran reste donc jusqu'a ce qu'on valide, ou huit secondes.
 *
 * <p>La police est taillee pour un ecran deux fois plus fin que celui du jeu. Le texte se rend a
 * cette finesse, puis deux pixels voisins se reunissent par un OU : en garder un sur deux hacherait
 * les traits fins.
 */
public final class Story {

    /** Combien de lignes un niveau raconte. */
    public static final int LINES = 16;

    /** Une ligne du fichier : deux octets, dont le second dit de centrer, puis le texte. */
    private static final int RECORD = 82;
    private static final int HEADER = 2;
    private static final int COLUMNS = 80;

    private static final int WIDE = Screen.WIDTH * 2;

    /** L'encre monte vers le vert en huit images ; rien ne passe l'ecran avant la fin. */
    private static final int FADE = 8;
    /** Au bout de combien d'images l'ecran se rend de lui-meme : ce qu'un chargement prenait. */
    private static final int PATIENCE = 400;

    private final EndFont font = new EndFont();
    /** Le texte des seize niveaux, ou {@code null} si le fichier manque. */
    private final byte[] text = Data.story();
    /** L'ecran, un octet par pixel : zero ou un. */
    private final byte[] pixels = new byte[Screen.WIDTH * Screen.HEIGHT];

    private int age;
    private boolean showing;

    /** Vrai si le fichier de texte est la : sans lui, il n'y a rien a montrer. */
    public boolean available() {
        return text != null;
    }

    /** Vrai tant que l'ecran doit rester. */
    public boolean showing() {
        return showing;
    }

    /**
     * Prepare le texte d'un niveau.
     *
     * @return vrai s'il y a quelque chose a montrer
     */
    public boolean begin(int level) {
        age = 0;
        int from = level * LINES * RECORD;
        showing = available() && level >= 0 && from + LINES * RECORD <= text.length;
        if (showing) {
            render(from);
        }
        return showing;
    }

    /**
     * Une image de plus.
     *
     * @param valider le joueur demande a passer
     * @return vrai tant que l'ecran reste
     */
    public boolean frame(boolean valider) {
        if (showing) {
            age++;
            showing = age <= FADE || !valider && age < PATIENCE;
        }
        return showing;
    }

    /** L'ecran, un octet par pixel. */
    public byte[] pixels() {
        return pixels;
    }

    /** La couleur d'un rang : le fond est noir, l'encre monte vers le vert. */
    public int argb(int rang) {
        if (rang == 0) {
            return 0xFF000000;
        }
        int step = Math.min(age, FADE - 1);
        int redBlue = step * 17;
        int green = (step * 2 + 1) * 17;
        return 0xFF000000 | redBlue << 16 | green << 8 | redBlue;
    }

    private void render(int from) {
        byte[] wide = new byte[WIDE * Screen.HEIGHT];
        for (int i = 0; i < LINES; i++) {
            int at = from + i * RECORD;
            byte[] line = Arrays.copyOfRange(text, at + HEADER, at + HEADER + COLUMNS);
            draw(wide, line, i * EndFont.HEIGHT, text[at + 1] != 0);
        }
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (byte) (wide[i * 2] | wide[i * 2 + 1]);
        }
    }

    private void draw(byte[] wide, byte[] line, int y, boolean centred) {
        int x = centred ? Math.max(0, WIDE / 2 - inked(line) / 2) : 0;
        for (byte c : line) {
            if (c == 0) {
                return;
            }
            x += font.draw(wide, WIDE, c & 0xFF, x, y);
        }
    }

    /** La largeur d'une ligne jusqu'a son dernier mot : les blancs de la fin ne comptent pas. */
    private int inked(byte[] line) {
        int sum = 0;
        int last = 0;
        for (byte b : line) {
            int c = b & 0xFF;
            sum += font.width(c);
            if (c > ' ' && c < 128) {
                last = sum;
            }
        }
        return last;
    }
}
