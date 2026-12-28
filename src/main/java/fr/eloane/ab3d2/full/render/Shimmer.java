package fr.eloane.ab3d2.full.render;

/**
 * La DEMATERIALISATION : l'image qui se delite quand le joueur se teleporte, ou quand il
 * atteint la sortie du niveau.
 *
 * <p>C'est l'effet le moins couteux du jeu, et le plus malin. Il ne calcule rien : il REGARDE
 * l'image de travers. Une table de decalages, lue au fil de l'image, dit pour chaque groupe de
 * huit pixels ou aller chercher ses couleurs. A la premiere image les decalages sont presque
 * nuls et l'on voit l'image telle quelle ; a la huitieme ils sont larges et il ne reste qu'une
 * bouillie de la bonne couleur moyenne.
 *
 * <p>La table ({@code shimmerfile}, huit mille cent quatre-vingt-douze octets) tient HUIT blocs
 * de mille vingt-quatre. L'indice d'image choisit le bloc ; dans le bloc, chaque groupe de huit
 * pixels consomme SIX octets — deux pour le decalage des quatre premiers pixels, quatre pour
 * celui des quatre suivants, dont seuls les deux derniers comptent.
 *
 * <p>Les decalages sont relatifs au groupe courant, pas au debut de la ligne. Et la position dans
 * la table s'enroule a la fin de chaque LIGNE, pas a la fin du bloc.
 */
public final class Shimmer {

    /** Le nombre de pas de l'effet : la table en porte autant de blocs. */
    public static final int FRAMES = 8;

    /** La taille d'un bloc de la table, en octets. */
    private static final int BLOCK = 1024;

    /** Les pixels traites ensemble : quatre d'un cote, quatre de l'autre. */
    private static final int GROUP = 8;

    /** Ce qu'un groupe consomme dans la table, en octets. */
    private static final int PER_GROUP = 6;

    /** L'enroulement de la position dans le bloc, a chaque fin de ligne. */
    private static final int LINE_WRAP = 0x1FE;

    private final byte[] table;
    private final byte[] work = new byte[Screen.WIDTH * Screen.HEIGHT];

    /** @param table le contenu de {@code shimmerfile} */
    public Shimmer(byte[] table) {
        this.table = table;
    }

    /**
     * L'image regardee de travers.
     *
     * @param src   l'ecran tel qu'il vient d'etre peint
     * @param frame le pas de l'effet, de zero (presque net) a sept (illisible)
     * @return un tampon interne, reutilise d'une image a l'autre
     */
    public byte[] apply(byte[] src, int frame) {
        int block = Math.max(0, Math.min(FRAMES - 1, frame)) * BLOCK;
        int pos = 0;
        for (int y = 0; y < Screen.HEIGHT; y++) {
            int line = y * Screen.WIDTH;
            for (int to = line; to < line + Screen.WIDTH; to += GROUP) {
                int firstHalf = to + offset(block + pos);
                int secondHalf = to + 4 + offset(block + pos + 4);
                pos += PER_GROUP;
                for (int i = 0; i < 4; i++) {
                    work[to + i] = src[clamp(firstHalf + i)];
                    work[to + 4 + i] = src[clamp(secondHalf + i)];
                }
            }
            pos &= LINE_WRAP;
        }
        return work;
    }

    /** Un decalage de la table, sur seize bits signes. */
    private int offset(int at) {
        if (at < 0 || at + 1 >= table.length) {
            return 0;
        }
        return (short) (((table[at] & 0xFF) << 8) | (table[at + 1] & 0xFF));
    }

    /**
     * Un decalage peut sortir de l'ecran, et le jeu s'en moque : il lirait la memoire d'a cote.
     * Ici on borne, faute de pouvoir lire ailleurs — l'image en est indiscernable, puisque les
     * pixels concernes sont ceux des bords et qu'ils sont deja brouilles.
     */
    private static int clamp(int i) {
        if (i < 0) {
            return 0;
        }
        return i >= Screen.WIDTH * Screen.HEIGHT ? Screen.WIDTH * Screen.HEIGHT - 1 : i;
    }
}
