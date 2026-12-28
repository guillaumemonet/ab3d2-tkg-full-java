package ab3d2.full.sim;

import ab3d2.full.Data;
import ab3d2.full.level.Level;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Le joueur contre l'oracle, image par image : les memes touches, tirees au hasard, dans le portage
 * ({@code releves/player.json}) et ici.
 *
 * <p>On compare la position voulue et la position arretee, les vitesses, le secteur, l'angle, la
 * taille, le balancement, le regard, la chute, les degats et le carburant. Les entites n'y arretent
 * pas le joueur : c'est un ecart voulu, voir {@link Collide}, que {@link MoveTest} eprouve.
 */
public final class PlayerCheck {

    private static final String[] FIELDS = {"touches", "x", "z", "y", "yOeil", "ySol", "vitesseY",
        "vitesseX", "vitesseZ", "secteur", "etage", "angle", "rotation", "taille", "balancement",
        "pas", "rebond", "regard", "visee", "chute", "degats", "carburant"};

    private PlayerCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.player", ""));
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — gradle -p ../ab3d2-tkg-rebirth extract -Pwhat=player");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }
        int frames = 0;
        int wrong = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject level = el.getAsJsonObject();
            char letter = level.get("level").getAsString().charAt(0);
            int k = 0;
            for (var c : level.getAsJsonArray("cases")) {
                JsonObject run = c.getAsJsonObject();
                frames += run.getAsJsonArray("frames").size();
                wrong += run(letter + "/" + k++, Data.level(letter), run) ? 0 : 1;
            }
        }
        System.out.printf("%d images, %d parcours faux%n", frames, wrong);
        System.out.println(wrong == 0 && frames > 0 ? "PASS" : "FAIL");
        if (wrong != 0 || frames == 0) {
            System.exit(1);
        }
    }

    /** Rejoue un parcours, et s'arrete a la premiere image fausse. */
    private static boolean run(String name, Level data, JsonObject c) {
        LevelSim lvl = LevelSim.of(data);
        PlayerSim p = new PlayerSim(lvl, data, Data.sinCos());
        p.inventory = new Inventory();
        p.inventory.consumables[0] = 200;
        int fuel = c.get("fuel").getAsInt();
        p.inventory.items[1] = fuel == 0 ? 0 : 0xFF;
        p.inventory.consumables[1] = fuel;

        p.xOff = p.snapXOff = c.get("x").getAsInt() << 16;
        p.zOff = p.snapZOff = c.get("z").getAsInt() << 16;
        p.yOff = p.snapYOff = c.get("y").getAsInt();
        p.snapTYOff = c.get("ty").getAsInt();
        p.zone = c.get("zone").getAsInt();
        p.stoodInTop = c.get("upper").getAsBoolean();
        p.angPos = c.get("angle").getAsInt();
        p.floorSpd = c.get("floorSpeed").getAsInt();
        boolean alwaysRun = c.get("alwaysRun").getAsBoolean();

        JsonArray frames = c.getAsJsonArray("frames");
        int previous = 0;
        for (int i = 0; i < frames.size(); i++) {
            JsonArray want = frames.get(i).getAsJsonArray();
            int mask = want.get(0).getAsInt();
            keys(p, mask, alwaysRun, previous);
            previous = mask;
            p.keyboardControl();
            p.fall();
            p.control();
            int[] got = {mask, p.snapXOff, p.snapZOff, p.snapYOff, p.yOff,
                p.snapTYOff, p.snapYVel, p.xSpdVal, p.zSpdVal, p.zone, p.stoodInTop ? 1 : 0,
                p.angPos, p.angSpd, p.height, p.bobble, p.walkSfxTime, p.bobbleY, p.lookOffset,
                p.aimSpeed, p.fallDamage, p.damageTaken, p.inventory.consumables[1]};
            boolean ok = true;
            for (int f = 1; f < got.length; f++) {
                if (got[f] != want.get(f).getAsInt()) {
                    System.out.printf("%s image %d, touches %x, %s : %d, attendu %d%n", name, i,
                            got[0], FIELDS[f], got[f], want.get(f).getAsInt());
                    ok = false;
                }
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static void keys(PlayerSim p, int mask, boolean alwaysRun, int previous) {
        p.forward = (mask & 1) != 0;
        p.backward = (mask & 2) != 0;
        p.stepLeft = (mask & 4) != 0;
        p.stepRight = (mask & 8) != 0;
        p.turnLeft = (mask & 16) != 0;
        p.turnRight = (mask & 32) != 0;
        p.run = (mask & 64) != 0 != alwaysRun;
        p.jump = (mask & 128) != 0;
        p.duckTap = (mask & 256) != 0;
        if ((mask & 512) != 0) {
            p.lookKey(-1);
        }
        if ((mask & 1024) != 0) {
            p.lookKey(1);
        }
        if ((mask & ~previous & 2048) != 0) {
            p.lookAhead();
        }
    }
}
