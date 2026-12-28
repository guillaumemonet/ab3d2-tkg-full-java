package ab3d2.full.view;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * LA LIGNE DE MESSAGES, tout en bas de l'ecran : ce qu'on ramasse, ce qu'un monstre tue avait a
 * dire, les reglages qu'on change.
 *
 * <p>Quatre-vingts caracteres verts sur fond noir, deux fois plus fins que l'image. Un message en
 * compte cent soixante, en deux passages : le premier se tape deux caracteres par image, reste
 * deux secondes et quelque, puis le second s'ecrit par-dessus, et enfin des blancs.
 *
 * <p>Les vingt derniers messages se rappellent un a un, du plus recent au plus ancien. Le nom d'une
 * arme ou d'un objet ne se retient pas.
 */
public final class MessageBoard {

    /** La bande, en pixels fins, et sa premiere ligne dans l'image. */
    static final int WIDTH = 640;
    static final int HEIGHT = 8;
    static final int TOP = 248;

    private static final int COLUMNS = 80;
    /** Un message entier : deux passages. */
    static final int LENGTH = 2 * COLUMNS;
    private static final String BLANK = " ".repeat(COLUMNS);

    /** Deux caracteres se tapent a chaque image tant que le compte a rebours est sous ce seuil. */
    private static final int TYPING = COLUMNS / 2;
    /** D'ou repart le compte a rebours apres un passage. */
    private static final int WAIT = 150;

    private static final int REMEMBERED = 20;
    private static final int GREEN = 0x00FF00;

    /** Huit octets par caractere, un bit par pixel. */
    private final byte[] font;

    /** Le reglage joueur : faux, la bande reste noire. */
    boolean visible = true;

    /** Les caracteres affiches. */
    private final char[] shown = BLANK.toCharArray();
    private int column;
    private int timer = TYPING;

    /** Ce qui reste a taper, jusqu'au bout de {@link #text} ; ensuite, des blancs. */
    private String text = BLANK;
    private int next;

    /** Les messages retenus, du plus recent au plus ancien, et le prochain que F5 rappellera. */
    private final ArrayDeque<String> sent = new ArrayDeque<>();
    private int recalled;

    public MessageBoard(byte[] font) {
        this.font = font;
        send(BLANK + BLANK);
    }

    /** Montre un message et le retient. */
    public void send(String message) {
        sent.addFirst(message);
        if (sent.size() > REMEMBERED) {
            sent.removeLast();
        }
        recalled = 0;
        show(message);
    }

    /** Montre le nom d'une arme ou d'un objet, sans le retenir. */
    public void sendName(String name) {
        show(name);
    }

    /** Montre a nouveau un message passe, plus ancien a chaque appel. */
    public void recall() {
        if (recalled == sent.size() && sent.size() < REMEMBERED) {
            return;
        }
        List<String> all = new ArrayList<>(sent);
        show(all.get(recalled % REMEMBERED));
        recalled = recalled % REMEMBERED + 1;
    }

    private void show(String message) {
        type(message.length() < LENGTH ? message + " ".repeat(LENGTH - message.length()) : message);
    }

    private void type(String line) {
        text = line;
        next = 0;
        column = 0;
        timer = TYPING;
    }

    /** Une image de plus. */
    public void tick() {
        timer--;
        if (timer >= TYPING) {
            return;
        }
        if (timer < 0) {
            timer = WAIT;
            return;
        }
        for (int i = 0; i < 2; i++) {
            shown[column++] = text.charAt(next++);
            if (next == text.length()) {
                text = BLANK;
                next = 0;
            }
        }
        column %= COLUMNS;
    }

    /** Remplace d'un coup toute la ligne : la pause n'attend pas la frappe. */
    void replace(String line) {
        type(line);
        for (int i = 0; i <= TYPING; i++) {
            tick();
        }
    }

    /** Efface la ligne d'un coup : la pause est finie. */
    void clear() {
        replace(BLANK);
    }

    /** Peint la bande dans une image de {@link #WIDTH} pixels par ligne. */
    void paint(int[] rgb) {
        int at = TOP * WIDTH;
        for (int row = 0; row < HEIGHT; row++) {
            for (char c : shown) {
                int bits = font[(c & 0xFF) * HEIGHT + row];
                for (int mask = 0x80; mask != 0; mask >>= 1) {
                    rgb[at++] = visible && (bits & mask) != 0 ? GREEN : 0;
                }
            }
        }
    }
}
