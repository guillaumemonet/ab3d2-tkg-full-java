package ab3d2.full.view;

import ab3d2.full.SinCos;
import ab3d2.full.defs.Database;
import ab3d2.full.level.Level;
import ab3d2.full.sim.Aliens;
import ab3d2.full.sim.ObjectRuntime;
import ab3d2.full.sim.Shots;
import ab3d2.full.sim.World;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import fr.eloane.kit.display.Frame;
import fr.eloane.kit.display.Game;
import fr.eloane.kit.display.Geometry;
import fr.eloane.kit.display.Pad;
import fr.eloane.kit.display.desktop.KitWindow;

import static org.lwjgl.glfw.GLFW.*;

/**
 * De quoi JOUER la simulation, vue de dessus.
 *
 * <p>Ce n'est pas le rendu du jeu — celui-la reste a porter — mais c'est ce qui manquait pour
 * essayer la simulation autrement qu'en lisant des chiffres : on conduit le joueur au clavier,
 * les portes s'ouvrent, les monstres viennent, les balles volent, et tout se voit.
 *
 * <p>La vue est dessinee dans une image, que montre la fenetre du kit (amiga-port-kit).
 *
 * <p>La boucle bat a <b>cinquante fois par seconde</b> parce que tous les compteurs du jeu sont
 * en images de balayage : une porte met tant d'images a s'ouvrir, un monstre tant d'images a
 * reagir. Accelerer la boucle accelererait le jeu.
 *
 * <p>Le plan est celui du jeu, sans conversion : X vers la droite, Z vers le haut. Les hauteurs
 * ne se voient pas ici, de sorte qu'un secteur a deux etages se montre a plat — c'est la limite
 * de cette vue, pas de la simulation.
 */
public final class Play {

    private Play() {
    }

    public static void main(String[] args) {
        char letter = System.getProperty("ab3d2.level", args.length > 0 ? args[0] : "a")
                .toLowerCase().charAt(0);
        World world = World.of(letter);

        KitWindow frame = KitWindow.open("Alien Breed 3D II — niveau "
                + Character.toUpperCase(letter), "ab3d2-tkg", Geometry.of(LARGEUR, HAUTEUR));
        Map map = new Map(world);
        frame.onKey((key, scancode, pressed, mods) -> map.touche(key, pressed));
        // Un pas cinquante fois par seconde, que le kit cale sur l'ecran : le rythme du
        // balayage PAL.
        frame.run(map);
        System.exit(0);
    }

    private static final int LARGEUR = 1100;
    private static final int HAUTEUR = 760;

    /** La vue, et le clavier qui va avec. */
    private static final class Map implements Game {

        private static final int TOUR = 8192;

        private final BufferedImage image = new BufferedImage(LARGEUR, HAUTEUR,
                BufferedImage.TYPE_INT_RGB);
        private final int[] raster = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        private boolean neuve = true;

        private final World world;
        private final boolean[] keys = new boolean[GLFW_KEY_LAST + 1];
        private final Deque<String> journal = new ArrayDeque<>();
        private final World.Input input = new World.Input();

        private double echelle = 0.22;
        private boolean suitLeJoueur = true;
        private int images;
        private long dernierTop = System.nanoTime();
        private double parSeconde;

        Map(World world) {
            this.world = world;
            dire("niveau " + Character.toUpperCase(world.level.letter())
                    + " : " + world.level.zones().size() + " secteurs, "
                    + world.aliens.aliens().size() + " emplacements de monstres, "
                    + world.level.doors().size() + " portes");
            dire("fleches ou ZQSD pour aller, A/E pour tourner, ESPACE pour tirer,"
                    + " F pour actionner");
        }

