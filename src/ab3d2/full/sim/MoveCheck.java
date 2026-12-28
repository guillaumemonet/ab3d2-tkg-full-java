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
import java.util.ArrayList;
import java.util.List;

/**
 * Verifie la collision avec le decor, par laquelle passe tout ce qui se deplace : joueur, balles,
 * monstres, flammes. Pour chaque deplacement :
 *
 * <ul>
 *   <li>le point, le secteur et l'etage d'arrivee ;</li>
 *   <li>le mur touche et la hauteur du contact, prise au point de contact et non a l'arrivee ;</li>
 *   <li>la direction du mur, donnee seulement a ce qui rebondit ;</li>
 *   <li>le chemin des secteurs traverses ;</li>
 *   <li>les aretes marquees : c'est ce qui ouvre les portes.</li>
 * </ul>
 *
 * <p>On part de chaque secteur de six niveaux, une fois sur deux tout contre un mur, dans seize
 * directions, a trois distances et avec les reglages de chaque sorte de mobile. Une fois sur
 * quatre, la hauteur de depart touche exactement le sol ou le plafond, pour eprouver les egalites.
 *
 * <pre>gradle -p full moveCheck</pre>
 */
public final class MoveCheck {

    private MoveCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.move", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=move");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }

        int ecarts = 0;
        int pas = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject n = el.getAsJsonObject();
            pas += n.getAsJsonArray("cases").size();
            ecarts += unNiveau(n);
        }
        System.out.printf("%n%d deplacements sur six niveaux, %d ecart(s) -> %s%n",
                pas, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int unNiveau(JsonObject n) {
        char lettre = n.get("level").getAsString().charAt(0);
        Level data = Data.level(lettre);
        LevelSim lvl = LevelSim.of(data);
        Move move = new Move(lvl);

        int ecarts = 0;
        int montres = 0;
        for (var el : n.getAsJsonArray("cases")) {
            JsonObject c = el.getAsJsonObject();
            int e = unCas(lvl, move, c, montres < 6);
            if (e != 0) {
                montres++;
            }
            ecarts += e;
        }
        System.out.printf("%s  %4d deplacements  %s%n", lettre,
                n.getAsJsonArray("cases").size(), ecarts == 0 ? "OK" : ecarts + " ecart(s)");
        return ecarts;
    }

    private static int unCas(LevelSim lvl, Move move, JsonObject c, boolean bavard) {
        int bit = c.get("wallFlags").getAsInt();
        // Les marques des aretes s'accumulent : on efface celle qu'on va poser, pour ne relever
        // que ce deplacement.
        for (int i = 0; i < lvl.edgeFlags.length; i++) {
            lvl.edgeFlags[i] &= ~bit;
        }

        move.oldx = c.get("oldx").getAsInt();
        move.oldz = c.get("oldz").getAsInt();
        move.oldy = c.get("oldy").getAsInt();
        move.newx = c.get("newx").getAsInt();
        move.newz = c.get("newz").getAsInt();
        move.newy = c.get("newy").getAsInt();
        move.zone = c.get("zone").getAsInt();
        move.stoodInTop = c.get("stoodInTop").getAsInt() != 0;
        move.extLen = c.get("extLen").getAsInt();
        move.awayFromWall = c.get("awayFromWall").getAsInt();
        move.wallBounce = c.get("wallBounce").getAsInt() != 0;
        move.exitFirst = c.get("exitFirst").getAsInt() != 0;
        move.wallFlags = bit;
        move.stepUp = c.get("stepUp").getAsInt();
        move.stepDown = c.get("stepDown").getAsInt();
        move.thingHeight = c.get("thingHeight").getAsInt();
        // La direction du mur n'est pas toujours donnee : une valeur reconnaissable dit si elle
        // l'a ete.
        move.wallXSize = 0x5A5A;
        move.wallZSize = 0x5A5A;
        move.wallLength = 0x5A5A;

        move.moveObject();

        JsonObject a = c.getAsJsonObject("after");
        StringBuilder dit = new StringBuilder();
        int e = 0;
        e += cmp(dit, "newx", (short) move.newx, a.get("newx").getAsInt());
        e += cmp(dit, "newz", (short) move.newz, a.get("newz").getAsInt());
        e += cmp(dit, "newy", move.newy, a.get("newy").getAsInt());
        e += cmp(dit, "zone", move.zone, a.get("zone").getAsInt());
        e += cmp(dit, "hitwall", move.hitwall ? 1 : 0, a.get("hitwall").getAsInt());
        e += cmp(dit, "etage", move.stoodInTop ? 1 : 0, a.get("stoodInTop").getAsInt());
        e += cmp(dit, "wallhitheight", move.wallhitheight, a.get("wallhitheight").getAsInt());
        e += cmp(dit, "wallXSize", (short) move.wallXSize, a.get("wallXSize").getAsInt());
        e += cmp(dit, "wallZSize", (short) move.wallZSize, a.get("wallZSize").getAsInt());
        e += cmp(dit, "wallLength", (short) move.wallLength, a.get("wallLength").getAsInt());

        JsonArray chemin = a.getAsJsonArray("roomPath");
        e += cmp(dit, "chemin (longueur)", move.roomPath.size(), chemin.size());
        for (int i = 0; i < Math.min(move.roomPath.size(), chemin.size()); i++) {
            e += cmp(dit, "chemin[" + i + "]", move.roomPath.get(i), chemin.get(i).getAsInt());
        }

        List<Integer> armees = new ArrayList<>();
        for (int i = 0; i < lvl.edgeFlags.length; i++) {
            if ((lvl.edgeFlags[i] & bit) != 0) {
                armees.add(i);
            }
        }
        JsonArray att = a.getAsJsonArray("flagged");
        e += cmp(dit, "aretes armees (nombre)", armees.size(), att.size());
        for (int i = 0; i < Math.min(armees.size(), att.size()); i++) {
            e += cmp(dit, "arete[" + i + "]", armees.get(i), att.get(i).getAsInt());
        }

        if (e != 0 && bavard) {
            System.out.printf("  %s zone %d  (%d,%d,%d) -> (%d,%d,%d)%n",
                    c.get("config").getAsString(), c.get("zone").getAsInt(),
                    c.get("oldx").getAsInt(), c.get("oldz").getAsInt(), c.get("oldy").getAsInt(),
                    c.get("newx").getAsInt(), c.get("newz").getAsInt(), c.get("newy").getAsInt());
            System.out.print(dit);
        }
        return e;
    }

    private static int cmp(StringBuilder dit, String quoi, int got, int want) {
        if (got == want) {
            return 0;
        }
        dit.append(String.format("      %-24s %8d != %8d%n", quoi, got, want));
        return 1;
    }
}
