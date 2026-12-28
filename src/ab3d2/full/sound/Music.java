package ab3d2.full.sound;

/**
 * LA MUSIQUE : un lecteur de modules Protracker.
 *
 * <p>Un module porte quatre voix, trente et un echantillons et des motifs de soixante-quatre
 * lignes. {@link #tick} avance d'une image et commande les canaux de {@link Paula}.
 *
 * <p>Toutes les SPEED images — six par defaut — une nouvelle ligne de motif est lue : elle lance
 * des notes, change des volumes, saute dans le morceau. Entre deux lignes, seuls les effets
 * continus avancent : l'arpege, les glissandos, le vibrato, le fondu de volume.
 *
 * <p>En jeu, seule la premiere voix du module joue, sur le canal zero ; les trois autres canaux
 * restent aux bruitages. Les musiques de fin prennent les quatre.
 *
 * <p>C'est le lecteur du jeu et non un Protracker complet. Ses ecarts sont signales la ou ils
 * sont, parce qu'ils s'entendent.
 */
public final class Music {

    private static final int VOICES = 4;

    /** La structure d'un module : titre, en-tetes d'echantillons, table d'ordre, motifs. */
    private static final int SAMPLES = 31;
    private static final int HEADERS = 20;
    private static final int HEADER_SIZE = 30;
    private static final int ORDER = 952;
    private static final int PATTERNS = 1084;
    private static final int PATTERN_SIZE = 1024;
    private static final int ROW_SIZE = 16;
    private static final int CELL_SIZE = 4;

    /** Dans un en-tete d'echantillon ; les longueurs y sont en mots de deux octets. */
    private static final int HEADER_LENGTH = 22;
    private static final int HEADER_VOLUME = 24;
    private static final int HEADER_LOOP_START = 26;
    private static final int HEADER_LOOP_LENGTH = 28;

    private static final int DEFAULT_SPEED = 6;
    private static final int MAX_SPEED = 0x1F;

    /** Les bornes des glissandos : la note la plus aigue et la plus grave. */
    private static final int MIN_PERIOD = 113;
    private static final int MAX_PERIOD = 856;

    /** Ce qui separe la periode du reste dans la premiere moitie d'une case de motif. */
    private static final int PERIOD_MASK = 0xFFF;

    /** Une demi-periode de sinus, pour le vibrato. */
    private static final int[] SINE = {
        0, 24, 49, 74, 97, 120, 141, 161, 180, 197, 212, 224, 235, 244, 250, 253,
        255, 253, 250, 244, 235, 224, 212, 197, 180, 161, 141, 120, 97, 74, 49, 24,
    };

    /** Les periodes des trente-six demi-tons, du grave a l'aigu, puis deux zeros. */
    private static final int[] PERIODS = {
        856, 808, 762, 720, 678, 640, 604, 570, 538, 508, 480, 453,
        428, 404, 381, 360, 339, 320, 302, 285, 269, 254, 240, 226,
        214, 202, 190, 180, 170, 160, 151, 143, 135, 127, 120, 113,
        0, 0,
    };

    /** Une voix du module. */
    private static final class Voice {
        /** La case de motif en cours : periode et haut du numero d'echantillon, puis l'effet. */
        int note;
        int command;

        /** L'echantillon et sa boucle, en octets ; depart a moins un tant qu'il n'y en a pas. */
        int start = -1;
        int length;
        int loopStart = -1;
        int loopLength;

        int period;
        int volume;

        /** Le glissando vers une note : sa vitesse, sa cible (zero : aucune), son sens. */
        int slideSpeed;
        int slideTarget;
        boolean slideUp;

        /** Le vibrato : vitesse et amplitude, puis ou il en est dans la sinusoide. */
        int vibrato;
        int vibratoPosition;

        int effect() {
            return command >> 8 & 0xF;
        }

        int parameter() {
            return command & 0xFF;
        }

        void replaceParameter(int value) {
            command = command & 0xFF00 | value;
        }
    }

    private final byte[] data;

    /** Ou commence chaque echantillon dans {@link #data}. */
    private final int[] sampleStarts = new int[SAMPLES];

    /** Le depart des echantillons vides : du silence, apres la fin du module. */
    private final int emptySample;

    private final Voice[] voices = new Voice[VOICES];

