package fr.eloane.ab3d2.full.intro;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * La musique de l'intro, du format ProRunner au module ProTracker que tout lecteur sait jouer.
 *
 * <p>ProRunner range le morceau par PISTES (une voie pendant 64 lignes) et ne garde chaque case
 * qu'une fois : une piste est une liste de numeros dans un sac de cases. Le module qu'on ecrit a
 * un motif par position du morceau.
 */
final class ProRunner {

    private static final int INSTRUMENTS = 31;
    private static final int CHANNELS = 4;
    private static final int POSITIONS = 128;
    private static final int ROWS = 64;
    private static final int TRACK = ROWS * 2;

    /** Ou commence chaque bloc : 31 instruments de 8 octets, la longueur, les positions. */
    private static final int LENGTH = INSTRUMENTS * 8;
    private static final int ORDER = LENGTH + 2;
    private static final int TRACKS = ORDER + CHANNELS * POSITIONS;

    /** Les 36 notes que le lecteur connait, par leur periode. */
    private static final List<Integer> PERIODS = List.of(
            856, 808, 762, 720, 678, 640, 604, 570, 538, 508, 480, 453,
            428, 404, 381, 360, 339, 320, 302, 285, 269, 254, 240, 226,
            214, 202, 190, 180, 170, 160, 151, 143, 135, 127, 120, 113);

    private ProRunner() {
    }

    /** Le fichier MOD (« M.K. ») equivalent. */
    static byte[] toModule(byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(data);
        int positions = data[LENGTH] & 255;
        int tracks = 0;
        for (int i = ORDER; i < TRACKS; i++) {
            tracks = Math.max(tracks, (data[i] & 255) + 1);
        }
        int cells = TRACKS + tracks * TRACK + 4;
        int samples = cells + in.getInt(cells - 4);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[20], 0, 20);                 // le titre n'est pas garde
        int sampleBytes = 0;
        for (int i = 0; i < INSTRUMENTS; i++) {
            int length = in.getShort(i * 8) & 0xFFFF;
            sampleBytes += length * 2;
            out.write(new byte[22], 0, 22);             // le nom non plus
            word(out, length);
            out.write(0);                               // finetune
            out.write(Math.min(64, in.getShort(i * 8 + 2)));
            word(out, in.getShort(i * 8 + 4));
            word(out, Math.max(1, in.getShort(i * 8 + 6)));
        }
        out.write(positions);
        out.write(127);
        for (int i = 0; i < POSITIONS; i++) {
            out.write(i < positions ? i : 0);
        }
        out.write("M.K.".getBytes(StandardCharsets.US_ASCII), 0, 4);
        for (int position = 0; position < positions; position++) {
            for (int row = 0; row < ROWS; row++) {
                for (int channel = 0; channel < CHANNELS; channel++) {
                    int track = data[ORDER + channel * POSITIONS + position] & 255;
                    int cell = in.getShort(TRACKS + track * TRACK + row * 2) & 0xFFFF;
                    int note = in.getInt(cells + cell * 4);
                    if (!PERIODS.contains(note >> 16 & 0xFFF)) {
                        // Le morceau porte quelques notes au-dela de l'aigu ; le lecteur de
                        // l'intro ne les trouve pas dans sa table et ne garde que le volume.
                        note &= 0xF000FFFF;
                    }
                    word(out, note >> 16);
                    word(out, note);
                }
            }
        }
        out.write(data, samples, sampleBytes);
        return out.toByteArray();
    }

    private static void word(ByteArrayOutputStream out, int value) {
        out.write(value >> 8);
        out.write(value);
    }
}
