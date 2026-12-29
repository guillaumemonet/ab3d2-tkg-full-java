package fr.eloane.ab3d2.full.view;

import fr.eloane.kit.net.LanGame;
import fr.eloane.kit.net.PendingLink;
import fr.eloane.kit.net.SerialLink;

/**
 * La recherche de l'autre joueur, pendant que le menu brule. Le maitre attend, l'esclave le trouve
 * tout seul sur le reseau local ; puis le maitre dit le niveau et le hasard de depart.
 *
 * <p>Si le reseau empeche la recherche, {@code ab3d2.netHost} donne l'adresse du maitre ;
 * {@code ab3d2.netPort} change le port.
 */
final class Lobby implements AutoCloseable {

    /** Le nom et la version de ce qui s'echange, partages avec le portage ab3d2-tkg-java. */
    private static final LanGame GAME = new LanGame("ab3d2-tkg", 1);

    private final boolean second;
    private final PendingLink search;
    private SerialLink link;
    private int level;
    private int seed;

    private Lobby(boolean second, PendingLink search) {
        this.second = second;
        this.search = search;
    }

    static Lobby host(int level) {
        Integer port = Integer.getInteger("ab3d2.netPort");
        Lobby l = new Lobby(false, port == null ? GAME.host("") : GAME.host("", port));
        l.level = level;
        l.seed = (int) (System.nanoTime() >>> 10 & 0x7FFF) + 1;
        return l;
    }

    static Lobby join() {
        String host = System.getProperty("ab3d2.netHost");
        return new Lobby(true, host == null ? GAME.join("")
                : GAME.join("", host, Integer.getInteger("ab3d2.netPort", LanGame.PORT)));
    }

    /**
     * La partie, ou null tant que l'autre joueur n'est pas la.
     *
     * @throws fr.eloane.kit.net.LinkException si la recherche ou la liaison echoue
     */
    Match poll() {
        if (link == null) {
            link = search.poll();
            if (link == null) {
                return null;
            }
            link.sendInt(second ? 0 : level);
            link.sendInt(second ? 0 : seed);
        }
        if (link.available() < 2 * Integer.BYTES) {
            return null;
        }
        int hisLevel = link.receiveInt();
        int hisSeed = link.receiveInt();
        Match match = new Match(link, second, second ? hisLevel : level, second ? hisSeed : seed);
        link = null;                                   // elle est desormais a la partie
        return match;
    }

    @Override
    public void close() {
        search.close();
        if (link != null) {
            link.close();
        }
    }
}
