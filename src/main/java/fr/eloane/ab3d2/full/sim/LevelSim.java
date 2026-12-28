package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.level.Level;

import java.util.List;

/**
 * L'etat VIVANT d'un niveau pour la simulation : ce que la collision lit et ce que les portes et
 * les ascenseurs deplacent.
 *
 * <p>Les aretes sont rangees en tableaux par numero global, les zones par identifiant.
 * {@link #edgeFlags} est le point de rendez-vous des portes : {@link Move} y pose le bit de qui
 * touche l'arete, {@link Anims} le lit puis le desarme.
 */
public final class LevelSim {

    /** Origine et vecteur de chaque arete. */
    public final int[] edgeX, edgeZ, edgeDx, edgeDz;
    /** Zone de l'autre cote de l'arete ; negatif : mur plein. */
    public final int[] edgeJoin;
    /** Longueur de l'arete : le diviseur qui ramene un produit croise a une distance. */
    public final int[] edgeW5;
    /** Normale de l'arete, dont la collision ecarte le mur. */
    public final int[] edgeB12, edgeB13;
    /** Qui a touche l'arete depuis la derniere image, un bit par sorte de visiteur. */
    public final int[] edgeFlags;
    /** Zones par identifiant ({@code null} pour un identifiant inutilise). */
    public final Zone[] zones;

    /** Une zone. Les hauteurs sont en Y vers le BAS : le sol est au-dessus du plafond en valeur. */
    public static final class Zone {
        public int floorH, roofH, upperFloorH, upperRoofH;
        /** Niveau de l'eau. */
        public int water;
        /** Type de sol, en bas et a l'etage : bruit de pas et degats. */
        public int floorNoise, upperFloorNoise;
        /** Bruits d'ambiance possibles, un bit par bruit, en bas et a l'etage. */
        public int backSfxMask, upperBackSfxMask;
        /** Zone et point d'arrivee du teleporteur ; zone negative : pas de teleporteur. */
        public int telZone, telX, telZ;
        /** Numeros d'aretes ; -1 ferme un groupe (le premier est le contour), -2 la liste. */
        public int[] edgeList;
    }

    private LevelSim(int n, Zone[] zones) {
        edgeX = new int[n];
        edgeZ = new int[n];
        edgeDx = new int[n];
        edgeDz = new int[n];
        edgeJoin = new int[n];
        edgeW5 = new int[n];
        edgeB12 = new int[n];
        edgeB13 = new int[n];
        edgeFlags = new int[n];
        this.zones = zones;
    }

    public static LevelSim of(Level lvl) {
        int maxId = 0;
        for (Level.Zone z : lvl.zones()) {
            maxId = Math.max(maxId, z.id());
        }
        Zone[] zones = new Zone[maxId + 1];
        for (Level.Zone src : lvl.zones()) {
            Zone z = new Zone();
            z.floorH = src.floor();
            z.roofH = src.ceiling();
            z.upperFloorH = src.upperFloor();
            z.upperRoofH = src.upperCeiling();
            z.water = src.water();
            z.floorNoise = src.floorSound();
            z.upperFloorNoise = src.upperFloorSound();
            z.backSfxMask = src.ambientSoundMask();
            z.upperBackSfxMask = src.upperAmbientSoundMask();
            z.telZone = src.teleportZone();
            z.telX = src.teleportX();
            z.telZ = src.teleportZ();
            List<Integer> raw = src.edgeList();
            z.edgeList = new int[raw.size()];
            for (int i = 0; i < z.edgeList.length; i++) {
                z.edgeList[i] = raw.get(i);
            }
            zones[src.id()] = z;
        }

        List<Level.Edge> edges = lvl.edges();
        LevelSim sim = new LevelSim(edges.size(), zones);
        for (int i = 0; i < edges.size(); i++) {
            Level.Edge e = edges.get(i);
            sim.edgeX[i] = e.x();
            sim.edgeZ[i] = e.z();
            sim.edgeDx[i] = e.dx();
            sim.edgeDz[i] = e.dz();
            sim.edgeJoin[i] = e.joinZone();
            sim.edgeW5[i] = e.divider();
            sim.edgeB12[i] = e.normalX();
            sim.edgeB13[i] = e.normalZ();
        }
        return sim;
    }
}
