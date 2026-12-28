package ab3d2.full.sim;

import ab3d2.full.Data;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;
import ab3d2.full.render.Appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Verifie ce qu'un monstre donne a voir a chaque pas de ses animations : l'image, la taille, les
 * drapeaux de dessin, l'action en attente, et l'auxiliaire accroche a l'image.
 *
 * <p>Dans le jeu, l'auxiliaire est une entite a part, qui recopie le secteur, la hauteur et l'etage
 * de son porteur. Ici il les emprunte au monstre : ce sont donc les valeurs du monstre que l'on
 * compare a cette copie.
 *
 * <pre>gradle -p full alienAnimCheck</pre>
 */
public final class AlienAnimCheck {

    /** L'orientation du regard dans le releve. */
    private static final int REGARD = 1024;

    /** Le secteur du monstre. */
    private static final int SECTEUR = 7;

    /** Sa hauteur. */
    private static final int HAUTEUR = 1234;

    /** L'action en attente avant chaque appel. */
    private static final int ACTION = 0x33;

    /** Le pas laisse dans l'auxiliaire avant chaque appel : il doit etre efface. */
    private static final int TRACE_PAS = 7;
    private static final int TRACE_X = 999;
    private static final int TRACE_Y = -999;

    private AlienAnimCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.alienanim", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=alienanim");
            System.exit(1);
        }

        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }
        JsonArray cas = root.getAsJsonArray("cases");

        Level lvl = Data.level('A');
        Database glf = Data.database();
        if (lvl == null || glf == null) {
            System.err.println("niveau ou base GLF introuvable");
            System.exit(1);
            return;
        }
        LevelSim sim = LevelSim.of(lvl);
        Aliens al = new Aliens(sim, lvl, glf, Data.sinCos(), new Nav(lvl), new Los(sim, lvl));
        PlayerSim joueur = new PlayerSim(sim, lvl, Data.sinCos());
        joueur.angPos = REGARD;
        Aliens.Alien a = al.aliens().isEmpty() ? null : al.aliens().get(0);
        if (a == null) {
            System.err.println("le niveau A ne porte aucun monstre");
            System.exit(1);
            return;
        }

        int ecarts = 0;
        int modeles = 0;
        int eclaires = 0;
        int simples = 0;
        int retournes = 0;
        int auxiliaires = 0;
        int forcees = 0;
        int horsAnim = 0;
        for (int i = 0; i < cas.size(); i++) {
            JsonObject c = cas.get(i).getAsJsonObject();
            int type = c.get("type").getAsInt();
            int quelAux = c.get("auxObj").getAsInt();
            int force = c.get("forced").getAsInt();
            // Au-dela de sa derniere image, l'animation deborde sur la suivante. Le jeu n'y va
            // jamais, et l'on s'arrete la.
            if (c.get("used").getAsInt() > c.get("last").getAsInt()) {
                horsAnim++;
                continue;
            }

            // L'etat de depart du releve.
            a.type = type;
            a.timer2 = c.get("frame").getAsInt();
            a.angle = c.get("angle").getAsInt();
            a.zone = SECTEUR;
            a.height = HAUTEUR;
            a.upperZone = true;
            a.wsView = c.get("view").getAsInt();
            a.wsSpecial = force < 0 ? 0xFF : force;
            a.wsAction = ACTION;
            a.wsFinished = true;
            // L'auxiliaire doit se liberer a chaque image : on y laisse une trace, pour voir si
            // elle s'efface.
            a.auxFrame = TRACE_PAS;
            a.auxX = TRACE_X;
            a.auxY = TRACE_Y;
            joueur.angPos = REGARD;

            al.animateForCheck(a, joueur, quelAux);

            String quoi = String.format("monstre %d, vue %d, image %d (aux %d)",
                    type, c.get("view").getAsInt(), c.get("frame").getAsInt(), quelAux);

            // Le type de dessin, qui vient de la definition.
            int vecObj = al.vecObj();
            ecarts += compare(ecarts, quoi, "type de dessin", vecObj, c.get("vecObj").getAsInt());

            // L'animation a-t-elle consomme ce qu'elle attendait ?
            ecarts += compare(ecarts, quoi, "action relevee", al.doAction(),
                    c.get("doAction").getAsInt());
            ecarts += compare(ecarts, quoi, "fin de boucle relevee", al.finishedAnim() ? 1 : 0,
                    c.get("finished").getAsInt() != 0 ? 1 : 0);
            ecarts += compare(ecarts, quoi, "action remise a zero", a.wsAction,
                    c.get("wsAction").getAsInt());
            ecarts += compare(ecarts, quoi, "image forcee relachee", a.wsSpecial & 0xFF,
                    c.get("wsSpecial").getAsInt());
            ecarts += compare(ecarts, quoi, "fin de boucle remise a zero", a.wsFinished ? 1 : 0,
                    c.get("wsFinished").getAsInt());
            ecarts += compare(ecarts, quoi, "increment d'angle", al.animFacing() & 0xFFFF,
                    c.get("animFacing").getAsInt());

            // Ce qui se dessine.
            Appearance vu = Appearance.ofAlien(a.sheet, a.frame, a.flip, a.drawWord2, vecObj);
            ecarts += compare(ecarts, quoi, "feuille", vu.sheet(), c.get("sheet").getAsInt());
            ecarts += compare(ecarts, quoi, "image", vu.frame(), c.get("image").getAsInt());
            ecarts += compare(ecarts, quoi, "drapeaux", vu.flags(), c.get("flags").getAsInt());
            ecarts += compare(ecarts, quoi, "demi-largeur", vu.halfWidth(),
                    c.get("halfWidth").getAsInt());
            ecarts += compare(ecarts, quoi, "demi-hauteur", vu.halfDepth(),
                    c.get("halfDepth").getAsInt());

            if (vu.vector()) {
                modeles++;
            } else if ((vu.flags() & 127) != 0) {
                eclaires++;
            } else {
                simples++;
            }
            if ((vu.flags() & Appearance.FLIPPED) != 0) {
                retournes++;
            }
            if (force >= 0) {
                forcees++;
            }

            // L'auxiliaire, s'il y en a un.
            boolean oracleEnAUn = c.get("auxZone").getAsInt() != -1;
            boolean mienEnAUn = a.auxFrame >= 0;
            if (oracleEnAUn != mienEnAUn) {
                ecarts += note(ecarts, "%s : auxiliaire %s, l'oracle dit %s", quoi,
                        mienEnAUn ? "present" : "absent", oracleEnAUn ? "present" : "absent");
                continue;
            }
            if (!oracleEnAUn) {
                continue;
            }
            auxiliaires++;
            ecarts += compare(ecarts, quoi, "pas de l'auxiliaire", a.auxFrame,
                    c.get("auxStep").getAsInt());
            ecarts += compare(ecarts, quoi, "decalage X de l'auxiliaire", a.auxX,
                    c.get("auxOffX").getAsInt());
            ecarts += compare(ecarts, quoi, "decalage Y de l'auxiliaire", a.auxY,
                    c.get("auxOffY").getAsInt());
            // Ce que l'auxiliaire tient de son porteur.
            ecarts += compare(ecarts, quoi, "secteur recopie", a.zone,
                    c.get("auxZone").getAsInt());
            ecarts += compare(ecarts, quoi, "secteur d'entite recopie", a.zone,
                    c.get("auxEntZone").getAsInt());
            ecarts += compare(ecarts, quoi, "hauteur recopiee", a.height,
                    c.get("auxHeight").getAsInt());
            ecarts += compare(ecarts, quoi, "etage recopie", a.upperZone ? 0xFF : 0,
                    c.get("auxUpper").getAsInt());

            Database.ObjectDef def = glf.object(quelAux);
            if (def == null || a.auxFrame >= def.idleAnim().size()) {
                ecarts += note(ecarts, "%s : definition %d sans pas %d", quoi, quelAux,
                        a.auxFrame);
                continue;
            }
            Appearance vuAux = Appearance.of(def.idleAnim().get(a.auxFrame), def.gfxType());
            ecarts += compare(ecarts, quoi, "feuille de l'auxiliaire", vuAux.sheet(),
                    c.get("auxSheet").getAsInt());
            ecarts += compare(ecarts, quoi, "image de l'auxiliaire", vuAux.frame() & 0xFF,
                    c.get("auxImage").getAsInt());
            ecarts += compare(ecarts, quoi, "drapeaux de l'auxiliaire", vuAux.flags(),
                    c.get("auxFlags").getAsInt());
            ecarts += compare(ecarts, quoi, "demi-largeur de l'auxiliaire", vuAux.halfWidth(),
                    c.get("auxHalfWidth").getAsInt());
            ecarts += compare(ecarts, quoi, "demi-hauteur de l'auxiliaire", vuAux.halfDepth(),
                    c.get("auxHalfDepth").getAsInt());
        }

        System.out.printf("%n%d appels (%d hors animation) : %d eclaires, %d simples,"
                + " %d modeles, %d retournes, %d images forcees, %d auxiliaires,"
                + " %d ecart(s) -> %s%n",
                cas.size(), horsAnim, eclaires, simples, modeles, retournes, forcees,
                auxiliaires, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int compare(int dejaVus, String quoi, String champ, int mien, int oracle) {
        if (mien == oracle) {
            return 0;
        }
        return note(dejaVus, "%s : %s = %d, l'oracle dit %d", quoi, champ, mien, oracle);
    }

    private static int note(int dejaVus, String format, Object... args) {
        if (dejaVus < 20) {
            System.out.printf("    " + format + "%n", args);
        }
        return 1;
    }
}
