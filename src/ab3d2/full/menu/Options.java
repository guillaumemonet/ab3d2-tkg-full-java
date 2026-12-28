package ab3d2.full.menu;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * LES REGLAGES du joueur : huit bascules et dix-sept touches, dans un petit fichier binaire.
 * Un fichier absent ou illisible laisse les valeurs de depart, sans un mot.
 */
public final class Options {

    /** Les huit bascules, dans l'ordre du menu. Les deux dernieres ne reglent rien. */
    public static final int ORIGINAL_MOUSE = 0;
    public static final int ALWAYS_RUN = 1;
    public static final int SHOW_MESSAGES = 2;
    public static final int NO_AUTO_AIM = 3;
    public static final int SHOW_FPS = 4;
    public static final int HIDE_WEAPON = 5;
    public static final int COUNT = 8;

    /** Les dix-sept touches reglables, dans l'ordre des deux pages du menu. */
    public static final int TURN_LEFT = 0;
    public static final int TURN_RIGHT = 1;
    public static final int FORWARDS = 2;
    public static final int BACKWARDS = 3;
    public static final int FIRE = 4;
    public static final int OPERATE = 5;
    public static final int RUN = 6;
    public static final int FORCE_SIDESTEP = 7;
    public static final int STEP_LEFT = 8;
    public static final int STEP_RIGHT = 9;
    public static final int CROUCH = 10;
    public static final int LOOK_BEHIND = 11;
    public static final int JUMP = 12;
    public static final int LOOK_UP = 13;
    public static final int LOOK_DOWN = 14;
    public static final int CENTRE_VIEW = 15;
    public static final int NEXT_WEAPON = 16;
    public static final int KEYS = 17;

    private static final int[] DEFAULT_KEYS = {
        Keys.LEFT, Keys.RIGHT, Keys.of('W'), Keys.of('S'), Keys.CONTROL, Keys.of('F'),
        Keys.LEFT_SHIFT, Keys.ALT, Keys.of('A'), Keys.of('D'), Keys.of('C'), Keys.of('L'),
        Keys.SPACE, Keys.EQUAL, Keys.MINUS, Keys.of(';'), Keys.BACKSLASH,
    };

    /** En tete du fichier : le format courant, et l'ancien, ou les touches ne servaient pas. */
    private static final int MAGIC = 0x6B386E79;
    private static final int MAGIC_WITHOUT_KEYS = 0x6B386E78;

    private final boolean[] bascules = new boolean[COUNT];
    private final int[] touches = DEFAULT_KEYS.clone();
    private final Path file;

    public Options(Path file) {
        this.file = file;
        bascules[SHOW_MESSAGES] = true;
        load();
    }

    public boolean on(int i) {
        return i >= 0 && i < COUNT && bascules[i];
    }

    /** Retourne une bascule, et l'enregistre. */
    public void toggle(int i) {
        if (i >= 0 && i < COUNT) {
            bascules[i] = !bascules[i];
            save();
        }
    }

    /** Le code ({@link Keys}) de la touche affectee a une action. */
    public int key(int i) {
        return touches[i];
    }

    public void key(int i, int code) {
        if (i >= 0 && i < KEYS) {
            touches[i] = code;
            save();
        }
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            byte[] b = Files.readAllBytes(file);
            if (b.length < 4 + COUNT + KEYS * 4) {
                return;
            }
            int magic = lire(b, 0);
            if (magic != MAGIC && magic != MAGIC_WITHOUT_KEYS) {
                return;
            }
            for (int i = 0; i < COUNT; i++) {
                bascules[i] = b[4 + i] != 0;
            }
            for (int i = 0; i < KEYS && magic == MAGIC; i++) {
                touches[i] = lire(b, 4 + COUNT + i * 4) & (Keys.COUNT - 1);
            }
        } catch (IOException e) {
            // Illisible : on garde les defauts, comme le jeu.
        }
    }

    private void save() {
        byte[] b = new byte[4 + COUNT + KEYS * 4];
        ecrire(b, 0, MAGIC);
        for (int i = 0; i < COUNT; i++) {
            b[4 + i] = (byte) (bascules[i] ? 1 : 0);
        }
        for (int i = 0; i < KEYS; i++) {
            ecrire(b, 4 + COUNT + i * 4, touches[i]);
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, b);
        } catch (IOException e) {
            throw new UncheckedIOException("reglages non enregistres : " + file, e);
        }
    }

    private static int lire(byte[] b, int at) {
        return ((b[at] & 0xFF) << 24) | ((b[at + 1] & 0xFF) << 16)
                | ((b[at + 2] & 0xFF) << 8) | (b[at + 3] & 0xFF);
    }

    private static void ecrire(byte[] b, int at, int v) {
        b[at] = (byte) (v >>> 24);
        b[at + 1] = (byte) (v >>> 16);
        b[at + 2] = (byte) (v >>> 8);
        b[at + 3] = (byte) v;
    }
}
