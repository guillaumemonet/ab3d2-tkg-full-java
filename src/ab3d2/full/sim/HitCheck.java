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
import java.util.HashMap;
import java.util.Map;

/**
 * Verifie le coup au but : qui une balle touche, et ce qu'elle lui laisse. Pour chaque coup : les
 * degats, le recul et les points de vie de chaque monstre, de chaque chose cassable et du joueur,
 * puis l'etat de la balle.
 *
 * <p>Les regles faciles a manquer :
 *
 * <ul>
 *   <li>les cibles se parcourent dans l'ordre du niveau, le joueur apres les monstres et les
 *       choses, et la premiere touchee arrete la balle ;</li>
 *   <li>un monstre recule comme le reste, ce qui ne se voit qu'a sa mort (voir
 *       {@link BitsCheck}) ;</li>
 *   <li>une balle arretee par un mur peut encore toucher ce qui est tout pres : une roquette qui
 *       creve derriere un monstre le blesse ;</li>
 *   <li>une balle immobile cherche ses cibles a quatre-vingt-une unites, et non quatre-vingts ;</li>
 *   <li>les degats du joueur bouclent a 256 : 359 points n'en font que 103.</li>
 * </ul>
 *
 * <p>Chaque cas tire DEUX coups : les degats s'ajoutent, alors que le recul se remplace.
 *
 * <pre>gradle -p full hitCheck</pre>
 */
public final class HitCheck {

