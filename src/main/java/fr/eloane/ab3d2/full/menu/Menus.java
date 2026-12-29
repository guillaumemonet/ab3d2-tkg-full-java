package fr.eloane.ab3d2.full.menu;

import fr.eloane.ab3d2.full.Data;

/**
 * Les sept menus du jeu, lus dans son executable : textes, places et nombre d'items sont les siens.
 * Seul le choix du jeu a deux, DEATHMATCH ou CO-OP, est un ajout.
 */
public final class Menus {

    /** Le menu principal : ses items, dans l'ordre. Le premier porte le nom du niveau. */
    public static final int MAIN_LEVEL = 0;
    public static final int MAIN_TWO_PLAYERS = 1;
    public static final int MAIN_PLAY = 2;
    public static final int MAIN_CONTROLS = 3;
    public static final int MAIN_CREDITS = 4;
    public static final int MAIN_LOAD = 5;
    public static final int MAIN_SAVE = 6;

    /** La ligne de texte ou s'ecrit le nom du niveau. */
    public static final int MAIN_LEVEL_LINE = 2;

    /** Le menu du premier de deux joueurs : le titre mene au menu du second. */
    public static final int MASTER_TITLE = 0;
    public static final int MASTER_LEVEL = 1;
    public static final int MASTER_MODE = 2;
    public static final int MASTER_PLAY = 3;
    public static final int MASTER_CONTROLS = 4;

    static final String DEATHMATCH = "     DEATHMATCH     ";
    static final String COOP = "       CO-OP        ";

    /** Celui du second : le titre ramene au menu principal. */
    public static final int SLAVE_TITLE = 0;
    public static final int SLAVE_PLAY = 1;
    public static final int SLAVE_CONTROLS = 2;

    /** Les touches : onze sur la premiere page, six sur la seconde, puis la ligne qui en sort. */
    public static final int KEYS_ONE = 11;
    public static final int KEYS_TWO = 6;

    /** La colonne ou s'affiche la touche. */
    public static final int KEY_COLUMN = 17;

    /** Le nombre d'emplacements de sauvegarde, et la ligne du premier dans chacun des deux menus. */
    public static final int SLOTS = 5;
    public static final int LOAD_FIRST_LINE = 2;
    public static final int SAVE_FIRST_LINE = 1;

    private Menus() {
    }

    public static MenuDef main() {
        return read("ecran_principal");
    }

    public static MenuDef master() {
        return read("ecran_maitre").with(MASTER_MODE, DEATHMATCH);
    }

    public static MenuDef slave() {
        return read("ecran_esclave");
    }

    public static MenuDef keysOne() {
        return read("ecran_touches1");
    }

    public static MenuDef keysTwo() {
        return read("ecran_touches2");
    }

    /** Une nouvelle partie, cinq emplacements, et renoncer. */
    public static MenuDef load() {
        return read("ecran_charger");
    }

    /** Cinq emplacements, et renoncer. */
    public static MenuDef save() {
        return read("ecran_sauver");
    }

    private static MenuDef read(String name) {
        return MenuDef.read(Data.menu(name));
    }
}
