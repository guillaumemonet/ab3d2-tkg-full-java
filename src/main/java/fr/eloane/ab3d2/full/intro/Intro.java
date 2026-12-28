package fr.eloane.ab3d2.full.intro;

import fr.eloane.ab3d2.full.Data;

import java.io.IOException;

/**
 * L'INTRO DE 1996 : la lumiere glisse sur un sol ou le titre est grave, sous les logos de Team17
 * et d'Ocean.
 *
 * <p>C'etait un programme a part, {@code intro.exe}, que la disquette de demarrage lancait avant
 * le jeu. Vingt-huit secondes : 1321 images, puis une seconde et demie de noir ou la musique
 * finit de resonner.
 *
 * <p>Comme les autres ecrans : une image par {@link #frame}, cinquante par seconde, et l'image
 * dans {@link #argb()}. Elle a plus de 256 couleurs : les pixels sont donc des couleurs, pas des
 * numeros de palette.
 */
public final class Intro {

    /** La musique part a la deuxieme image. */
    private static final int MUSIC_START = 2;

    /** Les images noires de la fin. */
    private static final int DARK = 75;

    private byte[] music;
    private IntroScript script;
    private FloorView floor;
    private Flare flare;
    private IntroImage image;

    /**
     * Les deux tampons du sol, a tour de role. Convertir le sol pour l'ecran prenait toute une
     * image : celle qu'on montre a donc ete dessinee deux images plus tot.
     */
    private final int[][] pages = new int[2][FloorView.WIDTH * FloorView.HEIGHT];

    private int age;
    private boolean running = true;
    private int dark;
    private boolean showing;

    /** Lit et prepare l'intro ; si la disquette ne la porte pas, il n'y a rien a montrer. */
    public Intro() {
        try {
            IntroTables tables = IntroTables.read(Data.media());
            music = ProRunner.toModule(tables.music);
            script = new IntroScript(tables);
            floor = new FloorView(tables);
            flare = new Flare(tables);
            image = new IntroImage(tables);
            showing = true;
        } catch (IOException e) {
            System.err.println("[intro] passee : " + e.getMessage());
        }
    }

    /** Vrai tant qu'il reste des images. */
    public boolean showing() {
        return showing;
    }

    /**
     * Une image de plus.
     *
     * @param skip le joueur veut passer : l'intro s'arrete aussitot
     * @return vrai si l'image est a montrer, faux quand l'intro est finie
     */
    public boolean frame(boolean skip) {
        if (skip || dark == DARK) {
            showing = false;
        }
        if (!showing) {
            return false;
        }
        age++;
        if (!running) {
            dark++;
            image.clear();
            return true;
        }
        running = script.advance();
        int[] page = pages[age & 1];
        image.compose(page, script.team17(), script.ocean());
        if (running) {
            floor.render(page, script);
            flare.render(page, script);
        }
        return true;
    }

    /** Vrai a l'image ou la musique doit partir. */
    public boolean musicStarts() {
        return age == MUSIC_START;
    }

    /** La musique, un module ProTracker (M.K.) ; {@code null} si l'intro manque. */
    public byte[] music() {
        return music;
    }

    public int width() {
        return IntroImage.WIDTH;
    }

    public int height() {
        return IntroImage.HEIGHT;
    }

    /** L'image, {@code 0xFFRRGGBB}, ligne par ligne ; le meme tableau d'une image a l'autre. */
    public int[] argb() {
        return image == null ? new int[IntroImage.WIDTH * IntroImage.HEIGHT] : image.argb();
    }
}
