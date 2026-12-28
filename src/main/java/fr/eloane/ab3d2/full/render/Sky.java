package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Backdrop;

/**
 * Le ciel : le fond que le rendu pose avant toute autre chose.
 *
 * <p>C'est la seule chose dessinee qui ne soit pas une surface du niveau. Elle n'a ni distance,
 * ni ombrage, ni decoupage, ni meme de projection : on recopie trois cent vingt colonnes de
 * l'image, l'une apres l'autre, et c'est tout. Ce qui viendra ensuite — murs, sols, objets —
 * la recouvrira partout ou le niveau est ferme ; ce qui reste visible est le ciel.
 *
 * <p>Deux choses seulement decident de ce qu'on voit :
 *
 * <ul>
 *   <li>l'ORIENTATION donne la colonne de depart. Elle est masquee a douze bits alors que le
 *       tour en compte treize : l'image fait DEUX tours pendant que le joueur en fait un. Six
 *       cent quarante-huit colonnes pour un demi-tour, et pas de bord — on reboucle sur la
 *       premiere ;</li>
 *   <li>l'HORIZON donne a la fois la hauteur dessinee, un peu plus que lui, et le decalage
 *       vertical dans l'image : le haut de l'ecran tombe sur la ligne {@code 240 - horizon} de
 *       la colonne. Le ciel descend donc exactement jusqu'a l'horizon, et pas plus bas.</li>
 * </ul>
 *
 * <h2>Le debordement d'une colonne sur l'autre</h2>
 *
 * <p>La boucle avance par groupes de QUATRE lignes et en fait {@code horizon/4 + 1}, soit
 * toujours un groupe de trop. Les dernieres lignes de chaque colonne de l'ecran viennent donc du
 * HAUT de la colonne suivante de l'image.
 *
 * <p>Pour la DERNIERE colonne de l'image, il n'y a pas de colonne suivante : la lecture sort de
 * l'image d'un a quatre octets. Rien ne definit ce que le jeu y trouve ; on y met zero, et on
 * COMPTE ces octets ({@link #offImage()}).
 */
public final class Sky {

    /** Combien de secteurs la table d'extinction peut en porter. */
    private static final int MAX_ZONES = 512;

    /** Le masque de l'orientation : douze bits, la ou le tour en compte treize. */
    private static final int ANGLE_MASK = 4095;

    private final Backdrop image;

    /**
     * Les secteurs ou le ciel ne se dessine pas.
     *
     * <p>Le jeu la remplit depuis un fichier {@code properties.dat} qu'aucun des seize niveaux
     * publies ne porte : elle reste donc vide.
     */
    private final boolean[] disabled = new boolean[MAX_ZONES];

    /** Combien d'octets ont ete lus hors de l'image depuis la derniere remise a zero. */
    private int offImage;

    public Sky(Backdrop image) {
        this.image = image;
    }

    /** Eteint ou rallume le ciel dans un secteur. */
    public void disable(int zone, boolean off) {
        disabled[zone] = off;
    }

    /** Combien d'octets ont ete lus hors de l'image. */
    public int offImage() {
        return offImage;
    }

    /** Remet ce compte a zero. */
    public void clearOffImage() {
        offImage = 0;
    }

    /**
     * Pose le ciel sur tout le haut de l'ecran.
     *
     * @param screen  le tampon
     * @param zone    le secteur ou se tient l'oeil — c'est lui qui peut eteindre le ciel
     * @param angle   l'orientation du joueur, sur un tour de huit mille cent quatre-vingt-douze
     * @param centreY l'horizon, en lignes depuis le haut de l'ecran
     * @param full    vrai en plein ecran, faux dans la vue encadree
     */
    public void draw(Screen screen, int zone, int angle, int centreY, boolean full) {
        if (disabled[zone]) {
            return;
        }

        // L'image fait un tour en 4096 pas d'angle.
        int column = ((angle & ANGLE_MASK) * Backdrop.WIDTH) >> 12;
        int from = column * Backdrop.HEIGHT;
        if (!full) {
            small(screen, from, centreY);
            return;
        }

        // Le haut de l'ecran tombe sur la ligne 240 - horizon de la colonne.
        int firstRow = Backdrop.HEIGHT - centreY;
        int at = from + firstRow;
        int end = Backdrop.WIDTH * Backdrop.HEIGHT;
        int rows = ((centreY >> 2) + 1) * 4;

        byte[] pixels = screen.pixels();
        for (int x = 0; x < Screen.WIDTH; x++) {
            int to = x;
            for (int row = 0; row < rows; row++) {
                pixels[to] = (byte) imageByte(at + row);
                to += Screen.WIDTH;
            }
            at += Backdrop.HEIGHT;
            if (at >= end) {
                at = firstRow;
            }
        }
    }

    /**
     * Le ciel de la vue encadree, qui n'est pas le meme dessin a une echelle pres.
     *
     * <p>En hauteur, il lit SIX octets par groupe de quatre lignes et saute le premier de chaque
     * trio : deux tiers, le rapport des cent soixante lignes de la vue encadree aux deux cent
     * quarante du plein ecran. L'horizon est recule d'une fois et demie lui-meme.
     *
     * <p>En largeur, la colonne suivante est prise a une, une, puis deux colonnes de la
     * precedente : quatre colonnes de l'image pour trois de l'ecran. La vue encadree montre donc
     * MOINS de ciel que le plein ecran.
     */
    private void small(Screen screen, int from, int centreY) {
        int firstRow = Backdrop.HEIGHT - (centreY + (centreY >> 1));
        int at = from + firstRow;
        int end = Backdrop.WIDTH * Backdrop.HEIGHT;
        int groups = (centreY >> 2) + 1;

        byte[] pixels = screen.pixels();
        for (int x = 0; x < View.SMALL_WIDTH; x++) {
            int src = at;
            int to = x;
            for (int group = 0; group < groups; group++) {
                pixels[to] = (byte) imageByte(src + 1);
                pixels[to + Screen.WIDTH] = (byte) imageByte(src + 2);
                pixels[to + Screen.WIDTH * 2] = (byte) imageByte(src + 4);
                pixels[to + Screen.WIDTH * 3] = (byte) imageByte(src + 5);
                src += 6;
                to += Screen.WIDTH * 4;
            }
            at += x % 3 == 2 ? Backdrop.HEIGHT * 2 : Backdrop.HEIGHT;
            if (at >= end) {
                at = firstRow;
            }
        }
    }

    /** L'octet de l'image, zero — et compte — quand la lecture sort de l'image. */
    private int imageByte(int i) {
        int b = image.at(i);
        if (b < 0) {
            offImage++;
            return 0;
        }
        return b;
    }
}
