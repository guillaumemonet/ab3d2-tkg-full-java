package ab3d2.full.menu;

import java.util.Arrays;

/**
 * L'ecran du menu : un fond qui defile, un feu, et le texte qui le nourrit.
 *
 * <p>Trois calques superposes. Le rang d'un pixel dans la palette ({@link MenuPalette}) les reunit :
 * deux bits de fond, trois de feu, trois de texte.
 *
 * <p>Le feu n'est pas un automate. A chaque pas, chacun de ses trois bits vaut
 *
 * <pre>un bit du texte, ou (le feu de la ligne du dessous et du bruit)</pre>
 *
 * <p>Le texte brule donc parce que les lettres SONT la source du feu, les flammes montent parce
 * qu'on lit une ligne plus bas, et elles vacillent parce que la source se decale d'un pixel a
 * gauche puis a droite et que ses trois bits s'echangent. Cinquante etincelles, qui courent sur
 * des figures de Lissajous, l'allument aussi sur leur passage.
 */
public final class MenuFire {

    /** La taille de l'ecran du menu. */
    public static final int WIDTH = 320;
    public static final int HEIGHT = 256;
    private static final int PIXELS = WIDTH * HEIGHT;

    /** Le bruit : de quoi couvrir l'ecran depuis n'importe quelle fenetre. */
    private static final int NOISE_BYTES = PIXELS / 8 + 8192;
    /** Le depart d'une fenetre de bruit, en octets : pair, et borne a la marge ci-dessus. */
    private static final int WINDOW_MASK = 8190;

    /** L'atlas de la police : onze rangees de vingt glyphes de seize pixels sur seize. */
    private static final int GLYPH = 16;
    private static final int GLYPHS_PER_ROW = WIDTH / GLYPH;
    private static final int GLYPHS = GLYPHS_PER_ROW * 11;
    /** Une ligne de texte descend de vingt pixels : quatre d'air sous chaque glyphe. */
    private static final int LINE = 20;

    /** Les credits : la ligne ou ils se posent, et leur hauteur. */
    private static final int CREDITS_TOP = 32;
    private static final int CREDITS_HEIGHT = 192;

    private static final int SPARKS = 50;
    /** Quatre phases par etincelle : deux en X, deux en Y. */
    private static final int PHASES = 4;

    /** Le decalage horizontal de la source, pas apres pas. */
    private static final int[] DRIFT = {-1, 1, 0, 0};
    /** Quand la source se decale a gauche, elle n'atteint pas les premiers pixels de l'ecran. */
    private static final int UNFED = 15;
    /** Au bout de douze pas, les decalages et l'echange des bits reviennent ensemble. */
    private static final int CYCLE = 12;

    // Les calques, un octet par pixel.
    private final byte[] background;
    private final byte[] fire = new byte[PIXELS];
    /** Le texte, plus une case : au dernier pixel, la source deborde d'un cran. */
    private final byte[] text = new byte[PIXELS + 1];

    /** Le bruit, zero ou un par pixel. */
    private final byte[] noise = makeNoise();
    /** L'atlas de la police, trois bits par pixel. */
    private final byte[] font;

    /** Un tour de sinus en 512 pas, d'amplitude 1023. */
    private final short[] sines;
    private final int[] phases = new int[SPARKS * PHASES];

    private int noisePosition;
    private int step;
    private long counter;

    /**
     * @param background deux bits par pixel, 320 sur 256, un plan apres l'autre
     * @param font       trois bits par pixel, 320 sur 176, un plan apres l'autre
     * @param sines      le sinus des etincelles
     */
    public MenuFire(byte[] background, byte[] font, short[] sines) {
        this.background = merge(background, 2, PIXELS);
        this.font = merge(font, 3, GLYPHS * GLYPH * GLYPH);
        this.sines = sines;
    }

    /** Reunit des images d'un bit par pixel, rangees l'une apres l'autre, en une seule. */
    private static byte[] merge(byte[] planes, int count, int pixels) {
        byte[] out = new byte[pixels];
        for (int plane = 0; plane < count; plane++) {
            int from = plane * pixels;
            for (int i = 0; i < pixels; i++) {
                out[i] |= (byte) (bit(planes, from + i) << plane);
            }
        }
        return out;
    }

    /** Le pixel {@code i} d'une image d'un bit par pixel ; le bit haut est a gauche. */
    private static int bit(byte[] image, int i) {
        return image[i >> 3] >> 7 - (i & 7) & 1;
    }

    /**
     * La source de bruit : deux registres a decalage de seize bits, melanges en un octet, qui
     * echangent leurs roles a chaque tour. Toujours la meme graine, donc toujours le meme feu.
     */
    private static byte[] makeNoise() {
        byte[] out = new byte[NOISE_BYTES * 8];
        int a = 0x4C21;
        int b = 0x5442;
        for (int at = 0; at < out.length; at += 8) {
            a = shiftRegister(a);
            b = shiftRegister(b);
            int mixed = a | b | b >> 8;
            for (int i = 0; i < 8; i++) {
                out[at + i] = (byte) (mixed >> 7 - i & 1);
            }
            int swap = a;
            a = b;
            b = swap;
        }
        return out;
    }

    /** Un cran a droite ; la parite de quatre bits choisis entre par la gauche. */
    private static int shiftRegister(int v) {
        int parity = Integer.bitCount(v & 0b101101) & 1;
        return v >> 1 | parity << 15;
    }

