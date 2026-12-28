package ab3d2.full.view;

import ab3d2.full.menu.Keys;
import ab3d2.full.menu.Menus;
import ab3d2.full.menu.Options;
import ab3d2.full.sim.PlayerSim;

import java.io.IOException;
import java.nio.file.Files;

import fr.eloane.kit.display.Mouse;

/**
 * Une partie jouee au clavier et a la souris, de l'intro au retour au menu : chaque geste doit
 * avoir son effet. Aucune fenetre ne s'ouvre, et les reglages vont dans un dossier jetable.
 */
public final class ControlsCheck {

    /** Assez d'images pour deux fondus et l'ouverture d'une page. */
    private static final int PAGE = 80;

    private final Mouse mouse = new Mouse();
    private final Shell shell = new Shell();
    private final Controls controls = new Controls(shell.options(), mouse);
    private int failures;

    private ControlsCheck() {
    }

    public static void main(String[] args) throws IOException {
        System.setProperty("ab3d2.save", Files.createTempDirectory("ab3d2-controls").toString());
        ControlsCheck check = new ControlsCheck();
        check.run();
        System.out.println(check.failures == 0 ? "PASS" : "ECHEC : " + check.failures);
        System.exit(check.failures == 0 ? 0 : 1);
    }

    private void run() {
        shell.playIntro();
        frames(5);
        expect("l'intro passe avant le menu", shell.mode() == Shell.Mode.INTRO);
        strike(Keys.SPACE);
        frames(1);
        expect("une touche passe l'intro", shell.mode() == Shell.Mode.MENU);
        frames(60);
        strike(Keys.SPACE);                            // les credits
        frames(PAGE);
        expect("la touche des credits n'a rien choisi", shell.mode() == Shell.Mode.MENU);

        menuLine(Menus.MAIN_CONTROLS);
        int before = shell.options().key(0);
        strike(Keys.ENTER);
        frames(3);
        strike(Keys.of('Z'));
        frames(3);
        expect("une commande change de touche", shell.options().key(0) == Keys.of('Z'));
        strike(Keys.of('X'));
        frames(3);
        expect("une seule fois", shell.options().key(0) == Keys.of('Z'));
        shell.options().key(0, before);
        rows(Menus.KEYS_ONE);
        strike(Keys.ENTER);                            // MORE
        frames(PAGE);
        rows(Menus.KEYS_TWO);
        strike(Keys.ENTER);                            // MAIN MENU
        frames(PAGE);

        menuLine(Menus.MAIN_TWO_PLAYERS);
        rows(Menus.MASTER_PLAY);
        strike(Keys.ENTER);
        frames(PAGE);
        expect("a deux, on ne joue pas encore", shell.mode() == Shell.Mode.MENU);
        rows(Menus.MASTER_CONTROLS + 1 - Menus.MASTER_PLAY);
        strike(Keys.ENTER);                            // le titre, puis celui du second joueur
        frames(PAGE);
        strike(Keys.ENTER);
        frames(PAGE);

        menuLine(Menus.MAIN_SAVE);
        frames(PAGE);
        strike(Keys.ENTER);
        frames(2 * PAGE);
        menuLine(Menus.MAIN_LOAD);
        frames(PAGE);
        rows(1);
        strike(Keys.ENTER);
        frames(PAGE);
        expect("sauver puis recharger ramene au menu", shell.mode() == Shell.Mode.MENU);

        rows(Menus.MAIN_PLAY);
        strike(Keys.ENTER);
        frames(PAGE);
        for (int i = 0; i < 2000 && shell.mode() == Shell.Mode.STORY; i++) {
            strike(Keys.SPACE);
            frames(2);
        }
        expect("la partie commence", shell.mode() == Shell.Mode.GAME);
        if (shell.mode() == Shell.Mode.GAME) {
            play();
        }
    }

    private void play() {
        PlayerSim player = shell.session().world().player;
        Options keys = shell.options();
        frames(20);
        mouse.captured(true);
        mouse.takeMotion();

        int x = player.xOff;
        int z = player.zOff;
        hold(keys.key(Options.FORWARDS), 15);
        expect("avancer deplace le joueur", player.xOff != x || player.zOff != z);
        int angle = player.angPos;
        hold(keys.key(Options.TURN_LEFT), 10);
        expect("la touche tourne", player.angPos != angle);
        frames(20);
        angle = player.angPos;
        mouse.moved(120, 0);
        frames(2);
        expect("la souris tourne", player.angPos != angle);
        mouse.moved(0, 120);
        frames(2);
        expect("la souris leve les yeux", player.lookOffset != 0);
        strike(keys.key(Options.CENTRE_VIEW));
        frames(2);
        expect("une touche les ramene", player.lookOffset == 0);

        int ammunition = ammunition();
        hold(keys.key(Options.FIRE), 5);
        expect("tirer use des munitions", ammunition() < ammunition);
        ammunition = ammunition();
        frames(60);
        mouse.button(Mouse.LEFT, true);
        frames(5);
        mouse.button(Mouse.LEFT, false);
        expect("le bouton gauche tire", ammunition() < ammunition);

        frames(30);
        strike(Keys.TAB);
        frames(1);
        expect("la carte s'ouvre", shell.session().viewer().mapOn);
        strike(Keys.TAB);
        frames(1);
        expect("la carte se ferme", !shell.session().viewer().mapOn);
        strike(Keys.NUM_ENTER);
        frames(1);
        expect("la vue se reduit", !shell.session().viewer().view().fullScreen());
        strike(Keys.NUM_ENTER);
        frames(1);
        expect("la vue s'agrandit", shell.session().viewer().view().fullScreen());

        strike(Keys.of('P'));
        frames(10);
        x = player.xOff;
        z = player.zOff;
        angle = player.angPos;
        controls.key(keys.key(Options.TURN_LEFT), true);
        frames(5);
        controls.key(keys.key(Options.TURN_LEFT), false);
        expect("la pause fige tout", player.angPos == angle && player.xOff == x && player.zOff == z);
        strike(Keys.of('P'));
        frames(10);
        hold(keys.key(Options.TURN_LEFT), 10);
        expect("la partie reprend", player.angPos != angle);

        strike(Keys.ESCAPE);
        frames(200);
        expect("Echap ramene au menu, et on y reste", shell.mode() == Shell.Mode.MENU);
    }

    private int ammunition() {
        var world = shell.session().world();
        return world.objects.inventory.ammo(
                ab3d2.full.Data.database().gun(world.gun).shoot().bulletType());
    }

    /** Descend jusqu'a une ligne du menu principal, et la choisit. */
    private void menuLine(int line) {
        rows(line);
        strike(Keys.ENTER);
        frames(PAGE);
    }

    private void rows(int count) {
        for (int i = 0; i < count; i++) {
            strike(Keys.DOWN);
            frames(2);
        }
    }

    private void strike(int key) {
        controls.key(key, true);
        controls.key(key, false);
    }

    private void hold(int key, int count) {
        controls.key(key, true);
        frames(count);
        controls.key(key, false);
    }

    private void frames(int count) {
        for (int i = 0; i < count; i++) {
            boolean playing = shell.mode() == Shell.Mode.GAME && shell.session().playing();
            shell.frame(controls.next(playing));
        }
    }

    private void expect(String what, boolean ok) {
        System.out.println((ok ? "  ok     " : "  ECHEC  ") + what);
        if (!ok) {
            failures++;
        }
    }
}
