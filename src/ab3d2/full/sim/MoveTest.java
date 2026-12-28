package ab3d2.full.sim;
import ab3d2.full.Data;
import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.defs.DatabaseReader;
import ab3d2.full.level.Level;
import ab3d2.full.level.LevelReader;




import java.util.ArrayList;
import java.util.List;

/**
 * Eprouve les deplacements du joueur, sans fenetre : la traversee des secteurs, l'arret contre les
 * murs, la hauteur, les portes, le ramassage et la collision avec les monstres.
 *
 * <pre>gradle -p full moveTest [-Plevel=a]</pre>
 */
public final class MoveTest {

    private MoveTest() {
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
        if (lvl == null) {
            System.err.println("niveau introuvable : " + letter);
            return false;
        }
        SinCos sinCos = Data.sinCos();
        System.out.printf("=== MoveTest niveau %s : %d zones, %d aretes, %d portes, %d lifts ===%n",
                letter, lvl.zones().size(), lvl.edges().size(),
                lvl.doors().size(), lvl.lifts().size());

        boolean ok = true;
        for (int quarter = 0; quarter < 4; quarter++) {
            int angle = quarter * 2048;                // 0, 90, 180, 270 degres
            ok &= walk(lvl, sinCos, angle, 200);
        }
        ok &= doors(lvl);
        ok &= pickups(letter, lvl);
        ok &= solids(lvl);
        ok &= abilities(lvl);
        System.out.println(ok ? "  -> PASS" : "  -> ECHEC");
        return ok;
    }

    /** Une porte s'ouvre au contact du joueur, puis se referme. */
    private static boolean doors(Level lvl) {
        if (lvl.doors().isEmpty()) {
            return true;
        }
        LevelSim sim = LevelSim.of(lvl);
        Anims anims = new Anims(sim, lvl);
        anims.run();
        int opened = 0;
        for (int i = 0; i < lvl.doors().size(); i++) {
            Level.Liftable dr = lvl.doors().get(i);
            int roofBefore = sim.zones[dr.zone()].roofH;
            for (int f = 0; f < 400; f++) {
                for (Level.Liftable.Wall w : dr.walls()) { // contact du joueur sur chaque arete
                    int wi = w.edge();
                    if (wi >= 0 && wi < sim.edgeFlags.length) {
                        sim.edgeFlags[wi] |= 0b100000000;
                    }
                }
                anims.playerZone = -1;
                anims.playerSpaceTap = true;           // porte manuelle : touche action maintenue
                anims.run();
                if (anims.doorOpenRatio[i] > 0.99f) {
                    break;
                }
            }
            if (anims.doorOpenRatio[i] > 0.99f) {
                opened++;
            } else {
                System.out.printf("  porte %d (zone %d, openBits %d) : ratio %.2f (toit %d -> %d)%n",
                        i, dr.zone(), dr.openBits(), anims.doorOpenRatio[i], roofBefore,
                        sim.zones[dr.zone()].roofH);
            }
        }
        System.out.printf("  portes ouvertes au contact : %d/%d%n", opened, lvl.doors().size());
        return opened == lvl.doors().size();
    }

