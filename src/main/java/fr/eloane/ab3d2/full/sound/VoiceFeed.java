package fr.eloane.ab3d2.full.sound;

import fr.eloane.kit.audio.Paula;

/**
 * Fait jouer les canaux de {@link VoiceMixer} par la puce son du kit, trame apres trame.
 *
 * <p>Pendant qu'une trame se joue, la suivante est melangee puis donnee a la puce comme sa boucle :
 * elle s'enchaine sans trou. Le melange attend les trois quarts de la trame, pour qu'un bruit pose
 * entre-temps parte au plus tot. Le volume, lui, change d'un coup : il attend le debut de la trame
 * a laquelle il appartient.
 */
final class VoiceFeed implements Paula.Ticker {

    /** La duree d'une trame, en secondes, et la part ecoulee quand la suivante se melange. */
    private static final double FRAME_SECONDS =
            VoiceMixer.FRAME_BYTES * VoiceMixer.PERIOD / Paula.PAL_CLOCK;
    private static final double MIX_AT = 0.75;

    private final VoiceMixer voices;
    private final Paula paula;

    /** Deux trames par canal : celle qui se joue, et celle qui se prepare. */
    private final byte[][][] buffers =
            new byte[2][VoiceMixer.CHANNELS][VoiceMixer.FRAME_BYTES];
    private int buffer;

    private boolean started;
    private boolean mixed;

    VoiceFeed(VoiceMixer voices, Paula paula) {
        this.voices = voices;
        this.paula = paula;
    }

    /** Vrai si le melange alimente ce canal ; sinon la musique le tient. */
    private boolean feeds(int channel) {
        return channel != 0 || !voices.claimed(0);
    }

    @Override
    public double tick() {
        if (!started) {
            started = true;
            mix();
            for (int c = 0; c < VoiceMixer.CHANNELS; c++) {
                if (feeds(c)) {
                    paula.channel(c).play(buffers[buffer][c], 0, VoiceMixer.FRAME_BYTES,
                            VoiceMixer.PERIOD, voices.volume(c));
                }
            }
            return FRAME_SECONDS * MIX_AT;
        }
        mixed = !mixed;
        if (mixed) {
            mix();
            for (int c = 0; c < VoiceMixer.CHANNELS; c++) {
                if (feeds(c)) {
                    paula.channel(c).loop(buffers[buffer][c], 0, VoiceMixer.FRAME_BYTES);
                }
            }
            return FRAME_SECONDS * (1 - MIX_AT);
        }
        for (int c = 0; c < VoiceMixer.CHANNELS; c++) {
            if (feeds(c)) {
                paula.channel(c).volume(voices.volume(c));
            }
        }
        return FRAME_SECONDS * MIX_AT;
    }

    private void mix() {
        voices.mix();
        buffer = 1 - buffer;
        for (int c = 0; c < VoiceMixer.CHANNELS; c++) {
            System.arraycopy(voices.frame(c), 0, buffers[buffer][c], 0, VoiceMixer.FRAME_BYTES);
        }
    }
}
