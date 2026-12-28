package ab3d2.full.level;

import java.util.List;

/**
 * Un niveau, en objets.
 *
 * <p>X et Z sont dans le plan ; les hauteurs croissent vers le BAS.
 *
 * @param letter        la lettre du niveau, {@code a} a {@code p}
 * @param messages      les dix textes du niveau, affiches au ramassage ou a la mort
 * @param points        sommets du decor, partages par les aretes et les secteurs
 * @param controlPoints maillage de navigation des monstres
 * @param walkRoutes    chemins entre points de controle, a pied (voir {@link #nextControlPoint})
 * @param flyRoutes     les memes, en volant
 * @param entities      monstres et objets poses dans le niveau
 * @param objectPoints  combien d'entites ont un point a elles : toutes sauf les auxiliaires
 * @param playerEntity  le rang de l'entite du joueur
 * @param playerShotEntity le rang du premier emplacement de tir du joueur
 * @param alienShotEntity  celui du premier emplacement de tir des monstres
 * @param missHeight    la hauteur que porte l'entite qui suit la derniere
 */
public record Level(
        char letter,
        List<String> messages,
        Start start1,
        Start start2,
        List<Point> points,
        List<ControlPoint> controlPoints,
        int[] walkRoutes,
        int[] flyRoutes,
        List<Entity> entities,
        int objectPoints,
        List<Edge> edges,
        List<Zone> zones,
        List<Liftable> doors,
        List<Liftable> lifts,
        List<Water> waters,
        List<Switch> switches,
        List<Clip> clips,
        List<Link> links,
        int exitZone,
        int playerEntity,
        int playerShotEntity,
        int alienShotEntity,
        int missHeight) {

    /**
     * Le rang de l'entite qui porte l'arme en main : deux apres celle du joueur, c'est tout ce qui
     * la distingue. Un modele a profondeur nulle est derriere l'oeil et ne se dessine pas ;
     * celle-la, si.
     */
    public int weaponEntity() {
        return playerEntity + 2;
    }

    /** Position de depart d'un joueur. */
    public record Start(int x, int z, int zone) { }

    /** Un sommet du decor. */
    public record Point(int x, int z) { }

    /** Un point du maillage de navigation. */
    public record ControlPoint(int x, int z, int y, int extra) { }

    /** Ce qu'une entite est : un monstre, ou un objet pose. */
    public enum Kind {
        /** Monstre. */
        ALIEN,
        /** Objet : ramassable, decor anime, interrupteur. */
        OBJECT,
        /**
         * Auxiliaire : une chose accrochee a une autre. Elle se dessine au point de l'entite
         * SUIVANTE, decalee de ses deux champs d'ecart, et n'a pas de point a elle.
         */
        AUX,
        /** Projectile, joueur — pas de definition dans les tables. */
        OTHER;

        /** Le type d'entite correspondant au code brut du fichier. */
        public static Kind of(int typeId) {
            return switch (typeId) {
                case 0 -> ALIEN;
                case 1 -> OBJECT;
                case 3 -> AUX;
                default -> OTHER;
            };
        }
    }

    /**
     * Une entite posee dans le niveau.
     *
     * @param kind       monstre, objet, ou autre
     * @param def        index dans la table de definitions correspondant au {@code kind}
     * @param x          position dans le plan
     * @param z          position dans le plan
     * @param zone       secteur de depart ; negatif : retiree du niveau
     * @param upperZone  l'etage, 0 en bas et 255 en haut. Une entite du niveau n porte une autre valeur
     *                   et n'est donc d'aucun des deux
     * @param brightness luminosite propre, ajoutee a celle de la distance
     * @param unlocks    les portes et ascenseurs que cette entite VERROUILLE tant qu'elle est la, un
     *                   bit chacun : les portes en moitie haute, les ascenseurs en basse
     * @param message    index du texte du niveau a afficher, ou -1
     * @param angle      orientation de depart
     * @param hitPoints  points de vie de depart, pour un monstre
     * @param team       equipe du monstre, negative s'il n'en a pas
     * @param mode       conduite de depart
     * @param controlPoint       point du maillage ou le monstre se trouve
     * @param targetControlPoint celui vers lequel il se dirige
     * @param height     hauteur de dessin et de collision
     * @param animStart  le pas d'animation de depart : deux lampes voisines en ont de differents, pour
     *                   ne pas clignoter ensemble
     * @param point      son rang parmi les entites qui ont un point ; une auxiliaire porte celui de
     *                   l'entite qui la suit
     */
    public record Entity(
            Kind kind,
            int def,
            int x,
            int z,
            int zone,
            int upperZone,
            int brightness,
            int unlocks,
            int message,
            int angle,
            int hitPoints,
            int team,
            int mode,
            int controlPoint,
            int targetControlPoint,
            int height,
            int animStart,
            int point) {

        /** Vrai si l'entite tient la cle d'au moins une porte ou un ascenseur. */
        public boolean holdsKey() {
            return unlocks != 0;
        }
    }

    /**
     * Une arete : un segment du plan, qui separe deux secteurs ou ferme le decor.
     *
     * @param x        origine
     * @param z        origine
     * @param dx       vecteur, de l'origine vers l'autre bout
     * @param dz       vecteur
     * @param joinZone secteur de l'autre cote, ou -1 si l'arete est un mur plein
     * @param divider  diviseur du test de cote, precalcule par l'editeur
     * @param normalX  normale, precalculee par l'editeur : la collision s'en sert pour ecarter le point
     *                 teste du mur, de la largeur de ce qui bouge
     * @param normalZ  l'autre composante de la normale
     */
    public record Edge(int x, int z, int dx, int dz, int joinZone, int divider,
            int normalX, int normalZ) {

        /** Vrai si rien ne passe : l'arete est un mur. */
        public boolean solid() {
            return joinZone < 0;
        }
    }

    /**
     * Un secteur.
     *
     * <p>Il peut avoir un second etage : deux pieces au meme endroit du plan.
     *
     * <p>{@code brightness} est signe : negatif, c'est une luminosite fixe ; positif, son octet
     * fort, s'il n'est pas nul, designe une lumiere animee.
     *
     * @param edgeList les aretes : le contour, qui sert au dessin du sol et du plafond, puis -1, puis
     *                 celles qui ne servent qu'a la collision, puis -2
     */
    public record Zone(
            int id,
            int floor,
            int ceiling,
            int upperFloor,
            int upperCeiling,
            int water,
            int brightness,
            int upperBrightness,
            int controlPoint,
            int upperControlPoint,
            int ambientSoundMask,
            int upperAmbientSoundMask,
            boolean drawBackdrop,
            int echo,
            int teleportZone,
            int teleportX,
            int teleportZ,
            int floorSound,
            int upperFloorSound,
            int pointCount,
            List<Integer> edgeList,
            List<Visible> visible,
            List<Integer> borderPoints,
            List<Integer> pointBrights,
            Graphics lower,
            Graphics upper) {

        /**
         * Les luminosites de points mises a l'echelle du rendu : multipliees par 31, divisees par
         * 20 vers zero comme en 1996 (exe $402876), les negatives encore baissees de 600, puis le
         * tout releve de 300. Les monstres s'en servent aussi, pour juger si une piece est assez
         * sombre pour s'y cacher.
         *
         * <p>L'octet fort de la valeur brute designe une lumiere animee, qui vient jouer
         * par-dessus.
         */
        public List<Integer> litPointBrights() {
            List<Integer> out = new java.util.ArrayList<>(pointBrights.size());
            for (int raw : pointBrights) {
                int v = (byte) raw * 31 / 20;
                out.add(v < 0 ? v - 300 : v + 300);
            }
            return List.copyOf(out);
        }

        /**
         * Les points de bord : la liste s'arrete a sa premiere valeur negative, et n'en porte
         * jamais plus de dix ici, meme quand celle du fichier deborde chez le secteur suivant.
         */
        public List<Integer> border() {
            List<Integer> out = new java.util.ArrayList<>();
            for (int p : borderPoints) {
                if (p < 0) {
                    break;
                }
                out.add(p);
            }
            return List.copyOf(out);
        }

        /** Vrai si l'etage superieur a son propre habillage. */
        public boolean hasUpperGraphics() {
            return upper != null;
        }

        /** Vrai si le secteur a un second etage. */
        public boolean hasUpperFloor() {
            return upperFloor != floor || upperCeiling != ceiling;
        }

        /** Vrai si le secteur teleporte ailleurs. */
        public boolean teleports() {
            return teleportZone >= 0;
        }

        /** Les aretes du contour. */
        public List<Integer> outline() {
            List<Integer> out = new java.util.ArrayList<>();
            for (int e : edgeList) {
                if (e < 0) {
                    break;
                }
                out.add(e);
            }
            return List.copyOf(out);
        }
    }

    /**
     * Un secteur potentiellement visible depuis un autre, et par quelle ouverture. Un monstre ne
     * regarde que les secteurs de cette liste.
     *
     * @param clip le groupe de points qui retrecit le champ en passant par cette ouverture, ou
     *             {@code null} si la vue est degagee
     * @param orderMask ce que l'editeur a deja tranche sur l'ordre de dessin : trois bits par arete du
     *                  secteur
     */
    public record Visible(int zone, Clip clip, int orderMask) {

        /** Vrai si traverser cette ouverture ne retrecit pas le champ de vision. */
        public boolean open() {
            return clip == null;
        }
    }

    /**
     * Un groupe de points qui resserre le champ de vision au passage d'une ouverture. Le rendu tire
     * de chacun une abscisse a l'ecran et ne garde, de chaque cote, que la plus contraignante. Un
     * cote peut etre vide.
     *
     * @param wordIndex son identite : son rang dans la table du fichier
     * @param left      les sommets du decor qui bornent la vue a gauche
     * @param right     ceux qui la bornent a droite
     */
    public record Clip(int wordIndex, List<Integer> left, List<Integer> right) { }

    /**
     * Les deux voisins d'un sommet du decor, le long de la paroi.
     *
     * <p>Un sommet ne borne la vue que si la paroi continue du bon cote derriere lui : le rendu
     * compare son abscisse a l'ecran a celle de son voisin. Les quinze derniers sommets d'un niveau
     * n'ont pas de voisins, et aucune decoupe ne les cite.
     *
     * @param right le voisin a regarder quand le sommet borne la vue a DROITE
     * @param left  le voisin a regarder quand il la borne a GAUCHE
     */
    public record Link(int right, int left) { }

    /**
     * L'habillage d'un etage de secteur : la suite de commandes que le rendu execute. Leur ordre
     * compte : le sol avant les objets, l'eau entre les deux.
     *
     * @param offset son identite : sa position dans le fichier
     */
    public record Graphics(int zone, int offset, List<Paint> program) { }

    /** Une commande du programme d'habillage. */
    public sealed interface Paint
            permits Wall, Flat, Objects, Sky, Unknown {

        /** La tete de la commande : son code dans l'octet bas, des indicateurs dans l'octet haut. */
        int tag();
    }

    /**
     * Un pan de mur, entre deux points du decor.
     *
     * @param offset     son identite : sa position dans le fichier. C'est par elle que les portes et les
     *                   interrupteurs designent un mur
     * @param leftSlot   le point lumineux du secteur qui eclaire le bout gauche
     * @param rightSlot  celui du bout droit
     * @param heightMask la hauteur de la texture moins un, une puissance de deux
     * @param widthMask  sa largeur moins un, de meme
     * @param top        haut du pan
     * @param bottom     bas du pan ; s'il n'est pas sous le haut, le mur ne se dessine pas
     */
    public record Wall(
            int tag,
            int offset,
            int leftPoint,
            int rightPoint,
            int leftSlot,
            int rightSlot,
            int length,
            int fromTile,
            int textureY,
            int texture,
            int heightMask,
            int heightShift,
            int widthMask,
            int brightRow,
            int top,
            int bottom,
            int brightOffset,
            int otherZone) implements Paint {

        /** La taille d'un pan dans le fichier, sans sa tete. */
        public static final int SIZE = 28;

        /** Vrai si ce mur figure sur la carte automatique. */
        public boolean onMap() {
            return (tag & 0x8000) == 0;
        }

        /** L'emplacement de ce mur sur la carte automatique, si {@link #onMap()}. */
        public int mapSlot() {
            return (tag >>> 8) & 0x0F;
        }

        /** Vrai si la carte automatique doit tracer ce mur comme une porte. */
        public boolean mapDoor() {
            return (tag & 0x1000) != 0;
        }

        /** L'abscisse de depart de la texture, en pixels ; elle reboucle sur seize bits. */
        public int textureX() {
            return (short) (fromTile << 4);
        }

        /** Le haut du pan, en unites du monde. */
        public int topWorld() {
            return top >> 8;
        }

        /** Le bas du pan, en unites du monde. */
        public int bottomWorld() {
            return bottom >> 8;
        }
    }

    /**
     * Une surface horizontale : sol, plafond ou plan d'eau.
     *
     * @param offset  son identite : sa position dans le fichier
     * @param y       sa hauteur
     * @param outline son contour ; le dernier point repete le premier
     * @param tile    la position de sa tuile dans {@link FloorTexture}
     */
    public record Flat(
            int tag,
            int offset,
            Surface kind,
            int y,
            List<FlatPoint> outline,
            int scale,
            int tile,
            int light) implements Paint {

        /**
         * Les sommets du contour, sans le point de fermeture : les points de bord du secteur, dans
         * le meme ordre.
         */
        public List<FlatPoint> corners() {
            return outline.subList(0, outline.size() - 1);
        }

        /** Le numero de la tuile, de 0 a 15. */
        public int tileIndex() {
            return (tile >>> 8) * 4 + (tile & 0xFF);
        }
    }

    /** Ce qu'une surface horizontale represente. */
    public enum Surface {
        /** Le sol. */
        FLOOR,
        /** Le plafond. */
        CEILING,
        /** La surface de l'eau. */
        WATER;

        /** La surface correspondant au code de commande. */
        public static Surface of(int opcode) {
            return switch (opcode) {
                case 1 -> FLOOR;
                case 2 -> CEILING;
                default -> WATER;
            };
        }
    }

    /** Un sommet du contour : le point du decor, et le point lumineux du secteur qui l'eclaire. */
    public record FlatPoint(int point, int slot) { }

    /** Le moment ou le rendu dessine les objets du secteur, par rapport au plan d'eau. */
    public record Objects(int tag, Moment moment) implements Paint {

        /** A quel moment de la traversee du secteur les objets viennent. */
        public enum Moment {
            /** Avant le plan d'eau. */
            BEFORE_WATER,
            /** Apres le plan d'eau. */
            AFTER_WATER,
            /** Sur toute la hauteur du secteur. */
            WHOLE_ROOM;

            /** Le moment que le fichier designe par ce nombre. */
            public static Moment of(int v) {
                if (v < 1) {
                    return BEFORE_WATER;
                }
                return v == 1 ? AFTER_WATER : WHOLE_ROOM;
            }
        }
    }

    /** Le ciel. */
    public record Sky(int tag) implements Paint { }

    /** Une commande dont le code n'est pas reconnu ; le rendu l'ignore. */
    public record Unknown(int tag) implements Paint { }

    /**
     * Une eau qui monte et descend entre deux bornes. Tous les niveaux en portent vingt et une,
     * toutes inertes : la mecanique existe, aucune carte ne s'en sert.
     *
     * @param top      le niveau le plus haut, donc la plus petite valeur
     * @param bottom   le niveau le plus bas
     * @param position le niveau de depart
     * @param speed    de combien il bouge par image, signe
     * @param zones    les secteurs qui recoivent ce niveau
     * @param graphics pour chaque secteur, la position de sa surface d'eau dans le fichier
     */
    public record Water(int index, int top, int bottom, int position, int speed,
                        List<Integer> zones, List<Integer> graphics) {
    }

    /**
     * Une porte ou un ascenseur. Une porte deplace le plafond de son secteur, un ascenseur son sol
     * ; les deux deforment au passage les murs que {@code walls} designe.
     *
     * @param bottom       position basse de la course
     * @param top          position haute
     * @param openDuration temps passe ouvert avant de se refermer
     * @param position     position de depart
     * @param zone         le secteur dont le plafond ou le sol bouge
     * @param openBits     condition d'ouverture : 0 et 1 demandent la touche d'action, 4 s'ouvre tout seul
     *                     a l'approche
     * @param closeBits    condition de fermeture
     * @param graphics     la surface qui bouge : sa position dans le fichier
     */
    public record Liftable(
            int index,
            int bottom,
            int top,
            int openSpeed,
            int closeSpeed,
            int openDuration,
            int openingSound,
            int closingSound,
            int openedSound,
            int closedSound,
            int x,
            int z,
            int position,
            int speed,
            int zone,
            int openBits,
            int closeBits,
            int graphics,
            List<Wall> walls) {

        /** Vrai si la porte s'ouvre d'elle-meme, sans que le joueur ait a agir. */
        public boolean automatic() {
            return openBits == 4;
        }

        /**
         * Un mur deforme par le mouvement.
         *
         * @param edge       l'arete concernee
         * @param graphics   le pan de mur : sa position dans le fichier
         * @param textureTop base du decalage vertical de la texture, dont le jeu retranche la position
         */
        public record Wall(int edge, int graphics, int textureTop) { }
    }

    /**
     * Un interrupteur mural, que le joueur actionne en s'en approchant et qui change la texture de
     * son mur. Aucun des seize niveaux n'en active un seul, mais ils ont tous huit emplacements.
     *
     * @param enabled faux si l'emplacement est vide
     * @param point   premier des deux points consecutifs dont l'interrupteur occupe le milieu
     * @param wall    le pan de mur dont il change la texture : sa position dans le fichier
     */
    public record Switch(int index, boolean enabled, int point, int wall) {

        /** Le bit des conditions du niveau que cet interrupteur bascule. */
        public int conditionBit() {
            return 4 + index;
        }
    }

    /**
     * Point de controle suivant sur le chemin de {@code from} vers {@code to}, ou -1 s'il n'y en a
     * pas.
     */
    public int nextControlPoint(boolean flying, int from, int to) {
        int next = route(flying, from, to) & 0x7F;
        return next == 0x7F ? -1 : next;
    }

    /** Vrai si la liaison n'est empruntable qu'a vue. */
    public boolean routeOnlyWhenSeen(boolean flying, int from, int to) {
        return (route(flying, from, to) & 0x80) != 0;
    }

    private int route(boolean flying, int from, int to) {
        return (flying ? flyRoutes : walkRoutes)[from * ROUTE_STRIDE + to];
    }

    /** Une ligne des tables de chemins, quel que soit le nombre de points du niveau. */
    public static final int ROUTE_STRIDE = 100;
}
