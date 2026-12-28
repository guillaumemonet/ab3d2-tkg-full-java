package ab3d2.full.render;

import ab3d2.full.Fixed;
import ab3d2.full.level.ShadeTable;

/**
 * La carte : les murs deja vus, tires en traits par-dessus l'image, et le joueur au milieu.
 *
 * <p>Elle tourne avec le regard. Ses points sont ceux que {@link View} vient de tourner pour le
 * decor : l'abscisse laterale donne la colonne et la profondeur la ligne, sans perspective. Il
 * faut donc la dessiner APRES la scene, avec la vue de la meme image.
 *
 * <p>Son milieu est celui de la vue, meme quand le joueur leve les yeux : l'horizon n'y est pour
 * rien.
 *
 * <p>Les reglages (zoom, decalage, translucidite) sont a part des murs vus ({@link SeenWalls}) :
 * ils survivent au changement de niveau si l'appelant garde l'objet, comme dans le jeu.
 */
public final class AutoMap {

    /** Les couleurs des traits. */
    private static final int WALL_PEN = 255;
    private static final int DOOR_PEN = 254;
    private static final int ARROW_PEN = 250;

    /** En translucide, un trait change la teinte de ce qu'il couvre : ou lire la nouvelle. */
    private static final int WALL_TINT = 25 * ShadeTable.ROW;
    private static final int DOOR_TINT = 27 * ShadeTable.ROW;

    /** Le plus loin qu'on recule. Zero est le plus pres : chaque cran divise l'echelle par deux. */
    private static final int MAX_ZOOM = 7;

    /** En plein ecran les largeurs sont reduites aux trois cinquiemes, comme la vue. */
    private static final int FULL_SCREEN_SCALE = 1229;
    private static final int FULL_SCREEN_SHIFT = 11;

    private int zoom = 3;
    private int offsetX;
    private int offsetZ;
    private boolean transparent;

    /** Les deux bouts du trait en cours. */
    private final int[] xs = new int[2];
    private final int[] ys = new int[2];

    // ===== les reglages =====

    /** S'approche d'un cran. */
    public void zoomIn() {
        zoom = Math.max(0, zoom - 1);
    }

    /** Recule d'un cran. */
    public void zoomOut() {
        zoom = Math.min(MAX_ZOOM, zoom + 1);
    }

    /**
     * Promene le regard sur la carte. Le pas grandit avec le recul : a
     * l'ecran il fait toujours quatre lignes.
     *
     * @param dx vers la droite si positif, vers la gauche si negatif, zero pour ne pas bouger
     * @param dz vers le haut de l'ecran (devant le joueur) si positif, vers le bas si negatif
     */
    public void scroll(int dx, int dz) {
        int step = 4 << zoom;
        // Seize bits seulement : a force de defiler, la carte fait le tour.
        offsetX = (short) (offsetX - Integer.signum(dx) * step);
        offsetZ = (short) (offsetZ - Integer.signum(dz) * step);
    }

    /** Ramene la carte sur le joueur. */
    public void centre() {
        offsetX = 0;
        offsetZ = 0;
    }

    /** Traits pleins, ou translucides. */
    public void toggleTransparent() {
        transparent = !transparent;
    }

    public int zoom() {
        return zoom;
    }

    public int offsetX() {
        return offsetX;
    }

    public int offsetZ() {
        return offsetZ;
    }

    public boolean transparent() {
        return transparent;
    }

    // ===== le dessin =====

    /**
     * Dessine la carte par-dessus l'image.
     *
     * @param view la vue qui a servi a peindre cette image
     */
    public void draw(SeenWalls seen, View view, ShadeTable shades, Screen screen) {
        int tint = WALL_TINT;
        for (int at = 0; at < seen.size(); at++) {
            SeenWalls.Kind kind = seen.kind(at);
            if (kind == SeenWalls.Kind.UNSEEN) {
                continue;
            }
            boolean door = kind == SeenWalls.Kind.DOOR;
            tint = door ? DOOR_TINT : WALL_TINT;
            int left = seen.leftPoint(at);
            int right = seen.rightPoint(at);
            segment(mapX(view, left), mapY(view, left), mapX(view, right), mapY(view, right),
                    door ? DOOR_PEN : WALL_PEN, tint, view, shades, screen);
        }
        // Le joueur : un chevron pointe vers le haut. En translucide il n'a pas de teinte a lui
        // et garde celle du dernier mur.
        for (int side = -64; side <= 64; side += 128) {
            segment(offsetX, -offsetZ - 32, offsetX + side, -offsetZ, ARROW_PEN, tint,
                    view, shades, screen);
        }
    }

