package fr.eloane.ab3d2.full.intro;

/**
 * L'eclat de la lumiere : un carre texture qui tourne sur lui-meme, plus petit quand la lumiere
 * s'eloigne, et qui ne fait qu'eclaircir ce qu'il recouvre.
 */
final class Flare {

    private static final int SPRITE = 64;
    private static final int WIDTH = FloorView.WIDTH;
    private static final int HEIGHT = FloorView.HEIGHT;

    private final IntroTables tables;
    private final int[] sprite = new int[SPRITE * SPRITE];

    /** Les deux bords du carre, ligne par ligne : colonne et point du dessin. */
    private final Side left = new Side();
    private final Side right = new Side();

    /** L'angle, en 1024es de tour. */
    private int angle;

    Flare(IntroTables tables) {
        this.tables = tables;
        int[] shades = tables.flarePalette;
        for (int y = 0; y < SPRITE; y++) {
            for (int x = 0; x < SPRITE; x++) {
                int distance = (int) Math.sqrt((x - 31) * (x - 31) + (y - 31) * (y - 31));
                sprite[y * SPRITE + x] = shades[Math.max(0, shades.length - 1 - distance)]
                        & IntroImage.SIX_BITS;
            }
        }
    }

    /** Un bord : pour chaque ligne, x, u et v. */
    private static final class Side {
        final int[] x = new int[HEIGHT];
        final int[] u = new int[HEIGHT];
        final int[] v = new int[HEIGHT];
    }

    private record Corner(int x, int y, int u, int v) {
    }

    /** Pose l'eclat sur l'image du sol, a la place de la lumiere. */
    void render(int[] out, IntroScript script) {
        int distance = 129 - (byte) (script.lightRow() - 64);
        int x = -(byte) script.lightColumn() * 200 / distance + WIDTH;
        int y = 640 / distance;
        int depth = distance * 8 + 113;
        int sine = tables.sine(angle >> 1) >> 4;
        int cosine = tables.sine((angle >> 1) + 128) >> 4;
        angle += 17;

        int last = SPRITE - 1;
        Corner[] corners = {
            corner(-128, -128, 0, 0, sine, cosine, depth, x, y),
            corner(128, -128, last, 0, sine, cosine, depth, x, y),
            corner(128, 128, last, last, sine, cosine, depth, x, y),
            corner(-128, 128, 0, last, sine, cosine, depth, x, y)};
        int top = HEIGHT;
        int bottom = 0;
        for (int i = 0; i < 4; i++) {
            Corner a = corners[i];
            Corner b = corners[i + 1 & 3];
            top = Math.min(top, a.y());
            bottom = Math.max(bottom, a.y());
            if (a.y() < b.y()) {                        // les bords droits descendent
                edge(a, b, right);
            } else if (a.y() > b.y()) {
                edge(b, a, left);
            }
        }
        for (int line = Math.max(0, top); line < Math.min(HEIGHT, bottom); line++) {
            line(out, line);
        }
    }

    private static Corner corner(int dx, int dy, int u, int v, int sine, int cosine,
                                 int depth, int x, int y) {
        // Le sol a des pixels deux fois plus larges que hauts.
        return new Corner((dx * cosine - dy * sine) / depth + x >> 1,
                (dy * cosine + dx * sine) / depth + y, u, v);
    }

    /** Note un bord, de son sommet haut a son sommet bas, sur les lignes de l'image. */
    private void edge(Corner from, Corner to, Side side) {
        int lines = to.y() - from.y();
        int hidden = Math.max(0, -from.y());
        int first = from.y() + hidden;
        int last = Math.min(to.y(), HEIGHT);
        boolean isLeft = side == left;

        int step = step(from.x(), to.x(), lines, isLeft);
        int x = advance(HALF + from.x(), times(step, hidden), isLeft);
        for (int y = first; y < last; y++) {
            side.x[y] = (short) x;
            x = advance(x, step, isLeft);
        }
        texture(side.u, from.u(), step(from.u(), to.u(), lines, isLeft), first, last, hidden, isLeft);
        texture(side.v, from.v(), step(from.v(), to.v(), lines, isLeft), first, last, hidden, isLeft);
    }

    private static void texture(int[] column, int from, int step, int first, int last, int hidden,
                                boolean isLeft) {
        // Les lignes cachees au-dessus de l'image sont sautees d'un coup, et l'original y oublie
        // la retenue de la fraction : le dessin glisse d'un point quand l'eclat touche le haut.
        int skipped = times(step, hidden);
        int at = HALF + from + (isLeft ? -skipped : skipped);
        for (int y = first; y < last; y++) {
            column[y] = (short) at;
            at = advance(at, step, isLeft);
        }
    }

    // LES NOMBRES A VIRGULE DES BORDS. L'entier est dans le mot BAS et la fraction dans le mot
    // haut : la retenue de la fraction se reporte a la main sur l'entier, mais celle de l'entier
    // tombe dans la fraction. L'erreur est d'un 65536e, et pourtant elle se voit : les pentes
    // tombent souvent juste sur un pixel. Le bord gauche soustrait, le droit ajoute.

    /** Une demi-unite, dans la fraction. */
    private static final int HALF = 0x80000000;

    /** Le pas par ligne, calcule a 1/256e pres. */
    private static int step(int from, int to, int lines, boolean isLeft) {
        int perLine = (isLeft ? from - to : to - from) * 256 / lines;
        return Integer.rotateLeft(perLine << 8, 16);
    }

    private static int times(int step, int count) {
        return Integer.rotateLeft(Integer.rotateLeft(step, 16) * count, 16);
    }

    private static int advance(int value, int step, boolean isLeft) {
        int next = isLeft ? value - step : value + step;
        int whole = next;
        if (isLeft && Integer.compareUnsigned(value, step) < 0) {
            whole--;
        } else if (!isLeft && Integer.compareUnsigned(next, value) < 0) {
            whole++;
        }
        return next & 0xFFFF0000 | whole & 0xFFFF;
    }

    private void line(int[] out, int y) {
        int from = left.x[y];
        int to = right.x[y];
        int width = to - from;
        if (width <= 0) {
            return;
        }
        // u et v avancent dans un seul entier, u dans le mot haut, chacun en 8.8 : la retenue de
        // v deborde sur u, d'un 256e de point, et cela se voit au bord du dessin.
        int start = left.u[y] << 16 | left.v[y];
        int across = start - (right.u[y] << 16 | right.v[y]);
        int uStep = (across >> 16) * 256 / width;
        int vStep = (short) across * 256 / width;
        int uv = (start << 8) + 0x00800080;
        int hidden = Math.max(0, -from);
        uv -= vStep * hidden & 0xFFFF;
        uv -= uStep * hidden << 16;
        int step = uStep << 16 | vStep & 0xFFFF;
        for (int x = from + hidden; x <= Math.min(to, WIDTH - 1); x++) {
            int at = y * WIDTH + x;
            int u = uv >>> 24;
            if (u < SPRITE) {                           // au-dela, le dessin est noir
                out[at] = brightest(out[at], sprite[(uv >> 8 & 255) * SPRITE + u]);
            }
            uv -= step;
        }
    }

    private static int brightest(int a, int b) {
        return Math.max(a & 0xFF0000, b & 0xFF0000) | Math.max(a & 0xFF00, b & 0xFF00)
                | Math.max(a & 0xFF, b & 0xFF);
    }
}
