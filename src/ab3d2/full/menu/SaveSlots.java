package ab3d2.full.menu;

import ab3d2.full.sim.Inventory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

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

    private final Path file;
    private final byte[] bytes = new byte[COUNT * SIZE];
    private final ByteBuffer data = ByteBuffer.wrap(bytes);

    /** Une sauvegarde illisible vaut une sauvegarde absente : on repart a vide. */
    public SaveSlots(Path file) {
        this.file = file;
        if (Files.isRegularFile(file)) {
            try {
                byte[] saved = Files.readAllBytes(file);
                System.arraycopy(saved, 0, bytes, 0, Math.min(saved.length, bytes.length));
            } catch (IOException e) {
                // rien a reprendre
            }
        }
    }

    /** Vrai si l'emplacement porte quelque chose : une sante non nulle. */
    public boolean used(int slot) {
        return slot >= 0 && slot < COUNT && health(slot) != 0;
    }

    /** Le niveau d'un emplacement. */
    public int level(int slot) {
        return word(slot * SIZE);
    }

    private int health(int slot) {
        return word(slot * SIZE + CONSUMABLES);
    }

    private int word(int at) {
        return data.getShort(at) & 0xFFFF;
    }

    /** Ce que l'emplacement affiche dans le menu. */
    public String label(int slot) {
        if (!used(slot)) {
            return "      EMPTY";
        }
        return "   " + (char) ('A' + (level(slot) & 15)) + "   ENERGY " + health(slot);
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
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(file, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("sauvegarde impossible : " + file, e);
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
