package ab3d2.full.sound;

/**
 * OU LE SON SORT : pousser les octets melanges vers un haut-parleur. Une ligne
 * {@code javax.sound} sur un ordinateur, un {@code AudioTrack} sur un telephone.
 *
 * <p>Le format est toujours le meme : <b>seize bits signes, deux voies entrelacees, octet de
 * poids fort d'abord</b>, a la frequence que {@link Paula#sampleRate()} donne.
 */
public interface Sink {

    /**
     * Ouvre la sortie.
     *
     * @param rate       la frequence, en hertz
     * @param frameBytes combien d'octets une trame de melange produit
     * @return vrai si la machine a bien voulu d'une sortie audio
     */
    boolean open(int rate, int frameBytes);

    /**
     * Combien d'octets la file accepte encore.
     *
     * <p>C'est elle qui mene la cadence : tant qu'elle se vide, on melange. Rendre zero arrete
     * le melange sans rien casser.
     */
    int available();

    /** Pousse des octets deja melanges. */
    void write(byte[] pcm, int offset, int length);

    /** Rend la sortie. */
    void close();

    /** Une sortie qui n'existe pas : le jeu tourne, et reste muet. */
    Sink SILENT = new Sink() {
        @Override
        public boolean open(int rate, int frameBytes) {
            return false;
        }

        @Override
        public int available() {
            return 0;
        }

        @Override
        public void write(byte[] pcm, int offset, int length) {
        }

        @Override
        public void close() {
        }
    };
}
