package ab3d2.full.sound;

import ab3d2.full.Fixed;

/**
 * LE MOTEUR AUDIO : huit voix de bruitage melangees deux par deux dans quatre canaux de sortie.
 *
 * <p>Les canaux zero et trois sortent a gauche, un et deux a droite, et chacun a son volume. Un
 * canal joue soit une trame melangee par {@link #mix}, soit un echantillon que la MUSIQUE lui
 * donne a jouer directement, a la periode de la note ({@link #start}).
 *
 * <h2>Choisir une voix : {@link #play}</h2>
 *
 * <p>Un bruit arrive avec un numero d'echantillon, une position <b>deja tournee dans le repere
 * de la vue</b>, un volume et un identifiant. Trois choses se decident :
 *
 * <ol>
 *   <li>son IMPORTANCE : le volume divise par la distance ;</li>
 *   <li>ses deux VOLUMES, gauche et droit : l'importance, plafonnee, dont on retranche d'un cote
 *       ce que l'abscisse donne a l'autre. Du cote le plus fort l'echantillon demarre QUATRE
 *       OCTETS plus loin, ce qui suffit a decaler les deux oreilles ;</li>
 *   <li>sa VOIX : la moins importante de chaque cote, et seulement si le nouveau bruit est plus
 *       important qu'elle.</li>
 * </ol>
 *
 * <h2>Melanger : {@link #mix}</h2>
 *
 * <p>Deux voix par canal. La plus FORTE passe telle quelle et donne son volume au canal ; la plus
 * faible est attenuee dans le rapport des deux volumes, puis ajoutee.
 */
public final class Paula {

    /** Combien d'octets un melange produit par canal. */
    public static final int FRAME_BYTES = 200;

    /** La periode des canaux melanges, en tops d'horloge par echantillon. */
    public static final int PERIOD = 443;

    /** L'horloge audio d'un Amiga PAL, en hertz : les periodes de la musique s'y rapportent. */
    public static final int PAL_CLOCK = 3546895;

    /** Le volume maximal. */
    public static final int MAX_VOLUME = 64;

    /** Combien de voix de bruitage de chaque cote. */
    public static final int VOICES = 4;

    /** Combien de canaux de sortie. */
    private static final int CHANNELS = 4;

    /** Combien d'octets le cote le plus fort saute au depart de l'echantillon. */
    private static final int EAR_OFFSET = 4;

    /** L'identifiant d'un bruit sans source : il ne ressemble a aucun autre. */
    private static final int NO_ID = 0xFFFF;

    /** Celui qu'on inscrit dans la voix d'un tel bruit. */
    private static final int ANONYMOUS_ID = 0xFFFE;

    /**
     * Ce que lit une voix qui n'a rien a dire : le melange n'a ainsi pas de cas particulier.
     */
    private static final byte[] SILENCE = new byte[400];

    /** Une voix de bruitage : ce qu'elle lit, et ce qui dit si on peut la prendre. */
    private static final class Voice {
        byte[] sample = SILENCE;
        int position;
        int end = SILENCE.length;
        int volume;
        int importance;
        int id;
        /** Vrai si la musique tient cette voix : aucun bruit ne s'y pose. */
        boolean claimed;

        /** Se tait et redevient libre ; ce que la musique tient, elle le garde. */
        void free() {
            sample = SILENCE;
            position = 0;
            end = SILENCE.length;
            volume = 0;
            importance = 0;
            id = 0;
        }
    }

    /** Un morceau d'echantillon a jouer ; depart et longueur en octets. */
    private record Block(byte[] data, int start, int length) {
    }

    /** Un canal de sortie. */
    private static final class Channel {
        /** La derniere trame melangee. */
        final byte[] mixed = new byte[FRAME_BYTES];
        int volume;

        /** Vrai si le canal joue {@link #current} plutot que {@link #mixed}. */
        boolean playing;
        int period;
        /** Ce qui se joue, puis ce qui prendra la suite, encore et encore : la boucle. */
        Block current;
        Block next;
        /** Ou en est la lecture de {@link #current}, en octets. */
        double position;
    }

    /** Les huit voix, les quatre de gauche d'abord. */
    private final Voice[] voices = new Voice[2 * VOICES];

    private final Channel[] channels = new Channel[CHANNELS];

    private final Samples bank;

    /** Faux : un bruit ne prend qu'une voix, sans partage gauche/droite. */
    public boolean stereo = true;

    /** L'importance du dernier bruit propose. */
    private int noiseloud;

    /** Combien d'octets le dernier bruit saute de chaque cote : zero ou {@link #EAR_OFFSET}. */
    private int leftOffset;
    private int rightOffset;

