package ab3d2.full.view;

import ab3d2.full.render.Screen;

import fr.eloane.kit.display.Frame;
import fr.eloane.kit.display.Game;
import fr.eloane.kit.display.Geometry;
import fr.eloane.kit.display.Mouse;
import fr.eloane.kit.display.Pad;

/**
 * LE JEU TEL QUE L'AFFICHE LE KIT du studio (amiga-port-kit), sur l'ordinateur comme sur le
 * telephone : {@link Shell} entre les {@link Controls} et l'image qu'il montre.
 *
 * <p>Le kit appelle {@link #step} au rythme de l'ecran ; {@link Cadence} dit combien d'images de
 * jeu, cinquante par seconde, cela represente. Tout vient du fil de l'affichage.
 */
public final class KitGame implements Game {

    private static final int WIDTH = Screen.WIDTH * 2;
    private static final int HEIGHT = Screen.HEIGHT * 2;

    /**
     * L'ecran du jeu, trois cent vingt sur deux cent cinquante-six, montre deux fois plus fin : les
     * messages, le recit et l'epilogue ont six cent quarante pixels par ligne.
     */
    public static final Geometry GEOMETRY = new Geometry(WIDTH, HEIGHT, 2);

    private final Shell shell;
    private final Controls controls;
    private final Runnable quitter;
    /** L'image, une ligne sur une, puis chaque ligne deux fois. */
    private final int[] lines = new int[WIDTH * Screen.HEIGHT];
    private final int[] rgb = new int[WIDTH * HEIGHT];
    private final Cadence cadence = new Cadence();

    private boolean neuve;
    private boolean fini;

    /**
     * @param mouse   la souris du kit, ou null s'il n'y en a pas
     * @param quitter appele une fois, sur le fil de l'affichage, quand le menu demande a quitter
     */
    public KitGame(Shell shell, Mouse mouse, Runnable quitter) {
        this.shell = shell;
        this.controls = new Controls(shell.options(), mouse);
        this.quitter = quitter;
    }

    public Shell shell() {
        return shell;
    }

    /** Les commandes, ou la plateforme dit quelles touches s'enfoncent. */
    public Controls controls() {
        return controls;
    }

    /** Vrai quand la souris sert au jeu, et non au menu. */
    public boolean wantsMouse() {
        return shell.mode() == Shell.Mode.GAME && shell.session().playing();
    }

    @Override
    public void step(Pad pad) {
        if (fini) {
            return;
        }
        if (shell.mode() == Shell.Mode.QUIT) {
            fini = true;
            quitter.run();
            return;
        }
        controls.pad(pad);
        // Autant d'images de jeu que de tops ecoules : aucune si l'ecran va plus vite que le jeu,
        // jusqu'a quinze apres un a-coup. Seule la derniere se dessine.
        int tops = cadence.due();
        for (int i = 0; i < tops && shell.mode() != Shell.Mode.QUIT; i++) {
            shell.draw(i == tops - 1);
            shell.frame(i == 0 ? controls.next(wantsMouse()) : controls.repeat());
            neuve = true;
        }
        shell.draw(true);
    }

    @Override
    public void paused(boolean on) {
        controls.release();
        cadence.reset();
    }

    @Override
    public Frame frame() {
        if (neuve) {
            neuve = false;
            paint();
            for (int y = 0; y < HEIGHT; y++) {
                System.arraycopy(lines, y / 2 * WIDTH, rgb, y * WIDTH, WIDTH);
            }
        }
        return new Frame(rgb, WIDTH, HEIGHT);
    }

    /** Du tampon d'octets a des couleurs : un octet du jeu est un RANG, pas une teinte. */
    private void paint() {
        if (shell.mode() == Shell.Mode.INTRO) {
            int[] picture = shell.introPicture();
            for (int i = 0; i < lines.length; i++) {
                lines[i] = picture[i / 2] & 0xFFFFFF;
            }
            return;
        }
        byte[] pixels = shell.pixels();
        int shift = shell.fine() ? 0 : 1;
        for (int i = 0; i < lines.length; i++) {
            lines[i] = shell.argb(pixels[i >> shift] & 0xFF) & 0xFFFFFF;
        }
        MessageBoard messages = shell.messages();
        if (messages != null) {
            messages.paint(lines);
        }
    }
}
