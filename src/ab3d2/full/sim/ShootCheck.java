package ab3d2.full.sim;

import ab3d2.full.SinCos;
import ab3d2.full.Data;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Le tir instantane du joueur contre l'oracle : {@code Plr1_Shot} du portage, releve coup par coup
 * dans {@code shoot.json}.
 *
 * <p>Chaque coup pose le joueur devant un monstre en vue, avec une arme, une distance, une hauteur
 * et une graine. On compare la cible retenue et sa profondeur, les degats et le recul de TOUTES les
 * entites, le nombre de marques, les munitions, et l'etat du generateur, qui prouve qu'on a tire
 * autant de des que le jeu.
 */
public final class ShootCheck {

    private ShootCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.shoot", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../ab3d2-tkg-rebirth extract -Pwhat=shoot");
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
        System.out.printf("%n%d coups, %d ecart(s)%n", coups, ecarts);
        if (coups == 0) {
            System.out.println("AUCUN COUP COMPARE");
            System.exit(1);
        }
        System.out.println(ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int unNiveau(JsonObject n) {
        char lettre = n.get("level").getAsString().charAt(0);
        Level data = Data.level(lettre);
        Database glf = Data.database();
        World w = new World(data, glf);
        posesDuFichier(w, data);

        int ecarts = 0;
        int k = 0;
        for (var el : n.getAsJsonArray("cases")) {
            ecarts += unCoup(lettre + "/" + k++, w, el.getAsJsonObject());
        }
        System.out.printf("niveau %c : %d coups, %d ecart(s)%n", lettre,
                n.getAsJsonArray("cases").size(), ecarts);
        return ecarts;
    }

    /** Rend aux secteurs les hauteurs que le FICHIER leur donne (voir {@link BlastCheck}). */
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

    private static int unCoup(String nom, World w, JsonObject c) {
        int ancre = c.get("anchor").getAsInt();
        Aliens.Alien cible = monstre(w, ancre);
        if (cible == null) {
            System.out.printf("%s : pas de monstre au rang %d%n", nom, ancre);
            return 1;
        }

        // --- tout remis a plat, et la cible seule en vue ---
        for (Aliens.Alien a : w.aliens.aliens()) {
            a.damageTaken = 0;
            a.impactX = 0;
            a.impactZ = 0;
            a.seePlayer = a == cible;
        }
        for (Shots.Shot s : w.shots.shots()) {
            s.active = false;
        }
        if (cible.hitPoints == 0) {
            cible.hitPoints = 200;
        }

        PlayerSim p = w.player;
        p.xOff = p.snapXOff = c.get("playerX").getAsInt() << 16;
        p.zOff = p.snapZOff = c.get("playerZ").getAsInt() << 16;
        p.yOff = p.height = c.get("playerY").getAsInt();
        p.angPos = c.get("angle").getAsInt() & SinCos.MASK;
        p.zone = c.get("playerZone").getAsInt();
        p.stoodInTop = c.get("playerUpper").getAsInt() != 0;
        p.aimSpeed = 0;

        Inventory inv = new Inventory();
        for (int b = 0; b < 20; b++) {
            inv.setAmmo(b, 999);
        }
        int gun = c.get("gun").getAsInt();
        w.nav.seed(c.get("seed").getAsInt());
        w.gunfire.timeToShoot = 0;
        w.gunfire.fire(p, inv, gun, true);

        JsonObject o = c.getAsJsonObject("after");
        int e = cmp(nom + " profondeur retenue", w.gunfire.depth(), o.get("targdist").getAsInt());
        int blesse = -1;
        for (Aliens.Alien a : w.aliens.aliens()) {
            if (blesse < 0 && (a.damageTaken != 0 || a.impactX != 0 || a.impactZ != 0)) {
                blesse = a.index;
            }
        }
        e += cmp(nom + " blesse", blesse, o.get("slot").getAsInt());
        e += cmp(nom + " degats", cible.damageTaken, o.get("anchorDamage").getAsInt());
        e += cmp(nom + " reculX", cible.impactX, o.get("anchorImpactX").getAsInt());
        e += cmp(nom + " reculZ", cible.impactZ, o.get("anchorImpactZ").getAsInt());
        int marques = 0;
        for (Shots.Shot s : w.shots.shots()) {
            if (s.active) {
                marques++;
            }
        }
        e += cmp(nom + " marques", marques, o.get("marks").getAsInt());
        int balle = w.glf.gun(gun).shoot().bulletType();
        e += cmp(nom + " munitions", inv.ammo(balle), o.get("ammo").getAsInt());
        e += cmp(nom + " generateur", w.nav.etat(), o.get("randAfter").getAsInt());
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
