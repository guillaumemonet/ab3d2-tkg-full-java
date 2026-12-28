package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.defs.Database;

/**
 * La partie : ce qui survit a un niveau.
 *
 * <p>{@link World} ne connait qu'un niveau. Au-dessus, il y a le compte des seize niveaux et
 * l'inventaire de la partie, distinct de celui du joueur dans le niveau. Le second part d'une copie
 * du premier, et ne le remplace que si le niveau est fini : ce qu'on ramasse avant de mourir est
 * perdu, et l'on recommence avec ce qu'on avait en entrant.
 *
 * <p>La musique de fin appartient a la vue : {@link #endLevel()} change l'etat et dit ce qui est
 * arrive, et {@link #wrapIfFinished()} vient apres elle.
 */
public final class Campaign {

    public static final int LEVELS = 16;

    /** Ce qu'un niveau a donne. */
    public enum Outcome {
        /** Le joueur a atteint la sortie : on passe au suivant, et l'on emporte tout. */
        WON,
        /** Le joueur est mort : on recommence le meme, avec ce qu'on avait en entrant. */
        LOST
    }

    private final Database glf;

    private final Inventory party = new Inventory();

    /** Le rang du niveau ; il depasse le dernier entre la victoire finale et le retour au debut. */
    private int level;

    private boolean finishedLevel;

    /** Le niveau en cours, ou {@code null} tant qu'aucun n'a commence. */
    private World world;

    public Campaign(Database glf) {
        this.glf = glf;
        party.defaultGame(glf);
    }

    /** Le rang du niveau en cours, de zero a quinze. */
    public int level() {
        return level;
    }

    /** La lettre du niveau en cours : les seize fichiers vont de {@code a} a {@code p}. */
    public char letter() {
        return (char) ('a' + level);
    }

    /** Ce que la base de liaison dit de ce niveau : son nom, et sa musique. */
    public Database.LevelInfo info() {
        return level < glf.levels().size() ? glf.levels().get(level) : null;
    }

    /** Le niveau en cours. */
    public World world() {
        return world;
    }

    /** L'inventaire de la partie : ce qu'on emporte d'un niveau au suivant. */
    public Inventory party() {
        return party;
    }

    /** Se placer a un niveau donne, sans rien changer a l'inventaire. */
    public void goTo(int niveau) {
        level = Math.max(0, Math.min(LEVELS - 1, niveau));
    }

    /**
     * Monte le niveau, et y fait entrer le joueur avec l'inventaire de la partie : tourne vers le
     * nord, la premiere arme en main, quelles que soient celles qu'il porte.
     */
    public World begin() {
        finishedLevel = false;
        world = World.of(letter());
        world.objects.inventory.copyFrom(party);
        world.player.angPos = 0;
        world.gun = 0;
        return world;
    }

    /** Le niveau est fini, d'une facon ou d'une autre : seule la sante dit s'il est gagne. */
    public Outcome endLevel() {
        if (world == null || world.dead()) {
            return Outcome.LOST;
        }
        level++;
        finishedLevel = true;
        return Outcome.WON;
    }

    /** Apres le dernier niveau, une fois sa musique et l'epilogue passes, on revient au premier. */
    public void wrapIfFinished() {
        if (level == LEVELS) {
            level = 0;
        }
    }

    /** L'inventaire du joueur ne devient celui de la partie que si le niveau a ete fini. */
    public void carryInventory() {
        if (finishedLevel && world != null) {
            party.copyFrom(world.objects.inventory);
        }
    }

    /** Vrai si le dernier niveau a ete mene a son terme. */
    public boolean finishedLevel() {
        return finishedLevel;
    }

    /** Une partie neuve : retour au premier niveau, inventaire de depart. */
    public void newGame() {
        level = 0;
        finishedLevel = false;
        party.defaultGame(glf);
    }

    /** Le nom du niveau en cours, tel que la base de liaison le porte. */
    public String name() {
        Database.LevelInfo i = info();
        return i == null ? String.valueOf(letter()) : i.name();
    }

    /** Une partie neuve, avec les donnees du jeu. */
    public static Campaign start() {
        return new Campaign(Data.database());
    }
}
