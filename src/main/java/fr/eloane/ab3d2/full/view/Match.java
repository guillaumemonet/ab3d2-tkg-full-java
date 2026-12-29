package fr.eloane.ab3d2.full.view;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.sim.Duel;
import fr.eloane.ab3d2.full.sim.World;

import fr.eloane.kit.net.SerialLink;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Une partie a deux sur le reseau : elle fait avancer {@link Duel} au pas de l'autre machine.
 *
 * <p>Chaque image demande les mots des deux joueurs. Les notres partent des que du temps s'est
 * ecoule ; ceux de l'autre se font attendre un instant, puis on rend la main a l'affichage et l'on
 * reprend au pas suivant. Le temps qui passe entre-temps s'ajoute a l'image d'apres.
 */
final class Match implements AutoCloseable {

    /** Le plus long que l'affichage attende les mots de l'autre, en nanosecondes. */
    private static final long PATIENCE = 8_000_000L;

    /** Au-dela, le temps perdu a attendre ne se rattrape pas : la regle du jeu, quinze tops par image. */
    private static final int MOST_WAITING = 15;

    final char letter;
    final Duel duel;
    private final SerialLink link;

    /** Les commandes des tops qui n'ont pas encore leur image. */
    private final Deque<World.Input> waiting = new ArrayDeque<>();

    /** Nos mots sont partis ; et nous sortons de la pause, l'autre pas encore. */
    private boolean sent;
    private boolean resuming;

    Match(SerialLink link, boolean second, int level, int seed, boolean coop) {
        this.link = link;
        this.letter = (char) ('a' + level);
        this.duel = new Duel(Data.level(letter), Data.database(), second, seed, coop);
    }

    /** Un cinquantieme de seconde de plus. */
    void tick(Orders o) {
        World.Input in = new World.Input();
        in.copyFrom(o.play);
        if (waiting.size() == MOST_WAITING) {
            waiting.removeFirst();
        }
        waiting.addLast(in);
        duel.pauseKey(o.pause);
    }

    /**
     * Joue les images que les mots de l'autre permettent.
     *
     * @return vrai s'il y en a eu au moins une
     */
    boolean advance() {
        long end = System.nanoTime() + PATIENCE;
        boolean played = false;
        while (true) {
            if (resuming) {
                if (!arrived(1, end)) {
                    return played;
                }
                link.receiveInt();
                resuming = false;
                waiting.clear();
                duel.resume();
            }
            if (!sent) {
                if (waiting.isEmpty() || paused() || over() || duel.finished()) {
                    return played;
                }
                waiting.forEach(duel::tick);
                waiting.clear();
                send(duel.words());
                sent = true;
            }
            if (!arrived(Duel.WORDS, end)) {
                return played;
            }
            int[] his = new int[Duel.WORDS];
            for (int i = 0; i < his.length; i++) {
                his[i] = link.receiveInt();
            }
            sent = false;
            duel.frame(his);
            played = true;
        }
    }

    /** La demande de l'un des deux ne vaut qu'une fois jouee l'image qui la porte, la meme pour tous deux. */
    boolean paused() {
        return !sent && duel.paused();
    }

    boolean over() {
        return !sent && duel.over();
    }

    /** Le joueur d'ici quitte la pause : la partie repart quand l'autre l'a quittee aussi. */
    void resume() {
        send(0);
        resuming = true;
    }

    private void send(int... words) {
        ByteBuffer b = ByteBuffer.allocate(words.length * Integer.BYTES);
        b.asIntBuffer().put(words);
        link.send(b.array());                          // un seul paquet
    }

    private boolean arrived(int words, long end) {
        while (link.available() < words * Integer.BYTES) {
            if (System.nanoTime() >= end) {
                return false;
            }
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /** Previent l'autre joueur. */
    @Override
    public void close() {
        link.close();
    }
}
