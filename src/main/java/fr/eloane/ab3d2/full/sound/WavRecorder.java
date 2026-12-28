package fr.eloane.ab3d2.full.sound;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Garde ce qui sort et l'ecrit dans un fichier d'onde : seize bits, deux cotes. */
final class WavRecorder {

    private static final int HEADER_SIZE = 44;

    private final Path file;
    private final int rate;
    private final ByteArrayOutputStream recorded = new ByteArrayOutputStream();

    WavRecorder(Path file, int rate) {
        this.file = file;
        this.rate = rate;
    }

    void add(short[] stereo) {
        ByteBuffer bytes = littleEndian(stereo.length * 2);
        bytes.asShortBuffer().put(stereo);
        recorded.write(bytes.array(), 0, bytes.capacity());
    }

    void write() {
        if (recorded.size() == 0) {
            return;
        }
        ByteBuffer wav = littleEndian(HEADER_SIZE + recorded.size());
        wav.put(ascii("RIFF")).putInt(wav.capacity() - 8).put(ascii("WAVE"));
        wav.put(ascii("fmt ")).putInt(16)
                .putShort((short) 1)                   // PCM
                .putShort((short) 2)                   // deux cotes
                .putInt(rate).putInt(rate * 4)         // octets par seconde
                .putShort((short) 4)                   // octets par echantillon des deux cotes
                .putShort((short) 16);
        wav.put(ascii("data")).putInt(recorded.size()).put(recorded.toByteArray());
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, wav.array());
            System.out.println("  son -> " + file.toAbsolutePath());
        } catch (IOException e) {
            System.out.println("  (pas de fichier d'onde : " + e + ")");
        }
    }

    private static ByteBuffer littleEndian(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
