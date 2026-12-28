package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.VectorModel;

import java.util.Arrays;

/**
 * Quels morceaux d'un modele se dessinent, et dans quel ordre.
 *
 * <p>La pose porte un bit par partie : une partie eteinte est sautee. C'est ainsi qu'un canon
 * rentre dans sa tourelle sans que la geometrie change.
 *
 * <p>Un modele qui ne demande pas a etre trie se dessine dans l'ordre de sa liste. Les autres se
 * trient par distance DECROISSANTE, pour que le plus proche recouvre le plus lointain. La
 * distance est celle d'un point representatif de la partie, prise au carre : l'abscisse et la
 * hauteur ramenees de sept bits, la profondeur telle quelle. A distance egale, la derniere
 * arrivee passe devant dans la liste.
 *
 * <h2>Le point qui n'appartient pas au modele</h2>
 *
 * <p>Rien ne garantit que le point representatif soit l'un des points du modele. La GUEPE
 * designe, sur quatre de ses dix-sept parties, des rangs au-dela de ses quatre-vingt-neuf
 * points. Elle lit alors ce que l'objet precedent a laisse dans la table de travail : c'est
 * pourquoi {@link ModelPoints} n'efface jamais ses tables.
 */
public final class ModelParts {

    /** Combien de parties le tampon tient ; le plus gros modele en compte dix-neuf. */
    public static final int SLOTS = 32;

    /** La distance d'une place vide : NEGATIVE, elle ferme la liste. */
    private static final int EMPTY = 0x80000001;

    private final int[] distance = new int[SLOTS];
    private final int[] where = new int[SLOTS];
    private int count;
    private int overflow;
    private int beyondModel;

    /** Combien de parties sont a dessiner, dans l'ordre. */
    public int count() {
        return count;
    }

    /** La distance au carre de la partie de rang {@code i}, nulle si le modele ne trie pas. */
    public int distance(int i) {
        return distance[i];
    }

    /** Ou sont les faces de la partie de rang {@code i}. */
    public int where(int i) {
        return where[i];
    }

    /** Combien de fois le tampon a deborde ; le modele n'est alors pas dessine. */
    public int overflow() {
        return overflow;
    }

    /** Combien de parties ont designe un point qui n'appartient pas au modele. */
    public int beyondModel() {
        return beyondModel;
    }

    public void clearOverflow() {
        overflow = 0;
    }

    /**
     * Remplit et ordonne le tampon.
     *
     * @param model le modele
     * @param frame la pose, dont on lit les drapeaux de parties
     * @param pts   les points deja tournes : c'est d'eux que vient la distance
     * @return faux si le tampon a deborde
     */
    public boolean sort(VectorModel model, int frame, ModelPoints pts) {
        Arrays.fill(distance, EMPTY);
        Arrays.fill(where, 0);
        count = 0;
        int onOff = model.frames().get(frame).onOff();
        for (VectorModel.Part part : model.parts()) {
            boolean on = (onOff & 1) != 0;
            onOff >>>= 1;
            if (!on) {
                continue;
            }
            if (!model.sort()) {
                if (count >= SLOTS) {
                    overflow++;
                    return false;
                }
                distance[count] = 0;
                where[count] = part.at();
                count++;
                continue;
            }
            int point = part.pointIndex();
            if (point >= pts.count()) {
                beyondModel++;
            }
            if (point < 0 || point >= pts.capacity()) {
                overflow++;
                return false;
            }
            int x = (short) (pts.x3(point) >> 7);
            int y = (short) (pts.y3(point) >> 7);
            int z = pts.z3(point);
            int far = x * x + y * y + z * z;

            int at = 0;
            while (at < SLOTS && far < distance[at]) {
                at++;
            }
            if (at >= SLOTS) {
                overflow++;
                return false;
            }
            System.arraycopy(distance, at, distance, at + 1, SLOTS - 1 - at);
            System.arraycopy(where, at, where, at + 1, SLOTS - 1 - at);
            distance[at] = far;
            where[at] = part.at();
        }
        // La liste s'arrete a la premiere place restee vide.
        count = 0;
        while (count < SLOTS && distance[count] >= 0) {
            count++;
        }
        return true;
    }
}
