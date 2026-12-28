package fr.eloane.ab3d2.full.sound;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * LES SOIXANTE-QUATRE BRUITAGES, et le depaquetage qui les rend audibles.
 *
 * <p>Les fichiers portent un flux de DIFFERENCES : la premiere valeur telle quelle, puis quatre
 * bits par echantillon, l'indice d'un ecart dans {@link #DELTAS}.
 *
 * <p>Le melangeur lit des trames entieres et ne s'arrete qu'APRES avoir depasse la fin : chaque
 * echantillon est donc suivi de silence.
 */
public final class Samples {

    /** Combien de bruitages le jeu nomme. */
    public static final int COUNT = 64;

    /** Les seize ecarts possibles entre deux echantillons. */
    private static final int[] DELTAS = {
        -34, -21, -13, -8, -5, -3, -2, -1, 0, 1, 2, 3, 5, 8, 13, 21,
    };

    /** Ce qui ouvre un fichier compresse : {@code CSFX}. */
    private static final int MAGIC = 0x43534658;

    /** De quoi absorber la lecture au-dela de la fin. */
    private static final int PADDING = 256;

    /** L'onde est ecretee a cet intervalle : deux voix ajoutees tiennent alors sur un octet. */
    private static final int MIN_SAMPLE = -64;
    private static final int MAX_SAMPLE = 63;

    private final byte[][] waves = new byte[COUNT][];
    private final int[] lengths = new int[COUNT];

    private Samples() {
    }

    /**
     * Charge les bruitages nommes par la base de liaison.
     *
     * @param files   les soixante-quatre noms, dans l'ordre
     * @param resolve ce qui transforme un nom Amiga en fichier, ou null s'il n'existe pas
     */
    public static Samples load(List<String> files, Function<String, Path> resolve) {
        List<byte[]> waves = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) {
            Path file = i < files.size() ? find(files.get(i), resolve) : null;
            try {
                waves.add(file == null ? new byte[0] : decode(Files.readAllBytes(file)));
            } catch (IOException e) {
                throw new UncheckedIOException("bruitage illisible : " + file, e);
            }
        }
        return of(waves);
    }

    /**
     * Le fichier d'un bruitage, ou null s'il n'y en a pas.
     *
     * <p>Toutes les entrees ne sont pas des noms de fichier : l'une est un COMMENTAIRE laisse
     * dans la table (« * RESERVED FOR FOOTSTEP SOUNDS * »).
     */
    private static Path find(String name, Function<String, Path> resolve) {
        if (name.isBlank()) {
            return null;
        }
        try {
            Path file = resolve.apply(name);
            return file != null && Files.isRegularFile(file) ? file : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Une banque faite d'ondes deja depaquetees ; les rangs manquants sont vides. */
    public static Samples of(List<byte[]> waves) {
        Samples bank = new Samples();
        for (int i = 0; i < COUNT; i++) {
            byte[] wave = i < waves.size() ? waves.get(i) : new byte[0];
            bank.lengths[i] = wave.length;
            bank.waves[i] = Arrays.copyOf(wave, wave.length + PADDING);
        }
        return bank;
    }

    /** L'onde d'un fichier {@code CSFX}, ou le fichier tel quel s'il n'en est pas un. */
    static byte[] decode(byte[] file) {
        if (file.length < 9 || int32(file, 0) != MAGIC) {
            return file;
        }
        int size = int32(file, 4);
        if (size <= 0 || size > 1 << 24) {
            return new byte[0];
        }
        byte[] wave = new byte[size];
        byte value = file[8];
        wave[0] = value;
        int written = 1;
        for (int at = 9; at < file.length && written < size; at++) {
            value += DELTAS[file[at] >> 4 & 0xF];
            wave[written++] = value;
            if (written < size) {
                value += DELTAS[file[at] & 0xF];
                wave[written++] = value;
            }
        }
        // L'ecretage se fait APRES coup : il ne change pas le cumul des ecarts.
        for (int i = 0; i < size; i++) {
            wave[i] = (byte) Math.max(MIN_SAMPLE, Math.min(MAX_SAMPLE, wave[i]));
        }
        return wave;
    }

    /** Un entier de trente-deux bits, octet de poids fort d'abord. */
    private static int int32(byte[] bytes, int at) {
        return ByteBuffer.wrap(bytes).getInt(at);
    }

    /**
     * Les octets d'un bruitage, suivis de silence.
     *
     * <p>Un rang hors des soixante-quatre rend le premier, avec une longueur nulle.
     */
    public byte[] data(int num) {
        return exists(num) ? waves[num] : waves[0];
    }

    /** Sa longueur utile, sans le silence. */
    public int length(int num) {
        return exists(num) ? lengths[num] : 0;
    }

    private static boolean exists(int num) {
        return num >= 0 && num < COUNT;
    }

    /** Le rang de ces octets-la dans la banque, ou moins un s'ils n'en viennent pas. */
    int indexOf(byte[] wave) {
        for (int i = 0; i < COUNT; i++) {
            if (waves[i] == wave) {
                return i;
            }
        }
        return -1;
    }

    /** Combien de bruitages ont vraiment ete trouves. */
    public int found() {
        int n = 0;
        for (int length : lengths) {
            if (length > 0) {
                n++;
            }
        }
        return n;
    }
}