    public Paula(Samples bank) {
        this.bank = bank;
        for (int i = 0; i < voices.length; i++) {
            voices[i] = new Voice();
        }
        for (int i = 0; i < CHANNELS; i++) {
            channels[i] = new Channel();
        }
    }

    /** La frequence de sortie, en hertz. */
    public static int sampleRate() {
        return PAL_CLOCK / PERIOD;
    }

    // ------------------------------------------------------------------------------
    // Les canaux joues directement, pour la MUSIQUE.
    // ------------------------------------------------------------------------------

    /** Joue ce bloc depuis son debut ; il se repete tant que {@link #setNext} n'en dit pas plus. */
    public void start(int channel, byte[] data, int start, int length) {
        Channel c = channels[channel];
        c.next = new Block(data, start, length);
        c.current = c.next;
        c.position = 0;
        c.playing = true;
    }

    /** Le bloc a jouer, en boucle, quand celui en cours sera fini. */
    public void setNext(int channel, byte[] data, int start, int length) {
        channels[channel].next = new Block(data, start, length);
    }

    /** Rend le canal au melange. */
    public void stop(int channel) {
        channels[channel].playing = false;
    }

    /** La hauteur de ce qui se joue : plus la periode est courte, plus la lecture est rapide. */
    public void setPeriod(int channel, int period) {
        channels[channel].period = period;
    }

    /** Le volume du canal, que le melange change aussi. */
    public void setVolume(int channel, int volume) {
        channels[channel].volume = volume;
    }

    /**
     * Reserve une voix a la musique, ou la rend aux bruitages.
     *
     * @param voice de zero a trois pour la gauche, de quatre a sept pour la droite
     */
    public void claim(int voice, boolean claimed) {
        voices[voice].claimed = claimed;
    }

    // ------------------------------------------------------------------------------
    // Poser un bruit.
    // ------------------------------------------------------------------------------

    /**
     * Joue un bruit, s'il merite une voix.
     *
     * @param sampleNum    le rang de l'echantillon
     * @param noiseX       son abscisse DANS LE REPERE DE LA VUE, sur seize bits
     * @param noiseZ       sa profondeur, dans le meme repere
     * @param noiseVol     le volume demande par l'appelant
     * @param sourceId     l'identifiant de la source, ou moins un si elle n'en a pas
     * @param notIfPlaying vrai si le bruit ne doit pas se superposer a lui-meme
     */
    public void play(int sampleNum, int noiseX, int noiseZ, int noiseVol, int sourceId,
            boolean notIfPlaying) {
        int id = sourceId & 0xFFFF;
        if (notIfPlaying && id != NO_ID) {
            for (Voice v : voices) {
                if (!v.claimed && v.id == id) {
                    return;
                }
            }
        }

        int x = (short) noiseX;
        int z = (short) noiseZ;
        int squaredDistance = x * x + z * z;
        int distance = 1;
        if (squaredDistance == 0) {
            noiseloud = (short) noiseVol;
        } else {
            distance = (squareRoot(squaredDistance) >> 2) + 1;
            int scaled = Math.min((short) noiseVol * MAX_VOLUME, 32767);
            noiseloud = (short) Fixed.div(scaled, distance);
        }
        int volume = Math.min(noiseloud, MAX_VOLUME);

        if (!stereo) {
            playMono(sampleNum, id, volume);
            return;
        }

        // Le partage gauche/droite : l'abscisse, ramenee a la distance. A la distance maximale le
        // diviseur deborde et les deux cotes s'inversent.
        int pan = (short) Fixed.div(volume * x, (short) (distance * 4));
        int leftVolume = volume;
        int rightVolume = volume;
        if (pan > 0) {
            leftVolume = Math.max(volume - pan, 0);
        } else {
            rightVolume = Math.max(volume + pan, 0);
        }
        leftOffset = leftVolume > rightVolume ? EAR_OFFSET : 0;
        rightOffset = rightVolume > leftVolume ? EAR_OFFSET : 0;

        // Si la gauche n'a AUCUNE voix libre, la droite n'est meme pas tentee ; si elle en a une
        // mais trop importante, la droite l'est.
        if (playLeft(sampleNum, id, leftVolume)) {
            playRight(sampleNum, id, leftVolume, rightVolume);
        }
    }

