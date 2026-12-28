package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Fixed;
import fr.eloane.ab3d2.full.level.Level;

import java.util.List;

/**
 * Ligne de vue : ce qui decide si un monstre voit le joueur, et si un souffle atteint sa cible.
 *
 * <p>Trois etages :
 * <ol>
 *   <li>meme zone : vu, sauf si l'un est a l'etage et l'autre en bas ;</li>
 *   <li>la zone cible doit etre dans la liste des zones POTENTIELLEMENT VISIBLES de la zone de
 *       depart, et le segment doit passer entre les points de decoupe du portail ;</li>
 *   <li>marche de zone en zone le long du segment : a chaque arete traversee on calcule la
 *       HAUTEUR de croisement et on verifie qu'elle passe entre sol et plafond des deux cotes.
 *       C'est ce test qui cache un monstre derriere une marche ou sous un plafond bas.</li>
 * </ol>
 */
public final class Los {

    /** Nombre de zones au-dela duquel la marche renonce. */
    private static final int MAX_ZONES = 64;

    private final LevelSim lvl;
    private final int[] ptX, ptZ;
    /** Zones potentiellement visibles depuis chaque zone, et decoupe du portail pour chacune. */
    private final int[][] pvsZone;
    private final Level.Clip[][] pvsClip;

    // Entrees.
    public int viewerX, viewerZ, viewerY, viewerZone;
    public int targetX, targetZ, targetY, targetZone;
    public boolean viewerTop, targetTop;
    /** Resultat. */
    public boolean canSee;

    /** Hauteur a laquelle le segment franchit l'arete rendue par {@link #findWayOut}. */
    private int crossHeight;

    public Los(LevelSim lvl, Level data) {
        this.lvl = lvl;
        List<Level.Point> pts = data.points();
        ptX = new int[pts.size()];
        ptZ = new int[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            ptX[i] = pts.get(i).x();
            ptZ[i] = pts.get(i).z();
        }
        pvsZone = new int[lvl.zones.length][];
        pvsClip = new Level.Clip[lvl.zones.length][];
        for (Level.Zone z : data.zones()) {
            List<Level.Visible> visible = z.visible();
            int[] zones = new int[visible.size()];
            Level.Clip[] clips = new Level.Clip[visible.size()];
            for (int i = 0; i < zones.length; i++) {
                zones[i] = visible.get(i).zone();
                clips[i] = visible.get(i).clip();
            }
            pvsZone[z.id()] = zones;
            pvsClip[z.id()] = clips;
        }
    }

    /** Pose {@link #canSee}. */
    public void canItBeSeen() {
        canSee = compute();
    }

    private boolean compute() {
        if (viewerZone < 0 || targetZone < 0 || viewerZone >= lvl.zones.length
                || targetZone >= lvl.zones.length) {
            return false;
        }
        if (viewerZone == targetZone) {
            return viewerTop == targetTop;
        }
        int rank = visibleRank();
        if (rank < 0) {
            return false;
        }
        int dirX = (short) (targetX - viewerX);
        int dirZ = (short) (targetZ - viewerZ);
        return insidePortal(pvsClip[viewerZone][rank], dirX, dirZ) && walkZones(dirX, dirZ);
    }

    /** Rang de la zone cible dans la liste des zones visibles depuis la notre, ou -1. */
    private int visibleRank() {
        int[] zones = pvsZone[viewerZone];
        if (zones != null) {
            for (int i = 0; i < zones.length; i++) {
                if (zones[i] == targetZone) {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * De quel cote du regard se trouve un point : positif d'un cote, negatif de l'autre. Les
     * ecarts bouclent sur seize bits.
     */
    private int side(int x, int z, int dirX, int dirZ) {
        return (short) (z - viewerZ) * dirX - (short) (x - viewerX) * dirZ;
    }

    /** Le regard passe-t-il entre les points de decoupe du portail ? */
    private boolean insidePortal(Level.Clip clip, int dirX, int dirZ) {
        if (clip == null) {
            return true;
        }
        for (int p : clip.left()) {
            if (side(ptX[p], ptZ[p], dirX, dirZ) <= 0) {
                return false;
            }
        }
        for (int p : clip.right()) {
            if (side(ptX[p], ptZ[p], dirX, dirZ) >= 0) {
                return false;
            }
        }
        return true;
    }

    /** Suit le regard de zone en zone, en verifiant a chaque passage qu'il passe en hauteur. */
    private boolean walkZones(int dirX, int dirZ) {
        int dirY = (short) (targetY - viewerY);
        int zone = viewerZone;
        boolean top = viewerTop;
        for (int n = 0; n < MAX_ZONES; n++) {
            LevelSim.Zone from = lvl.zones[zone];
            int next = findWayOut(from, dirX, dirZ, dirY);
            if (next < 0 || next >= lvl.zones.length || lvl.zones[next] == null) {
                return false;
            }
            int h = crossHeight;
            int roof = top ? from.upperRoofH : from.roofH;
            int floor = top ? from.upperFloorH : from.floorH;
            if (h < roof || h > floor) {
                return false;
            }

            // On entre dans la zone voisine, en bas ou a l'etage.
            LevelSim.Zone to = lvl.zones[next];
            if (h > to.floorH) {
                return false;
            }
            top = h <= to.roofH;
            if (top && (h > to.upperFloorH || h < to.upperRoofH)) {
                return false;
            }
            zone = next;
            if (zone == targetZone) {
                return targetTop == top;
            }
        }
        return false;
    }

    /**
     * La zone ou le regard sort de {@code zone}, ou une valeur negative s'il bute sur un mur
     * plein. Pose {@link #crossHeight}.
     */
    private int findWayOut(LevelSim.Zone zone, int dirX, int dirZ, int dirY) {
        for (int edge : zone.edgeList) {
            if (edge < 0) {
                return -1;                             // tout le contour est vu
            }
            int x = lvl.edgeX[edge];
            int z = lvl.edgeZ[edge];
            if (side(x, z, dirX, dirZ) > 0
                    && side(x + lvl.edgeDx[edge], z + lvl.edgeDz[edge], dirX, dirZ) < 0) {
                crossHeight = heightAt(edge, dirY);
                return lvl.edgeJoin[edge];
            }
        }
        return -1;
    }

    /** Hauteur a laquelle le regard franchit cette arete, en unites de zone. */
    private int heightAt(int edge, int dirY) {
        int x = lvl.edgeX[edge];
        int z = lvl.edgeZ[edge];
        int dx = lvl.edgeDx[edge];
        int dz = lvl.edgeDz[edge];
        int length = lvl.edgeW5[edge];
        int beyond = (short) (targetZ - z) * dx - (short) (targetX - x) * dz;
        int before = (short) (viewerX - x) * dz - (short) (viewerZ - z) * dx;
        int targetDist = Fixed.div(beyond, length);
        int viewerDist = Fixed.div(before, length);
        int total = (short) (targetDist + viewerDist);
        int rise = total == 0 ? viewerDist : Fixed.div((short) viewerDist * dirY, total);
        return (short) (rise + viewerY) << 7;
    }
}
