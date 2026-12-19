package ab3d2.full.view;

/**
 * LE BALAYAGE VERTICAL, a cinquante tops par seconde sur l'horloge, quel que soit l'ecran.
 *
 * <p>Sur l'Amiga, {@code VBlankInterrupt} battait a 50 Hz (PAL) et le jeu consommait, a chaque
 * image, les tops ecoules depuis la precedente : {@code TempFrames = min(FramesToDraw,15)},
 * puis {@code FramesToDraw = 0} (hires.s 1996:2074-2079, exe dans {@code waitmaster}). Et
 * {@code waitfortop} (exe $402038) attendait au moins un top par image.
 *
 * <p>Les pas du kit, eux, sont cales sur l'ecran : 48 par seconde sur un ecran a 144 Hz, et
 * tout le jeu allait 4 % trop lentement. C'est donc cette horloge qui dit combien de tops se
 * sont ecoules a chaque pas : zero (on attend le suivant, comme {@code waitfortop}), un en
 * regime normal, jusqu'a quinze apres un a-coup — au-dela, on ne rattrape plus, comme l'exe.
 * Le portage fait la meme chose ({@code host/Vbl}).
 */
final class Cadence {

    /** Un top : un cinquantieme de seconde, en nanosecondes. */
    private static final long TOP = 1_000_000_000L / 50;

    /** Le plafond de {@code TempFrames} (exe 1996, {@code waitmaster}). */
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
            // move.w #15,TempFrames : au-dela, les tops sont perdus et l'horloge repart d'ici.
            prochain = maintenant + TOP;
            return MAX_TOPS;
        }
        prochain += n * TOP;
        return (int) n;
    }
}