    /**
     * Le joueur, pose sur chaque objet, le ramasse ; et une fois tout pris, plus aucune porte ne
     * reste verrouillee.
     */
    private static boolean pickups(String letter, Level lvl) {
        Database glf = Data.database();
        if (glf == null) {
            return true;
        }
        LevelSim sim = LevelSim.of(lvl);
        ObjectRuntime pk = new ObjectRuntime(sim, lvl, glf);
        PlayerSim p = new PlayerSim(sim, lvl, Data.sinCos());

        int total = 0;
        int taken = 0;
        int locks0 = pk.run(p, false);
        // Le secteur courant, et non celui du fichier : on ramasse souvent plusieurs objets d'un
        // coup.
        int horsAtteinte = 0;
        for (ObjectRuntime.Thing t : pk.collectables()) {
            Level.Entity o = t.entity;
            if (t.zone < 0) {
                continue;
            }
            // Une entite d'aucun des deux etages est hors d'atteinte. Le niveau n en a une.
            if (o.upperZone() != 0 && o.upperZone() != 0xFF) {
                horsAtteinte++;
                continue;
            }
            // Un objet qui ne donne rien se ramasse quand meme : il porte un message.
            total++;
            // Le joueur sur l'objet, au sol de son secteur.
            p.xOff = o.x() << 16;
            p.zOff = o.z() << 16;
            p.zone = t.zone;
            p.stoodInTop = o.upperZone() != 0;
            LevelSim.Zone z = sim.zones[t.zone];
            p.yOff = p.snapYOff =
                    (o.upperZone() != 0 ? z.upperFloorH : z.floorH) - PlayerSim.PLR_STAND_HEIGHT;
            pk.worryAll();
            pk.run(p, false);
            if (!pk.collected().isEmpty()) {
                taken++;
            }
        }
        // Les interrupteurs verrouillent aussi : on les actionne tous.
        int switched = 0;
        for (ObjectRuntime.Thing t : pk.activatables()) {
            Level.Entity o = t.entity;
            if (t.zone < 0) {
                continue;
            }
            p.xOff = o.x() << 16;
            p.zOff = o.z() << 16;
            p.zone = t.zone;
            p.stoodInTop = o.upperZone() != 0;
            LevelSim.Zone z = sim.zones[t.zone];
            p.yOff = p.snapYOff =
                    (o.upperZone() != 0 ? z.upperFloorH : z.floorH) - PlayerSim.PLR_STAND_HEIGHT;
            pk.worryAll();
            pk.run(p, true);
            if (t.activated) {
                switched++;
            }
        }
        // Les cassables aussi, tant qu'ils sont debout : trois niveaux ont leur sortie derriere un
        // ordinateur, deux derriere un ventilateur. On les casse.
        int casses = 0;
        for (ObjectRuntime.Thing t : pk.destructibles()) {
            Database.ObjectDef def = glf.object(t.entity.def());
            if (t.zone < 0 || def == null) {
                continue;
            }
            t.damageTaken = Math.min(255, def.hitPoints());
            pk.worryAll();
            pk.run(p, false);
            if (!t.standing()) {
                casses++;
            }
        }
        pk.worryAll();
        int locks1 = pk.run(p, false);
        boolean ok = taken == total && locks1 == 0;
        System.out.printf("  ramassage : %d/%d objets pris (%d hors d'atteinte),"
                + " %d interrupteurs, %d casses | verrous 0x%04X -> 0x%04X%s%n",
                taken, total, horsAtteinte, switched, casses, locks0, locks1,
                ok ? "" : "  [!] ECHEC");
        return ok;
    }


    /** L'accroupissement, le jetpack et les degats de chute. */
    private static boolean abilities(Level lvl) {
        Database glf = Data.database();
        LevelSim sim = LevelSim.of(lvl);
        PlayerSim p = new PlayerSim(sim, lvl, Data.sinCos());
        Inventory inv = new Inventory();
        p.inventory = inv;
        inv.consumables[0] = 200;

        // --- accroupi : une pression baisse la taille de 12*1024 a 8*1024, par pas de 1024 ---
        int stand = p.height;
        p.duckTap = true;
        for (int i = 0; i < 8; i++) {
            step(p);
            p.duckTap = false;
        }
        int crouch = p.height;
        p.duckTap = true;
        for (int i = 0; i < 8; i++) {
            step(p);
            p.duckTap = false;
        }
        int backUp = p.height;
        boolean duckOk = stand == PlayerSim.PLR_STAND_HEIGHT
                && (crouch == PlayerSim.PLR_CROUCH_HEIGHT || p.squished)
                && (backUp == PlayerSim.PLR_STAND_HEIGHT || p.squished);

        // --- degats de chute : le jeu compte les images en l'air, et seules celles au-dela de
        // cent font mal ---
        p.ducked = false;
        p.snapYOff = p.yOff = p.snapTYOff - 60 * 1024;  // 60 unites au-dessus du sol
        p.snapYVel = 0;
        p.damageTaken = 0;
        int airFrames = 0;
        for (int i = 0; i < 200 && p.snapYOff < p.snapTYOff; i++) {
            step(p);
            airFrames = Math.max(airFrames, p.fallDamage);
        }
        p.snapYOff = p.yOff = p.snapTYOff;              // pose au sol : c'est la que ca fait mal
        p.snapYVel = 0;
        p.fallDamage = 150;                             // une chute de plus de 100 frames
        p.damageTaken = 0;
        step(p);
        int fallHurt = p.damageTaken;

        // --- jetpack : avec carburant, maintenir le saut fait remonter et consomme ---
        inv.items[1] = 0xFF;                            // le jetpack
        inv.consumables[1] = 100;                       // son carburant
        p.damageTaken = 0;
        p.snapYOff = p.yOff = p.snapTYOff - 40 * 1024;
        p.snapYVel = 0;
        p.jump = true;
        int fuel0 = inv.consumables[1];
        int highest = p.snapYOff;
        for (int i = 0; i < 60; i++) {
            step(p);
            highest = Math.min(highest, p.snapYOff);
        }
        p.jump = false;
        boolean jetOk = inv.consumables[1] < fuel0 && p.jetpackOn;

        boolean ok = duckOk && airFrames > 0 && fallHurt == 50 && jetOk;
        System.out.printf("  capacites : taille %d -> %d -> %d | chute %d frames en l'air, "
                + "%d degats a 150 | jetpack carburant %d -> %d%s%n",
                stand, crouch, backUp, airFrames, fallHurt, fuel0, inv.consumables[1],
                ok ? "" : "  [!] ECHEC");
        return ok;
    }

