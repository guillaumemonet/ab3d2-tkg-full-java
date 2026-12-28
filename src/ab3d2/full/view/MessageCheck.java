package ab3d2.full.view;

import ab3d2.full.Data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

/**
 * La ligne de messages, confrontee au portage : tous les textes du jeu, les rappels et les pauses,
 * image par image.
 */
public final class MessageCheck {

    private static final int[] PICTURE = new int[MessageBoard.WIDTH * 256];

    private MessageCheck() {
    }

    public static void main(String[] args) throws Exception {
        String json = Files.readString(Path.of(System.getProperty("ab3d2.messages")));
        JsonArray steps = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("steps");
        MessageBoard board = new MessageBoard(Data.scrollFont());
        int wrong = 0;
        int images = 0;
        for (JsonElement e : steps) {
            JsonArray step = e.getAsJsonArray();
            play(board, step.get(0).getAsString());
            CRC32 crc = new CRC32();
            crc.update(bits(board));
            int ticks = step.get(1).getAsInt();
            for (int t = 0; t < ticks; t++) {
                board.tick();
                crc.update(bits(board));
            }
            images += ticks + 1;
            if (!String.format("%08x", crc.getValue()).equals(step.get(2).getAsString())) {
                if (wrong++ < 10) {
                    System.out.println("  ECART apres " + step);
                }
            }
        }
        System.out.printf("%d messages, %d images, %d ecart(s) -> %s%n", steps.size(), images, wrong,
                wrong == 0 ? "PASS" : "FAIL");
        if (wrong != 0) {
            System.exit(1);
        }
    }

    private static void play(MessageBoard board, String act) {
        int space = act.indexOf(' ');
        int n = Integer.parseInt(act.substring(space + 1));
        switch (act.substring(0, space)) {
            case "level" -> board.send(Data.level((char) ('a' + n / 10)).messages().get(n % 10));
            case "gun" -> board.sendName(Data.database().gun(n).name());
            case "object" -> board.sendName(Data.database().object(n).name());
            case "lights" -> board.send(Data.screenText("lumiere", n));
            case "quality" -> board.send(Data.screenText("qualite", n));
            case "recall" -> board.recall();
            default -> {
                board.replace(Data.text("textes/pause"));
                board.clear();
            }
        }
    }

    /** La bande telle que l'Amiga la range : un bit par pixel, quatre-vingts octets par ligne. */
    private static byte[] bits(MessageBoard board) {
        board.paint(PICTURE);
        byte[] out = new byte[MessageBoard.WIDTH * MessageBoard.HEIGHT / 8];
        for (int i = 0; i < out.length * 8; i++) {
            if (PICTURE[MessageBoard.TOP * MessageBoard.WIDTH + i] != 0) {
                out[i / 8] |= (byte) (0x80 >> i % 8);
            }
        }
        return out;
    }
}
