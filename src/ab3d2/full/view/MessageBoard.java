package ab3d2.full.view;

import ab3d2.full.render.Text;

/**
 * LES MESSAGES du jeu : ce qui s'ecrit en haut a gauche quand on ramasse ou qu'on lit.
 *
 * <p>Le systeme tient en trois idees :
 *
 * <ul>
 *   <li>un ANNEAU de huit lignes. Pousser une ligne avance d'un cran, et la plus ancienne
 *       disparait. Rien n'est efface : l'anneau se parcourt de la plus vieille a la plus
 *       recente, et les cases vides sont sautees ;</li>
 *   <li>un BATTEMENT de deux secondes qui pousse une ligne VIDE. C'est ainsi, et seulement
 *       ainsi, que les messages finissent par s'en aller : rien ne les efface, ils sont
 *       repousses hors de l'anneau par du vide ;</li>
 *   <li>une ligne trop longue est COUPEE, au plus en cinq morceaux, chacun sur une ligne. La
 *       coupe se fait a la largeur reelle du texte, pas au nombre de caracteres.</li>
 * </ul>
 *
 * <p>Le jeu mesure le battement a l'horloge, pas aux images ; c'est pourquoi l'appelant donne
 * ici l'heure en millisecondes. A cinquante images par seconde les deux coincident, mais une
 * image qui traine ne doit pas ralentir les messages.
 */
public final class MessageBoard {

    /** La taille de l'anneau. */
    private static final int SIZE = 8;
    private static final int MASK = SIZE - 1;

    /** Le battement. */
    public static final long SCROLL_MS = 2000;

    /** Le delai pendant lequel {@link #pushOnce} refuse de se repeter. */
    private static final long REPEAT_MS = 2000;

    /** Combien de morceaux au plus pour une ligne coupee. */
    private static final int MAX_PIECES = 4;

    /** L'encre de chaque etiquette. */
    private static final int[] TAG_PENS = {255, 254, 125, 252};

    /** Le texte du niveau, en vert intense. */
    public static final int NARRATIVE = 0;

    /** Tout le reste, en demi-vert. */
    public static final int DEFAULT = 1;

    /** Les reglages, en gris-bleu. */
    public static final int OPTIONS = 2;

    /** Le nom de l'arme prise en main. */
    public static final int OTHER = 3;

    /** Les messages commencent a tant de pixels du bord. */
    static final int MARGIN = Text.MARGIN;

    /** Le plus large des caracteres de la police, et la bordure de la vue reduite. */
    private static final int WIDEST_CHAR = 7;
    private static final int BORDER = 16;

    private final Text police;
    private final String[] lignes = new String[SIZE];
    private final int[] etiquettes = new int[SIZE];

    /** La derniere case ecrite. */
    private int courante = SIZE - 1;

    /** Quand le prochain battement aura lieu. Nul au depart : le premier a lieu aussitot. */
    private long prochain;

    /** L'heure du dernier battement regarde, et jusqu'a quand un message repete est tu. */
    private long now;
    private long repeatAllowed;
    private String lastPushed;

    public MessageBoard(Text police) {
        this.police = police;
    }

    /** Vrai pour la grande vue ; faux, les messages tiennent en cinq lignes, sous la vue. */
    private boolean fullView = true;

    /** Vrai des qu'un message a ete pousse. */
    private boolean used;

    public void fullView(boolean on) {
        fullView = on;
    }

    boolean used() {
        return used;
    }

    /** La case suivante de l'anneau, plus court sous la vue reduite. */
    private int suivante(int n) {
        return fullView ? (n + 1) & MASK : n < MAX_PIECES ? n + 1 : 0;
    }

    private void pousser(String texte, int etiquette) {
        courante = suivante(courante);
        lignes[courante] = texte;
        etiquettes[courante] = etiquette;
    }

    /**
     * Une ligne, coupee si elle ne tient pas.
     *
     * @param texte      la ligne
     * @param etiquette {@link #NARRATIVE}, {@link #DEFAULT}, {@link #OPTIONS} ou {@link #OTHER}
     */
    public void push(String texte, int etiquette) {
        if (texte == null) {
            return;
        }
        lastPushed = null;
        used = true;
        int longueur = texte.length();
        // La ou meme les plus larges caracteres tiendraient, on ne mesure pas.
        int room = fullView ? 320 : 320 - 2 * BORDER;
        if (longueur <= room / WIDEST_CHAR - 2) {
            pousser(texte, etiquette);
            return;
        }
        int[] curseur = {0};
        int morceaux = MAX_PIECES;
        int depuis = 0;
        int reste = longueur;
        do {
            int tient = police.split(curseur, texte, reste, room - 2 * Text.CHAR_W);
            pousser(texte.substring(depuis, Math.min(depuis + tient, longueur)), etiquette);
            depuis = curseur[0];
            reste -= tient;
        } while (curseur[0] >= 0 && morceaux-- != 0);
    }

    /** Comme {@link #push}, mais se tait si ce message est le dernier et date de moins de deux secondes. */
    public void pushOnce(String texte, int etiquette) {
        if (texte.equals(lastPushed) && now < repeatAllowed) {
            return;
        }
        push(texte, etiquette);
        lastPushed = texte;
        repeatAllowed = now + REPEAT_MS;
    }

    /**
     * Toutes les deux secondes, une ligne VIDE entre dans l'anneau et
     * repousse les autres.
     */
    public void tick(long maintenant) {
        now = maintenant;
        if (maintenant >= prochain) {
            prochain = maintenant + SCROLL_MS;
            pousser(null, 0);
        }
    }

    /**
     * Les lignes, de la plus vieille a la plus recente.
     *
     * @param dst  le tampon d'ecran
     * @param span la distance d'une ligne de pixels a la suivante
     * @param x    le coin de la zone des messages
     * @param y    idem
     */
    public void draw(byte[] dst, int span, int x, int y) {
        int oldest = suivante(courante);
        int at = oldest;
        int lineY = y + MARGIN;
        do {
            if (lignes[at] != null) {
                police.prop(dst, span, lignes[at].length(), lignes[at], x + MARGIN, lineY,
                        TAG_PENS[etiquettes[at]]);
                lineY += Text.CHAR_H + Text.LINE_SPACING;
            }
            at = suivante(at);
        } while (at != oldest);
    }

    /** L'etat des lignes, pour y revenir apres un message de passage. */
    Runnable save() {
        String[] keptLines = lignes.clone();
        int[] keptTags = etiquettes.clone();
        int keptCurrent = courante;
        return () -> {
            System.arraycopy(keptLines, 0, lignes, 0, SIZE);
            System.arraycopy(keptTags, 0, etiquettes, 0, SIZE);
            courante = keptCurrent;
        };
    }
}
