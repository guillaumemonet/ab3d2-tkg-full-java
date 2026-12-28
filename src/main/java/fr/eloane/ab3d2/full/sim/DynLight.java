package fr.eloane.ab3d2.full.sim;

/**
 * Point d'accroche des LUMIERES DYNAMIQUES.
 *
 * <p>Un projectile lumineux eclaire a chaque image de vol et pendant son explosion, un monstre a
 * torche eclaire a chaque passage de son IA. Le rendu, qui detient la table des luminosites,
 * fournit l'implementation ; {@code null} : niveau sans lumieres dynamiques.
 */
public interface DynLight {

    /**
     * Eclaire les points des zones potentiellement visibles depuis {@code zone}, en fonction de
     * leur distance de Manhattan a ({@code x},{@code z}) et de l'ecart de hauteur a
     * {@code brightY}.
     *
     * @param bright  l'intensite, NEGATIVE
     * @param brightY hauteur de la source, en unites longues
     */
    void brighten(int bright, int x, int z, int zone, int brightY);

    /** Comme {@link #brighten}, mais pondere par un CONE oriente selon {@code angle}. */
    void brightenAngle(int bright, int x, int z, int zone, int angle, int brightY);
}
