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
import java.util.List;

/**
 * Verifie le souffle d'une explosion : les degats et le recul de chaque monstre et du joueur, la
 * poussee des projectiles, et les six flammes qu'elle seme. Les choses du niveau ne prennent rien.
 *
 * <p>Une flamme passe par la collision : contre un mur, elle s'arrete au mur, et son secteur n'est
 * pas toujours celui de l'explosion.
 *
 * <p>Chaque cas allume DEUX explosions, et le joueur encaisse apres chacune : un recul remplace le
 * precedent au lieu de s'y ajouter, et un impact encaisse s'efface. Rien n'est au repos au depart,
 * un monstre est deja mort, et un cas sur sept laisse trop peu de place pour toutes les flammes.
 *
 * <pre>gradle -p full blastCheck</pre>
 */
public final class BlastCheck {

    /** Le rang du premier tir du joueur parmi les entites. */
    private static int plrShotSlot;


    private BlastCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.blast", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=blast");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }
        int graine = root.get("seed").getAsInt();

        int ecarts = 0;
        int explosions = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject n = el.getAsJsonObject();
            explosions += n.getAsJsonArray("cases").size();
            ecarts += unNiveau(n, graine);
        }
        System.out.printf("%n%d explosions sur six niveaux, %d ecart(s) -> %s%n",
                explosions, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int unNiveau(JsonObject n, int graine) {
        char lettre = n.get("level").getAsString().charAt(0);
        Level data = Data.level(lettre);
        Database glf = Data.database();
        World w = new World(data, glf);
        posesDuFichier(w, data);
        plrShotSlot = data.playerEntity() - 60;        // vingt tirs du joueur et quarante des monstres

        int ecarts = 0;
        // Les memes monstres d'abord, sans quoi le reste comparerait deux scenes differentes.
        List<Aliens.Alien> vivants = enOrdre(w);
        JsonArray attendus = n.getAsJsonArray("aliens");
        if (vivants.size() != attendus.size()) {
            System.out.printf("%s : %d monstres, l'oracle en a %d%n", lettre, vivants.size(),
                    attendus.size());
            return 1;
        }
        for (int i = 0; i < vivants.size(); i++) {
            Aliens.Alien a = vivants.get(i);
            JsonObject o = attendus.get(i).getAsJsonObject();
            ecarts += cmp(lettre + " monstre " + i + " rang", a.index, o.get("slot").getAsInt());
            ecarts += cmp(lettre + " monstre " + i + " x", a.x, o.get("x").getAsInt());
            ecarts += cmp(lettre + " monstre " + i + " z", a.z, o.get("z").getAsInt());
            ecarts += cmp(lettre + " monstre " + i + " zone", a.zone, o.get("zone").getAsInt());
            ecarts += cmp(lettre + " monstre " + i + " hp", a.hitPoints,
                    o.get("hitPoints").getAsInt());
        }
        if (ecarts != 0) {
            return ecarts;
        }

        int k = 0;
        for (var el : n.getAsJsonArray("cases")) {
            ecarts += unCas(lettre + "/" + k++, w, vivants, el.getAsJsonObject(), graine);
            if (ecarts > 40) {
                return ecarts;                         // inutile d'en dire plus
            }
        }
        return ecarts;
    }

    /**
     * Rend aux secteurs les hauteurs du fichier : creer un {@link World} fait tourner une image,
     * qui deplace deja les portes et les ascenseurs, alors que le releve part du niveau intact.
     */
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

    /** Les monstres vivants, dans l'ordre du niveau. */
    private static List<Aliens.Alien> enOrdre(World w) {
        return w.aliens.aliens().stream().filter(a -> a.alive && a.zone >= 0).toList();
    }

    private static int unCas(String nom, World w, List<Aliens.Alien> monstres, JsonObject c,
                             int graine) {
        // --- la table remise a zero ---
        for (Aliens.Alien a : w.aliens.aliens()) {
            a.damageTaken = 0;
            a.impactX = 0;
            a.impactZ = 0;
        }
        w.player.damageTaken = 0;
        w.player.impactX = 0;
        w.player.impactZ = 0;
        w.player.impactY = 0;
        for (Shots.Shot s : w.shots.shots()) {
            s.active = false;
            s.zone = -1;
            s.velX = 0;
            s.velZ = 0;
            s.velY = 0;
            s.accY = 0;
            s.heightWord = 0;
            s.popping = false;
            s.anim = 0;
            s.gravity = 0;
            s.enemyFlags = 0;
        }
        // Un monstre sans points de vie, que le souffle doit ignorer.
        JsonObject a = c.getAsJsonObject("after");
        int mort = a.get("deadAlien").getAsInt();

        // --- le joueur, pose la ou l'oracle l'a pose ---
        JsonObject j = c.getAsJsonObject("player");
        w.player.snapXOff = j.get("x").getAsInt() << 16;
        w.player.snapZOff = j.get("z").getAsInt() << 16;
        w.player.height = 0;
        w.player.yOff = j.get("height").getAsInt() << 7;
        w.player.zone = j.get("zone").getAsInt();
        w.player.stoodInTop = j.get("upper").getAsInt() != 0;

        // --- les projectiles semes, avec des vitesses NON NULLES ---
        java.util.Set<Integer> semes = new java.util.HashSet<>();
        for (var el : c.getAsJsonArray("bullets")) {
            JsonObject b = el.getAsJsonObject();
            int emplacement = pool(b.get("slot").getAsInt());
            semes.add(emplacement);
            Shots.Shot t = w.shots.shots().get(emplacement);
            poser(w, t, b);
            int v = b.get("vel").getAsInt();
            t.velX = (s16(v) << 16) | 0x4000;
            t.velZ = (s16(-v - 13) << 16) | 0x8000;
            t.velY = s16(v * 3 - 900);
        }
        semes.add(Shots.POOL - 1);
        // --- le pool presque plein, un cas sur sept ---
        int bouches = a.get("busy").getAsInt();
        JsonObject j2 = c.getAsJsonObject("player");
        for (int k = 0; k < bouches; k++) {
            Shots.Shot t = w.shots.shots().get(1 + k);
            semes.add(1 + k);
            t.active = true;
            t.type = c.get("bulletType").getAsInt();
            t.popping = true;
            t.x = j2.get("x").getAsInt() << 16;
            t.z = j2.get("z").getAsInt() << 16;
            t.heightWord = j2.get("height").getAsInt();
            t.accY = t.heightWord << 7;
            t.zone = j2.get("zone").getAsInt();
            t.upperZone = j2.get("upper").getAsInt() != 0;
        }
        // --- le corps du joueur, qui BOUGE DEJA ---
        w.player.xSpdVal = (300 << 16) | 0x1234;
        w.player.zSpdVal = (-170 << 16) | 0xFEDC;
        w.player.snapYVel = -777;
        w.player.angSpd = 42;
        w.objects.inventory.consumables[0] = 20000;

        int e = 0;
        Shots.Shot src = w.shots.shots().get(Shots.POOL - 1);
        w.nav.seed(graine);
        e += unSouffle(nom + "/un", w, monstres, semes, src, c.getAsJsonObject("origin"),
                c.get("force").getAsInt(), c.get("bulletType").getAsInt(),
                a.getAsJsonObject("one"), mort);
        e += unSouffle(nom + "/deux", w, monstres, semes, src, c.getAsJsonObject("origin2"),
                c.get("force2").getAsInt(), c.get("bulletType").getAsInt(),
                a.getAsJsonObject("two"), mort);
        return e;
    }

    /** Un souffle : on l'allume, on compare, puis le corps l'encaisse. */
    private static int unSouffle(String nom, World w, List<Aliens.Alien> monstres,
                                 java.util.Set<Integer> semes, Shots.Shot src, JsonObject o,
                                 int force, int type, JsonObject a, int mort) {
        for (Aliens.Alien al : monstres) {
            al.hitPoints = al.index == mort ? 0 : Math.max(1, al.hitPoints);
            if (al.index != mort && al.hitPoints == 0) {
                al.hitPoints = 1;
            }
        }
        poser(w, src, o, type);
        w.shots.bulletMoveDefaults();
        w.shots.computeBlast(force, o.get("x").getAsInt(), o.get("z").getAsInt(),
                o.get("height").getAsInt(), o.get("zone").getAsInt(),
                o.get("upper").getAsInt() != 0, type);

        // --- la comparaison ---
        int e = 0;
        JsonArray oracles = a.getAsJsonArray("aliens");
        for (int i = 0; i < monstres.size(); i++) {
            Aliens.Alien m = monstres.get(i);
            JsonObject r = oracles.get(i).getAsJsonObject();
            e += cmp(nom + " monstre " + i + " degats", m.damageTaken & 0xFF,
                    r.get("damage").getAsInt());
            e += cmp(nom + " monstre " + i + " reculX", m.impactX, r.get("impactX").getAsInt());
            e += cmp(nom + " monstre " + i + " reculZ", m.impactZ, r.get("impactZ").getAsInt());
            // Le recul vertical d'un monstre ne sert a rien : on verifie seulement qu'il n'a pas
            // change sa vitesse de vol.
            e += cmp(nom + " monstre " + i + " vitesseY", m.velocityY, 0);
        }
        JsonObject pj = a.getAsJsonObject("player");
        e += cmp(nom + " joueur degats", w.player.damageTaken, pj.get("damage").getAsInt());
        e += cmp(nom + " joueur reculX", w.player.impactX, pj.get("impactX").getAsInt());
        e += cmp(nom + " joueur reculZ", w.player.impactZ, pj.get("impactZ").getAsInt());
        e += cmp(nom + " joueur reculY", w.player.impactY, pj.get("impactY").getAsInt());

        // Les CHOSES : aucune explosion ne les touche, jamais.
        for (var el : a.getAsJsonArray("things")) {
            e += cmp(nom + " chose " + el.getAsJsonObject().get("rank").getAsInt(),
                    0, el.getAsJsonObject().get("damage").getAsInt());
        }

        // Les projectiles pousses et les flammes semees.
        JsonArray attendu = a.getAsJsonArray("pool");
        int occupes = 0;
        for (Shots.Shot s : w.shots.shots()) {
            if (s.active) {
                occupes++;
            }
        }
        e += cmp(nom + " emplacements occupes", occupes, attendu.size());
        if (e != 0) {
            return e;
        }
        int i = 0;
        for (Shots.Shot s : w.shots.shots()) {
            if (!s.active) {
                continue;
            }
            JsonObject r = attendu.get(i).getAsJsonObject();
            String q = nom + " balle " + i;
            int emplacement = pool(r.get("slot").getAsInt());
            e += cmp(q + " emplacement", emplacement, w.shots.shots().indexOf(s));
            e += cmp(q + " x", s16(s.x >> 16), r.get("x").getAsInt());
            e += cmp(q + " z", s16(s.z >> 16), r.get("z").getAsInt());
            e += cmp(q + " accY", s.accY, r.get("accY").getAsInt());
            e += cmp(q + " hauteur", s.heightWord, r.get("height").getAsInt());
            e += cmp(q + " zone", s.zone, r.get("zone").getAsInt());
            e += cmp(q + " etage", s.upperZone ? 255 : 0, r.get("upper").getAsInt());
            e += cmp(q + " type", s.type, r.get("type").getAsInt());
            e += cmp(q + " vitesseX", s16(s.velX >> 16), r.get("velX").getAsInt());
            e += cmp(q + " vitesseZ", s16(s.velZ >> 16), r.get("velZ").getAsInt());
            e += cmp(q + " vitesseY", s16(s.velY), r.get("velY").getAsInt());
            e += cmp(q + " impact", s.popping ? 1 : 0, r.get("popping").getAsInt());
            e += cmp(q + " pas", s.anim, r.get("anim").getAsInt());
            i++;
        }
        e += cmp(nom + " hasard", w.nav.rand(), suivant(a));

        // Le joueur encaisse. La comparaison ci-dessus a consomme un tirage : on repose le
        // generateur.
        w.nav.seed(a.get("rand").getAsInt());
        int degats = w.player.applyDamage(w.objects.inventory, w.nav);
        JsonObject corps = a.getAsJsonObject("body");
        e += cmp(nom + " corps degats", degats, pj.get("damage").getAsInt());
        e += cmp(nom + " corps vitesseX", s16(w.player.xSpdVal >> 16),
                corps.get("xSpd").getAsInt());
        e += cmp(nom + " corps vitesseZ", s16(w.player.zSpdVal >> 16),
                corps.get("zSpd").getAsInt());
        e += cmp(nom + " corps vitesseY", w.player.snapYVel, corps.get("yVel").getAsInt());
        e += cmp(nom + " corps secousse", s16(w.player.angSpd), corps.get("angSpd").getAsInt());
        e += cmp(nom + " corps sante", s16(w.objects.inventory.health()),
                corps.get("health").getAsInt());
        e += cmp(nom + " corps hasard", w.nav.rand(), suivantDe(corps.get("rand").getAsInt()));
        w.nav.seed(corps.get("rand").getAsInt());
        return e;
    }

    /** L'etat du generateur apres l'explosion, compare par le tirage qui en decoule. */
    private static int suivant(JsonObject a) {
        return suivantDe(a.get("rand").getAsInt());
    }

    private static int suivantDe(int graine) {
        int g = graine & 0xFFFF;
        return ((g << 3 | g >>> 13) + 0x2343) & 0xFFFF;
    }

    private static void poser(World w, Shots.Shot s, JsonObject b) {
        poser(w, s, b, b.get("type").getAsInt());
    }

    private static void poser(World w, Shots.Shot s, JsonObject b, int type) {
        s.active = true;
        s.type = type;
        s.x = b.get("x").getAsInt() << 16;
        s.z = b.get("z").getAsInt() << 16;
        s.heightWord = b.get("height").getAsInt();
        s.accY = s.heightWord << 7;
        s.zone = b.get("zone").getAsInt();
        s.upperZone = b.get("upper").getAsInt() != 0;
        Database.BulletDef d = w.glf.bullet(type);
        s.gravity = d == null ? 0 : d.gravity();
    }

    /** Le rang d'un tir, d'apres son rang parmi les entites. */
    private static int pool(int slot) {
        return slot - plrShotSlot;
    }

    private static int s16(int v) {
        return (short) v;
    }

    private static int cmp(String quoi, int got, int want) {
        if (got == want) {
            return 0;
        }
        System.out.printf("%-48s %6d != %6d%n", quoi, got, want);
        return 1;
    }
}
