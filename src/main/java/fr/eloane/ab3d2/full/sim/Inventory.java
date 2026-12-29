package fr.eloane.ab3d2.full.sim;

import fr.eloane.ab3d2.full.defs.Database;

import java.util.Arrays;
import java.util.List;

/**
 * Ce que le joueur porte.
 *
 * <p>Deux tableaux : 22 consommables (sante, carburant du jetpack, puis une munition par type de
 * projectile) et 12 objets (bouclier, jetpack, dix armes). Une chose a ramasser porte les memes
 * tableaux dans sa definition.
 *
 * <p>Regle de 1996 (exe $4145a4) : tout se ramasse, sans plafond ni refus. Les limites et le
 * message « je ne peux pas en porter plus » sont des ajouts de Rebuilt.
 */
public final class Inventory {

    public static final int NUM_CONSUMABLES = 22;
    public static final int NUM_ITEMS = 12;

    /** La premiere arme parmi les objets. */
    public static final int WEAPON_START = 2;

    static final int HEALTH = 0;
    /** La premiere munition parmi les consommables. */
    static final int AMMO_START = 2;

    /** Ce qu'une partie neuve donne : sa sante, et des munitions pour la premiere arme. */
    private static final int START_HEALTH = 200;
    private static final int START_AMMO = 20;

    public final int[] consumables = new int[NUM_CONSUMABLES];
    public final int[] items = new int[NUM_ITEMS];

    /**
     * Ramasse une chose : les consommables s'ajoutent, les objets s'acquierent. Sans plafond, un
     * compte finit par reboucler sur seize bits.
     */
    public void add(List<Integer> give, List<Integer> giveItems) {
        for (int n = 0; n < NUM_CONSUMABLES; n++) {
            consumables[n] = (short) (consumables[n] + at(give, n));
        }
        for (int n = 0; n < NUM_ITEMS; n++) {
            items[n] |= at(giveItems, n);
        }
    }

    private static int at(List<Integer> list, int i) {
        return list != null && i < list.size() ? list.get(i) : 0;
    }

    public int health() {
        return consumables[HEALTH];
    }

    /** Les munitions d'un type de projectile. */
    public int ammo(int bulletType) {
        return hasSlot(bulletType) ? consumables[AMMO_START + bulletType] : 0;
    }

    public void setAmmo(int bulletType, int value) {
        if (hasSlot(bulletType)) {
            consumables[AMMO_START + bulletType] = value;
        }
    }

    private static boolean hasSlot(int bulletType) {
        return bulletType >= 0 && AMMO_START + bulletType < NUM_CONSUMABLES;
    }

    /** Une partie neuve : la premiere arme, et vingt coups de son type de projectile. */
    public void defaultGame(Database glf) {
        clear();
        consumables[HEALTH] = START_HEALTH;
        items[WEAPON_START] = 0xFF;
        Database.Gun first = glf == null ? null : glf.gun(0);
        if (first != null) {
            setAmmo(first.shoot().bulletType(), START_AMMO);
        }
    }

    void clear() {
        Arrays.fill(consumables, 0);
        Arrays.fill(items, 0);
    }

    /** Recopie un inventaire : d'un niveau au suivant, on emporte tout. */
    public void copyFrom(Inventory other) {
        System.arraycopy(other.consumables, 0, consumables, 0, NUM_CONSUMABLES);
        System.arraycopy(other.items, 0, items, 0, NUM_ITEMS);
    }

    /** Vrai si le joueur possede l'arme {@code gun}. */
    public boolean hasGun(int gun) {
        int i = WEAPON_START + gun;
        return i >= 0 && i < NUM_ITEMS && items[i] != 0;
    }
}