    /** Une frame de simulation du joueur, sans monstres ni objets. */
    private static void step(PlayerSim p) {
        p.keyboardControl();
        p.fall();
        p.control();
    }

    /**
     * La collision avec les monstres : on ne peut pas avancer dans l'un d'eux, mais on peut s'en
     * eloigner.
     *
     * <p>On compte aussi le decor qui bloque. Il n'y en a presque pas : le jeu lit une mauvaise
     * hauteur pour les objets (voir {@link Collide}).
     */
    private static boolean solids(Level lvl) {
        Database glf = Data.database();
        if (glf == null || lvl.entities() == null) {
            return true;
        }
        LevelSim sim = LevelSim.of(lvl);
        ObjectRuntime objets = new ObjectRuntime(sim, lvl, glf);
        // Une image a vide, qui pose la hauteur de chaque chose.
        objets.worryAll();                             // tout doit etre eveille
        objets.run(new PlayerSim(sim, lvl, Data.sinCos()), false);
        Collide col = new Collide(glf, objets);
        col.setAliens(new Aliens(sim, lvl, glf, Data.sinCos(), new Nav(lvl), new Los(sim, lvl)));

        int decor = 0;
        int decorBlocks = 0;
        for (Level.Entity o : lvl.entities()) {
            if (o.kind() != Level.Kind.OBJECT || o.zone() < 0) {
                continue;
            }
            Database.ObjectDef def = glf.object(o.def());
            if (def == null || def.behaviour() < 2) {
                continue;
            }
            decor++;
            LevelSim.Zone z = sim.zones[o.zone()];
            int newy = (o.upperZone() != 0 ? z.upperFloorH : z.floorH)
                    - PlayerSim.PLR_STAND_HEIGHT;
            if (col.check(o.x() - 40, o.z(), o.x() - 100, o.z(), newy, PlayerSim.PLR_STAND_HEIGHT,
                    o.zone(), o.upperZone() != 0)) {
                decorBlocks++;
            }
        }

        int total = 0;
        int blocked = 0;
        int freed = 0;
        int blockedZ = 0;
        int freedZ = 0;
        java.util.List<Aliens.Alien> all = col.aliens().aliens();
        int[] zones = new int[all.size()];
        for (int i = 0; i < all.size(); i++) {
            zones[i] = all.get(i).zone;
        }
        for (int i = 0; i < all.size(); i++) {
            Aliens.Alien a = all.get(i);
            if (zones[i] < 0 || (a.hitPoints & 0xFF) == 0) {
                continue;
            }
            total++;
            // On isole le monstre teste : un voisin de la meme zone fausserait la mesure.
            for (int j = 0; j < all.size(); j++) {
                all.get(j).zone = j == i ? zones[j] : -1;
            }
            // Le joueur a les pieds a la hauteur du monstre et avance de cent unites jusqu'a
            // quarante de lui : il doit etre arrete.
            int newy = ((short) a.height << 7) - PlayerSim.PLR_STAND_HEIGHT;
            if (col.check(a.x - 40, a.z, a.x - 100, a.z, newy, PlayerSim.PLR_STAND_HEIGHT,
                    a.zone, a.upperZone)) {
                blocked++;
            }
            // ... et en repartant (on s'eloigne), plus rien ne bloque.
            if (!col.check(a.x - 100, a.z, a.x - 40, a.z, newy, PlayerSim.PLR_STAND_HEIGHT,
                    a.zone, a.upperZone)) {
                freed++;
            }
            // Le meme aller-retour sur l'autre axe.
            if (col.check(a.x, a.z - 40, a.x, a.z - 100, newy, PlayerSim.PLR_STAND_HEIGHT,
                    a.zone, a.upperZone)) {
                blockedZ++;
            }
            if (!col.check(a.x, a.z - 100, a.x, a.z - 40, newy, PlayerSim.PLR_STAND_HEIGHT,
                    a.zone, a.upperZone)) {
                freedZ++;
            }
        }
        for (int j = 0; j < all.size(); j++) {
            all.get(j).zone = zones[j];
        }
        boolean ok = blocked == total && freed == total
                && blockedZ == total && freedZ == total;
        System.out.printf("  entites : %d/%d monstres bloquent, %d/%d laissent repartir (Z : %d/%d, %d/%d) | "
                + "decor %d dont %d bloquent%s%n",
                blocked, total, freed, total, blockedZ, total, freedZ, total,
                decor, decorBlocks, ok ? "" : "  [!] ECHEC");
        return ok;
    }

