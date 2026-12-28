package ab3d2.full;

import ab3d2.full.level.Level;
import ab3d2.full.render.BrightRings;
import ab3d2.full.render.Lights;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Verifie les anneaux de lumiere : l'eclairage autour d'un point, direction par direction, pour
 * plusieurs positions dans plusieurs secteurs de chaque niveau.
 *
 * <p>L'eclairage du niveau est d'abord avance comme il l'etait pour le releve : clignotements, puis
 * lumieres mobiles.
 */
public final class BrightRingsCheck {

    /** Les soixante-quatre valeurs des anneaux. */
    private static final int ANNEAUX = 64;

    /** Le jeu ne sait pas designer une arete au-dela de ce rang. */
    private static final int ARETES = 2048;

    private BrightRingsCheck() {
    }

    private static int ecarts;

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.brightrings", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=brightrings");
            System.exit(1);
        }

        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }
        JsonArray cas = root.getAsJsonArray("cases");

        int poses = 0;
        long octets = 0;
        int horsTable = 0;
        int vides = 0;
        int repris = 0;
        char courant = 0;
        int avant = 0;

        for (int i = 0; i < cas.size(); i++) {
            JsonObject c = cas.get(i).getAsJsonObject();
            char lettre = c.get("level").getAsString().charAt(0);
            if (lettre != courant) {
                if (courant != 0) {
                    ligne(courant, ecarts - avant);
                }
                courant = lettre;
                avant = ecarts;
            }
            Level lvl = Data.level(lettre);
            int zone = c.get("zone").getAsInt();

            Lights lights = new Lights(lvl, Data.sinCos());
            for (int n = 0; n < c.get("frames").getAsInt(); n++) {
                lights.tick();
            }
            lights.frame(lvl.zones().get(zone));
            for (var e : c.getAsJsonArray("lights")) {
                JsonObject o = e.getAsJsonObject();
                int angle = o.get("angle").getAsInt();
                if (angle < 0) {
                    lights.brighten(o.get("bright").getAsInt(), o.get("x").getAsInt(),
                            o.get("z").getAsInt(), o.get("zone").getAsInt(),
                            o.get("y").getAsInt());
                } else {
                    lights.brightenAngle(o.get("bright").getAsInt(), o.get("x").getAsInt(),
                            o.get("z").getAsInt(), o.get("zone").getAsInt(), angle,
                            o.get("y").getAsInt());
                }
            }
            if (lights.offTable() > 0) {
                horsTable++;
                continue;                              // voir Lights.offTable
            }

            if (horsDesTables(lvl, zone)) {
                horsTable++;
                continue;
            }

            for (var e : c.getAsJsonArray("placed")) {
                JsonObject o = e.getAsJsonObject();
                int x = o.get("x").getAsInt();
                int z = o.get("z").getAsInt();
                boolean haut = o.get("upper").getAsBoolean();
                // Des anneaux neufs a chaque pose : le releve repart lui aussi d'un angle nul.
                BrightRings rings = new BrightRings(lvl, lights, Data.sinCos());
                rings.calc(zone, haut, x, z);
                vides += rings.emptyRings();
                repris += rings.stale();
                poses++;

                JsonArray attendu = o.getAsJsonArray("rings");
                octets += ANNEAUX;
                for (int k = 0; k < ANNEAUX; k++) {
                    int moi = rings.bright(k / BrightRings.RING, k % BrightRings.RING);
                    if (moi != attendu.get(k).getAsInt()) {
                        ecarts += note("%c secteur %d, (%d, %d)%s : anneau %d rang %d = %d,"
                                + " l'oracle dit %d", lettre, zone, x, z, haut ? " haut" : "",
                                k / BrightRings.RING, k % BrightRings.RING, moi,
                                attendu.get(k).getAsInt());
                        break;
                    }
                }
            }
        }
        if (courant != 0) {
            ligne(courant, ecarts - avant);
        }

        System.out.printf("%n%d cas, %d poses, %d octets, %d hors table, %d anneau(x) vide(s),"
                + " %d angle(s) repris, %d ecart(s) -> %s%n", cas.size(), poses, octets,
                horsTable, vides, repris, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    /**
     * Vrai si l'eclairage de ce secteur sort des tables du jeu, qui lirait alors n'importe quoi. Le
     * parcours est refait ici expres : la decision d'ecarter un cas ne doit rien devoir au code
     * verifie.
     */
    private static boolean horsDesTables(Level lvl, int zone) {
        if (horsDuSecteur(lvl, zone)) {
            return true;
        }
        for (int e : lvl.zones().get(zone).outline()) {
            if (e >= ARETES || e >= lvl.edges().size()) {
                return true;
            }
            int join = lvl.edges().get(e).joinZone();
            if (join >= 0 && (join >= lvl.zones().size() || horsDuSecteur(lvl, join))) {
                return true;
            }
        }
        return false;
    }

    /** Vrai si la liste de points de bord d'un secteur sort des tables. */
    private static boolean horsDuSecteur(Level lvl, int zone) {
        int bo = zone * Lights.POINTS;
        int bp = zone * Lights.POINTS * Lights.SLOTS;
        int fin = lvl.zones().size() * Lights.POINTS;
        while (true) {
            if (bo >= fin) {
                return true;
            }
            int p = pointDeBord(lvl, bo++);
            if (p < 0) {
                return false;
            }
            if (p >= lvl.points().size()
                    || bp + 1 >= lvl.zones().size() * Lights.POINTS * Lights.SLOTS) {
                return true;
            }
            bp += Lights.SLOTS;
        }
    }

    /** Le numero du point de bord a ce rang, tous secteurs a la suite. */
    private static int pointDeBord(Level lvl, int at) {
        var pts = lvl.zones().get(at / Lights.POINTS).borderPoints();
        int k = at % Lights.POINTS;
        return k < pts.size() ? pts.get(k) : 0;
    }

    private static int note(String format, Object... args) {
        if (ecarts < 10) {
            System.out.printf("    " + format + "%n", args);
        }
        return 1;
    }

    private static void ligne(char lettre, int combien) {
        System.out.printf("  %c : %s%n", lettre, combien == 0 ? "conforme" : combien + " ECART(S)");
    }
}
