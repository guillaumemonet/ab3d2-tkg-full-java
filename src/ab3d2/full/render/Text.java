package ab3d2.full.render;

/**
 * Le TEXTE a l'ecran : la police des messages, et l'espacement qui la rend proportionnelle.
 *
 * <p>La police est la plus simple qui soit — deux cent cinquante-six glyphes de huit sur huit,
 * un BIT par pixel, huit octets par glyphe — et tout le soin est
 * ailleurs, dans une table de deux cent cinquante-six octets qui donne, pour chaque code de
 * caractere, deux quartets :
 *
 * <ul>
 *   <li>le quartet HAUT : de combien avancer apres avoir pose le glyphe ;</li>
 *   <li>le quartet BAS : de combien RECULER avant de le poser.</li>
 * </ul>
 *
 * <p>C'est cette paire, et elle seule, qui fait la police proportionnelle : le glyphe reste
 * dessine dans sa case de huit, mais on le pose decale a gauche et on avance d'autant moins.
 * Un {@code i} avance de trois, un {@code A} de six.
 */
public final class Text {

    /** La hauteur d'un glyphe. */
    public static final int CHAR_H = 8;

    /** La largeur de la case d'un glyphe. */
    public static final int CHAR_W = 8;

    /** La marge laissee au bord de l'ecran. */
    public static final int MARGIN = 4;

    /** L'interligne. */
    public static final int LINE_SPACING = 2;

    private final byte[] font;
    private final byte[] spacing;

    /**
     * @param font    huit octets par code de caractere
     * @param spacing un octet par code de caractere
     */
    public Text(byte[] font, byte[] spacing) {
        if (font.length < 256 * CHAR_H || spacing.length < 256) {
            throw new IllegalArgumentException("police ou espacement tronques");
        }
        this.font = font;
        this.spacing = spacing;
    }

    /**
     * Vrai si le caractere se dessine.
     *
     * <p>Le jeu suppose le jeu de caracteres latin de l'Amiga : tout ce qui est au-dessus de
     * cent soixante est une lettre accentuee, et se dessine.
     */
    public static boolean printable(int charCode) {
        return (charCode > 0x20 && charCode < 0x7F) || charCode > 0xA0;
    }

    /** De combien ce caractere fait avancer. */
    public int advance(int charCode) {
        return (spacing[charCode & 0xFF] & 0xFF) >>> 4;
    }

    /** La largeur qu'occupera ce texte. */
    public int width(String texte, int maxLen) {
        int largeur = 0;
        for (int i = 0; i < texte.length() && i < maxLen; i++) {
            int c = texte.charAt(i) & 0xFF;
            if (c == 0) {
                break;
            }
            largeur += advance(c);
        }
        return largeur;
    }

    /**
     * Combien de caracteres tiennent dans une largeur donnee.
     *
     * <p>C'est ce qui coupe un texte long en lignes. Deux soins, et c'est tout ce qui separe
     * cette routine d'un simple compte :
     *
     * <ul>
     *   <li>elle ne coupe pas un MOT : si le caractere ou l'on s'arrete se dessine, on recule
     *       jusqu'apres le dernier qui ne se dessinait pas — l'espace ;</li>
     *   <li>elle ne laisse pas d'espace en TETE du morceau suivant.</li>
     * </ul>
     *
     * @param curseur un tableau d'un element : en entree le rang du premier caractere, en
     *                sortie celui du morceau suivant, ou moins un s'il n'y en a plus
     * @param texte   le texte entier
     * @param reste   combien de caracteres restent a placer
     * @param largeur la largeur disponible, en pixels
     * @return combien de caracteres tiennent
     */
    public int split(int[] curseur, String texte, int reste, int largeur) {
        // Le raccourci : au pire, chaque caractere prend une case pleine.
        if (reste * CHAR_W <= largeur) {
            curseur[0] = -1;
            return reste;
        }
        int depart = curseur[0];
        int at = depart;
        int dernierBlanc = -1;
        int pris = 0;
        int c = 0;
        while (reste != 0 && pris < largeur) {
            c = charAt(texte, at);
            if (c == 0) {
                break;
            }
            if (!printable(c)) {
                dernierBlanc = at;
            }
            pris += advance(c);
            reste--;
            at++;
        }
        if (pris > largeur) {                          // le dernier depasse : on le rend
            at--;
            c = charAt(texte, at);
            reste++;
        }
        if (dernierBlanc >= 0 && reste > 1 && printable(c)) {
            at = dernierBlanc + 1;                     // on ne coupe pas le mot
        }
        int tient = at - depart;
        boolean fini = c == 0 || reste == 0;
        if (!fini) {
            while (reste > 0 && !printable(charAt(texte, at))) {
                at++;
                reste--;
            }
        }
        curseur[0] = fini ? -1 : at;
        return tient;
    }

    /** Le code du caractere, ou zero passe la fin du texte. */
    private static int charAt(String texte, int at) {
        return at < texte.length() ? texte.charAt(at) & 0xFF : 0;
    }

    /**
     * Pose une ligne de texte en police proportionnelle.
     *
     * @param dst    le tampon d'ecran, un octet par pixel
     * @param span   la distance d'une ligne a la suivante
     * @param maxLen combien de caracteres au plus
     * @param texte  la ligne
     * @param x      ou commencer
     * @param y      sur quelle ligne
     * @param pen    le rang de palette a poser
     * @return le rang du caractere suivant, ou moins un si la ligne a ete posee en entier
     */
    public int prop(byte[] dst, int span, int maxLen, String texte, int x, int y, int pen) {
        int at = span * y + x;
        for (int i = 0; ; i++) {
            int c = charAt(texte, i);
            if (c == 0) {
                return -1;
            }
            // Le caractere est deja consomme quand la place manque : une ligne tronquee
            // reprend apres lui, pas sur lui.
            if (i >= maxLen) {
                return i + 1;
            }
            int glyphSpacing = spacing[c] & 0xFF;
            if (printable(c)) {
                glyph(dst, at - (glyphSpacing & 0xF), span, c, pen);
            }
            at += glyphSpacing >>> 4;
        }
    }

    /** Pose un glyphe, et SEULEMENT ses pixels allumes : le fond reste ce qu'il etait. */
    private void glyph(byte[] dst, int at, int span, int charCode, int pen) {
        int glyphAt = charCode * CHAR_H;
        int marge = spacing[charCode] & 0x7;
        int largeur = ((spacing[charCode] & 0xFF) >>> 4) - 1;
        // Une largeur nulle ne borne rien : le glyphe se dessine jusqu'au bout de sa case.
        int fin = largeur > 0 ? Math.min(CHAR_W, marge + largeur) : CHAR_W;
        for (int ligne = 0; ligne < CHAR_H; ligne++) {
            int bits = font[glyphAt + ligne] & 0xFF;
            for (int p = marge; p < fin; p++) {
                if ((bits & (128 >>> p)) != 0) {
                    dst[at + p] = (byte) pen;
                }
            }
            at += span;
        }
    }
}
