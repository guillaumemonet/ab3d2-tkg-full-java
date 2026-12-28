package fr.eloane.ab3d2.full;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * La table de sinus du jeu.
 *
 * <p>On la lit plutot que de la calculer : le deplacement, les trajectoires et la visee des
 * monstres dependent de ses arrondis.
 *
 * <p>Un tour fait 8192 unites d'angle, qui vont par deux : le bit bas ne compte pas.
 */
public final class SinCos {

    /** Le quart de tour qui separe le cosinus du sinus. */
    public static final int COSINE_OFFSET = 2048;

    /** Le masque qui ramene un angle dans un tour. */
    public static final int MASK = 8190;

    private final short[] table;

    private SinCos(short[] table) {
        this.table = table;
    }

    /** Lit la table depuis les donnees du jeu. */
    public static SinCos of(byte[] raw) {
        short[] t = new short[raw.length / 2];
        for (int i = 0; i < t.length; i++) {
            t[i] = (short) (((raw[i * 2] & 0xFF) << 8) | (raw[i * 2 + 1] & 0xFF));
        }
        return new SinCos(t);
    }

    public int sin(int angle) {
        return table[(angle & MASK) >> 1];
    }

    public int cos(int angle) {
        return table[((angle + COSINE_OFFSET) & MASK) >> 1];
    }

    /** Comme {@link #sin}. */
    public int value(int angle) {
        return sin(angle);
    }
}
