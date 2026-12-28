package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.level.FloorTexture;
import fr.eloane.ab3d2.full.level.Level;
import fr.eloane.ab3d2.full.level.ShadeTable;
import fr.eloane.ab3d2.full.level.WaterFrames;

/**
 * La mise en couleurs d'un sol ou d'un plafond : d'une tranche d'ecran aux pixels.
 *
 * <p>Un mur peint une colonne et change d'ombrage a chaque pixel ; un sol peint une LIGNE, dont
 * tous les pixels sont a la meme distance : ni damier, ni table de pas.
 *
 * <p><b>Quatre tuiles dans le meme quadrillage.</b> Les seize textures de sol sont entrelacees
 * quatre par quatre, chacune occupant un octet sur quatre. Le rendu avance donc de quatre en
 * quatre, et le numero de tuile est un DEPLACEMENT dans le bloc.
 *
 * <p><b>Une position de texture en deux moities.</b> L'ordonnee occupe les seize bits hauts,
 * l'abscisse les bas, et les deux avancent d'une seule addition. Le masque {@code 0x3FFF3FFF},
 * applique a chaque pixel, les tient separees : chaque moitie garde six bits de partie entiere —
 * soixante-quatre texels, la largeur d'une tuile — et huit de fraction.
 *
 * <p><b>Un octet de texture EST un rang de palette.</b> L'eclairage se fait apres coup, en
 * choisissant une rangee de la {@link ShadeTable} : eclairer, ici, c'est traduire une palette
 * entiere par une autre.
 *
 * <p><b>L'eau ne se peint pas, elle se reflete.</b> Elle relit l'ECRAN, quelques lignes plus
 * loin, et repasse l'octet trouve par une rampe de miroitement. Il faut donc que le reste de la
 * scene soit deja dessine.
 */
public final class FlatPaint {

    /**
     * De combien la table d'ombrage avance par niveau de luminosite.
     *
     * <p>DEUX rangees, la ou le rendu interpole avance d'une seule. Le bloc en porte trente-deux :
     * le rendu plat n'atteint donc que seize niveaux, alors que sa luminosite monte jusqu'a
     * vingt-huit. Voir {@link #offTable()}.
     */
    private static final int STEP = 2 * ShadeTable.ROW;

    /** Le masque qui tient l'ordonnee et l'abscisse chacune dans ses seize bits. */
    private static final int BOTH = 0x3FFF3FFF;

    /**
     * La borne de la teinte de l'eau : dix paliers, du clair au sombre (exe $42d934-$42d946).
     */
    private static final int GLARE_MAX = 9 * 512;

    /** De combien de lignes le reflet est decale, au minimum. */
    private static final int LIFT = 4;

    private final Screen screen;

    private FloorTexture tiles;
    private ShadeTable shades;
    private int tile;

    // Ce que l'eau demande en plus : les images de l'ondulation, les compteurs qui les
    // animent, et la table de sinus qui dit de combien le reflet se decale.
    private WaterFrames ripples;
    private Water anim;
    private SinCos sinCos;

    private int offTable;

    public FlatPaint(Screen screen) {
        this.screen = screen;
    }

    /** De quoi peindre l'eau : les images de l'ondulation et ce qui les fait bouger. */
    public void water(WaterFrames ripples, Water anim, SinCos sinCos) {
        this.ripples = ripples;
        this.anim = anim;
        this.sinCos = sinCos;
    }

    /** La tuile dont les prochaines tranches sont faites. */
    public void flat(Level.Flat flat, FloorTexture tiles, ShadeTable shades) {
        this.tiles = tiles;
        this.shades = shades;
        this.tile = flat.tile();
    }

    /**
     * Combien de tranches ont ete abandonnees faute de pouvoir lire la table d'ombrage.
     *
     * <p>La luminosite d'une ligne va jusqu'a vingt-huit et le rendu plat saute une rangee sur
     * deux : au-dela de quinze, il lit APRES la table. Ce qui suit en memoire dans le jeu n'est
     * pas reproductible ; on compte au lieu d'inventer. Cela n'arrive qu'aux lignes les plus
     * lointaines, celles qui bordent l'horizon.
     */
    public int offTable() {
        return offTable;
    }

    /** Remet ce compte a zero. */
    public void clearOffTable() {
        offTable = 0;
    }

