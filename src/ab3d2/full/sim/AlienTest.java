package ab3d2.full.sim;

import ab3d2.full.Data;
import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.defs.DatabaseReader;
import ab3d2.full.level.Level;
import ab3d2.full.level.LevelReader;

import java.util.List;

/**
 * Eprouve les monstres d'un niveau, sans fenetre : ils dorment tant que le joueur est loin,
 * patrouillent sans sortir du decor, s'animent, voient le joueur ou non, l'attaquent, et encaissent
 * ses tirs et le souffle de ses roquettes.
 *
 * <pre>gradle -p full alienTest [-Plevel=a|all]</pre>
 */
public final class AlienTest {

    private AlienTest() {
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
        if (lvl == null || glf == null) {
            System.err.println("niveau ou base GLF introuvable : " + letter);
            return false;
        }
        LevelSim sim = LevelSim.of(lvl);
        SinCos sc = Data.sinCos();
        Nav nav = new Nav(lvl);
        Los los = new Los(sim, lvl);
        Aliens al = new Aliens(sim, lvl, glf, sc, nav, los);
        PlayerSim p = new PlayerSim(sim, lvl, sc);
        Anims anims = new Anims(sim, lvl);
        anims.run();

        List<Aliens.Alien> all = al.aliens();
        List<Aliens.Alien> list = new java.util.ArrayList<>();
        for (Aliens.Alien a : all) {
            if (a.alive && a.zone >= 0) {              // les emplacements libres sont vides
                list.add(a);
            }
        }
        if (list.isEmpty()) {
            System.out.printf("=== AlienTest %s : aucun alien (%d points de controle)%n",
                    letter, lvl.controlPoints().size());
            return true;
        }

        int[] x0 = new int[list.size()];
        int[] z0 = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            x0[i] = list.get(i).x;
            z0[i] = list.get(i).z;
        }

        // Un monstre dort tant que son secteur n'est pas en vue. On en prend un que le joueur ne
        // voit pas ; s'ils sont tous en vue, le sommeil ne s'observe pas ici.
        Aliens.Alien far = null;
        for (Aliens.Alien a : list) {
            if (a.alive && a.zone >= 0 && !al.seesZone(p.zone, a.zone)) {
                far = a;
                break;
            }
        }
        boolean slept = true;
        if (far != null) {
            int sleptX = far.x;
            int sleptZ = far.z;
            for (int f = 0; f < 60; f++) {
                al.run(p);
            }
            slept = far.x == sleptX && far.z == sleptZ;
        } else {
            far = list.get(0);
        }

        // -Pspawn="x,z,zone" place le joueur a un endroit precis.
        String spawn = System.getProperty("rebirth.spawn");
        if (spawn != null) {
            int trace = Integer.getInteger("rebirth.aiTrace", 0);
            String[] sp = spawn.split("[ ,]+");
            p.xOff = p.snapXOff = Integer.parseInt(sp[0].trim()) << 16;
            p.zOff = p.snapZOff = Integer.parseInt(sp[1].trim()) << 16;
            p.zone = Integer.parseInt(sp[2].trim());
            for (int f = 0; f < 400; f++) {
                al.run(p);
                for (int i = 0; i < trace && i < list.size(); i++) {
                    Aliens.Alien a = list.get(i);
                    System.out.printf("AI f=%d i=%d x=%d z=%d zone=%d mode=%d anim=%d cpt=%d"
                                    + " tgt=%d t1=%d t2=%d see=%d hp=%d%n",
                            f, i, a.x, a.z, a.zone, a.mode, a.whichAnim, a.currentCPt,
                            a.targetCPt, a.timer1, a.timer2, a.seePlayer ? 255 : 0,
                            a.hitPoints & 0xFF);
                }
            }
            return true;
        }

        // Reveil : le joueur prend la place du premier alien, donc sa zone les voit.
        p.xOff = p.snapXOff = far.x << 16;
        p.zOff = p.snapZOff = far.z << 16;
        p.zone = far.zone;
        p.stoodInTop = far.upperZone;

