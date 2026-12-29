package fr.eloane.ab3d2.full.view;

import fr.eloane.kit.net.LanGame;
import fr.eloane.kit.net.LinkException;
import fr.eloane.kit.net.PendingLink;
import fr.eloane.kit.net.SerialLink;

/**
 * La recherche de l'autre joueur, pendant que le menu brule. Le maitre attend, l'esclave le trouve
 * tout seul sur le reseau local ; puis le maitre dit le niveau et le hasard de depart. Seul le maitre
 * choisit entre le duel et le CO-OP : l'esclave cherche les deux.
 *
 * <p>Si le reseau empeche la recherche, {@code ab3d2.netHost} donne l'adresse du maitre ;
 * {@code ab3d2.netPort} change le port.
 */
final class Lobby implements AutoCloseable {

    /** Le nom et la version de ce qui s'echange, partages avec le portage ab3d2-tkg-java. */
    private static final LanGame DUEL = new LanGame("ab3d2-tkg", 1);

    /** Le CO-OP de full n'est pas celui du portage, qui porte la version 1. */
    private static final LanGame COOP = new LanGame("ab3d2-tkg/coop", 2);

    private final boolean second;
    /** La recherche du duel, celle du CO-OP ; le maitre n'en a qu'une, l'autre est null. */
    private final PendingLink duel;
    private final PendingLink together;
    private SerialLink link;
    private boolean coop;
    private int level;
    private int seed;

    private Lobby(boolean second, PendingLink duel, PendingLink together) {
        this.second = second;
        this.duel = duel;
        this.together = together;
    }

    static Lobby host(int level, boolean coop) {
        Integer port = Integer.getInteger("ab3d2.netPort");
        LanGame game = coop ? COOP : DUEL;
        PendingLink wait = port == null ? game.host("") : game.host("", port);
        Lobby l = new Lobby(false, coop ? null : wait, coop ? wait : null);
        l.level = level;
        l.seed = (int) (System.nanoTime() >>> 10 & 0x7FFF) + 1;
        return l;
    }

    static Lobby join() {
        return new Lobby(true, join(DUEL), join(COOP));
    }

    private static PendingLink join(LanGame game) {
        String host = System.getProperty("ab3d2.netHost");
        return host == null ? game.join("")
                : game.join("", host, Integer.getInteger("ab3d2.netPort", LanGame.PORT));
    }

    /** Une adresse precise refuse celui des deux jeux qui n'est pas le sien : l'autre peut encore venir. */
    private SerialLink seek() {
        LinkException refused = null;
        for (PendingLink search : new PendingLink[] {duel, together}) {
            if (search == null) {
                continue;
            }
            try {
                SerialLink found = search.poll();
                if (found != null) {
                    coop = search == together;
                    return found;
                }
            } catch (LinkException e) {
                if (!second || refused != null || search.incompatible()) {
                    throw e;
                }
                refused = e;
            }
        }
        return null;
    }

    /** Un joueur est la, mais avec une autre version du jeu. */
    boolean incompatible() {
        return link == null && (duel != null && duel.incompatible() || together != null && together.incompatible());
    }

    /**
     * La partie, ou null tant que l'autre joueur n'est pas la.
     *
     * @throws fr.eloane.kit.net.LinkException si la recherche ou la liaison echoue
     */
    Match poll() {
        if (link == null) {
            link = seek();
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
        Match match = new Match(link, second, second ? hisLevel : level, second ? hisSeed : seed, coop);
        link = null;                                   // elle est desormais a la partie
        return match;
    }

    @Override
    public void close() {
        for (PendingLink search : new PendingLink[] {duel, together}) {
            if (search != null) {
                search.close();
            }
        }
        if (link != null) {
            link.close();
        }
    }
}