        /** Une touche, par sa PLACE (codes GLFW, clavier QWERTY) : ZQSD et WASD sont liees. */
        void touche(int code, boolean enfoncee) {
            if (code >= 0 && code < keys.length) {
                keys[code] = enfoncee;
            }
            if (!enfoncee) {
                return;
            }
            if (code == GLFW_KEY_KP_ADD || code == GLFW_KEY_EQUAL) {
                echelle = Math.min(1.6, echelle * 1.25);
            } else if (code == GLFW_KEY_KP_SUBTRACT || code == GLFW_KEY_MINUS) {
                echelle = Math.max(0.03, echelle / 1.25);
            } else if (code == GLFW_KEY_TAB) {
                suitLeJoueur = !suitLeJoueur;
            } else if (code >= GLFW_KEY_1 && code <= GLFW_KEY_9) {
                world.gun = code - GLFW_KEY_1;
                Database.Gun g = world.glf.gun(world.gun);
                dire("arme " + (world.gun + 1) + " : " + (g == null ? "?" : g.name()));
            }
        }

        private boolean on(int... codes) {
            for (int c : codes) {
                if (c >= 0 && c < keys.length && keys[c]) {
                    return true;
                }
            }
            return false;
        }

        /** Une image de jeu ; le dessin attend que le kit la demande. */
        @Override
        public void step(Pad pad) {
            input.forward = on(GLFW_KEY_UP, GLFW_KEY_Z, GLFW_KEY_W);
            input.backward = on(GLFW_KEY_DOWN, GLFW_KEY_S);
            input.stepLeft = on(GLFW_KEY_Q, GLFW_KEY_A) && on(GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT);
            input.stepRight = on(GLFW_KEY_D, GLFW_KEY_E) && on(GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT);
            input.run = on(GLFW_KEY_LEFT_CONTROL, GLFW_KEY_RIGHT_CONTROL);
            input.jump = on(GLFW_KEY_SPACE) && on(GLFW_KEY_LEFT_ALT, GLFW_KEY_RIGHT_ALT);
            input.duck = on(GLFW_KEY_C);
            input.fire = on(GLFW_KEY_SPACE) && !on(GLFW_KEY_LEFT_ALT, GLFW_KEY_RIGHT_ALT);
            input.action = on(GLFW_KEY_F);
            input.turn = 0;
            if (!on(GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT)) {
                if (on(GLFW_KEY_LEFT, GLFW_KEY_Q, GLFW_KEY_A)) {
                    input.turn -= 60;
                }
                if (on(GLFW_KEY_RIGHT, GLFW_KEY_D, GLFW_KEY_E)) {
                    input.turn += 60;
                }
            }

            int santeAvant = world.health();
            int zoneAvant = world.player.zone;
            world.frame(input);
            for (ab3d2.full.sim.Messages.Message m : world.messages.drain()) {
                dire(m.text().strip());
            }
            if (world.player.zone != zoneAvant) {
                dire("secteur " + zoneAvant + " -> " + world.player.zone);
            }
            if (world.health() < santeAvant) {
                dire("touche : -" + (santeAvant - world.health()) + " (sante "
                        + world.health() + ")");
            }

            images++;
            long maintenant = System.nanoTime();
            if (maintenant - dernierTop >= 1_000_000_000L) {
                parSeconde = images * 1e9 / (maintenant - dernierTop);
                images = 0;
                dernierTop = maintenant;
            }
            neuve = true;
        }

        private void dire(String texte) {
            journal.addFirst(texte);
            while (journal.size() > 12) {
                journal.removeLast();
            }
        }

        // ---- l'affichage ----

        private double camX;
        private double camZ;

        @Override
        public Frame frame() {
            if (neuve) {
                neuve = false;
                Graphics2D g = image.createGraphics();
                try {
                    g.setColor(new Color(12, 14, 18));
                    g.fillRect(0, 0, LARGEUR, HAUTEUR);
                    dessiner(g);
                } finally {
                    g.dispose();
                }
            }
            return new Frame(raster, LARGEUR, HAUTEUR);
        }