    /** Vrai pour jouer les quatre voix du module, et non la seule premiere. */
    public boolean useAllChannels;

    /** Combien d'images dure une ligne, et combien sont passees. */
    private int speed = DEFAULT_SPEED;
    private int counter;

    /** Ou l'on en est dans la table d'ordre, et dans le motif, en octets. */
    private int songPosition;
    private int patternPosition;

    /** Vrai si la ligne demande d'abandonner le motif en cours. */
    private boolean breakPattern;
    private boolean reachedEnd;

    /**
     * @param module les octets du module, tels que le fichier les donne
     */
    public Music(byte[] module) {
        // Une copie, parce que init y ecrit ; ce qui depasse est l'echantillon vide.
        data = new byte[module.length + 8];
        System.arraycopy(module, 0, data, 0, module.length);
        emptySample = module.length;
        for (int i = 0; i < VOICES; i++) {
            voices[i] = new Voice();
        }
    }

    /**
     * Remet le morceau au debut. Les voix gardent leur etat, ainsi que {@link #reachedEnd}.
     */
    public void init(Paula paula) {
        locateSamples();
        speed = DEFAULT_SPEED;
        counter = 0;
        songPosition = 0;
        patternPosition = 0;
        for (int channel = 0; channel < VOICES; channel++) {
            paula.setVolume(channel, 0);
        }
    }

    /**
     * Trouve ou commencent les echantillons : apres le dernier motif, dont le numero est le plus
     * grand de la table d'ordre.
     */
    private void locateSamples() {
        int lastPattern = 0;
        for (int i = 0; i < 127; i++) {
            lastPattern = Math.max(lastPattern, data[ORDER + i]);
        }
        int at = PATTERNS + (lastPattern + 1) * PATTERN_SIZE;
        for (int i = 0; i < SAMPLES; i++) {
            int length = 2 * word(HEADERS + i * HEADER_SIZE + HEADER_LENGTH);
            if (length == 0) {
                sampleStarts[i] = emptySample;
                continue;
            }
            sampleStarts[i] = at;
            // Un echantillon sans boucle repete ses premiers octets : ils doivent se taire.
            for (int k = at; k < Math.min(at + 4, data.length); k++) {
                data[k] = 0;
            }
            at += length;
        }
    }

    /** Arrete la musique : plus un son. */
    public void stop(Paula paula) {
        for (int channel = 0; channel < VOICES; channel++) {
            paula.setVolume(channel, 0);
            paula.stop(channel);
        }
    }

    /** Vrai si le morceau a saute a une autre position : c'est ainsi qu'il dit avoir fini. */
    public boolean reachedEnd() {
        return reachedEnd;
    }

    /** Avance d'une image. */
    public void tick(Paula paula) {
        int playing = useAllChannels ? VOICES : 1;
        counter++;
        // Une vitesse de 128 ou plus compte pour negative : une ligne par image.
        if (counter < (byte) speed) {
            for (int channel = 0; channel < playing; channel++) {
                continueEffect(paula, channel);
            }
        } else {
            counter = 0;
            playRow(paula, playing);
        }
        if (breakPattern) {
            nextPattern();
        }
    }

    private void nextPattern() {
        patternPosition = 0;
        breakPattern = false;
        songPosition = songPosition + 1 & 0x7F;
    }

    /** Lit une ligne de motif et la joue. */
    private void playRow(Paula paula, int playing) {
        int row = PATTERNS + unsignedByte(ORDER + songPosition) * PATTERN_SIZE + patternPosition;
        for (int channel = 0; channel < playing; channel++) {
            playCell(paula, channel, row + channel * CELL_SIZE);
        }
        // La note qui commence joue son echantillon entier, puis repetera sa boucle.
        for (int channel = 0; channel < playing; channel++) {
            Voice v = voices[channel];
            paula.setNext(channel, data, v.loopStart, v.loopLength);
        }
        patternPosition += ROW_SIZE;
        if (patternPosition == PATTERN_SIZE) {
            nextPattern();
        }
    }

