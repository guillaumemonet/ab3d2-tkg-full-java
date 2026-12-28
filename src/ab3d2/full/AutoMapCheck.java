package ab3d2.full;

import ab3d2.full.level.Level;
import ab3d2.full.render.AutoMap;
import ab3d2.full.render.Heights;
import ab3d2.full.render.Lights;
import ab3d2.full.render.Scene;
import ab3d2.full.render.ScenePainter;
import ab3d2.full.render.Screen;
import ab3d2.full.render.SeenWalls;
import ab3d2.full.render.View;
import ab3d2.full.render.VisibleEdges;
import ab3d2.full.render.Water;
import ab3d2.full.render.ZoneOrder;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Verifie la CARTE : les murs qu'elle retient, puis les pixels de ses traits.
 *
 * <p>Chaque niveau se parcourt d'une traite, pose apres pose, avec une seule memoire des murs :
 * on peint la scene entiere, et l'on compare ce qui a CHANGE dans la memoire. Puis on manipule la
 * carte — defilement, zoom, recentrage, translucidite — et l'on compare les reglages et
 * l'empreinte de l'image.
 *
 * <p>Les traits se tirent sur un fond d'essai et non sur la scene : le translucide depend de ce
 * qu'il couvre, et une faute du decor ne doit pas passer pour une faute de la carte.
 */
public final class AutoMapCheck {

    private AutoMapCheck() {
    }

    private static int ecarts;

    public static void main(String[] args) throws IOException {
        Path ref = Path.of(System.getProperty("ab3d2.automap", ""));
        System.out.println("oracle : " + ref);
        System.out.println();
        if (!Files.isRegularFile(ref)) {
            System.out.println("oracle absent : releves/automap.json");
            System.exit(1);
        }
        JsonArray cas;
        try (Reader r = Files.newBufferedReader(ref)) {
            cas = JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray("cases");
        }

        Level lvl = null;
        char courant = 0;
        Lights lights = null;
        SeenWalls seen = null;
        AutoMap map = null;
        List<String> avant = null;
        View view = new View(Data.sinCos());
        VisibleEdges edges = new VisibleEdges(Data.sinCos());
        ZoneOrder order = new ZoneOrder();
        Scene scene = new Scene();
        Screen screen = new Screen();
        int retenus = 0;
        int traces = 0;
        long pixels = 0;

        for (int i = 0; i < cas.size(); i++) {
            JsonObject c = cas.get(i).getAsJsonObject();
            char lettre = c.get("level").getAsString().charAt(0);
            if (lettre != courant) {
                courant = lettre;
                lvl = Data.level(lettre);
                lights = new Lights(lvl, Data.sinCos());
                seen = new SeenWalls(lvl);
                map = new AutoMap();
                avant = etat(seen);
            }
            JsonArray p = c.getAsJsonArray("pose");
            int zone = p.get(0).getAsInt();
            int x = p.get(1).getAsInt();
            int z = p.get(2).getAsInt();
            int eye = p.get(3).getAsInt();
            int angle = p.get(4).getAsInt();
            Level.Zone from = lvl.zones().get(zone);
            String quoi = lettre + " secteur " + zone + " pose " + i;

            lights.tick();
            lights.frame(from);
            view.screen(p.get(6).getAsInt() != 0);
            view.update(lvl, x, z, angle, p.get(5).getAsInt());
            edges.update(lvl, Data.edgePvs(lettre), zone, x, z, angle, 0);
            edges.span(view);
            order.reset();
            order.update(lvl, from, x, z);
            ScenePainter painter = new ScenePainter(screen, view, lights, Data.walls(lettre),
                    Data.floors(lettre), Data.shades(), Data.water(), new Water(), Data.sinCos(),
                    null, Data.iterations(), Data.database());
            painter.forceSimpleWalls = p.get(7).getAsInt() != 0;
            painter.seen(seen);
            painter.eye(x, z, eye, angle, Data.sinCos());
            scene.draw(lvl, Heights.of(lvl), from, order, edges, lights, view, eye, painter);

            List<String> apres = etat(seen);
            List<String> attendu = new ArrayList<>(avant);
            for (var m : c.getAsJsonArray("marks")) {
                JsonArray a = m.getAsJsonArray();
                attendu.set(a.get(0).getAsInt(), (a.get(1).getAsInt() != 0 ? "DOOR " : "WALL ")
                        + a.get(2).getAsInt() + "-" + a.get(3).getAsInt());
                retenus++;
            }
            for (int k = 0; k < apres.size(); k++) {
                if (!apres.get(k).equals(attendu.get(k))) {
                    note(quoi + " : secteur " + k / SeenWalls.SLOTS + " emplacement "
                            + k % SeenWalls.SLOTS + " = " + apres.get(k) + ", l'oracle dit "
                            + attendu.get(k));
                }
            }
            avant = apres;

            for (var d : c.getAsJsonArray("draws")) {
                JsonArray a = d.getAsJsonArray();
                for (int n = a.get(2).getAsInt(); n > 0; n--) {
                    map.scroll(a.get(0).getAsInt(), a.get(1).getAsInt());
                }
                if (a.get(3).getAsInt() != 0) {
                    map.centre();
                }
                if (a.get(4).getAsInt() < 0) {
                    map.zoomIn();
                } else if (a.get(4).getAsInt() > 0) {
                    map.zoomOut();
                }
                if (a.get(5).getAsInt() != 0) {
                    map.toggleTransparent();
                }
                if (map.zoom() != a.get(6).getAsInt() || map.offsetX() != a.get(7).getAsInt()
                        || map.offsetZ() != a.get(8).getAsInt()) {
                    note(quoi + " : zoom " + map.zoom() + " decalage " + map.offsetX() + ","
                            + map.offsetZ() + ", l'oracle dit " + a);
                }
                fond(screen);
                map.draw(seen, view, Data.shades(), screen);
                CRC32 crc = new CRC32();
                crc.update(screen.pixels(), 0, Screen.WIDTH * Screen.FULL_HEIGHT);
                if (crc.getValue() != a.get(10).getAsLong()) {
                    note(quoi + " : l'image differe, zoom " + map.zoom() + " decalage "
                            + map.offsetX() + "," + map.offsetZ()
                            + (map.transparent() ? " translucide" : " plein"));
                }
                traces++;
                pixels += a.get(9).getAsInt();
            }
        }

        System.out.printf("%n%d poses, %d murs retenus, %d cartes, %d pixels, %d ecart(s) -> %s%n",
                cas.size(), retenus, traces, pixels, ecarts, ecarts == 0 ? "PASS" : "FAIL");
        if (ecarts != 0) {
            System.exit(1);
        }
    }

    /** Un fond ou tous les rangs de palette passent, le meme que celui de l'oracle. */
    private static void fond(Screen screen) {
        for (int i = 0; i < Screen.WIDTH * Screen.FULL_HEIGHT; i++) {
            screen.pixels()[i] = (byte) (i * 7 + i / Screen.WIDTH * 13);
        }
    }

    /** La memoire des murs, emplacement par emplacement. */
    private static List<String> etat(SeenWalls seen) {
        List<String> tout = new ArrayList<>(seen.size());
        for (int at = 0; at < seen.size(); at++) {
            tout.add(seen.kind(at) == SeenWalls.Kind.UNSEEN ? "UNSEEN"
                    : seen.kind(at) + " " + seen.leftPoint(at) + "-" + seen.rightPoint(at));
        }
        return tout;
    }

    private static void note(String quoi) {
        if (ecarts++ < 20) {
            System.out.println("    " + quoi);
        }
    }
}
