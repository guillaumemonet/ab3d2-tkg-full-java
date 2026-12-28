package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.boot.AdfVolume;
import fr.eloane.ab3d2.full.boot.AppDirs;
import fr.eloane.ab3d2.full.menu.Keys;

import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import fr.eloane.kit.data.DataDirs;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.data.PortConfig;
import fr.eloane.kit.display.Frame;
import fr.eloane.kit.display.Pad;
import fr.eloane.kit.display.desktop.KitWindow;
import fr.eloane.kit.launcher.PortLauncher;

import static org.lwjgl.glfw.GLFW.*;

/**
 * LE JEU : la fenetre du kit, un clavier, et {@link KitGame} entre les deux.
 *
 * <p>Tout ce qui est le jeu vit ailleurs. Ici il ne reste que ce qui tient a la plateforme :
 * ouvrir la fenetre et dire quelles touches font quoi. La fenetre est celle du kit du studio
 * (amiga-port-kit) : OpenGL calee sur l'ecran, le rendu choisi dans les options du lanceur
 * (pixels nets, lisse, lignes de balayage, ecran cathodique ; F12 en change), le plein ecran
 * (F11 ou ALT + ENTREE) et les manettes.
 *
 * <p>Le jeu bat a <b>cinquante fois par seconde</b> parce que tous les compteurs du jeu sont
 * en images de balayage : une porte met tant d'images a s'ouvrir, un monstre tant d'images a
 * reagir. C'est le kit qui tient ce rythme, cale sur l'ecran.
 *
 * <pre>
 * ./gradlew game              # le menu, puis le jeu
 * ./gradlew game -PnoIntro   # sans l'intro
 * ./gradlew game -Plevel=c    # tout de suite le niveau C, sans passer par le menu
 * </pre>
 */
public final class Game {

    private Game() {
    }

    public static void main(String[] args) {
        // AVANT tout : savoir ou sont les dossiers. Lancee depuis un raccourci, une application
        // installee n'a pas de dossier courant qui veuille dire quelque chose.
        AppDirs.setup();
        if (!amorcer()) {
            return;
        }
        String niveau = System.getProperty("ab3d2.level", args.length > 0 ? args[0] : null);

        Shell shell = new Shell(fr.eloane.kit.audio.desktop.DesktopAudio::open);
        shell.simpleWalls(Boolean.getBoolean("ab3d2.simple"));
        shell.gouraudFlats(!Boolean.getBoolean("ab3d2.flatshade"));
        shell.music(!Boolean.getBoolean("ab3d2.nomusic"));
        if (!Boolean.getBoolean("ab3d2.mute")) {
            shell.openSound();
        }
        if (niveau != null && !niveau.isBlank()) {
            shell.playNow(Character.toLowerCase(niveau.charAt(0)) - 'a');
        } else if (!Boolean.getBoolean("ab3d2.nointro")) {
            shell.playIntro();
        }

        KitWindow fenetre = KitWindow.tryOpen("Alien Breed 3D II — The Killing Grounds",
                id(), KitGame.GEOMETRY);
        if (fenetre == null) {
            erreur("OpenGL 2 est necessaire pour la fenetre du jeu.");
            System.exit(1);
            return;
        }
        KitGame jeu = new KitGame(shell, fenetre.mouse());
        clavier(fenetre, jeu);
        fenetre.run(new WithMouse(fenetre, jeu, new boolean[1]));
        System.exit(0);
    }

    /** L'identifiant du portage (config_adf.json) : c'est la qu'iront les reglages d'affichage. */
    private static String id() {
        try {
            return AdfVolume.config().id();
        } catch (IOException e) {
            return "ab3d2-tkg";
        }
    }

