package ab3d2.full.view;

import ab3d2.full.render.Hud;
import ab3d2.full.render.Screen;
import ab3d2.full.render.Shimmer;
import ab3d2.full.render.View;

/**
 * L'ECRAN MONTRE : la vue, posee dans la bordure, et le tableau de bord.
 *
 * <p>La grande vue couvre deux cent trente-deux lignes. La vue reduite est encadree par la
 * bordure, et les messages s'ecrivent alors dessous. La dematerialisation ne deforme que la vue,
 * jamais le tableau de bord.
 */
final class Display {

    private static final int FULL_LINES = 232;

    /** Le coin de la vue reduite. */
    private static final int SMALL_X = 64;
    private static final int SMALL_Y = 20;

    /** L'epaisseur de la bordure, et la zone des messages sous la vue reduite. */
    private static final int BORDER = 16;
    private static final int MESSAGES_Y = SMALL_Y + View.SMALL_HEIGHT;
    private static final int MESSAGES_END = Screen.HEIGHT - BORDER - 8;

    private final Hud hud;
    private final Shimmer shimmer;
    private final Screen shown = new Screen();

    Display(Hud hud, Shimmer shimmer) {
        this.hud = hud;
        this.shimmer = shimmer;
    }

    Screen shown() {
        return shown;
    }

    /**
     * Pose la vue a sa place.
     *
     * @param step     le pas de la dematerialisation, ou -1 si l'image est nette
     * @param messages les messages a ecrire sous la vue reduite, ou null s'il n'y en a pas
     */
    void compose(Screen rendered, View view, int step, MessageBoard messages) {
        byte[] from = step < 0 ? rendered.pixels() : shimmer.apply(rendered.pixels(), step);
        byte[] to = shown.pixels();
        if (view.fullScreen()) {
            System.arraycopy(from, 0, to, 0, FULL_LINES * Screen.WIDTH);
            return;
        }
        hud.reset(to, Screen.WIDTH);
        for (int y = 0; y < View.SMALL_HEIGHT; y++) {
            System.arraycopy(from, y * Screen.WIDTH, to,
                    (SMALL_Y + y) * Screen.WIDTH + SMALL_X, View.SMALL_WIDTH);
        }
        if (messages != null && messages.used()) {
            for (int y = MESSAGES_Y + MessageBoard.MARGIN; y <= MESSAGES_END; y++) {
                java.util.Arrays.fill(to, y * Screen.WIDTH + BORDER,
                        (y + 1) * Screen.WIDTH - BORDER, (byte) 0);
            }
            messages.draw(to, Screen.WIDTH, BORDER, MESSAGES_Y);
        }
    }
}
