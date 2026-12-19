package ab3d2.full.view;

import ab3d2.full.Data;
import ab3d2.full.boot.AdfVolume;
import ab3d2.full.boot.AppDirs;

import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import fr.eloane.kit.data.DataDirs;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.data.PortConfig;
import fr.eloane.kit.display.Button;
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
 * gradle -p full game              # le menu, puis le jeu
 * gradle -p full game -Plevel=c    # tout de suite le niveau C, sans passer par le menu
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

        Shell shell = new Shell(new Speaker());
        shell.simpleWalls(Boolean.getBoolean("ab3d2.simple"));
        shell.gouraudFlats(!Boolean.getBoolean("ab3d2.flatshade"));
        shell.music(!Boolean.getBoolean("ab3d2.nomusic"));
        if (!Boolean.getBoolean("ab3d2.mute")) {
            shell.openSound();
        }
        if (niveau != null && !niveau.isBlank()) {
            shell.playNow(Character.toLowerCase(niveau.charAt(0)) - 'a');
        }

        KitWindow fenetre = KitWindow.tryOpen("Alien Breed 3D II — The Killing Grounds",
                id(), KitGame.GEOMETRY);
        if (fenetre == null) {
            erreur("OpenGL 2 est necessaire pour la fenetre du jeu.");
            System.exit(1);
            return;
        }
        KitGame jeu = new KitGame(shell, fenetre::close);
        clavier(fenetre, jeu);
        fenetre.run(jeu);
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

    /**
     * Le clavier d'origine sur la manette du kit.
     *
     * <p>Les codes du kit sont des PLACES de touche (celles d'un clavier QWERTY) : W et Z, A et Q
     * y sont donc liees toutes les deux, et ZQSD comme WASD tombent sous les doigts quel que soit
     * le clavier. Les fleches sont deja liees par le kit.
     */
    private static void clavier(KitWindow fenetre, KitGame jeu) {
        fenetre.unbind(GLFW_KEY_LEFT_CONTROL).unbind(GLFW_KEY_RIGHT_CONTROL)
                .bind(GLFW_KEY_W, Button.UP).bind(GLFW_KEY_Z, Button.UP)
                .bind(GLFW_KEY_S, Button.DOWN)
                .bind(GLFW_KEY_A, Button.LEFT).bind(GLFW_KEY_Q, Button.LEFT)
                .bind(GLFW_KEY_D, Button.RIGHT).bind(GLFW_KEY_E, Button.RIGHT)
                .bind(GLFW_KEY_SPACE, Button.FIRE)
                .bind(GLFW_KEY_F, Button.FIRE2)
                .bind(GLFW_KEY_LEFT_CONTROL, Button.X).bind(GLFW_KEY_RIGHT_CONTROL, Button.X)
                .bind(GLFW_KEY_ESCAPE, Button.START);
        fenetre.onKey(new KitWindow.KeyListener() {
            @Override
            public void key(int key, int scancode, boolean pressed, int mods) {
                switch (key) {
                    case GLFW_KEY_LEFT_SHIFT, GLFW_KEY_RIGHT_SHIFT -> jeu.hold(KitGame.MAJ, pressed);
                    case GLFW_KEY_LEFT_ALT, GLFW_KEY_RIGHT_ALT -> jeu.hold(KitGame.ALT, pressed);
                    case GLFW_KEY_C -> jeu.hold(KitGame.ACCROUPI, pressed);
                    case GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> {
                        if (pressed && (mods & GLFW_MOD_ALT) == 0) {
                            jeu.ok();                  // ALT + ENTREE est le plein ecran
                        }
                    }
                    default -> {
                        if (pressed && key >= GLFW_KEY_1 && key <= GLFW_KEY_9) {
                            jeu.weapon(key - GLFW_KEY_1);
                        }
                    }
                }
            }

            @Override
            public void character(int codepoint) {
                jeu.type(codepoint);
            }
        });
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
     * qui cherche les cinq disquettes, propose de les importer ou de les telecharger depuis
     * Dream17, puis les monte en memoire. Rien n'est extrait sur le disque.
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
