package ab3d2.full.sim;

import ab3d2.full.Data;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Verifie la gerbe de morceaux qu'un monstre laisse en mourant. Chaque morceau garde la moitie du
 * recul du dernier coup : un monstre abattu de face ne s'eparpille pas comme un monstre abattu de
 * dos.
 *
 * <p>Les emplacements de tir portent avant chaque gerbe les restes d'un tir precedent, parce qu'un
 * morceau n'en remplace qu'une partie : sa duree de vie et sa gravite sont celles qui trainaient
 * la. Ils sont plus ou moins occupes d'un cas a l'autre, du vide au plein.
 *
 * <p>Deux regles faciles a manquer : un morceau ne rebondit jamais, quoi qu'en dise sa definition ;
 * et sa hauteur de dessin est celle du mort, alors que sa hauteur de vol est six plus bas.
 *
 * <p>Le jeu se trompe d'endroit en ecrivant le type des morceaux, et deplace un autre projectile
 * (voir {@code Shots}). Pour les deux derniers emplacements, cela tombe sur des entites
 * auxiliaires, qui ne sont pas comparees.
 *
 * <pre>gradle -p full bitsCheck</pre>
 */
public final class BitsCheck {

    private BitsCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.bits", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=bits");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }

        int ecarts = 0;
        int gerbes = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject n = el.getAsJsonObject();
            gerbes += n.getAsJsonArray("cases").size();
            ecarts += unNiveau(n);
        }
        System.out.printf("%n%d gerbes sur six niveaux, %d ecart(s) -> %s%n",
                gerbes, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int unNiveau(JsonObject n) {
        char lettre = n.get("level").getAsString().charAt(0);
        Level data = Data.level(lettre);
        Database glf = Data.database();
        LevelSim lvl = LevelSim.of(data);
        // Pas de {@link World} : il ferait tourner une image et deplacerait les ascenseurs.
        Shots shots = new Shots(lvl, glf, Data.sinCos(), data);
        Nav nav = new Nav(data);
        shots.nav = nav;

        int ecarts = 0;
        int montres = 0;
        for (var el : n.getAsJsonArray("cases")) {
            int e = unCas(shots, nav, el.getAsJsonObject(), lettre, montres < 6);
            if (e != 0) {
                montres++;
            }
            ecarts += e;
        }
        System.out.printf("%s  %4d gerbes  %s%n", lettre,
                n.getAsJsonArray("cases").size(), ecarts == 0 ? "OK" : ecarts + " ecart(s)");
        return ecarts;
    }

    private static int unCas(Shots shots, Nav nav, JsonObject c, char lettre, boolean bavard) {
        var pool = shots.shots();
        int busy = c.get("busy").getAsInt();
        int zone = c.get("zone").getAsInt();
        int zoneOccupee = c.get("busyZone").getAsInt();
        for (int i = 0; i < Shots.PLR_POOL; i++) {
            pool.get(i).active = false;                // les tirs du joueur ne servent pas ici
        }
        for (int k = 0; k < Shots.ALIEN_POOL; k++) {
            salir(pool.get(Shots.PLR_POOL + k), k, (busy & (1 << k)) != 0, zoneOccupee);
        }
        nav.seed(c.get("seed").getAsInt());

        shots.explodeIntoBits(c.get("splat").getAsInt(), c.get("count").getAsInt(),
                c.get("newx").getAsInt(), c.get("newz").getAsInt(),
                c.get("height").getAsInt(), zone, c.get("upper").getAsInt() != 0,
                c.get("impactX").getAsInt(), c.get("impactZ").getAsInt());

        JsonObject a = c.getAsJsonObject("after");
        JsonArray attendu = a.getAsJsonArray("pool");
        int e = 0;
        for (int k = 0; k < Shots.ALIEN_POOL; k++) {
            Shots.Shot s = pool.get(Shots.PLR_POOL + k);
            JsonObject r = attendu.get(k).getAsJsonObject();
            String q = lettre + " " + c.get("count").getAsInt() + "/"
                    + Integer.toHexString(busy) + " #" + k;
            e += cmp(q + " secteur", s.zone, r.get("zone").getAsInt());
            e += cmp(q + " pris", s.active ? 1 : 0, r.get("zone").getAsInt() >= 0 ? 1 : 0);
            e += cmp(q + " x", s.x, r.get("x").getAsInt());
            e += cmp(q + " z", s.z, r.get("z").getAsInt());
            e += cmp(q + " vitesseX", s.velX, r.get("velX").getAsInt());
            e += cmp(q + " vitesseZ", s.velZ, r.get("velZ").getAsInt());
            e += cmp(q + " vitesseY", s.velY, r.get("velY").getAsInt());
            e += cmp(q + " puissance", s.power, r.get("power").getAsInt());
            e += cmp(q + " impact", s.popping ? 255 : 0, r.get("status").getAsInt());
            e += cmp(q + " definition", s.type, r.get("size").getAsInt());
            e += cmp(q + " hauteurAcc", s.accY, r.get("accY").getAsInt());
            e += cmp(q + " anim", s.anim, r.get("anim").getAsInt());
            e += cmp(q + " gravite", s.gravity, r.get("gravity").getAsInt());
            e += cmp(q + " duree", s.lifetime, r.get("lifetime").getAsInt());
            int flags = r.get("flags").getAsInt() & 0xFFFF;
            e += cmp(q + " rebondH", s.bounceHoriz ? 1 : 0, (flags >> 8) != 0 ? 1 : 0);
            e += cmp(q + " rebondV", s.bounceVert ? 1 : 0, (flags & 0xFF) != 0 ? 1 : 0);
            e += cmp(q + " etage", s.upperZone ? 255 : 0, r.get("upper").getAsInt());
            e += cmp(q + " cibles", s.enemyFlags, r.get("enemyFlags").getAsInt());
            e += cmp(q + " hauteur", s.heightWord, r.get("height").getAsInt());
            if (e != 0 && !bavard) {
                return e;
            }
        }
        // Le hasard ne se lit pas, mais le tirage suivant se compare.
        e += cmp(lettre + " hasard", nav.rand(), suivantDe(a.get("rand").getAsInt()));
        nav.seed(a.get("rand").getAsInt());
        return e;
    }

    /**
     * Les restes d'un tir precedent dans un emplacement : aucun champ n'est nul, fractions
     * comprises.
     */
    private static void salir(Shots.Shot s, int k, boolean busy, int zone) {
        s.active = busy;
        s.zone = busy ? zone : -1;
        s.velX = ((700 + k * 13) << 16) | ((0x1234 + k * 0x111) & 0xFFFF);
        s.velZ = ((-400 - k * 7) << 16) | ((0xFEDC - k * 0x101) & 0xFFFF);
        s.velY = 333 - k * 5;
        s.power = 0x55;
        s.popping = busy;
        s.type = 7;
        s.accY = 123456 + k * 97;
        s.anim = k & 0xFF;
        s.gravity = 40 + k;
        s.lifetime = 500 + k;
        s.bounceHoriz = true;
        s.bounceVert = true;
        s.upperZone = false;
        s.enemyFlags = 0x12345678;
        s.heightWord = 900 + k;
        s.x = ((1000 + k * 3) << 16) | 0xABCD;
        s.z = ((-2000 - k * 5) << 16) | 0x4321;
    }

    /** Le tirage qui suit cette graine. */
    private static int suivantDe(int graine) {
        int g = graine & 0xFFFF;
        return ((g << 3 | g >>> 13) + 0x2343) & 0xFFFF;
    }

    private static int cmp(String quoi, int got, int want) {
        if (got == want) {
            return 0;
        }
        System.out.printf("  %-44s %d != %d%n", quoi, got, want);
        return 1;
    }
}
