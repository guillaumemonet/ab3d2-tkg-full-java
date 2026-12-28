package fr.eloane.ab3d2.full.menu;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.sim.Inventory;

import fr.eloane.kit.data.Saves;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;

/**
 * Les sauvegardes : six emplacements dans un seul fichier, au format du jeu.
 *
 * <p>Une sauvegarde n'est pas une partie, c'est un numero de niveau et un inventaire : recharger,
 * c'est recommencer le niveau avec ce qu'on avait en y entrant, comme apres une mort.
 *
 * <p>Un emplacement est une suite de nombres de seize bits, l'octet fort en tete : le niveau, les
 * consommables (la sante en premier), puis les objets.
 */
public final class SaveSlots {

    /** Le premier emplacement est « nouvelle partie », les cinq autres s'ecrivent. */
    public static final int COUNT = 6;

    /** La taille d'un emplacement, en octets. */
    public static final int SIZE = (1 + Inventory.NUM_CONSUMABLES + Inventory.NUM_ITEMS) * 2;

    // Ou se trouve chaque partie dans un emplacement, en octets.
    private static final int CONSUMABLES = 2;
    private static final int ITEMS = CONSUMABLES + Inventory.NUM_CONSUMABLES * 2;

    private static final String FILE = "boot.dat";

    private final Saves saves;
    private final byte[] bytes = new byte[COUNT * SIZE];
    private final ByteBuffer data = ByteBuffer.wrap(bytes);

    /**
     * Les emplacements de la disquette, qui portent tous une partie neuve, puis ceux que le joueur a
     * ecrits. Une sauvegarde illisible vaut une sauvegarde absente.
     */
    public SaveSlots(Saves saves) {
        this.saves = saves;
        try {
            System.arraycopy(Files.readAllBytes(Data.asset(FILE)), 0, bytes, 0, bytes.length);
        } catch (IOException e) {
            throw new UncheckedIOException(FILE + " illisible sur la disquette", e);
        }
        try {
            byte[] saved = saves.readBytes(FILE).orElse(new byte[0]);
            for (int at = SIZE; at + SIZE <= Math.min(saved.length, bytes.length); at += SIZE) {
                if (saved[at + CONSUMABLES] != 0 || saved[at + CONSUMABLES + 1] != 0) {
                    System.arraycopy(saved, at, bytes, at, SIZE);
                }
            }
        } catch (IOException e) {
            // rien a reprendre
        }
    }

    /** Le niveau d'un emplacement. */
    public int level(int slot) {
        return word(slot * SIZE);
    }

    private int word(int at) {
        return data.getShort(at) & 0xFFFF;
    }

    /** Recopie un emplacement dans un inventaire. */
    public void read(int slot, Inventory inv) {
        readWords(slot * SIZE + CONSUMABLES, inv.consumables);
        readWords(slot * SIZE + ITEMS, inv.items);
    }

    /** Ecrit un inventaire dans un emplacement, et enregistre le fichier. */
    public void write(int slot, int level, Inventory inv) {
        data.putShort(slot * SIZE, (short) level);
        writeWords(slot * SIZE + CONSUMABLES, inv.consumables);
        writeWords(slot * SIZE + ITEMS, inv.items);
        try {
            saves.writeBytes(FILE, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("sauvegarde impossible : " + saves, e);
        }
    }

    private void readWords(int at, int[] to) {
        for (int i = 0; i < to.length; i++) {
            to[i] = word(at + i * 2);
        }
    }

    private void writeWords(int at, int[] from) {
        for (int i = 0; i < from.length; i++) {
            data.putShort(at + i * 2, (short) from[i]);
        }
    }
}
