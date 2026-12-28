package ab3d2.full.sim;

import ab3d2.full.defs.Database;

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

    public final int[] consumables = new int[NUM_CONSUMABLES];
    public final int[] items = new int[NUM_ITEMS];
    /** Ramasse une chose : les consommables s'ajoutent, les objets s'acquierent. */
    public void add(List<Integer> give, List<Integer> giveItems) {
        for (int n = 0; n < NUM_CONSUMABLES; n++) {
            consumables[n] = (short) (consumables[n] + at(give, n));
        }
        for (int n = 0; n < NUM_ITEMS; n++) {
            items[n] |= at(giveItems, n);
        }
    }

    private static int at(List<Integer> l, int i) {
        return l != null && i >= 0 && i < l.size() ? l.get(i) : 0;
    }

    /** Santé courante (consommable 0). */
    public int health() {
        return consumables[0];
    }

    /**
     * InvCT_AmmoCounts_vw : les munitions occupent les consommables 2..21, une par type de
     * projectile (santé et carburant du jetpack occupent 0 et 1).
     */
    public int ammo(int bulletType) {
        int i = AMMO_START + bulletType;
        return i >= AMMO_START && i < NUM_CONSUMABLES ? consumables[i] : 0;
    }

    public void setAmmo(int bulletType, int value) {
        int i = AMMO_START + bulletType;
        if (i >= AMMO_START && i < NUM_CONSUMABLES) {
            consumables[i] = value;
        }
    }

    /** InvCT_AmmoCounts_vw. */
    private static final int AMMO_START = 2;

    /**
     * DEFAULTGAME (Controlloop.java:143) : nouvelle partie — 200 de santé, l'arme 0 et 20
     * munitions de SON type de projectile. C'est tout ce que le jeu donne au départ.
     */
    public void defaultGame(Database glf) {
        java.util.Arrays.fill(consumables, 0);
        java.util.Arrays.fill(items, 0);
        consumables[0] = 200;                          // move.w #200,Plr_Health_w
        items[WEAPON_START] = 0xFF;                    // move.w #$ff,Plr_Weapons_vw
        Database.Gun g = glf == null ? null : glf.gun(0);
        if (g != null) {
            setAmmo(g.shoot().bulletType(), 20);                 // move.w #20,(Plr_AmmoCounts_vw,d0.w*2)
        }
    }

    /** InvIT_Weapons_vw : les armes occupent les items 2..11 (bouclier 0, jetpack 1). */
    public static final int WEAPON_START = 2;

    /** Recopie un inventaire (passage d'un niveau au suivant : on emporte tout). */
    public void copyFrom(Inventory other) {
        System.arraycopy(other.consumables, 0, consumables, 0, NUM_CONSUMABLES);
        System.arraycopy(other.items, 0, items, 0, NUM_ITEMS);
    }

    /** Vrai si le joueur possède l'arme `gun`. */
    public boolean hasGun(int gun) {
        int i = WEAPON_START + gun;
        return i >= 0 && i < NUM_ITEMS && items[i] != 0;
    }
}
