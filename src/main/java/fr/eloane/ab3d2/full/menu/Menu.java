package fr.eloane.ab3d2.full.menu;

/**
 * Un menu ouvert, et le curseur qui s'y promene. Il avance d'une image par appel, et boucle dans
 * les deux sens.
 *
 * <p>Le curseur n'est pas un sprite mais un caractere de la police : on l'efface en ecrivant un
 * espace a son ancienne place. Il brule donc comme le reste du texte.
 */
public final class Menu {

    /** Ou en est le menu. */
    public enum State {
        /** Le texte n'est pas encore pose. */
        OPENING,
        /** On attend un choix. */
        WAITING,
        /** Un item vient d'etre choisi. */
        CHOSEN
    }

    /** Les images d'attente avant d'ecrire le texte : le feu du menu precedent s'eteint. */
    private static final int OPEN_DELAY = 35;

    /** Les dessins du curseur, une fleche qui bat ; il en change une image sur deux. */
    private static final char[] CURSOR = {130, 129, 128, 127, 126, 125, 124, 123};

    /** Celui qui le remplace tant qu'on attend une touche : un bouton qui palpite. */
    private static final char[] BUTTON = {236, 236, 236, 236, 237, 237, 237, 237, 238, 238, 238, 238,
        239, 239, 239, 239, 238, 238, 238, 238, 237, 237, 237, 237};

    /** Celui d'une touche sans effet : il tourne quatre fois, puis la fleche revient. */
    private static final char[] WRONG = {240, 240, 241, 241, 242, 242, 243, 243};
    private static final int WRONG_STEPS = 4 * WRONG.length;

    private final MenuFire fire;
    private int wrongLeft;
    private char[] shape = CURSOR;

    private MenuDef def;
    private State state = State.WAITING;
    private int item;
    private int timer;
    private int cursorStep;
    private int chosen = -1;

    public Menu(MenuFire fire) {
        this.fire = fire;
    }

    /** Ouvre un menu, le curseur sur son premier item. */
    public void open(MenuDef d) {
        def = d;
        fire.clearText();
        timer = OPEN_DELAY;
        item = 0;
        state = State.OPENING;
        chosen = -1;
    }

    /** Le choix a ete traite sans changer de page : le curseur repart. */
    public void resume() {
        state = State.WAITING;
    }

    /** Le curseur devient un bouton tant que le menu attend une touche a affecter. */
    public void awaitKey(boolean on) {
        shape = on ? BUTTON : CURSOR;
        wrongLeft = 0;
        cursorStep = 0;
    }

    /** La touche frappee ne fait rien : le curseur le dit. */
    public void wrong() {
        shape = WRONG;
        cursorStep = 0;
        wrongLeft = WRONG_STEPS;
    }

    /** Une image pendant laquelle rien ne se choisit. */
    public void idle(boolean cursor) {
        fire.frame();
        animateCursor();
        if (cursor) {
            drawCursor();
        }
    }

    private void animateCursor() {
        if (fire.counter() % 2 != 0) {
            cursorStep = (cursorStep + 1) % shape.length;
            if (wrongLeft > 0 && --wrongLeft == 0) {
                shape = CURSOR;
                cursorStep = 0;
            }
        }
    }

    /** Reecrit le texte sans rien changer d'autre. */
    public void redraw() {
        if (def != null) {
            fire.print(def.text(), def.x, def.y);
        }
    }

    /**
     * Une image. Les commandes sont des appuis et non des etats : une touche tenue ne deplace le
     * curseur qu'une fois.
     */
    public void frame(boolean haut, boolean bas, boolean valider) {
        fire.frame();
        animateCursor();

        if (state == State.OPENING) {
            timer--;
            if (timer == 0) {
                redraw();
                state = State.WAITING;
                drawCursor();
            }
        } else if (state == State.WAITING) {
            if (valider) {
                chosen = item;
                state = State.CHOSEN;
            } else {
                if (haut) {
                    move(-1);
                } else if (bas) {
                    move(1);
                }
                drawCursor();
            }
        }
    }

    private void move(int by) {
        fire.print(" ", def.curX, cursorY());
        item = Math.floorMod(item + by, def.items);
    }

    private void drawCursor() {
        fire.print(String.valueOf(shape[cursorStep]), def.curX, cursorY());
    }

    private int cursorY() {
        return def.curY + item * def.spread;
    }

    /** L'item sous le curseur. */
    public int selection() {
        return item;
    }

    public State state() {
        return state;
    }

    /** L'item choisi, ou -1 si rien ne l'a ete. */
    public int chosen() {
        return chosen;
    }

    /** Le menu ouvert. */
    public MenuDef def() {
        return def;
    }
}