        private void dessiner(Graphics2D g) {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            double px = world.player.xOff >> 16;
            double pz = world.player.zOff >> 16;
            if (suitLeJoueur) {
                camX = px;
                camZ = pz;
            }

            decor(g);
            portes(g);
            objets(g);
            monstres(g);
            balles(g);
            joueur(g, px, pz);
            tableauDeBord(g);
        }

        private int sx(double x) {
            return (int) Math.round(LARGEUR / 2.0 + (x - camX) * echelle);
        }

        private int sy(double z) {
            return (int) Math.round(HAUTEUR / 2.0 - (z - camZ) * echelle);
        }

        /** Les aretes : pleines pour un mur, pales pour un passage. */
        private void decor(Graphics2D g) {
            List<Level.Point> pts = world.level.points();
            g.setStroke(new BasicStroke(1.4f));
            for (Level.Edge e : world.level.edges()) {
                int x1 = sx(e.x());
                int y1 = sy(e.z());
                int x2 = sx(e.x() + e.dx());
                int y2 = sy(e.z() + e.dz());
                g.setColor(e.solid() ? new Color(120, 150, 185) : new Color(42, 52, 66));
                g.drawLine(x1, y1, x2, y2);
            }
            if (pts.isEmpty()) {
                return;
            }
        }

        /** Les portes et les ascenseurs, teintes par leur avancement. */
        private void portes(Graphics2D g) {
            g.setStroke(new BasicStroke(3f));
            dessineLiftables(g, world.level.doors(), true, new Color(220, 170, 60));
            dessineLiftables(g, world.level.lifts(), false, new Color(90, 200, 220));
        }

        private void dessineLiftables(Graphics2D g, List<Level.Liftable> list, boolean porte,
                Color couleur) {
            List<Level.Edge> edges = world.level.edges();
            for (int i = 0; i < list.size(); i++) {
                Level.Liftable l = list.get(i);
                int pos = porte ? world.anims.doorPosition(i) : world.anims.liftPosition(i);
                int course = l.top() - l.bottom();
                double avancement = course == 0 ? 0
                        : Math.max(0, Math.min(1, (double) (pos - l.bottom()) / course));
                g.setColor(melange(couleur, new Color(70, 80, 95), 1 - avancement));
                for (Level.Liftable.Wall w : l.walls()) {
                    if (w.edge() < 0 || w.edge() >= edges.size()) {
                        continue;
                    }
                    Level.Edge e = edges.get(w.edge());
                    g.drawLine(sx(e.x()), sy(e.z()), sx(e.x() + e.dx()), sy(e.z() + e.dz()));
                }
            }
        }

        private static Color melange(Color a, Color b, double t) {
            double u = 1 - t;
            return new Color(
                    (int) (a.getRed() * u + b.getRed() * t),
                    (int) (a.getGreen() * u + b.getGreen() * t),
                    (int) (a.getBlue() * u + b.getBlue() * t));
        }

        /**
         * Les objets encore au sol : ramassables en vert, interrupteurs en violet,
         * cassables en orange — et en gris une fois casses, ce qui est la seule facon de
         * voir de la carte que la porte qu'ils tenaient vient de s'ouvrir.
         */
        private void objets(Graphics2D g) {
            for (ObjectRuntime.Thing t : world.objects.collectables()) {
                if (t.zone < 0) {
                    continue;
                }
                point(g, t.entity.x(), t.entity.z(), 3,
                        t.entity.holdsKey() ? new Color(255, 215, 80) : new Color(110, 210, 120));
            }
            for (ObjectRuntime.Thing t : world.objects.activatables()) {
                if (t.zone < 0) {
                    continue;
                }
                point(g, t.entity.x(), t.entity.z(), 4,
                        t.activated ? new Color(240, 240, 255) : new Color(170, 110, 230));
            }
            for (ObjectRuntime.Thing t : world.objects.destructibles()) {
                if (t.zone < 0) {
                    continue;
                }
                point(g, t.entity.x(), t.entity.z(), 5,
                        t.standing() ? new Color(255, 150, 60) : new Color(110, 110, 110));
            }
        }