    /**
     * Peint une tranche d'EAU, et rend le nombre de pixels ecrits.
     *
     * <p>Aucune texture n'est lue : chaque pixel reprend celui qui est deja a l'ecran quelques
     * lignes plus loin, et le repasse par une rampe de miroitement. Deux choses decident de
     * cette rampe — la distance, et l'ondulation lue dans l'image en cours.
     *
     * <p>{@code null} quand le reflet irait chercher hors de l'image.
     */
    public Reflection paintWater(Flat.Span span, boolean above) {
        int distance = span.distance();

        // Le MIROITEMENT : plus la surface est loin, plus la rampe choisie est sombre, jusqu'a
        // une borne. La distance ne garde que ses bits hauts : c'est un escalier, pas une pente.
        int glare = Math.min((short) (((distance >> 2) & ~0xFF) * 2), GLARE_MAX);

        // De combien de LIGNES le reflet est decale. L'angle avance d'un battement a l'autre et
        // se melange a la distance : chaque ligne ondule a son propre rythme, et les lignes
        // lointaines ondulent moins, parce qu'on divise par leur distance.
        int wave = sinCos.sin((distance << 7) + anim.angle());
        int lines = (Fixed.div(wave, (short) (distance + 300)) >> 5) + LIFT;
        if (lines >= span.toBottom()) {
            lines = span.toBottom() - 1;
        }
        int lift = (short) ((above ? -lines : lines) * Screen.WIDTH);

        int width = span.width();
        byte[] pixels = screen.pixels();
        int to = screen.line(span.y()) + span.left();
        int uv = span.texture() + anim.offset();       // le premier pixel n'est pas masque
        int step = span.step();
        for (int n = 0; n < width; n++) {
            int at = texelIndex(uv);
            int ripple = ripples.word(anim.start() + at * 4);
            if (ripple < 0) {
                offTable++;
                return null;
            }
            uv = (uv + step) & BOTH;
            int from = to + lift;
            if (from < 0 || from >= pixels.length) {
                offTable++;
                return null;                           // le reflet sortirait de l'image
            }
            // La rangee vient de l'ondulation, la colonne de ce qui est DEJA a l'ecran.
            int row = (ripple * 2) & 0xFF00;
            int colour = shades.colour(ShadeTable.GLARE + glare + row + (pixels[from] & 0xFF));
            if (colour < 0) {
                offTable++;
                return null;
            }
            pixels[to++] = (byte) colour;
        }
        return new Reflection(glare, lift, width);
    }

    /**
     * Ce qu'une tranche d'eau a reflete, et ce qui l'a decide.
     *
     * @param glare  la rampe de miroitement que la distance a choisie, en octets
     * @param lift   de combien de pixels le reflet a ete pris plus loin dans le tampon
     * @param pixels combien de pixels ont ete ecrits
     */
    public record Reflection(int glare, int lift, int pixels) { }

    /**
     * Peint une tranche a l'ombrage INTERPOLE, et rend le nombre de pixels ecrits.
     *
     * <p>La rangee d'ombrage part de {@link Flat.Span#leftBright} et avance de
     * {@link Flat.Span#brightSpeed} a chaque pixel, en huit-huit, d'UNE rangee par niveau. C'est
     * la facon NORMALE de peindre un sol.
     */
    public int paintGouraud(Flat.Span span) {
        int width = span.width();
        byte[] pixels = screen.pixels();
        int to = screen.line(span.y()) + span.left();
        int uv = span.texture();
        int step = span.step();
        int bright = span.leftBright();
        int speed = span.brightSpeed();
        for (int n = 0; n < width; n++) {
            int at = texelIndex(uv);
            int texel = tiles.texel(tile + at * 4);
            if (texel < 0) {
                offTable++;
                return -1;
            }
            // La partie entiere de la luminosite est deja un deplacement de rangee en rangee.
            int colour = shades.colour(ShadeTable.FLOOR + (short) ((bright & 0xFF00) | texel));
            if (colour < 0) {
                offTable++;
                return -1;
            }
            pixels[to++] = (byte) colour;
            uv = (uv + step) & BOTH;
            bright += speed;
        }
        return width;
    }

    /**
     * Peint une tranche a l'ombrage PLAT, et rend le nombre de pixels ecrits.
     *
     * <p>{@code -1} quand la tranche n'a pas pu etre peinte, sa luminosite designant une
     * rangee qui n'existe pas.
     */
    public int paint(Flat.Span span) {
        int row = ShadeTable.FLOOR + STEP * span.bright();
        if (row < 0 || row + 255 >= shades.bytes().length) {
            offTable++;
            return -1;
        }
        int width = span.width();
        byte[] pixels = screen.pixels();
        int to = screen.line(span.y()) + span.left();
        int uv = span.texture();
        int step = span.step();
        for (int n = 0; n < width; n++) {
            int at = texelIndex(uv);
            int texel = tiles.texel(tile + at * 4);
            if (texel < 0) {
                offTable++;
                return -1;
            }
            pixels[to++] = (byte) shades.colour(row + texel);
            uv = (uv + step) & BOTH;
        }
        return width;
    }

    /** Les deux parties entieres d'une position de texture, accolees en un seul index. */
    private static int texelIndex(int uv) {
        return ((uv >>> 16) & 0xFF00) | ((uv >>> 8) & 0xFF);
    }
}
