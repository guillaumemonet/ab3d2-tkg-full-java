package fr.eloane.ab3d2.full.boot;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Ou sont les dossiers d'une application installee, qui peut etre lancee de n'importe ou : tout y
 * est relatif a son propre dossier. Depuis les sources, rien ne change ; et ce que l'on demande
 * explicitement ({@code -Dab3d2.adf}, {@code -Dab3d2.save}) l'emporte toujours.
 *
 * <p>Une application empaquetee se reconnait a son archive, rangee dans un sous-dossier {@code
 * app}. N'ayant pas de console, elle ecrit sa sortie dans un fichier.
 */
public final class AppDirs {

    private AppDirs() {
    }

    /** Le dossier de l'application, ou {@code null} si l'on tourne depuis les sources. */
    public static Path appRoot() {
        try {
            Path source = Path.of(AppDirs.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI());
            if (!Files.isRegularFile(source)) {
                return null;                           // un dossier de classes : on est en dev
            }
            Path app = source.getParent();             // .../MonJeu/app
            if (app == null || !"app".equals(String.valueOf(app.getFileName()))) {
                return null;
            }
            return app.getParent();                    // .../MonJeu
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Pose les chemins, et le journal, si l'on est empaquete. A appeler avant tout acces aux
     * donnees.
     */
    public static void setup() {
        Path racine = appRoot();
        if (racine == null) {
            return;                                    // depuis les sources : rien a faire
        }
        defautSi("ab3d2.adf", racine.resolve("adf"));
        defautSi("ab3d2.save", racine.resolve("run"));
        journal(racine.resolve("run"));
    }

    private static void defautSi(String cle, Path valeur) {
        if (System.getProperty(cle) == null) {
            System.setProperty(cle, valeur.toString());
        }
    }

    /** Redirige la sortie vers un fichier. */
    private static void journal(Path run) {
        String demande = System.getProperty("ab3d2.log");
        if ("off".equals(demande)) {
            return;
        }
        Path f = demande != null ? Path.of(demande) : run.resolve("ab3d2.log");
        try {
            Path parent = f.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            PrintStream out = new PrintStream(Files.newOutputStream(f), true, "UTF-8");
            System.setOut(out);
            System.setErr(out);
            System.out.println("=== Alien Breed 3D II : The Killing Grounds — conversion Java");
            System.out.println("    disquettes " + System.getProperty("ab3d2.adf"));
            System.out.println("    reglages  " + System.getProperty("ab3d2.save"));
        } catch (IOException e) {
            // Pas de journal : mieux vaut un jeu muet qu'un jeu qui refuse de demarrer.
        }
    }
}
