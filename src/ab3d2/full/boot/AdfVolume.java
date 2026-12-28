package ab3d2.full.boot;

import fr.eloane.kit.adf.Adf;
import fr.eloane.kit.amiga.pack.DepackException;
import fr.eloane.kit.amiga.pack.SbPack;
import fr.eloane.kit.data.DataDirs;
import fr.eloane.kit.data.DiskScanner;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.data.PortConfig;
import fr.eloane.kit.data.ScanResult;
import fr.eloane.kit.data.vfs.MemoryVolume;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Les donnees du jeu, lues DIRECTEMENT sur les disquettes : rien n'est extrait sur le disque.
 *
 * <p>Le jeu installe se lit sur trois disquettes, montees dans l'ordre ou l'installeur 4 Mo
 * les copie : la 3 (le boot 4 Mo), la 2 (les niveaux), la 5 (les sons). Un fichier d'une
 * disquette montee plus tard remplace celui de meme chemin. Les fichiers compresses
 * {@code =SB=} sont depaquetes au montage, et, comme sous AmigaDOS, la casse des noms ne
 * compte pas : {@code includes} et {@code Includes} sont le meme dossier.
 *
 * <p>Le resultat est un {@link Path} en memoire, en lecture seule, que le jeu lit avec
 * {@code java.nio.file} comme un dossier ordinaire.
 */
public final class AdfVolume {

    /** Les disquettes lues, dans l'ordre du montage (identifiants de config_adf.json). */
    public static final List<String> MOUNT_ORDER = List.of("disk3", "disk2", "disk5");

    private AdfVolume() {
    }

    /** La description des disquettes attendues, config_adf.json, rangee avec les classes. */
    public static PortConfig config() throws IOException {
        return PortConfig.locate(AdfVolume.class.getClassLoader());
    }

    /** Monte les disquettes reconnues par le lanceur du kit. */
    public static Path mount(DiskSet set) throws IOException {
        List<Adf> disks = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String id : MOUNT_ORDER) {
            set.disk(id).ifPresentOrElse(disks::add, () -> missing.add(id));
        }
        if (!missing.isEmpty()) {
            throw new IOException("disquettes manquantes : " + missing);
        }
        return mount(disks);
    }

    /** Monte des disquettes deja ordonnees. */
    public static Path mount(List<Adf> disks) throws IOException {
        long t0 = System.nanoTime();
        Path root = MemoryVolume.mount("ab3d2", disks,
                (path, data) -> SbPack.is(data) ? unpack(path, data) : data);
        System.out.printf("[ADF] %d disquettes montees en memoire (%d ms)%n",
                disks.size(), (System.nanoTime() - t0) / 1_000_000);
        return root;
    }

    /**
     * Un fichier abime reste compresse : la disquette 2 en porte un, l'ecran titre de la version
     * 2 Mo, tronque a cent un secteurs, que le jeu ne lit pas.
     */
    private static byte[] unpack(String path, byte[] data) {
        try {
            return SbPack.unpack(data);
        } catch (DepackException e) {
            System.out.println("[ADF] " + path + " : " + e.getMessage());
            return data;
        }
    }

    /**
     * Sans fenetre : cherche les disquettes dans les dossiers du kit ({@code -Dab3d2.adf},
     * {@code -Dport.adf.dir}, {@code ~/.amiga-ports/ab3d2-tkg/adf}, {@code adf}, {@code ../adf})
     * et les monte. Pour les outils et les verifications.
     */
    public static Path find() throws IOException {
        PortConfig config = config();
        DataDirs dirs = DataDirs.desktop(config);
        String forced = System.getProperty("ab3d2.adf");
        if (forced != null) {
            List<Path> search = new ArrayList<>();
            search.add(Path.of(forced).toAbsolutePath().normalize());
            search.addAll(dirs.search());
            dirs = new DataDirs(dirs.storage(), search);
        }
        ScanResult r = new DiskScanner(config, dirs).scan((f, m) -> { });
        if (!r.complete()) {
            throw new IOException("disquettes introuvables : "
                    + r.missing().stream().map(PortConfig.DiskSpec::label).collect(Collectors.joining(", "))
                    + " (cherchees dans " + dirs.search() + ")");
        }
        return mount(r.disks());
    }
}
