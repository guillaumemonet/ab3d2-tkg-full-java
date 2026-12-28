package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.SinCos;
import fr.eloane.ab3d2.full.defs.Database;

import java.util.List;

/**
 * L'arme en main : un objet du monde, pas un decor plaque sur l'image.
 *
 * <p>Elle se tient exactement ou est l'oeil, tournee vers le joueur, et passe par le meme
 * eclairage et le meme dessin que tout ce qui l'entoure. A chaque image {@link #place} la repose
 * entierement, puis {@link #animate} y ajoute l'angle et la hauteur du pas d'animation courant :
 * c'est de la que vient le recul.
 *
 * <p>Le script d'animation commence par un pas qui boucle sur lui-meme, l'arme au repos. Tirer
 * saute au pas suivant, et la suite ramene au repos toute seule.
 */
public final class Weapon {

    private static final int HALF_TURN = 4096;

    /** De combien l'arme pend sous l'oeil, en hauteur du monde. */
    private static final int DROP = 10 * 128;

    /** Le type de dessin d'un modele en relief. */
    private static final int GFX_VECTOR = 1;

    /** Le rang de l'objet que l'arme choisie fait tenir, ou -1 si l'arme n'existe pas. */
    public int object = -1;

    public int angle;

    /** Le secteur de l'arme ; -1 quand le joueur est mort et ne tient plus rien. */
    public int zone = -1;

    /** Sa position dans le monde, en 16.16. */
    public int x;
    public int z;

    /** Sa hauteur de dessin. */
    public int height;

    /** Vrai a l'etage superieur du secteur. */
    public boolean upper;

    /** Le prochain pas d'animation. */
    public int step;

    /** Le pas que l'image courante montre, ou null si l'arme n'est pas dessinee. */
    public Database.AnimStep shown;

    /** Le type de dessin de l'objet montre : sprite, modele, ou miroitement. */
    public int gfxType;

    /**
     * Pose l'arme dans la main du joueur.
     *
     * @param gun    l'arme choisie
     * @param health la sante : un mort ne tient plus rien
     */
    public void place(PlayerSim p, Database glf, int gun, int health) {
        if (health <= 0) {
            zone = -1;
            shown = null;
            return;
        }
        Database.Gun held = glf.gun(gun);
        object = held == null ? -1 : held.gunObject();
        angle = (p.angPos + HALF_TURN) & SinCos.MASK;
        zone = p.zone;
        upper = p.stoodInTop;
        x = p.xOff;
        z = p.zOff;

        // Elle suit le balancement du pas, une fois et demie.
        int bob = p.bobbleY >> 8;
        height = (short) ((p.snapYOff + (p.height >> 2) + DROP >> 7) + bob + (bob >> 1));
    }

    /** Montre le pas d'animation courant et passe au suivant. A appeler apres {@link #place}. */
    public void animate(Database glf) {
        shown = null;
        Database.ObjectDef def = zone < 0 || object < 0 ? null : glf.object(object);
        if (def == null || def.activeAnim().isEmpty()) {
            return;
        }
        List<Database.AnimStep> script = def.activeAnim();
        if (step < 0 || step >= script.size()) {
            step = 0;
        }
        shown = script.get(step);
        gfxType = def.gfxType();
        if (gfxType == GFX_VECTOR) {
            angle = (angle + shown.word2()) & 0xFFFF;
        }
        height = (short) (height + 2 * shown.delta());
        step = shown.next();
    }

    /** Une balle vient de partir : l'animation du tir commence. */
    public void fire() {
        step = 1;
    }
}