    /** La case de motif d'une voix : un echantillon, une note, un effet, chacun facultatif. */
    private void playCell(Paula paula, int channel, int cell) {
        Voice v = voices[channel];
        v.note = word(cell);
        v.command = word(cell + 2);

        int sample = v.note >> 8 & 0xF0 | v.command >> 12;
        if (sample != 0) {
            selectSample(v, sample);
            paula.setVolume(channel, v.volume);
        }
        int period = v.note & PERIOD_MASK;
        if (period != 0) {
            if (v.effect() == 3) {
                aimSlide(v, period);
            } else {
                v.period = period;
                v.vibratoPosition = 0;
                paula.start(channel, data, v.start, v.length);
                paula.setPeriod(channel, period);
            }
        }
        startEffect(paula, channel);
    }

    private void selectSample(Voice v, int sample) {
        int header = HEADERS + (sample - 1) * HEADER_SIZE;
        int loopStart = 2 * word(header + HEADER_LOOP_START);
        v.start = sampleStarts[sample - 1 & 0x1F];
        v.loopStart = v.start + loopStart;
        v.loopLength = 2 * word(header + HEADER_LOOP_LENGTH);
        // Ce qui suit la boucle n'est jamais joue.
        v.length = loopStart != 0 ? loopStart + v.loopLength : 2 * word(header + HEADER_LENGTH);
        // Le volume n'occupe que le second octet, mais le jeu lit aussi le reglage fin, qui le
        // precede : un echantillon qui en a un sort bien trop fort.
        v.volume = word(header + HEADER_VOLUME);
    }

    // ------------------------------------------------------------------------------
    // Les effets qui avancent ENTRE deux lignes.
    // ------------------------------------------------------------------------------

    private void continueEffect(Paula paula, int channel) {
        Voice v = voices[channel];
        switch (v.effect()) {
            case 0x0 -> paula.setPeriod(channel, arpeggio(v));
            case 0x1 -> paula.setPeriod(channel, slideUp(v));
            case 0x2 -> paula.setPeriod(channel, slideDown(v));
            case 0x3 -> {
                if (slideToTarget(v)) {
                    paula.setPeriod(channel, v.period);
                }
            }
            case 0x4 -> paula.setPeriod(channel, vibrato(v));
            case 0xA -> {
                paula.setPeriod(channel, v.period);
                fadeVolume(v);
                paula.setVolume(channel, v.volume);
            }
            default -> paula.setPeriod(channel, v.period);
        }
    }

    /** L'arpege : la note, puis deux autres plus aigues, une image chacune. */
    private int arpeggio(Voice v) {
        int step = counter % 3;
        if (v.parameter() == 0 || step == 0) {
            return v.period;
        }
        int semitones = step == 1 ? v.parameter() >> 4 : v.parameter() & 0xF;
        int note = 0;
        while (v.period < PERIODS[note]) {
            note++;
        }
        // Au-dela de la derniere note, la periode est nulle et le canal se tait.
        return note + semitones < PERIODS.length ? PERIODS[note + semitones] : 0;
    }

    /**
     * Le glissando vers l'aigu.
     *
     * <p>La butee se juge sur douze bits : une periode devenue NEGATIVE lui echappe et la note
     * tombe d'un coup dans l'extreme grave.
     */
    private static int slideUp(Voice v) {
        int period = v.period - v.parameter() & 0xFFFF;
        if ((period & PERIOD_MASK) < MIN_PERIOD) {
            period = period & ~PERIOD_MASK | MIN_PERIOD;
        }
        v.period = period;
        return period & PERIOD_MASK;
    }

    /** Le glissando vers le grave. */
    private static int slideDown(Voice v) {
        int period = v.period + v.parameter() & 0xFFFF;
        if ((period & PERIOD_MASK) > MAX_PERIOD) {
            period = period & ~PERIOD_MASK | MAX_PERIOD;
        }
        v.period = period;
        return period & PERIOD_MASK;
    }

    /** Vise une note sans la declencher : la voix y glissera. */
    private static void aimSlide(Voice v, int period) {
        v.slideTarget = period == v.period ? 0 : period;
        v.slideUp = period < v.period;
    }

    /**
     * Le glissando vers la note visee.
     *
     * @return faux s'il n'y a pas de note visee
     */
    private static boolean slideToTarget(Voice v) {
        if (v.parameter() != 0) {
            v.slideSpeed = v.parameter();
            v.replaceParameter(0);
        }
        if (v.slideTarget == 0) {
            return false;
        }
        int period = (short) (v.slideUp ? v.period - v.slideSpeed : v.period + v.slideSpeed);
        if (v.slideUp ? period <= v.slideTarget : period >= v.slideTarget) {
            period = v.slideTarget;
            v.slideTarget = 0;
        }
        v.period = period & 0xFFFF;
        return true;
    }

