package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.defs.Database;

/**
 * Ce qu'une chose MONTRE a l'image, pour le pas d'animation ou elle en est.
 *
 * <p>C'est le chainon entre la simulation et le dessin : le fichier de niveau ne dit ni la
 * feuille, ni l'image, ni les demi-tailles, c'est l'animation qui les remplit a chaque image.
 * Avancer au pas suivant est l'affaire de {@link fr.eloane.ab3d2.full.sim.ObjectRuntime}.
 *
 * <p>La definition de l'objet dit laquelle de trois formes il prend :
 *
 * <ul>
 *   <li><b>un sprite</b> : la feuille est le rang tel quel, les demi-tailles viennent du pas ;
 *   </li>
 *   <li><b>un modele</b> : les demi-tailles valent deux cent cinquante-cinq. Ce n'est pas une
 *       taille, c'est une MARQUE ;</li>
 *   <li><b>un miroitement</b> : le rang de feuille est NIE, et c'est a son bit de signe que le
 *       rendu le reconnait.</li>
 * </ul>
 *
 * @param sheet     le mot de feuille, tel que l'enregistrement le porte — negatif pour un
 *                  miroitement
 * @param flags     les drapeaux de dessin. Nuls pour une chose du decor, dont l'animation les
 *                  efface ; pour un MONSTRE ils portent l'image retournee et le type de dessin,
 *                  et c'est par eux que l'eclairage directionnel s'allume
 * @param frame     l'image dans la feuille
 * @param halfWidth la demi-largeur dans le monde, ou deux cent cinquante-cinq pour un modele
 * @param halfDepth la demi-hauteur dans le monde
 */
public record Appearance(int sheet, int flags, int frame, int halfWidth, int halfDepth) {

    /** La demi-largeur qui ne designe pas une taille mais un modele en trois dimensions. */
    public static final int VECTOR_MARK = 255;

    /** Le drapeau de l'image retournee, bit sept de l'octet de drapeaux. */
    public static final int FLIPPED = 0x80;

    /** Le type de dessin d'un modele, dans la definition de l'objet. */
    private static final int GFX_VECTOR = 1;

    /**
     * Ce qu'un pas d'animation donne a voir.
     *
     * @param pas  le pas ou la chose en est
     * @param gfxType ce que la definition de l'objet dit de son dessin : moins d'un pour un
     *                sprite, un pour un modele, plus d'un pour un miroitement
     */
    public static Appearance of(Database.AnimStep pas, int gfxType) {
        if (gfxType == GFX_VECTOR) {
            return new Appearance(pas.gfx() & 0xFF, 0, pas.frame(), VECTOR_MARK, VECTOR_MARK);
        }
        int sheet = gfxType < GFX_VECTOR ? pas.gfx() & 0xFF : -(byte) pas.gfx() & 0xFFFF;
        return new Appearance(sheet, 0, pas.frame(),
                (pas.word2() >>> 8) & 0xFF, pas.word2() & 0xFF);
    }

    /**
     * Ce qu'un MONSTRE donne a voir.
     *
     * <p>Les drapeaux repartent de zero a chaque image. Le type de dessin du monstre s'y ajoute,
     * et c'est lui seul qui envoie le sprite vers la boucle ECLAIREE. Un modele n'a pas de
     * taille : il a une marque.
     *
     * @param gfx    la feuille de l'image d'animation (son octet bas)
     * @param frame  l'image, deja diminuee de un par l'appelant
     * @param flip   vrai si l'image se dessine en miroir
     * @param word2  les demi-tailles de l'image d'animation, ignorees pour un modele
     * @param vecObj l'octet bas du type de dessin du monstre
     */
    public static Appearance ofAlien(int gfx, int frame, boolean flip, int word2, int vecObj) {
        int flags = flip ? FLIPPED : 0;
        if ((byte) vecObj == GFX_VECTOR) {
            return new Appearance(gfx & 0xFF, flags, frame & 0xFF, VECTOR_MARK, VECTOR_MARK);
        }
        if ((byte) vecObj > GFX_VECTOR) {
            flags |= vecObj & 0xFF;
        }
        return new Appearance(gfx & 0xFF, flags, frame & 0xFF,
                (word2 >>> 8) & 0xFF, word2 & 0xFF);
    }

    /** Vrai si ce n'est pas une image mais un modele en trois dimensions. */
    public boolean vector() {
        return halfWidth == VECTOR_MARK;
    }

    /** Vrai si c'est un halo, que le rendu dessine par une tout autre voie. */
    public boolean glare() {
        return (sheet & 0x8000) != 0;
    }
}
