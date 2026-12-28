package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.render.Hud;
import fr.eloane.ab3d2.full.render.Screen;
import fr.eloane.ab3d2.full.render.Shimmer;
import fr.eloane.ab3d2.full.render.View;

/**
 * L'ECRAN MONTRE : la vue, posee dans la bordure, et le tableau de bord.
 *
 * <p>La grande vue couvre deux cent trente-deux lignes. La vue reduite est encadree par la
 * bordure. La dematerialisation ne deforme que la vue, jamais le tableau de bord.
 */
final class Display {

    private static final int FULL_LINES = 232;

    /** Le coin de la vue reduite. */
    private static final int SMALL_X = 64;
    private static final int SMALL_Y = 20;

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
     * @param step le pas de la dematerialisation, ou -1 si l'image est nette
     */
    void compose(Screen rendered, View view, int step) {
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
    }
}
