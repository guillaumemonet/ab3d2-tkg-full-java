package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.level.Level;

import java.util.List;

/**
 * Navigation de l'IA : points de controle du niveau et tables de routage.
 *
 * <p>Le jeu ne cherche pas de chemin en cours de partie : chaque niveau embarque un maillage de
 * points de controle et DEUX tables precalculees « prochain saut », une a pied, une en vol, que
 * {@link #nextCPt} lit simplement.
 *
 * <p>Contient aussi {@link #rand}, le generateur du jeu : les monstres s'en servent pour choisir
 * une destination, donc son etat fait partie de la simulation.
 */
public final class Nav {

    /** Aucun chemin. */
    public static final int NO_WAY = 0x7f;

    /** Largeur d'une ligne de la table de routage, quel que soit le nombre de points. */
    private static final int ROW = 100;

    private final int[] cpX, cpZ, cpY;
    private final int[] walk, fly;
    /** Nombre de points de controle du niveau. */
    public final int count;
    /** Le dernier lien lu n'est utilisable qu'a vue. */
    public boolean onlySee;

    /** Etat du generateur, sur seize bits ; 234 est la graine d'origine. */
    private int rand1 = 234;

    public Nav(Level lvl) {
        List<Level.ControlPoint> pts = lvl.controlPoints();
        count = pts.size();
        cpX = new int[count];
        cpZ = new int[count];
        cpY = new int[count];
        for (int i = 0; i < count; i++) {
            cpX[i] = pts.get(i).x();
            cpZ[i] = pts.get(i).z();
            cpY[i] = pts.get(i).y();
        }
        walk = lvl.walkRoutes();
        fly = lvl.flyRoutes();
    }

    public int x(int cp) {
        return cp >= 0 && cp < count ? cpX[cp] : 0;
    }

    public int z(int cp) {
        return cp >= 0 && cp < count ? cpZ[cp] : 0;
    }

    public int y(int cp) {
        return cp >= 0 && cp < count ? cpY[cp] : 0;
    }

    /** Point suivant sur le chemin de {@code from} vers {@code to}, ou {@link #NO_WAY}. */
    public int nextCPt(int from, int to, boolean flying) {
        onlySee = false;
        if (from == to) {
            return from;
        }
        int index = from * ROW + to;
        int[] links = flying ? fly : walk;
        if (index < 0 || index >= links.length) {
            return NO_WAY;
        }
        int link = links[index];
        onlySee = (link & 0x80) != 0;
        return link & 0x7f;
    }

    /** Pour les verifications : repose la graine, afin de rejouer une scene isolee. */
    void seed(int graine) {
        rand1 = graine & 0xFFFF;
    }

    /**
     * Pour les verifications : l'etat courant du generateur, qui prouve qu'on a tire le MEME
     * NOMBRE de des dans le meme ordre.
     */
    int etat() {
        return rand1;
    }

    /** Tire un nombre de seize bits : rotation de trois bits a gauche, plus une constante. */
    public int rand() {
        int rotated = (rand1 << 3) | (rand1 >>> 13);
        rand1 = (rotated + 0x2343) & 0xFFFF;
        return rand1;
    }
}
