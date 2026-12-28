package ab3d2.full.render;

import ab3d2.full.SinCos;
import ab3d2.full.level.Level;
import ab3d2.full.sim.ZoneLight;

import java.util.Arrays;
import java.util.List;

/**
 * L'ECLAIRAGE : combien de lumiere arrive en chaque point du decor.
 *
 * <p>Le rendu ne demande jamais « quelle est la lumiere ici ». Il lit une table, et cette table
 * est refaite a chaque image. Elle porte, pour chaque secteur, DIX points de bord et pour
 * chacun QUATRE valeurs : au sol, au plafond, et les deux memes a l'etage superieur. C'est elle
 * que les murs consultent pour leurs quatre coins, elle que les rendus interpoles attendent, et
 * elle que les lumieres mobiles modifient.
 *
 * <p>Trois choses s'y ajoutent, dans cet ordre.
 *
 * <p><b>Les lampes qui clignotent.</b> Sept sequences sont ecrites en dur dans le jeu — cinq
 * pulsations dephasees et deux scintillements — et chacune avance d'un cran par image, en
 * boucle. Un secteur ou un point ne nomme pas une luminosite mais, dans l'octet de poids fort
 * de sa valeur, l'une de ces sept sequences. Pour un SECTEUR la sequence remplace la valeur ;
 * pour un POINT elle s'y melange, l'octet fort portant alors deux champs — le quartet bas
 * nomme la sequence, le quartet haut donne son poids, de un a seize seiziemes. C'est ce qui
 * permet a une meme lampe de battre fort pres d'elle et a peine plus loin.
 *
 * <p><b>Le recalcul par image.</b> Il ne porte que sur les secteurs POTENTIELLEMENT VISIBLES
 * depuis celui du joueur. Les autres gardent ce qu'ils avaient : personne ne les regarde. Une
 * valeur brute tient sur un octet signe ; la table la porte a l'echelle du rendu en la
 * multipliant par trois cent quatre-vingt-dix-sept, en ecartant les valeurs negatives de six
 * cents, puis en decalant le tout de trois cents.
 *
 * <p>Ce decalage n'est pas une commodite d'ecriture : <b>trois cents est le maximum de
 * lumiere</b>, et plus la valeur monte, plus le point est sombre. Une lumiere mobile fait donc
 * DESCENDRE la valeur vers trois cents, et s'y arrete.
 *
 * <p><b>Les lumieres mobiles.</b> Un projectile en vol, une explosion, un monstre a torche :
 * ils eclairent les points de bord des secteurs potentiellement visibles depuis le leur, en
 * fonction de leur distance de Manhattan — la somme des deux ecarts, sans racine carree — et de
 * l'ecart de hauteur. Une torche ajoute un CONE : on tourne l'ecart dans son repere, et plus le
 * point s'ecarte de l'axe du regard, plus sa distance effective grandit.
 *
 * <p>Deux bizarreries du jeu sont gardees.
 *
 * <ul>
 *   <li>Quand les dix points de bord d'un secteur sont tous consommes, une torche perd son cone :
 *       les secteurs suivants sont alors eclaires tout autour.</li>
 *   <li>Quand un point tombe derriere la torche, il ne compte pas dans les dix : la lumiere
 *       deborde sur les points de bord — et sur les luminosites — des secteurs suivants. Les
 *       tables sont a plat pour que ce debordement retombe juste.</li>
 * </ul>
 *
 * <p>Ne sont pas portes l'assombrissement ni l'eclair ({@code Flash}) : rien dans la simulation
 * ne les appelle.
 */
public final class Lights implements ZoneLight {

    /** Combien de points de bord par secteur, et combien de valeurs par point. */
    public static final int POINTS = 10;
    public static final int SLOTS = 4;

    /** Les quatre valeurs d'un point : sol, plafond, sol superieur, plafond superieur. */
    public static final int FLOOR = 0;
    public static final int ROOF = 1;
    public static final int UPPER_FLOOR = 2;
    public static final int UPPER_ROOF = 3;

    /** Le maximum de lumiere : en dessous de trois cents, rien n'est plus clair. */
    private static final int BRIGHTEST = 300;

    /** Ce qui termine une sequence de clignotement. */
    private static final int LOOP = 999;

