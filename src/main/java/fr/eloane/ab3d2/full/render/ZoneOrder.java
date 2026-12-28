package fr.eloane.ab3d2.full.render;

import fr.eloane.ab3d2.full.level.Level;

import java.util.Arrays;
import java.util.List;

/**
 * Dans quel ordre dessiner les secteurs visibles.
 *
 * <p>Le jeu n'a pas de tampon de profondeur : il peint du plus loin au plus pres et laisse le
 * dernier trait recouvrir le precedent. Tout repose donc sur cet ordre, et une seule paire mal
 * classee se voit aussitot — une piece lointaine passant par-dessus un mur proche.
 *
 * <p>Le tri ne compare pas des distances, il compare des COTES. Deux secteurs voisins partagent
 * une arete ; savoir lequel est devant revient a savoir de quel cote de cette arete se tient le
 * joueur, ce qu'un produit en croix donne. On part de l'ordre ou le niveau donne les secteurs,
 * et l'on deplace dans une liste doublement chainee ceux qui sont mal places, en remontant la
 * liste depuis sa derniere entree. Au plus cent et une passes : c'est une limite, pas une
 * garantie de convergence.
 *
 * <p>L'ordre ne depend QUE de la position du joueur, jamais de son angle. Comme en 1996
 * ({@code OrderZones}, exe $408e3a), on trie a CHAQUE image.
 */
public final class ZoneOrder {

    /** Le rang de la derniere passe qu'on s'autorise avant d'arreter de reordonner. */
    private static final int MAX_PASSES = 100;

    // La liste chainee. Une case par ENTREE ; la case 0 est une sentinelle qui ferme la liste.
    private int[] prev = new int[0];
    private int[] zoneOf = new int[0];
    private int[] next = new int[0];

    /** Le masque de travail, une case par SECTEUR, parti de celui de son entree PVS. */
    private int[] mask = new int[0];

    private int[] order = new int[0];
    private int count;

    /**
     * Les secteurs visibles, du plus PRES au plus LOIN — le secteur du joueur en tete.
     *
     * <p>C'est l'ordre dans lequel le jeu range sa table. Pour peindre, il la parcourt a
     * l'envers : voir {@link #drawOrder()}.
     */
    public int[] order() {
        return Arrays.copyOf(order, count);
    }

    /**
     * Les secteurs dans l'ordre ou il faut les DESSINER : du plus loin au plus pres.
     *
     * <p>Sans tampon de profondeur, c'est le dernier trait qui gagne ; on commence donc par le
     * fond.
     */
    public int[] drawOrder() {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = order[count - 1 - i];
        }
        return out;
    }

    /** Combien de secteurs l'ordre courant compte. */
    public int count() {
        return count;
    }

    /** Sans effet : le tri se refait a chaque appel, comme en 1996. */
    public void reset() {
    }

    /**
     * Trie les secteurs visibles depuis celui ou se tient le joueur.
     *
     * @param from le secteur ou se tient le joueur : c'est SA liste de secteurs visibles qu'on
     *             trie
     */
    public void update(Level level, Level.Zone from, int playerX, int playerZ) {
        List<Level.Visible> visible = from.visible();
        int n = visible.size();
        int zones = level.zones().size() + 2;
        if (mask.length < zones) {
            mask = new int[zones];
        }
        if (prev.length < n + 2) {
            prev = new int[n + 2];
            zoneOf = new int[n + 2];
            next = new int[n + 2];
            order = new int[n + 2];
        }

        // Chaque secteur visible apporte son masque de depart.
        for (Level.Visible v : visible) {
            if (v.zone() >= 0 && v.zone() < zones) {
                mask[v.zone()] = v.orderMask();
            }
        }

        // La liste de depart suit l'ordre ou le niveau donne les secteurs. La case 0 ne porte
        // aucun secteur : elle sert de tete.
        for (int i = 0; i < n; i++) {
            int slot = i + 1;
            zoneOf[slot] = visible.get(i).zone();
            prev[slot] = slot - 1;
            next[slot] = slot + 1;
        }
        if (n > 0) {
            next[n] = -1;
        }
        prev[0] = -1;
        zoneOf[0] = -1;
        next[0] = 1;

        // On remonte la liste depuis la DERNIERE entree, en reclassant chacune par rapport a
        // ses voisines. Les liens changeant sous nos pas, le parcours lui-meme est mouvant.
        int at = n;
        for (int pass = 0; pass <= MAX_PASSES && prev[at] >= 0; pass++) {
            int here = at;
            at = prev[here];
            int zone = zoneOf[here];
            mask[zone] = insert(level, here, zone, mask[zone], playerX, playerZ);
        }

        // On aplatit la chaine, du plus pres au plus loin.
        count = 0;
        for (int cursor = next[0]; cursor >= 0 && count < order.length; cursor = next[cursor]) {
            order[count++] = zoneOf[cursor];
        }
    }

    /**
     * Reclasse les voisines d'un secteur par rapport a lui.
     *
     * <p>On passe en revue ses aretes. Celles qui ferment le decor ne menent nulle part ; les
     * autres donnent une voisine. <b>Trois bits du masque</b> sont reserves a chaque arete : le
     * premier dit que l'arete compte, et les deux suivants gardent ce qui a deja ete tranche,
     * pour ne pas refaire le produit en croix a chaque passe.
     */
    private int insert(Level level, int here, int zone, int bits, int playerX, int playerZ) {
        int counts = 0;
        for (int edgeIndex : level.zones().get(zone).edgeList()) {
            if (edgeIndex < 0) {
                break;
            }
            // Le decalage reboucle sur trente-deux : au-dela de dix aretes, les bits se partagent.
            int countsBit = 1 << counts;
            int decidedBit = 1 << (counts + 1);
            int inFrontBit = 1 << (counts + 2);
            counts += 3;

            Level.Edge edge = level.edges().get(edgeIndex);
            if (edge.joinZone() < 0 || (bits & countsBit) == 0) {
                continue;                              // l'arete ferme le decor, ou ne compte pas
            }
            if ((bits & decidedBit) == 0) {
                // De quel cote de l'arete est le joueur ?
                bits |= decidedBit;
                int dx = (short) (playerX - edge.x());
                int dz = (short) (playerZ - edge.z());
                if (dx * edge.dz() - dz * edge.dx() > 0) {
                    bits |= inFrontBit;
                } else {
                    continue;
                }
            }
            if ((bits & inFrontBit) != 0) {
                moveBefore(here, edge.joinZone());
            }
        }
        return bits;
    }

    /**
     * Fait passer le secteur courant DEVANT une voisine mal placee.
     *
     * <p>On ne cherche la fautive que du cote LOINTAIN de la liste, celui qu'on a deja parcouru :
     * si elle n'y est pas, c'est qu'elle est deja assez pres et le tri n'a rien a faire. Sinon
     * on detache le secteur courant et on le raccroche juste avant elle.
     */
    private void moveBefore(int here, int target) {
        int offender = prev[here];
        while (offender >= 0 && zoneOf[offender] != target) {
            offender = prev[offender];
        }
        if (offender < 0) {
            return;
        }

        // On detache le courant.
        int before = prev[here];
        int after = next[here];
        next[before] = after;
        if (after >= 0) {
            prev[after] = before;
        }

        // On le raccroche juste avant la fautive.
        int beforeOffender = prev[offender];
        prev[here] = beforeOffender;
        next[here] = offender;
        next[beforeOffender] = here;
        prev[offender] = here;
    }
}
