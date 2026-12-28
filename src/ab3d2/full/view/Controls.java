package ab3d2.full.view;

import ab3d2.full.menu.Keys;
import ab3d2.full.menu.Options;

import java.util.BitSet;

import fr.eloane.kit.display.Button;
import fr.eloane.kit.display.Mouse;
import fr.eloane.kit.display.Pad;

/**
 * LES COMMANDES : du clavier, de la souris et de la manette du kit aux {@link Orders} du jeu.
 *
 * <p>Le clavier suit les dix-sept touches du menu. La souris tourne et leve les yeux ; M inverse
 * son axe vertical, K la met de cote. La manette reste toujours active :
 *
 * <ul>
 *   <li>la croix avance, recule et tourne, L et R font des pas de cote ;</li>
 *   <li>FIRE tire et valide, FIRE2 actionne, X court, Y passe a l'arme suivante ;</li>
 *   <li>SELECT saute, START ramene au menu.</li>
 * </ul>
 */
public final class Controls {

    /** Une souris d'aujourd'hui compte bien plus de points par centimetre que celle de l'Amiga. */
    private static final double SENSITIVITY = 0.30;

    /** De combien d'unites d'angle tourne un point de souris. */
    private static final int ANGLE_PER_POINT = 4;

    private final Options options;
    private final Mouse mouse;
    private final Orders orders = new Orders();

    /** Les touches tenues, et celles enfoncees depuis la derniere image de jeu. */
    private final BitSet held = new BitSet(Keys.COUNT);
    private final BitSet struck = new BitSet(Keys.COUNT);
    private int lastStruck = Keys.NONE;

    /** Les boutons de manette enfonces depuis la derniere image de jeu, un bit chacun. */
    private int padStruck;
    private Pad pad = Pad.NONE;

    private boolean mouseOn = true;
    private boolean mouseInverted;
    private boolean nextGunHeld;
    private boolean clickHeld;

    /** Les fractions de point que la souris n'a pas encore rendues. */
    private double pendingX;
    private double pendingY;

    /** @param mouse la souris, ou null s'il n'y en a pas */
    public Controls(Options options, Mouse mouse) {
        this.options = options;
        this.mouse = mouse;
    }

    /** Une touche du clavier ({@link Keys}) s'enfonce ou se releve. */
    public void key(int code, boolean down) {
        if (code < 0 || code >= Keys.COUNT) {
            return;
        }
        held.set(code, down);
        if (down) {
            struck.set(code);
            lastStruck = code;
        }
    }

    /** La fenetre a perdu le clavier : plus rien n'est tenu. */
    public void release() {
        held.clear();
        struck.clear();
        lastStruck = Keys.NONE;
    }

    /** L'etat de la manette, a chaque pas du kit. */
    void pad(Pad now) {
        pad = now;
        for (Button b : Button.values()) {
            if (now.pressed(b)) {
                padStruck |= b.bit();
            }
        }
    }

    /**
     * Les ordres d'une image de jeu. Une touche frappee puis relachee entre deux images compte pour
     * tenue pendant celle-ci.
     *
     * @param playing vrai en cours de partie, ou la souris est prise
     */
    Orders next(boolean playing) {
        orders.clearTaps();
        menuOrders();
        moveOrders();
        mouseOrders(playing);
        mapOrders();
        if (playing) {
            tapOrders();
        }
        struck.clear();
        padStruck = 0;
        lastStruck = Keys.NONE;
        return orders;
    }

    /** L'image suivante du meme pas : ce qui est tenu le reste, le reste ne se refait pas. */
    Orders repeat() {
        orders.clearTaps();
        return orders;
    }

    private void menuOrders() {
        orders.up = tap(Keys.UP) || tap(options.key(Options.FORWARDS)) || tap(Button.UP);
        orders.down = tap(Keys.DOWN) || tap(options.key(Options.BACKWARDS)) || tap(Button.DOWN);
        orders.ok = tap(Keys.ENTER) || tap(Keys.NUM_ENTER) || tap(Keys.SPACE)
                || tap(options.key(Options.FIRE)) || tap(Button.FIRE) || tap(Button.X);
        orders.back = tap(Keys.ESCAPE) || tap(Button.START);
        orders.rawKey = lastStruck;
        boolean clicking = mouse != null && (mouse.held(Mouse.LEFT) || mouse.held(Mouse.RIGHT));
        orders.skip = lastStruck != Keys.NONE || padStruck != 0 || clicking && !clickHeld;
        clickHeld = clicking;
    }

