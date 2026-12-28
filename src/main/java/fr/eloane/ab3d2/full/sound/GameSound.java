package fr.eloane.ab3d2.full.sound;

import fr.eloane.kit.audio.Mixer;
import fr.eloane.kit.audio.Paula;
import fr.eloane.kit.audio.ProTracker;
import fr.eloane.kit.audio.Speaker;

import java.io.IOException;
import java.nio.file.Path;

/**
 * LE SON D'UN NIVEAU : ses bruitages et sa musique, joues par la puce son du kit.
 *
 * <p>La musique du niveau ne joue que la premiere voix de son module, sur le canal zero ; les
 * bruitages ont les trois autres, et les quatre s'il n'y a pas de musique. La musique de fin fait
 * taire les bruitages et prend tout.
 */
public final class GameSound {

    /** Combien d'images le jeu compte par seconde. */
    private static final int IMAGES_PER_SECOND = 50;

    /** Dans un module : ou se lit la longueur du morceau, et le plus qu'elle puisse valoir. */
    private static final int SONG_LENGTH = 950;
    private static final int MAX_SONG_LENGTH = 128;

    private final Speaker speaker;
    private final Mixer mixer;
    private final Paula paula;
    private final VoiceMixer voices;
    private final VoiceFeed feed;

    /** La musique du niveau, et vrai si elle a commence ; null s'il n'y en a pas. */
    private final ProTracker levelMusic;
    private boolean levelMusicStarted;

    /** La musique de fin, et vrai quand elle est passee ; null hors de la fin. */
    private ProTracker endMusic;
    private boolean endReached;

    private WavRecorder recorder;

    /**
     * @param bank    les bruitages
     * @param module  la musique du niveau, ou null
     * @param speaker la sortie, ou null pour un jeu muet
     */
    public GameSound(Samples bank, byte[] module, Speaker speaker) {
        this.speaker = speaker;
        mixer = speaker == null ? new Mixer() : speaker.mixer();
        // Le jeu place lui-meme ses bruits : chaque cote reste separe de l'autre.
        paula = mixer.paula().crossfeed(0);
        voices = new VoiceMixer(bank);
        levelMusic = module == null ? null : tracker(module, paula);
        if (levelMusic != null) {
            voices.claim(0, true);
            voices.claim(2, true);
        }
        feed = new VoiceFeed(voices, paula);
        paula.add(feed);
    }

    /**
     * Le lecteur d'un module du jeu, ou null s'il est illisible.
     *
     * <p>Le jeu ignore la longueur du morceau et parcourt toute la table d'ordre : on dit donc au
     * kit que le morceau en occupe les cent vingt-huit cases.
     */
    public static ProTracker tracker(byte[] module, Paula paula) {
        try {
            byte[] whole = module.clone();
            whole[SONG_LENGTH] = (byte) MAX_SONG_LENGTH;
            return ProTracker.of(whole, paula);
        } catch (IOException | RuntimeException e) {
            System.out.println("musique illisible (" + e + ")");
            return null;
        }
    }

    /** Propose un bruit : voir {@link VoiceMixer#play}. */
    public void play(int sampleNum, int x, int z, int volume, int id, boolean notIfPlaying) {
        voices.play(sampleNum, x, z, volume, id, notIfPlaying);
    }

    /**
     * Le son d'une image.
     *
     * @param musicOn faux pour suspendre la musique du niveau ; sa note en cours continue
     */
    public void step(boolean musicOn) {
        if (levelMusic != null && endMusic == null) {
            if (!musicOn) {
                paula.remove(levelMusic);
            } else if (levelMusicStarted) {
                paula.add(levelMusic);
            } else {
                startLevelMusic();
            }
        }
        if (speaker != null) {
            speaker.step();
            return;
        }
        // Muet : le son se calcule quand meme, pour que les bruits et la musique finissent.
        int frames = mixer.rate() / IMAGES_PER_SECOND;
        short[] pcm = new short[2 * frames];
        mixer.render(pcm, frames);
        if (recorder != null) {
            recorder.add(pcm);
        }
    }

    private void startLevelMusic() {
        for (int channel = 1; channel < VoiceMixer.CHANNELS; channel++) {
            levelMusic.lend(channel);
        }
        levelMusic.start();
        levelMusicStarted = true;
    }

    /** La musique du niveau repart du debut a la prochaine image, sans les bruitages. */
    public void restartLevelMusic() {
        silence();
        levelMusicStarted = false;
    }

    /** Fait taire tout le reste et joue ce module sur les quatre canaux ; null : silence. */
    public void startEndMusic(byte[] module) {
        silence();
        endMusic = module == null ? null : tracker(module, paula);
        endReached = endMusic == null;
        if (endMusic != null) {
            endMusic.start();
            // Un pas derriere le lecteur : le morceau se tait avant de recommencer.
            paula.add(this::watchEnd);
        }
    }

    private double watchEnd() {
        if (endMusic == null || endReached) {
            return 0;
        }
        if (endMusic.loops() > 0) {
            endMusic.stop();
            endReached = true;
            return 0;
        }
        return 1.0 / IMAGES_PER_SECOND;
    }

    /** Vrai quand la musique de fin est passee, ou s'il n'y en a pas. */
    public boolean endReached() {
        return endReached;
    }

    private void silence() {
        paula.remove(feed);
        if (levelMusic != null) {
            levelMusic.stop();
        }
        if (endMusic != null) {
            endMusic.stop();
            endMusic = null;
        }
        paula.stopAll();
    }

    /** Enregistre un jeu MUET dans un fichier d'onde, ecrit a la fermeture. */
    public void record(Path file) {
        recorder = new WavRecorder(file, mixer.rate());
    }

    /** Ce niveau n'emet plus rien ; la sortie, elle, reste ouverte pour le suivant. */
    public void close() {
        silence();
        mixer.remove(paula);
        if (recorder != null) {
            recorder.write();
            recorder = null;
        }
    }
}