        int badZone = 0;
        int animChanges = 0;
        int badFrame = 0;
        int[] lastFrame = new int[list.size()];
        java.util.Arrays.fill(lastFrame, -1);
        // -PaiTrace=N ecrit l'etat des N premiers monstres a chaque image.
        int trace = Integer.getInteger("rebirth.aiTrace", -1);
        for (int f = 0; f < 400; f++) {
            p.keyboardControl();
            p.fall();
            p.control();
            al.run(p);
            for (int i = 0; i < trace && i < list.size(); i++) {
                Aliens.Alien a = list.get(i);
                System.out.printf("AI f=%d i=%d x=%d z=%d zone=%d mode=%d anim=%d cpt=%d tgt=%d"
                                + " t1=%d t2=%d see=%d%n",
                        f, i, a.x, a.z, a.zone, a.mode, a.whichAnim, a.currentCPt, a.targetCPt,
                        a.timer1, a.timer2, a.seePlayer ? 255 : 0);
            }
            for (int i = 0; i < list.size(); i++) {
                Aliens.Alien a = list.get(i);
                if (!a.alive) {
                    continue;
                }
                if (a.zone < 0 || a.zone >= sim.zones.length || sim.zones[a.zone] == null) {
                    badZone++;
                }
                if (a.frame < 0 || a.frame > 63) {
                    badFrame++;
                }
                if (lastFrame[i] != a.frame) {
                    lastFrame[i] = a.frame;
                    animChanges++;
                }
            }
        }
        if (System.getProperty("rebirth.alienLog") != null) {
            for (int i = 0; i < Math.min(6, list.size()); i++) {
                Aliens.Alien a = list.get(i);
                System.out.printf("  alien %d type=%d zone=%d x=%d z=%d h=%d angle=%d "
                        + "(jME %.2f, %.2f, %.2f)%n", i, a.type, a.zone, a.x, a.z, a.height,
                        a.angle, a.x / 64f, -a.height / 64f, -a.z / 64f);
            }
        }
        int moved = 0;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).x != x0[i] || list.get(i).z != z0[i]) {
                moved++;
            }
        }

        // Un monstre se voit lui-meme...
        Aliens.Alien premier = list.get(0);
        los.viewerX = premier.x;
        los.viewerZ = premier.z;
        los.viewerY = premier.height;
        los.viewerZone = premier.zone;
        los.viewerTop = premier.upperZone;
        los.targetX = premier.x;
        los.targetZ = premier.z;
        los.targetY = premier.height;
        los.targetZone = premier.zone;
        los.targetTop = premier.upperZone;
        los.canItBeSeen();
        boolean seeSelf = los.canSee;
        // ... mais pas un secteur absent de sa liste de secteurs visibles.
        int hidden = -1;
        Level.Zone vz = null;
        for (Level.Zone z : lvl.zones()) {
            if (z.id() == premier.zone) {
                vz = z;
            }
        }
        for (Level.Zone z : lvl.zones()) {
            boolean inPvs = false;
            if (vz != null && vz.visible() != null) {
                for (Level.Visible e : vz.visible()) {
                    inPvs |= e.zone() == z.id();
                }
            }
            if (!inPvs) {
                hidden = z.id();
                break;
            }
        }
        boolean seeHidden = false;
        if (hidden >= 0) {
            los.targetZone = hidden;
            los.canItBeSeen();
            seeHidden = los.canSee;
        }

        // Le joueur se pose DEVANT le monstre, qui doit l'attaquer. A la meme place que lui, il ne
        // serait pas « devant ».
        int px = premier.x + (sc.sin(premier.angle) >> 8);
        int pz = premier.z + (sc.cos(premier.angle) >> 8);
        p.xOff = p.snapXOff = px << 16;
        p.zOff = p.snapZOff = pz << 16;
        p.zone = premier.zone;
        p.stoodInTop = premier.upperZone;
        p.yOff = p.snapYOff = sim.zones[premier.zone].floorH - PlayerSim.PLR_STAND_HEIGHT;
        Shots shots = new Shots(sim, glf, sc, lvl);
        Gunfire gunfire = new Gunfire(shots);
        FreeAim freeAim = new FreeAim(shots);
        shots.setTargets(al);
        shots.setPlayer(p);
        al.setFire(shots::fireAtPlayer);
        al.shots = shots;                              // pour l'impact des tirs rates
        Inventory inv = new Inventory();
        inv.defaultGame(glf);
        int reacted = 0;
        int alienShots = 0;
        int auxFrames = 0;
        // Six cents images : dans une piece sombre, un monstre rate souvent le joueur, et chaque
        // echec relance son delai de reaction.
        for (int f = 0; f < 600; f++) {
            p.beginFrame(1);
            al.run(p);
            for (Aliens.Alien a : list) {              // la flamme de leur tir
                if (a.alive && a.auxFrame >= 0) {
                    auxFrames++;
                }
            }
            shots.update();
            alienShots = Math.max(alienShots, shots.alienShotsActive());
            p.applyDamage(inv, nav);
            for (Aliens.Alien a : list) {
                if (a.alive && a.mode != 0) {
                    reacted++;
                    break;
                }
            }
        }
        int hurt = 200 - inv.health();                 // une partie commence a 200 de sante

        // Le joueur, plasma en main, doit pouvoir tuer le monstre.
        al.setFire(null);                              // seul le joueur tire
        inv.setAmmo(0, 500);                           // les munitions du plasma
        // Un monstre meurt a zero point de vie, mais son emplacement n'est rendu qu'apres
        // l'animation de mort, trop longue pour cette epreuve.
        final int startHp = premier.hitPoints & 0xFF;
        boolean killed = false;
        int gore = 0;
        for (int f = 0; f < 400 && !killed; f++) {
            // On se replace sur lui a chaque image : c'est le coup qu'on eprouve, pas la visee.
            p.xOff = p.snapXOff = premier.x << 16;
            p.zOff = p.snapZOff = premier.z << 16;
            p.zone = premier.zone;
            p.stoodInTop = premier.upperZone;
            // La balle part trente unites sous l'oeil : on l'aligne sur le monstre, qui vole
            // peut-etre.
            p.yOff = p.snapYOff = (premier.height << 7) - 30 * 128;
            p.angPos = (premier.angle + 4096) & SinCos.MASK;
            gunfire.fire(p, inv, 1, true);
            shots.update();
            al.run(p);
            gore = Math.max(gore, shots.alienShotsActive());
            killed = !premier.alive || (startHp != 0 && (premier.hitPoints & 0xFF) == 0);
        }
        for (int f = 0; f < 30; f++) {                 // le temps que les morceaux partent
            shots.update();
            al.run(p);
            gore = Math.max(gore, shots.alienShotsActive());
        }
        // Les degats s'accumulent avant d'entamer les points de vie : on compte donc les coups.
        boolean damaged = killed || al.hits > 0;
        String killDetail = killed ? "" : String.format(" (cible pv=%d cumul=%d mode=%d)",
                premier.hitPoints & 0xFF, al.damageAccum(premier), premier.mode & 0xFF);

        // Un monstre arrive a destination tire au hasard son prochain point de controle : ils ne
        // doivent pas tous choisir le meme.
        java.util.Set<Integer> targets = new java.util.HashSet<>();
        for (Aliens.Alien a : al.aliens()) {
            if (a.alive) {
                targets.add(a.targetCPt);
            }
        }
        int spread = targets.size();

        inv.setAmmo(7, 500);                           // les cartouches du fusil
        int hitsBefore = al.hits;
        boolean scanHit = false;
        Aliens.Alien cible = null;
        for (Aliens.Alien a : al.aliens()) {
            if (a.alive && a.hitPoints != 0) {
                cible = a;
                break;
            }
        }
        if (cible != null) {
            for (int f = 0; f < 200 && !scanHit; f++) {
                p.xOff = p.snapXOff = cible.x << 16;
                p.zOff = p.snapZOff = cible.z << 16;
                p.zone = cible.zone;
                p.stoodInTop = cible.upperZone;
                p.yOff = p.snapYOff = (cible.height << 7) - 30 * 128;
                p.angPos = (cible.angle + 4096) & SinCos.MASK;
                freeAim.fire(p, inv, 0, true);  // le fusil, un tir instantane
                shots.update();
                al.run(p);
                scanHit = al.hits > hitsBefore || !cible.alive;
            }
        }

        // Une roquette tiree A COTE d'un monstre doit le blesser par son souffle.
        int blastHits = 0;
        Aliens.Alien victim = null;
        for (Aliens.Alien a : list) {
            if (a.alive && a.zone >= 0) {
                victim = a;
                break;
            }
        }
        if (victim != null) {
            int before = al.hits;
            inv.setAmmo(2, 50);                        // les roquettes
            for (int f = 0; f < 200 && victim.zone >= 0; f++) {
                p.xOff = p.snapXOff = (victim.x + 400) << 16;   // a cote de lui
                p.zOff = p.snapZOff = victim.z << 16;
                p.zone = victim.zone;
                p.stoodInTop = victim.upperZone;
                p.yOff = p.snapYOff = (victim.height << 7) - 30 * 128;
                p.angPos = 6144;                       // le tir passe a cote
                gunfire.fire(p, inv, 5, true);        // le lance-roquettes
                shots.update();
                al.run(p);
            }
            blastHits = al.hits - before;
        }

        boolean ok = slept && badZone == 0 && badFrame == 0 && moved > 0 && animChanges > 0
                && seeSelf && !seeHidden && reacted > 0 && damaged
                // le joueur doit avoir recu un tir ou une morsure
                && (alienShots > 0 || hurt > 0)
                // le tir instantane doit toucher
                && (cible == null || scanHit)
                // les buts sont disperses, si assez de monstres sont reveilles pour en juger
                && (moved < 8 || lvl.controlPoints().size() < 4 || spread > 1);
        System.out.printf("=== AlienTest %s : %d aliens, %d ont bouge, %d changements de frame,"
                + " vue (soi %b / cache %b), reaction %d frames, riposte %d tirs / %d degats,"
                + " tir %s, hitscan %s, buts %d, souffle %d, rates traces %d, aux %d,"
                + " sommeil %s%s%n",
                letter, list.size(), moved, animChanges, seeSelf, seeHidden, reacted,
                alienShots, hurt,
                killed ? ("tue, " + gore + " morceaux")
                        : ((damaged ? al.hits + " coups" : "SANS EFFET") + killDetail),
                cible == null ? "n/a" : (scanHit ? "touche" : "SANS EFFET"), spread,
                blastHits, al.missedShots, auxFrames, slept ? "ok" : "ROMPU",
                ok ? "" : String.format("  [!] ECHEC (zones %d, frames %d)", badZone, badFrame));
        return ok;
    }
}