    /**
     * La racine carree entiere, approchee par deux pas de Newton depuis une puissance de deux.
     *
     * <p>Tout tient sur seize bits signes : au-dela d'un milliard le depart deborde et le
     * resultat est faux, mais c'est lui qui donne le volume des bruits tres lointains.
     */
    private static int squareRoot(int square) {
        int highestBit = 31 - Integer.numberOfLeadingZeros(square);
        int root = (short) (1 << (highestBit >> 1));
        for (int step = 0; step < 2; step++) {
            int correction = Fixed.div((root * root - square) >> 1, root);
            root = Math.max((short) (root - correction), 1);
        }
        return root;
    }

    /**
     * Pose le bruit a gauche.
     *
     * @return faux si aucune voix n'est libre de ce cote
     */
    private boolean playLeft(int sampleNum, int id, int volume) {
        int least = 32767;
        int chosen = -1;
        for (int i = 0; i < VOICES; i++) {
            Voice v = voices[i];
            if (v.claimed) {
                continue;
            }
            if (v.id == id) {
                chosen = i;                            // la meme source reprend sa voix
                break;
            }
            if (v.importance <= least) {
                least = v.importance;
                chosen = i;
            }
        }
        if (chosen < 0) {
            return false;
        }
        if (least < noiseloud) {
            assign(voices[chosen], sampleNum, id, leftOffset, volume);
        }
        return true;
    }

    /**
     * Pose le bruit a droite.
     *
     * <p>Les deux cotes ne sont pas symetriques : a droite une voix d'importance superieure a dix
     * mille n'est jamais prise, et a importance egale c'est le NOUVEAU bruit qui l'emporte. Enfin
     * les voix un et deux recoivent le volume de GAUCHE : rien n'indique que ce soit voulu, mais
     * le jeu sonne ainsi.
     */
    private void playRight(int sampleNum, int id, int leftVolume, int rightVolume) {
        int least = 10000;
        int chosen = -1;
        for (int i = 0; i < VOICES; i++) {
            Voice v = voices[VOICES + i];
            if (v.claimed) {
                continue;
            }
            if (v.id == id) {
                chosen = i;
                break;
            }
            if (v.importance <= least) {
                least = v.importance;
                chosen = i;
            }
        }
        if (chosen >= 0 && least <= noiseloud) {
            boolean usesLeftVolume = chosen == 1 || chosen == 2;
            assign(voices[VOICES + chosen], sampleNum, id, rightOffset,
                    usesLeftVolume ? leftVolume : rightVolume);
        }
    }

    /** Sans stereo : une seule voix parmi les huit, et pas de decalage entre les oreilles. */
    private void playMono(int sampleNum, int id, int volume) {
        Voice chosen = null;
        for (Voice v : voices) {
            if (v.claimed) {
                continue;
            }
            if (v.id == id) {
                chosen = v;
                break;
            }
            if (chosen == null || v.importance <= chosen.importance) {
                chosen = v;
            }
        }
        if (chosen != null && chosen.importance <= noiseloud) {
            assign(chosen, sampleNum, id, 0, volume);
        }
    }

    private void assign(Voice voice, int sampleNum, int id, int offset, int volume) {
        voice.id = id == NO_ID ? ANONYMOUS_ID : id;
        voice.importance = noiseloud;
        voice.sample = bank.data(sampleNum);
        voice.position = offset;
        voice.end = bank.length(sampleNum) + offset;
        voice.volume = volume;
    }

    // ------------------------------------------------------------------------------
    // Melanger, puis rendre.
    // ------------------------------------------------------------------------------

    /**
     * Melange une trame pour chacun des quatre canaux.
     *
     * <p>Les canaux zero et un sont sautes quand la musique tient la premiere voix de leur cote.
     * Les deux autres sont toujours melanges.
     */
    public void mix() {
        if (!voices[0].claimed) {
            mixChannel(channels[0], voices[0], voices[2]);
        }
        if (!voices[VOICES].claimed) {
            mixChannel(channels[1], voices[VOICES], voices[VOICES + 2]);
        }
        mixChannel(channels[3], voices[1], voices[3]);
        mixChannel(channels[2], voices[VOICES + 1], voices[VOICES + 3]);
    }

    /** Un canal : la voix la plus forte telle quelle, l'autre attenuee. */
    private static void mixChannel(Channel channel, Voice first, Voice second) {
        boolean swapped = first.volume < second.volume;
        Voice loud = swapped ? second : first;
        Voice quiet = swapped ? first : second;
        int ratio = 0;
        if (loud.volume != 0) {
            ratio = quiet.volume * MAX_VOLUME / loud.volume;
            channel.volume = loud.volume;
        }                                              // tout est muet : le volume reste

        // Les octets s'ajoutent par groupes de quatre, le dernier d'abord, et la RETENUE de
        // chacun passe au precedent. C'est un defaut du procede d'origine, mais il s'entend.
        for (int group = 0; group < FRAME_BYTES; group += 4) {
            int carry = 0;
            for (int i = group + 3; i >= group; i--) {
                int sum = (loud.sample[loud.position + i] & 0xFF)
                        + (attenuate(quiet.sample[quiet.position + i], ratio) & 0xFF) + carry;
                channel.mixed[i] = (byte) sum;
                carry = sum >> 8;
            }
        }
        advance(first);
        advance(second);
    }