    /** Les touches de la fenetre qui ne sont ni des lettres ni des chiffres, et leur code du jeu. */
    private static final Map<Integer, Integer> KEYS = Map.ofEntries(
            Map.entry(GLFW_KEY_GRAVE_ACCENT, Keys.GRAVE),
            Map.entry(GLFW_KEY_0, Keys.DIGIT_0),
            Map.entry(GLFW_KEY_MINUS, Keys.MINUS),
            Map.entry(GLFW_KEY_EQUAL, Keys.EQUAL),
            Map.entry(GLFW_KEY_BACKSLASH, Keys.BACKSLASH),
            Map.entry(GLFW_KEY_LEFT_BRACKET, Keys.of('[')),
            Map.entry(GLFW_KEY_RIGHT_BRACKET, Keys.of(']')),
            Map.entry(GLFW_KEY_SEMICOLON, Keys.of(';')),
            Map.entry(GLFW_KEY_APOSTROPHE, Keys.of('\'')),
            Map.entry(GLFW_KEY_COMMA, Keys.of(',')),
            Map.entry(GLFW_KEY_PERIOD, Keys.of('.')),
            Map.entry(GLFW_KEY_SLASH, Keys.of('/')),
            Map.entry(GLFW_KEY_SPACE, Keys.SPACE),
            Map.entry(GLFW_KEY_BACKSPACE, Keys.BACKSPACE),
            Map.entry(GLFW_KEY_TAB, Keys.TAB),
            Map.entry(GLFW_KEY_ENTER, Keys.ENTER),
            Map.entry(GLFW_KEY_ESCAPE, Keys.ESCAPE),
            Map.entry(GLFW_KEY_DELETE, Keys.DELETE),
            Map.entry(GLFW_KEY_UP, Keys.UP),
            Map.entry(GLFW_KEY_DOWN, Keys.DOWN),
            Map.entry(GLFW_KEY_LEFT, Keys.LEFT),
            Map.entry(GLFW_KEY_RIGHT, Keys.RIGHT),
            Map.entry(GLFW_KEY_LEFT_SHIFT, Keys.LEFT_SHIFT),
            Map.entry(GLFW_KEY_RIGHT_SHIFT, Keys.RIGHT_SHIFT),
            Map.entry(GLFW_KEY_CAPS_LOCK, Keys.CAPS_LOCK),
            Map.entry(GLFW_KEY_LEFT_CONTROL, Keys.CONTROL),
            Map.entry(GLFW_KEY_RIGHT_CONTROL, Keys.CONTROL),
            Map.entry(GLFW_KEY_LEFT_ALT, Keys.ALT),
            Map.entry(GLFW_KEY_RIGHT_ALT, Keys.ALT),
            Map.entry(GLFW_KEY_KP_0, Keys.NUM_0),
            Map.entry(GLFW_KEY_KP_1, Keys.NUM_1),
            Map.entry(GLFW_KEY_KP_2, Keys.NUM_2),
            Map.entry(GLFW_KEY_KP_3, Keys.NUM_3),
            Map.entry(GLFW_KEY_KP_4, Keys.NUM_4),
            Map.entry(GLFW_KEY_KP_5, Keys.NUM_5),
            Map.entry(GLFW_KEY_KP_6, Keys.NUM_6),
            Map.entry(GLFW_KEY_KP_7, Keys.NUM_7),
            Map.entry(GLFW_KEY_KP_8, Keys.NUM_8),
            Map.entry(GLFW_KEY_KP_9, Keys.NUM_9),
            Map.entry(GLFW_KEY_KP_DECIMAL, Keys.NUM_DOT),
            Map.entry(GLFW_KEY_KP_ENTER, Keys.NUM_ENTER),
            Map.entry(GLFW_KEY_KP_SUBTRACT, Keys.NUM_MINUS),
            Map.entry(GLFW_KEY_KP_ADD, Keys.NUM_PLUS));

    /**
     * Le code du jeu d'une touche de la fenetre. Les deux nomment des PLACES sur un clavier
     * QWERTY : les commandes de depart tombent sous les memes doigts sur tous les claviers.
     */
    private static int code(int key) {
        if (key >= GLFW_KEY_A && key <= GLFW_KEY_Z) {
            return Keys.of((char) ('A' + key - GLFW_KEY_A));
        }
        if (key >= GLFW_KEY_1 && key <= GLFW_KEY_9) {
            return Keys.DIGIT_1 + key - GLFW_KEY_1;
        }
        if (key >= GLFW_KEY_F1 && key <= GLFW_KEY_F10) {
            return Keys.F1 + key - GLFW_KEY_F1;
        }
        return KEYS.getOrDefault(key, Keys.NONE);
    }

    /** Tout le clavier va au jeu, qui a ses propres reglages ; la manette du kit reste a part. */
    private static void clavier(KitWindow fenetre, KitGame jeu) {
        for (int key : new int[] {GLFW_KEY_UP, GLFW_KEY_DOWN, GLFW_KEY_LEFT, GLFW_KEY_RIGHT,
            GLFW_KEY_LEFT_CONTROL, GLFW_KEY_RIGHT_CONTROL}) {
            fenetre.unbind(key);
        }
        fenetre.onKey((key, scancode, pressed, mods) -> {
            boolean fullScreenKey = (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER)
                    && (mods & GLFW_MOD_ALT) != 0;
            if (!pressed || !fullScreenKey) {
                jeu.controls().key(code(key), pressed);
            }
        });
    }

    /** Le jeu, et la souris qu'il prend en cours de partie et rend au menu. */
    private record WithMouse(KitWindow window, KitGame game, boolean[] grabbed) implements fr.eloane.kit.display.Game {

        @Override
        public void step(Pad pad) {
            game.step(pad);
            if (game.wantsMouse() != grabbed[0]) {
                grabbed[0] = !grabbed[0];
                window.grabMouse(grabbed[0]);
            }
        }

        @Override
        public Frame frame() {
            return game.frame();
        }

        @Override
        public void paused(boolean on) {
            game.paused(on);
        }
    }

    private static void erreur(String message) {
        System.err.println("[fenetre] " + message);
        if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(null, message, "Alien Breed 3D II",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Les donnees du jeu, avant tout le reste : l'ecran du lanceur commun (le logo du studio),
     * qui cherche les cinq disquettes, propose de les importer,
     * puis les monte en memoire. Rien n'est extrait sur le disque.
     *
     * @return vrai si l'on peut jouer
     */
    private static boolean amorcer() {
        try {
            PortConfig config = AdfVolume.config();
            DataDirs base = DataDirs.desktop(config);
            List<Path> search = new ArrayList<>();
            String forced = System.getProperty("ab3d2.adf");
            if (forced != null) {
                search.add(Path.of(forced).toAbsolutePath().normalize());
            }
            search.addAll(base.search());
            DiskSet set = PortLauncher.launch(config, PortLauncher.Options.defaults()
                    .withDirs(new DataDirs(base.storage(), search)).withExitOnQuit(false));
            if (set == null || set.isEmpty()) {
                return false;
            }
            Data.useMedia(AdfVolume.mount(set));
            return true;
        } catch (IOException e) {
            System.err.println("[disquettes] " + e.getMessage());
            if (!GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "Alien Breed 3D II",
                        JOptionPane.ERROR_MESSAGE);
            }
            return false;
        }
    }
}