    private void moveOrders() {
        boolean left = down(Options.TURN_LEFT) || pad.left();
        boolean right = down(Options.TURN_RIGHT) || pad.right();
        // Tenue, cette touche fait des touches de rotation des pas de cote.
        boolean sidestep = down(Options.FORCE_SIDESTEP);
        orders.play.turnLeft = left && !sidestep;
        orders.play.turnRight = right && !sidestep;
        orders.play.stepLeft = (sidestep ? left : down(Options.STEP_LEFT)) || pad.held(Button.L);
        orders.play.stepRight = (sidestep ? right : down(Options.STEP_RIGHT)) || pad.held(Button.R);
        orders.play.forward = down(Options.FORWARDS) || pad.up();
        orders.play.backward = down(Options.BACKWARDS) || pad.down();
        orders.play.run = (down(Options.RUN) || pad.held(Button.X)) != options.on(Options.ALWAYS_RUN);
        orders.play.jump = down(Options.JUMP) || pad.held(Button.SELECT);
        orders.play.fire = down(Options.FIRE) || pad.fire();
        orders.play.action = down(Options.OPERATE) || pad.held(Button.FIRE2);
        orders.play.lookUp = down(Options.LOOK_UP);
        orders.play.lookDown = down(Options.LOOK_DOWN);
        orders.play.duck = tap(options.key(Options.CROUCH));
        orders.play.lookAhead = tap(options.key(Options.CENTRE_VIEW));
        orders.lookBehind = down(Options.LOOK_BEHIND);
        orders.pause = heldKey(Keys.of('P'));
        orders.gun = -1;
        for (int i = 0; i < 10; i++) {
            if (heldKey(Keys.DIGIT_1 + i)) {
                orders.gun = i;
            }
        }
    }

    private void mouseOrders(boolean playing) {
        boolean rightButton = false;
        if (mouse != null) {
            double[] motion = mouse.takeMotion();
            if (playing && mouseOn && mouse.captured()) {
                pendingX += motion[0] * SENSITIVITY;
                pendingY += motion[1] * SENSITIVITY;
                int across = (int) pendingX;
                int along = (int) pendingY;
                pendingX -= across;
                pendingY -= along;
                orders.play.turn = across * ANGLE_PER_POINT;
                orders.play.look = mouseInverted ? -along : along;
                rightButton = mouseButtons();
            }
        }
        orders.play.noAutoAim = mouseOn && options.on(Options.NO_AUTO_AIM);
        boolean nextGun = rightButton || down(Options.NEXT_WEAPON) || pad.held(Button.Y);
        orders.nextGun = nextGun && !nextGunHeld;
        nextGunHeld = nextGun;
    }

    /** Les deux boutons ; rend vrai si le droit demande l'arme suivante. */
    private boolean mouseButtons() {
        boolean left = mouse.held(Mouse.LEFT);
        boolean right = mouse.held(Mouse.RIGHT);
        if (options.on(Options.ORIGINAL_MOUSE)) {
            // Les boutons de 1996 : le gauche avance, le droit tire.
            orders.play.forward |= left;
            orders.play.fire |= right;
            return false;
        }
        orders.play.fire |= left;
        return right;
    }

    private void mapOrders() {
        orders.toggleMap = tap(Keys.TAB);
        orders.mapZoomIn = tap(Keys.F1);
        orders.mapZoomOut = tap(Keys.F1 + 1);
        orders.mapTransparent = tap(Keys.NUM_ENTER);
        boolean left = heldKey(Keys.NUM_7) || heldKey(Keys.NUM_4) || heldKey(Keys.NUM_1);
        boolean right = heldKey(Keys.NUM_9) || heldKey(Keys.NUM_6) || heldKey(Keys.NUM_3);
        boolean up = heldKey(Keys.NUM_7) || heldKey(Keys.NUM_8) || heldKey(Keys.NUM_9);
        boolean down = heldKey(Keys.NUM_1) || heldKey(Keys.NUM_2) || heldKey(Keys.NUM_3);
        orders.mapX = (right ? 1 : 0) - (left ? 1 : 0);
        orders.mapZ = (up ? 1 : 0) - (down ? 1 : 0);
        orders.mapCentre = heldKey(Keys.NUM_5);
    }

    private void tapOrders() {
        orders.toggleView = tap(Keys.NUM_ENTER);
        orders.nextCrosshair = tap(Keys.NUM_DOT);
        orders.toggleLights = tap(Keys.F1 + 3);
        orders.toggleQuality = tap(Keys.F1 + 5);
        orders.toggleSimpleWalls = tap(Keys.F1 + 7);
        if (tap(Keys.of('K'))) {
            mouseOn = false;
            mouseInverted = true;
            orders.message = "Input: Keyboard Only";
        }
        if (tap(Keys.of('J'))) {
            mouseOn = false;
            mouseInverted = true;
            orders.message = "Input: Joystick";
        }
        if (tap(Keys.of('M'))) {
            mouseOn = true;
            mouseInverted = !mouseInverted;
            orders.message = mouseInverted ? "Input: Mouse (Inverted) and Keyboard"
                    : "Input: Mouse and Keyboard";
        }
    }

    private boolean down(int action) {
        return heldKey(options.key(action));
    }

    private boolean heldKey(int code) {
        return held.get(code) || struck.get(code);
    }

    private boolean tap(int code) {
        return struck.get(code);
    }

    private boolean tap(Button b) {
        return (padStruck & b.bit()) != 0;
    }
}