    private static boolean walk(Level lvl, SinCos sinCos, int angle, int frames) {
        LevelSim sim = LevelSim.of(lvl);
        PlayerSim p = new PlayerSim(sim, lvl, sinCos);
        Anims anims = new Anims(sim, lvl);
        anims.run();
        p.look(angle);
        p.forward = true;

        List<Integer> zones = new ArrayList<>();
        zones.add(p.zone);
        int startZone = p.zone;
        int lastX = p.xOff;
        int lastZ = p.zOff;
        int stuckFrames = 0;

        for (int i = 0; i < frames; i++) {
            p.keyboardControl();
            p.fall();
            p.control();
            anims.playerZone = p.zone;
            anims.playerSpaceTap = false;
            anims.run();
            p.floorSpd = anims.playerFloorSpd;

            if (zones.get(zones.size() - 1) != p.zone) {
                zones.add(p.zone);
            }
            if (sim.zones[p.zone] == null) {
                System.out.printf("  angle %4d : ZONE INVALIDE %d%n", angle, p.zone);
                return false;
            }
            if (Math.abs(p.xOff - lastX) < 4096 && Math.abs(p.zOff - lastZ) < 4096) {
                stuckFrames++;
            } else {
                stuckFrames = 0;
            }
            lastX = p.xOff;
            lastZ = p.zOff;
        }

        // Le joueur doit reposer sur le sol, ou etre en train d'y tomber.
        LevelSim.Zone zf = sim.zones[p.zone];
        int floorH = p.stoodInTop ? zf.upperFloorH : zf.floorH;
        int roofH = p.stoodInTop ? zf.upperRoofH : zf.roofH;
        int expected = floorH - p.height;              // la taille varie : accroupi / ecrase
        // Un secteur dont le plafond touche le sol : le joueur y est coince, comme dans le jeu.
        boolean squashed = roofH + 10 * 256 >= expected;
        boolean grounded = squashed || p.snapYOff <= expected + 8192;   // tolerance 1 m (chute)

        System.out.printf("  angle %4d : zones %s | pos (%d,%d) | y=%d (sol %d) | %s%s%n",
                angle, zones, p.xOff >> 16, p.zOff >> 16, p.snapYOff, expected,
                stuckFrames > 0 ? "arret contre un mur" : "en mouvement",
                squashed ? " [zone ecrasee : plafond = sol dans les donnees]"
                        : (grounded ? "" : " [!] AU-DESSUS DU SOL"));
        return grounded;
    }
}