    /** Le vibrato : la periode JOUEE oscille autour de celle de la note, qui ne change pas. */
    private static int vibrato(Voice v) {
        if (v.parameter() != 0) {
            v.vibrato = v.parameter();
        }
        int amplitude = v.vibrato & 0xF;
        int swing = SINE[v.vibratoPosition >> 2 & 0x1F] * amplitude >> 6;
        int period = v.vibratoPosition < 128 ? v.period + swing : v.period - swing;
        v.vibratoPosition = v.vibratoPosition + (v.vibrato >> 4) * 4 & 0xFF;
        return period & 0xFFFF;
    }

    /** Le fondu de volume : le premier quartet monte, sinon le second descend. */
    private static void fadeVolume(Voice v) {
        int up = v.parameter() >> 4;
        v.volume = up != 0
                ? Math.min(v.volume + up, Paula.MAX_VOLUME)
                : Math.max(v.volume - (v.parameter() & 0xF), 0);
    }

    // ------------------------------------------------------------------------------
    // Les effets qui ne valent qu'au moment de la ligne.
    // ------------------------------------------------------------------------------

    /**
     * Applique l'effet de la ligne. Deux plafonds, volume et vitesse, laissent passer les
     * parametres de 128 et plus, que le jeu prend pour negatifs. Deux ruptures sur la meme ligne
     * s'annulent.
     */
    private void startEffect(Paula paula, int channel) {
        Voice v = voices[channel];
        switch (v.effect()) {
            case 0xB -> {                              // saut dans la table d'ordre
                reachedEnd = true;
                songPosition = v.parameter() - 1 & 0xFF;
                breakPattern = !breakPattern;
            }
            case 0xC -> {                              // volume de la note
                if ((byte) v.parameter() > Paula.MAX_VOLUME) {
                    v.replaceParameter(Paula.MAX_VOLUME);
                }
                paula.setVolume(channel, v.parameter());
            }
            case 0xD -> breakPattern = !breakPattern;  // fin du motif
            case 0xF -> {                              // vitesse
                if ((byte) v.parameter() > MAX_SPEED) {
                    v.replaceParameter(MAX_SPEED);
                }
                if (v.parameter() != 0) {
                    speed = v.parameter();
                    counter = 0;
                }
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------------------
    // Lire le module.
    // ------------------------------------------------------------------------------

    /** Un octet du module ; zero hors du fichier. */
    private int unsignedByte(int at) {
        return at < data.length ? data[at] & 0xFF : 0;
    }

    private int word(int at) {
        return unsignedByte(at) << 8 | unsignedByte(at + 1);
    }

    // ------------------------------------------------------------------------------
    // L'etat, pour les verifications.
    // ------------------------------------------------------------------------------

    /** Les donnees du module, telles que {@link #init} les a modifiees. */
    byte[] data() {
        return data;
    }

    /** Ou vit l'echantillon des echantillons vides. */
    int emptySample() {
        return emptySample;
    }

    int speed() {
        return speed;
    }

    int counter() {
        return counter;
    }

    int songPosition() {
        return songPosition;
    }

    int patternPosition() {
        return patternPosition;
    }

    boolean breaksPattern() {
        return breakPattern;
    }

    int note(int voice) {
        return voices[voice].note;
    }

    int command(int voice) {
        return voices[voice].command;
    }

    int start(int voice) {
        return voices[voice].start;
    }

    int length(int voice) {
        return voices[voice].length;
    }

    int loopStart(int voice) {
        return voices[voice].loopStart;
    }

    int loopLength(int voice) {
        return voices[voice].loopLength;
    }

    int period(int voice) {
        return voices[voice].period;
    }

    int volume(int voice) {
        return voices[voice].volume;
    }

    boolean slidesUp(int voice) {
        return voices[voice].slideUp;
    }

    int slideSpeed(int voice) {
        return voices[voice].slideSpeed;
    }

    int slideTarget(int voice) {
        return voices[voice].slideTarget;
    }

    int vibrato(int voice) {
        return voices[voice].vibrato;
    }

    int vibratoPosition(int voice) {
        return voices[voice].vibratoPosition;
    }
}