    private int mapX(View view, int point) {
        return (view.rotX(point) >> 7) + offsetX;
    }

    /** Ce qui est devant va vers le haut. */
    private int mapY(View view, int point) {
        return -(view.rotZ(point) + offsetZ);
    }

    /** Met un trait a l'echelle, le coupe aux bords de la vue et le tire. */
    private void segment(int x1, int y1, int x2, int y2, int pen, int tint, View view,
            ShadeTable shades, Screen screen) {
        xs[0] = column(x1, view);
        xs[1] = column(x2, view);
        ys[0] = (short) y1 >> zoom;
        ys[1] = (short) y2 >> zoom;
        if (!clip(xs, ys, view.rightX())) {
            return;
        }
        int middle = view.height() / 2;
        ys[0] = (short) (ys[0] + middle);
        ys[1] = (short) (ys[1] + middle);
        if (clip(ys, xs, view.height())) {
            line(pen, tint, shades, screen);
        }
    }

    private int column(int x, View view) {
        int scaled = (short) x;
        if (view.fullScreen()) {
            scaled = scaled * FULL_SCREEN_SCALE >> FULL_SCREEN_SHIFT;
        }
        return (short) ((scaled >> zoom) + view.centreX());
    }

    /**
     * Coupe le trait entre zero et {@code limit} sur un axe.
     *
     * @param along  les deux bouts sur l'axe de la coupe
     * @param across les deux bouts sur l'autre, qui suivent en proportion
     * @return faux s'il n'en reste rien
     */
    private static boolean clip(int[] along, int[] across, int limit) {
        for (int end = 0; end < 2; end++) {
            if (along[end] < 0 && !cut(along, across, end, 0)) {
                return false;
            }
        }
        for (int end = 0; end < 2; end++) {
            if (along[end] >= limit && !cut(along, across, end, limit - 1)) {
                return false;
            }
        }
        return true;
    }

    /** Ramene un bout sur le bord qu'il depasse ; faux si l'autre bout le depasse aussi. */
    private static boolean cut(int[] along, int[] across, int end, int edge) {
        int other = 1 - end;
        boolean low = along[end] < edge;
        if (low ? along[other] < edge : along[other] > edge) {
            return false;
        }
        int excess = along[end] - edge;
        int span = (short) (low ? along[other] - along[end] : along[end] - along[other]);
        if (span <= 0) {
            return false;                              // un bout a fait le tour des seize bits
        }
        int slope = (short) (across[other] - across[end]);
        int shift = Fixed.div(slope * excess, span);
        across[end] = (short) (low ? across[end] - shift : across[end] + shift);
        along[end] = edge;
        return true;
    }

    /** Tire le trait, du haut vers le bas. */
    private void line(int pen, int tint, ShadeTable shades, Screen screen) {
        if (ys[0] == ys[1] && xs[0] == xs[1]) {
            return;                                    // un point seul ne se tire pas
        }
        int from = ys[1] < ys[0] ? 1 : 0;
        int at = screen.line(ys[from]) + xs[from];
        int dx = xs[1 - from] - xs[from];
        int dy = ys[1 - from] - ys[from];
        int width = Math.abs(dx);
        int sideways = dx < 0 ? -1 : 1;

        // On avance toujours sur le grand axe, et sur le petit quand l'erreur est epuisee.
        boolean steep = dy > width;
        int length = steep ? dy : width;
        int drift = steep ? width : dy;
        int onward = steep ? Screen.WIDTH : sideways;
        int aside = steep ? sideways : Screen.WIDTH;

        byte[] pixels = screen.pixels();
        byte[] colours = shades.bytes();
        int left = length;
        for (int i = 0; i <= length; i++) {
            pixels[at] = transparent ? colours[tint + (pixels[at] & 0xFF)] : (byte) pen;
            at += onward;
            left -= drift;
            if (left <= 0) {
                left += length;
                at += aside;
            }
        }
    }
}
