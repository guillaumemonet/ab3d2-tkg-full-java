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
import java.util.List;

/**
 * Verifie la vie des choses posees dans le niveau, image apres image, sur six niveaux et quatre
 * series : tout ce qui change d'une chose, l'inventaire et les serrures.
 *
 * <p>Les cassables y recoivent des degats choisis de part et d'autre de leur seuil, qui les
 * cassent, les font revivre et les recassent : c'est la seule facon d'eprouver leurs deux
 * animations.
 */
public final class ObjectLifeCheck {

    private static int compte;

    private ObjectLifeCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.objectlife", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent — le produire avec :");
            System.out.println("    gradle -p ../rebirth extract -Pwhat=objectlife");
            System.exit(1);
        }
        JsonObject root;
        try (Reader r = Files.newBufferedReader(ref)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }

        int ecarts = 0;
        int etats = 0;
        for (var el : root.getAsJsonArray("levels")) {
            JsonObject n = el.getAsJsonObject();
            String nom = n.get("level").getAsString();
            for (String quelle : new String[] {"idle", "contact", "full", "pvs"}) {
                JsonObject serie = n.getAsJsonObject(quelle);
                etats += serie.getAsJsonArray("frames").size()
                        * serie.getAsJsonArray("entities").size();
                ecarts += serie(nom + "/" + quelle, nom.charAt(0), serie);
            }
        }
        System.out.printf("%n%d etats d'objet sur six niveaux et quatre series, %d ecart(s)"
                + " -> %s%n", etats, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    private static int serie(String nom, char lettre, JsonObject n) {
        Level data = Data.level(lettre);
        Database glf = Data.database();
        LevelSim lvl = LevelSim.of(data);
        ObjectRuntime objets = new ObjectRuntime(lvl, data, glf);
        // Une partie neuve pour les deux premieres series, un inventaire plein pour la troisieme.
        objets.inventory.defaultGame(glf);
        JsonObject depart = n.getAsJsonObject("startInventory");
        var consommables = depart.getAsJsonArray("consumables");
        for (int i = 0; i < consommables.size(); i++) {
            objets.inventory.consumables[i] = consommables.get(i).getAsInt();
        }
        var objetsTenus = depart.getAsJsonArray("items");
        for (int i = 0; i < objetsTenus.size(); i++) {
            objets.inventory.items[i] = objetsTenus.get(i).getAsInt();
        }

        // Le releve pose le joueur a chaque image : hors de toute zone dans la premiere serie, sur
        // une chose a tour de role dans la seconde.
        PlayerSim joueur = new PlayerSim(lvl, data, Data.sinCos());

        boolean parLaVue = n.get("byVisibility").getAsBoolean();
        JsonArray entites = n.getAsJsonArray("entities");
        List<ObjectRuntime.Thing> miennes = objets.things();
        int ecarts = 0;
        if (miennes.size() != entites.size()) {
            System.out.printf("    %s : %d choses, l'oracle en compte %d%n",
                    nom, miennes.size(), entites.size());
            return 1;
        }
        for (int i = 0; i < entites.size(); i++) {
            JsonObject e = entites.get(i).getAsJsonObject();
            ObjectRuntime.Thing t = miennes.get(i);
            ecarts += eq(nom + ", chose " + i + " : rang", t.rank, e.get("rank").getAsInt());
            ecarts += eq(nom + ", chose " + i + " : definition", t.entity.def(),
                    e.get("def").getAsInt());
            JsonObject d = e.getAsJsonObject("start");
            ecarts += eq(nom + ", chose " + i + " au depart : secteur", t.zone,
                    d.get("zone").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : pas", t.animStep,
                    d.get("timer1").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : angle", t.angle & 0xFFFF,
                    d.get("angle").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : hauteur", t.height & 0xFFFF,
                    d.get("height").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : vie", t.hitPoints,
                    d.get("hp").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : degats", t.damageTaken,
                    d.get("damage").getAsInt());
            ecarts += eq(nom + ", chose " + i + " au depart : enclenche",
                    t.activated ? 0xFF : 0, d.get("whichAnim").getAsInt());
        }

        // Les degats que le releve inflige, ranges par image.
        JsonArray poses = n.getAsJsonArray("damage");
        JsonArray images = n.getAsJsonArray("frames");
        int p = 0;
        for (int f = 0; f < images.size(); f++) {
            while (p < poses.size() && poses.get(p).getAsJsonObject().get("frame").getAsInt() == f) {
                JsonObject un = poses.get(p).getAsJsonObject();
                int rang = un.get("rank").getAsInt();
                for (ObjectRuntime.Thing t : miennes) {
                    if (t.rank == rang) {
                        t.damageTaken = un.get("value").getAsInt();
                        break;
                    }
                }
                p++;
            }
            JsonObject img = images.get(f).getAsJsonObject();
            JsonObject j = img.getAsJsonObject("player");
            joueur.zone = j.get("zone").getAsInt();
            joueur.stoodInTop = j.get("upper").getAsInt() != 0;
            joueur.xOff = j.get("x").getAsInt();
            joueur.zOff = j.get("z").getAsInt();
            joueur.yOff = j.get("y").getAsInt();
            joueur.height = j.get("height").getAsInt();
            // Les trois premieres series eveillent tout a chaque image ; la quatrieme laisse la
            // vue du joueur en decider.
            if (!parLaVue) {
                objets.worryAll();
            }
            int verrous = objets.run(joueur, j.get("action").getAsBoolean());
            if (parLaVue) {
                objets.markVisible(j.get("lookZone").getAsInt());
            }

            ecarts += eq(nom + ", image " + f + " : verrous", verrous,
                    img.get("locks").getAsInt());
            ecarts += inventaire(nom, f, objets.inventory, img.getAsJsonObject("inventory"));
            JsonArray etats = img.getAsJsonArray("objects");
            for (int i = 0; i < miennes.size(); i++) {
                ecarts += uneChose(nom, f, i, miennes.get(i), glf,
                        etats.get(i).getAsJsonObject());
            }
        }
        return ecarts;
    }

    /** L'inventaire du joueur : c'est lui qui dit si un ramassage a reussi. */
    private static int inventaire(String nom, int f, Inventory mien, JsonObject o) {
        int ecarts = 0;
        var cons = o.getAsJsonArray("consumables");
        for (int i = 0; i < cons.size(); i++) {
            ecarts += eq(nom + ", image " + f + " : consommable " + i,
                    mien.consumables[i], cons.get(i).getAsInt());
        }
        var objs = o.getAsJsonArray("items");
        for (int i = 0; i < objs.size(); i++) {
            ecarts += eq(nom + ", image " + f + " : objet " + i,
                    mien.items[i], objs.get(i).getAsInt());
        }
        return ecarts;
    }

    /** Tout l'etat d'une chose, valeur par valeur. */
    private static int uneChose(String nom, int f, int i, ObjectRuntime.Thing t, Database glf,
            JsonObject o) {
        String quoi = nom + ", image " + f + ", chose " + i + " : ";
        int ecarts = 0;
        ecarts += eq(quoi + "secteur", t.zone, o.get("zone").getAsInt());
        ecarts += eq(quoi + "vie", t.hitPoints, o.get("hp").getAsInt());
        ecarts += eq(quoi + "degats", t.damageTaken, o.get("damage").getAsInt());
        ecarts += eq(quoi + "pas suivant", t.animStep, o.get("timer1").getAsInt());
        ecarts += eq(quoi + "compteur d'activation", t.activeTimer & 0xFFFF,
                o.get("timer2").getAsInt());
        ecarts += eq(quoi + "enclenche", t.activated ? 0xFF : 0, o.get("whichAnim").getAsInt());
        ecarts += eq(quoi + "hauteur", t.height & 0xFFFF, o.get("height").getAsInt());
        ecarts += eq(quoi + "angle", t.angle & 0xFFFF, o.get("angle").getAsInt());
        ecarts += eq(quoi + "eveil", t.awake ? 127 : 0, o.get("worry").getAsInt());

        // Une chose que personne n'a encore regardee n'a jamais ete animee : le releve lui donne
        // une apparence nulle.
        if (!t.drawn) {
            ecarts += eq(quoi + "demi-tailles", 0, o.get("size").getAsInt());
            ecarts += eq(quoi + "champs de dessin", 0, o.get("gfx").getAsInt());
            return ecarts;
        }
        Database.ObjectDef def = glf.object(t.entity.def());
        List<Database.AnimStep> script = t.shownActive ? def.activeAnim() : def.idleAnim();
        Database.AnimStep pas = script.get(Math.floorMod(t.shownStep, script.size()));
        Appearance vu = Appearance.of(pas, def.gfxType());
        int taille = ((vu.halfWidth() & 0xFF) << 8) | (vu.halfDepth() & 0xFF);
        ecarts += eq(quoi + "demi-tailles", taille, o.get("size").getAsInt());
        int gfx = ((vu.sheet() & 0xFFFF) << 16) | (vu.frame() & 0xFF);
        ecarts += eq(quoi + "champs de dessin", gfx, o.get("gfx").getAsInt());
        return ecarts;
    }

    private static int eq(String quoi, int mien, int oracle) {
        if (mien == oracle) {
            return 0;
        }
        if (compte < 20) {
            System.out.printf("    %s = %d, l'oracle dit %d%n", quoi, mien, oracle);
        }
        compte++;
        return 1;
    }
}
