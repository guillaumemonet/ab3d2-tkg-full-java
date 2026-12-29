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

    /** Le pas de son animation, tel que l'autre le voit. */
    public int animStep;

    public Fighter(PlayerSim body, Inventory inventory, boolean second) {
        this.body = body;
        this.inventory = inventory;
        this.second = second;
    }

    public boolean alive() {
        return inventory.health() > 0;
    }
}