    /** Les sept sequences, ecrites en dur dans le jeu. */
    private static final int[][] FLICKER = {
        join(ramp(1, 20), ramp(20, 1)),
        join(ramp(9, 20), ramp(20, 1), ramp(1, 8)),
        join(ramp(17, 20), ramp(20, 1), ramp(1, 16)),
        join(ramp(16, 1), ramp(1, 20), ramp(20, 17)),
        join(ramp(8, 1), ramp(1, 20), ramp(20, 9)),
        join(same(20, 20), new int[] {1}, same(30, 20), new int[] {1},
                same(5, 20), new int[] {1}),
        join(new int[] {-10, -9, -6, -10, -6, -5, -5, -7, -5, -10, -9, -8, -7, -5, -5, -5, -5,
            -5, -5, -5, -5, -6, -7, -8, -9, -5, -10, -9, -10, -6, -5, -5, -5, -5, -5, -5, -5}),
    };

    /**
     * Ou en est chaque sequence, et ce qu'elle vaut a cette image.
     *
     * <p>La table de valeurs compte VINGT entrees pour sept sequences. Les treize autres restent
     * a zero, et un point qui en nomme une — rien ne l'en empeche, le champ a quatre bits — y
     * lit ce zero.
     */
    private final int[] cursor = new int[FLICKER.length];
    private final int[] flicker = new int[20];

    private final Level level;
    private final SinCos sinCos;

    /** Deux valeurs par secteur : l'etage bas, l'etage haut. */
    private final int[] zoneBright;

    /** Quarante valeurs par secteur : dix points de bord, quatre chacun. */
    private final int[] pointBright;

    /** Les memes tables, mises a plat pour qu'un debordement retombe sur le secteur suivant. */
    private final int[] rawBright;
    private final int[] border;

    /** Vrai tant que les lumieres mobiles ont le droit d'eclairer. */
    public boolean enabled = true;

    private int offTable;

    /**
     * Les hauteurs de CETTE image.
     *
     * <p>Un ascenseur monte, et la lumiere d'un tir ne porte plus sur le meme sol. Par defaut ce
     * sont celles du fichier ; le jeu pose les siennes.
     */
    private Heights hauteurs;

    /** Harnais et jeu : d'ou les hauteurs de secteur se lisent. */
    public void heights(Heights h) {
        this.hauteurs = h;
    }

    public Lights(Level level, SinCos sinCos) {
        this.level = level;
        this.hauteurs = Heights.of(level);
        this.sinCos = sinCos;
        int zones = level.zones().size();
        zoneBright = new int[2 * zones];
        pointBright = new int[POINTS * SLOTS * zones];
        rawBright = new int[POINTS * SLOTS * zones];
        border = new int[POINTS * zones];
        for (Level.Zone z : level.zones()) {
            List<Integer> raw = z.pointBrights();
            for (int i = 0; i < raw.size(); i++) {
                rawBright[z.id() * POINTS * SLOTS + i] = raw.get(i);
            }
            List<Integer> pts = z.borderPoints();
            for (int i = 0; i < pts.size(); i++) {
                border[z.id() * POINTS + i] = pts.get(i);
            }
        }
    }

    /** La luminosite d'un secteur : {@code upper} pour son etage haut. */
    public int zoneBright(int zone, boolean upper) {
        return zoneBright[zone * 2 + (upper ? 1 : 0)];
    }

    /** La luminosite d'un point de bord, dans l'un de ses quatre emplacements. */
    public int pointBright(int zone, int point, int slot) {
        return pointBright[zone * POINTS * SLOTS + point * SLOTS + slot];
    }

    /** La table entiere, pour qui la lit d'un seul tenant. */
    public int[] pointBrights() {
        return pointBright;
    }

    /** Ce que vaut une sequence de clignotement a cette image. */
    public int flicker(int which) {
        return flicker[which];
    }

    /**
     * Combien de fois une lumiere mobile a deborde des tables.
     *
     * <p>Seul le debordement du DERNIER secteur compte ici : il ne tombe nulle part, et on
     * renonce.
     */
    public int offTable() {
        return offTable;
    }

    public void clearOffTable() {
        offTable = 0;
    }