    /** Un echantillon attenue : le volume va de zero a {@link #MAX_VOLUME}, qui n'attenue rien. */
    static byte attenuate(byte sample, int volume) {
        return (byte) (sample * volume >> 6);
    }

    /** Avance d'une trame ; au bout de son echantillon, la voix redevient libre. */
    private static void advance(Voice voice) {
        voice.position += FRAME_BYTES;
        if (voice.position >= voice.end) {
            voice.free();
        }
    }

    /** Les deux cotes d'une trame de sortie, chaque canal a son volume. */
    public void render(int[] left, int[] right) {
        for (int i = 0; i < FRAME_BYTES; i++) {
            left[i] = output(channels[0], i) + output(channels[3], i);
            right[i] = output(channels[1], i) + output(channels[2], i);
        }
    }

    private static int output(Channel channel, int i) {
        int sample = channel.playing ? nextSample(channel) : channel.mixed[i];
        return sample * channel.volume / MAX_VOLUME;
    }

    /** L'echantillon suivant d'un canal joue directement, relu a la cadence de sa periode. */
    private static int nextSample(Channel channel) {
        if (channel.period == 0 || channel.volume == 0) {
            return 0;                                  // un canal muet n'avance pas
        }
        if ((int) channel.position >= channel.current.length()) {
            channel.current = channel.next;
            channel.position = 0;
        }
        Block block = channel.current;
        if (block.length() == 0) {
            return 0;
        }
        int at = block.start() + (int) channel.position;
        channel.position += (double) PERIOD / channel.period;
        return at < block.data().length ? block.data()[at] : 0;
    }

    // ------------------------------------------------------------------------------
    // L'etat, pour les verifications.
    // ------------------------------------------------------------------------------

    /** Remet tout a zero ; {@code claimedMask} a un bit par voix tenue par la musique. */
    void reset(int claimedMask, boolean stereo) {
        for (int i = 0; i < voices.length; i++) {
            voices[i].free();
            voices[i].claimed = (claimedMask >> i & 1) != 0;
        }
        for (Channel c : channels) {
            c.volume = 0;
        }
        leftOffset = 0;
        rightOffset = 0;
        this.stereo = stereo;
    }

    int noiseloud() {
        return noiseloud;
    }

    int leftOffset() {
        return leftOffset;
    }

    int rightOffset() {
        return rightOffset;
    }

    boolean claimed(int voice) {
        return voices[voice].claimed;
    }

    int importance(int voice) {
        return voices[voice].importance;
    }

    int id(int voice) {
        return voices[voice].id;
    }

    /** Le rang de l'echantillon qu'une voix lit, ou moins un si elle se tait. */
    int voiceSample(int voice) {
        byte[] sample = voices[voice].sample;
        return sample == SILENCE ? -1 : bank.indexOf(sample);
    }

    int voicePosition(int voice) {
        return voices[voice].position;
    }

    int voiceEnd(int voice) {
        return voices[voice].end;
    }

    int voiceVolume(int voice) {
        return voices[voice].volume;
    }

    /** La derniere trame melangee pour ce canal. */
    byte[] mixed(int channel) {
        return channels[channel].mixed;
    }

    int volume(int channel) {
        return channels[channel].volume;
    }

    int period(int channel) {
        return channels[channel].period;
    }

    /** Vrai si le canal joue pour la musique. */
    boolean playing(int channel) {
        return channels[channel].playing;
    }

    /** Le depart du bloc en cours, ou moins un s'il n'y en a jamais eu. */
    int currentStart(int channel) {
        return startOf(channels[channel].current);
    }

    int currentLength(int channel) {
        return lengthOf(channels[channel].current);
    }

    /** Le depart du bloc qui prendra la suite, ou moins un s'il n'y en a jamais eu. */
    int nextStart(int channel) {
        return startOf(channels[channel].next);
    }

    int nextLength(int channel) {
        return lengthOf(channels[channel].next);
    }

    private static int startOf(Block block) {
        return block == null ? -1 : block.start();
    }

    private static int lengthOf(Block block) {
        return block == null ? 0 : block.length();
    }
}