    /** Une image du menu : le fond defile d'une ligne, et le feu avance une image sur deux. */
    public void frame() {
        counter++;
        if ((counter & 1) == 0) {
            burn();
        }
        sparks();
    }

    /** Un pas de feu. */
    private void burn() {
        // Le jeu ajoute ici la position du faisceau video, un hasard qu'on ne peut pas refaire.
        noisePosition += 0xA5 + (int) (counter & 0xFF);
        int window0 = nextWindow();
        int window1 = nextWindow();
        int window2 = nextWindow();

        int drift = DRIFT[step % DRIFT.length];
        step = (step + 1) % CYCLE;

        // Le pixel qui suit le dernier : le premier du bit suivant, puis du bruit.
        text[PIXELS] = (byte) (text[0] >> 1 | noise[0] << 2);
        int unfed = drift < 0 ? 1 : drift > 0 ? UNFED : 0;
        int turn = step % 3;

        for (int i = 0; i < PIXELS - WIDTH; i++) {
            int below = i + WIDTH;
            int source = i < unfed ? 0 : swapBits(text[below + drift], turn);
            int grain = noise[window0 + i] | noise[window1 + i] << 1 | noise[window2 + i] << 2;
            fire[i] = (byte) (source | fire[below] & grain);
        }
    }

    /** Fait tourner les trois bits d'un pixel de {@code by} rangs vers le bas. */
    private static int swapBits(int pixel, int by) {
        return (pixel | pixel << 3) >> by & 7;
    }

    /** Le depart, en pixels, de la prochaine fenetre de bruit. */
    private int nextWindow() {
        int window = noisePosition & WINDOW_MASK;
        noisePosition += 5;
        return window * 8;
    }

    /**
     * Allume chaque etincelle, puis avance ses phases : de deux a cinq pas chacune, une allure
     * propre tiree de la table des sinus elle-meme.
     */
    private void sparks() {
        for (int i = 0; i < phases.length; i += PHASES) {
            int x = (sine(phases[i]) + sine(phases[i + 2]) >> 4) + WIDTH / 2;
            int y = (sine(phases[i + 1]) + sine(phases[i + 3]) >> 4) + HEIGHT / 2;
            fire[y * WIDTH + x] = 7;
            for (int k = i; k < i + PHASES; k++) {
                phases[k] += (sines[k] & 3) + 2;
            }
        }
    }

    /** Le sinus d'une phase, qui compte en demi-pas de table. */
    private int sine(int phase) {
        return sines[phase >> 1 & sines.length - 1];
    }

    /** Quelle ligne du fond se trouve en haut de l'ecran. */
    public int scrollLine() {
        return (int) (counter % HEIGHT);
    }

    /** Combien d'images le menu a montrees. */
    public long counter() {
        return counter;
    }

    /** Efface le texte. */
    public void clearText() {
        Arrays.fill(text, (byte) 0);
    }

    /**
     * Ecrit une chaine.
     *
     * @param message les caracteres en dessous de l'espace vont a la ligne
     * @param column  l'abscisse, en huitaines de pixels
     * @param y       l'ordonnee, en pixels
     */
    public void print(String message, int column, int y) {
        int line = y * WIDTH + column * 8;
        int at = line;
        for (int i = 0; i < message.length(); i++) {
            int glyph = (message.charAt(i) & 0xFF) - ' ';
            if (glyph < 0) {
                line += LINE * WIDTH;
                at = line;
            } else {
                putGlyph(glyph, at);
                at += GLYPH;
            }
        }
    }

    private void putGlyph(int glyph, int at) {
        if (glyph >= GLYPHS) {
            return;
        }
        int from = glyph / GLYPHS_PER_ROW * GLYPH * WIDTH + glyph % GLYPHS_PER_ROW * GLYPH;
        for (int row = 0; row < GLYPH; row++) {
            if (at < 0 || at + GLYPH > PIXELS) {
                return;
            }
            System.arraycopy(font, from, text, at, GLYPH);
            from += WIDTH;
            at += WIDTH;
        }
    }

    /**
     * Pose l'image des credits a la place du texte : elle y brule comme lui.
     *
     * @param credits trois bits par pixel, 320 sur 192, un plan apres l'autre
     */
    public void putCredits(byte[] credits) {
        int size = CREDITS_HEIGHT * WIDTH;
        System.arraycopy(merge(credits, 3, size), 0, text, CREDITS_TOP * WIDTH, size);
    }

    /**
     * L'image, un octet par pixel.
     *
     * @param out 320 par 256 octets, chacun un rang de la palette du menu
     */
    public void composite(byte[] out) {
        int scroll = scrollLine() * WIDTH;
        for (int i = 0; i < PIXELS; i++) {
            out[i] = (byte) (background[(scroll + i) % PIXELS] | fire[i] << 2 | text[i] << 5);
        }
    }

    // Les calques, pour la verification.

    /** Le bruit, zero ou un par pixel. */
    public byte[] noise() {
        return noise.clone();
    }

    /** Le feu, trois bits par pixel. */
    public byte[] fire() {
        return fire.clone();
    }

    /** Le texte, trois bits par pixel. */
    public byte[] text() {
        return Arrays.copyOf(text, PIXELS);
    }

    /** Le fond, deux bits par pixel. */
    public byte[] background() {
        return background.clone();
    }
}