    // ===== les lampes qui clignotent =====

    /**
     * Avance les sept sequences d'un cran.
     *
     * <p>Une sequence qui atteint sa marque de fin reprend a son debut DANS LA MEME IMAGE : elle
     * ne perd donc pas une image a chaque tour.
     */
    public void tick() {
        for (int i = 0; i < FLICKER.length; i++) {
            int v = FLICKER[i][cursor[i]++];
            if (v == LOOP) {
                cursor[i] = 0;
                v = FLICKER[i][cursor[i]++];
            }
            flicker[i] = v;
        }
    }

    // ===== le recalcul par image =====

    /**
     * Refait la table pour tous les secteurs potentiellement visibles depuis {@code from}.
     *
     * <p>Les autres gardent ce qu'ils avaient : c'est voulu, et c'est pourquoi la table n'est
     * jamais entierement vraie — seulement vraie la ou l'on regarde.
     */
    public void frame(int zone) {
        if (zone >= 0 && zone < level.zones().size()) {
            frame(level.zones().get(zone));
        }
    }

    /** Le meme recalcul, le secteur deja trouve. */
    public void frame(Level.Zone from) {
        for (Level.Visible v : from.visible()) {
            int id = v.zone();
            Level.Zone zone = level.zones().get(id);
            zoneBright[id * 2] = zoneValue(zone.brightness());
            zoneBright[id * 2 + 1] = zoneValue(zone.upperBrightness());
            int at = id * POINTS * SLOTS;
            for (int i = 0; i < POINTS * SLOTS; i++) {
                pointBright[at + i] = pointValue(rawBright[at + i]);
            }
        }
    }

    /**
     * La luminosite d'un secteur.
     *
     * <p>Une valeur NEGATIVE est une luminosite fixe et s'en tient la. Une valeur positive dont
     * l'octet fort n'est pas nul nomme une sequence, qui remplace la valeur toute entiere — pas
     * de melange ici, contrairement aux points. Aucun secteur du jeu n'en nomme.
     */
    private int zoneValue(int brightness) {
        int sequence = brightness >> 8;
        int v = sequence > 0 ? flickerAt(sequence - 1) : brightness;
        return (short) (v * 32 / 20);                  // exe $4027f4
    }

    /**
     * La luminosite d'un point.
     *
     * <p>Le test qui decide s'il y a une sequence porte sur l'octet BAS : un point dont la
     * luminosite fixe est negative ne clignote jamais, quoi que porte son octet fort. Et le
     * melange lui-meme est ramene a un OCTET avant d'etre mis a l'echelle, ce qui le fait
     * reboucler s'il deborde.
     */
    private int pointValue(int raw) {
        int v = (byte) raw;
        int animation = (raw >> 8) & 0xFF;
        if (v >= 0 && animation != 0) {
            int weight = (animation >> 4) + 1;
            int gap = flickerAt((animation & 0xF) - 1) - v;
            v = (byte) (v + (gap * weight >> 4));
        }
        v = v * 31 / 20;                               // exe $402876
        if (v < 0) {
            v -= 600;
        }
        return v + BRIGHTEST;
    }

    /** Ce que vaut une sequence, zero pour celles qui n'existent pas. */
    private int flickerAt(int which) {
        return which >= 0 && which < flicker.length ? flicker[which] : 0;
    }

    // ===== les lumieres mobiles =====

    @Override
    public void brighten(int bright, int x, int z, int zone, int brightY) {
        if (!enabled || (short) bright > 0) {
            return;                                    // positif = un assombrissement, non porte
        }
        walk(bright, x, z, zone, brightY, -1);
    }

    @Override
    public void brightenAngle(int bright, int x, int z, int zone, int angle, int brightY) {
        if (!enabled) {
            return;
        }
        walk(bright, x, z, zone, brightY, angle);
    }