        /** Les monstres vivants, avec leur orientation et un oeil s'ils voient le joueur. */
        private void monstres(Graphics2D g) {
            SinCos sc = ab3d2.full.Data.sinCos();
            for (Aliens.Alien a : world.aliens.aliens()) {
                if (a.zone < 0 || (a.hitPoints & 0xFF) == 0) {
                    continue;
                }
                Color c = a.seePlayer ? new Color(255, 90, 80) : new Color(200, 110, 90);
                point(g, a.x, a.z, 4, c);
                int dx = sc.sin(a.angle);
                int dz = sc.cos(a.angle);
                g.setColor(c);
                g.setStroke(new BasicStroke(1.2f));
                g.drawLine(sx(a.x), sy(a.z),
                        sx(a.x + dx * 90.0 / 32768), sy(a.z + dz * 90.0 / 32768));
            }
        }

        /** Les balles en vol. */
        private void balles(Graphics2D g) {
            for (Shots.Shot s : world.shots.shots()) {
                if (!s.active) {
                    continue;
                }
                point(g, s.x >> 16, s.z >> 16, s.popping ? 5 : 2,
                        s.popping ? new Color(255, 180, 60) : new Color(255, 245, 180));
            }
        }

        private void joueur(Graphics2D g, double px, double pz) {
            int dx = ab3d2.full.Data.sinCos().sin(world.player.angPos);
            int dz = ab3d2.full.Data.sinCos().cos(world.player.angPos);
            g.setColor(new Color(120, 220, 255));
            g.setStroke(new BasicStroke(2f));
            g.drawLine(sx(px), sy(pz),
                    sx(px + dx * 140.0 / 32768), sy(pz + dz * 140.0 / 32768));
            point(g, px, pz, 5, new Color(120, 220, 255));
        }

        private void point(Graphics2D g, double x, double z, int r, Color c) {
            g.setColor(c);
            g.fillOval(sx(x) - r, sy(z) - r, r * 2, r * 2);
        }

        /** Ce qu'il faut savoir sans quitter l'ecran des yeux. */
        private void tableauDeBord(Graphics2D g) {
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            g.setColor(new Color(16, 18, 24, 215));
            g.fillRect(0, 0, 360, 92);
            g.setColor(new Color(215, 225, 240));

            Database.Gun arme = world.glf.gun(world.gun);
            int munitions = arme == null ? 0
                    : world.objects.inventory.ammo(arme.shoot().bulletType());
            int vivants = 0;
            for (Aliens.Alien a : world.aliens.aliens()) {
                if (a.zone >= 0 && (a.hitPoints & 0xFF) != 0) {
                    vivants++;
                }
            }
            g.drawString(String.format("sante %4d    secteur %3d%s    image %6d   %.0f/s",
                    world.health(), world.player.zone,
                    world.player.stoodInTop ? " (haut)" : "",
                    world.frame, parSeconde), 10, 20);
            g.drawString(String.format("arme   %-12s munitions %4d   monstres %3d",
                    arme == null ? "?" : arme.name(), munitions, vivants), 10, 38);
            g.drawString(String.format("x %6d  z %6d  angle %5d   verrous 0x%04X",
                    world.player.xOff >> 16, world.player.zOff >> 16,
                    world.player.angPos & (TOUR - 1), world.anims.doorLocks), 10, 56);
            g.drawString(world.dead() ? "MORT — relancer pour recommencer"
                    : "TAB camera   +/- zoom   1-9 arme", 10, 74);

            int y = HAUTEUR - 14;
            List<String> lignes = new ArrayList<>(journal);
            for (int i = 0; i < lignes.size(); i++) {
                int alpha = Math.max(40, 235 - i * 18);
                g.setColor(new Color(190, 205, 225, alpha));
                g.drawString(lignes.get(i), 10, y);
                y -= 15;
            }
        }
    }
}
