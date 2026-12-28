package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Level;

/**
 * CE QU'UNE PORTE OU UN ASCENSEUR FAIT AUX MURS QU'IL EMPORTE.
 *
 * <p>Une porte du jeu n'est pas un objet qui glisse devant un trou : c'est un ensemble de PANS
 * DE MUR dont le moteur REECRIT les enregistrements, image apres image, pendant qu'elle
 * s'ouvre. Deux valeurs, pas une :
 *
 * <ul>
 *   <li>le <b>bas</b> du pan — c'est le battant qui
 *       remonte, et c'est ce qui ouvre le passage ;</li>
 *   <li>le <b>decalage vertical de sa texture</b> — base propre au
 *       pan moins la position courante, pour que le dessin de la porte MONTE AVEC ELLE au lieu
 *       de glisser dessus.</li>
 * </ul>
 *
 * <p>Le niveau est IMMUABLE : le dessin demande donc, pour chaque pan, la version que la
 * simulation vient d'arreter.
 */
public interface Deform {

    /**
     * Le pan tel qu'il faut le dessiner MAINTENANT.
     *
     * @return l'enregistrement du fichier si rien ne le deforme, une copie modifiee sinon
     */
    Level.Wall apply(Level.Wall wall);

    /**
     * La surface telle qu'il faut la dessiner MAINTENANT.
     *
     * <p>Une porte deplace son PLAFOND — le dessous du battant, celui qu'on voit passer
     * au-dessus de soi — et un ascenseur son PLANCHER. Sans cela, les cotes de la porte
     * montent et sa face reste en bas.
     */
    Level.Flat apply(Level.Flat flat);

    /** Rien ne bouge : c'est ce que voient les harnais et la prise d'image statique. */
    Deform NONE = new Deform() {
        @Override
        public Level.Wall apply(Level.Wall wall) {
            return wall;
        }

        @Override
        public Level.Flat apply(Level.Flat flat) {
            return flat;
        }
    };
}
