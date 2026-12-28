package fr.eloane.ab3d2.full.menu;

import fr.eloane.kit.data.Saves;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * LES REGLAGES du joueur : ses dix-sept touches, dans un petit fichier binaire.
 * Un fichier absent ou illisible laisse les valeurs de depart, sans un mot.
 */
public final class Options {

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
    public static final int DUCK = 10;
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

    /** En tete du fichier. */
    private static final int MAGIC = 0x6B386E79;

    /** Ou commencent les touches : huit octets inutilises suivent l'en-tete. */
    private static final int KEYS_AT = 12;

    private final int[] touches = DEFAULT_KEYS.clone();
    private static final String FILE = "prefs.cfg";

    private final Saves saves;

    public Options(Saves saves) {
        this.saves = saves;
        load();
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
        try {
            byte[] b = saves.readBytes(FILE).orElse(new byte[0]);
            if (b.length < KEYS_AT + KEYS * 4) {
                return;
            }
            if (lire(b, 0) != MAGIC) {
                return;
            }
            for (int i = 0; i < KEYS; i++) {
                touches[i] = lire(b, KEYS_AT + i * 4) & (Keys.COUNT - 1);
            }
        } catch (IOException e) {
            // Illisible : on garde les defauts, comme le jeu.
        }
    }

    private void save() {
        byte[] b = new byte[KEYS_AT + KEYS * 4];
        ecrire(b, 0, MAGIC);
        for (int i = 0; i < KEYS; i++) {
            ecrire(b, KEYS_AT + i * 4, touches[i]);
        }
        try {
            saves.writeBytes(FILE, b);
        } catch (IOException e) {
            throw new UncheckedIOException("reglages non enregistres : " + saves, e);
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
