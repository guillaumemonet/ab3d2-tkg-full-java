package fr.eloane.ab3d2.full.view;

/**
 * L'horloge du jeu : cinquante tops par seconde, quel que soit l'ecran.
 *
 * <p>En 1996 le jeu consommait a chaque image les tops du balayage video ecoules depuis la
 * precedente, au moins un et au plus quinze. Les pas du kit, eux, sont cales sur l'ecran : c'est
 * donc cette horloge qui dit a chacun combien de tops se sont ecoules. Zero, on attend le suivant ;
 * au-dela de quinze, le retard est perdu.
 */
final class Cadence {

    /** Un top : un cinquantieme de seconde, en nanosecondes. */
    private static final long TOP = 1_000_000_000L / 50;

    /** Combien de tops on rattrape au plus apres un a-coup. */
    static final int MAX_TOPS = 15;

    /** Instant du prochain top, en nanosecondes de {@link System#nanoTime()} ; 0 = a caler. */
    private long prochain;

    /** Repart de maintenant : le prochain appel rend un top. */
    void reset() {
        prochain = 0;
    }

    /** Le nombre de tops ecoules depuis l'appel precedent, de zero a {@link #MAX_TOPS}. */
    int due() {
        long maintenant = System.nanoTime();
        if (prochain == 0) {
            prochain = maintenant + TOP;
            return 1;
        }
        if (maintenant < prochain) {
            return 0;
        }
        long n = (maintenant - prochain) / TOP + 1;
        if (n >= MAX_TOPS) {
            prochain = maintenant + TOP;
            return MAX_TOPS;
        }
        prochain += n * TOP;
        return (int) n;
    }
}
