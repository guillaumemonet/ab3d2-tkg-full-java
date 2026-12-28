package ab3d2.full.sound;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * LA SORTIE : les canaux de {@link Paula}, mis en seize bits stereo et pousses vers la machine.
 *
 * <p>Une trame dure vingt-cinq millisecondes quand une image du jeu en dure vingt : ce n'est donc
 * pas l'image qui declenche le melange, c'est la file de la machine — tant qu'elle se vide, on
 * melange.
 */
public final class Mixer {

    /** Seize bits, deux cotes. */
    private static final int BYTES_PER_SAMPLE = 4;

    /** Combien de trames on melange d'affilee, au plus. */
    private static final int MAX_FRAMES = 8;

    private final Paula paula;
    private final Sink sink;
    private final byte[] pcm = new byte[Paula.FRAME_BYTES * BYTES_PER_SAMPLE];
    private final int[] left = new int[Paula.FRAME_BYTES];
    private final int[] right = new int[Paula.FRAME_BYTES];

    private boolean tried;
    private boolean opened;

    private Path recordTo;
    private ByteArrayOutputStream recorded;

    public Mixer(Paula paula, Sink sink) {
        this.paula = paula;
        this.sink = sink == null ? Sink.SILENT : sink;
    }

    /** Vrai si la machine a bien voulu d'une sortie audio. */
    public boolean open() {
        if (tried) {
            return opened;
        }
        tried = true;
        opened = sink.open(Paula.sampleRate(), Paula.FRAME_BYTES * BYTES_PER_SAMPLE);
        if (!opened) {
            System.out.println("pas de sortie audio — le jeu reste muet");
        }
        return opened;
    }

    /**
     * Melange autant de trames que la file en reclame.
     *
     * <p>La borne n'est pas une precaution de style : sans elle, une file vide au demarrage
     * ferait melanger des dizaines de trames d'affilee et le son partirait en avance.
     */
    public void pump() {
        if (!opened) {
            // Muet : on melange quand meme une trame, pour que les bruits finissent et rendent
            // leurs voix.
            paula.mix();
            if (recorded != null) {
                convert();
                recorded.write(pcm, 0, pcm.length);
            }
            return;
        }
        for (int i = 0; i < MAX_FRAMES && sink.available() >= pcm.length; i++) {
            paula.mix();
            convert();
            sink.write(pcm, 0, pcm.length);
            if (recorded != null) {
                recorded.write(pcm, 0, pcm.length);
            }
        }
    }

    /** Une trame des deux cotes, en seize bits, octet de poids fort d'abord. */
    private void convert() {
        paula.render(left, right);
        for (int i = 0; i < Paula.FRAME_BYTES; i++) {
            int at = i * BYTES_PER_SAMPLE;
            put16(at, left[i]);
            put16(at + 2, right[i]);
        }
    }

    /** Porte a l'echelle de seize bits la somme de deux canaux de huit. */
    private void put16(int at, int sample) {
        int scaled = Math.max(-32768, Math.min(32767, sample * 64));
        pcm[at] = (byte) (scaled >> 8);
        pcm[at + 1] = (byte) scaled;
    }

    /**
     * Enregistre AUSSI ce qui sort, dans un fichier d'onde.
     *
     * <p>Le fichier s'ecrit a la fermeture.
     */
    public void record(Path f) {
        this.recordTo = f;
        this.recorded = new ByteArrayOutputStream();
    }

    /** L'en-tete d'un fichier d'onde, puis les octets. */
    private void writeRecording() {
        if (recordTo == null || recorded == null || recorded.size() == 0) {
            return;
        }
        byte[] data = recorded.toByteArray();
        int rate = Paula.sampleRate();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write("RIFF".getBytes(StandardCharsets.US_ASCII));
            le32(out, 36 + data.length);
            out.write("WAVEfmt ".getBytes(StandardCharsets.US_ASCII));
            le32(out, 16);
            le16(out, 1);                              // PCM
            le16(out, 2);                              // deux canaux
            le32(out, rate);
            le32(out, rate * BYTES_PER_SAMPLE);
            le16(out, 4);                              // un echantillon des deux canaux
            le16(out, 16);
            out.write("data".getBytes(StandardCharsets.US_ASCII));
            le32(out, data.length);
            // Le fichier d'onde veut l'octet de poids faible d'abord.
            for (int i = 0; i < data.length; i += 2) {
                out.write(data[i + 1]);
                out.write(data[i]);
            }
            Path parent = recordTo.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(recordTo, out.toByteArray());
            System.out.println("  son -> " + recordTo.toAbsolutePath());
        } catch (IOException e) {
            System.out.println("  (pas de fichier d'onde : " + e + ")");
        }
    }

    private static void le16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write(v >> 8 & 0xFF);
    }

    private static void le32(ByteArrayOutputStream o, int v) {
        le16(o, v & 0xFFFF);
        le16(o, v >>> 16);
    }

    /** Rend la sortie audio. */
    public void close() {
        writeRecording();
        if (opened) {
            sink.close();
            opened = false;
        }
    }
}