    private HitCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.hit", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=hit");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }

        int ecarts = 0;
        int coups = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject n = el.getAsJsonObject();
            coups += n.getAsJsonArray("cases").size();
            ecarts += unNiveau(n);
        }
        System.out.printf("%n%d coups sur six niveaux, %d ecart(s) -> %s%n",
                coups, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    /** Les points de vie de depart de chaque cible, par rang. */
    private static final Map<Integer, Integer> VIES = new HashMap<>();

    private static int unNiveau(JsonObject n) {
        char lettre = n.get("level").getAsString().charAt(0);
        Level data = Data.level(lettre);
        Database glf = Data.database();
        World w = new World(data, glf);
        posesDuFichier(w, data);

        // Les memes cibles d'abord, sans quoi le reste comparerait deux niveaux differents.
        int ecarts = 0;
        JsonArray attendues = n.getAsJsonArray("targets");
        VIES.clear();
        for (var el : attendues) {
            JsonObject o = el.getAsJsonObject();
            int slot = o.get("slot").getAsInt();
            VIES.put(slot, o.get("hitPoints").getAsInt());
            int type = o.get("typeId").getAsInt();
            if (type == 0) {
                Aliens.Alien a = monstre(w, slot);
                if (a == null) {
                    System.out.printf("%s : monstre %d introuvable%n", lettre, slot);
                    return 1;
                }
                ecarts += cmp(lettre + " monstre " + slot + " x", a.x, o.get("x").getAsInt());
                ecarts += cmp(lettre + " monstre " + slot + " z", a.z, o.get("z").getAsInt());
                ecarts += cmp(lettre + " monstre " + slot + " hauteur", (short) a.height,
                        o.get("height").getAsInt());
                ecarts += cmp(lettre + " monstre " + slot + " zone", a.zone,
                        o.get("zone").getAsInt());
            } else {
                ObjectRuntime.Thing t = chose(w, slot);
                if (t == null) {
                    System.out.printf("%s : chose %d introuvable%n", lettre, slot);
                    return 1;
                }
                ecarts += cmp(lettre + " chose " + slot + " x", t.entity.x(),
                        o.get("x").getAsInt());
                ecarts += cmp(lettre + " chose " + slot + " z", t.entity.z(),
                        o.get("z").getAsInt());
                ecarts += cmp(lettre + " chose " + slot + " hauteur", (short) t.height,
                        o.get("height").getAsInt());
                ecarts += cmp(lettre + " chose " + slot + " zone", t.zone,
                        o.get("zone").getAsInt());
            }
        }
        if (ecarts != 0) {
            return ecarts;
        }

        int k = 0;
        for (var el : n.getAsJsonArray("cases")) {
            ecarts += unCoup(lettre + "/" + k++, w, el.getAsJsonObject());
            if (ecarts > 40) {
                return ecarts;                         // inutile d'en dire plus
            }
        }
        return ecarts;
    }

    /** Rend aux secteurs les hauteurs du fichier. Voir {@link BlastCheck}. */
    private static void posesDuFichier(World w, Level data) {
        LevelSim f = LevelSim.of(data);
        for (int i = 0; i < f.zones.length; i++) {
            if (f.zones[i] == null || w.lvl.zones[i] == null) {
                continue;
            }
            w.lvl.zones[i].floorH = f.zones[i].floorH;
            w.lvl.zones[i].roofH = f.zones[i].roofH;
            w.lvl.zones[i].upperFloorH = f.zones[i].upperFloorH;
            w.lvl.zones[i].upperRoofH = f.zones[i].upperRoofH;
        }
    }

    private static Aliens.Alien monstre(World w, int slot) {
        for (Aliens.Alien a : w.aliens.aliens()) {
            if (a.index == slot) {
                return a;
            }
        }
        return null;
    }

    private static ObjectRuntime.Thing chose(World w, int slot) {
        for (ObjectRuntime.Thing t : w.objects.things()) {
            if (t.rank == slot) {
                return t;
            }
        }
        return null;
    }

    private static int unCoup(String nom, World w, JsonObject c) {
        // --- tout remis a plat ---
        for (Aliens.Alien a : w.aliens.aliens()) {
            a.damageTaken = 0;
            a.impactX = 0;
            a.impactZ = 0;
            Integer vie = VIES.get(a.index);
            if (vie != null) {
                a.hitPoints = Math.max(1, vie);
            }
        }
        for (ObjectRuntime.Thing t : w.objects.things()) {
            t.damageTaken = 0;
            t.impactX = 0;
            t.impactZ = 0;
            Integer vie = VIES.get(t.rank);
            if (vie != null) {
                t.hitPoints = Math.max(1, vie);
            }
        }
        int mort = c.get("deadTarget").getAsInt();
        if (mort >= 0) {
            Aliens.Alien a = monstre(w, mort);
            if (a != null) {
                a.hitPoints = 0;
            }
            ObjectRuntime.Thing t = chose(w, mort);
            if (t != null) {
                t.hitPoints = 0;
            }
        }
        for (Shots.Shot s : w.shots.shots()) {
            s.active = false;
            s.zone = -1;
            s.popping = false;
            s.anim = 0;
            s.brightness = 0;
        }

        // --- le corps du joueur ---
        w.player.damageTaken = 0;
        w.player.impactX = 0;
        w.player.impactZ = 0;
        w.player.snapXOff = c.get("playerX").getAsInt() << 16;
        w.player.snapZOff = c.get("playerZ").getAsInt() << 16;
        w.player.height = 0;
        w.player.yOff = c.get("playerHeight").getAsInt() << 7;
        w.player.zone = c.get("playerZone").getAsInt();
        w.player.stoodInTop = c.get("playerUpper").getAsInt() != 0;

        // --- la balle, seule a voler ---
        Shots.Shot s = w.shots.shots().get(0);         // le premier tir du joueur
        s.active = true;
        s.popping = false;
        s.anim = 0;
        s.type = c.get("bulletType").getAsInt();
        s.zone = c.get("zone").getAsInt();
        s.upperZone = c.get("upper").getAsInt() != 0;
        s.x = c.get("x").getAsInt() << 16;
        s.z = c.get("z").getAsInt() << 16;
        s.velX = c.get("velX").getAsInt() << 16;
        s.velZ = c.get("velZ").getAsInt() << 16;
        s.velY = c.get("velY").getAsInt();
        s.power = c.get("power").getAsInt();
        s.enemyFlags = c.get("enemyFlags").getAsInt();
        s.lifetime = c.get("lifetime").getAsInt();
        s.gravity = 0;
        s.bounceHoriz = false;
        s.bounceVert = false;
        int h = c.get("height").getAsInt();
        s.accY = h << 7;
        s.heightWord = h;
        w.shots.tempFrames = c.get("frames").getAsInt();

        w.shots.update();

        JsonObject a = c.getAsJsonObject("after");
        int e = compareBalle(nom + " coup1", s, a.getAsJsonObject("bullet1"));

        // Ce que le premier coup a touche.
        JsonObject h1 = a.getAsJsonObject("hit1");
        int blesse = -1;
        int mal = 0;
        for (var el : a.getAsJsonArray("targets")) {
            int slot = el.getAsJsonObject().get("slot").getAsInt();
            Aliens.Alien m = monstre(w, slot);
            int d = m != null ? m.damageTaken : chose(w, slot).damageTaken;
            if (d != 0) {
                blesse = slot;
                mal = d;
                break;
            }
        }
        e += cmp(nom + " coup1 cible", blesse, h1.get("slot").getAsInt());
        e += cmp(nom + " coup1 degats", mal, h1.get("damage").getAsInt());
        e += cmp(nom + " coup1 joueur degats", w.player.damageTaken,
                h1.get("playerDamage").getAsInt());
        e += cmp(nom + " coup1 joueur reculX", w.player.impactX,
                h1.get("playerImpactX").getAsInt());
        e += cmp(nom + " coup1 joueur reculZ", w.player.impactZ,
                h1.get("playerImpactZ").getAsInt());

        // --- le second coup : meme balle, autre cap, autre force, rien d'efface entre les deux
        s.active = true;
        s.popping = false;
        s.anim = 0;
        s.zone = c.get("zone").getAsInt();
        s.upperZone = c.get("upper").getAsInt() != 0;
        s.power = c.get("power2").getAsInt();
        s.lifetime = c.get("lifetime").getAsInt();
        s.x = c.get("x2").getAsInt() << 16;
        s.z = c.get("z2").getAsInt() << 16;
        s.velX = c.get("velX2").getAsInt() << 16;
        s.velZ = c.get("velZ2").getAsInt() << 16;
        s.velY = 0;
        s.accY = h << 7;
        s.heightWord = h;

        w.shots.update();

        // --- ce qu'il en reste ---
        for (var el : a.getAsJsonArray("targets")) {
            JsonObject o = el.getAsJsonObject();
            int slot = o.get("slot").getAsInt();
            Aliens.Alien m = monstre(w, slot);
            int dmg;
            int ix;
            int iz;
            int pv;
            if (m != null) {
                dmg = m.damageTaken;
                ix = m.impactX;
                iz = m.impactZ;
                pv = m.hitPoints & 0xFF;
            } else {
                ObjectRuntime.Thing t = chose(w, slot);
                if (t == null) {
                    System.out.printf("%s : cible %d introuvable%n", nom, slot);
                    return 1;
                }
                dmg = t.damageTaken;
                ix = t.impactX;
                iz = t.impactZ;
                pv = t.hitPoints & 0xFF;
            }
            e += cmp(nom + " cible " + slot + " degats", dmg, o.get("damage").getAsInt());
            e += cmp(nom + " cible " + slot + " reculX", ix, o.get("impactX").getAsInt());
            e += cmp(nom + " cible " + slot + " reculZ", iz, o.get("impactZ").getAsInt());
            e += cmp(nom + " cible " + slot + " pv", pv, o.get("hitPoints").getAsInt());
            if (e > 12) {
                return e;
            }
        }
        JsonObject j = a.getAsJsonObject("player");
        e += cmp(nom + " joueur degats", w.player.damageTaken, j.get("damage").getAsInt());
        e += cmp(nom + " joueur reculX", w.player.impactX, j.get("impactX").getAsInt());
        e += cmp(nom + " joueur reculZ", w.player.impactZ, j.get("impactZ").getAsInt());

        e += compareBalle(nom + " coup2", s, a.getAsJsonObject("bullet"));
        return e;
    }

    /** L'etat d'une balle apres son image de vol. */
    private static int compareBalle(String nom, Shots.Shot s, JsonObject b) {
        int zone = s.active ? s.zone : -1;             // une balle liberee n'a plus de secteur
        int e = cmp(nom + " balle zone", zone, b.get("zone").getAsInt());
        e += cmp(nom + " balle x", s.x, b.get("x").getAsInt());
        e += cmp(nom + " balle z", s.z, b.get("z").getAsInt());
        e += cmp(nom + " balle velX", s.velX, b.get("velX").getAsInt());
        e += cmp(nom + " balle velZ", s.velZ, b.get("velZ").getAsInt());
        e += cmp(nom + " balle velY", (short) s.velY, b.get("velY").getAsInt());
        e += cmp(nom + " balle accY", s.accY, b.get("accY").getAsInt());
        e += cmp(nom + " balle hauteur", (short) s.heightWord, b.get("height").getAsInt());
        if (zone >= 0) {
            // L'animation d'une balle liberee ne veut plus rien dire : on ne la compare pas.
            e += cmp(nom + " balle etat", s.popping ? 1 : 0, b.get("status").getAsInt());
            e += cmp(nom + " balle anim", s.anim & 0xFF, b.get("anim").getAsInt());
            e += cmp(nom + " balle duree", (short) s.lifetime, b.get("lifetime").getAsInt());
        }
        return e;
    }

    private static int cmp(String quoi, int vu, int attendu) {
        if (vu == attendu) {
            return 0;
        }
        System.out.printf("%s : %d, attendu %d%n", quoi, vu, attendu);
        return 1;
    }
}
