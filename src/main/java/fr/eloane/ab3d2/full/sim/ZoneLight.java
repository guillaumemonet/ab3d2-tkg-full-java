package fr.eloane.ab3d2.full.sim;

/**
 * L'eclairage vu par la BOUCLE : quand le refaire, et quand le faire clignoter.
 *
 * <p>{@link DynLight} dit comment une source ECRIT dans la table ; celle-ci dit quand la table
 * se refait. Intervertir les deux moments efface tout :
 *
 * <ul>
 *   <li>{@link #frame} refait les luminosites du secteur regarde et de son entourage DEPUIS LA
 *       TABLE DE DEPART. Elle s'appelle juste apres le deplacement du joueur et <b>avant</b>
 *       l'IA : c'est ce qui laisse les torches et les tirs ecrire par-dessus sans etre
 *       effaces ;</li>
 *   <li>{@link #tick} fait avancer les sept sequences de clignotement. Il ne touche pas la table
 *       de l'image en cours mais celle de DEPART, de sorte que son effet n'arrive qu'a l'image
 *       suivante. Il s'appelle apres les portes et les ascenseurs, <b>a chaque image</b>
 *       (exe $411736).</li>
 * </ul>
 *
 * <p>Un niveau peut se jouer sans : laisser le champ a {@code null} et rien ne clignote.
 */
public interface ZoneLight extends DynLight {

    /** Refait les luminosites vues depuis ce secteur. */
    void frame(int zone);

    /** Avance les sequences de clignotement. */
    void tick();
}
