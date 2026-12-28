package fr.eloane.ab3d2.full.level;

import fr.eloane.ab3d2.full.BinaryFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Un modele en relief : des parties, faites de faces, et une pose par image d'animation.
 *
 * <p>Chaque pose porte tous les points du modele et une normale par point, sur un octet : quatre
 * bits hauts pour l'elevation, quatre bits bas pour l'azimut. La valeur 255 designe une case de
 * l'eclairage que rien n'ecrit jamais, donc la pleine lumiere : ce point ne s'ombre pas.
 *
 * @param sort s'il faut trier les parties par distance avant de les dessiner
 */
public record VectorModel(
        String name,
        boolean sort,
        int pointCount,
        List<Frame> frames,
        List<Part> parts) {

    /** Le debut du modele dans son fichier : toutes ses positions comptent depuis la. */
    private static final int ORIGIN = 2;

    /**
     * Une pose.
     *
     * @param onOff  les parties montrees, un bit chacune : c'est ainsi qu'un canon rentre dans sa tourelle
     * @param angles l'orientation de chaque face
     */
    public record Frame(int onOff, int[] normals, int[] x, int[] y, int[] z, int[] angles) { }

    /**
     * Une partie du modele.
     *
     * @param at    son identite : la position de ses faces dans le fichier
     * @param point dix fois le rang du point qui la represente, celui dont la distance sert au tri
     * @param faces ses faces, dans l'ordre ou elles se dessinent
     */
    public record Part(int at, int point, List<Face> faces) {

        /** Le rang du point representatif. */
        public int pointIndex() {
            return point / 10;
        }
    }

    /**
     * Une face : un contour ferme, une texture, et de quoi decider sa teinte.
     *
     * @param at         son identite : sa position dans le fichier
     * @param point      les rangs de points du contour, le dernier repetant le premier
     * @param u          l'abscisse dans la texture, une par entree
     * @param v          l'ordonnee dans la texture, une par entree
     * @param texture    ou commence la texture dans sa banque
     * @param secondBank si c'est la seconde banque de textures
     * @param light      la clarte propre de la face, en pourcentage
     * @param normal     le rang de la face dans le modele, qui donne son orientation dans la pose
     * @param holes      si la texture laisse voir au travers
     * @param gouraud    si la face se degrade d'un sommet a l'autre
     * @param glare      si la face miroite
     */
    public record Face(int at, int[] point, int[] u, int[] v,
            int texture, boolean secondBank, int light, int normal,
            boolean holes, boolean gouraud, boolean glare) {

        /** Combien d'aretes le contour a. */
        public int lines() {
            return point.length - 1;
        }
    }

    /**
     * Lit un modele.
     *
     * @param file le fichier, tel que la base de liaison le nomme
     * @param name le nom court, pour les messages
     */
    public static VectorModel read(Path file, String name) throws IOException {
        BinaryFile raw = new BinaryFile(Files.readAllBytes(file), name);
        if (raw.size() < 6) {
            throw new IOException("modele trop court : " + file);
        }
        boolean sort = raw.s16(0) != 0;
        int pointCount = raw.u16(ORIGIN);
        int frameCount = raw.u16(ORIGIN + 2);
        int table = ORIGIN + 4;
        int linesAt = table + frameCount * 4;

        List<Frame> frames = new ArrayList<>(frameCount);
        int firstPts = Integer.MAX_VALUE;
        for (int f = 0; f < frameCount; f++) {
            int ptsOff = raw.u16(table + f * 4);
            int angOff = raw.u16(table + f * 4 + 2);
            firstPts = Math.min(firstPts, ORIGIN + ptsOff);
            int at = ORIGIN + ptsOff;
            int onOff = raw.s32(at);
            int[] normals = new int[pointCount];
            for (int i = 0; i < pointCount; i++) {
                normals[i] = raw.u8(at + 4 + i);
            }
            // Les normales sont completees a un nombre pair d'octets.
            int pts = at + 4 + ((pointCount + 1) / 2) * 2;
            int[] x = new int[pointCount];
            int[] y = new int[pointCount];
            int[] z = new int[pointCount];
            for (int i = 0; i < pointCount; i++) {
                x[i] = raw.s16(pts + i * 6);
                y[i] = raw.s16(pts + i * 6 + 2);
                z[i] = raw.s16(pts + i * 6 + 4);
            }
            // Rien ne dit combien de faces ont un angle : on va jusqu'au bloc suivant.
            int angEnd = raw.size();
            for (int g = 0; g < frameCount; g++) {
                int other = ORIGIN + raw.u16(table + g * 4);
                if (other > ORIGIN + angOff && other < angEnd) {
                    angEnd = other;
                }
            }
            int[] angles = new int[Math.max(0, angEnd - (ORIGIN + angOff))];
            for (int i = 0; i < angles.length; i++) {
                angles[i] = raw.u8(ORIGIN + angOff + i);
            }
            frames.add(new Frame(onOff, normals, x, y, z, angles));
        }

        // Une position negative ferme la liste des parties.
        List<Part> parts = new ArrayList<>();
        for (int at = linesAt; at + 3 < firstPts; at += 4) {
            int off = raw.s16(at);
            if (off < 0) {
                break;
            }
            parts.add(new Part(off, raw.u16(at + 2), faces(raw, off, name)));
        }
        return new VectorModel(name, sort, pointCount, List.copyOf(frames), List.copyOf(parts));
    }

    /** Les faces d'une partie, a la file jusqu'a un nombre de cotes negatif. */
    private static List<Face> faces(BinaryFile raw, int partAt, String name)
            throws IOException {
        List<Face> out = new ArrayList<>();
        int at = ORIGIN + partAt;
        while (true) {
            if (at + 2 > raw.size()) {
                throw new IOException("faces de " + name + " : dossier tronque");
            }
            int n = raw.s16(at);
            if (n < 0) {
                return List.copyOf(out);
            }
            int size = 18 + 4 * n;
            if (at + size > raw.size()) {
                throw new IOException("faces de " + name + " : dossier hors du fichier");
            }
            int count = n + 2;
            int[] point = new int[count];
            int[] u = new int[count];
            int[] v = new int[count];
            for (int i = 0; i < count; i++) {
                point[i] = raw.u16(at + 4 + i * 4);
                u[i] = raw.u8(at + 4 + i * 4 + 2);
                v[i] = raw.u8(at + 4 + i * 4 + 3);
            }
            int tex = raw.s16(at + 12 + 4 * n);
            int tail = raw.u16(at + 16 + 4 * n);
            out.add(new Face(at - ORIGIN, point, u, v,
                    tex & 0x7FFF, tex < 0,
                    raw.u8(at + 14 + 4 * n),
                    raw.u8(at + 15 + 4 * n),
                    (raw.u16(at + 2) & 0xFF) != 0,
                    (tail & 0xFF) != 0,
                    (tail >> 8) != 0));
            at += size;
        }
    }
}