    /**
     * Parcourt les secteurs potentiellement visibles et eclaire leurs points de bord.
     *
     * <p>{@code angle} vaut {@code -1} pour une lumiere qui eclaire tout autour d'elle. Voir la
     * description de la classe pour la facon dont une torche perd son cone.
     */
    private void walk(int bright, int x, int z, int zone, int brightY, int angle) {
        if (zone < 0 || zone >= level.zones().size()) {
            offTable++;
            return;
        }
        boolean cone = angle >= 0;
        int sin = sinCos.sin(angle);
        int cos = sinCos.cos(angle);
        for (Level.Visible visible : level.zones().get(zone).visible()) {
            Level.Zone here = level.zones().get(visible.zone());
            int left = POINTS;
            for (int at = visible.zone() * POINTS; left > 0; at++) {
                if (at >= border.length) {
                    offTable++;
                    return;
                }
                if (border[at] < 0) {
                    break;                             // la liste du secteur s'arrete la
                }
                Level.Point p = level.points().get(border[at]);
                int dx = (short) (p.x() - x);
                int dz = (short) (p.z() - z);
                int near = (short) (Math.abs(dx) + Math.abs(dz));
                if (cone) {
                    int ahead = cos * dz + sin * dx;
                    if (ahead <= 0) {
                        // Le point est derriere la torche, ou exactement de cote : rien ne
                        // s'eclaire, et il ne compte pas. La boucle ne s'arrete que si l'ecart
                        // de profondeur est nul.
                        if (dz == 0) {
                            break;
                        }
                        continue;
                    }
                    int away = Math.max(0, 30 * 65536 - ahead);
                    int aside = Math.abs(dz * sin - dx * cos);
                    near = (short) (near + (((aside + away) << 2) >>> 16));
                }
                apply(here, at * SLOTS, bright, near, brightY);
                left--;
            }
            if (left == 0) {
                cone = false;                          // dix points eclaires : le cone est perdu
            }
        }
    }

    /**
     * Pose la lumiere sur les quatre valeurs d'un point.
     *
     * <p>Les deux premieres ne s'ecrivent que si la source est DANS l'etage bas du secteur, les
     * deux autres que si elle est dans l'etage haut. Une lumiere a hauteur de plafond n'eclaire
     * donc pas le sol de l'etage au-dessus.
     */
    private void apply(Level.Zone here, int slot, int bright, int near, int brightY) {
        int id = here.id();
        int sol = hauteurs.floor(id);
        int toit = hauteurs.ceiling(id);
        int solHaut = hauteurs.upperFloor(id);
        int toitHaut = hauteurs.upperCeiling(id);
        if (brightY <= sol && brightY >= toit) {
            one(slot + ROOF, toit, true, bright, near, brightY);
            one(slot + FLOOR, sol, false, bright, near, brightY);
        }
        if (brightY <= solHaut && brightY >= toitHaut) {
            one(slot + UPPER_FLOOR, solHaut, false, bright, near, brightY);
            one(slot + UPPER_ROOF, toitHaut, true, bright, near, brightY);
        }
    }

    /**
     * Une valeur, eclairee.
     *
     * <p>La valeur rangee est d'abord rendue POSITIVE, et ce changement de signe est definitif :
     * le signe disait qu'aucune lumiere mobile n'avait encore touche ce point, et il ne le dira
     * plus.
     */
    private void one(int slot, int y, boolean above, int bright, int near, int brightY) {
        int gap = y - brightY;
        if (above) {
            if (gap > 0) {
                return;                                // la source est sous ce plafond
            }
            gap = -gap;
        } else if (gap < 0) {
            return;                                    // la source est sous ce sol
        }
        int v = (short) (((short) (near + (gap >> 7)) >> 5) + bright);
        if (v >= 0) {
            return;                                    // trop loin pour que cela se voie
        }
        pointBright[slot] = Math.max(BRIGHTEST, v + Math.abs(pointBright[slot]));
    }

    private static int[] ramp(int from, int to) {
        int n = Math.abs(to - from) + 1;
        int step = to >= from ? 1 : -1;
        int[] out = new int[n];
        for (int i = 0, v = from; i < n; i++, v += step) {
            out[i] = v;
        }
        return out;
    }

    private static int[] same(int n, int v) {
        int[] out = new int[n];
        Arrays.fill(out, v);
        return out;
    }

    private static int[] join(int[]... parts) {
        int n = 1;
        for (int[] p : parts) {
            n += p.length;
        }
        int[] out = new int[n];
        int at = 0;
        for (int[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        out[at] = LOOP;
        return out;
    }
}
