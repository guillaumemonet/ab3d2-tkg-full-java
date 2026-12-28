package fr.eloane.ab3d2.full.defs;

import java.util.List;

/**
 * La base de liaison du jeu : ce que sont les monstres, les objets, les armes et les projectiles.
 * Un niveau n'y renvoie que par des rangs.
 *
 * @param floorFile   le fichier des textures de sol
 * @param textureFile celui des textures de modeles
 */
public record Database(
        List<LevelInfo> levels,
        List<Resource> wallTextures,
        String floorFile,
        String textureFile,
        List<Resource> spriteSheets,
        List<List<Frame>> frames,
        List<Resource> vectorModels,
        List<ObjectDef> objects,
        List<AlienDef> aliens,
        List<Gun> guns,
        List<Shoot> alienShots,
        List<BulletDef> bullets,
        List<FloorType> floors,
        List<Integer> ambientSfx,
        List<String> soundFiles,
        int player1Graphic,
        int player2Graphic) {

    /** La definition d'objet de rang {@code i}, ou {@code null} s'il n'y en a pas. */
    public ObjectDef object(int i) {
        return i >= 0 && i < objects.size() ? objects.get(i) : null;
    }

    /** La definition de monstre de rang {@code i}, ou {@code null}. */
    public AlienDef alien(int i) {
        return i >= 0 && i < aliens.size() ? aliens.get(i) : null;
    }

    /** L'arme de rang {@code i}, ou {@code null}. */
    public Gun gun(int i) {
        return i >= 0 && i < guns.size() ? guns.get(i) : null;
    }

    /** Le projectile de rang {@code i}, ou {@code null}. */
    public BulletDef bullet(int i) {
        return i >= 0 && i < bullets.size() ? bullets.get(i) : null;
    }

    /** La facon de tirer du monstre de rang {@code i}, ou {@code null}. */
    public Shoot alienShot(int i) {
        return i >= 0 && i < alienShots.size() ? alienShots.get(i) : null;
    }

    /** Le fichier de la table d'ombrage, que les sols et les modeles en relief se partagent. */
    public String texturePaletteFile() {
        return textureFile + ".pal";
    }

    /** Un niveau : son nom affiche et la musique qui l'accompagne. */
    public record LevelInfo(int index, char letter, String name, String music) { }

    /**
     * Une image d'une feuille de sprites.
     *
     * @param strip  rang de sa premiere bande dans la table des bandes
     * @param down   ou elle commence dans la bande
     * @param half   sa demi-largeur en bandes ; la largeur vaut {@code 2*half - 1}, plus une
     * @param halfH  sa demi-hauteur, prise de la meme facon
     */
    public record Frame(int strip, int down, int half, int halfH) { }

    /** Un fichier de graphismes designe par son rang. */
    public record Resource(int index, String file) {

        /** Le nom sans son chemin ni son extension. */
        public String name() {
            int slash = Math.max(file.lastIndexOf('/'), file.lastIndexOf('\\'));
            String base = slash < 0 ? file : file.substring(slash + 1);
            int dot = base.lastIndexOf('.');
            return dot < 0 ? base : base.substring(0, dot);
        }
    }

    /**
     * Un pas d'un script d'animation. Il dure une image et porte le rang du suivant ; un pas qui se
     * designe lui-meme fige l'animation.
     *
     * @param gfx   la feuille de sprites, ou le modele en relief
     * @param word2 donnee de dessin pour un sprite, increment d'angle pour un modele
     * @param delta ajoute, double, a la hauteur de l'entite
     * @param next  le pas suivant
     */
    public record AnimStep(int gfx, int frame, int word2, int delta, int next) { }

    /**
     * Ce qu'un objet pose dans un niveau est et fait. Il a deux scripts d'animation, au repos et
     * active.
     *
     * @param ammoGive ce que son ramassage ajoute aux consommables, case par case
     * @param gunGive  ce que son ramassage ajoute aux objets d'inventaire : armes, jetpack
     */
    public record ObjectDef(
            int index,
            String name,
            int behaviour,
            int gfxType,
            int activeTimeout,
            int hitPoints,
            int collideRadius,
            int collideHeight,
            int floorCeiling,
            int lockToWall,
            int sfx,
            List<Integer> ammoGive,
            List<Integer> gunGive,
            List<AnimStep> idleAnim,
            List<AnimStep> activeAnim) {

        /** Vrai si l'objet se dessine comme un modele en trois dimensions. */
        public boolean isVector() {
            return gfxType == 1;
        }

        /** Vrai si l'objet pend au plafond au lieu de reposer sur le sol. */
        public boolean onCeiling() {
            return floorCeiling != 0;
        }
    }

    /**
     * Une image d'une animation de monstre.
     *
     * @param gfx     la feuille de sprites ; negatif, l'animation est finie et reboucle
     * @param frame   le numero d'image, augmente de un ; negatif, l'image est retournee
     * @param sfx     le bruit a jouer, augmente de un
     * @param action  mordre ou tirer sur cette image
     * @param special saut ou attente, codes
     * @param aux     un objet auxiliaire accroche a l'image, comme la flamme d'un lance-flammes
     */
    public record AlienFrame(
            int gfx,
            int frame,
            int word2,
            int sfx,
            int action,
            int special,
            int aux,
            int auxX,
            int auxY) {

        /** Vrai si cette image ferme l'animation. */
        public boolean isEnd() {
            return gfx < 0;
        }
    }

    /**
     * Ce qu'un monstre est, et sa conduite : par defaut, en reponse, en poursuite, en retraite,
     * chacune avec sa vitesse et sa duree. Les degats qu'il encaisse le font passer de l'une a
     * l'autre.
     *
     * @param anims onze animations (marcher de face, de dos, de profil, attaquer, etre touche, mourir)
     */
    public record AlienDef(
            int index,
            String name,
            int gfxType,
            int bright,
            int hitPoints,
            int height,
            int girth,
            int bulletType,
            int splatType,
            int auxiliary,
            int reactionTime,
            int defaultBehaviour,
            int defaultSpeed,
            int responseBehaviour,
            int responseSpeed,
            int responseTimeout,
            int followupBehaviour,
            int followupSpeed,
            int followupTimeout,
            int retreatBehaviour,
            int retreatSpeed,
            int retreatTimeout,
            int damageToRetreat,
            int damageToFollowup,
            List<List<AlienFrame>> anims) {

        /** Vrai si le monstre se dessine comme un modele en trois dimensions. */
        public boolean isVector() {
            return gfxType == 1;
        }
    }

    /**
     * Comment une chose tire : quel projectile, a quelle cadence, par combien.
     *
     * <p>Le jeu lit aussi ces nombres, sans doute par erreur, comme les hauteurs des entites dans
     * leurs collisions entre elles.
     */
    public record Shoot(int bulletType, int delay, int bulletCount, int sfx) { }

    /** Une arme du joueur : sa facon de tirer, et l'objet qui la represente en main. */
    public record Gun(int index, String name, Shoot shoot, int gunObject) { }

    /**
     * Un projectile : comment il vole et ce qu'il fait en arrivant.
     *
     * @param hitScan  non nul pour un trait instantane, qui touche des qu'il part
     * @param animData l'animation du vol
     * @param popData  l'animation de l'impact
     */
    public record BulletDef(
            int index,
            String name,
            int hitScan,
            int gravity,
            int lifetime,
            int ammoInClip,
            int bounceHoriz,
            int bounceVert,
            int hitDamage,
            int explosiveForce,
            int speed,
            int animFrames,
            int popFrames,
            int bounceSfx,
            int impactSfx,
            int graphicType,
            int impactGraphicType,
            List<AnimStep> animData,
            List<AnimStep> popData) {

        /** Vrai si le tir touche instantanement, sans projectile a faire voyager. */
        public boolean isHitScan() {
            return hitScan != 0;
        }
    }

    /** Un type de sol : ce qu'il coute de s'y tenir, et le bruit qu'on y fait en marchant. */
    public record FloorType(int index, int damage, int sfx) { }
}
