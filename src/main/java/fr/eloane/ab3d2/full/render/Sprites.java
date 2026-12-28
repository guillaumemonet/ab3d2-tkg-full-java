package fr.eloane.ab3d2.full.render;

import java.util.Arrays;
import java.util.List;

/**
 * Le tri des choses : lesquelles dessiner dans ce secteur, et dans quel ordre.
 *
 * <p>Le rendu n'a pas de tampon de profondeur. Les choses se peignent donc de la plus loin a la
 * plus proche, chacune recouvrant la precedente — et c'est tout ce que fait cette classe :
 * elle range, elle ne dessine rien.
 *
 * <h2>Une table de quatre-vingts cases, et pas une de plus</h2>
 *
 * <p>Le rangement se fait par insertion dans une table FIXE. Chaque chose retenue y trouve sa
 * place, tout ce qui suit glisse d'un cran, et ce qui depasse tombe. Comme la table est rangee
 * de la plus loin a la plus proche, ce qui tombe est la case du bout, c'est-a-dire la chose la
 * plus PROCHE — celle qu'on aurait le plus de raisons de voir. Au-dela de quatre-vingts choses
 * dans un secteur, c'est donc le premier plan qui disparait, pas l'arriere-plan.
 *
 * <p>Le dessin s'arrete a la premiere profondeur NEGATIVE, celle des cases vides. Une chose
 * derriere l'oeil se range donc avant elles et coupe la liste : elle n'est pas dessinee.
 *
 * <p>Quand la fenetre de decoupage est vide ou large d'un seul pixel, rien n'est a dessiner et la
 * table garde ce qu'un secteur precedent y avait mis.
 *
 * <h2>Les egalites</h2>
 *
 * <p>L'insertion s'arrete a la premiere case dont la profondeur est INFERIEURE OU EGALE. A
 * profondeur egale, la chose qui arrive se place donc AVANT celle qui etait la : elle se
 * dessine en premier, et l'autre lui passe dessus. C'est l'ordre de la table des entites qui
 * tranche, et il le fait a l'envers de ce qu'on attendrait.
 */
public final class Sprites {

    /** Combien de choses la table peut en porter. */
    public static final int SLOTS = 80;

    /** La profondeur d'une case vide. */
    private static final int EMPTY = -32767;

    private final int[] depth = new int[SLOTS];
    private final int[] which = new int[SLOTS];
    private int count;
    private int dropped;
    private int overrun;

    /** Combien de choses sont a dessiner, dans l'ordre. */
    public int count() {
        return count;
    }

    /** Le rang, dans la table des entites, de la {@code i}-eme chose a dessiner. */
    public int at(int i) {
        return which[i];
    }

    /** La profondeur de la {@code i}-eme chose a dessiner. */
    public int depth(int i) {
        return depth[i];
    }

    /** La table entiere, cases vides comprises : {profondeur, rang}. */
    public int slotDepth(int i) {
        return depth[i];
    }

    /** Le rang range dans la case {@code i}, qu'elle serve ou non. */
    public int slotWhich(int i) {
        return which[i];
    }

    /** Combien de choses ont ete chassees du bout de la table depuis la remise a zero. */
    public int dropped() {
        return dropped;
    }

    /**
     * Combien de fois la recherche de place est sortie de la table.
     *
     * <p>Il faut pour cela une table pleine de profondeurs NEGATIVES. Le jeu ecrirait alors
     * au-dela de la table ; les seize niveaux publies n'y vont pas, avec dix-sept choses au plus
     * dans un meme secteur. On compte l'evenement plutot que de le reproduire.
     */
    public int overrun() {
        return overrun;
    }

    /** Remet a zero les deux comptes. */
    public void clearCounts() {
        dropped = 0;
        overrun = 0;
    }

    /**
     * Range les choses du secteur, de la plus loin a la plus proche.
     *
     * @param things    les choses, dans l'ordre du niveau
     * @param view      la rotation, qui donne la profondeur de chaque point
     * @param zone      le secteur en cours de dessin
     * @param upper     l'etage en cours, tel OCTET : zero ou deux cent cinquante-cinq
     * @param leftClip  le bord gauche de la fenetre
     * @param rightClip le bord droit
     */
    public void sort(List<ObjectView.Thing> things, ObjectView view, int zone, int upper,
            int leftClip, int rightClip) {
        count = 0;
        if (rightClip - leftClip - 1 <= 0) {
            return;
        }

        Arrays.fill(depth, EMPTY);
        Arrays.fill(which, 0);

        for (int rank = 0; rank < things.size(); rank++) {
            ObjectView.Thing t = things.get(rank);
            // Le secteur de DESSIN, pas le vrai ; et l'etage compare octet a octet.
            if (t.drawZone() != zone || ((t.upper() ^ upper) & 0xFF) != 0) {
                continue;
            }

            int z = view.rotZ(t.point());
            int at = 0;
            while (at < SLOTS && z < depth[at]) {
                at++;
            }
            if (depth[SLOTS - 1] != EMPTY) {
                dropped++;                             // la plus proche tombe du bout
            }

            // Le glissement a toujours lieu au moins une fois : quand la place est au bout ou
            // hors de la table, la derniere case prend quand meme celle d'avant.
            int from = Math.min(at, SLOTS - 2);
            System.arraycopy(depth, from, depth, from + 1, SLOTS - 1 - from);
            System.arraycopy(which, from, which, from + 1, SLOTS - 1 - from);
            if (at >= SLOTS) {
                overrun++;
                continue;
            }
            depth[at] = z;
            which[at] = rank;
        }

        while (count < SLOTS && depth[count] >= 0) {
            count++;
        }
    }
}
