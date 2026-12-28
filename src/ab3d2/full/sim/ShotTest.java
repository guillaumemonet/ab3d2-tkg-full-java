package ab3d2.full.sim;
import ab3d2.full.Data;
import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.defs.DatabaseReader;
import ab3d2.full.level.Level;
import ab3d2.full.level.LevelReader;




/**
 * Eprouve le tir de chaque arme, dans quatre directions depuis le depart du niveau, sans fenetre :
 * la cadence, les munitions depensees, le vol des projectiles, qui doivent tous finir par
 * s'arreter, et l'impact des tirs instantanes.
 *
 * <pre>gradle -p full shotTest [-Plevel=a|all]</pre>
 */
public final class ShotTest {

    private ShotTest() {
    }

    public static void main(String[] args) {
        String arg = System.getProperty("rebirth.level", args.length > 0 ? args[0] : "a");
        if ("all".equalsIgnoreCase(arg)) {
            boolean all = true;
            for (char c = 'A'; c <= 'P'; c++) {
                all &= run(String.valueOf(c));
            }
            System.out.println(all ? "PASS (16 niveaux)" : "ECHEC");
            System.exit(all ? 0 : 2);
        }
        System.exit(run(arg.toUpperCase()) ? 0 : 2);
    }

    private static boolean run(String letterArg) {
        String letter = letterArg.toUpperCase();
        Level lvl = Data.level(letter.charAt(0));
        Database glf = Data.database();
        if (lvl == null || glf == null || glf.guns() == null) {
            System.err.println("niveau ou base GLF introuvable : " + letter);
            return false;
        }
        System.out.printf("=== ShotTest niveau %s ===%n", letter);
        boolean ok = true;
        for (int gun = 0; gun < glf.guns().size(); gun++) {
            ok &= gun(lvl, glf, gun);
        }
        System.out.println(ok ? "  -> PASS" : "  -> ECHEC");
        return ok;
    }

    private static boolean gun(Level lvl, Database glf, int gun) {
        Database.Gun g = glf.gun(gun);
        Database.BulletDef b = glf.bullet(g.shoot().bulletType());
        int fired = 0;
        int impacts = 0;
        int moved = 0;
        int leaked = 0;
        int badZone = 0;
        boolean ammoOk = true;

        for (int quarter = 0; quarter < 4; quarter++) {
            LevelSim sim = LevelSim.of(lvl);
            SinCos sinCos = Data.sinCos();
            PlayerSim p = new PlayerSim(sim, lvl, sinCos);
            Anims anims = new Anims(sim, lvl);
            anims.run();
            p.look(quarter * 2048);
            Inventory inv = new Inventory();
            inv.defaultGame(glf);
            inv.setAmmo(g.shoot().bulletType(), 100);            // de quoi tirer 4 fois au minimum
            Shots shots = new Shots(sim, glf, sinCos, lvl);
            Gunfire gunfire = new Gunfire(shots);

            int ammo0 = inv.ammo(g.shoot().bulletType());
            int shotsFired = 0;
            int seen = 0;
            // Neuf cents images : la duree de vie la plus longue est de cinq cents, et il y a
            // quatre tirs.
            for (int f = 0; f < 900; f++) {
                p.keyboardControl();
                p.fall();
                p.control();
                boolean pressed = shotsFired < 4;      // 4 tirs, puis on relache
                if (gunfire.fire(p, inv, gun, pressed)) {
                    shotsFired++;
                }
                int before = countActive(shots);
                int[] posBefore = positions(shots);
                shots.update();
                seen = Math.max(seen, before);
                moved += movedCount(shots, posBefore);
                for (Shots.Shot s : shots.shots()) {
                    if (s.active && (s.zone < 0 || s.zone >= sim.zones.length)) {
                        badZone++;
                    }
                    if (s.active && s.popping) {
                        impacts++;
                    }
                }
            }
            fired += shotsFired;
            // Chaque tir depense exactement ce que dit l'arme.
            ammoOk &= inv.ammo(g.shoot().bulletType()) == ammo0 - shotsFired * g.shoot().bulletCount();
            // Tous les emplacements doivent etre rendus.
            leaked += countActive(shots);
            if (seen == 0 && shotsFired > 0) {
                leaked += 1000;                        // aucun projectile n'est jamais apparu
            }
        }

        boolean ok = fired > 0 && ammoOk && leaked == 0 && badZone == 0
                && (b.hitScan() != 0 || moved > 0);
        System.out.printf("  arme %d %-18s (%s, delai %2d, x%d) : %d tirs, %d frames de vol,"
                + " %d frames d'impact%s%n",
                gun, g.name(), b.hitScan() != 0 ? "hitscan" : "projectile", g.shoot().delay(), g.shoot().bulletCount(),
                fired, moved, impacts,
                ok ? "" : String.format("  [!] ECHEC (munitions %s, fuites %d, zones %d)",
                        ammoOk ? "ok" : "FAUX", leaked, badZone));
        return ok;
    }

    private static int countActive(Shots shots) {
        int n = 0;
        for (Shots.Shot s : shots.shots()) {
            if (s.active) {
                n++;
            }
        }
        return n;
    }

    private static int[] positions(Shots shots) {
        int[] pos = new int[shots.shots().size() * 2];
        for (int i = 0; i < shots.shots().size(); i++) {
            pos[i * 2] = shots.shots().get(i).x;
            pos[i * 2 + 1] = shots.shots().get(i).z;
        }
        return pos;
    }

    private static int movedCount(Shots shots, int[] before) {
        int n = 0;
        for (int i = 0; i < shots.shots().size(); i++) {
            Shots.Shot s = shots.shots().get(i);
            if (s.active && (s.x != before[i * 2] || s.z != before[i * 2 + 1])) {
                n++;
            }
        }
        return n;
    }
}
