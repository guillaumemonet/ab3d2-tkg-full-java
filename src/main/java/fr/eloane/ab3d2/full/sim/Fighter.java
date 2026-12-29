package fr.eloane.ab3d2.full.sim;

/** Un joueur tel que les choses et les armes le voient : son corps, ce qu'il porte, ce qu'il demande. */
public final class Fighter {

    /** Vrai pour le second d'une partie a deux. */
    public final boolean second;
    public final PlayerSim body;
    public final Inventory inventory;

    /** Son arme, et la cadence de son tir ; null tant que rien ne le fait tirer. */
    Gunfire gunfire;
    public int gun;

    /** Il tient la detente, et il vient d'appuyer sur la touche d'action. */
    boolean fire;
    boolean tap;

    /** Vivant, tel que les deux programmes le savent au debut de l'image. */
    boolean standing = true;

    /** Le pas de son animation, tel que l'autre le voit. */
    public int animStep;

    /** Le chemin fait depuis ce pas ; et combien il en faut pour le suivant : un dixieme de seconde de marche. */
    private int walked;
    private static final int STRIDE = 40;

    public Fighter(PlayerSim body, Inventory inventory, boolean second) {
        this.body = body;
        this.inventory = inventory;
        this.second = second;
    }

    /**
     * L'animation suit ses jambes : arrete, il se tient droit ; en courant, il les bouge plus vite.
     *
     * <p>ECART VOULU. Le programme de 1996 avance d'un pas a chaque image, meme quand l'autre joueur
     * ne bouge pas ($407a62) : a cinquante images par seconde il courait sur place.
     *
     * @param steps combien de pas compte l'animation
     */
    void stride(int dx, int dz, int frames, int steps) {
        int path = (int) Math.sqrt((double) dx * dx + (double) dz * dz);
        if (path < frames) {
            walked = 0;
            animStep = 0;
            return;
        }
        walked += path;
        if (walked >= STRIDE) {
            walked = Math.min(walked - STRIDE, STRIDE);
            animStep = animStep + 1 < steps ? animStep + 1 : 0;
        }
    }

    public boolean alive() {
        return inventory.health() > 0;
    }
}
